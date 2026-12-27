package org.francestudent.melo.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.francestudent.melo.MainActivity
import org.francestudent.melo.data.StreamUnavailableException
import org.francestudent.melo.graph

/** Owns the player: playback goes on when the app is in the background or the screen is off. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val resolver by lazy { graph.streams }
    private val scope = MainScope()
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val dataSource = ResolvingDataSource.Factory(DefaultDataSource.Factory(this)) { spec ->
            val trackId = spec.uri.takeIf { it.scheme == TRACK_SCHEME }?.lastPathSegment
            if (trackId == null) {
                spec
            } else {
                val offline = graph.offlineFiles.playlist(trackId)
                spec.withUri(offline?.toUri() ?: resolver.resolve(trackId).toUri())
            }
        }
        val mediaSources = HlsMediaSource.Factory(dataSource).setLoadErrorHandlingPolicy(NoUselessRetry())
        val player = ExoPlayer.Builder(this, SoundRenderersFactory(this, graph.sound, graph.soundLevels))
            .setMediaSourceFactory(mediaSources)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.setShuffleOrder(MeloShuffleOrder(emptyList()) { player.currentMediaItemIndex })
        player.addListener(PlayerEvents(player))
        graph.queueEditor = QueueEditor(player)

        val preferences = getSharedPreferences("playback", MODE_PRIVATE)
        player.setPlaybackSpeed(preferences.getFloat(KEY_SPEED, 1f))
        player.addListener(object : Player.Listener {
            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) =
                preferences.edit { putFloat(KEY_SPEED, playbackParameters.speed) }
        })
        scope.launch {
            restoreQueue(player)
            keepQueueSaved(player)
        }
        scope.launch { applySleepTimer(player) }

        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(SessionCallback())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** Puts the last queue back, paused. Nothing is loaded until the user presses play. */
    private suspend fun restoreQueue(player: ExoPlayer) {
        val saved = withContext(Dispatchers.IO) { graph.queueStore.read() } ?: return
        // The user may already have started something else.
        if (player.mediaItemCount > 0) return
        player.setMediaItems(saved.tracks.map { it.toMediaItem().withStreamUri() }, saved.index, saved.positionMs)
        player.repeatMode = saved.repeatMode
        player.shuffleModeEnabled = saved.isShuffled
        if (saved.isShuffled && saved.order.isNotEmpty()) graph.queueEditor?.setPlayOrder(saved.order)
    }

    private suspend fun keepQueueSaved(player: ExoPlayer) {
        var pending: Job? = null
        player.addListener(object : Player.Listener {
            override fun onEvents(eventPlayer: Player, events: Player.Events) {
                val isWorthSaving = events.containsAny(
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_POSITION_DISCONTINUITY,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                    Player.EVENT_REPEAT_MODE_CHANGED,
                )
                if (!isWorthSaving) return
                // Several changes in a row are written once.
                pending?.cancel()
                pending = scope.launch {
                    delay(SAVE_DELAY_MS)
                    saveQueue(player)
                }
            }
        })
        while (true) {
            // The app can be killed without warning while it plays.
            if (player.isPlaying) saveQueue(player)
            delay(SAVE_INTERVAL_MS)
        }
    }

    private fun saveQueue(player: ExoPlayer) {
        val queue = snapshot(player) ?: return
        scope.launch(saving) { graph.queueStore.write(queue) }
    }

    private fun snapshot(player: ExoPlayer): SavedQueue? {
        if (player.mediaItemCount == 0) return null
        return SavedQueue(
            tracks = List(player.mediaItemCount) { player.getMediaItemAt(it).toTrack() },
            index = player.currentMediaItemIndex,
            positionMs = if (player.playbackState == Player.STATE_ENDED) 0 else player.currentPosition,
            isShuffled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            order = if (player.shuffleModeEnabled) player.playOrder() else emptyList(),
        )
    }

    private suspend fun applySleepTimer(player: ExoPlayer): Unit = graph.sleepTimer.collectLatest { timer ->
        player.volume = 1f
        player.pauseAtEndOfMediaItems = timer != null && timer.minutes == null
        if (timer?.minutes == null) return@collectLatest
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val left = timer.remainingMs(now) ?: break
            if (left == 0L) break
            player.volume = timer.fadeFactor(now)
            delay(if (left > SleepTimer.FADE_MS) left - SleepTimer.FADE_MS else FADE_STEP_MS)
        }
        player.pause()
        graph.sleepTimer.value = null
    }

    override fun onDestroy() {
        graph.queueEditor = null
        graph.sleepTimer.value = null
        session?.run {
            (player as? ExoPlayer)?.let(::snapshot)?.let(graph.queueStore::write)
            player.release()
            release()
        }
        session = null
        scope.cancel()
        super.onDestroy()
    }

    private inner class PlayerEvents(private val player: ExoPlayer) : Player.Listener {
        private var retriedTrack: String? = null
        private var failuresInARow = 0
        private var isLogged = false

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            isLogged = false
            if (player.isPlaying) logPlay()
        }

/** Adds the track to the history once it is really heard, and only once per playback. */
        private fun logPlay() {
            val track = player.currentMediaItem?.toTrack() ?: return
            if (isLogged) return
            isLogged = true
            scope.launch { graph.library.recordPlay(track) }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (!shuffleModeEnabled) return
            player.setShuffleOrder(
                MeloShuffleOrder.startingAtCurrent(player.mediaItemCount) { player.currentMediaItemIndex },
            )
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) return
            retriedTrack = null
            logPlay()
            failuresInARow = 0
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) endOfTrackReached()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) endOfTrackReached()
        }

        private fun endOfTrackReached() {
            val timer = graph.sleepTimer.value ?: return
            if (timer.minutes == null) graph.sleepTimer.value = null
        }

        override fun onPlayerError(error: PlaybackException) {
            val trackId = player.currentMediaItem?.mediaId ?: return
            resolver.invalidate(trackId)
            val unavailable = error.isStreamUnavailable()
            if (!unavailable && retriedTrack != trackId) {
                // Probably an expired URL: try once more with a new one.
                retriedTrack = trackId
                player.prepare()
            } else if (unavailable && player.hasNextMediaItem() && ++failuresInARow <= MAX_SKIPS) {
                player.seekToNextMediaItem()
                player.prepare()
            }
        }
    }

    private class SessionCallback : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> = Futures.immediateFuture(mediaItems.map { it.withStreamUri() })
    }

    /** Asking again will not make a blocked track available. */
    private class NoUselessRetry : DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
            if (loadErrorInfo.exception.isStreamUnavailable()) C.TIME_UNSET else super.getRetryDelayMsFor(loadErrorInfo)
    }

    private companion object {
        const val MAX_SKIPS = 3
        const val KEY_SPEED = "speed"
        const val SAVE_DELAY_MS = 300L
        const val SAVE_INTERVAL_MS = 10_000L
        const val FADE_STEP_MS = 250L

        /** One write at a time, in order. */
        val saving = Dispatchers.IO.limitedParallelism(1)

        fun Throwable.isStreamUnavailable() =
            generateSequence(this) { it.cause }.any { it is StreamUnavailableException }
    }
}
