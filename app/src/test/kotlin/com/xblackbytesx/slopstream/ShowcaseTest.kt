package com.xblackbytesx.slopstream

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.github.takahirom.roborazzi.captureRoboImage
import com.xblackbytesx.slopstream.core.VideoKind
import com.xblackbytesx.slopstream.data.db.SubscriptionEntity
import com.xblackbytesx.slopstream.data.VideoLayout
import com.xblackbytesx.slopstream.data.db.VideoRow
import com.xblackbytesx.slopstream.ui.components.ChannelAvatar
import com.xblackbytesx.slopstream.ui.components.ScreenHeader
import com.xblackbytesx.slopstream.ui.components.SecondaryButton
import com.xblackbytesx.slopstream.ui.components.ToggleChip
import com.xblackbytesx.slopstream.ui.components.VideoActions
import com.xblackbytesx.slopstream.ui.components.VideoGrid
import com.xblackbytesx.slopstream.ui.components.formatDuration
import com.xblackbytesx.slopstream.ui.components.relativeTime
import com.xblackbytesx.slopstream.ui.components.tileKey
import com.xblackbytesx.slopstream.ui.nav.AppChrome
import com.xblackbytesx.slopstream.ui.player.BottomControls
import com.xblackbytesx.slopstream.ui.player.DescriptionText
import com.xblackbytesx.slopstream.ui.player.PanelHeader
import com.xblackbytesx.slopstream.ui.player.PanelTab
import com.xblackbytesx.slopstream.ui.player.PlayerAction
import com.xblackbytesx.slopstream.ui.player.PlayerHeader
import com.xblackbytesx.slopstream.ui.player.VideoPanelContent
import com.xblackbytesx.slopstream.ui.subscriptions.SubscriptionList
import com.xblackbytesx.slopstream.ui.theme.Palette
import com.xblackbytesx.slopstream.ui.theme.SlopstreamTheme
import kotlinx.coroutines.flow.flowOf
import org.json.JSONArray
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant

private const val PHONE = "w411dp-h891dp-port-xhdpi"
private const val PHONE_LAND = "w891dp-h411dp-land-xhdpi"
private const val TV = "w960dp-h540dp-land-television-xhdpi"

/**
 * The README's pictures, from the demo channels in `demo/` (`make showcase`): real channels,
 * real titles and lengths, their thumbnails from `demo/.cache`. Skipped when the cache is
 * missing (CI, a fresh clone): run `python3 demo/fetch.py` first.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ShowcaseTest {
    @get:Rule val rule = createComposeRule()

    private val demo = File(System.getProperty("slopstream.demo") ?: "../demo")
    private val cache = File(demo, ".cache")
    private val outDir = File(System.getProperty("slopstream.screenshots") ?: "build/screenshots").apply { mkdirs() }

    private data class DemoVideo(val row: VideoRow, val description: String, val views: Long?)
    private data class DemoChannel(val sub: SubscriptionEntity, val videos: List<DemoVideo>)

    private lateinit var channels: List<DemoChannel>
    private lateinit var feed: List<VideoRow>

    @Before
    fun load() {
        assumeTrue("no demo/.cache: run python3 demo/fetch.py", File(cache, ".").isDirectory && (cache.list()?.size ?: 0) > 0)
        val json = JSONArray(File(demo, "demo.json").readText())
        val parsed = (0 until json.length()).map { json.getJSONObject(it) }
        // Real dates, moved so the newest upload came out three hours ago.
        val newest = parsed.flatMap { c -> (0 until c.getJSONArray("videos").length()).map { c.getJSONArray("videos").getJSONObject(it) } }
            .maxOf { Instant.parse(it.getString("published")).toEpochMilli() }
        val shift = System.currentTimeMillis() - 3 * 3_600_000L - newest
        channels = parsed.map { c ->
            val id = c.getString("id")
            val name = c.getString("name").substringBefore(" [")
            val vids = c.getJSONArray("videos")
            DemoChannel(
                sub = SubscriptionEntity(
                    source = "youtube", remoteId = id, name = name, avatarUrl = "demo:avatar/$id",
                    addedAt = 0, updatedAt = 0, deletedAt = null, deviceId = "demo",
                    favorite = c.getBoolean("favorite"), lastRefreshAt = System.currentTimeMillis() - 14 * 60_000L,
                ),
                videos = (0 until vids.length()).map { i ->
                    val v = vids.getJSONObject(i)
                    val vid = v.getString("id")
                    DemoVideo(
                        row = VideoRow(
                            source = "youtube", remoteId = vid, channelId = id, channelName = name, title = v.getString("title"),
                            publishedAt = Instant.parse(v.getString("published")).toEpochMilli() + shift,
                            kind = VideoKind.VIDEO.name, thumbnailUrl = "demo:thumb/$vid",
                            durationSec = if (v.isNull("durationSec")) null else v.getLong("durationSec"),
                            dateApproximate = false, dateUnknown = false, positionMs = null, watchDurationMs = null,
                            watched = null, inWatchLater = false,
                        ),
                        description = v.optString("description"),
                        views = if (v.isNull("views")) null else v.getLong("views"),
                    )
                },
            )
        }
        // Newest first, with a little history: two started, one watched, two saved for later.
        feed = channels.flatMap { c -> c.videos.map { it.row } }.sortedByDescending { it.publishedAt }.mapIndexed { i, r ->
            val d = (r.durationSec ?: 600) * 1000
            when (i) {
                3 -> r.copy(positionMs = d * 2 / 5, watchDurationMs = d)
                6 -> r.copy(inWatchLater = true)
                8 -> r.copy(watched = true)
                9 -> r.copy(positionMs = d * 3 / 4, watchDurationMs = d, inWatchLater = true)
                else -> r
            }
        }
    }

    private val noop = object : VideoActions {
        override fun play(row: VideoRow) = Unit
        override fun menu(row: VideoRow) = Unit
        override fun prefetch(row: VideoRow) = Unit
    }

    @OptIn(ExperimentalCoilApi::class)
    private val pictures = AsyncImagePreviewHandler { request ->
        val key = request.data.toString()
        val file = when {
            key.startsWith("demo:thumb/") -> File(cache, key.removePrefix("demo:thumb/") + ".jpg")
            key.startsWith("demo:avatar/") -> File(cache, key.removePrefix("demo:avatar/") + ".jpg")
            else -> null
        }
        (file?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
            ?: android.graphics.Bitmap.createBitmap(16, 9, android.graphics.Bitmap.Config.ARGB_8888)).asImage()
    }

    /** [keyboard]: as a remote would leave it, so focus shows (tests start in touch mode). */
    @OptIn(ExperimentalCoilApi::class)
    private fun shot(name: String, isTv: Boolean, keyboard: Boolean = false, black: Boolean = false, before: () -> Unit = {}, content: @Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalAsyncImagePreviewHandler provides pictures) {
                SlopstreamTheme(isTv = isTv, black = black) {
                    if (keyboard) {
                        val input = LocalInputModeManager.current
                        SideEffect { input.requestInputMode(InputMode.Keyboard) }
                    }
                    content()
                }
            }
        }
        rule.waitForIdle()
        before()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(outDir, "$name.png").path)
    }

    @Composable
    private fun Feed(rows: List<VideoRow>, focus: String? = null, layout: VideoLayout = VideoLayout.LARGE) {
        val items = flowOf(PagingData.from(rows)).collectAsLazyPagingItems()
        AppChrome(current = 1, onSelect = {}) { modifier ->
            Column(modifier) {
                ScreenHeader("Videos", status = "Updated 14 min ago · ${channels.size} channels")
                VideoGrid(items, noop, restoreFocusKey = focus, layout = layout)
            }
        }
    }

    @Composable
    private fun Subscriptions() {
        AppChrome(current = 6, onSelect = {}) { modifier ->
            Column(modifier) {
                ScreenHeader("Subscriptions", status = "${channels.size} channels · ${channels.count { it.sub.favorite }} favorites · Updated 14 min ago")
                SubscriptionList(channels.map { it.sub }, "", {}, {}, { _, _ -> }, onUnsubscribe = {})
            }
        }
    }

    @Test @Config(qualifiers = PHONE)
    fun phoneVideos() = shot("phone-videos", isTv = false) { Feed(feed) }

    /** The denser layout in the black theme (decision 36). */
    @Test @Config(qualifiers = PHONE)
    fun phoneVideosCompact() = shot("phone-videos-compact", isTv = false, black = true) { Feed(feed, layout = VideoLayout.GRID) }

    @Test @Config(qualifiers = TV)
    fun tvVideos() = shot("tv-videos", isTv = true, keyboard = true) { Feed(feed, focus = feed[1].tileKey()) }

    @Test @Config(qualifiers = PHONE)
    fun phoneSubscriptions() = shot("phone-subscriptions", isTv = false) { Subscriptions() }

    @Test @Config(qualifiers = TV)
    fun tvSubscriptions() = shot("tv-subscriptions", isTv = true) { Subscriptions() }

    /** A channel page on TV: the favorite with the most to show. */
    @Test @Config(qualifiers = TV)
    fun tvChannel() {
        val c = channels.first { it.sub.handleIs("Mark Rober") }
        shot("tv-channel", isTv = true) {
            val items = flowOf(PagingData.from(c.videos.map { it.row })).collectAsLazyPagingItems()
            AppChrome(current = -1, onSelect = {}) { modifier ->
                Column(modifier) {
                    Row(Modifier.padding(start = 48.dp, end = 48.dp, top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                        ChannelAvatar(c.sub.name, c.sub.avatarUrl, 56.dp)
                        Spacer(Modifier.width(16.dp))
                        Text(c.sub.name, style = MaterialTheme.typography.headlineSmall)
                    }
                    FlowRow(
                        Modifier.padding(horizontal = 48.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ToggleChip(true, {}, "Videos")
                        ToggleChip(false, {}, "Shorts")
                        ToggleChip(false, {}, "Live")
                        SecondaryButton("Favorite", {}, icon = Icons.Filled.Star)
                    }
                    VideoGrid(items, noop, showChannel = false)
                }
            }
        }
    }

    private fun SubscriptionEntity.handleIs(n: String) = name == n

    private val tvActions = listOf(
        PlayerAction(Icons.Filled.HighQuality, "Quality · 2160p") {},
        PlayerAction(Icons.Filled.Description, "Description") {},
        PlayerAction(Icons.AutoMirrored.Filled.Comment, "Comments") {},
        PlayerAction(Icons.Filled.AccountCircle, "Channel") {},
        PlayerAction(Icons.AutoMirrored.Filled.PlaylistAdd, "Watch later") {},
        PlayerAction(Icons.Filled.Download, "Download") {},
        PlayerAction(Icons.Filled.Cast, "Play on…") {},
    )

    /** The video's thumbnail stands in for its picture. */
    @Composable
    private fun Player(v: DemoVideo, isTv: Boolean, meta: String, panel: Boolean = false) {
        val row = v.row
        val duration = (row.durationSec ?: 600) * 1000
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(row.thumbnailUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (panel) {
                VideoPanelContent(
                    tab = PanelTab.DESCRIPTION, onTab = {},
                    header = PanelHeader(row.title, listOfNotNull(row.channelName, relativeTime(row.publishedAt), v.views?.let { "${"%,d".format(it)} views" }).joinToString(" · ")),
                    description = DescriptionText.lines(v.description, durationSec = row.durationSec ?: 0),
                    comments = null, onMoreComments = {}, onReplies = {}, onMoreReplies = {},
                    isTv = isTv, onSeek = {}, onClose = {},
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
                return@Box
            }
            PlayerHeader(row.title, meta, onBack = if (isTv) null else ({}), onInteract = {}, modifier = Modifier.align(Alignment.TopStart))
            BottomControls(
                position = duration * 2 / 5, buffered = duration * 11 / 20, duration = duration, live = false,
                playing = true, ended = false, compact = false, playFocus = remember { FocusRequester() },
                onTogglePlay = {}, onSeek = {}, onSeekTo = {},
                onQuality = if (isTv) null else ({}), onMore = if (isTv) null else ({}), onPip = if (isTv) null else ({}),
                onInteract = {}, tvActions = if (isTv) tvActions else null,
                modifier = Modifier.align(Alignment.BottomStart),
            )
        }
    }

    private fun featured(): DemoVideo = channels.first { it.sub.handleIs("Mark Rober") }.videos.first()

    @Test @Config(qualifiers = TV)
    fun tvPlayer() = shot(
        "tv-player", isTv = true, keyboard = true,
        before = { rule.onNodeWithContentDescription("Description").requestFocus() },
    ) { Player(featured(), isTv = true, meta = "${featured().row.channelName} · 2160p") }

    @Test @Config(qualifiers = TV)
    fun tvDescription() = shot("tv-description", isTv = true) { Player(featured(), isTv = true, meta = "", panel = true) }

    @Test @Config(qualifiers = PHONE_LAND)
    fun phonePlayer() {
        val v = channels.first { it.sub.handleIs("Veritasium") }.videos.first()
        shot("phone-player", isTv = false) { Player(v, isTv = false, meta = "${v.row.channelName} · 1080p · ${formatDuration(v.row.durationSec ?: 0)}") }
    }
}
