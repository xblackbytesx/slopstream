@file:OptIn(ExperimentalCoroutinesApi::class)

package com.xblackbytesx.slopstream.ui.feed

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.xblackbytesx.slopstream.core.ChannelPlaylist
import com.xblackbytesx.slopstream.core.PlaylistsPage
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.core.VideoKind
import com.xblackbytesx.slopstream.data.ArchiveState
import com.xblackbytesx.slopstream.data.ChannelArchive
import com.xblackbytesx.slopstream.data.FeedRepository
import com.xblackbytesx.slopstream.data.Pages
import com.xblackbytesx.slopstream.data.PagesState
import com.xblackbytesx.slopstream.data.RefreshState
import com.xblackbytesx.slopstream.data.ServiceState
import com.xblackbytesx.slopstream.data.Services
import com.xblackbytesx.slopstream.data.Settings
import com.xblackbytesx.slopstream.data.Sources
import com.xblackbytesx.slopstream.data.VideoLayout
import com.xblackbytesx.slopstream.data.SubscriptionRepository
import com.xblackbytesx.slopstream.data.WatchRepository
import com.xblackbytesx.slopstream.data.db.VideoRow
import com.xblackbytesx.slopstream.playback.PlaybackRepository
import com.xblackbytesx.slopstream.ui.nav.ChannelRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Tile actions every list screen shares: prefetch on focus, Watch later, watched marks, and
 * the service the screen shows.
 */
abstract class VideoListViewModel(
    protected val feed: FeedRepository,
    private val watch: WatchRepository,
    private val playback: PlaybackRepository,
    private val services: Services,
) : ViewModel() {
    val refresh: StateFlow<RefreshState> = feed.state
    val service: StateFlow<ServiceState> = services.state

    fun selectService(source: SourceKey) {
        viewModelScope.launch { services.select(source) }
    }

    fun prefetch(row: VideoRow) = playback.prefetch(row.source, row.remoteId)

    fun toggleWatchLater(row: VideoRow) {
        viewModelScope.launch { watch.toggleWatchLater(row); marksChanged() }
    }

    fun toggleWatched(row: VideoRow) {
        viewModelScope.launch { watch.setWatched(row.source, row.remoteId, watched = row.watched != true); marksChanged() }
    }

    /** A tile's marks may have changed. The database's lists follow by themselves; others look again. */
    open fun marksChanged() = Unit

    fun refreshNow() {
        viewModelScope.launch { feed.refreshNow() }
    }
}

@HiltViewModel
class VideosViewModel @Inject constructor(
    feed: FeedRepository,
    watch: WatchRepository,
    playback: PlaybackRepository,
    settings: Settings,
    subscriptions: SubscriptionRepository,
    services: Services,
) : VideoListViewModel(feed, watch, playback, services) {
    val subscriptionCount: StateFlow<Int?> = services.current
        .flatMapLatest { subscriptions.observeCount(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val items: Flow<PagingData<VideoRow>> = combine(services.current, settings.settings.map { it.showLiveInFeed }) { s, live -> s to live }
        .distinctUntilChanged()
        .flatMapLatest { (source, live) -> feed.videos(source, includeLive = live) }
        .cachedIn(viewModelScope)
}

@HiltViewModel
class ShortsViewModel @Inject constructor(
    feed: FeedRepository,
    watch: WatchRepository,
    playback: PlaybackRepository,
    services: Services,
) : VideoListViewModel(feed, watch, playback, services) {
    val items: Flow<PagingData<VideoRow>> = services.current.flatMapLatest { feed.shorts(it) }.cachedIn(viewModelScope)
}

@HiltViewModel
class WatchLaterViewModel @Inject constructor(
    feed: FeedRepository,
    watch: WatchRepository,
    playback: PlaybackRepository,
    services: Services,
) : VideoListViewModel(feed, watch, playback, services) {
    val items: Flow<PagingData<VideoRow>> = services.current.flatMapLatest { watch.watchLater(it) }.cachedIn(viewModelScope)
}

@HiltViewModel
class HistoryViewModel @Inject constructor(
    feed: FeedRepository,
    watch: WatchRepository,
    playback: PlaybackRepository,
    services: Services,
) : VideoListViewModel(feed, watch, playback, services) {
    val items: Flow<PagingData<VideoRow>> = services.current.flatMapLatest { watch.history(it) }.cachedIn(viewModelScope)
}

@HiltViewModel
class ChannelViewModel @Inject constructor(
    savedState: SavedStateHandle,
    feed: FeedRepository,
    watch: WatchRepository,
    playback: PlaybackRepository,
    private val subscriptions: SubscriptionRepository,
    services: Services,
    private val sources: Sources,
    private val archive: ChannelArchive,
) : VideoListViewModel(feed, watch, playback, services) {
    val route: ChannelRoute = savedState.toRoute()
    private val capabilities = sources[route.source].capabilities

    /** The service's own tabs: Floatplane has no Shorts. */
    val tabs: List<ChannelTab> = ChannelTab.entries.filter { t ->
        when (t) {
            ChannelTab.VIDEOS -> true
            ChannelTab.SHORTS -> capabilities.hasShorts
            ChannelTab.LIVE -> capabilities.hasLive
            ChannelTab.PLAYLISTS -> capabilities.hasPlaylists
        }
    }

    /** Account subscriptions are managed on the service's site. */
    val canUnsubscribe: Boolean = !capabilities.accountSubscriptions

    private val tab = kotlinx.coroutines.flow.MutableStateFlow(ChannelTab.VIDEOS)
    val selectedTab: StateFlow<ChannelTab> = tab

    val items: Flow<PagingData<VideoRow>> = tab
        .flatMapLatest { t -> feed.channel(route.source, route.channelId, t.kinds) }
        .cachedIn(viewModelScope)

    val favorite: StateFlow<Boolean> = subscriptions.observe(route.source, route.channelId)
        .map { it != null && it.deletedAt == null && it.favorite }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /**
     * The followed channel's own name: a tile opens its channel with the name on the tile,
     * which on Floatplane is the sub-channel (TechLinked) rather than the creator.
     */
    val name: StateFlow<String> = subscriptions.observe(route.source, route.channelId)
        .map { it?.name ?: route.name }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), route.name)

    fun select(t: ChannelTab) {
        tab.value = t
        if (t == ChannelTab.PLAYLISTS) playlistPages.start()
    }

    /** The playlists the channel made (decision 39): asked for when the tab is first opened, never stored. */
    private val playlistPages = Pages<ChannelPlaylist, PlaylistsPage.Cursor>(viewModelScope, { it.remoteId }) { from ->
        sources[route.source].channelPlaylists(route.channelId, from).let { it.items to it.next }
    }
    val playlists: StateFlow<PagesState<ChannelPlaylist>> = playlistPages.state

    fun morePlaylists() = playlistPages.more()

    private fun archiveKey(t: ChannelTab) = t.archiveKind?.let { ChannelArchive.Key(route.source, route.channelId, it) }

    /** "Load older" on this tab; null where the service cannot go further back (decision 23). */
    val archiveState: StateFlow<ArchiveState?> = tab
        .flatMapLatest { t -> archiveKey(t)?.takeIf { archive.offers(it.source, it.kind) }?.let { archive.state(it) } ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun loadOlder() { archiveKey(tab.value)?.let { viewModelScope.launch { archive.loadOlder(it) } } }

    fun setFavorite(on: Boolean) { viewModelScope.launch { subscriptions.setFavorite(route.source, route.channelId, on) } }

    fun unsubscribe(onDone: () -> Unit) {
        viewModelScope.launch {
            subscriptions.unsubscribe(route.source, route.channelId)
            onDone()
        }
    }
}

enum class ChannelTab(val label: String, val kinds: List<VideoKind>) {
    VIDEOS("Videos", listOf(VideoKind.VIDEO)),
    SHORTS("Shorts", listOf(VideoKind.SHORT)),
    LIVE("Live", listOf(VideoKind.LIVE, VideoKind.UPCOMING)),

    /** The channel's own playlists, not videos. */
    PLAYLISTS("Playlists", emptyList()),
    ;

    /** What "Load older" pages through on this tab. */
    val archiveKind: VideoKind? get() = kinds.firstOrNull()
}

/** The phone's video layout (decision 36), shared by every list screen and Settings. */
@HiltViewModel
class VideoLayoutViewModel @Inject constructor(private val settings: Settings) : ViewModel() {
    val layout: StateFlow<VideoLayout> = settings.settings
        .map { it.videoLayout }
        .stateIn(viewModelScope, SharingStarted.Eagerly, VideoLayout.LARGE)

    /** The header button: Large, Two columns, List, and round again. */
    fun next() {
        val all = VideoLayout.entries
        val to = all[(all.indexOf(layout.value) + 1) % all.size]
        viewModelScope.launch { settings.setVideoLayout(to) }
    }
}
