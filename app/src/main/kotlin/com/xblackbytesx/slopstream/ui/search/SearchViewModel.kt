package com.xblackbytesx.slopstream.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xblackbytesx.slopstream.core.Channel
import com.xblackbytesx.slopstream.core.SearchPage
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.core.VideoItem
import com.xblackbytesx.slopstream.data.FeedRepository
import com.xblackbytesx.slopstream.data.PastSearch
import com.xblackbytesx.slopstream.data.SearchHistory
import com.xblackbytesx.slopstream.data.SearchHistoryRules
import com.xblackbytesx.slopstream.data.ServiceState
import com.xblackbytesx.slopstream.data.Services
import com.xblackbytesx.slopstream.data.Sources
import com.xblackbytesx.slopstream.data.SubscriptionRepository
import com.xblackbytesx.slopstream.data.WatchRepository
import com.xblackbytesx.slopstream.data.attempt
import com.xblackbytesx.slopstream.data.db.SubscriptionEntity
import com.xblackbytesx.slopstream.data.db.VideoRow
import com.xblackbytesx.slopstream.playback.PlaybackRepository
import com.xblackbytesx.slopstream.ui.components.matchesWords
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the service itself found, for the query it was asked. */
data class GlobalResults(
    val query: String,
    val loading: Boolean = true,
    val channels: List<Channel> = emptyList(),
    val videos: List<VideoRow> = emptyList(),
    val error: String? = null,
    /** Where the next page of videos starts; null when there is none. */
    val next: SearchPage.Cursor? = null,
    val loadingMore: Boolean = false,
    val moreError: String? = null,
)

data class SearchState(
    val service: SourceKey = SourceKey.YOUTUBE,
    /** The service has a search of its own; without one only what is followed is searched. */
    val canSearchGlobal: Boolean = true,
    val query: String = "",
    /** "Your channels" is chosen. Never saved: every visit starts with everything. */
    val libraryOnly: Boolean = false,
    /** Followed channels that match. Null until a query is long enough to search. */
    val channels: List<SubscriptionEntity>? = null,
    /** Cached videos of followed channels and Watch later; shown in "Your channels" only. */
    val library: List<VideoRow> = emptyList(),
    val globalResults: GlobalResults? = null,
    /** Ids of every followed channel of this service. */
    val followed: Set<String> = emptySet(),
    /** Earlier searches of this service to run again (decision 32), for what is typed now. */
    val suggestions: List<PastSearch> = emptyList(),
) {
    /** Searching the whole service rather than only what is followed (decision 38). */
    val global: Boolean get() = canSearchGlobal && !libraryOnly
}

/**
 * The service itself is searched when a search is submitted, so typing never sends a request per
 * keystroke. What is followed (channels, their cached videos, Watch later) matches as you type.
 */
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val feed: FeedRepository,
    private val watch: WatchRepository,
    private val subscriptions: SubscriptionRepository,
    private val sources: Sources,
    private val playback: PlaybackRepository,
    private val services: Services,
    private val history: SearchHistory,
) : ViewModel() {
    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state.asStateFlow()
    val service: StateFlow<ServiceState> = services.state
    private var libraryJob: Job? = null
    private var globalJob: Job? = null

    init {
        // Another service, another library: results never mix services (decision 12).
        viewModelScope.launch {
            services.state.collect { s ->
                if (s.current == _state.value.service && s.capabilities.canSearchVideos == _state.value.canSearchGlobal) return@collect
                globalJob?.cancel()
                _state.update {
                    it.copy(
                        service = s.current,
                        canSearchGlobal = s.capabilities.canSearchVideos,
                        globalResults = null,
                    )
                }
                searchLibrary(debounceMs = 0)
            }
        }
        viewModelScope.launch {
            combine(history.all, _state.map { it.service to it.query }.distinctUntilChanged()) { all, (service, query) ->
                SearchHistoryRules.suggestions(all, service.id, query)
            }.collect { list -> _state.update { it.copy(suggestions = list) } }
        }
    }

    /**
     * Keeps the search typed now: called when it is submitted or one of its results is used
     * (played, opened, its menu, a channel followed). Typing alone never records anything,
     * so half-typed words never end up in the list.
     */
    fun keep() {
        val s = _state.value
        history.record(s.service.id, s.query)
    }

    /** One press: the search again, in the scope chosen now. */
    fun runAgain(past: PastSearch) {
        setQuery(past.query)
        submit()
    }

    fun forget(past: PastSearch) = history.remove(past.source, past.query)

    fun clearHistory() = history.clear(_state.value.service.id)

    fun selectService(source: SourceKey) { viewModelScope.launch { services.select(source) } }

    fun setQuery(q: String) {
        // What was found, or is being looked for, answers another query now.
        if (_state.value.globalResults?.query != q.trim()) globalJob?.cancel()
        _state.update { s -> s.copy(query = q, globalResults = s.globalResults?.takeIf { it.query == q.trim() }) }
        searchLibrary(debounceMs = 250)
    }

    /** Between everything and "Your channels"; a query not looked up yet is searched right away. */
    fun setLibraryOnly(on: Boolean) {
        _state.update { it.copy(libraryOnly = on) }
        val s = _state.value
        if (s.global && s.query.isNotBlank() && s.globalResults == null) submit()
    }

    /** The keyboard's search key, "Search YouTube for ..." or Try again. */
    fun submit() {
        searchLibrary(debounceMs = 0)
        val s = _state.value
        val q = s.query.trim()
        if (q.isEmpty()) return
        keep()
        if (!s.global) return
        globalJob?.cancel()
        _state.update { it.copy(globalResults = GlobalResults(q)) }
        globalJob = viewModelScope.launch {
            val source = sources[s.service]
            val (channels, videos) = coroutineScope {
                // Distinct: result pages repeat items now and then, and the grid keys by id.
                val c = async { attempt { source.searchChannels(q).distinctBy { it.remoteId } } }
                val v = async { attempt { source.searchVideos(q).let { it to rows(it) } } }
                c.await() to v.await()
            }
            val page = videos.getOrNull()
            val error = (videos.exceptionOrNull() ?: channels.exceptionOrNull())?.let { it.message ?: "Search failed" }
            updateResults(q) {
                GlobalResults(
                    q,
                    loading = false,
                    channels = channels.getOrDefault(emptyList()),
                    videos = page?.second.orEmpty(),
                    error = error,
                    next = page?.first?.next,
                )
            }
        }
    }

    /** The next page of videos, one per press. */
    fun loadMore() {
        val s = _state.value
        val found = s.globalResults ?: return
        val next = found.next ?: return
        if (found.loadingMore) return
        updateResults(found.query) { it.copy(loadingMore = true, moreError = null) }
        globalJob = viewModelScope.launch {
            attempt { sources[s.service].searchVideos(found.query, next).let { it to rows(it) } }
                .onSuccess { (page, rows) ->
                    updateResults(found.query) { r ->
                        val shown = r.videos.mapTo(HashSet()) { it.remoteId }
                        r.copy(videos = r.videos + rows.filter { it.remoteId !in shown }, next = page.next, loadingMore = false)
                    }
                }
                .onFailure { e -> updateResults(found.query) { it.copy(loadingMore = false, moreError = e.message ?: "Search failed") } }
        }
    }

    private suspend fun rows(page: SearchPage): List<VideoRow> =
        watch.annotate(page.items.distinctBy { it.remoteId }.map { it.toRow() })

    /** Only while the results still answer [query]. */
    private fun updateResults(query: String, change: (GlobalResults) -> GlobalResults) =
        _state.update { s -> s.copy(globalResults = s.globalResults?.let { if (it.query == query) change(it) else it }) }

    private fun searchLibrary(debounceMs: Long) {
        libraryJob?.cancel()
        libraryJob = viewModelScope.launch {
            if (debounceMs > 0) delay(debounceMs)
            val q = _state.value.query.trim()
            val source = _state.value.service
            if (q.length < MIN_QUERY) {
                _state.update { it.copy(channels = null, library = emptyList()) }
                return@launch
            }
            val followed = subscriptions.observe(source).first()
            val channels = followed.filter { matchesWords(it.name, q) }
            val ids = followed.mapTo(HashSet()) { it.remoteId }
            val library = feed.searchLibrary(source, q)
            _state.update { if (it.query.trim() == q && it.service == source) it.copy(channels = channels, library = library, followed = ids) else it }
        }
    }

    fun prefetch(row: VideoRow) = playback.prefetch(row.source, row.remoteId)

    fun toggleWatchLater(row: VideoRow) = viewModelScope.launch { watch.toggleWatchLater(row); refreshMarks() }

    fun toggleWatched(row: VideoRow) = viewModelScope.launch {
        watch.setWatched(row.source, row.remoteId, watched = row.watched != true)
        refreshMarks()
    }

    fun subscribe(channel: Channel) = viewModelScope.launch {
        subscriptions.subscribe(listOf(channel))
        _state.update { it.copy(followed = it.followed + channel.remoteId) }
        feed.refreshChannels(channel.source, listOf(channel.remoteId))
    }

    /** Watched and Watch later marks after a menu action; the lists are snapshots, not flows. */
    private suspend fun refreshMarks() {
        searchLibrary(debounceMs = 0)
        val shown = _state.value.globalResults ?: return
        val marked = watch.annotate(shown.videos).associateBy { it.remoteId }
        // By id: a page may have been added meanwhile.
        updateResults(shown.query) { r -> r.copy(videos = r.videos.map { marked[it.remoteId] ?: it }) }
    }

    private fun VideoItem.toRow() = VideoRow(
        source = source.id,
        remoteId = remoteId,
        channelId = channelId,
        channelName = channelName,
        title = title,
        publishedAt = publishedAt.toEpochMilli(),
        kind = kind.name,
        thumbnailUrl = thumbnailUrl,
        durationSec = durationSec,
        dateApproximate = dateApproximate,
        dateUnknown = dateUnknown,
        positionMs = null,
        watchDurationMs = null,
        watched = null,
        inWatchLater = false,
    )

    companion object {
        const val MIN_QUERY = 2
    }
}
