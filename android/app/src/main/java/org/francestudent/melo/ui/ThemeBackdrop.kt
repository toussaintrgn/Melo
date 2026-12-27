package org.francestudent.melo.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.PI

private fun mixColor(from: Color, to: Color, amount: Float): Color = lerp(from, to, amount.coerceIn(0f, 1f))

/** Kinds whose drawing moves when "Fonds animés" is on. */
private fun isAnimated(kind: BackdropKind): Boolean =
    kind == BackdropKind.Lights || kind == BackdropKind.Rain || kind == BackdropKind.Stars ||
        kind == BackdropKind.PopStar || kind == BackdropKind.DanceFloor || kind.isSignature

/**
 * Full-screen background of the current theme. Replaces the old Hardtekk marble backdrop:
 * Hardtekk keeps its marble and giant word, other themes draw their own pattern.
 */
@Composable
fun ThemeBackground(modifier: Modifier = Modifier) {
    val look = Appearance.look
    val kind = look.backdrop
    val strength = look.backdropStrength
    Box(modifier.fillMaxSize().background(Palette.background)) {
        if (kind == BackdropKind.Marble && look.builtIn == AppSkin.Hardtekk) {
            HardtekkBackdrop(strength)
            return@Box
        }
        if (kind == BackdropKind.Plain) return@Box
        val animated = Appearance.movingBackdrops && !reducesMotion() && isAnimated(kind)
        val phase: Float = if (animated) {
            val transition = rememberInfiniteTransition(label = "backdrop")
            val value by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart),
                label = "phase",
            )
            value
        } else {
            0f
        }
        Canvas(Modifier.fillMaxSize()) {
            drawBackdrop(look, phase, strength)
        }
        if (kind == BackdropKind.Marble) {
            GiantWord(
                look.backdropWord,
                Modifier.padding(top = 50.dp).padding(horizontal = 10.dp).fillMaxWidth().height(330.dp),
                Palette.second.copy(alpha = 0.10f * strength),
            )
        }
    }
}

private fun DrawScope.drawBackdrop(look: ThemeLook, time: Float, strength: Float) {
    val accent = look.colors.accent
    val second = look.colors.second
    val outline = look.colors.outline
    val fill = look.colors.fill
    val background = look.colors.background
    val w = size.width
    val h = size.height
    val unit = w / 400f
    when (look.backdrop) {
        BackdropKind.Plain, BackdropKind.Marble -> Unit
        BackdropKind.Gradient -> drawRect(
            Brush.linearGradient(
                listOf(
                    mixColor(background, accent, 0.16f * strength),
                    background,
                    mixColor(background, second, 0.14f * strength),
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
        )
        BackdropKind.Stripes -> {
            val step = 34.dp.toPx()
            val color = outline.copy(alpha = 0.10f * strength)
            var x = -h
            while (x < w + h) {
                drawLine(color, Offset(x, h), Offset(x + h * 0.6f, 0f), strokeWidth = 8.dp.toPx())
                x += step
            }
        }
        BackdropKind.Stars -> {
            val count = 70
            for (index in 0 until count) {
                val px = ((index * 7919) % 10_007) / 10_007f * w
                val py = ((index * 6101) % 9_973) / 9_973f * h * 0.7f
                val twinkle = 0.55f + 0.45f * sin((time * 2f + index) * 2f * PI.toFloat())
                val radius = (0.8f + (index % 3) * 0.6f) * density
                drawCircle(accent.copy(alpha = 0.5f * strength * twinkle), radius, Offset(px, py))
            }
        }
        BackdropKind.Wood -> {
            val color = outline.copy(alpha = 0.24f * strength)
            val step = 14.dp.toPx()
            var index = 0
            var y = 0f
            while (y < h) {
                val bend = 7.dp.toPx() * sin(index * 0.7f)
                val path = Path().apply {
                    moveTo(0f, y)
                    cubicTo(w * 0.3f, y + bend, w * 0.65f, y - bend, w, y + 5.dp.toPx())
                }
                drawPath(path, color, style = Stroke(width = if (index % 3 == 0) 1.5.dp.toPx() else 0.7.dp.toPx()))
                y += step
                index += 1
            }
        }
        BackdropKind.Halftone -> {
            val step = 16.dp.toPx()
            val color = outline.copy(alpha = 0.20f * strength)
            val columns = (w / step).toInt() + 1
            val rows = (h / step).toInt() + 1
            for (row in 0 until rows) for (column in 0 until columns) {
                val distance = hypot((w - column * step) / w, (row * step) / h)
                val diameter = step * 0.85f * (1f - distance).coerceAtLeast(0f)
                if (diameter > 0.4f) drawCircle(color, diameter / 2, Offset(column * step, row * step))
            }
        }
        BackdropKind.Grid -> {
            val step = 42.dp.toPx()
            val color = accent.copy(alpha = 0.09f * strength)
            var x = 0f
            while (x < w) {
                drawLine(color, Offset(x, 0f), Offset(x, h), strokeWidth = 1.dp.toPx())
                x += step
            }
            var y = 0f
            while (y < h) {
                drawLine(color, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                y += step
            }
            drawRect(
                Brush.radialGradient(
                    listOf(second.copy(alpha = 0.16f * strength), Color.Transparent),
                    Offset(w * 0.5f, h * 0.12f),
                    h * 0.6f,
                ),
            )
        }
        BackdropKind.Lights -> {
            val colors = listOf(accent, second, fill)
            for (index in 0..2) {
                val angle = (time + index / 3f) * 2f * PI.toFloat()
                val cx = w * (0.5f + 0.32f * cos(angle + index * 2.1f))
                val cy = h * (0.3f + 0.2f * sin(angle * 1.3f + index))
                drawCircle(
                    Brush.radialGradient(
                        listOf(colors[index].copy(alpha = 0.22f * strength), colors[index].copy(alpha = 0.05f * strength), Color.Transparent),
                        Offset(cx, cy),
                        w * 0.75f,
                    ),
                    w * 0.75f,
                    Offset(cx, cy),
                )
            }
        }
        BackdropKind.PopStar -> {
            val color = second
            val count = 36
            for (index in 0 until count) {
                val px = ((index * 4211) % 9_973) / 9_973f * w
                val py = ((index * 3187) % 9_967) / 9_967f * h
                val pulse = 0.6f + 0.4f * sin((time * 3f + index * 0.37f) * 2f * PI.toFloat())
                val radius = (1.5f + index % 3) * 1.5f * density
                drawCircle(if (index % 2 == 0) color else accent, radius * pulse, Offset(px, py), alpha = 0.28f * strength)
            }
            drawCircle(
                Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.14f * strength), Color.Transparent),
                    Offset(w * 0.8f, h * 0.1f),
                    w * 0.7f,
                ),
                w * 0.7f,
                Offset(w * 0.8f, h * 0.1f),
            )
        }
        BackdropKind.DanceFloor -> {
            val horizon = h * 0.32f
            val color = accent.copy(alpha = 0.10f * strength)
            val secondColor = second.copy(alpha = 0.10f * strength)
            for (index in 0..6) {
                val y = horizon + (h - horizon) * (index / 6f).let { it * it }
                drawLine(color, Offset(0f, y), Offset(w, y), strokeWidth = 1.2.dp.toPx())
            }
            val vanish = w * 0.5f
            for (index in -6..6) {
                drawLine(secondColor, Offset(vanish + index * w * 0.08f, horizon), Offset(vanish + index * w * 0.42f, h), strokeWidth = 1.dp.toPx())
            }
            val beam = (time * 2f) % 1f
            drawCircle(Brush.radialGradient(listOf(fill.copy(alpha = 0.20f * strength), Color.Transparent), Offset(w * beam, 0f), w * 0.7f), w * 0.7f, Offset(w * beam, 0f))
        }
        BackdropKind.Rain -> {
            drawRect(Brush.verticalGradient(listOf(mixColor(background, second, 0.08f * strength), background)))
            val color = second.copy(alpha = 0.20f * strength)
            val step = 24.dp.toPx()
            val length = 26.dp.toPx()
            var x = -h
            while (x < w + h) {
                val shift = (time * 60.dp.toPx()) % (step * 4)
                var y = -length + (x % (step * 2)) + shift
                while (y < h + length) {
                    drawLine(color, Offset(x + y * 0.25f, y), Offset(x + (y + length) * 0.25f, y + length), strokeWidth = 1.2.dp.toPx())
                    y += step * 4
                }
                x += step * 2
            }
        }
        else -> drawSignatureBackdrop(look, time, strength, unit)
    }
}

private fun DrawScope.drawSignatureBackdrop(look: ThemeLook, time: Float, strength: Float, unit: Float) {
    val accent = look.colors.accent
    val second = look.colors.second
    val fill = look.colors.fill
    val w = size.width
    val h = size.height
    val a = strength
    when (look.backdrop) {
        BackdropKind.Acid -> {
            for (index in 0..4) {
                val radius = (w * 0.28f + index * 42.dp.toPx()) * (1f + 0.04f * sin((time * 2f + index) * 2f * PI.toFloat()))
                drawCircle(if (index % 2 == 0) accent else second, radius, Offset(w * 0.5f, h * 0.42f), alpha = 0.10f * a, style = Stroke(width = 3.dp.toPx()))
            }
            drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.16f * a), Color.Transparent), Offset(w * 0.5f, h * 0.42f), w * 0.7f), w * 0.7f, Offset(w * 0.5f, h * 0.42f))
        }
        BackdropKind.Drift -> {
            val shift = (time * 40.dp.toPx())
            var x = -h + shift
            while (x < w + h) {
                drawLine(if ((x / 30).toInt() % 2 == 0) accent else second, Offset(x, h), Offset(x + h * 0.45f, 0f), strokeWidth = 2.dp.toPx(), alpha = 0.14f * a)
                x += 64.dp.toPx()
            }
        }
        BackdropKind.Warehouse -> {
            for (index in 0..5) {
                val x = w * (index + 0.5f) / 6f
                val sweep = sin((time + index * 0.17f) * 2f * PI.toFloat()) * w * 0.06f
                val path = Path().apply {
                    moveTo(x + sweep - 6.dp.toPx(), 0f)
                    lineTo(x + sweep + 6.dp.toPx(), 0f)
                    lineTo(x + w * 0.22f, h * 0.75f)
                    lineTo(x - w * 0.22f, h * 0.75f)
                    close()
                }
                drawPath(path, if (index % 2 == 0) accent else second, alpha = 0.07f * a)
            }
            val stripe = 18.dp.toPx()
            var y = h * 0.78f
            while (y < h) {
                drawLine(accent.copy(alpha = 0.16f * a), Offset(0f, y), Offset(w, y), strokeWidth = 4.dp.toPx())
                y += stripe
            }
        }
        BackdropKind.Vapor -> {
            val sun = Offset(w * 0.5f, h * 0.36f)
            drawCircle(second, w * 0.28f, sun, alpha = 0.18f * a)
            for (index in 0..5) {
                val y = sun.y + index * 14.dp.toPx()
                drawLine(look.colors.background, Offset(sun.x - w * 0.3f, y), Offset(sun.x + w * 0.3f, y), strokeWidth = 3.dp.toPx(), alpha = 0.7f)
            }
            val horizon = h * 0.62f
            for (index in 0..7) {
                val y = horizon + (h - horizon) * (index / 7f).let { it * it * it }
                drawLine(second.copy(alpha = 0.14f * a), Offset(0f, y), Offset(w, y), strokeWidth = 1.2.dp.toPx())
            }
            for (index in -5..5) {
                drawLine(accent.copy(alpha = 0.12f * a), Offset(w * 0.5f + index * 10.dp.toPx(), horizon), Offset(w * 0.5f + index * w * 0.2f, h), strokeWidth = 1.dp.toPx())
            }
            drawRect(Brush.verticalGradient(listOf(mixColor(look.colors.background, second, 0.10f * a), look.colors.background, mixColor(look.colors.background, accent, 0.16f * a))))
        }
        BackdropKind.Metal -> {
            val shift = (time * 24.dp.toPx()) % (40.dp.toPx())
            var x = -h + shift
            while (x < w + h) {
                drawLine(second, Offset(x, h), Offset(x + h * 0.7f, 0f), strokeWidth = 1.4.dp.toPx(), alpha = 0.09f * a)
                x += 40.dp.toPx()
            }
            for (index in 0..30) {
                val px = ((index * 3187) % 9_967) / 9_967f * w
                val py = h - (((time * 0.6f + index * 0.13f) % 1f) * h * 0.7f)
                drawCircle(accent, (1f + index % 3) * 1.4f * density, Offset(px, py), alpha = 0.6f * a)
            }
            drawRect(Brush.radialGradient(listOf(accent.copy(alpha = 0.12f * a), Color.Transparent), Offset(w * 0.5f, h * 0.85f), w * 0.8f))
        }
        BackdropKind.Glitch -> {
            for (index in 0..5) {
                val baseY = h * (index + 0.5f) / 6f
                val jitter = if (sin((time * 4f + index * 1.7f) * 2f * PI.toFloat()) > 0.75f) (index % 2 * 2 - 1) * 8.dp.toPx() else 0f
                drawRect(if (index % 2 == 0) accent else second, Offset(jitter, baseY), Size(w, 2.dp.toPx() + (index % 3) * 1.5.dp.toPx()), alpha = 0.14f * a)
            }
            drawRect(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.12f * a), Color.Transparent, second.copy(alpha = 0.12f * a))))
        }
        BackdropKind.Manga -> {
            for (index in 0..23) {
                val angle = index / 24f * 2f * PI.toFloat()
                val jitter = sin((time + index * 0.1f) * 2f * PI.toFloat()) * 12f
                val width = (if (jitter > 8f) 2.4f else 1.2f) * density
                drawLine(second, Offset(w * 0.5f + cos(angle) * w * 0.4f, h * 0.45f + sin(angle) * h * 0.4f), Offset(w * 0.5f + cos(angle) * w * 1.3f, h * 0.45f + sin(angle) * h * 1.3f), strokeWidth = width, alpha = 0.13f * a)
            }
        }
        BackdropKind.Jazz -> {
            drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.24f * a), Color.Transparent), Offset(w * 0.28f, h * 0.28f), w * 0.65f), w * 0.65f, Offset(w * 0.28f, h * 0.28f))
            drawCircle(Brush.radialGradient(listOf(second.copy(alpha = 0.12f * a), Color.Transparent), Offset(w * 0.78f, h * 0.7f), w * 0.6f), w * 0.6f, Offset(w * 0.78f, h * 0.7f))
            val pulse = 0.8f + 0.2f * sin(time * 2f * PI.toFloat())
            for (index in 0..3) {
                drawCircle(accent, w * (0.12f + index * 0.06f) * pulse, Offset(w * 0.2f, h * 0.16f), alpha = 0.16f * a, style = Stroke(width = 2.dp.toPx()))
            }
        }
        BackdropKind.Cathedral -> {
            val path = Path().apply {
                moveTo(w * 0.5f - w * 0.32f, h)
                lineTo(w * 0.5f - w * 0.32f, h * 0.42f)
                cubicTo(w * 0.5f - w * 0.28f, h * 0.16f, w * 0.5f - w * 0.08f, h * 0.06f, w * 0.5f, h * 0.02f)
                cubicTo(w * 0.5f + w * 0.08f, h * 0.06f, w * 0.5f + w * 0.28f, h * 0.16f, w * 0.5f + w * 0.32f, h * 0.42f)
                lineTo(w * 0.5f + w * 0.32f, h)
            }
            drawPath(path, accent.copy(alpha = 0.14f * a), style = Stroke(width = 3.dp.toPx()))
            drawCircle(accent, w * 0.1f, Offset(w * 0.5f, h * 0.26f), alpha = 0.18f * a)
            drawCircle(second, w * 0.055f, Offset(w * 0.5f, h * 0.26f), alpha = 0.22f * a)
            for (index in 0..9) {
                val px = ((index * 3187) % 9_967) / 9_967f * w
                val py = ((index * 4211) % 9_973) / 9_973f * h * 0.5f
                drawCircle(accent, 1.4f * density, Offset(px, py), alpha = 0.5f * a * (0.6f + 0.4f * sin((time + index) * 2f * PI.toFloat())))
            }
        }
        BackdropKind.Woodblock -> {
            val sun = Offset(w * 0.72f, h * 0.22f)
            drawCircle(accent, w * 0.12f, sun, alpha = 0.55f * a)
            for (index in 0..4) {
                val y = h * (0.62f + index * 0.07f)
                var x = -w * 0.1f
                var step = 0
                while (x < w + w * 0.1f) {
                    val lift = 16.dp.toPx() * (1f + 0.08f * sin((time * 2f + step + index) * 2f * PI.toFloat()))
                    drawArc(
                        second,
                        startAngle = 190f,
                        sweepAngle = 160f,
                        useCenter = false,
                        topLeft = Offset(x, y - lift),
                        size = Size(64.dp.toPx(), 64.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx()),
                        alpha = 0.28f * a,
                    )
                    x += 60.dp.toPx()
                    step += 1
                }
            }
            drawRect(
                Brush.radialGradient(listOf(accent.copy(alpha = 0.08f * a), Color.Transparent), Offset(w * 0.5f, h * 0.5f), w * 0.9f),
            )
        }
        else -> Unit
    }
}
