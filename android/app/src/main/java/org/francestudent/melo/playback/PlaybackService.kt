package org.francestudent.melo.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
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
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.francestudent.melo.MainActivity
import org.francestudent.melo.R
import org.francestudent.melo.data.ListenBrainzScrobbler
import org.francestudent.melo.data.ListeningProgress
import org.francestudent.melo.data.RadioDirectory
import org.francestudent.melo.data.RadioID
import org.francestudent.melo.data.RadioRegistry
import org.francestudent.melo.data.StreamUnavailableException
import org.francestudent.melo.graph
import org.francestudent.melo.model.LOCAL_PREFIX
import org.francestudent.melo.model.Track
import org.francestudent.melo.widget.MeloWidgets
import java.io.IOException
import kotlin.math.abs
import kotlin.math.max

/** Owns the player: playback goes on when the app is in the background or the screen is off. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val resolver by lazy { graph.streams }
    private val scope = MainScope()
    private var session: MediaSession? = null

    /** Second player for the end of the previous track, during an overlap. */
    private var outgoing: ExoPlayer? = null
    private var outgoingJob: Job? = null

    @Volatile private var favoriteIds: Set<String> = emptySet()
    @Volatile private var radioFavorites: Set<String> = emptySet()
    private var shownLike: Pair<String, Boolean>? = null
    private var customLayout: List<CommandButton> = emptyList()
    private var listening: ListeningProgress? = null

    override fun onCreate() {
        super.onCreate()
        val player = buildPlayer()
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
            updateWidget(player)
            keepQueueSaved(player)
        }
        scope.launch { applySleepTimer(player) }
        scope.launch { volumeLoop(player) }
        scope.launch { graph.library.favorites().collect { favoriteIds = it.map { track -> track.id }.toSet() } }
        scope.launch { graph.radio.favorites.collect { radioFavorites = it.map { station -> station.id }.toSet() } }
        scope.launch { updateLikeButton(player) }

        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(SessionCallback())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** One source factory: HLS for YouTube (mime type set on the item), plain streams for the rest. */
    private fun mediaSourceFactory() = DefaultMediaSourceFactory(dataSourceFactory())
        .setLoadErrorHandlingPolicy(NoUselessRetry())

    private fun dataSourceFactory() = ResolvingDataSource.Factory(DefaultDataSource.Factory(this)) { spec ->
        resolveSpec(spec)
    }

    private fun resolveSpec(spec: androidx.media3.datasource.DataSpec): androidx.media3.datasource.DataSpec {
        val trackId = spec.uri.takeIf { it.scheme == TRACK_SCHEME }?.lastPathSegment ?: return spec
        return when {
            RadioID.isRadio(trackId) -> {
                val stationId = RadioID.unwrap(trackId)
                val station = RadioRegistry.station(stationId) ?: runBlocking {
                    runCatching { RadioDirectory().station(stationId) }.getOrNull()
                } ?: throw IOException("Station not found")
                spec.withUri(station.streamUrl.toUri())
            }
            trackId.startsWith(LOCAL_PREFIX) ->
                graph.localMusic.file(trackId)?.let { spec.withUri(Uri.fromFile(it)) } ?: spec
            else -> {
                val offline = graph.offlineFiles.playlist(trackId)
                spec.withUri(offline?.toUri() ?: resolver.resolve(trackId).toUri())
            }
        }
    }

    private fun audioAttributes() = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    private fun buildPlayer(): ExoPlayer {
        val player = ExoPlayer.Builder(this, SoundRenderersFactory(this, graph.sound, graph.soundLevels))
            .setMediaSourceFactory(mediaSourceFactory())
            .setAudioAttributes(audioAttributes(), /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        return player
    }

    /** Player of the previous track while it fades out under the next one. No effects needed. */
    private fun buildOutgoing(): ExoPlayer = ExoPlayer.Builder(this)
        .setMediaSourceFactory(mediaSourceFactory())
        .setAudioAttributes(audioAttributes(), /* handleAudioFocus = */ false)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()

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
        player.pauseAtEndOfMediaItems = timer != null && timer.minutes == null
        if (timer?.minutes == null) return@collectLatest
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val left = timer.remainingMs(now) ?: break
            if (left == 0L) break
            delay(if (left > SleepTimer.FADE_MS) left - SleepTimer.FADE_MS else FADE_STEP_MS)
        }
        player.pause()
        graph.sleepTimer.value = null
    }

    /**
     * Volume = normalisation gain × fade factor × end of the sleep timer, updated 10 times a second.
     * Also starts the overlap of the next track when the setting is on.
     */
    private suspend fun volumeLoop(player: ExoPlayer) {
        var widgetTick = 0
        while (true) {
            delay(100)
            if (player.mediaItemCount == 0 || player.currentMediaItem == null) {
                if (outgoing != null) stopOutgoing()
                continue
            }
            val prefs = graph.playback.state.value
            val track = player.currentMediaItem!!.toTrack()
            val isLive = track.isLive
            val durationSeconds = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.let { it / 1000.0 }
            val time = player.currentPosition / 1000.0
            trackListening(player, track, time, durationSeconds)
            // Keeps the progress bar of the widget moving while playing (about once a second).
            if (player.isPlaying && ++widgetTick >= 10) {
                widgetTick = 0
                val durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
                MeloWidgets.updateNowPlaying(this, track, true, player.currentPosition.coerceAtLeast(0L), durationMs)
            }
            val boosted = graph.sound.setup.value.booster.isActive
            val loudness = if (isLive || track.isLocal) {
                null
            } else {
                graph.offlineFiles.loudness(track.id) ?: resolver.loudness(track.id)
            }
            // The booster replaces the normalisation, which would cancel its effect.
            val gain = if (prefs.normalizeVolume && !boosted) PlaybackSettings.normalizationGain(loudness) else 1f
            val fade = if (isLive) 1f else PlaybackSettings.fadeFactor(time, durationSeconds, prefs.fadeDuration.toDouble())
            val sleep = graph.sleepTimer.value?.fadeFactor(SystemClock.elapsedRealtime()) ?: 1f
            val target = (gain * fade * sleep).coerceIn(0f, 1f)
            if (abs(player.volume - target) > 0.004f) player.volume = target

            if (!prefs.overlapsTracks || prefs.fadeDuration <= 0f || outgoing != null || isLive || durationSeconds == null) continue
            if (!player.isPlaying) continue
            // The sleep timer "end of track" keeps the normal change of track.
            if (graph.sleepTimer.value?.minutes == null && graph.sleepTimer.value != null) continue
            if (!PlaybackSettings.isInOverlap(time, durationSeconds, prefs.fadeDuration.toDouble())) continue
            val nextIndex = player.currentTimeline.getNextWindowIndex(
                player.currentMediaItemIndex, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled,
            )
            if (nextIndex == C.INDEX_UNSET) continue
            val nextId = player.getMediaItemAt(nextIndex).mediaId
            if (nextId == track.id || RadioID.isRadio(nextId)) continue
            startOverlap(player, durationSeconds - time)
        }
    }

    /** Counts the time really listened to and sends the play to ListenBrainz once the track is complete. */
    private fun trackListening(player: ExoPlayer, track: Track, time: Double, durationSeconds: Double?) {
        if (track.isLive) return
        if (listening?.itemID != track.id) listening = ListeningProgress(track.id)
        val progress = listening ?: return
        if (!player.isPlaying) return
        progress.advance(time)
        val startedAt = progress.takeCompletion(durationSeconds) ?: return
        ListenBrainzScrobbler.recordPlay(this, track, startedAt)
    }

    /** Redraws the now playing widget with the current track and state. */
    private fun updateWidget(player: ExoPlayer) {
        val track = player.currentMediaItem?.toTrack()
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        val elapsed = player.currentPosition.takeIf { it > 0 } ?: 0L
        MeloWidgets.updateNowPlaying(this, track, player.isPlaying, elapsed, duration)
    }

    /** Starts the next track over the end of this one: the old track finishes on a second player. */
    private fun startOverlap(player: ExoPlayer, remainingSeconds: Double) {
        val current = player.currentMediaItem ?: return
        val uri = current.localConfiguration?.uri ?: "$TRACK_SCHEME://track/${current.mediaId}".toUri()
        val startVolume = player.volume
        val previous = buildOutgoing()
        outgoing = previous
        previous.setMediaItem(current.buildUpon().setUri(uri).build())
        previous.seekTo(player.currentPosition)
        previous.volume = startVolume
        previous.prepare()
        previous.playWhenReady = true
        val seconds = remainingSeconds.coerceAtLeast(0.2)
        outgoingJob = scope.launch {
            try {
                val steps = max((seconds / 0.1).toInt(), 1)
                for (step in 1..steps) {
                    delay(100)
                    previous.volume = (startVolume * (1f - step.toFloat() / steps)).coerceIn(0f, 1f)
                }
                previous.pause()
            } finally {
                if (outgoing === previous) {
                    outgoing = null
                    outgoingJob = null
                }
                runCatching { previous.release() }
            }
        }
        // The main player goes on with the next track; its volume rises from zero in volumeLoop.
        player.volume = 0f
        player.seekToNextMediaItem()
        player.prepare()
        player.play()
    }

    private fun stopOutgoing() {
        outgoingJob?.cancel()
        outgoingJob = null
        outgoing?.let { runCatching { it.release() } }
        outgoing = null
    }

    /** Heart button on the lock screen and in the notification: likes the song, or the station. */
    private suspend fun updateLikeButton(player: ExoPlayer) {
        while (true) {
            delay(300)
            val track = player.currentMediaItem?.toTrack()
            if (track == null) {
                if (shownLike != null) {
                    shownLike = null
                    customLayout = emptyList()
                    session?.setCustomLayout(emptyList())
                }
                continue
            }
            val liked = if (track.isLive) RadioID.unwrap(track.id) in radioFavorites else track.id in favoriteIds
            if (shownLike == (track.id to liked)) continue
            shownLike = track.id to liked
            val button = CommandButton.Builder()
                .setDisplayName(if (liked) getString(R.string.unlike) else getString(R.string.like))
                .setIconResId(if (liked) R.drawable.ic_heart else R.drawable.ic_heart_outline)
                .setSessionCommand(SessionCommand(ACTION_LIKE, Bundle.EMPTY))
                .build()
            customLayout = listOf(button)
            session?.setCustomLayout(customLayout)
        }
    }

    override fun onDestroy() {
        stopOutgoing()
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
            listening = null
            updateWidget(player)
            if (player.isPlaying) logPlay()
        }

        /** Adds the track to the history once it is really heard, and only once per playback. */
        private fun logPlay() {
            val track = player.currentMediaItem?.toTrack() ?: return
            if (track.isLive || isLogged) return
            isLogged = true
            scope.launch {
                graph.library.recordPlay(track)
                MeloWidgets.refreshAll(this@PlaybackService)
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (!shuffleModeEnabled) return
            player.setShuffleOrder(
                MeloShuffleOrder.startingAtCurrent(player.mediaItemCount) { player.currentMediaItemIndex },
            )
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updateWidget(player)
            if (!isPlaying) {
                stopOutgoing()
                return
            }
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
            val isStream = !RadioID.isRadio(trackId) && !trackId.startsWith(LOCAL_PREFIX)
            if (isStream) resolver.invalidate(trackId)
            val unavailable = error.isStreamUnavailable()
            if (!unavailable && retriedTrack != trackId) {
                // Probably an expired URL: try once more with a new one.
                retriedTrack = trackId
                player.prepare()
            } else if ((unavailable || RadioID.isRadio(trackId)) && player.hasNextMediaItem() && ++failuresInARow <= MAX_SKIPS) {
                player.seekToNextMediaItem()
                player.prepare()
            }
        }
    }

    private inner class SessionCallback : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> = Futures.immediateFuture(mediaItems.map { it.withStreamUri() })

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == ACTION_LIKE) {
                val track = session.player.currentMediaItem?.toTrack()
                if (track != null) {
                    scope.launch {
                        if (track.isLive) graph.radio.toggle(track) else graph.library.toggleFavorite(track)
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }
    }

    /** Asking again will not make a blocked track available. */
    private class NoUselessRetry : DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
            if (loadErrorInfo.exception.isStreamUnavailable()) C.TIME_UNSET else super.getRetryDelayMsFor(loadErrorInfo)
    }

    private companion object {
        const val ACTION_LIKE = "org.francestudent.melo.LIKE"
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
