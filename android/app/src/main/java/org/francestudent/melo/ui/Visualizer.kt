package org.francestudent.melo.ui

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import org.francestudent.melo.R
import org.francestudent.melo.graph
import org.francestudent.melo.model.Track
import org.francestudent.melo.playback.DropDetector
import org.francestudent.melo.playback.LevelSmoother
import org.francestudent.melo.playback.PlayerState
import org.francestudent.melo.playback.PlayerViewModel

/** What the visuals show at a given time. */
data class SoundFrame(
    val levels: List<Float> = LevelSmoother.SILENCE,
    val kick: Float = 0f,
    val burst: Float = 0f,
)

/** Animations are switched off in the settings of Android. */
@Composable
fun reducesMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/** Follows the sound about 30 times per second while [isRunning], still otherwise. */
@Composable
fun rememberSoundFrame(isRunning: Boolean): State<SoundFrame> {
    val source = LocalContext.current.graph.soundLevels
    return produceState(SoundFrame(), isRunning) {
        value = SoundFrame()
        if (!isRunning) return@produceState
        val smoother = LevelSmoother(source::current)
        val detector = DropDetector()
        while (true) {
            withFrameNanos { nanos ->
                val time = nanos / 1e9
                val levels = smoother.levels(time)
                value = SoundFrame(levels, smoother.kick(time), detector.burst(levels.take(4).average().toFloat(), time))
            }
            delay(20)
        }
    }
}

/** Bars made of printed dots, smaller towards the top: the seek bar of the Hardtekk theme. */
@Composable
fun SoundVisualizer(frame: () -> SoundFrame, modifier: Modifier = Modifier, color: Color = Palette.accent) {
    Canvas(modifier) {
        val levels = frame().levels
        val rows = 5
        val step = size.width / levels.size
        val row = size.height / rows
        val largest = minOf(step, row)
        levels.forEachIndexed { index, level ->
            for (line in 0 until rows) {
                val part = (level * rows - line).coerceIn(if (line == 0) 0.25f else 0f, 1f)
                val diameter = largest * part
                if (diameter <= 0.8f) continue
                drawCircle(color, diameter / 2, Offset((index + 0.5f) * step, size.height - (line + 0.5f) * row))
            }
        }
    }
}

/**
* Full screen, sideways: giant visualizer, title that hits with the kicks, dots exploding on the drops.
* The drawing itself is turned, whatever the rotation lock.
*/
@Composable
fun RaveScreen(track: Track, state: PlayerState, player: PlayerViewModel, onClose: () -> Unit) {
    var showsControls by remember { mutableStateOf(true) }
    // Hides the buttons after a while. A tap brings them back.
    LaunchedEffect(showsControls) {
        if (!showsControls) return@LaunchedEffect
        delay(4000)
        showsControls = false
    }
    BackHandler(onBack = onClose)
    FullScreen()
    val frame by rememberSoundFrame(state.isPlaying)
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
        val isPortrait = maxHeight > maxWidth
        val area = if (isPortrait) DpSize(maxHeight, maxWidth) else DpSize(maxWidth, maxHeight)
        Box(
            Modifier
                .requiredSize(area)
                .graphicsLayer { rotationZ = if (isPortrait) 90f else 0f }
                .clipToBounds()
                .pointerInput(Unit) {}
                .clickable(interactionSource = null, indication = null) { showsControls = !showsControls },
        ) {
            RaveStage(headline(track.title, track.artistName), area) { frame }
            AnimatedVisibility(showsControls, enter = fadeIn(), exit = fadeOut()) {
                RaveControls(track, state, player, onClose)
            }
        }
    }
}

@Composable
fun RaveStage(word: String, area: DpSize, frame: () -> SoundFrame) {
    Box(
        Modifier.size(area).drawBehind {
            val glow = Palette.fill.copy(alpha = 0.16f + 0.22f * frame().burst)
            drawRect(Brush.radialGradient(listOf(glow, Color.Transparent), radius = size.width * 0.55f))
        },
        Alignment.Center,
    ) {
        HalftoneBurst(
            Modifier.size(area.height).graphicsLayer {
                scaleX = 0.6f + 2.2f * (1 - frame().burst)
                scaleY = scaleX
                alpha = 0.55f * frame().burst
            },
            Palette.fill,
        )
        GiantWord(
            word,
            Modifier.offset(y = -area.height * 0.1f).size(area.width * 0.74f, area.height * 0.5f).graphicsLayer {
                scaleX = 1 + 0.12f * frame().kick
                scaleY = scaleX
            },
            Color.White,
        )
        SoundVisualizer(
            frame,
            Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp).size(area.width * 0.84f, area.height * 0.32f),
            Palette.fill,
        )
    }
}

@Composable
private fun RaveControls(track: Track, state: PlayerState, player: PlayerViewModel, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 64.dp).padding(top = 14.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Line(track.title, Type.body(17.sp, FontWeight.SemiBold), color = Color.White)
            Line(track.artistName, Type.caption, color = Palette.textSecondary)
        }
        ActionIcon(
            if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
            if (state.isPlaying) R.string.pause else R.string.play,
            tint = Color.White,
            onClick = player::togglePlay,
        )
        ActionIcon(R.drawable.ic_next, R.string.next, tint = Color.White, enabled = state.hasNext, onClick = player::next)
        Spacer(Modifier.size(8.dp))
        ActionIcon(R.drawable.ic_close, R.string.leave_rave_mode, tint = Color.White, onClick = onClose)
    }
}

/** No system bars, and the screen stays on. */
@Composable
private fun FullScreen() {
    val view = LocalView.current
    val window = LocalActivity.current?.window
    DisposableEffect(view, window) {
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            bars?.show(WindowInsetsCompat.Type.systemBars())
            view.keepScreenOn = false
        }
    }
}
