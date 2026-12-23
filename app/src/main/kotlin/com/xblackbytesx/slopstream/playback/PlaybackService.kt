package com.xblackbytesx.slopstream.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.xblackbytesx.slopstream.MainActivity

/**
 * Keeps an audio-only download playing with the screen off or the app in the background, like
 * a podcast player (decision 25): a [MediaSession] on the player screen's own ExoPlayer, which
 * [PlaybackService] publishes. Media3 then shows the media notification and lock-screen
 * controls and holds the service in the foreground while it plays. Video plays never use it:
 * they go to picture-in-picture instead.
 */
object BackgroundAudio {
    @Volatile
    var session: MediaSession? = null
        private set

    /** The running service, while there is one; set and cleared by the service itself. */
    @Volatile
    internal var service: PlaybackService? = null

    private var listener: Player.Listener? = null

    /** Publishes [player]; call on the main thread while the app is in front. */
    fun start(context: Context, player: Player) {
        val app = context.applicationContext
        if (session?.player !== player) {
            stop(app)
            PlaybackLog.add("new session")
            val open = PendingIntent.getActivity(
                app,
                0,
                Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            session = MediaSession.Builder(app, player).setSessionActivity(open).build()
            // Every press of play, wherever it comes from (the mini player, the player screen, the
            // notification), makes sure the service is there to hold the play in the foreground.
            listener = object : Player.Listener {
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    if (playWhenReady) ensureService(app)
                }
            }.also(player::addListener)
            player.addListener(PlaybackLog.playerListener)
        } else {
            PlaybackLog.add("same session")
        }
        ensureService(app)
    }

    /**
     * The service is what keeps the app running with the screen off: Media3 puts it in the
     * foreground while the session plays. Android stops it while a paused app sits in the
     * background, and the session lives on without it, so a later play must start it again.
     *
     * Always a start request, even with an instance around: one that is only bound (the
     * media controls keep it alive) is no longer "started". The session is never handed to
     * an instance from here: the service takes it in its own onCreate or onStartCommand,
     * so only a live, started instance ever holds it (see [stop] for why).
     */
    internal fun ensureService(context: Context) {
        session ?: return
        try {
            context.startService(Intent(context, PlaybackService::class.java))
            PlaybackLog.add("service start asked")
        } catch (e: IllegalStateException) {
            // In the background (a headset's play button with the app idle): Android refuses a
            // service start here. Playing in the app, or from its notification, always works.
            Log.w("BackgroundAudio", "Could not start the playback service in the background", e)
            PlaybackLog.add("service start refused: ${e.javaClass.simpleName}")
        }
    }

    /**
     * Ends the session if it is [player]'s (any session when null); the notification goes.
     *
     * The instance told to stop here is forgotten at once. The bug of 2026-11-11: opening
     * another download ends the old session and starts a new one right away, before the old
     * instance's onDestroy. The new session went to that dying instance, whose Media3 then
     * asked to start itself for it and died. The new instance got that start request, saw
     * another instance's id in it ("Terminating service that was started by a stale start
     * intent") and stopped itself. Playing on without a started service, the app froze a few
     * seconds after the screen went off.
     */
    fun stop(context: Context, player: Player? = null) {
        val s = session ?: return
        if (player != null && s.player !== player) return
        session = null
        service = null
        PlaybackLog.add("session ended")
        s.player.removeListener(PlaybackLog.playerListener)
        listener?.let(s.player::removeListener)
        listener = null
        context.stopService(Intent(context, PlaybackService::class.java))
        s.release()
    }
}

class PlaybackService : MediaSessionService() {
    override fun onCreate() {
        super.onCreate()
        BackgroundAudio.service = this
        BackgroundAudio.session?.let(::addSession)
        PlaybackLog.add("service created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Started again after BackgroundAudio.stop forgot it: live, so it is the service again.
        BackgroundAudio.service = this
        BackgroundAudio.session?.let { if (!isSessionAdded(it)) addSession(it) }
        val media3 = intent?.hasExtra("androidx.media3.session.intent.uid") == true
        PlaybackLog.add("service start command${intent?.action?.let { " ($it)" } ?: ""}${if (media3) ", Media3's own" else ""}")
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        PlaybackLog.add("notification update, foreground ${if (startInForegroundRequired) "required" else "not required"}")
        super.onUpdateNotification(session, startInForegroundRequired)
        PlaybackLog.add("notification updated")
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = BackgroundAudio.session

    /** Swiped away from recents while paused: nothing left to keep running. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        PlaybackLog.add("task removed")
        val player = BackgroundAudio.session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    /**
     * Lets go of the session, which outlives this instance while paused in the background.
     * Media3 doesn't: its controller for the notification stays connected, so on the next play
     * this dead instance would ask to start itself, and the live one would take that for a
     * stale start and stop: no foreground service, frozen soon after the screen goes off.
     */
    override fun onDestroy() {
        PlaybackLog.add("service destroyed")
        sessions.forEach(::removeSession)
        if (BackgroundAudio.service === this) BackgroundAudio.service = null
        super.onDestroy()
    }
}
