package com.xblackbytesx.slopstream.data

import android.app.Application
import androidx.paging.PagingSource
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.data.db.AppDatabase
import com.xblackbytesx.slopstream.data.db.FAVORITES
import com.xblackbytesx.slopstream.data.db.LibrarySearch
import com.xblackbytesx.slopstream.data.db.VideoRow
import com.xblackbytesx.slopstream.item
import com.xblackbytesx.slopstream.sampleRows
import com.xblackbytesx.slopstream.ui.playlists.PlaylistActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The user's own playlists (decision 39), and the in-memory pages of a channel's. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PlaylistsTest {
    private val ctx = ApplicationProvider.getApplicationContext<Application>()
    private val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
    private val clock = object : Clock() {
        var t = 1_800_000_000_000L
        override fun now() = t++
    }
    private val playlists = PlaylistRepository(db.playlists(), Settings(ctx), clock)
    private val watch = WatchRepository(db.watch(), db.playlists(), Settings(ctx), clock)
    private val a = sampleRows[0]
    private val b = sampleRows[1]

    @After
    fun tearDown() = db.close()

    private suspend fun PagingSource<Int, VideoRow>.all(): List<VideoRow> =
        (load(PagingSource.LoadParams.Refresh(null, 50, false)) as PagingSource.LoadResult.Page).data

    private suspend fun videos(id: String) = db.playlists().observe("yt").first().first { it.id == id }.videos

    @Test
    fun addedLastShowsFirstAndAddingAgainMovesItUp() = runTest {
        val id = playlists.create("yt", "  Bikes ")!!
        assertNull("a blank name makes nothing", playlists.create("yt", "  "))
        playlists.setIn(a, id, on = true)
        playlists.setIn(b, id, on = true)
        assertEquals(listOf(b.remoteId, a.remoteId), db.playlists().page("yt", id).all().map { it.remoteId })
        playlists.setIn(a, id, on = true)
        assertEquals("already in it: nothing moves", b.remoteId, db.playlists().page("yt", id).all().first().remoteId)
        playlists.setIn(a, id, on = false)
        assertEquals(1, videos(id))
        playlists.setIn(a, id, on = true)
        assertEquals(a.remoteId, db.playlists().page("yt", id).all().first().remoteId)
        assertEquals(listOf(FAVORITES, id), playlists.observe(SourceKey.YOUTUBE).first().map { it.id })
        assertEquals("services stay apart", listOf(FAVORITES), playlists.observe(SourceKey.FLOATPLANE).first().map { it.id })
    }

    @Test
    fun theHeartShowsOnTilesWhereverTheyAre() = runTest {
        playlists.toggleFavorite(a)
        watch.toggleWatchLater(a)
        assertTrue(watch.annotate(listOf(a)).single().favorite)
        assertTrue(db.watch().pageWatchLater("yt").all().single().favorite)
        assertTrue(db.playlists().page("yt", FAVORITES).all().single().let { it.favorite && it.inWatchLater })
        playlists.toggleFavorite(a)
        assertFalse(db.watch().pageWatchLater("yt").all().single().favorite)
        assertEquals(0, videos(FAVORITES))
    }

    @Test
    fun aDeletedPlaylistTakesItsVideosOutOfSearch() = runTest {
        val id = playlists.create("yt", "Bikes")!!
        playlists.setIn(a.copy(title = "Truing a wheel"), id, on = true)
        suspend fun found() = db.feed().search(LibrarySearch.playlistQuery("yt", "wheel")!!).size
        assertEquals(1, found())
        playlists.delete("yt", id)
        assertEquals(0, found())
        assertNull(playlists.title("yt", id).first())
        playlists.rename("yt", id, "Back again")
        assertNull("a deleted playlist is not renamed back to life", playlists.title("yt", id).first())
    }

    /** Played from a channel's playlist: history has its name, and the player can save it. */
    @Test
    fun aVideoFromOutsideTheLibraryIsKnownWhenItPlays() = runTest {
        assertNull(watch.rowOutsideFeed("yt", "x1"))
        watch.annotate(listOf(item("x1", "UC9", "2026-10-20T10:00:00Z").toRow()))
        watch.savePosition("yt", "x1", 60_000, 600_000)
        assertEquals("Video x1", db.watch().pageHistory("yt").all().single().title)
        assertEquals(60_000L, watch.rowOutsideFeed("yt", "x1")!!.positionMs)
        // After a restart what is saved still says so.
        playlists.toggleFavorite(watch.rowOutsideFeed("yt", "x1")!!)
        val later = WatchRepository(db.watch(), db.playlists(), Settings(ctx), clock)
        assertEquals("UC9", later.rowOutsideFeed("yt", "x1")!!.channelId)
    }

    /** "Save to playlist": it shows what the video is in, and a new playlist gets the video. */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun theSaveSheetTicksAndMakes() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val actions = PlaylistActions(playlists)
            assertNull(actions.sheet.value)
            actions.open(a)
            actions.sheet.first { it != null }
            actions.set(FAVORITES, on = true)
            assertEquals(setOf(FAVORITES), actions.sheet.first { it!!.containing.isNotEmpty() }!!.containing)
            actions.create("Cooking")
            val made = actions.sheet.first { it!!.containing.size == 2 }!!
            assertEquals("Cooking", made.playlists.single { it.id in made.containing && it.id != FAVORITES }.title)
            actions.set(FAVORITES, on = false)
            assertEquals(1, actions.sheet.first { it!!.containing.size == 1 }!!.containing.size)
            actions.dismiss()
            assertNull(actions.sheet.first { it == null })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun pagesLoadOnceEachAndAFailedOneAgain() = runTest {
        val asked = ArrayList<Int?>()
        var fail = false
        val pages = Pages<String, Int>(CoroutineScope(UnconfinedTestDispatcher(testScheduler)), { it }) { from ->
            asked += from
            if (fail) error("down")
            if (from == null) listOf("a", "b") to 2 else listOf("b", "c") to null
        }
        pages.start(); pages.start()
        assertEquals(listOf<Int?>(null), asked)
        fail = true
        pages.more()
        assertEquals("down", pages.state.value.error)
        assertEquals("what was there stays", listOf("a", "b"), pages.state.value.items)
        fail = false
        pages.more(); pages.more()
        assertEquals(listOf(null, 2, 2), asked)
        assertEquals(PagesState(listOf("a", "b", "c"), done = true), pages.state.value)
    }
}
