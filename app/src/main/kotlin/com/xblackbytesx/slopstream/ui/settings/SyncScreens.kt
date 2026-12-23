package com.xblackbytesx.slopstream.ui.settings

import com.xblackbytesx.slopstream.data.attempt
import com.xblackbytesx.slopstream.data.sync.SyncRefusedException
import com.xblackbytesx.slopstream.data.sync.SyncUnauthorizedException
import com.xblackbytesx.slopstream.ui.components.listEnd

import com.xblackbytesx.slopstream.data.remote.Players
import com.xblackbytesx.slopstream.ui.components.tvLeavesOnUpDown
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xblackbytesx.slopstream.data.sync.PairStarted
import com.xblackbytesx.slopstream.data.sync.Person
import com.xblackbytesx.slopstream.data.sync.SyncClient
import com.xblackbytesx.slopstream.data.sync.SyncConfig
import com.xblackbytesx.slopstream.data.sync.SyncEngine
import com.xblackbytesx.slopstream.data.sync.SyncException
import com.xblackbytesx.slopstream.data.sync.SyncScheduler
import com.xblackbytesx.slopstream.ui.components.ListRow
import com.xblackbytesx.slopstream.ui.components.PrimaryButton
import com.xblackbytesx.slopstream.ui.components.SecondaryButton
import com.xblackbytesx.slopstream.ui.components.needsLocalNetwork
import com.xblackbytesx.slopstream.ui.components.openAppSettings
import com.xblackbytesx.slopstream.ui.components.rememberLocalNetworkRequest
import com.xblackbytesx.slopstream.ui.theme.LocalIsTv
import com.xblackbytesx.slopstream.ui.theme.Palette
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.HttpUrl
import okhttp3.OkHttpClient

/** Where connecting stands. */
sealed interface ConnectStep {
    data object Address : ConnectStep

    /** The address works; how to get this device a token. [plainHttp]: warn first. */
    data class Method(val server: HttpUrl, val plainHttp: Boolean) : ConnectStep

    data class Pairing(val server: HttpUrl, val code: PairStarted) : ConnectStep

    data class Done(val person: Person) : ConnectStep
}

@HiltViewModel
class SyncViewModel @Inject constructor(
    private val engine: SyncEngine,
    private val scheduler: SyncScheduler,
    private val http: OkHttpClient,
    private val players: Players,
) : ViewModel() {
    val config: StateFlow<SyncConfig?> = engine.config.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val syncing: StateFlow<Boolean> = engine.syncing

    private val _step = MutableStateFlow<ConnectStep>(ConnectStep.Address)
    val step: StateFlow<ConnectStep> = _step.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** The address could not be reached with "Nearby devices" refused: offer the settings. */
    private val _blocked = MutableStateFlow(false)
    val blocked: StateFlow<Boolean> = _blocked.asStateFlow()

    /** Replace this device's library with the server's (default: merge). */
    var replace by mutableStateOf(false)

    private var polling: Job? = null

    fun syncNow() {
        viewModelScope.launch { scheduler.syncNow() }
    }

    fun disconnect() {
        viewModelScope.launch {
            engine.disconnect()
            players.clear()
        }
    }

    /** This device takes videos from the others (a player), or stops; synced with the server. */
    fun setPlayer(on: Boolean) {
        viewModelScope.launch { players.setPlayer(on) }
    }

    fun rename(name: String) {
        viewModelScope.launch { players.rename(name) }
    }

    fun back() {
        polling?.cancel()
        _error.value = null
        _step.value = when (val s = _step.value) {
            is ConnectStep.Pairing -> ConnectStep.Method(s.server, SyncClient.needsWarning(s.server))
            else -> ConnectStep.Address
        }
    }

    /**
     * Checks the address answers like a Slopstream server before going on. [localAllowed]:
     * whether Android lets the app reach the home network (false: "Nearby devices" refused).
     */
    fun checkAddress(input: String, localAllowed: Boolean = true) = work {
        _blocked.value = false
        val url = SyncClient.parseServer(input)
            ?: throw SyncException("Enter the server's address, like slopstream.example.com (https), or a LAN address")
        // An unauthenticated /me answers 401 on a Slopstream server.
        val probe = attempt { SyncClient(http, url).me() }.exceptionOrNull()
        if (probe !is SyncUnauthorizedException) {
            if (!localAllowed && probe !is SyncRefusedException) {
                _blocked.value = true
                throw SyncException(
                    "Android kept Slopstream off your home network. Allow \"Nearby devices\" for Slopstream, then try again.",
                )
            }
            throw SyncException("No Slopstream server answers at $url" + (probe?.message?.let { ": $it" } ?: ""))
        }
        _step.value = ConnectStep.Method(url, SyncClient.needsWarning(url))
    }

    fun startPairing(server: HttpUrl) = work {
        val code = SyncClient(http, server).pairStart(deviceName())
        _step.value = ConnectStep.Pairing(server, code)
        polling?.cancel()
        polling = viewModelScope.launch { reporting { poll(server, code) } }
    }

    private suspend fun poll(server: HttpUrl, code: PairStarted) {
        val client = SyncClient(http, server)
        val until = System.currentTimeMillis() + code.expiresInSec * 1000
        while (System.currentTimeMillis() < until) {
            delay(code.intervalSec.coerceAtLeast(2) * 1000)
            val r = attempt { client.pairPoll(code.deviceCode) }.getOrNull() ?: continue
            when (r.status) {
                "approved" -> {
                    val token = r.token ?: break
                    finish(server, token, r.person ?: Person("", ""))
                    return
                }
                "denied" -> {
                    _error.value = "The pairing was declined on the website."
                    return
                }
                "expired" -> break
            }
        }
        _error.value = "The code expired. Start again for a new one."
    }

    fun useToken(server: HttpUrl, token: String) = work {
        val t = token.trim()
        if (!t.startsWith("ss_")) throw SyncException("That is not a Slopstream token (they start with ss_)")
        val person = SyncClient(http, server, t).me()
        finish(server, t, person)
    }

    private suspend fun finish(server: HttpUrl, token: String, person: Person) {
        engine.connect(server.toString(), token, person, replace)
        _step.value = ConnectStep.Done(person)
    }

    private fun work(block: suspend () -> Unit) {
        _error.value = null
        _busy.value = true
        viewModelScope.launch {
            try {
                reporting(block)
            } finally {
                _busy.value = false
            }
        }
    }

    /** Shows what went wrong: the server's answer, but also a Keystore that won't take the token. */
    private suspend fun reporting(block: suspend () -> Unit) {
        attempt { block() }.onFailure { _error.value = it.message ?: it.javaClass.simpleName }
    }

    private fun deviceName(): String = listOf(Build.MANUFACTURER, Build.MODEL)
        .filter { it.isNotBlank() }.distinct()
        .joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
        .ifBlank { "Slopstream device" }
}

/** The "Sync server" section of Settings: the state on top, its buttons under it. */
@Composable
fun SyncSection(config: SyncConfig, syncing: Boolean, onConnect: () -> Unit, onSyncNow: () -> Unit, onDisconnect: () -> Unit) {
    ListRow {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                if (!config.connected) {
                    Text("Not connected", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Keep subscriptions, Watch later, progress and sign-ins in step across your devices with your own Slopstream server.",
                        style = MaterialTheme.typography.bodySmall, color = Palette.TextDim,
                    )
                } else {
                    val who = config.personName.ifBlank { config.personEmail }
                    Text("Connected as $who", style = MaterialTheme.typography.bodyLarge)
                    Text(config.server.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
                    val status = when {
                        syncing -> "Syncing\u2026"
                        config.lastError != null -> config.lastError
                        config.lastSyncAt != null -> "Last synced ${ago(config.lastSyncAt)}"
                        else -> "Not synced yet"
                    }
                    Text(
                        status,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (config.lastError != null && !syncing) Palette.Live else Palette.TextDim,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!config.connected) {
                    PrimaryButton("Connect", onConnect)
                } else {
                    SecondaryButton("Sync now", onSyncNow, icon = Icons.Filled.Sync, enabled = !syncing)
                    SecondaryButton("Disconnect", onDisconnect)
                }
            }
        }
    }
}

/**
 * Whether this device is a player: other devices send videos to it while Slopstream is open
 * here (decision 28). The same switch is on the server's Devices page; either one sets it.
 */
@Composable
fun PlayerSettings(config: SyncConfig, onPlayer: (Boolean) -> Unit, onRename: (String) -> Unit) {
    var name by remember(config.deviceName) { mutableStateOf(config.namePending ?: config.deviceName) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ToggleRow(
            "Play videos sent from other devices",
            "Makes this device a player: your other devices (and the whole house, when it is set to Everyone on the " +
                "server) can send it a video while Slopstream is open here. Also on the server's Devices page.",
            config.playerPending ?: config.player ?: false,
            onPlayer,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= MAX_DEVICE_NAME) name = it },
                singleLine = true,
                label = { Text("This device's name") },
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Accent),
                modifier = Modifier.weight(1f).widthIn(max = 480.dp).tvLeavesOnUpDown(),
            )
            SecondaryButton("Rename", { onRename(name) }, enabled = name.isNotBlank() && name.trim() != config.deviceName)
        }
    }
}

/** As the server allows (api_tokens.label). */
private const val MAX_DEVICE_NAME = 60

private fun ago(at: Long): String {
    val min = (System.currentTimeMillis() - at) / 60_000
    return when {
        min < 1 -> "just now"
        min < 60 -> "$min min ago"
        min < 24 * 60 -> "${min / 60} h ago"
        else -> "${min / (24 * 60)} days ago"
    }
}

@Composable
fun SyncConnectScreen(onDone: () -> Unit, vm: SyncViewModel = hiltViewModel()) {
    val step by vm.step.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val blocked by vm.blocked.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var address by remember { mutableStateOf("") }
    // Asked on Continue, when the user means to reach a server, never earlier.
    val askLocal = rememberLocalNetworkRequest { granted -> vm.checkAddress(address, localAllowed = granted) }
    ConnectContent(
        step, error, busy, vm.replace, { vm.replace = it },
        onAddress = { address = it; askLocal() },
        onPair = vm::startPairing, onToken = vm::useToken, onBack = vm::back, onDone = onDone,
        askingLocalNetwork = needsLocalNetwork(context),
        onOpenSettings = if (blocked) ({ openAppSettings(context) }) else null,
    )
}

/** Stateless, so the screenshot test renders each step. */
@Composable
fun ConnectContent(
    step: ConnectStep,
    error: String?,
    busy: Boolean,
    replace: Boolean,
    onReplace: (Boolean) -> Unit,
    onAddress: (String) -> Unit,
    onPair: (HttpUrl) -> Unit,
    onToken: (HttpUrl, String) -> Unit,
    onBack: () -> Unit,
    onDone: () -> Unit,
    /** Android 17+ will ask for "Nearby devices" on Continue: say why first. */
    askingLocalNetwork: Boolean = false,
    onOpenSettings: (() -> Unit)? = null,
) {
    val isTv = LocalIsTv.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp).padding(bottom = listEnd(0.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 600.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Connect to a sync server", style = MaterialTheme.typography.headlineSmall)
            when (step) {
                ConnectStep.Address -> {
                    var address by remember { mutableStateOf("") }
                    Text(
                        "Your own Slopstream server keeps this device in step with your others. Enter its address.",
                        color = Palette.TextDim,
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        singleLine = true,
                        placeholder = { Text("slopstream.example.com") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Accent),
                        modifier = Modifier.fillMaxWidth().tvLeavesOnUpDown(),
                    )
                    if (askingLocalNetwork) {
                        Text(
                            "Android will ask to allow \"Nearby devices\": it needs that before Slopstream can reach a server on your home network.",
                            style = MaterialTheme.typography.bodySmall, color = Palette.TextDim,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("Continue", { onAddress(address) }, enabled = address.isNotBlank() && !busy)
                        SecondaryButton("Cancel", onDone)
                    }
                }
                is ConnectStep.Method -> {
                    if (step.plainHttp) {
                        Text(
                            "This address is plain http. Everything this device syncs, including your Floatplane and Sauce+ " +
                                "sign-ins, crosses your network unencrypted. Use it only on a network you trust.",
                            color = Palette.Live,
                        )
                    }
                    Text("This device's library", style = MaterialTheme.typography.titleSmall)
                    Choice("Merge it with the server's", "Everything here goes up; where both have a change, the newer one wins.", !replace) { onReplace(false) }
                    Choice("Replace it with the server's", "Subscriptions, Watch later and progress here are dropped for the server's.", replace) { onReplace(true) }
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("Pair with a code", { onPair(step.server) }, enabled = !busy)
                        SecondaryButton("Back", onBack)
                    }
                    if (!isTv) {
                        var token by remember { mutableStateOf("") }
                        Text("Or paste a token made on the server's Devices page:", color = Palette.TextDim)
                        OutlinedTextField(
                            value = token,
                            onValueChange = { token = it },
                            singleLine = true,
                            placeholder = { Text("ss_…") },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Accent),
                            modifier = Modifier.fillMaxWidth().tvLeavesOnUpDown(),
                        )
                        SecondaryButton("Use token", { onToken(step.server, token) }, enabled = token.isNotBlank() && !busy)
                    }
                }
                is ConnectStep.Pairing -> {
                    Text("On your phone or computer, open", color = Palette.TextDim)
                    Text(step.code.verificationUrl, style = MaterialTheme.typography.titleMedium)
                    Text("sign in, and enter this code:", color = Palette.TextDim)
                    Text(
                        step.code.userCode,
                        fontFamily = FontFamily.Monospace,
                        fontSize = if (isTv) 56.sp else 40.sp,
                        letterSpacing = 4.sp,
                        color = Palette.Accent,
                    )
                    if (error == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), color = Palette.Accent, strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Waiting for you to approve it…", color = Palette.TextDim)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (error != null) PrimaryButton("New code", { onPair(step.server) }, enabled = !busy)
                        SecondaryButton("Back", onBack)
                    }
                }
                is ConnectStep.Done -> {
                    Text(
                        "Connected as ${step.person.name.ifBlank { step.person.email }}. The first sync starts now.",
                        color = Palette.Text,
                    )
                    PrimaryButton("Done", onDone)
                }
            }
            error?.let { Text(it, color = Palette.Live) }
            onOpenSettings?.let { SecondaryButton("Open app settings", it) }
        }
    }
}

@Composable
private fun Choice(title: String, body: String, selected: Boolean, onClick: () -> Unit) {
    ListRow(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null,
                tint = if (selected) Palette.Accent else Palette.TextFaint, modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(body, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
            }
        }
    }
}
