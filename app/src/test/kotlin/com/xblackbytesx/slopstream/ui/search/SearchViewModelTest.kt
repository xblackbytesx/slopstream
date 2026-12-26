package com.xblackbytesx.slopstream.ui.search

import android.app.Application
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.xblackbytesx.slopstream.FakeSource
import com.xblackbytesx.slopstream.MemorySecretStore
import com.xblackbytesx.slopstream.core.Channel
import com.xblackbytesx.slopstream.core.SourceException
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.data.Accounts
import com.xblackbytesx.slopstream.data.Clock
import com.xblackbytesx.slopstream.data.FeedRepository
import com.xblackbytesx.slopstream.data.SearchHistory
import com.xblackbytesx.slopstream.data.Services
import com.xblackbytesx.slopstream.data.Settings
import com.xblackbytesx.slopstream.data.Sources
import com.xblackbytesx.slopstream.data.SubscriptionRepository
import com.xblackbytesx.slopstream.data.WatchRepository
import com.xblackbytesx.slopstream.data.db.AppDatabase
import com.xblackbytesx.slopstream.data.db.SubscriptionEntity
import com.xblackbytesx.slopstream.data.download.DownloadScheduler
import com.xblackbytesx.slopstream.data.download.Downloads
import com.xblackbytesx.slopstream.data.download.RangeFetcher
import com.xblackbytesx.slopstream.data.sync.Durations
import com.xblackbytesx.slopstream.data.sync.MemorySyncStore
import com.xblackbytesx.slopstream.data.sync.ServerFeed
import com.xblackbytesx.slopstream.data.sync.SyncApiFactory
import com.xblackbytesx.slopstream.data.toEntity
import com.xblackbytesx.slopstream.feed
import com.xblackbytesx.slopstream.item
import com.xblackbytesx.slopstream.playback.PlaybackRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What Search looks through and when (decision 38), on a real (in-memory) Room database. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SearchViewModelTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: AppDatabase
    private lateinit var source: FakeSource
    private lateinit var vm: SearchViewModel
    private lateinit var history: SearchHistory
    private val clock = object : Clock() { override fun now() = 1_800_000_000_000L }

    /** Its clock stands still, so the typing delay passes only when a test says so. */
    private val main = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(main)
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        source = FakeSource()
        source.channelsFound = listOf(Channel(SourceKey.YOUTUBE, "A", "Tech A", ""), Channel(SourceKey.YOUTUBE, "B", "Tech B", ""))
        source.videoPages = {
            listOf(
                listOf(item("v1", "B", "2026-10-20T10:00:00Z"), item("v2", "A", "2026-10-10T10:00:00Z")),
                listOf(item("v2", "A", "2026-10-10T10:00:00Z"), item("v3", "B", "2026-10-01T10:00:00Z")),
            )
        }
        val sources = Sources(source)
        val accounts = Accounts(MemorySecretStore())
        val settings = Settings(ctx)
        val store = MemorySyncStore()
        val noApi = SyncApiFactory { _, _ -> error("not connected") }
        val durations = Durations(sources, db, store, noApi)
        val subscriptions = SubscriptionRepository(db.subscriptions(), settings, sources, clock)
        val repo = FeedRepository(
            db.feed(), db.subscriptions(), sources, subscriptions, accounts, settings, clock,
            ServerFeed(db, store, noApi, clock, durations), durations,
        )
        val downloads = Downloads(
            tmp.root, db.downloads(), sources, settings, clock, OkHttpClient(),
            DownloadScheduler {}, { _, _ -> error("unused") }, RangeFetcher(OkHttpClient()),
        )
        history = SearchHistory(tmp.root.resolve("history.json"))
        runBlocking {
            db.subscriptions().upsert(listOf(SubscriptionEntity("yt", "A", "Tech A", null, 0, 0, null, "dev")))
            db.feed().merge("yt", "A", listOf(item("mine", "A", "2026-10-20T10:00:00Z")).map { it.toEntity(clock.now()) }, FeedRepository.KEEP_PER_KIND)
        }
        vm = SearchViewModel(
            repo, WatchRepository(db.watch(), db.playlists(), settings, clock), subscriptions, sources,
            PlaybackRepository(sources, settings, clock, downloads), Services(sources, accounts, settings), history,
        )
    }

    @After
    fun tearDown() {
        vm.viewModelScope.cancel()
        db.close()
        Dispatchers.resetMain()
    }

    private suspend fun until(what: (SearchState) -> Boolean): SearchState = withTimeout(5_000) { vm.state.first(what) }

    private suspend fun found() = until { it.globalResults?.loading == false }.globalResults!!

    @Test
    fun aSubmittedSearchLooksOnTheWholeService() = runBlocking {
        vm.setQuery("tech")
        main.scheduler.advanceTimeBy(1_000)
        // Typing matches what is followed and asks the service nothing.
        assertEquals(listOf("A"), until { it.channels != null }.channels!!.map { it.remoteId })
        assertNull(vm.state.value.globalResults)
        assertTrue(source.searched.isEmpty())

        vm.submit()
        assertEquals(listOf("v1", "v2"), found().videos.map { it.remoteId })
        assertEquals(listOf("tech"), source.searched)
        assertEquals(setOf("A"), vm.state.value.followed)
        assertEquals(listOf("tech"), withTimeout(5_000) { history.all.first { it.isNotEmpty() } }.map { it.query })
    }

    @Test
    fun yourChannelsNeverAsksTheServiceAndAllSearchesAtOnce() = runBlocking {
        vm.setLibraryOnly(true)
        vm.setQuery("video")
        vm.submit()
        assertEquals(listOf("mine"), until { it.library.isNotEmpty() }.library.map { it.remoteId })
        assertTrue(source.searched.isEmpty())

        vm.setLibraryOnly(false)
        assertEquals(2, found().videos.size)
        // Back and forth keeps what was found.
        vm.setLibraryOnly(true)
        vm.setLibraryOnly(false)
        assertNotNull(vm.state.value.globalResults)
        assertEquals(listOf("video"), source.searched)
    }

    @Test
    fun loadMoreAddsTheNextPageOnceAndEnds() = runBlocking {
        vm.setQuery("tech")
        vm.submit()
        assertNotNull(found().next)
        vm.loadMore()
        val all = until { it.globalResults?.videos?.size == 3 }.globalResults!!
        assertEquals(listOf("v1", "v2", "v3"), all.videos.map { it.remoteId })
        assertNull(all.next)
    }

    @Test
    fun anotherQueryDropsWhatWasFound() = runBlocking {
        vm.setQuery("tech")
        vm.submit()
        found()
        vm.setQuery("tech ")
        assertNotNull("only a space", vm.state.value.globalResults)
        vm.setQuery("tech b")
        assertNull(vm.state.value.globalResults)
    }

    @Test
    fun aFailedSearchSaysSoAndCanBeTriedAgain() = runBlocking {
        val pages = source.videoPages
        source.videoPages = { throw SourceException("No connection") }
        vm.setQuery("tech")
        vm.submit()
        assertEquals("No connection", found().error)
        source.videoPages = pages
        vm.submit()
        assertEquals(2, until { it.globalResults?.videos?.size == 2 }.globalResults!!.videos.size)
        assertNull(vm.state.value.globalResults!!.error)
    }

    @Test
    fun aChannelFoundIsFollowedWithOnePress() = runBlocking {
        source.feeds["B"] = { feed("B", item("b1", "B", "2026-10-20T10:00:00Z")) }
        vm.setQuery("tech")
        vm.submit()
        val b = found().channels.first { it.remoteId == "B" }
        vm.subscribe(b)
        until { "B" in it.followed }
        assertNotNull(db.subscriptions().get("yt", "B"))
    }
}
