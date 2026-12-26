package com.xblackbytesx.slopstream

import com.xblackbytesx.slopstream.ui.player.BottomControls
import com.xblackbytesx.slopstream.ui.player.PlayerAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Cast
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.input.InputMode
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.requestFocus
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.ui.test.isDialog
import com.xblackbytesx.slopstream.data.PagesState
import com.xblackbytesx.slopstream.data.db.PlaylistSummary
import com.xblackbytesx.slopstream.ui.components.ActionIcon
import com.xblackbytesx.slopstream.ui.components.SecondaryButton
import com.xblackbytesx.slopstream.ui.components.VideoMenuActions
import com.xblackbytesx.slopstream.ui.components.VideoMenuDialog
import com.xblackbytesx.slopstream.ui.feed.ChannelTab
import com.xblackbytesx.slopstream.ui.feed.ChannelTabs
import com.xblackbytesx.slopstream.ui.feed.WatchLaterLinks
import com.xblackbytesx.slopstream.ui.playlists.PagesFooter
import com.xblackbytesx.slopstream.ui.playlists.PlaylistCard
import com.xblackbytesx.slopstream.ui.playlists.PlaylistGrid
import com.xblackbytesx.slopstream.ui.playlists.SaveSheet
import com.xblackbytesx.slopstream.ui.playlists.SaveSheetDialog
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import com.xblackbytesx.slopstream.ui.screensaver.BouncingLogo
import com.xblackbytesx.slopstream.ui.settings.ExtractorLogContent
import com.xblackbytesx.slopstream.youtube.innertube.ResolveReport
import kotlin.random.Random
import okhttp3.HttpUrl.Companion.toHttpUrl
import com.xblackbytesx.slopstream.core.Channel
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.core.playback.DecoderCaps
import com.xblackbytesx.slopstream.core.playback.DeviceProfile
import com.xblackbytesx.slopstream.core.playback.VideoCodec
import com.xblackbytesx.slopstream.data.Account
import com.xblackbytesx.slopstream.data.AccountStatus
import com.xblackbytesx.slopstream.data.ServiceState
import com.xblackbytesx.slopstream.data.VideoLayout
import com.xblackbytesx.slopstream.data.db.SubscriptionEntity
import com.xblackbytesx.slopstream.data.db.VideoRow
import com.xblackbytesx.slopstream.ui.components.ScreenHeader
import com.xblackbytesx.slopstream.ui.components.ServiceBar
import com.xblackbytesx.slopstream.ui.components.VideoActions
import com.xblackbytesx.slopstream.ui.components.VideoGrid
import com.xblackbytesx.slopstream.ui.nav.AppChrome
import com.xblackbytesx.slopstream.ui.search.GlobalResults
import com.xblackbytesx.slopstream.ui.search.SearchActions
import com.xblackbytesx.slopstream.ui.search.SearchBar
import com.xblackbytesx.slopstream.ui.search.SearchResults
import com.xblackbytesx.slopstream.ui.search.SearchState
import com.xblackbytesx.slopstream.ui.settings.ProfileSummary
import com.xblackbytesx.slopstream.ui.subscriptions.SubscriptionList
import com.xblackbytesx.slopstream.ui.theme.LocalIsTv
import com.xblackbytesx.slopstream.ui.theme.SlopstreamTheme
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private const val PHONE = "w411dp-h891dp-port-xxhdpi"
private const val TV = "w960dp-h540dp-land-television-xhdpi"

/**
 * Renders the main screens on a phone and on a 1080p TV, with generated thumbnails. For
 * looking at after UI changes, not a golden comparison: `make screenshots`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val outDir = File(System.getProperty("slopstream.screenshots") ?: "build/screenshots").apply { mkdirs() }

    private val noop = object : VideoActions {
        override fun play(row: VideoRow) = Unit
        override fun menu(row: VideoRow) = Unit
        override fun prefetch(row: VideoRow) = Unit
    }

    @OptIn(ExperimentalCoilApi::class)
    private val thumbs = AsyncImagePreviewHandler { request ->
        val key = request.data.toString().hashCode()
        val portrait = "/s" in request.data.toString() || request.data.toString().startsWith("test://s")
        val (w, h) = if (portrait) 180 to 320 else 320 to 180
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val hue = (key and 0xFF) / 255f * 360f
        val a = android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.55f, 0.55f))
        val b = android.graphics.Color.HSVToColor(floatArrayOf((hue + 50) % 360, 0.65f, 0.25f))
        Canvas(bmp).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), a, b, Shader.TileMode.CLAMP) })
        bmp.asImage()
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun shot(name: String, isTv: Boolean, black: Boolean = false, content: @Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalAsyncImagePreviewHandler provides thumbs) {
                SlopstreamTheme(isTv = isTv, black = black) { content() }
            }
        }
        rule.onRoot().captureRoboImage(File(outDir, "$name.png").path)
    }

    @Composable
    private fun FeedScreen(title: String, rows: List<VideoRow>, tab: Int, portrait: Boolean = false, layout: VideoLayout = VideoLayout.LARGE) {
        val items = flowOf(PagingData.from(rows)).collectAsLazyPagingItems()
        AppChrome(current = tab, onSelect = {}) { modifier ->
            Column(modifier) {
                ScreenHeader(title, status = "Updated 4 min ago")
                VideoGrid(items, noop, portrait = portrait, layout = layout)
            }
        }
    }

    /** Floatplane shown, its session rejected since: switcher, no Shorts tab, the notice. */
    @Composable
    private fun FloatplaneFeed(expired: Boolean) {
        val rows = sampleRows.take(4).mapIndexed { i, r ->
            r.copy(source = "fp", channelName = listOf("Linus Tech Tips", "TechLinked", "ShortCircuit", "Linus Tech Tips")[i])
        }
        val items = flowOf(PagingData.from(rows)).collectAsLazyPagingItems()
        val state = ServiceState(
            visible = listOf(SourceKey.YOUTUBE, SourceKey.FLOATPLANE),
            current = SourceKey.FLOATPLANE,
            capabilities = fakeFloatplane().capabilities,
            account = Account(if (expired) AccountStatus.EXPIRED else AccountStatus.SIGNED_IN, "viewer"),
        )
        AppChrome(current = 1, onSelect = {}, hasShorts = false) { modifier ->
            Column(modifier) {
                ScreenHeader("Videos", status = "Updated 4 min ago")
                ServiceBar(state, {}, {})
                VideoGrid(items, noop)
            }
        }
    }

    /** Decision 30: ours, a rescue, a fallback and a miss, one opened. */
    @Test @Config(qualifiers = TV)
    fun tvExtractorLog() = shot("tv-extractor-log", isTv = true) {
        val now = 1_794_130_000_000L
        Box(Modifier.fillMaxSize().background(com.xblackbytesx.slopstream.ui.theme.Palette.Background)) { ExtractorLogContent(
            listOf(
                ResolveReport("k8W0Eb7sKss", now, "play", 276, "dash", null, listOf("62ms player OK", "276ms deep check video 200 audio 200"), title = "ONE PHONE TO RULE THEM ALL"),
                ResolveReport("B09GJ5ynuKg", now - 60_000, "play", 690, "dash-new-visitor", null, emptyList(), title = "The REAL TRUTH about Electric Truck Tires"),
                ResolveReport("abcdefghijk", now - 120_000, "play", 410, null, "Failed: an ended stream still processing (DVR): not handled yet", emptyList(), 1240, null, "Yesterday's livestream"),
                ResolveReport("aaaaaaaaaaa", now - 180_000, "play", 54, null, "SourceUnavailableException: This video is unavailable", emptyList(), 70, "This video is unavailable"),
            ),
            onClear = {},
        ) }
    }

    /** Decision 29: mid-screen, and in the top-left corner at the moment it hits. */
    @Test @Config(qualifiers = TV)
    fun tvScreensaver() = shot("tv-screensaver", isTv = true) {
        Box(Modifier.fillMaxSize().background(Color.Black)) { BouncingLogo(frozenAt = 900.0, random = Random(7)) }
    }

    @Test @Config(qualifiers = PHONE)
    fun phoneScreensaver() = shot("phone-screensaver", isTv = false) {
        Box(Modifier.fillMaxSize().background(Color.Black)) { BouncingLogo(frozenAt = 300.0, random = Random(7)) }
    }

    @Test @Config(qualifiers = TV)
    fun tvFloatplane() = shot("tv-floatplane", isTv = true) { FloatplaneFeed(expired = false) }

    @Test @Config(qualifiers = PHONE)
    fun phoneFloatplaneExpired() = shot("phone-floatplane-expired", isTv = false) { FloatplaneFeed(expired = true) }

    @Test @Config(qualifiers = TV)
    fun tvVideos() = shot("tv-videos", isTv = true) { FeedScreen("Videos", sampleRows, tab = 1) }

    @Test @Config(qualifiers = TV)
    fun tvShorts() = shot("tv-shorts", isTv = true) { FeedScreen("Shorts", sampleShorts, tab = 2, portrait = true) }

    @Test @Config(qualifiers = PHONE)
    fun phoneVideos() = shot("phone-videos", isTv = false) { FeedScreen("Videos", sampleRows, tab = 1) }

    @Test @Config(qualifiers = PHONE)
    fun phoneVideosGrid() = shot("phone-videos-grid", isTv = false) { FeedScreen("Videos", sampleRows, tab = 1, layout = VideoLayout.GRID) }

    @Test @Config(qualifiers = PHONE)
    fun phoneVideosList() = shot("phone-videos-list", isTv = false) { FeedScreen("Videos", sampleRows, tab = 1, layout = VideoLayout.LIST) }

    @Test @Config(qualifiers = PHONE)
    fun phoneVideosBlack() = shot("phone-videos-black", isTv = false, black = true) { FeedScreen("Videos", sampleRows, tab = 1, layout = VideoLayout.GRID) }

    /** The layout is a phone's choice: a TV keeps its grid whatever is set. */
    @Test @Config(qualifiers = TV)
    fun tvVideosIgnoresLayout() = shot("tv-videos-black", isTv = true, black = true) { FeedScreen("Videos", sampleRows, tab = 1, layout = VideoLayout.LIST) }

    @Test @Config(qualifiers = PHONE)
    fun phoneShorts() = shot("phone-shorts", isTv = false) { FeedScreen("Shorts", sampleShorts, tab = 2, portrait = true) }

    private val searchNoop = object : SearchActions {
        override fun play(row: VideoRow, global: Boolean) = Unit
        override fun menu(row: VideoRow, global: Boolean) = Unit
        override fun prefetch(row: VideoRow) = Unit
        override fun openChannel(c: Channel) = Unit
        override fun subscribe(c: Channel) = Unit
        override fun searchAll() = Unit
        override fun loadMore() = Unit
    }

    /** An empty field: the earlier searches, the newest first, ready to run again. */
    @Composable
    private fun SearchRecent() {
        val recent = listOf(
            com.xblackbytesx.slopstream.data.PastSearch("yt", "pixel 10 durability"),
            com.xblackbytesx.slopstream.data.PastSearch("yt", "jerryrig"),
            com.xblackbytesx.slopstream.data.PastSearch("yt", "linus"),
            com.xblackbytesx.slopstream.data.PastSearch("yt", "shield tv pro"),
            com.xblackbytesx.slopstream.data.PastSearch("yt", "techlinked"),
        )
        val state = SearchState(suggestions = recent)
        AppChrome(current = 0, onSelect = {}) { modifier ->
            Column(modifier) {
                ScreenHeader("Search")
                SearchBar(state.query, "YouTube", state.libraryOnly, {}, {}, {})
                com.xblackbytesx.slopstream.ui.search.RecentSearches(state.suggestions, state.query, typing = false, onRun = {}, onMenu = {})
                SearchResults(state, searchNoop)
            }
        }
    }

    @Test @Config(qualifiers = TV)
    fun tvSearchRecent() = shot("tv-search-recent", isTv = true) { SearchRecent() }

    @Test @Config(qualifiers = PHONE)
    fun phoneSearchRecent() = shot("phone-search-recent", isTv = false) { SearchRecent() }

    @Composable
    private fun Search(libraryOnly: Boolean = false) {
        val state = SearchState(
            query = "tech",
            libraryOnly = libraryOnly,
            followed = sampleSubscriptions.map { it.remoteId }.toSet(),
            channels = sampleSubscriptions.filter { "Tech" in it.name },
            library = sampleRows.take(3),
            globalResults = GlobalResults(
                "tech",
                loading = false,
                channels = listOf(Channel(SourceKey.YOUTUBE, "UCx", "TechLinked", "", subscriberCount = 2_100_000)),
                videos = sampleRows.drop(4).take(3),
            ),
        )
        AppChrome(current = 0, onSelect = {}) { modifier ->
            Column(modifier) {
                ScreenHeader("Search")
                SearchBar(state.query, "YouTube", state.libraryOnly, {}, {}, {})
                if (LocalIsTv.current || libraryOnly) com.xblackbytesx.slopstream.ui.search.RecentSearches(
                    listOf(com.xblackbytesx.slopstream.data.PastSearch("yt", "techlinked")), state.query, typing = true, onRun = {}, onMenu = {},
                )
                SearchResults(state, searchNoop)
            }
        }
    }

    private val cards = listOf(
        PlaylistCard("favorites", "Favorite videos", 12, "test://a1", favorites = true),
        PlaylistCard("p1", "Bike repair", 4, "test://a3"),
        PlaylistCard("p2", "Home server ideas for the attic and the garage", 31, "test://a2"),
        PlaylistCard("p3", "Watch with the kids", 0, null),
    )

    /** Decision 39: the user's own playlists. */
    @Composable
    private fun Playlists() = AppChrome(current = if (LocalIsTv.current) 4 else -1, onSelect = {}) { modifier ->
        Column(modifier) {
            ScreenHeader("Playlists", actions = { SecondaryButton("New", {}, icon = Icons.Filled.Add) })
            PlaylistGrid(cards, {}, onMenu = {})
        }
    }

    @Test @Config(qualifiers = TV)
    fun tvPlaylists() = shot("tv-playlists", isTv = true) { Playlists() }

    @Test @Config(qualifiers = PHONE)
    fun phonePlaylists() = shot("phone-playlists", isTv = false) { Playlists() }

    @Test @Config(qualifiers = PHONE)
    fun phoneWatchLater() = shot("phone-watch-later", isTv = false) {
        val items = flowOf(PagingData.from(sampleRows.map { it.copy(favorite = it.remoteId == "a5") }.drop(4))).collectAsLazyPagingItems()
        AppChrome(current = 3, onSelect = {}) { modifier ->
            Column(modifier) {
                ScreenHeader("Watch later")
                WatchLaterLinks({}, {}, {})
                VideoGrid(items, noop)
            }
        }
    }

    /** A channel's page on its Playlists tab. */
    @Composable
    private fun ChannelPage() = AppChrome(current = -1, onSelect = {}) { modifier ->
        Column(modifier) {
            ScreenHeader("Technology Connections", actions = {
                if (!LocalIsTv.current) {
                    ActionIcon(Icons.Filled.Star, "Favorite channel", {})
                    ActionIcon(Icons.Filled.MoreVert, "More", {})
                }
            })
            ChannelTabs(ChannelTab.entries, ChannelTab.PLAYLISTS, {}) {
                SecondaryButton("Add to favorites", {}, icon = Icons.Filled.StarBorder)
                SecondaryButton("Unsubscribe", {})
            }
            PlaylistGrid(cards.map { it.copy(favorites = false) }, {}, footer = { PagesFooter(PagesState(cards), "playlists") {} })
        }
    }

    @Test @Config(qualifiers = TV)
    fun tvChannelPlaylists() = shot("tv-channel-playlists", isTv = true) { ChannelPage() }

    @Test @Config(qualifiers = PHONE)
    fun phoneChannelPlaylists() = shot("phone-channel-playlists", isTv = false) { ChannelPage() }

    private fun dialogShot(name: String, isTv: Boolean, content: @Composable () -> Unit) {
        rule.setContent { SlopstreamTheme(isTv = isTv) { content() } }
        rule.waitForIdle()
        rule.onNode(isDialog()).captureRoboImage(File(outDir, "$name.png").path)
    }

    private val saveSheet = SaveSheet(
        sampleRows[0],
        cards.map { PlaylistSummary(it.id, it.title, it.videos!!.toInt(), null, null) },
        setOf("favorites", "p2"),
    )

    @Test @Config(qualifiers = PHONE)
    fun phoneSaveSheet() = dialogShot("phone-save-sheet", isTv = false) { SaveSheetDialog(saveSheet, { _, _ -> }, {}, {}) }

    @Test @Config(qualifiers = TV)
    fun tvSaveSheet() = dialogShot("tv-save-sheet", isTv = true) { SaveSheetDialog(saveSheet, { _, _ -> }, {}, {}) }

    @Test @Config(qualifiers = PHONE)
    fun phoneVideoMenu() = dialogShot("phone-video-menu", isTv = false) {
        VideoMenuDialog(sampleRows[0], VideoMenuActions({}, {}, {}, openChannel = {}, comments = {}, playOn = {}, toggleFavorite = {}, saveToPlaylist = {}, removeFromPlaylist = {}), {})
    }

    @Composable
    private fun Subscriptions(filter: String) {
        AppChrome(current = 7, onSelect = {}) { modifier ->
            Column(modifier) {
                ScreenHeader("Subscriptions", status = "8 channels \u00b7 3 favorites")
                SubscriptionList(sampleSubscriptions, filter, {}, {}, { _, _ -> }, {})
            }
        }
    }

    @Test @Config(qualifiers = TV)
    fun tvSearch() = shot("tv-search", isTv = true) { Search() }

    @Test @Config(qualifiers = PHONE)
    fun phoneSearch() = shot("phone-search", isTv = false) { Search() }

    @Test @Config(qualifiers = PHONE)
    fun phoneSearchYourChannels() = shot("phone-search-yours", isTv = false) { Search(libraryOnly = true) }

    @Test @Config(qualifiers = TV)
    fun tvSubscriptions() = shot("tv-subscriptions", isTv = true) { Subscriptions(filter = "") }

    @Test @Config(qualifiers = PHONE)
    fun phoneSubscriptionsFiltered() = shot("phone-subscriptions-filtered", isTv = false) { Subscriptions(filter = "tech") }

    @Test @Config(qualifiers = TV)
    fun tvDeviceProfile() = shot("tv-device-profile", isTv = true) {
        val ladder = listOf(480, 720, 1080, 1440, 2160).associateWith { 60 }
        ProfileSummary(
            DeviceProfile(
                decoders = listOf(
                    DecoderCaps(VideoCodec.VP9, true, ladder, hdr = true),
                    DecoderCaps(VideoCodec.HEVC, true, ladder, hdr = true),
                    DecoderCaps(VideoCodec.H264, true, ladder),
                ),
                hdrDisplay = true,
                displayLines = 2160,
                throughputKbps = 87_000,
                matchFrameRate = true,
            ),
        )
    }

    @Composable
    private fun connect(step: com.xblackbytesx.slopstream.ui.settings.ConnectStep, error: String? = null) = OnBackground {
        com.xblackbytesx.slopstream.ui.settings.ConnectContent(
            step, error, busy = false, replace = false, onReplace = {}, onAddress = {}, onPair = {}, onToken = { _, _ -> },
            onBack = {}, onDone = {},
        )
    }

    /** Screens outside AppChrome get the background the app paints behind them. */
    @Composable
    private fun OnBackground(content: @Composable () -> Unit) {
        androidx.compose.foundation.layout.Box(
            androidx.compose.ui.Modifier.fillMaxSize()
                .then(androidx.compose.ui.Modifier.background(com.xblackbytesx.slopstream.ui.theme.Palette.Background)),
        ) { content() }
    }

    private val server = "https://slopstream.example.com/".toHttpUrl()

    @Test @Config(qualifiers = TV)
    fun tvSyncPairing() = shot("tv-sync-pairing", isTv = true) {
        connect(
            com.xblackbytesx.slopstream.ui.settings.ConnectStep.Pairing(
                server,
                com.xblackbytesx.slopstream.data.sync.PairStarted("ssd_x", "KJ7W-3MPQ", "https://slopstream.example.com/pair", 600, 5),
            ),
        )
    }

    @Test @Config(qualifiers = PHONE)
    fun phoneSyncMethod() = shot("phone-sync-method", isTv = false) {
        connect(com.xblackbytesx.slopstream.ui.settings.ConnectStep.Method(server, plainHttp = false))
    }

    @Test @Config(qualifiers = PHONE)
    fun phoneSyncSection() = shot("phone-sync-section", isTv = false) {
        OnBackground { SyncSectionShot() }
    }

    @Composable
    private fun SyncSectionShot() {
        com.xblackbytesx.slopstream.ui.settings.SyncSection(
            com.xblackbytesx.slopstream.data.sync.SyncConfig(
                server = "https://slopstream.example.com/", personName = "Sam", lastSyncAt = System.currentTimeMillis() - 120_000,
            ),
            syncing = false, onConnect = {}, onSyncNow = {}, onDisconnect = {},
        )
    }

    @Test @Config(qualifiers = TV)
    fun tvComments() = shot("tv-comments", isTv = true) {
        OnBackground {
            val c2 = com.xblackbytesx.slopstream.ui.comment("c2", com.xblackbytesx.slopstream.core.CommentsPage.Cursor("r"), 3)
            com.xblackbytesx.slopstream.ui.comments.CommentsList(
                com.xblackbytesx.slopstream.ui.comments.CommentsState(
                    nodes = listOf(
                        com.xblackbytesx.slopstream.ui.comments.CommentNode(com.xblackbytesx.slopstream.ui.comment("c1")),
                        com.xblackbytesx.slopstream.ui.comments.CommentNode(
                            c2, open = true, replies = listOf(com.xblackbytesx.slopstream.ui.comment("r1")),
                            next = com.xblackbytesx.slopstream.core.CommentsPage.Cursor("r2"),
                        ),
                    ),
                    next = com.xblackbytesx.slopstream.core.CommentsPage.Cursor("p2"),
                    started = true,
                ),
                onMore = {}, onReplies = {}, onMoreReplies = {},
                modifier = androidx.compose.ui.Modifier.padding(48.dp).width(460.dp),
            )
        }
    }

    /** The player's side panel, Description tab, over a stand-in for the video. */
    @Composable
    private fun DescriptionPanel(isTv: Boolean, withComments: Boolean) {
        val text = """
            I bent it until it broke, so you don't have to. Full teardown and the parts list below.

            0:00 Intro
            1:45 Scratch test
            4:12 - Bend test
            Teardown | 9:30

            Parts: https://example.com/parts-list
            My tools: https://example.com/tools
        """.trimIndent()
        androidx.compose.foundation.layout.Box(
            androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF30343C)),
        ) {
            com.xblackbytesx.slopstream.ui.player.VideoPanelContent(
                tab = com.xblackbytesx.slopstream.ui.player.PanelTab.DESCRIPTION,
                onTab = {},
                header = com.xblackbytesx.slopstream.ui.player.PanelHeader(
                    "Is the new phone made of glass? Durability test", "JerryRigEverything · 3 days ago · 1.2M views",
                ),
                description = com.xblackbytesx.slopstream.ui.player.DescriptionText.lines(text, durationSec = 720),
                comments = if (withComments) com.xblackbytesx.slopstream.ui.comments.CommentsState() else null,
                onMoreComments = {}, onReplies = {}, onMoreReplies = {},
                isTv = isTv,
                onSeek = {},
                onClose = {},
                modifier = androidx.compose.ui.Modifier.align(
                    if (isTv) androidx.compose.ui.Alignment.CenterEnd else androidx.compose.ui.Alignment.BottomCenter,
                ),
            )
        }
    }

    @Test @Config(qualifiers = TV)
    fun tvDescription() = shot("tv-description", isTv = true) { DescriptionPanel(isTv = true, withComments = true) }

    @Test @Config(qualifiers = PHONE)
    fun phoneDescription() = shot("phone-description", isTv = false) { DescriptionPanel(isTv = false, withComments = false) }

    /** The TV player's controls over a stand-in picture, the remote on Comments. */
    @Test @Config(qualifiers = TV)
    fun tvPlayerControls() {
        val noop = {}
        val actions = listOf(
            PlayerAction(Icons.Filled.HighQuality, "Quality · 2160p", noop),
            PlayerAction(Icons.Filled.Description, "Description", noop),
            PlayerAction(Icons.AutoMirrored.Filled.Comment, "Comments", noop),
            PlayerAction(Icons.Filled.AccountCircle, "Channel", noop),
            PlayerAction(Icons.AutoMirrored.Filled.PlaylistAdd, "Watch later", noop),
            PlayerAction(Icons.Filled.Download, "Download", noop),
            PlayerAction(Icons.Filled.Cast, "Play on…", noop),
        )
        rule.setContent {
            SlopstreamTheme(isTv = true) {
                val input = LocalInputModeManager.current
                SideEffect { input.requestInputMode(InputMode.Keyboard) }
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.linearGradient(listOf(Color(0xFF3B6E8F), Color(0xFF8F6A3B), Color(0xFF2E4A2E))),
                    ),
                ) {
                    BottomControls(
                        position = 754_000, buffered = 1_020_000, duration = 2_710_000, live = false,
                        playing = true, ended = false, compact = false, playFocus = remember { FocusRequester() },
                        onTogglePlay = noop, onSeek = {}, onSeekTo = {}, onQuality = null, onMore = null, onPip = null,
                        onInteract = noop, tvActions = actions, modifier = Modifier.align(Alignment.BottomStart),
                    )
                }
            }
        }
        rule.onNodeWithContentDescription("Comments").requestFocus()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(outDir, "tv-player-controls.png").path)
    }
}
