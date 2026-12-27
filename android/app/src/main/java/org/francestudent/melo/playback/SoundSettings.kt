package org.francestudent.melo.playback

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.tanh

/**
* Louder and heavier sound, for hardtekk: more kick, more level, and a soft saturation
* that keeps the signal under the maximum.
*/
data class BoosterSetup(
    val isEnabled: Boolean = false,
    /** 0..1, up to [MAX_POWER_GAIN] dB. */
    val power: Float = 0.5f,
    /** 0..1, up to [MAX_KICK_GAIN] dB below [KICK_FREQUENCY]. */
    val kick: Float = 0.5f,
) {
    val isActive get() = isEnabled && (power > 0 || kick > 0)

    /** Button of the player. With both levels at 0, switching it on would change nothing. */
    fun toggled(): BoosterSetup =
        if (!isEnabled && power == 0f && kick == 0f) BoosterSetup(isEnabled = true) else copy(isEnabled = !isEnabled)

    companion object {
        const val MAX_POWER_GAIN = 12.0
        const val MAX_KICK_GAIN = 9.0
        const val KICK_FREQUENCY = 90.0

        /** Unchanged up to the knee, then rounded: never goes above 0.97. */
        fun softClip(value: Float): Float {
            val level = abs(value)
            if (level <= 0.7f) return value
            val rounded = 0.7f + 0.27f * tanh((level - 0.7f) / 0.27f)
            return if (value < 0) -rounded else rounded
        }
    }
}

/** Gains in dB of the 5 bands, the booster and the visualizer. */
data class SoundSetup(
    val isEnabled: Boolean = false,
    val gains: List<Float> = List(FREQUENCIES.size) { 0f },
    val booster: BoosterSetup = BoosterSetup(),
    /** Does not change the sound, but has to measure it. */
    val showsVisualizer: Boolean = false,
) {
    /** The 5 bands change something. */
    val isEqualizerActive get() = isEnabled && gains.any { it != 0f }
    val changesSound get() = isEqualizerActive || booster.isActive

    companion object {
        val FREQUENCIES = listOf(60.0, 230.0, 910.0, 3_600.0, 14_000.0)
        const val MAX_GAIN = 12f
    }
}

enum class EqualizerPreset(vararg gains: Int) {
    Flat(0, 0, 0, 0, 0),
    Bass(7, 4, 0, 0, 0),
    Voice(-3, 0, 4, 3, -1),
    Treble(0, 0, 0, 3, 6),
    Party(6, 2, -1, 2, 5),
    Hardtekk(8, 3, -2, 3, 4),
    ;

    val gains: List<Float> = gains.map { it.toFloat() }
}

/** Saved sound settings, read by the audio thread. */
class SoundSettings(context: Context) {
    private val preferences = context.getSharedPreferences("sound", Context.MODE_PRIVATE)
    private val _setup = MutableStateFlow(read())
    val setup: StateFlow<SoundSetup> = _setup.asStateFlow()

    fun update(change: (SoundSetup) -> SoundSetup) {
        val setup = change(_setup.value)
        _setup.value = setup
        preferences.edit {
            putBoolean("equalizer", setup.isEnabled)
            putString("gains", setup.gains.joinToString(";"))
            putBoolean("booster", setup.booster.isEnabled)
            putFloat("power", setup.booster.power)
            putFloat("kick", setup.booster.kick)
            putBoolean("visualizer", setup.showsVisualizer)
        }
    }

    private fun read(): SoundSetup {
        val saved = preferences.getString("gains", null)?.split(";").orEmpty()
        return SoundSetup(
            isEnabled = preferences.getBoolean("equalizer", false),
            gains = List(SoundSetup.FREQUENCIES.size) { band ->
                val gain = saved.getOrNull(band)?.toFloatOrNull()?.takeIf { it.isFinite() } ?: 0f
                gain.coerceIn(-SoundSetup.MAX_GAIN, SoundSetup.MAX_GAIN)
            },
            booster = BoosterSetup(
                isEnabled = preferences.getBoolean("booster", false),
                power = preferences.getFloat("power", 0.5f).coerceIn(0f, 1f),
                kick = preferences.getFloat("kick", 0.5f).coerceIn(0f, 1f),
            ),
            showsVisualizer = preferences.getBoolean("visualizer", false),
        )
    }
}
