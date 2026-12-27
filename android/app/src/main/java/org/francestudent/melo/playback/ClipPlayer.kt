package org.francestudent.melo.playback

import android.content.Context
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import kotlin.math.abs

/**
 * Plays the picture of a clip, always muted, and keeps it at the position of the song.
 * The sound still comes from [PlaybackService]: the equalizer, fades, downloads and the
 * lock screen work as usual, and the music goes on when the clip cannot be shown.
 */
@OptIn(UnstableApi::class)
class ClipPlayer(context: Context) {
    private val appContext = context.applicationContext
    private var player: ExoPlayer? = null
    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            isReady = playbackState == Player.STATE_READY
        }
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            isReady = false
        }
    }

    /** The ExoPlayer to give to the SurfaceView showing the picture. */
    val exo: ExoPlayer? get() = player

    var isReady = false
        private set
    var hasEnded = false
        private set
    val isVisible: Boolean get() = isReady && !hasEnded

    private var isSeeking = false
    private var lastSeek = Long.MIN_VALUE

    /** [manifestUrl] is the HLS master playlist of the video. Must be called on the main thread. */
    fun load(manifestUrl: String) {
        unload()
        val exo = ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(appContext)).setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(3)))
            .build()
        exo.volume = 0f
        exo.addListener(listener)
        exo.setMediaItem(MediaItem.fromUri(manifestUrl))
        exo.prepare()
        player = exo
    }

    fun unload() {
        player?.let { exo ->
            exo.removeListener(listener)
            exo.release()
        }
        player = null
        isReady = false
        hasEnded = false
        isSeeking = false
        lastSeek = Long.MIN_VALUE
    }

    /** Called at each tick of the song, and when it is paused or resumed. Main thread. */
    fun sync(positionMs: Long, isPlaying: Boolean, speed: Float) {
        val exo = player ?: return
        if (!isReady) return
        val durationMs = exo.duration.takeIf { it != C.TIME_UNSET && it > 0 }
        val over = durationMs != null && positionMs >= durationMs - 300
        if (hasEnded != over) hasEnded = over
        if (over) {
            exo.pause()
            return
        }
        val drift = positionMs - exo.currentPosition
        val now = SystemClock.elapsedRealtime()
        if (!isSeeking && needsSeek(drift, now - lastSeek)) {
            isSeeking = true
            lastSeek = now
            exo.seekTo(positionMs + if (isPlaying) 200 else 0)
        }
        val rate = if (isPlaying) speed else 0f
        if (exo.playbackParameters.speed != rate || exo.playWhenReady != isPlaying) {
            if (isPlaying) {
                exo.setPlaybackSpeed(speed)
                exo.play()
            } else {
                exo.pause()
            }
        }
    }

    companion object {
        /** Small gaps are corrected at most every 3 seconds, as on iOS. A large gap is a seek by the user. */
        fun needsSeek(driftMs: Long, sinceLastSeekMs: Long): Boolean =
            abs(driftMs) > 3_000 || (abs(driftMs) > 500 && sinceLastSeekMs > 3_000)
    }
}
