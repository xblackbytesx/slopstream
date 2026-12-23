package com.xblackbytesx.slopstream.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.xblackbytesx.slopstream.core.playback.PlaybackPlan
import com.xblackbytesx.slopstream.data.FeedRepository
import com.xblackbytesx.slopstream.data.Settings
import com.xblackbytesx.slopstream.data.WatchRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class EngineState(
    val source: String? = null,
    val videoId: String? = null,
    val resolving: Boolean = false,
    val buffering: Boolean = false,
    val playing: Boolean = false,
    val ended: Boolean = false,
    val error: String? = null,
    val plan: PlaybackPlan? = null,
    /** The frame rate of the video track, once known: drives display mode matching. */
    val frameRate: Float? = null,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
)

/**
 * One ExoPlayer and the bookkeeping around it: resolve, resume where you left off, save the
 * position every few seconds and on every pause, mark watched, and recover once from an
 * expired stream URL (HTTP 403) by resolving again at the same position. It owns its scope,
 * so an audio-only play can outlive its screen in the mini player ([AudioPlayback]); [release]
 * ends both.
 */
@OptIn(UnstableApi::class)
class PlayerEngine(
    context: Context,
    private val playback: PlaybackRepository,
    private val mediaSources: MediaSources,
    private val watch: WatchRepository,
    private val feed: FeedRepository,
    private val settings: Settings,
    loop: Boolean = false,
    /** False for a guest's video sent to this TV: its progress goes to the guest (decision 28). */
    private val saveProgress: Boolean = true,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var released = false

    private val trackSelector = DefaultTrackSelector(context).apply {
        parameters = buildUponParameters().setForceHighestSupportedBitrate(true).build()
    }

    val player: ExoPlayer = ExoPlayer.Builder(context, DefaultRenderersFactory(context).setEnableDecoderFallback(true))
        .setTrackSelector(trackSelector)
        // 4K VP9 runs 20+ Mbit/s: a deeper buffer rides out Wi-Fi dips without rebuffering.
        .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(30_000, 120_000, 1_500, 3_000).build())
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        .setHandleAudioBecomingNoisy(true)
        .setSeekBackIncrementMs(10_000)
        .setSeekForwardIncrementMs(10_000)
        .build()
        .also { it.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }

    private val _state = MutableStateFlow(EngineState())
    val state: StateFlow<EngineState> = _state.asStateFlow()

    /** Position saves must outlive [scope]: the last one happens while the screen is torn down. */
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loadJob: Job? = null

    /** What the last [load] asked for, kept by a retry or a recovery. */
    private var preferLocal = true
    private var lastRecoveryAt = 0L

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(playing = isPlaying) }
                if (!isPlaying) saveNow()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.update { it.copy(buffering = playbackState == Player.STATE_BUFFERING, ended = playbackState == Player.STATE_ENDED) }
                if (playbackState == Player.STATE_ENDED) saveNow(ended = true)
            }

            override fun onTracksChanged(tracks: Tracks) {
                val video = player.videoFormat
                _state.update {
                    it.copy(
                        frameRate = video?.frameRate?.takeIf { r -> r > 0 },
                        videoWidth = video?.width ?: 0,
                        videoHeight = video?.height ?: 0,
                    )
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val cause = error.cause
                val expired = cause is HttpDataSource.InvalidResponseCodeException && cause.responseCode == 403
                val now = System.currentTimeMillis()
                val s = _state.value
                if (expired && now - lastRecoveryAt > 60_000 && s.source != null && s.videoId != null) {
                    lastRecoveryAt = now
                    playback.invalidate()
                    load(s.source, s.videoId, startAtMs = player.currentPosition, preferLocal = preferLocal)
                } else {
                    _state.update { it.copy(error = error.localizedMessage ?: "Playback failed (${error.errorCodeName})") }
                }
            }
        })
        scope.launch {
            while (isActive) {
                delay(10_000)
                if (player.isPlaying) saveNow()
            }
        }
    }

    /**
     * Plays [videoId]; [startAtMs] null means "resume where the user left off". A download plays
     * from the device unless [preferLocal] is false.
     */
    fun load(source: String, videoId: String, startAtMs: Long? = null, preferLocal: Boolean = true) {
        if (_state.value.videoId != videoId) saveNow()
        this.preferLocal = preferLocal
        loadJob?.cancel()
        _state.value = EngineState(source = source, videoId = videoId, resolving = true)
        loadJob = scope.launch {
            try {
                val plan = playback.resolve(source, videoId, preferLocal)
                val start = startAtMs ?: watch.resumePositionMs(source, videoId)
                applyCapForManifests(plan)
                // An audio-only file taken whole from a video keeps its picture track: skip it.
                val audioOnly = (plan as? PlaybackPlan.Local)?.audioOnly == true
                trackSelector.parameters = trackSelector.buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly).build()
                // Audio with the screen off: keep the CPU awake while it plays, as podcast players
                // do; the file is on the device, so no Wi-Fi lock. Released whenever it pauses.
                player.setWakeMode(if (audioOnly) C.WAKE_MODE_LOCAL else C.WAKE_MODE_NONE)
                player.setMediaSource(mediaSources.build(plan), start)
                player.prepare()
                player.playWhenReady = true
                // Audio alone plays on in the background (decision 25); a video never does.
                if ((plan as? PlaybackPlan.Local)?.audioOnly == true) BackgroundAudio.start(appContext, player) else BackgroundAudio.stop(appContext, player)
                _state.update { it.copy(resolving = false, plan = plan) }
                if (plan.durationSec > 0) feed.rememberDuration(source, videoId, plan.durationSec)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Whatever played before must not go on behind this video's error.
                player.pause()
                _state.update { it.copy(resolving = false, error = e.message ?: "Could not load this video") }
            }
        }
    }

    /** From an audio-only download to the video, streamed, at the same position. */
    fun streamVideo() {
        val s = _state.value
        if (s.source != null && s.videoId != null) load(s.source, s.videoId, startAtMs = player.currentPosition, preferLocal = false)
    }

    fun retry() {
        val s = _state.value
        if (s.source != null && s.videoId != null) {
            playback.invalidate()
            load(s.source, s.videoId, startAtMs = player.currentPosition.takeIf { it > 0 }, preferLocal = preferLocal)
        }
    }

    /**
     * Switches quality in place, keeping the position. A manifest plan already holds every
     * variant's playlist; an adaptive one asks its service for the new track.
     */
    fun selectVideo(candidateId: String) {
        val s = _state.value
        val source = s.source ?: return
        val current = s.plan
        if (current is PlaybackPlan.Manifest) {
            val next = current.withVariant(candidateId)
            if (next !== current) switchTo(next)
            return
        }
        val plan = current as? PlaybackPlan.Adaptive ?: return
        // In loadJob, so another video opened meanwhile cancels it.
        loadJob?.cancel()
        loadJob = scope.launch {
            try {
                switchTo(playback.switchVideo(source, plan, candidateId))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message) }
            }
        }
    }

    private fun switchTo(plan: PlaybackPlan) {
        player.setMediaSource(mediaSources.build(plan), player.currentPosition)
        player.prepare()
        _state.update { it.copy(plan = plan) }
    }

    /**
     * Manifests with their own ladder (livestreams) get the cap in the track selector. A plan
     * that already picked its variant within the cap needs none.
     */
    private suspend fun applyCapForManifests(plan: PlaybackPlan) {
        val cap = settings.current().cap.maxLines
        val ladder = plan is PlaybackPlan.Manifest && plan.chosen == null
        trackSelector.parameters = trackSelector.buildUponParameters()
            .setMaxVideoSize(Int.MAX_VALUE, if (ladder && cap != null) cap else Int.MAX_VALUE)
            .build()
    }

    fun saveNow(ended: Boolean = false) {
        if (!saveProgress) return
        val s = _state.value
        val source = s.source ?: return
        val id = s.videoId ?: return
        // No plan yet: the player still holds the video before this one ([load] saved that).
        val plan = s.plan ?: return
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        if ((plan as? PlaybackPlan.Manifest)?.live == true) return
        val position = player.currentPosition
        persistScope.launch { watch.savePosition(source, id, position, duration, ended) }
    }

    /** A download played as audio alone: what the mini player keeps going. */
    val audioOnly: Boolean get() = (_state.value.plan as? PlaybackPlan.Local)?.audioOnly == true

    fun release() {
        if (released) return
        released = true
        saveNow()
        BackgroundAudio.stop(appContext, player)
        scope.cancel()
        player.release()
    }
}
