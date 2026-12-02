package com.xblackbytesx.slopstream.data.remote

import com.xblackbytesx.slopstream.data.sync.RemoteApi
import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.xblackbytesx.slopstream.FakeSource
import com.xblackbytesx.slopstream.MemorySecretStore
import com.xblackbytesx.slopstream.data.Accounts
import com.xblackbytesx.slopstream.data.Clock
import com.xblackbytesx.slopstream.data.Settings
import com.xblackbytesx.slopstream.data.Sources
import com.xblackbytesx.slopstream.data.SubscriptionRepository
import com.xblackbytesx.slopstream.data.db.AppDatabase
import com.xblackbytesx.slopstream.data.sync.FakeSyncServer
import com.xblackbytesx.slopstream.data.sync.MemorySyncStore
import com.xblackbytesx.slopstream.data.sync.Person
import com.xblackbytesx.slopstream.data.sync.SyncApi
import com.xblackbytesx.slopstream.data.sync.SyncEngine
import com.xblackbytesx.slopstream.data.sync.SyncException
import com.xblackbytesx.slopstream.data.sync.SyncRefusedException
import com.xblackbytesx.slopstream.fakeFloatplane
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A sync server that knows players: this device's role and name, and the players it lists. */
class FakePlayerServer(private val sync: FakeSyncServer = FakeSyncServer()) : SyncApi by sync, RemoteApi {
    var player: Boolean? = null
    var name = "Pixel"
    var down = false
    var beforePlayers = false
    val updates = mutableListOf<DeviceUpdate>()
    var targets = listOf<Target>()

    private fun check() {
        if (down) throw SyncException("unreachable")
        if (beforePlayers) throw SyncRefusedException("Not Found")
    }

    override suspend fun device(): DeviceInfo {
        check()
        return DeviceInfo("tok", name, player)
    }

    override suspend fun updateDevice(update: DeviceUpdate): DeviceInfo {
        check()
        updates += update
        update.player?.let { player = it }
        update.name?.let { name = it }
        return device()
    }

    override suspend fun targets(): Targets {
        if (down) throw SyncException("unreachable")
        return Targets(targets)
    }

    override suspend fun receive(request: ReceiveRequest): ReceiveAnswer = error("not here")
    override suspend fun offline() = Unit
    override suspend fun report(report: StateReport) = Unit
    override suspend fun send(target: String, request: SendRequest): SendAnswer = error("not here")
    override suspend fun control(target: String, request: ControlRequest) = Unit
    override suspend fun status(target: String, since: Long?): RemoteStatus = error("not here")
}

/** Players (decision 28, 2026-12-02): the role is set here or on the server, and both agree. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PlayersTest {
    private val ctx = ApplicationProvider.getApplicationContext<Application>()
    private val server = FakePlayerServer()
    private val store = MemorySyncStore()
    private val clock = Clock()

    private fun players(isTv: Boolean): Players {
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val sources = Sources(FakeSource(), fakeFloatplane())
        val subs = SubscriptionRepository(db.subscriptions(), Settings(ctx), sources, clock)
        val engine = SyncEngine(db, store, Accounts(MemorySecretStore()), sources, subs, clock) { _, _ -> server }
        return Players(engine, store, isTv)
    }

    private suspend fun connect() {
        store.setToken("ss_t")
        store.update { it.copy(server = "https://s.example/", personName = "Sam") }
    }

    private val tv = Target(id = "tv1", name = "Living room TV", own = true, online = false)

    @Test
    fun aTvBecomesAPlayerOnceAndAPhoneDoesNot() = runTest {
        val p = players(isTv = true)
        connect()
        p.refresh()
        assertEquals(true, server.player)
        assertTrue(p.isPlayer.first())
        p.refresh()
        assertEquals("the default goes up once", 1, server.updates.size)

        server.player = null
        val phone = players(isTv = false)
        phone.refresh()
        assertEquals(false, server.player)
        assertFalse(phone.isPlayer.first())
    }

    @Test
    fun theWebsitesChoiceReachesTheDevice() = runTest {
        val p = players(isTv = true)
        connect()
        server.player = true
        p.refresh()
        assertTrue(p.isPlayer.first())
        server.player = false // switched off on the Devices page
        p.refresh()
        assertFalse(p.isPlayer.first())
        assertTrue("nothing sent back", server.updates.isEmpty())
    }

    @Test
    fun aChangeMadeHereWaitsForTheServer() = runTest {
        val p = players(isTv = false)
        connect()
        server.player = false
        server.down = true
        p.setPlayer(true)
        assertTrue("on here at once", p.isPlayer.first())
        assertEquals(true, store.current().playerPending)
        assertEquals(false, server.player)

        server.down = false
        p.refresh()
        assertEquals(true, server.player)
        assertNull(store.current().playerPending)
        p.rename("  Tablet  ")
        assertEquals("Tablet", server.name)
        assertEquals("Tablet", store.current().deviceName)
    }

    @Test
    fun othersAreWhatTheServerLists() = runTest {
        val p = players(isTv = true)
        p.refresh()
        assertTrue("no server, nobody", p.others.value.isEmpty())
        connect()
        server.targets = listOf(tv)
        p.refresh()
        assertEquals(listOf(tv), p.others.value)
        server.down = true
        p.refresh()
        assertEquals("unreachable keeps what is known", listOf(tv), p.others.value)
    }

    @Test
    fun aServerFromBeforePlayersKeepsTheOldWay() = runTest {
        val p = players(isTv = true)
        connect()
        server.beforePlayers = true
        server.targets = listOf(tv.copy(online = true))
        p.refresh()
        assertTrue("a TV receives as before", p.isPlayer.first())
        assertEquals(1, p.others.value.size)
    }
}
