@file:OptIn(ExperimentalCoroutinesApi::class)

package com.xblackbytesx.slopstream.ui.playlists

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.xblackbytesx.slopstream.core.ArchivePage
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.data.FeedRepository
import com.xblackbytesx.slopstream.data.Pages
import com.xblackbytesx.slopstream.data.PagesState
import com.xblackbytesx.slopstream.data.PlaylistRepository
import com.xblackbytesx.slopstream.data.ServiceState
import com.xblackbytesx.slopstream.data.Services
import com.xblackbytesx.slopstream.data.Sources
import com.xblackbytesx.slopstream.data.WatchRepository
import com.xblackbytesx.slopstream.data.db.FAVORITES
import com.xblackbytesx.slopstream.data.db.VideoRow
import com.xblackbytesx.slopstream.data.toRow
import com.xblackbytesx.slopstream.playback.PlaybackRepository
import com.xblackbytesx.slopstream.ui.components.tileKey
import com.xblackbytesx.slopstream.ui.feed.VideoListViewModel
import com.xblackbytesx.slopstream.ui.nav.ChannelPlaylistRoute
import com.xblackbytesx.slopstream.ui.nav.OwnPlaylistRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The cards of one service. */
data class ShownPlaylists(val source: SourceKey, val cards: List<PlaylistCard>)

@HiltViewModel
class PlaylistsViewModel @Inject constructor(private val repository: PlaylistRepository, private val services: Services) : ViewModel() {
    val service: StateFlow<ServiceState> = services.state

    val playlists: StateFlow<ShownPlaylists?> = services.current
        .flatMapLatest { source -> repository.observe(source).map { all -> ShownPlaylists(source, all.map { it.toCard(source) }) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun selectService(source: SourceKey) { viewModelScope.launch { services.select(source) } }

    private fun change(f: suspend (String) -> Unit) {
        val source = playlists.value?.source ?: return
        viewModelScope.launch { f(source.id) }
    }

    fun create(title: String) = change { repository.create(it, title) }
    fun rename(id: String, title: String) = change { repository.rename(it, id, title) }
    fun delete(id: String) = change { repository.delete(it, id) }
}

@HiltViewModel
class OwnPlaylistViewModel @Inject constructor(
    savedState: SavedStateHandle,
    feed: FeedRepository,
    watch: WatchRepository,
    playback: PlaybackRepository,
    services: Services,
    private val playlists: PlaylistRepository,
) : VideoListViewModel(feed, watch, playback, services) {
    val route: OwnPlaylistRoute = savedState.toRoute()
    val isFavorites = route.id == FAVORITES

    val items: Flow<PagingData<VideoRow>> = playlists.videos(route.source, route.id).cachedIn(viewModelScope)

    /** Null once the playlist is deleted. */
    val title: StateFlow<String?> = (if (isFavorites) flowOf(FAVORITES_TITLE) else playlists.title(route.source, route.id))
        .stateIn(viewModelScope, SharingStarted.Eagerly, route.title)

    fun rename(title: String) { viewModelScope.launch { playlists.rename(route.source, route.id, title) } }
    fun delete() { viewModelScope.launch { playlists.delete(route.source, route.id) } }
}

@HiltViewModel
class ChannelPlaylistViewModel @Inject constructor(
    savedState: SavedStateHandle,
    feed: FeedRepository,
    private val watch: WatchRepository,
    playback: PlaybackRepository,
    services: Services,
    sources: Sources,
) : VideoListViewModel(feed, watch, playback, services) {
    val route: ChannelPlaylistRoute = savedState.toRoute()

    private val loader = Pages<VideoRow, ArchivePage.Cursor>(viewModelScope, { it.tileKey() }) { from ->
        val page = sources[route.source].playlistVideos(route.playlistId, from)
        watch.annotate(page.items.map { it.toRow() }) to page.next
    }.also { it.start() }
    val pages: StateFlow<PagesState<VideoRow>> = loader.state

    /** Not a query: what is loaded so far, as the grid takes it. */
    val items: Flow<PagingData<VideoRow>> = loader.state.map { it.items to (it.loading && it.items.isEmpty()) }.distinctUntilChanged()
        .map { (rows, first) -> PagingData.from(rows, loadStates(first)) }.cachedIn(viewModelScope)

    /** Said out loud: without them the grid would take an empty playlist for one still loading. */
    private fun loadStates(loading: Boolean) = LoadStates(
        refresh = if (loading) LoadState.Loading else LoadState.NotLoading(endOfPaginationReached = true),
        prepend = LoadState.NotLoading(endOfPaginationReached = true),
        append = LoadState.NotLoading(endOfPaginationReached = true),
    )

    fun more() = loader.more()

    override fun marksChanged() { viewModelScope.launch { loader.refresh(watch::annotate) } }
}
