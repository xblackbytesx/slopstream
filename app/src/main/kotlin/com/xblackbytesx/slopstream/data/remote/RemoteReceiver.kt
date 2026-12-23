package com.xblackbytesx.slopstream.data.remote

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.xblackbytesx.slopstream.core.SourceKey
import com.xblackbytesx.slopstream.data.AccountStatus
import com.xblackbytesx.slopstream.data.Accounts
import com.xblackbytesx.slopstream.data.attempt
import com.xblackbytesx.slopstream.data.sync.SyncEngine
import com.xblackbytesx.slopstream.data.sync.SyncException
import com.xblackbytesx.slopstream.data.sync.SyncRefusedException
import com.xblackbytesx.slopstream.data.sync.SyncUnauthorizedException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A player's side of playing on a TV (decision 28): while the app is open on a device that is a
 * player ([Players], a role set in Settings or on the server's website; TVs start as one), it
 * waits on the server for commands. A [plays] command opens the player (the navigation collects
 * it); the rest steer the player of that session ([controls]). The player reports back through
 * [report], in order. Nothing runs on a device that is no player, without a server, or in the
 * background.
 */
@Singleton
class RemoteReceiver @Inject constructor(
    private val engine: SyncEngine,
    private val accounts: Accounts,
    private val players: Players,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val playChannel = Channel<RemoteCommand>(4, BufferOverflow.DROP_OLDEST)
    private val steering = MutableSharedFlow<RemoteCommand>(extraBufferCapacity = 16)
    private val reports = Channel<StateReport>(64, BufferOverflow.DROP_OLDEST)
    private var loop: Job? = null
    private val foreground = MutableStateFlow(false)

    /** Videos sent to this TV, each taken once. */
    val plays: Flow<RemoteCommand> = playChannel.receiveAsFlow()

    /** Pause, resume, seek and stop for [session]. */
    fun controls(session: String): Flow<RemoteCommand> = steering.filter { it.session == session }

    /** How the session plays; sent in order, dropped when no server is connected. */
    fun report(report: StateReport) {
        reports.trySend(report)
    }

    fun start() {
        scope.launch {
            for (r in reports) {
                attempt { engine.remote()?.report(r) }
            }
        }
        scope.launch {
            withContext(Dispatchers.Main) {
                ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
                    override fun onStart(owner: LifecycleOwner) { foreground.value = true }
                    override fun onStop(owner: LifecycleOwner) { foreground.value = false }
                })
            }
        }
        // Waits while open and a player; stops when either ends (the role can change any time).
        scope.launch {
            var waiting = false
            combine(foreground, players.isPlayer) { open, player -> open && player }.distinctUntilChanged().collect { on ->
                loop?.cancel()
                loop = null
                if (on) {
                    loop = scope.launch { run() }
                } else if (waiting) {
                    // Shown as closed on every phone at once, not 35 s later.
                    scope.launch { attempt { engine.remote()?.offline() } }
                }
                waiting = on
            }
        }
    }

    private suspend fun run() {
        var since: Long? = null
        while (currentCoroutineContext().isActive) {
            engine.config.first { it.connected }
            val api = engine.remote()
            if (api == null) {
                delay(RETRY_MS)
                continue
            }
            try {
                val answer = api.receive(ReceiveRequest(since, services()))
                since = answer.seq
                answer.commands.forEach { c ->
                    if (c.action == RemoteAction.PLAY) playChannel.trySend(c) else steering.emit(c)
                }
            } catch (e: SyncRefusedException) {
                // A server from before playing on a TV, or this device stopped being a player
                // there (the website): ask again much later; Players stops this loop meanwhile.
                delay(OLD_SERVER_MS)
            } catch (e: SyncUnauthorizedException) {
                // The token was revoked: nothing to ask until the user connects again.
                withTimeoutOrNull(OLD_SERVER_MS) { engine.config.drop(1).first { it.connected && it.lastError == null } }
            } catch (e: SyncException) {
                delay(RETRY_MS)
            }
        }
    }

    /** What this TV can play now: YouTube, and every service it is signed in to. */
    private fun services(): List<String> = SourceKey.entries
        .filter { it == SourceKey.YOUTUBE || accounts.account(it).status == AccountStatus.SIGNED_IN }
        .map { it.id }

    private companion object {
        const val RETRY_MS = 10_000L
        const val OLD_SERVER_MS = 5 * 60_000L
    }
}
