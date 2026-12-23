package com.xblackbytesx.slopstream.playback

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

/**
 * What background audio did, line by line, kept on the device (Settings, "Background playback
 * log") so a stop with the screen off can be read back afterwards (2026-11-11: audio still
 * stopped a few seconds after the screen went off when the app had been open for a while).
 * Each line carries the process's importance, whether the service is there, in the foreground
 * and holds the session. For [TICK_FOR_MS] after the screen goes off it ticks every
 * [TICK_MS]: a frozen app stops ticking, a paused player says so. No titles, no ids.
 */
object PlaybackLog {
    const val KEEP = 600
    private const val TICK_MS = 2_000L
    private const val TICK_FOR_MS = 60_000L

    private lateinit var file: File
    private lateinit var am: ActivityManager
    private val disk = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val _lines = MutableStateFlow<List<String>>(emptyList())

    /** Oldest first. */
    val lines: StateFlow<List<String>> = _lines.asStateFlow()

    fun init(app: Application) {
        file = File(app.filesDir, "playback-log.txt")
        am = app.getSystemService(ActivityManager::class.java)
        // Not on the main thread, where this runs; ahead of every write, so nothing doubles.
        disk.execute {
            val saved = runCatching { file.readLines() }.getOrDefault(emptyList())
            _lines.update { (saved + it).takeLast(KEEP) }
        }
        add("app process started")
        ContextCompat.registerReceiver(
            app,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val off = intent.action == Intent.ACTION_SCREEN_OFF
                    add(if (off) "screen off" else "screen on")
                    main.removeCallbacks(tick)
                    if (off) {
                        tickUntil = System.currentTimeMillis() + TICK_FOR_MS
                        main.postDelayed(tick, TICK_MS)
                    }
                }
            },
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, b: Bundle?) = add("activity created")
            override fun onActivityStarted(a: Activity) = add("activity started")
            override fun onActivityResumed(a: Activity) = Unit
            override fun onActivityPaused(a: Activity) = Unit
            override fun onActivityStopped(a: Activity) = add("activity stopped")
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) = Unit
            override fun onActivityDestroyed(a: Activity) = add("activity destroyed")
        })
    }

    private var tickUntil = 0L
    private val tick = object : Runnable {
        override fun run() {
            val p = BackgroundAudio.session?.player
            add(if (p == null) "tick, no session" else "tick, ${if (p.isPlaying) "playing" else "not playing"} at ${p.currentPosition / 1000}s")
            if (System.currentTimeMillis() < tickUntil) main.postDelayed(this, TICK_MS)
        }
    }

    fun add(event: String) {
        if (!::file.isInitialized) return
        val line = "${TIME.format(Instant.now())} $event | ${state()}"
        _lines.update { (it + line).takeLast(KEEP) }
        disk.execute {
            runCatching {
                file.appendText(line + "\n")
                // Trimmed now and then, not on every line.
                if (file.length() > 400_000) file.writeText(_lines.value.joinToString("\n", postfix = "\n"))
            }
        }
    }

    fun clear() {
        _lines.value = emptyList()
        disk.execute { runCatching { file.writeText("") } }
    }

    /** The player's changes that matter for a stop: who paused it, and why. */
    val playerListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) =
            add("player ${if (playWhenReady) "play" else "pause"} (${playReason(reason)})")

        override fun onPlaybackStateChanged(state: Int) = add("player state ${playbackState(state)}")

        override fun onIsPlayingChanged(isPlaying: Boolean) = add(if (isPlaying) "player is playing" else "player stopped playing")

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) = add("player error ${error.errorCodeName}")
    }

    private fun state(): String {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        val service = BackgroundAudio.service
        val session = BackgroundAudio.session
        val svc = when {
            service == null -> "no service"
            else -> buildString {
                append("service")
                append(if (service.foregroundServiceType != 0) " in foreground" else " not in foreground")
                if (session != null && !service.isSessionAdded(session)) append(" without the session")
            }
        }
        return "${importance(info.importance)}, $svc, ${if (session == null) "no session" else "session"}"
    }

    private fun importance(i: Int) = when (i) {
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND -> "foreground"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE -> "fg-service"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE -> "visible"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_PERCEPTIBLE -> "perceptible"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE -> "service"
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED -> "cached"
        else -> "importance $i"
    }

    private fun playReason(r: Int) = when (r) {
        Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "app or controls"
        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "audio focus lost"
        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "headphones out"
        Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "remote"
        Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "end"
        Player.PLAY_WHEN_READY_CHANGE_REASON_SUPPRESSED_TOO_LONG -> "suppressed too long"
        else -> "reason $r"
    }

    private fun playbackState(s: Int) = when (s) {
        Player.STATE_IDLE -> "idle"
        Player.STATE_BUFFERING -> "buffering"
        Player.STATE_READY -> "ready"
        Player.STATE_ENDED -> "ended"
        else -> "$s"
    }

    private val TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss").withZone(ZoneId.systemDefault())
}
