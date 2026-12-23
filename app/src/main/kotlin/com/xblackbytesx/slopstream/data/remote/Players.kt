package com.xblackbytesx.slopstream.data.remote

import com.xblackbytesx.slopstream.data.attempt
import com.xblackbytesx.slopstream.data.sync.SyncEngine
import com.xblackbytesx.slopstream.data.sync.SyncException
import com.xblackbytesx.slopstream.data.sync.SyncRefusedException
import com.xblackbytesx.slopstream.data.sync.SyncStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Players (decision 28, amended 2026-12-02): which devices take videos from the others is a
 * role per device, kept on the sync server and set here (Settings) or on its website; either
 * way both end up the same. [others] are the players this person may send to, never this
 * device: Play on shows only while there is one. A device nobody decided about yet gets
 * [defaultPlayer] (TVs are players, phones are not), once.
 *
 * [refresh] runs with every sync round and wake-up, so a change on the website reaches the
 * device within seconds. A change made here while the server is away waits in the store
 * ([com.xblackbytesx.slopstream.data.sync.SyncConfig.playerPending]) and goes up on the next one.
 */
@Singleton
class Players @Inject constructor(
    private val engine: SyncEngine,
    private val store: SyncStore,
    @Named("isTv") private val defaultPlayer: Boolean,
) {
    private val mutex = Mutex()
    private val _others = MutableStateFlow<List<Target>>(emptyList())

    /** Players this device may send to, open or not, by name. */
    val others: StateFlow<List<Target>> = _others.asStateFlow()

    /** This device takes videos now (with a server, and the role on). */
    val isPlayer: Flow<Boolean> = engine.config.map { it.isPlayer }.distinctUntilChanged()

    suspend fun refresh() = mutex.withLock {
        val api = engine.remote()
        if (api == null) {
            _others.value = emptyList()
            return@withLock
        }
        try {
            val asked = store.current()
            var info = if (asked.playerPending != null || asked.namePending != null) {
                api.updateDevice(DeviceUpdate(player = asked.playerPending, name = asked.namePending))
            } else {
                api.device()
            }
            if (info.player == null) info = api.updateDevice(DeviceUpdate(player = defaultPlayer))
            store.update { c ->
                c.copy(
                    player = info.player,
                    deviceName = info.name,
                    // Changed again while this ran: that one still has to go up.
                    playerPending = c.playerPending.takeIf { it != asked.playerPending },
                    namePending = c.namePending.takeIf { it != asked.namePending },
                )
            }
            _others.value = api.targets().targets
        } catch (e: SyncRefusedException) {
            // A server from before players: TVs receive as they used to, the list is the open ones.
            store.update { it.copy(player = defaultPlayer) }
            _others.value = attempt { api.targets().targets }.getOrDefault(emptyList())
        } catch (e: SyncException) {
            // Unreachable for now: keep what is known.
        }
    }

    /** Settings: take videos from other devices, or stop. */
    suspend fun setPlayer(on: Boolean) {
        store.update { it.copy(playerPending = on) }
        refresh()
    }

    /** Settings: the name other devices see. */
    suspend fun rename(name: String) {
        val n = name.trim()
        if (n.isEmpty()) return
        store.update { it.copy(namePending = n) }
        refresh()
    }

    /** Disconnected: nobody to send to. */
    fun clear() {
        _others.value = emptyList()
    }
}
