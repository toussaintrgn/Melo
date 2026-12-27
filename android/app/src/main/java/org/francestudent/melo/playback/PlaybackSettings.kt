package org.francestudent.melo.playback

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Persisted playback preferences: volume normalisation, fades between tracks and video clips. */
data class PlaybackPrefs(
    val normalizeVolume: Boolean = true,
    /** 0 = off. Fade-out at the end of a track and fade-in at the start of the next one. */
    val fadeDuration: Float = 0f,
    /** Plays the end of a track and the start of the next one together during the fade. */
    val overlapsTracks: Boolean = false,
    /** Shows the YouTube clip instead of the cover in the full player. */
    val showsVideoClips: Boolean = false,
)

/**
 * Saved playback preferences. The `speed` value, written by the playback service, lives in the
 * same preferences file and is left alone here.
 */
class PlaybackSettings(context: Context) {
    private val preferences = context.getSharedPreferences("playback", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<PlaybackPrefs> = _state.asStateFlow()

    fun update(change: (PlaybackPrefs) -> PlaybackPrefs) {
        val changed = change(_state.value)
        val next = changed.copy(fadeDuration = changed.fadeDuration.coerceIn(0f, FADE_MAX))
        _state.value = next
        preferences.edit {
            putBoolean(KEY_NORMALIZE, next.normalizeVolume)
            putFloat(KEY_FADE, next.fadeDuration)
            putBoolean(KEY_OVERLAP, next.overlapsTracks)
            putBoolean(KEY_CLIPS, next.showsVideoClips)
        }
    }

    private fun read(): PlaybackPrefs = PlaybackPrefs(
        normalizeVolume = preferences.getBoolean(KEY_NORMALIZE, true),
        fadeDuration = preferences.getFloat(KEY_FADE, 0f).takeIf { it.isFinite() }
            ?.coerceIn(0f, FADE_MAX) ?: 0f,
        overlapsTracks = preferences.getBoolean(KEY_OVERLAP, false),
        showsVideoClips = preferences.getBoolean(KEY_CLIPS, false),
    )

    companion object {
        const val FADE_MAX = 12f
        private const val KEY_NORMALIZE = "normalizeVolume"
        private const val KEY_FADE = "fadeDuration"
        private const val KEY_OVERLAP = "overlapsTracks"
        private const val KEY_CLIPS = "showsVideoClips"

        // MARK: - Pure rules (unit-tested, same as iOS)

        /**
         * Gain that brings a track to YouTube's target loudness. Only quiet-down is applied
         * (volume cannot go above 1), with a floor so a wrong value never mutes a track.
         */
        fun normalizationGain(loudnessDB: Double?): Float {
            if (loudnessDB == null || loudnessDB <= 0.0) return 1f
            return max(10.0.pow(-loudnessDB / 20.0), 0.25).toFloat()
        }

        /**
         * Fade factor at `time` in a track of `duration`: rises over the first `fade` seconds,
         * falls over the last `fade` seconds, 1 in between. Short tracks use at most a third each side.
         */
        fun fadeFactor(timeSeconds: Double, durationSeconds: Double?, fade: Double): Float {
            if (fade <= 0.0) return 1f
            val length = durationSeconds?.let { min(fade, it / 3) } ?: fade
            if (length <= 0.0) return 1f
            var factor = min(1.0, max(0.0, timeSeconds / length))
            if (durationSeconds != null) {
                factor = min(factor, max(0.0, (durationSeconds - timeSeconds) / length))
            }
            return factor.toFloat()
        }

        /**
         * True during the last `fade` seconds, when the next track may start over this one.
         * Too close to the end, the normal change of track is cleaner.
         */
        fun isInOverlap(timeSeconds: Double, durationSeconds: Double, fade: Double): Boolean {
            val remaining = durationSeconds - timeSeconds
            return fade > 0.0 && remaining > 0.5 && remaining <= min(fade, durationSeconds / 3)
        }
    }
}
