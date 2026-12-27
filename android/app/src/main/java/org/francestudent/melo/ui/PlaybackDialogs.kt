package org.francestudent.melo.ui

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import org.francestudent.melo.R
import org.francestudent.melo.model.formatDuration
import org.francestudent.melo.playback.PlayerViewModel
import org.francestudent.melo.playback.SleepTimer
import java.text.DecimalFormat
import kotlin.math.roundToInt

@Composable
fun SleepTimerDialog(player: PlayerViewModel, onClose: () -> Unit) {
    val timer by player.sleepTimer.collectAsStateWithLifecycle()
    var custom by rememberSaveable { mutableStateOf("") }
    val customMinutes = custom.toIntOrNull()?.takeIf { it in 1..SleepTimer.MAX_MINUTES }
    val start = { minutes: Int? ->
        player.startSleepTimer(minutes)
        onClose()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.sleep_timer)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                timer?.let { Text(remainingText(it), color = Palette.accent, style = Type.body()) }
                for (minutes in SleepTimer.PRESETS) {
                    Choice(stringResource(R.string.minutes, minutes)) { start(minutes) }
                }
                Choice(stringResource(R.string.end_of_track)) { start(null) }
                OutlinedTextField(
                    value = custom,
                    onValueChange = { text -> custom = text.filter(Char::isDigit).take(4) },
                    label = { Text(stringResource(R.string.other_duration)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = customMinutes != null, onClick = { start(customMinutes) }) {
                Text(stringResource(R.string.start))
            }
        },
        dismissButton = {
            if (timer != null) {
                TextButton(
                    onClick = {
                        player.cancelSleepTimer()
                        onClose()
                    },
                ) { Text(stringResource(R.string.turn_off)) }
            } else {
                TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

@Composable
private fun Choice(label: String, onClick: () -> Unit) {
    Text(
        label,
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        Palette.text,
        style = Type.body(),
    )
}

@Composable
private fun remainingText(timer: SleepTimer): String {
    val left by produceState(timer.remainingMs(SystemClock.elapsedRealtime()), timer) {
        while (true) {
            value = timer.remainingMs(SystemClock.elapsedRealtime())
            delay(1000)
        }
    }
    val remaining = left ?: return stringResource(R.string.end_of_track)
    return stringResource(R.string.time_left, formatDuration((remaining + 999) / 1000))
}

@Composable
fun SpeedDialog(player: PlayerViewModel, onClose: () -> Unit) {
    val state by player.state.collectAsStateWithLifecycle()
    val title = stringResource(R.string.playback_speed)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column {
                Text("×" + DecimalFormat("0.##").format(state.speed), color = Palette.text, style = Type.body())
                Slider(
                    value = state.speed,
                    // Steps of 0.05, without the rounding errors of the slider.
                    onValueChange = { player.setSpeed((it * 20).roundToInt() / 20f) },
                    modifier = Modifier.semantics { contentDescription = title },
                    valueRange = 0.5f..2f,
                    steps = 29,
                )
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
        dismissButton = {
            TextButton(enabled = state.speed != 1f, onClick = { player.setSpeed(1f) }) {
                Text(stringResource(R.string.normal_speed))
            }
        },
    )
}
