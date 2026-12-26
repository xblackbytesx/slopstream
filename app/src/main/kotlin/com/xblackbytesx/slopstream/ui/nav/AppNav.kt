package com.xblackbytesx.slopstream.ui.nav

import androidx.compose.runtime.setValue
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.xblackbytesx.slopstream.ui.components.Dock
import com.xblackbytesx.slopstream.ui.components.DockTab
import com.xblackbytesx.slopstream.ui.components.LocalDockInset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import com.xblackbytesx.slopstream.ui.components.LocalTvChrome
import com.xblackbytesx.slopstream.ui.components.TvChrome
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.toRoute
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.core.VideoKind
import com.xblackbytesx.slopstream.data.ServiceState
import com.xblackbytesx.slopstream.data.Services
import com.xblackbytesx.slopstream.ui.accounts.SignInScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import com.xblackbytesx.slopstream.data.remote.RemoteCommand
import com.xblackbytesx.slopstream.data.remote.RemoteReceiver
import com.xblackbytesx.slopstream.ui.remote.PlayOnDialog
import com.xblackbytesx.slopstream.ui.remote.PlayOnRequest
import com.xblackbytesx.slopstream.ui.remote.PlayOnViewModel
import com.xblackbytesx.slopstream.ui.remote.RemoteScreen
import com.xblackbytesx.slopstream.ui.remote.toRemoteItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import com.xblackbytesx.slopstream.data.db.VideoRow
import com.xblackbytesx.slopstream.ui.comments.CommentsScreen
import com.xblackbytesx.slopstream.ui.downloads.DownloadActions
import com.xblackbytesx.slopstream.ui.downloads.DownloadsScreen
import com.xblackbytesx.slopstream.ui.downloads.LocalDownloadStates
import com.xblackbytesx.slopstream.ui.feed.ChannelScreen
import com.xblackbytesx.slopstream.ui.feed.HistoryScreen
import com.xblackbytesx.slopstream.ui.feed.ListNav
import com.xblackbytesx.slopstream.ui.feed.ShortsScreen
import com.xblackbytesx.slopstream.ui.feed.VideosScreen
import com.xblackbytesx.slopstream.ui.feed.WatchLaterScreen
import com.xblackbytesx.slopstream.ui.playlists.ChannelPlaylistScreen
import com.xblackbytesx.slopstream.ui.playlists.OwnPlaylistScreen
import com.xblackbytesx.slopstream.ui.playlists.PlaylistsScreen
import com.xblackbytesx.slopstream.ui.player.MiniPlayer
import com.xblackbytesx.slopstream.ui.player.MiniPlayerViewModel
import com.xblackbytesx.slopstream.ui.player.PlayerScreen
import com.xblackbytesx.slopstream.ui.player.ShortsPlayerScreen
import com.xblackbytesx.slopstream.ui.search.SearchNav
import com.xblackbytesx.slopstream.ui.search.SearchScreen
import com.xblackbytesx.slopstream.ui.settings.DeviceCheckScreen
import com.xblackbytesx.slopstream.ui.settings.ExtractorLogScreen
import com.xblackbytesx.slopstream.ui.settings.PlaybackLogScreen
import com.xblackbytesx.slopstream.ui.settings.SettingsScreen
import com.xblackbytesx.slopstream.ui.settings.SyncConnectScreen
import com.xblackbytesx.slopstream.ui.subscriptions.AddChannelScreen
import com.xblackbytesx.slopstream.ui.subscriptions.ImportScreen
import com.xblackbytesx.slopstream.ui.subscriptions.SubscriptionsScreen
import com.xblackbytesx.slopstream.ui.theme.LocalIsTv
import com.xblackbytesx.slopstream.ui.theme.Palette
import kotlin.reflect.KClass

/**
 * [tvOnly]: phones reach it from a screen instead (Search from the headers, Playlists, History
 * and Downloads from Watch later), keeping the bottom bar at five. On TV every screen worth going
 * back to is one press away on the rail.
 */
private data class TopLevel(val route: Any, val type: KClass<*>, val label: String, val icon: ImageVector, val tvOnly: Boolean = false)

private val TOP_LEVEL = listOf(
    TopLevel(SearchRoute, SearchRoute::class, "Search", Icons.Filled.Search, tvOnly = true),
    TopLevel(VideosRoute, VideosRoute::class, "Videos", Icons.Filled.VideoLibrary),
    TopLevel(ShortsRoute, ShortsRoute::class, "Shorts", Icons.Filled.Slideshow),
    TopLevel(WatchLaterRoute, WatchLaterRoute::class, "Watch later", Icons.Filled.WatchLater),
    TopLevel(PlaylistsRoute, PlaylistsRoute::class, "Playlists", Icons.AutoMirrored.Filled.PlaylistPlay, tvOnly = true),
    TopLevel(HistoryRoute, HistoryRoute::class, "History", Icons.Filled.History, tvOnly = true),
    TopLevel(DownloadsRoute, DownloadsRoute::class, "Downloads", Icons.Filled.Download, tvOnly = true),
    TopLevel(SubscriptionsRoute, SubscriptionsRoute::class, "Subscriptions", Icons.Filled.Subscriptions),
    TopLevel(SettingsRoute, SettingsRoute::class, "Settings", Icons.Filled.Settings),
)

/** [fromChannel]: a Short opened on its channel's page swipes through that channel's Shorts. */
fun NavHostController.play(row: VideoRow, fromChannel: Boolean = false) {
    if (row.kind == VideoKind.SHORT.name) {
        navigate(ShortsPlayerRoute(row.source, row.remoteId, row.channelId.takeIf { fromChannel }))
    }
    else navigate(PlayerRoute(row.source, row.remoteId, row.title, row.channelName))
}

/**
 * What the chrome needs from the service shown (Floatplane has no Shorts screen), and on a TV
 * the videos sent to it from another device (decision 28).
 */
@HiltViewModel
class ChromeViewModel @Inject constructor(services: Services, receiver: RemoteReceiver) : ViewModel() {
    val service: StateFlow<ServiceState> = services.state
    val remotePlays: Flow<RemoteCommand> = receiver.plays
}

@Composable
fun AppNav(
    nav: NavHostController,
    startDestination: Any,
    enterPip: () -> Unit,
    chrome: ChromeViewModel = hiltViewModel(),
    downloads: DownloadActions = hiltViewModel(),
    mini: MiniPlayerViewModel = hiltViewModel(),
    playOnVm: PlayOnViewModel = hiltViewModel(),
) {
    val entry by nav.currentBackStackEntryAsState()
    val downloadStates by downloads.states.collectAsStateWithLifecycle()
    val miniEngine by mini.current.collectAsStateWithLifecycle()
    val destination = entry?.destination
    val current = TOP_LEVEL.firstOrNull { t -> destination?.hasRoute(t.type) == true }
    val service by chrome.service.collectAsStateWithLifecycle()
    val hasShorts = service.capabilities.hasShorts
    val canPlayOn by playOnVm.available.collectAsStateWithLifecycle()
    var playOn by remember { mutableStateOf<PlayOnRequest?>(null) }
    val sendRow: ((VideoRow) -> Unit)? = if (canPlayOn) ({ row -> playOn = PlayOnRequest(row.toRemoteItem()) }) else null
    val showChrome = destination != null && listOf(
        PlayerRoute::class, ShortsPlayerRoute::class, DeviceCheckRoute::class,
    ).none { destination.hasRoute(it) }

    fun goTop(t: TopLevel) = nav.navigate(t.route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    // Switching to a service without Shorts while on Shorts lands on its Videos.
    LaunchedEffect(hasShorts, current) {
        if (!hasShorts && current?.route == ShortsRoute) goTop(TOP_LEVEL.first { it.route == VideosRoute })
    }

    // A video sent to this TV: its player, in place of one already open.
    LaunchedEffect(Unit) {
        chrome.remotePlays.collect { c ->
            val i = c.item ?: return@collect
            nav.navigate(PlayerRoute(i.source, i.videoId, i.title, i.channelName, remote = c.session, startMs = c.positionMs ?: 0, guest = c.guest)) {
                popUpTo<PlayerRoute> { inclusive = true }
            }
        }
    }

    val signIn: (SourceKey) -> Unit = { nav.navigate(SignInRoute(it.id)) }
    val listNav = ListNav(
        play = { nav.play(it) },
        openChannel = { nav.navigate(ChannelRoute(it.source, it.channelId, it.channelName)) },
        addChannel = { nav.navigate(AddChannelRoute()) },
        import = { nav.navigate(ImportRoute) },
        search = { goTop(TOP_LEVEL.first { it.route == SearchRoute }) },
        history = { nav.navigate(HistoryRoute) },
        downloads = { nav.navigate(DownloadsRoute) },
        playlists = { nav.navigate(PlaylistsRoute) },
        comments = { nav.navigate(CommentsRoute(it.source, it.remoteId, it.title)) },
        signIn = signIn,
        playOn = sendRow,
    )

    val host: @Composable (Modifier) -> Unit = { modifier ->
        NavHost(nav, startDestination = startDestination, modifier = modifier) {
            composable<SearchRoute> {
                SearchScreen(
                    SearchNav(
                        play = { nav.play(it) },
                        playDirect = { nav.navigate(PlayerRoute(it.source, it.remoteId, it.title, it.channelName)) },
                        openChannel = listNav.openChannel,
                        openFollowed = { nav.navigate(ChannelRoute(it.source.id, it.remoteId, it.name)) },
                        signIn = signIn,
                        comments = listNav.comments,
                        playOn = sendRow,
                    ),
                )
            }
            composable<VideosRoute> { VideosScreen(listNav) }
            composable<ShortsRoute> { ShortsScreen(listNav) }
            composable<WatchLaterRoute> { WatchLaterScreen(listNav) }
            composable<PlaylistsRoute> {
                PlaylistsScreen(open = { source, c -> nav.navigate(OwnPlaylistRoute(source.id, c.id, c.title)) }, signIn = signIn)
            }
            composable<OwnPlaylistRoute> { OwnPlaylistScreen(listNav, onGone = { nav.popBackStack() }) }
            composable<ChannelPlaylistRoute> { ChannelPlaylistScreen(listNav) }
            composable<HistoryRoute> { HistoryScreen(listNav) }
            composable<DownloadsRoute> { DownloadsScreen(play = { nav.navigate(PlayerRoute(it.source, it.remoteId, it.title, it.channelName)) }) }
            composable<CommentsRoute> { CommentsScreen() }
            composable<SubscriptionsRoute> {
                SubscriptionsScreen(
                    openChannel = { nav.navigate(ChannelRoute(it.source, it.remoteId, it.name)) },
                    addChannel = { nav.navigate(AddChannelRoute()) },
                    import = { nav.navigate(ImportRoute) },
                    search = listNav.search,
                    signIn = signIn,
                )
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    runDeviceCheck = { nav.navigate(DeviceCheckRoute(firstRun = false)) },
                    signIn = signIn,
                    connectSync = { nav.navigate(SyncConnectRoute) },
                    openExtractorLog = { nav.navigate(ExtractorLogRoute) },
                    openPlaybackLog = { nav.navigate(PlaybackLogRoute) },
                )
            }
            composable<ExtractorLogRoute> { ExtractorLogScreen() }
            composable<PlaybackLogRoute> { PlaybackLogScreen() }
            composable<SignInRoute> { SignInScreen(onDone = { nav.popBackStack() }) }
            composable<SyncConnectRoute> { SyncConnectScreen(onDone = { nav.popBackStack() }) }
            composable<AddChannelRoute> { AddChannelScreen() }
            composable<ImportRoute> { ImportScreen() }
            composable<ChannelRoute> {
                ChannelScreen(
                    listNav.copy(play = { nav.play(it, fromChannel = true) }),
                    onUnsubscribed = { nav.popBackStack() },
                    openPlaylist = { p, channel -> nav.navigate(ChannelPlaylistRoute(p.source.id, p.remoteId, p.title, channel)) },
                )
            }
            composable<PlayerRoute> {
                PlayerScreen(
                    onBack = { nav.popBackStack() },
                    enterPip = enterPip,
                    onPlayOn = if (canPlayOn) ({ playOn = it }) else null,
                    // In place of the player: kept under the channel, it would play on unseen.
                    onChannel = { source, id, name ->
                        nav.popBackStack()
                        // Opened from that channel's page: back to it, not a second copy.
                        val under = nav.currentBackStackEntry
                        val same = under?.destination?.hasRoute(ChannelRoute::class) == true &&
                            under.toRoute<ChannelRoute>().let { it.source == source && it.channelId == id }
                        if (!same) nav.navigate(ChannelRoute(source, id, name))
                    },
                )
            }
            composable<RemoteRoute> { RemoteScreen(onBack = { nav.popBackStack() }) }
            composable<ShortsPlayerRoute> { ShortsPlayerScreen(onBack = { nav.popBackStack() }, enterPip = enterPip) }
            composable<DeviceCheckRoute> { e ->
                val firstRun = e.toRoute<DeviceCheckRoute>().firstRun
                DeviceCheckScreen(firstRun, onDone = {
                    if (firstRun) nav.navigate(VideosRoute) { popUpTo(0) { inclusive = true } } else nav.popBackStack()
                })
            }
        }
    }

    // One place in the tree for the NavHost, player or not: composing it elsewhere for the
    // player rebuilt it, and the list screens lost the tile to focus on the way back.
    CompositionLocalProvider(LocalDownloadStates provides downloadStates) {
        AppChrome(
            current = TOP_LEVEL.indexOf(current),
            onSelect = { goTop(TOP_LEVEL[it]) },
            hasShorts = hasShorts,
            showNav = showChrome,
            miniPlayer = {
                miniEngine?.let { engine ->
                    MiniPlayer(
                        engine,
                        onOpen = { source, videoId, title, channel -> nav.navigate(PlayerRoute(source, videoId, title, channel)) },
                        onClose = mini::close,
                    )
                }
            },
            content = host,
        )
    }

    playOn?.let { request ->
        PlayOnDialog(
            request = request,
            vm = playOnVm,
            onDismiss = { playOn = null },
            onSent = { target ->
                playOn = null
                // Sent from the player: it carries on there, so this one closes.
                if (request.fromPlayer) nav.popBackStack()
                nav.navigate(RemoteRoute(target.id, target.name))
            },
            onRemote = { target ->
                playOn = null
                nav.navigate(RemoteRoute(target.id, target.name))
            },
        )
    }
}

/**
 * The navigation around top-level screens: a left rail on TV, the dock on touch devices
 * (decision 36).
 * Stateless, so screenshot tests render it with fake content. [current] indexes the top-level
 * destinations (-1 for none). [showNav] false (the player) hides the navigation, never the
 * content's place in the tree: [content] keeps its state either way.
 */
@Composable
fun AppChrome(
    current: Int,
    onSelect: (Int) -> Unit,
    hasShorts: Boolean = true,
    showNav: Boolean = true,
    /** The mini player, under the screens and over the bottom bar; shown with the navigation. */
    miniPlayer: @Composable () -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    val selected = TOP_LEVEL.getOrNull(current)
    val shown = TOP_LEVEL.filter { hasShorts || it.route != ShortsRoute }
    if (LocalIsTv.current) {
        val rail = remember { TOP_LEVEL.associateWith { FocusRequester() } }
        var railFocused by remember { mutableStateOf(false) }
        val home = TOP_LEVEL.first { it.route == VideosRoute }
        val focusRail: () -> Unit = { selected?.let { runCatching { rail.getValue(it).requestFocus() } } }
        val chrome = if (showNav) TvChrome(railFocused, topLevel = selected != null, focusRail) else null
        Row(Modifier.fillMaxSize().background(Palette.Background)) {
            if (showNav) {
                TvRail(shown, selected, rail, onFocused = { railFocused = it }) { onSelect(TOP_LEVEL.indexOf(it)) }
            }
            // Right from the rail goes back to what had focus here (the tile you left), not to
            // whatever lines up with the rail item.
            Column(Modifier.weight(1f).fillMaxHeight().focusRestorer().focusGroup()) {
                CompositionLocalProvider(LocalTvChrome provides chrome) {
                    content(Modifier.weight(1f).fillMaxWidth())
                }
                if (showNav) miniPlayer()
            }
        }
        // Back on a top-level screen: onto the rail; on the rail, to Videos; on Videos' rail
        // item, out of the app (no handler left). Composed after the NavHost, whose own Back
        // (popping to Videos) it overrides; a scrolled list's TvBackLadder, composed later
        // still, goes to the top first.
        BackHandler(enabled = showNav && selected != null && (!railFocused || selected != home)) {
            if (!railFocused) {
                focusRail()
            } else {
                onSelect(TOP_LEVEL.indexOf(home))
                runCatching { rail.getValue(home).requestFocus() }
            }
        }
    } else {
        val density = LocalDensity.current
        var dockHeight by remember { mutableStateOf(0.dp) }
        val tabs = shown.filterNot { it.tvOnly }
        Box(Modifier.fillMaxSize().background(Palette.Background)) {
            if (showNav) TopWash()
            // The screens keep clear of the status bar and run under the dock, which they
            // clear with listEnd(); the player draws edge to edge.
            val inner = if (showNav) {
                Modifier.fillMaxSize().windowInsetsPadding(
                    WindowInsets.statusBars.union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
                )
            } else {
                Modifier.fillMaxSize()
            }
            CompositionLocalProvider(LocalDockInset provides if (showNav) dockHeight else 0.dp) { content(inner) }
            if (showNav) {
                Dock(
                    tabs = tabs.map { DockTab(it.label, it.icon) },
                    selected = tabs.indexOf(selected),
                    onSelect = { onSelect(TOP_LEVEL.indexOf(tabs[it])) },
                    modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { dockHeight = with(density) { it.height.toDp() } },
                    above = miniPlayer,
                )
            }
        }
    }
}

/**
 * The accent's glow at the top of the phone's screens (decision 36), from the status bar down,
 * fading into the page: a hint of the brand behind the title, as the server's website has.
 * Fixed: the lists scroll over it.
 */
@Composable
private fun TopWash() {
    Box(
        Modifier.fillMaxWidth().height(320.dp).background(
            Brush.verticalGradient(listOf(Palette.Accent.copy(alpha = 0.13f), Palette.Accent.copy(alpha = 0.04f), Color.Transparent)),
        ),
    )
}

/**
 * Icons only until the rail takes focus, then it widens to show labels. Focus coming in from
 * the screen lands on the screen's own item, wherever the remote left the screen.
 */
@Composable
private fun TvRail(
    items: List<TopLevel>,
    current: TopLevel?,
    requesters: Map<TopLevel, FocusRequester>,
    onFocused: (Boolean) -> Unit,
    onSelect: (TopLevel) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxHeight()
            .width(if (expanded) 220.dp else 80.dp)
            .animateContentSize()
            .background(Palette.Surface)
            .onFocusChanged { expanded = it.hasFocus; onFocused(it.hasFocus) }
            .focusProperties {
                onEnter = { current?.let { requesters[it] }?.let { runCatching { it.requestFocus() } } }
            }
            .focusGroup()
            // Nine items fit 540 dp (a 1080p TV).
            .padding(vertical = 16.dp, horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            if (expanded) "Slopstream" else "S",
            style = MaterialTheme.typography.titleLarge,
            color = Palette.Accent,
            modifier = Modifier.padding(start = 14.dp, bottom = 12.dp),
            maxLines = 1,
        )
        items.forEach { t ->
            RailItem(t, selected = t == current, expanded = expanded, Modifier.focusRequester(requesters.getValue(t))) { onSelect(t) }
        }
    }
}

@Composable
private fun RailItem(t: TopLevel, selected: Boolean, expanded: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val bg = when {
        focused -> Palette.Accent
        selected -> Palette.SurfaceHigh
        else -> Palette.Surface
    }
    val fg = when {
        focused -> Palette.OnAccent
        selected -> Palette.Accent
        else -> Palette.TextDim
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(t.icon, t.label, tint = fg, modifier = Modifier.size(24.dp))
        if (expanded) {
            Spacer(Modifier.width(14.dp))
            Text(t.label, color = fg, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        }
    }
}
