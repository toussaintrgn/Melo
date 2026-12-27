package org.francestudent.melo.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.francestudent.melo.R
import org.francestudent.melo.graph
import org.francestudent.melo.playback.EqualizerPreset
import org.francestudent.melo.playback.SoundSetup
import kotlin.math.roundToInt

private val EqualizerPreset.label
get() = when (this) {
    EqualizerPreset.Flat -> R.string.preset_flat
    EqualizerPreset.Bass -> R.string.preset_bass
    EqualizerPreset.Voice -> R.string.preset_voice
    EqualizerPreset.Treble -> R.string.preset_treble
    EqualizerPreset.Party -> R.string.preset_party
    EqualizerPreset.Hardtekk -> R.string.preset_hardtekk
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundSheet(onClose: () -> Unit) {
    val settings = LocalContext.current.graph.sound
    val setup by settings.setup.collectAsStateWithLifecycle()
    ModalBottomSheet(onClose, containerColor = Palette.surface, contentColor = Palette.text) {
        SoundControls(setup, settings::update)
    }
}

/** Booster, visualizer and 5 bands. */
@Composable
fun SoundControls(setup: SoundSetup, onChange: ((SoundSetup) -> SoundSetup) -> Unit) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp),
        Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.equalizer_and_booster), style = Type.body(20.sp, FontWeight.Bold))
        Option(R.string.booster, setup.booster.isEnabled) { isOn ->
            onChange { it.copy(booster = it.booster.copy(isEnabled = isOn)) }
        }
        if (setup.booster.isEnabled) {
            Percent(R.string.booster_power, setup.booster.power) { value ->
                onChange { it.copy(booster = it.booster.copy(power = value)) }
            }
            Percent(R.string.booster_kick, setup.booster.kick) { value ->
                onChange { it.copy(booster = it.booster.copy(kick = value)) }
            }
        }
        Note(R.string.booster_note)
        Option(R.string.visualizer, setup.showsVisualizer) { isOn -> onChange { it.copy(showsVisualizer = isOn) } }
        Note(R.string.visualizer_note)
        Option(R.string.equalizer, setup.isEnabled) { isOn -> onChange { it.copy(isEnabled = isOn) } }
        if (setup.isEnabled) {
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                for (preset in EqualizerPreset.entries) {
                    Chip(preset.label, setup.gains == preset.gains) { onChange { it.copy(gains = preset.gains) } }
                }
            }
            SoundSetup.FREQUENCIES.forEachIndexed { band, frequency ->
                val name = if (frequency >= 1000) "${number(frequency / 1000)} kHz" else "${frequency.toInt()} Hz"
                val gain = setup.gains[band].roundToInt()
                Level(name, "${if (gain > 0) "+" else ""}$gain dB", setup.gains[band], -12f..12f, 23) { value ->
                    onChange {
                        it.copy(gains = it.gains.toMutableList().apply { set(band, value.roundToInt().toFloat()) })
                    }
                }
            }
        }
    }
}

private fun number(value: Double) = java.text.NumberFormat.getInstance().format(value)

@Composable
private fun Option(@StringRes label: Int, isOn: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(isOn, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), Modifier.weight(1f), style = Type.body())
        Switch(isOn, onCheckedChange = null)
    }
}

@Composable
private fun Note(@StringRes text: Int) =
    Text(stringResource(text), Modifier.padding(bottom = 8.dp), Palette.textSecondary, style = Type.body(13.sp))

@Composable
private fun Percent(@StringRes label: Int, value: Float, onChange: (Float) -> Unit) =
    Level(stringResource(label), "${(value * 100).roundToInt()} %", value, 0f..1f, 0, onChange)

@Composable
private fun Level(
    name: String,
    text: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.width(76.dp), style = Type.caption)
        Slider(value, onChange, Modifier.weight(1f).semantics { contentDescription = name }, valueRange = range, steps = steps)
        Text(text, Modifier.width(56.dp), Palette.textSecondary, style = Type.caption, textAlign = TextAlign.End)
    }
}
