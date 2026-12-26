package com.xblackbytesx.slopstream.ui.feed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.xblackbytesx.slopstream.ui.components.ToggleChip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Unsubscribe
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.automirrored.filled.ViewList
import com.xblackbytesx.slopstream.data.VideoLayout
import com.xblackbytesx.slopstream.ui.components.listEnd
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.xblackbytesx.slopstream.core.ChannelPlaylist
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.core.VideoKind
import com.xblackbytesx.slopstream.data.ArchiveState
import com.xblackbytesx.slopstream.data.PagesState
import com.xblackbytesx.slopstream.data.RefreshState
import com.xblackbytesx.slopstream.data.db.VideoRow
import com.xblackbytesx.slopstream.ui.comments.CommentsGate
import com.xblackbytesx.slopstream.ui.components.ActionIcon
import com.xblackbytesx.slopstream.ui.components.EmptyState
import com.xblackbytesx.slopstream.ui.components.MenuItem
import com.xblackbytesx.slopstream.ui.playlists.PagesFooter
import com.xblackbytesx.slopstream.ui.playlists.PlaylistActions
import com.xblackbytesx.slopstream.ui.playlists.PlaylistGrid
import com.xblackbytesx.slopstream.ui.playlists.SaveSheetHost
import com.xblackbytesx.slopstream.ui.playlists.toCard
import com.xblackbytesx.slopstream.ui.components.PrimaryButton
import com.xblackbytesx.slopstream.ui.components.LoadMore
import com.xblackbytesx.slopstream.ui.components.ScreenHeader
import com.xblackbytesx.slopstream.ui.components.ServiceBar
import com.xblackbytesx.slopstream.ui.components.SecondaryButton
import com.xblackbytesx.slopstream.ui.components.VideoActions
import com.xblackbytesx.slopstream.ui.components.VideoGrid
import com.xblackbytesx.slopstream.ui.downloads.DownloadActions
import com.xblackbytesx.slopstream.ui.downloads.DownloadSheetHost
import com.xblackbytesx.slopstream.ui.components.VideoMenuActions
import com.xblackbytesx.slopstream.ui.components.VideoMenuDialog
import com.xblackbytesx.slopstream.ui.components.relativeTime
import com.xblackbytesx.slopstream.ui.components.tileKey
import com.xblackbytesx.slopstream.ui.theme.LocalDims
import com.xblackbytesx.slopstream.ui.theme.LocalIsTv
import com.xblackbytesx.slopstream.ui.theme.Palette

/** Navigation out of a list screen. */
data class ListNav(
    val play: (VideoRow) -> Unit,
    val openChannel: (VideoRow) -> Unit,
    val addChannel: () -> Unit,
    val import: () -> Unit,
    /** Phones reach Search from the list headers; TVs from the rail. */
    val search: () -> Unit = {},
    val signIn: (SourceKey) -> Unit = {},
    val history: () -> Unit = {},
    val downloads: () -> Unit = {},
    /** The user's own playlists; on TV they have a place on the rail. */
    val playlists: () -> Unit = {},
    val comments: (VideoRow) -> Unit = {},
    /** Null without a sync server (decision 28). */
    val playOn: ((VideoRow) -> Unit)? = null,
)

@Composable
fun VideosScreen(nav: ListNav, vm: VideosViewModel = hiltViewModel()) {
    val items = vm.items.collectAsLazyPagingItems()
    val refresh by vm.refresh.collectAsStateWithLifecycle()
    val subs by vm.subscriptionCount.collectAsStateWithLifecycle()
    val service by vm.service.collectAsStateWithLifecycle()
    VideoListScreen(
        title = "Videos",
        items = items,
        refresh = refresh,
        vm = vm,
        nav = nav,
        serviceBar = true,
        empty = {
            if (subs == 0 && service.capabilities.accountSubscriptions) {
                EmptyState(
                    "No ${service.current.label} subscriptions",
                    "They come from your ${service.current.label} account. Subscribe on their site, then refresh here.",
                )
            } else if (subs == 0 && service.capabilities.catalog) {
                EmptyState(
                    "No ${service.current.label} creators yet",
                    "Your membership covers all of them. Pick the ones you want in this feed, or add them all.",
                ) {
                    PrimaryButton("Add creators", nav.addChannel, icon = Icons.Filled.Add)
                }
            } else if (subs == 0) {
                EmptyState(
                    "No subscriptions yet",
                    "Import them from NewPipe or Google Takeout, or search for a channel. Only channels you follow appear here, newest first.",
                ) {
                    PrimaryButton("Import", nav.import, icon = Icons.Filled.Download)
                    SecondaryButton("Add channel", nav.addChannel, icon = Icons.Filled.Add)
                }
            } else {
                EmptyState("Nothing here yet", if (refresh.running) "Fetching your channels…" else "Refresh to fetch the latest uploads.")
            }
        },
    )
}

@Composable
fun ShortsScreen(nav: ListNav, vm: ShortsViewModel = hiltViewModel()) {
    val items = vm.items.collectAsLazyPagingItems()
    val refresh by vm.refresh.collectAsStateWithLifecycle()
    val service by vm.service.collectAsStateWithLifecycle()
    VideoListScreen(
        title = "Shorts",
        items = items,
        refresh = refresh,
        vm = vm,
        nav = nav,
        portrait = true,
        serviceBar = true,
        empty = {
            if (service.capabilities.hasShorts) {
                EmptyState("No Shorts", "Shorts from the channels you follow show up here, and only here.")
            } else {
                EmptyState("No Shorts on ${service.current.label}", "Its videos are all under Videos.")
            }
        },
    )
}

@Composable
fun WatchLaterScreen(nav: ListNav, vm: WatchLaterViewModel = hiltViewModel()) {
    val items = vm.items.collectAsLazyPagingItems()
    // On TV, Playlists, History and Downloads have their own places on the rail.
    val isTv = LocalIsTv.current
    VideoListScreen(
        title = "Watch later",
        items = items,
        refresh = null,
        vm = vm,
        nav = nav,
        serviceBar = true,
        subHeader = if (isTv) null else ({ WatchLaterLinks(nav.playlists, nav.history, nav.downloads) }),
        empty = { EmptyState("Nothing saved", "Long-press a video, or press the menu button on the remote, to keep it for later.") },
    )
}

/** The rest of what was kept or watched, a tap away on a phone. */
@Composable
internal fun WatchLaterLinks(playlists: () -> Unit, history: () -> Unit, downloads: () -> Unit) {
    // No icons, so the three fit one line; a narrow phone or a large font scrolls it.
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = LocalDims.current.gutter).padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SecondaryButton("Playlists", playlists)
        SecondaryButton("History", history)
        SecondaryButton("Downloads", downloads)
    }
}

@Composable
fun HistoryScreen(nav: ListNav, vm: HistoryViewModel = hiltViewModel()) {
    val items = vm.items.collectAsLazyPagingItems()
    VideoListScreen(
        title = "History",
        items = items,
        refresh = null,
        vm = vm,
        nav = nav,
        serviceBar = true,
        empty = { EmptyState("Nothing watched yet", "Videos you watch here, or on your other devices with a sync server, show up here.") },
    )
}

@Composable
fun ChannelScreen(
    nav: ListNav,
    onUnsubscribed: () -> Unit,
    openPlaylist: (ChannelPlaylist, channelName: String) -> Unit,
    vm: ChannelViewModel = hiltViewModel(),
) {
    val items = vm.items.collectAsLazyPagingItems()
    val tab by vm.selectedTab.collectAsStateWithLifecycle()
    val favorite by vm.favorite.collectAsStateWithLifecycle()
    val name by vm.name.collectAsStateWithLifecycle()
    val archive by vm.archiveState.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val isTv = LocalIsTv.current
    var menu by remember { mutableStateOf(false) }
    VideoListScreen(
        title = name,
        items = items,
        refresh = null,
        vm = vm,
        nav = nav.copy(openChannel = {}),
        portrait = tab == ChannelTab.SHORTS,
        showChannel = false,
        listKey = tab,
        // What is about the channel sits with its name; the row below only picks what is listed.
        headerActions = {
            if (!isTv) {
                ActionIcon(
                    if (favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                    if (favorite) "Favorite channel. Remove" else "Add to favorite channels",
                    { vm.setFavorite(!favorite) },
                    tint = if (favorite) Palette.Accent else Color.Unspecified,
                )
                if (vm.canUnsubscribe) ActionIcon(Icons.Filled.MoreVert, "More", { menu = true })
            }
        },
        // On a phone it moves into the menu: the name needs the room.
        search = !vm.canUnsubscribe,
        subHeader = {
            ChannelTabs(vm.tabs, tab, vm::select) {
                // After the tabs on a TV, where Right reaches them and the first press does not.
                SecondaryButton(
                    if (favorite) "Favorite channel" else "Add to favorites",
                    { vm.setFavorite(!favorite) },
                    icon = if (favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                )
                if (vm.canUnsubscribe) SecondaryButton("Unsubscribe", { vm.unsubscribe(onUnsubscribed) })
            }
        },
        content = if (tab == ChannelTab.PLAYLISTS) ({ ChannelPlaylists(playlists, vm::morePlaylists) { openPlaylist(it, name) } }) else null,
        footer = archive?.let { a -> { LoadOlder(a, vm::loadOlder) } },
        empty = {
            EmptyState(
                "Nothing here",
                if (archive != null) "None of this channel's ${tab.label.lowercase()} are cached yet. Load older ones below."
                else "This channel has no ${tab.label.lowercase()} in the cache yet.",
            )
        },
    )
    if (menu) ChannelMenu(name, nav.search, onUnsubscribe = { vm.unsubscribe(onUnsubscribed) }, onDismiss = { menu = false })
}

/** One line whatever the width: a phone scrolls it sideways, a TV has room for [actions] at its end. */
@Composable
internal fun ChannelTabs(tabs: List<ChannelTab>, selected: ChannelTab, onSelect: (ChannelTab) -> Unit, actions: @Composable () -> Unit) {
    val isTv = LocalIsTv.current
    val gutter = LocalDims.current.gutter
    Row(
        (if (isTv) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())).padding(horizontal = gutter).padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { t -> ToggleChip(selected = t == selected, onClick = { onSelect(t) }, label = t.label) }
        if (isTv) {
            Spacer(Modifier.weight(1f))
            actions()
        }
    }
}

@Composable
private fun ChannelMenu(name: String, onSearch: () -> Unit, onUnsubscribe: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.width(380.dp).background(Palette.Surface, RoundedCornerShape(20.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            MenuItem(Icons.Filled.Search, "Search") { onDismiss(); onSearch() }
            MenuItem(Icons.Filled.Unsubscribe, "Unsubscribe") { onDismiss(); onUnsubscribe() }
        }
    }
}

/** The Playlists tab: what the channel made, to open and browse. */
@Composable
private fun ChannelPlaylists(pages: PagesState<ChannelPlaylist>, onMore: () -> Unit, onOpen: (ChannelPlaylist) -> Unit) {
    if (pages.items.isEmpty()) {
        when {
            pages.error != null -> EmptyState("Could not load the playlists", pages.error) { SecondaryButton("Try again", onMore, icon = Icons.Filled.Refresh) }
            pages.done -> EmptyState("No playlists", "This channel has not made any.")
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Palette.Accent) }
        }
        return
    }
    PlaylistGrid(
        pages.items.map { it.toCard() },
        onOpen = { c -> pages.items.firstOrNull { it.remoteId == c.id }?.let(onOpen) },
        footer = { PagesFooter(pages, "playlists", onMore) },
    )
}

/**
 * The end of a channel tab: loads the next page of older uploads (decision 23). One button in
 * every state, so focus on TV stays put while it loads and after the last page.
 */
@Composable
private fun LoadOlder(state: ArchiveState, onLoad: () -> Unit) = LoadMore(
    label = when {
        state.loading -> "Loading older videos…"
        state.done -> "That's everything on this channel"
        state.error != null -> "Try again"
        else -> "Load older videos"
    },
    loading = state.loading,
    done = state.done,
    error = state.error,
    icon = Icons.Filled.History,
    onLoad = onLoad,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoListScreen(
    title: String,
    items: LazyPagingItems<VideoRow>,
    refresh: RefreshState?,
    vm: VideoListViewModel,
    nav: ListNav,
    portrait: Boolean = false,
    showChannel: Boolean = true,
    /** Top-level screens pick their service; a channel page belongs to one already. */
    serviceBar: Boolean = false,
    /** What the list shows (a tab): each gets its own scroll position. */
    listKey: Any = Unit,
    subHeader: (@Composable () -> Unit)? = null,
    /** Under the last tile; also shown when the list is empty. */
    footer: (@Composable () -> Unit)? = null,
    /** Under the title, when there is no [refresh] to report on. */
    status: String? = null,
    /** At the end of the title row, before the ones every list has. */
    headerActions: @Composable () -> Unit = {},
    /** Phones: Search in the title row. */
    search: Boolean = true,
    /** In place of the videos (a channel's Playlists tab). */
    content: (@Composable () -> Unit)? = null,
    /** TV: a screen opened from another starts on its first video, not on its header. */
    focusFirst: Boolean = false,
    /** The menu's "Go to" the video's channel. */
    channelLink: Boolean = showChannel,
    /** One of the user's playlists, by id: the menu offers to take the video out of it. */
    inPlaylist: String? = null,
    empty: @Composable () -> Unit,
) {
    val service by vm.service.collectAsStateWithLifecycle()
    val commentsGate: CommentsGate = hiltViewModel()
    val layoutVm: VideoLayoutViewModel = hiltViewModel()
    val layout by layoutVm.layout.collectAsStateWithLifecycle()
    val downloads: DownloadActions = hiltViewModel()
    val playlists: PlaylistActions = hiltViewModel()
    var menuFor by remember { mutableStateOf<VideoRow?>(null) }
    val isTv = LocalIsTv.current
    // Held here, not inside the grid: the grid leaves composition for a frame while the list
    // reloads after the player closes, and its own state would start over at the top.
    val gridState = key(service.current, listKey) { rememberLazyGridState() }
    // The tile last played or opened, focused again when this screen comes back (TV).
    var lastActivated by rememberSaveable { mutableStateOf<String?>(null) }
    val actions = remember(vm, nav) {
        object : VideoActions {
            override fun play(row: VideoRow) {
                lastActivated = row.tileKey()
                nav.play(row)
            }
            override fun menu(row: VideoRow) {
                lastActivated = row.tileKey()
                menuFor = row
            }
            override fun prefetch(row: VideoRow) = vm.prefetch(row)
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = title,
            status = refresh?.let(::refreshStatus) ?: status,
            actions = {
                headerActions()
                // Phones pick how dense the list is (decision 36); Shorts have one shape.
                if (!isTv && !portrait && content == null) {
                    IconButton(onClick = layoutVm::next) { Icon(layout.icon(), "Layout: ${layout.label}. Change") }
                }
                if (!isTv && search) IconButton(onClick = nav.search) { Icon(Icons.Filled.Search, "Search") }
                if (refresh != null && isTv) {
                    SecondaryButton("Refresh", vm::refreshNow, icon = Icons.Filled.Refresh, enabled = !refresh.running)
                }
            },
        )
        if (serviceBar) ServiceBar(service, vm::selectService, nav.signIn)
        subHeader?.invoke()
        val loadedEmpty = items.itemCount == 0 && items.loadState.refresh is LoadState.NotLoading
        val body: @Composable () -> Unit = {
            if (content != null) {
                content()
            } else if (loadedEmpty) {
                if (footer == null) {
                    empty()
                } else {
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.weight(1f)) { empty() }
                        Box(Modifier.padding(bottom = listEnd())) { footer() }
                    }
                }
            } else {
                VideoGrid(
                    items,
                    actions,
                    portrait = portrait,
                    showChannel = showChannel,
                    state = gridState,
                    restoreFocusKey = lastActivated.takeIf { isTv },
                    footer = footer,
                    layout = layout,
                    focusFirst = focusFirst && isTv,
                )
            }
        }
        if (refresh != null && !isTv) {
            PullToRefreshBox(isRefreshing = refresh.running, onRefresh = vm::refreshNow, modifier = Modifier.fillMaxSize()) { body() }
        } else {
            body()
        }
    }

    menuFor?.let { row ->
        VideoMenuDialog(
            row = row,
            actions = VideoMenuActions(
                play = { nav.play(row) },
                toggleWatchLater = { vm.toggleWatchLater(row) },
                toggleWatched = { vm.toggleWatched(row) },
                toggleFavorite = { playlists.toggleFavorite(row, vm::marksChanged) },
                saveToPlaylist = { playlists.open(row) },
                removeFromPlaylist = inPlaylist?.let { id -> { playlists.remove(row, id) } },
                openChannel = if (channelLink) ({ nav.openChannel(row) }) else null,
                comments = if (commentsGate.offers(row.source)) ({ nav.comments(row) }) else null,
                download = downloads.menu(row.source, row.remoteId, row.title),
                playOn = nav.playOn?.takeIf { row.kind != VideoKind.SHORT.name }?.let { send -> { send(row) } },
            ),
            onDismiss = { menuFor = null },
        )
    }
    DownloadSheetHost(downloads)
    SaveSheetHost(playlists, onClosed = vm::marksChanged)
}

/** What each layout looks like, for its button. */
internal fun VideoLayout.icon() = when (this) {
    VideoLayout.LARGE -> Icons.Filled.ViewAgenda
    VideoLayout.GRID -> Icons.Filled.GridView
    VideoLayout.LIST -> Icons.AutoMirrored.Filled.ViewList
}

internal fun refreshStatus(s: RefreshState): String? = when {
    s.running -> "Refreshing ${s.done} of ${s.total} channels…"
    s.blocked != null -> "Stopped: ${s.blocked}"
    s.finishedAt != null && s.failedChannels > 0 -> "Updated ${relativeTime(s.finishedAt).lowercase()} · ${s.failedChannels} channels failed"
    s.finishedAt != null -> "Updated ${relativeTime(s.finishedAt).lowercase()}"
    else -> null
}
