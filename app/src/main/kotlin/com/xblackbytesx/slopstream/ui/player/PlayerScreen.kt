package com.xblackbytesx.slopstream.ui.player

import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import android.content.res.Configuration
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.xblackbytesx.slopstream.core.VideoKind
import com.xblackbytesx.slopstream.core.playback.PlaybackPlan
import com.xblackbytesx.slopstream.core.playback.chosenQuality
import com.xblackbytesx.slopstream.core.playback.qualityOptions
import com.xblackbytesx.slopstream.data.remote.RemoteItem
import com.xblackbytesx.slopstream.playback.EngineState
import com.xblackbytesx.slopstream.playback.FrameRateMatcher
import com.xblackbytesx.slopstream.playback.PlayerEngine
import com.xblackbytesx.slopstream.playback.PlayerSession
import com.xblackbytesx.slopstream.ui.comments.compact
import com.xblackbytesx.slopstream.ui.comments.CommentsLoader
import com.xblackbytesx.slopstream.ui.components.ListRow
import com.xblackbytesx.slopstream.ui.components.MenuItem
import com.xblackbytesx.slopstream.ui.components.PrimaryButton
import com.xblackbytesx.slopstream.ui.components.SecondaryButton
import com.xblackbytesx.slopstream.ui.components.formatPosition
import com.xblackbytesx.slopstream.ui.components.shareAction
import com.xblackbytesx.slopstream.ui.components.relativeTime
import com.xblackbytesx.slopstream.ui.downloads.DownloadActions
import com.xblackbytesx.slopstream.ui.downloads.DownloadMenu
import com.xblackbytesx.slopstream.ui.downloads.DownloadSheetHost
import com.xblackbytesx.slopstream.ui.playlists.PlaylistActions
import com.xblackbytesx.slopstream.ui.playlists.SaveSheetHost
import com.xblackbytesx.slopstream.ui.remote.PlayOnRequest
import com.xblackbytesx.slopstream.ui.theme.LocalIsTv
import com.xblackbytesx.slopstream.ui.theme.Palette
import java.io.File
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    enterPip: () -> Unit,
    /** Null without a sync server: Play on among the extras (decision 28). */
    onPlayOn: ((PlayOnRequest) -> Unit)? = null,
    /** Leaves the player for the video's channel page (source, channel id, name). */
    onChannel: ((String, String, String) -> Unit)? = null,
    vm: PlayerViewModel = hiltViewModel(),
    downloads: DownloadActions = hiltViewModel(),
    playlists: PlaylistActions = hiltViewModel(),
) {
    val state by vm.engine.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    // Read so the menu follows the download as it starts, finishes or goes.
    val downloadStates by downloads.states.collectAsStateWithLifecycle()
    val title = (state.plan?.title ?: vm.route.title).ifBlank { "Loading…" }
    val row by vm.row.collectAsStateWithLifecycle()
    val published = row?.takeUnless { it.dateUnknown }?.let { relativeTime(it.publishedAt, approximate = it.dateApproximate) }
    val live = (state.plan as? PlaybackPlan.Manifest)?.live == true
    val download = remember(downloadStates, live, title) {
        if (live) null else downloads.menu(vm.route.source, vm.route.videoId, title)
    }
    // Stop on the sender's remote closes a video sent to this TV.
    vm.remote?.let { link -> LaunchedEffect(link) { link.stop.collect { onBack() } } }
    // Carries on there from here; not for a video this TV was sent itself.
    val playOn = onPlayOn?.takeIf { vm.route.remote == null }?.let { send ->
        {
            val player = vm.engine.player
            player.pause()
            val item = RemoteItem(
                source = vm.route.source,
                videoId = vm.route.videoId,
                title = state.plan?.title ?: vm.route.title,
                channelName = vm.route.channelName,
                kind = if (live) VideoKind.LIVE.name else null,
            )
            send(PlayOnRequest(item, startMs = if (live) 0 else player.currentPosition, fromPlayer = true))
        }
    }
    // They need to know the video (its row); none of them for one sent to this TV.
    val own = row?.takeIf { vm.route.remote == null }
    val channel = own?.takeIf { it.channelId.isNotBlank() && vm.channelKnown }?.let { r -> onChannel?.let { go -> { go(r.source, r.channelId, r.channelName) } } }
    val watchLater = own?.let { WatchLaterToggle(saved = it.inWatchLater, toggle = vm::toggleWatchLater) }
    PlayerChrome(
        engine = vm.engine,
        state = state,
        title = title,
        subtitle = vm.route.channelName,
        matchFrameRate = settings?.matchFrameRate == true,
        onBack = onBack,
        enterPip = enterPip,
        comments = vm.comments.takeIf { settings?.showComments == true },
        published = published,
        download = download,
        onPlayOn = playOn,
        onChannel = channel,
        watchLater = watchLater,
        onSaveToPlaylist = own?.let { r -> { playlists.open(r) } },
    )
    DownloadSheetHost(downloads)
    SaveSheetHost(playlists)
}

/** Watch later from the player: [saved] says which way [toggle] goes. */
data class WatchLaterToggle(val saved: Boolean, val toggle: () -> Unit)

/** One of the player's extras: a pill in the TV action row, an item under More on phones. */
internal data class PlayerAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/**
 * The video surface plus everything drawn over it. Remote: OK plays/pauses, left/right seek
 * (faster the longer you hold), up/down reveal the controls, back hides them, then leaves.
 * Touch: tap toggles controls, double-tap the sides to seek; on phones in landscape a tap in the
 * middle third pauses or resumes, and a swipe up or down on the left half sets brightness and
 * on the right half volume (not in Shorts, whose pager swipes vertically).
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerChrome(
    engine: PlayerEngine,
    state: EngineState,
    title: String,
    subtitle: String,
    matchFrameRate: Boolean,
    onBack: () -> Unit,
    enterPip: () -> Unit,
    portraitShorts: Boolean = false,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    /** Non-null: Comments among the extras, and its tab in the side panel. */
    comments: CommentsLoader? = null,
    /** When it came out, as worded on its tile, for the Description tab. */
    published: String? = null,
    /** Non-null: Download (or cancel, remove) among the extras. */
    download: DownloadMenu? = null,
    /** Non-null: Play on among the extras (decision 28). */
    onPlayOn: (() -> Unit)? = null,
    /** Non-null: go to the video's channel (the player closes). */
    onChannel: (() -> Unit)? = null,
    /** Non-null: add to or remove from Watch later. */
    watchLater: WatchLaterToggle? = null,
    /** Non-null: "Save to playlist", with Favorite videos in it (decision 39). */
    onSaveToPlaylist: (() -> Unit)? = null,
) {
    val isTv = LocalIsTv.current
    // The side panel and its tab; null while it is shut.
    var panel by remember { mutableStateOf<PanelTab?>(null) }
    var showMore by remember { mutableStateOf(false) }
    val player = engine.player
    val inPip by PlayerSession.inPip.collectAsStateWithLifecycle()
    var visible by remember { mutableStateOf(true) }
    var lastInteraction by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var rootFocused by remember { mutableStateOf(false) }
    var showQuality by remember { mutableStateOf(false) }
    val rootFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val swipe = rememberSwipeAdjust()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val swipeEnabled = !isTv && landscape && !portraitShorts && !inPip && panel == null
    // Phones in landscape, like the swipes beside it: a tap in the middle pauses or resumes.
    val tapPauses = !isTv && landscape && !portraitShorts && !inPip
    val localPlan = state.plan as? PlaybackPlan.Local
    // An audio download plays like a podcast: controls stay up, the screen may sleep, no PiP.
    val audioOnly = localPlan?.audioOnly == true
    val hasDescription = state.plan?.details?.description?.isNotBlank() == true

    val share = shareAction(state.source, state.videoId, title, short = portraitShorts)

    // Everything beyond play, pause and seek. On TV a row of labelled pills under the
    // transport (Down from Play), so every one is a press or two away; on phones under More.
    val extras = buildList {
        if (audioOnly) add(PlayerAction(Icons.Filled.OndemandVideo, "Watch the video (streams it)", engine::streamVideo))
        if (hasDescription) add(PlayerAction(Icons.Filled.Description, "Description") { panel = PanelTab.DESCRIPTION })
        if (comments != null) add(PlayerAction(Icons.AutoMirrored.Filled.Comment, "Comments") { panel = PanelTab.COMMENTS })
        onChannel?.let { add(PlayerAction(Icons.Filled.AccountCircle, "Channel", it)) }
        watchLater?.let {
            if (it.saved) add(PlayerAction(Icons.Filled.WatchLater, "In Watch later", it.toggle))
            else add(PlayerAction(Icons.Outlined.WatchLater, "Watch later", it.toggle))
        }
        onSaveToPlaylist?.let { add(PlayerAction(Icons.AutoMirrored.Filled.PlaylistAdd, "Save to playlist", it)) }
        download?.let { add(PlayerAction(it.icon, it.label, it.onClick)) }
        share?.let { add(PlayerAction(Icons.Filled.Share, "Share", it)) }
        onPlayOn?.let { add(PlayerAction(Icons.Filled.Cast, "Play on…", it)) }
    }
    val qualityLabel = state.plan?.takeIf { it.qualityOptions.size > 1 }?.let { it.chosenQuality?.label ?: "Quality" }
    val tvActions = if (isTv) {
        listOfNotNull(qualityLabel?.let { PlayerAction(Icons.Filled.HighQuality, it) { showQuality = true } }) + extras
    } else {
        null
    }

    fun poke() { lastInteraction = System.currentTimeMillis(); visible = true }
    fun togglePlay() { if (player.isPlaying) player.pause() else { if (player.playbackState == Player.STATE_ENDED) player.seekTo(0); player.play() }; poke() }
    fun seekBy(ms: Long) {
        val duration = player.duration.takeIf { it != C.TIME_UNSET } ?: return
        player.seekTo((player.currentPosition + ms).coerceIn(0, duration))
        poke()
    }

    ImmersiveMode()
    FrameRateEffect(enabled = isTv && matchFrameRate, fps = state.frameRate)
    PipSessionEffect(state, pip = !audioOnly)

    LaunchedEffect(visible, state.playing, lastInteraction, audioOnly, panel) {
        if (visible && state.playing && !audioOnly) {
            delay(4_000)
            visible = false
            // Never out of the side panel: the remote stays there until Back closes it.
            if (panel == null) runCatching { rootFocus.requestFocus() }
        }
    }
    LaunchedEffect(Unit) { runCatching { rootFocus.requestFocus() } }

    BackHandler(enabled = visible && !rootFocused) {
        visible = false
        runCatching { rootFocus.requestFocus() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .onFocusChanged { rootFocused = it.isFocused }
            .focusable()
            .onPreviewKeyEvent { e -> handleKey(e, rootFocused, ::togglePlay, ::seekBy, ::poke, playFocus, onPrevious, onNext) }
            .pointerInput(tapPauses) {
                detectTapGestures(
                    onTap = { o ->
                        when {
                            // The middle third pauses and resumes (and shows the controls).
                            tapPauses && o.x > size.width / 3f && o.x < size.width * 2f / 3f -> togglePlay()
                            visible -> visible = false
                            else -> poke()
                        }
                    },
                    onDoubleTap = { o ->
                        when {
                            o.x < size.width / 3f -> seekBy(-10_000)
                            o.x > size.width * 2f / 3f -> seekBy(10_000)
                            else -> togglePlay()
                        }
                    },
                )
            }
            .swipeAdjust(swipe, swipeEnabled),
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    useController = false
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    keepScreenOn = true
                    isFocusable = false
                }
            },
            update = {
                it.player = player
                // Only while it plays (or is about to): a paused or finished video lets the
                // screen sleep and the screensaver come (decision 29).
                it.keepScreenOn = !audioOnly && (state.playing || state.resolving || (state.buffering && !state.ended))
            },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )

        if (audioOnly) {
            AsyncImage(
                model = localPlan.artworkPath?.let(::File),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.Center).fillMaxWidth(0.6f).aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)),
            )
        }

        if (state.resolving || (state.buffering && !state.ended)) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(48.dp), color = Palette.Accent, strokeWidth = 3.dp)
        }

        SwipeAdjustIndicator(swipe, Modifier.align(Alignment.Center))

        if (!inPip) {
            // On TV the side panel covers where the controls sit; Down there must not reach them.
            val controlsShown = (visible || state.ended || state.error != null) && !(isTv && panel != null)
            AnimatedVisibility(visible = controlsShown, enter = fadeIn(), exit = fadeOut()) {
                Controls(
                    engine = engine,
                    state = state,
                    title = title,
                    subtitle = subtitle,
                    playFocus = playFocus,
                    onBack = onBack,
                    onTogglePlay = ::togglePlay,
                    onSeek = ::seekBy,
                    onQuality = { showQuality = true },
                    onMore = if (!isTv && extras.isNotEmpty()) ({ showMore = true }) else null,
                    tvActions = tvActions,
                    onPip = if (!isTv) enterPip else null,
                    onInteract = ::poke,
                    compact = portraitShorts,
                )
            }
        }

        val open = panel
        if (open != null && !inPip) {
            val plan = state.plan
            val lines = remember(plan?.details, plan?.durationSec) {
                DescriptionText.lines(plan?.details?.description.orEmpty(), plan?.durationSec ?: 0)
            }
            val meta = listOfNotNull(
                subtitle.takeIf { it.isNotBlank() },
                published,
                plan?.details?.views?.let { "${compact(it)} ${if (it == 1L) "view" else "views"}" },
            ).joinToString(" · ")
            VideoPanel(
                tab = open,
                onTab = { panel = it },
                header = PanelHeader(title, meta),
                description = lines,
                comments = comments,
                isTv = isTv,
                onSeek = { ms ->
                    player.seekTo(ms)
                    if (!player.isPlaying) player.play()
                },
                onClose = {
                    panel = null
                    runCatching { rootFocus.requestFocus() }
                },
                modifier = Modifier.align(if (isTv) Alignment.CenterEnd else Alignment.BottomCenter),
            )
        }

        state.error?.let { msg ->
            Column(
                Modifier.align(Alignment.Center).widthIn(max = 520.dp).background(Palette.Surface, RoundedCornerShape(16.dp)).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Can't play this video", style = MaterialTheme.typography.titleMedium)
                Text(msg, color = Palette.TextDim, style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("Try again", engine::retry)
                    SecondaryButton("Back", onBack)
                }
            }
        }
    }

    // Declared last, so Back closes the panel before anything else.
    BackHandler(enabled = panel != null) {
        panel = null
        runCatching { rootFocus.requestFocus() }
    }

    if (showMore) MoreDialog(extras, onDismiss = { showMore = false })

    if (showQuality) {
        state.plan?.takeIf { it.qualityOptions.size > 1 }?.let { plan ->
            QualityDialog(plan, onPick = { engine.selectVideo(it); showQuality = false }, onDismiss = { showQuality = false })
        }
    }
}

private fun handleKey(
    e: KeyEvent,
    rootFocused: Boolean,
    togglePlay: () -> Unit,
    seekBy: (Long) -> Unit,
    poke: () -> Unit,
    playFocus: FocusRequester,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    val repeat = e.nativeKeyEvent.repeatCount
    // Hold to seek faster: 10 s steps, then 30 s, then a minute.
    val step = when { repeat < 3 -> 10_000L; repeat < 12 -> 30_000L; else -> 60_000L }
    when (e.key) {
        Key.MediaPlayPause -> { togglePlay(); return true }
        Key.MediaFastForward -> { seekBy(step); return true }
        Key.MediaRewind -> { seekBy(-step); return true }
        Key.MediaNext -> { onNext?.invoke(); return onNext != null }
        Key.MediaPrevious -> { onPrevious?.invoke(); return onPrevious != null }
    }
    if (!rootFocused) return false
    return when (e.key) {
        Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Spacebar -> { if (repeat == 0) togglePlay(); true }
        Key.DirectionLeft -> { seekBy(-step); true }
        Key.DirectionRight -> { seekBy(step); true }
        Key.DirectionUp -> {
            if (onPrevious != null) onPrevious() else { poke(); runCatching { playFocus.requestFocus() } }
            true
        }
        Key.DirectionDown -> {
            if (onNext != null) onNext() else { poke(); runCatching { playFocus.requestFocus() } }
            true
        }
        else -> false
    }
}

@Composable
private fun Controls(
    engine: PlayerEngine,
    state: EngineState,
    title: String,
    subtitle: String,
    playFocus: FocusRequester,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onQuality: () -> Unit,
    onMore: (() -> Unit)?,
    onPip: (() -> Unit)?,
    onInteract: () -> Unit,
    compact: Boolean,
    /** TV: the extras (quality first), in the control row in place of Quality and More. */
    tvActions: List<PlayerAction>? = null,
) {
    val player = engine.player
    var position by remember { mutableLongStateOf(player.currentPosition) }
    var buffered by remember { mutableLongStateOf(player.bufferedPosition) }
    var duration by remember { mutableLongStateOf(player.duration) }
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition
            buffered = player.bufferedPosition
            duration = player.duration
            delay(250)
        }
    }
    val live = (state.plan as? PlaybackPlan.Manifest)?.live == true

    Box(Modifier.fillMaxSize()) {
        val meta = listOfNotNull(
            subtitle.takeIf { it.isNotBlank() },
            state.plan?.chosenQuality?.label,
            if (live) "LIVE" else null,
            (state.plan as? PlaybackPlan.Local)?.let { if (it.audioOnly) "Audio only · Downloaded" else "Downloaded" },
        ).joinToString(" · ")
        PlayerHeader(title, meta, onBack = onBack.takeIf { !LocalIsTv.current }, onInteract, Modifier.align(Alignment.TopStart))

        BottomControls(
            position = position,
            buffered = buffered,
            duration = duration,
            live = live,
            playing = state.playing,
            ended = state.ended,
            compact = compact,
            playFocus = playFocus,
            onTogglePlay = onTogglePlay,
            onSeek = onSeek,
            onSeekTo = { player.seekTo(it); onInteract() },
            onQuality = onQuality.takeIf { state.plan?.qualityOptions.orEmpty().size > 1 },
            onMore = onMore,
            onPip = onPip,
            onInteract = onInteract,
            tvActions = tvActions,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

/** The title over the top of the video; [onBack] (phones) adds a back button. Stateless. */
@Composable
internal fun PlayerHeader(title: String, meta: String, onBack: (() -> Unit)?, onInteract: () -> Unit, modifier: Modifier = Modifier) {
    val gutter = if (LocalIsTv.current) 48.dp else 16.dp
    Column(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
            .padding(horizontal = gutter, vertical = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                RoundButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, onInteract)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim)
            }
        }
    }
}

/**
 * Everything under the video. On TV one low row under the seek bar, so the video stays clear:
 * back, play/pause, forward and the time on the left, the extras on the right as round icons
 * that open up to show their label while focused. Phones keep the times under the bar and
 * Quality, More and PiP on the right. Stateless, so the screenshot test renders it.
 */
@Composable
internal fun BottomControls(
    position: Long,
    buffered: Long,
    duration: Long,
    live: Boolean,
    playing: Boolean,
    ended: Boolean,
    compact: Boolean,
    playFocus: FocusRequester,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    /** Null: no choice of quality (phones; TV has it among [tvActions]). */
    onQuality: (() -> Unit)?,
    onMore: (() -> Unit)?,
    onPip: (() -> Unit)?,
    onInteract: () -> Unit,
    /** Non-null on TV: the extras, in place of Quality and More. */
    tvActions: List<PlayerAction>?,
    modifier: Modifier = Modifier,
) {
    val isTv = tvActions != null
    val playIcon = when {
        ended -> Icons.Filled.Replay
        playing -> Icons.Filled.Pause
        else -> Icons.Filled.PlayArrow
    }
    val transport: @Composable () -> Unit = {
        if (!live && !compact) RoundButton(Icons.Filled.Replay10, "Back 10 seconds", { onSeek(-10_000) }, onInteract)
        RoundButton(playIcon, if (playing) "Pause" else "Play", onTogglePlay, onInteract, Modifier.focusRequester(playFocus), large = true)
        if (!live && !compact) RoundButton(Icons.Filled.Forward10, "Forward 10 seconds", { onSeek(10_000) }, onInteract)
    }

    if (isTv) {
        Column(
            modifier.fillMaxWidth()
                // A long, soft fade: the scrim sits only behind the controls, not over the picture.
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Color(0x55000000), 0.7f to Color(0xB3000000), 1f to Color(0xE6000000)))
                .padding(start = 48.dp, end = 48.dp, top = 56.dp, bottom = 28.dp),
        ) {
            if (!live) SeekBar(position, buffered, duration, onSeekTo = onSeekTo, onStep = onSeek, onInteract = onInteract)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                transport()
                Spacer(Modifier.width(6.dp))
                Text(
                    if (live) "LIVE" else formatPosition(position) + if (duration != C.TIME_UNSET) "  /  " + formatPosition(duration) else "",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (live) Palette.Live else Palette.TextDim,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                tvActions.forEach { a -> ExpandingAction(a.icon, a.label, a.onClick, onInteract) }
            }
        }
        return
    }

    Column(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000))))
            .padding(horizontal = 16.dp, vertical = 20.dp),
    ) {
        if (!live) {
            SeekBar(position, buffered, duration, onSeekTo = onSeekTo, onStep = onSeek, onInteract = onInteract)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(formatPosition(position), style = MaterialTheme.typography.labelMedium, color = Palette.TextDim)
                Spacer(Modifier.weight(1f))
                if (duration != C.TIME_UNSET) Text(formatPosition(duration), style = MaterialTheme.typography.labelMedium, color = Palette.TextDim)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            transport()
            Spacer(Modifier.weight(1f))
            onQuality?.let { RoundButton(Icons.Filled.HighQuality, "Quality", it, onInteract) }
            onMore?.let { RoundButton(Icons.Filled.MoreVert, "More", it, onInteract) }
            onPip?.let { RoundButton(Icons.Filled.PictureInPictureAlt, "Picture in picture", it, onInteract) }
        }
    }
}

@Composable
private fun RoundButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    onInteract: () -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) onInteract() }
    val size = if (large) 56.dp else 44.dp
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (focused) Palette.Accent else Color(0x33FFFFFF))
            .clickable(interactionSource = interaction, indication = null) { onClick(); onInteract() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (focused) Palette.OnAccent else Color.White, modifier = Modifier.size(size * 0.55f))
    }
}

/**
 * One of the TV player's extras: a round icon like the transport's, that opens up to show its
 * label while focused (so the row stays short and the remote still says what it will do).
 */
@Composable
private fun ExpandingAction(icon: ImageVector, label: String, onClick: () -> Unit, onInteract: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) onInteract() }
    val tint = if (focused) Palette.OnAccent else Color.White
    Row(
        Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (focused) Palette.Accent else Color(0x33FFFFFF))
            .clickable(interactionSource = interaction, indication = null) { onClick(); onInteract() }
            .animateContentSize()
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(24.dp))
        if (focused) {
            Spacer(Modifier.width(8.dp))
            Text(label, color = tint, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Spacer(Modifier.width(6.dp))
        }
    }
}

/** Focusable on TV (left/right step), draggable and tappable on touch screens. */
@Composable
private fun SeekBar(position: Long, buffered: Long, duration: Long, onSeekTo: (Long) -> Unit, onStep: (Long) -> Unit, onInteract: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val total = duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 1L
    /** Where the finger holds the knob, as a fraction; the video follows when it lets go. */
    var dragged by remember { mutableStateOf<Float?>(null) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(24.dp)
            .focusable(interactionSource = interaction)
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                val step = if (e.nativeKeyEvent.repeatCount < 3) 10_000L else 30_000L
                when (e.key) {
                    Key.DirectionLeft -> { onStep(-step); true }
                    Key.DirectionRight -> { onStep(step); true }
                    else -> false
                }
            }
            .pointerInput(total) {
                detectTapGestures { o -> onSeekTo((o.x / size.width * total).toLong()) }
            }
            .pointerInput(total) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> dragged = o.x / size.width },
                    onDragEnd = {
                        dragged?.let { onSeekTo((it * total).toLong()) }
                        dragged = null
                    },
                    onDragCancel = { dragged = null },
                ) { change, _ ->
                    dragged = (change.position.x / size.width).coerceIn(0f, 1f)
                    // Keeps the controls up for as long as the finger moves.
                    onInteract()
                }
            }
            .drawBehind {
                val h = if (focused) 6.dp.toPx() else 4.dp.toPx()
                val y = (size.height - h) / 2
                val r = CornerRadius(h / 2)
                drawRoundRect(Color(0x40FFFFFF), Offset(0f, y), Size(size.width, h), r)
                drawRoundRect(Color(0x66FFFFFF), Offset(0f, y), Size(size.width * (buffered.toFloat() / total).coerceIn(0f, 1f), h), r)
                val px = size.width * (dragged ?: (position.toFloat() / total)).coerceIn(0f, 1f)
                drawRoundRect(Palette.Accent, Offset(0f, y), Size(px, h), r)
                drawCircle(Palette.Accent, radius = if (focused) 9.dp.toPx() else 6.dp.toPx(), center = Offset(px, size.height / 2))
            },
    )
}

/** What the player keeps out of its control row on phones: the side panel, the channel, saving. */
@Composable
private fun MoreDialog(items: List<PlayerAction>, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.width(340.dp).background(Palette.Surface, RoundedCornerShape(20.dp)).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // The first item takes focus (a keyboard or a remote).
            items.forEachIndexed { i, a ->
                MenuItem(a.icon, a.label, if (i == 0) Modifier.focusRequester(first) else Modifier) { onDismiss(); a.onClick() }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}

@Composable
private fun QualityDialog(plan: PlaybackPlan, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val chosen = plan.chosenQuality?.id
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.width(340.dp).background(Palette.Surface, RoundedCornerShape(20.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Quality", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 6.dp))
            plan.qualityOptions.forEach { c ->
                ListRow(onClick = { onPick(c.id) }) {
                    Text(
                        c.label + if (c.id == chosen) "  ✓" else "",
                        color = if (c.id == chosen) Palette.Accent else Palette.Text,
                    )
                }
            }
        }
    }
}

/** Full screen while the player is open; bars come back on swipe and when it closes. */
@Composable
private fun ImmersiveMode() {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity) {
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

@Composable
private fun FrameRateEffect(enabled: Boolean, fps: Float?) {
    val activity = LocalActivity.current ?: return
    LaunchedEffect(enabled, fps) {
        val display = activity.display
        if (enabled && fps != null && display != null) FrameRateMatcher.apply(activity.window, display, fps)
    }
    DisposableEffect(activity) { onDispose { FrameRateMatcher.reset(activity.window) } }
}

@Composable
private fun PipSessionEffect(state: EngineState, pip: Boolean) {
    LaunchedEffect(state.playing, state.videoWidth, state.videoHeight, pip) {
        PlayerSession.update(
            PlayerSession.Info(
                active = pip,
                playing = state.playing,
                width = state.videoWidth.takeIf { it > 0 } ?: 16,
                height = state.videoHeight.takeIf { it > 0 } ?: 9,
            ),
        )
    }
    DisposableEffect(Unit) { onDispose { PlayerSession.clear() } }
}
