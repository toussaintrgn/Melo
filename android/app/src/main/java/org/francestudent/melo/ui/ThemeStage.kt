package org.francestudent.melo.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.francestudent.melo.model.Track
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun mix(from: Color, to: Color, amount: Float): Color = lerp(from, to, amount.coerceIn(0f, 1f))

/**
 * Cover area of the full player for the current theme.
 * Hardtekk with its monument stage keeps the original drawing; the other themes use the
 * stage of their theme (turntable, polaroid, screen, halo, disc, mirror ball, cassette,
 * signature scenes), with the same size ratio as iOS.
 */
@Composable
fun ThemeStage(track: Track, size: Dp, isPlaying: Boolean, isBoosted: Boolean, kick: () -> Float) {
    val look = Appearance.look
    if (look.usesMonumentArt) {
        MonumentStage(track, size, isPlaying, isBoosted, kick)
        return
    }
    val stage = look.stage
    val scaled = size * look.stageScale
    val scale by animateFloatAsState(if (isPlaying) 1f else 0.94f, label = "cover")
    val coverSide = when (stage) {
        StageKind.Cover, StageKind.Halo -> 0.82f
        StageKind.Turntable -> 0.8f
        StageKind.Screen -> 0.72f
        StageKind.Poster -> 0.62f
        StageKind.Disc -> 0.74f
        StageKind.MirrorBall -> 0.78f
        StageKind.Cassette -> 0.6f
        StageKind.Polaroid -> 0.64f
        else -> 0.58f
    }
    val filter = if (look.usesHardtekkFonts) darkStageFilter() else null

    Box(Modifier.size(scaled).clipToBounds(), contentAlignment = Alignment.Center) {
        if (stage != StageKind.Cover && stage != StageKind.Polaroid) {
            Canvas(Modifier.fillMaxSize()) {
                drawStageDecoration(stage, look, kick(), isBoosted)
            }
        }
        if (stage == StageKind.Polaroid) {
            Column(
                Modifier
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        rotationZ = -2.5f
                    }
                    .padding(scaled * 0.07f)
                    .background(look.colors.surface, look.panel.shape())
                    .border(look.outlineWidth.dp, Palette.outline, look.panel.shape())
                    .padding(scaled * 0.045f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Artwork(track.artworkUrl, scaled * coverSide, filter = filter)
                Text(
                    track.title,
                    Modifier.padding(top = scaled * 0.03f),
                    color = Palette.text,
                    style = Type.caption.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            if (stage == StageKind.Poster || stage == StageKind.Monument || stage.isSignature) {
                GiantWord(
                    headline(track.title, track.artistName),
                    Modifier.align(Alignment.TopCenter).padding(top = scaled * 0.08f).fillMaxWidth(0.9f).height(scaled * 0.5f),
                    Palette.second.copy(alpha = 0.5f),
                )
            }
            Artwork(
                track.artworkUrl,
                scaled * coverSide,
                Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
                filter = filter,
            )
            if (stage.isSignature) {
                // Thin frame around the scene, and the word of the theme in front when boosted.
                Text(
                    look.backdropWord,
                    Modifier.align(Alignment.BottomEnd).padding(scaled * 0.02f),
                    color = if (isBoosted) Palette.fill else Palette.second.copy(alpha = 0.85f),
                    style = Type.label(11.sp, FontWeight.Bold),
                    maxLines = 1,
                )
            }
        }
    }
}

private fun darkStageFilter(): ColorFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            1.08f, 0f, 0f, 0f, -8f,
            0f, 1.08f, 0f, 0f, -8f,
            0f, 0f, 1.08f, 0f, -8f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
)

private fun DrawScope.drawStageDecoration(stage: StageKind, look: ThemeLook, kick: Float, isBoosted: Boolean) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    val accent = look.colors.accent
    val second = look.colors.second
    val outline = look.colors.outline
    val dark = look.colors.solid
    when (stage) {
        StageKind.Turntable -> {
            // Spinning record behind the cover, with grooves and its label.
            val radius = w * 0.46f
            val angle = kick * 8f
            drawCircle(Color(0xFF101010), radius, Offset(cx, cy))
            for (index in 1..7) {
                drawCircle(outline, radius * index / 8f, Offset(cx, cy), alpha = 0.4f, style = Stroke(width = 1.dp.toPx()))
            }
            drawCircle(accent, radius * 0.3f, Offset(cx, cy))
            drawCircle(second, radius * 0.07f, Offset(cx, cy))
            val armEnd = Offset(cx + radius * 0.88f, cy - radius * 0.5f)
            drawLine(outline, Offset(w * 0.93f, h * 0.08f), armEnd, strokeWidth = 4.dp.toPx(), alpha = 0.85f)
            drawCircle(Palette.fill, 5.dp.toPx(), armEnd)
            // Little accent light for the rotation.
            drawLine(accent, Offset(cx, cy - radius * 0.86f), Offset(cx + cos(angle.toDouble()).toFloat() * radius * 0.1f, cy - radius * 0.86f), strokeWidth = 2.dp.toPx(), alpha = 0.6f)
        }
        StageKind.Screen -> {
            val frame = Size(w * 0.86f, h * 0.72f)
            val topLeft = Offset((w - frame.width) / 2f, (h - frame.height) / 2f)
            drawRoundRect(dark, topLeft, frame, CornerRadius(18.dp.toPx()))
            drawRoundRect(
                if (isBoosted) look.colors.fill else accent,
                topLeft,
                frame,
                CornerRadius(18.dp.toPx()),
                alpha = 0.9f,
                style = Stroke(width = 3.dp.toPx()),
            )
            var y = topLeft.y + 8.dp.toPx()
            while (y < topLeft.y + frame.height - 8.dp.toPx()) {
                drawLine(Color.White, Offset(topLeft.x + 6.dp.toPx(), y), Offset(topLeft.x + frame.width - 6.dp.toPx(), y), strokeWidth = 1.dp.toPx(), alpha = 0.06f)
                y += 5.dp.toPx()
            }
        }
        StageKind.Halo -> {
            drawCircle(
                Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.42f + 0.12f * kick), second.copy(alpha = 0.22f), Color.Transparent),
                    Offset(cx, cy),
                    w * 0.52f,
                ),
                w * 0.52f,
                Offset(cx, cy),
            )
        }
        StageKind.Poster -> {
            drawRect(mix(Palette.background, look.colors.elevated, 0.5f), Offset(0f, 0f), Size(w, h))
            drawRect(accent, Offset(w * 0.06f, h * 0.06f), Size(w * 0.88f, h * 0.88f), alpha = 0.12f)
            drawRect(outline, Offset(w * 0.06f, h * 0.06f), Size(w * 0.88f, h * 0.88f), alpha = 0.85f, style = Stroke(width = look.outlineWidth.dp.toPx()))
            var y = 10.dp.toPx()
            while (y < h) {
                drawLine(outline, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx(), alpha = 0.12f)
                y += 8.dp.toPx()
            }
        }
        StageKind.Disc -> {
            drawCircle(mix(look.colors.elevated, Color.White, 0.35f), w * 0.47f, Offset(cx, cy))
            for (index in 0..4) {
                drawArc(
                    listOf(accent, second, look.colors.fill, Color.White, accent)[index],
                    startAngle = 200f + index * 26f + (kick * 20f),
                    sweepAngle = 22f,
                    useCenter = false,
                    topLeft = Offset(cx - w * 0.44f, cy - w * 0.44f),
                    size = Size(w * 0.88f, w * 0.88f),
                    style = Stroke(width = 6.dp.toPx()),
                    alpha = 0.5f,
                )
            }
            drawCircle(outline, w * 0.47f, Offset(cx, cy), alpha = 0.5f, style = Stroke(width = 1.5.dp.toPx()))
        }
        StageKind.MirrorBall -> {
            val radius = w * 0.46f
            drawCircle(Brush.radialGradient(listOf(mix(look.colors.elevated, Color.White, 0.25f), dark), Offset(cx, cy), radius), radius, Offset(cx, cy))
            for (row in -5..5) {
                val y = cy + row * radius / 5.5f
                for (column in -5..5) {
                    val x = cx + column * radius / 5.5f
                    if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= radius * radius * 0.9f) {
                        val shine = (sin((row * 7 + column * 3 + kick * 12).toDouble()) + 1f) / 2f
                        drawRect(Color.White, Offset(x - 2.dp.toPx(), y - 2.dp.toPx()), Size(4.dp.toPx(), 4.dp.toPx()), alpha = 0.25f + 0.55f * shine.toFloat())
                    }
                }
            }
            for (index in 0..5) {
                val angle = index / 6f * 2f * PI.toFloat()
                drawCircle(second, 3.dp.toPx(), Offset(cx + cos(angle) * radius * 1.15f, cy + sin(angle) * radius * 1.15f), alpha = 0.8f)
            }
        }
        StageKind.Cassette -> {
            val body = Size(w * 0.8f, h * 0.52f)
            val topLeft = Offset((w - body.width) / 2f, (h - body.height) / 2f)
            drawRoundRect(look.colors.elevated, topLeft, body, CornerRadius(10.dp.toPx()))
            drawRoundRect(outline, topLeft, body, CornerRadius(10.dp.toPx()), style = Stroke(width = 2.dp.toPx()))
            drawRoundRect(dark, Offset(topLeft.x + body.width * 0.12f, topLeft.y + body.height * 0.18f), Size(body.width * 0.76f, body.height * 0.36f), CornerRadius(4.dp.toPx()))
            for (side in 0..1) {
                val reel = Offset(topLeft.x + body.width * (0.34f + side * 0.32f), topLeft.y + body.height * 0.36f)
                drawCircle(Palette.background, body.height * 0.12f, reel)
                drawCircle(accent, body.height * 0.05f, reel)
                repeat(6) { tooth ->
                    val angle = tooth / 6f * 2f * PI.toFloat() + (if (side == 0) kick else -kick)
                    drawLine(accent, reel, Offset(reel.x + cos(angle) * body.height * 0.1f, reel.y + sin(angle) * body.height * 0.1f), strokeWidth = 1.5.dp.toPx())
                }
            }
            drawRect(dark, Offset(topLeft.x + body.width * 0.1f, topLeft.y + body.height * 0.82f), Size(body.width * 0.8f, body.height * 0.12f))
            drawLine(outline, Offset(topLeft.x + body.width * 0.12f, topLeft.y + body.height * 0.42f), Offset(topLeft.x + body.width * 0.88f, topLeft.y + body.height * 0.42f), strokeWidth = 1.5.dp.toPx(), alpha = 0.5f)
        }
        else -> drawSignatureDecoration(stage, look, kick, isBoosted)
    }
}

internal fun DrawScope.drawSignatureDecoration(stage: StageKind, look: ThemeLook, kick: Float, isBoosted: Boolean) {
    val w = size.width
    val h = size.height
    val accent = look.colors.accent
    val second = look.colors.second
    val outline = look.colors.outline
    val bg = look.colors.background
    // Common frame: the theme outline around the scene.
    when (stage) {
        StageKind.Acid -> {
            drawCircle(second, w * 0.46f, Offset(w * 0.5f, h * 0.46f), alpha = 0.22f)
            for (index in 0..3) {
                drawCircle(accent, w * (0.3f + index * 0.06f), Offset(w * 0.5f, h * 0.46f), alpha = 0.25f, style = Stroke(width = 3.dp.toPx()))
            }
            drawCircle(accent, 6.dp.toPx(), Offset(w * 0.24f, h * 0.24f))
        }
        StageKind.Drift, StageKind.Metal, StageKind.Warehouse -> {
            val shift = kick * 20f
            for (index in 0..7) {
                drawLine(if (index % 2 == 0) second else accent, Offset(0f, h * (index / 7f)), Offset(w, h * (index / 7f) - 20.dp.toPx() - shift), strokeWidth = (if (index % 3 == 0) 3.dp.toPx() else 1.5.dp.toPx()), alpha = 0.28f)
            }
            if (stage == StageKind.Warehouse) {
                val stripe = 20.dp.toPx()
                var y = h * 0.76f
                while (y < h) {
                    drawLine(accent, Offset(0f, y), Offset(w, y), strokeWidth = 5.dp.toPx(), alpha = 0.6f)
                    y += stripe
                }
            }
        }
        StageKind.Vapor -> {
            drawCircle(second, w * 0.42f, Offset(w * 0.5f, h * 0.38f), alpha = 0.3f)
            for (index in 0..5) {
                val y = h * 0.38f + index * 12.dp.toPx()
                drawLine(bg, Offset(w * 0.1f, y), Offset(w * 0.9f, y), strokeWidth = 4.dp.toPx())
            }
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.25f))), Offset(0f, h * 0.55f), Size(w, h * 0.45f))
        }
        StageKind.Glitch -> {
            drawRect(accent, Offset(w * 0.05f, h * 0.1f), Size(w * 0.9f, 6.dp.toPx()), alpha = 0.8f)
            drawRect(second, Offset(w * 0.1f, h * 0.86f), Size(w * 0.8f, 6.dp.toPx()), alpha = 0.8f)
            for (index in 0..4) {
                drawRect(if (index % 2 == 0) accent else second, Offset(w * (0.1f + index * 0.16f) + kick * 10f, h * 0.22f), Size(w * 0.08f, 3.dp.toPx()), alpha = 0.7f)
            }
        }
        StageKind.Manga -> {
            for (index in 0..27) {
                val angle = index / 28f * 2f * PI.toFloat()
                drawLine(second, Offset(w * 0.5f + cos(angle) * w * 0.32f, h * 0.5f + sin(angle) * w * 0.32f), Offset(w * 0.5f + cos(angle) * w * 0.72f, h * 0.5f + sin(angle) * w * 0.72f), strokeWidth = 2.dp.toPx(), alpha = 0.5f)
            }
        }
        StageKind.Jazz -> {
            drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.45f), Color.Transparent), Offset(w * 0.35f, h * 0.35f), w * 0.6f), w * 0.6f, Offset(w * 0.35f, h * 0.35f))
            drawCircle(second, w * 0.46f, Offset(w * 0.55f, h * 0.52f), alpha = 0.22f, style = Stroke(width = 4.dp.toPx()))
        }
        StageKind.Cathedral -> {
            val path = Path().apply {
                moveTo(w * 0.12f, h * 0.95f)
                lineTo(w * 0.12f, h * 0.42f)
                cubicTo(w * 0.16f, h * 0.18f, w * 0.34f, h * 0.1f, w * 0.5f, h * 0.04f)
                cubicTo(w * 0.66f, h * 0.1f, w * 0.84f, h * 0.18f, w * 0.88f, h * 0.42f)
                lineTo(w * 0.88f, h * 0.95f)
            }
            drawPath(path, accent, alpha = 0.5f, style = Stroke(width = 4.dp.toPx()))
            drawPath(path, accent, alpha = 0.08f)
        }
        StageKind.Woodblock -> {
            drawCircle(accent, w * 0.24f, Offset(w * 0.72f, h * 0.24f), alpha = 0.75f)
            var x = 0f
            var index = 0
            while (x < w * 0.7f) {
                drawArc(second, 190f, 160f, false, Offset(x, h * 0.58f), Size(w * 0.2f, w * 0.2f), alpha = 0.6f, style = Stroke(width = 3.dp.toPx()))
                x += w * 0.16f
                index += 1
            }
        }
        else -> {
            drawRect(outline, Offset(0f, 0f), Size(w, h), alpha = 0.6f, style = Stroke(width = look.outlineWidth.dp.toPx()))
        }
    }
}

/** Seek bar drawing of the current theme. Hardtekk keeps its printed halftone wave. */
fun DrawScope.themedScrubber(kind: ScrubberKind, progress: Float, isDragging: Boolean) {
    if (kind == ScrubberKind.Halftone) {
        halftoneWave(progress, isDragging)
        return
    }
    val accent = Palette.accent
    val outline = Palette.outline
    val cy = center.y
    val w = size.width
    val h = size.height
    when (kind) {
        ScrubberKind.Line -> {
            val y = cy
            drawLine(outline, Offset(0f, y), Offset(w, y), strokeWidth = 4.dp.toPx())
            drawLine(accent, Offset(0f, y), Offset(w * progress, y), strokeWidth = 4.dp.toPx())
            drawCircle(accent, 7.dp.toPx(), Offset(w * progress, y))
        }
        ScrubberKind.Groove -> {
            val stroke = if (isDragging) 4.dp.toPx() else 2.5.dp.toPx()
            for (index in 0..2) {
                val y = cy + (index - 1) * 7.dp.toPx()
                drawLine(outline, Offset(0f, y), Offset(w, y), strokeWidth = 1.5.dp.toPx())
            }
            drawLine(accent, Offset(0f, cy), Offset(w * progress, cy), strokeWidth = stroke)
            drawCircle(accent, 7.dp.toPx(), Offset(w * progress, cy))
            drawCircle(Palette.background, 2.5.dp.toPx(), Offset(w * progress, cy))
        }
        ScrubberKind.Ink -> {
            val height = if (isDragging) h * 0.6f else h * 0.45f
            drawRect(outline, Offset(0f, cy - height / 2), Size(w, height), alpha = 0.4f)
            drawRect(accent, Offset(0f, cy - height / 2), Size(w * progress, height))
            drawRect(accent, Offset(w * progress - 4.dp.toPx(), cy - height * 0.8f), Size(8.dp.toPx(), height * 1.6f))
        }
        ScrubberKind.Meter -> {
            val segments = 24
            val gap = 3.dp.toPx()
            val segWidth = (w - gap * (segments - 1)) / segments
            for (index in 0 until segments) {
                val fraction = (index + 0.5f) / segments
                val color = if (fraction <= progress) accent else outline
                drawRect(color, Offset(index * (segWidth + gap), cy - h * 0.22f), Size(segWidth, h * 0.44f), alpha = if (fraction <= progress) 1f else 0.45f)
            }
        }
        ScrubberKind.Wave -> {
            val path = Path()
            val pathBase = Path()
            val amplitude = if (isDragging) 12.dp.toPx() else 8.dp.toPx()
            val steps = 80
            for (index in 0..steps) {
                val x = w * index / steps
                val y = cy + sin(index / steps * 6f * PI.toFloat() * 2f + progress * 10f) * amplitude
                if (index == 0) { path.moveTo(x, y); pathBase.moveTo(x, cy) } else { path.lineTo(x, y); pathBase.lineTo(x, y) }
            }
            drawPath(pathBase, outline, style = Stroke(width = 2.dp.toPx()))
            drawLine(Color.Transparent, Offset(0f, cy), Offset(w * progress, cy))
            drawCircle(accent, 7.dp.toPx(), Offset(w * progress, cy + sin(progress * 10f) * amplitude * 0.4f))
            drawLine(accent, Offset(0f, cy), Offset(w * progress, cy), strokeWidth = 2.dp.toPx(), alpha = 0.35f)
        }
        ScrubberKind.Gloss -> {
            val radius = h * 0.26f
            drawRoundRect(outline, Offset(0f, cy - radius), Size(w, radius * 2), CornerRadius(radius), alpha = 0.55f)
            drawRoundRect(accent, Offset(0f, cy - radius), Size((w * progress).coerceAtLeast(radius * 2), radius * 2), CornerRadius(radius))
            drawRoundRect(Color.White, Offset(radius * 0.4f, cy - radius * 0.7f), Size((w * progress - radius).coerceAtLeast(0f), radius * 0.45f), CornerRadius(radius * 0.3f), alpha = 0.3f)
        }
        ScrubberKind.Lights -> {
            val bulbs = 16
            for (index in 0 until bulbs) {
                val x = w * (index + 0.5f) / bulbs
                val lit = (index + 0.5f) / bulbs <= progress
                drawCircle(if (lit) accent else outline, (if (lit) 5.dp else 4.dp).toPx(), Offset(x, cy), alpha = if (lit) 1f else 0.5f)
                if (lit) drawCircle(accent, 10.dp.toPx(), Offset(x, cy), alpha = 0.22f)
            }
        }
        else -> {
            // Tape: two rails with ticks.
            val rail = 4.dp.toPx()
            for (index in 0..40) {
                val x = w * index / 40f
                val high = if (index % 2 == 0) 3.dp.toPx() else 0f
                drawLine(if (x <= w * progress) accent else outline, Offset(x, cy - rail - high), Offset(x, cy - rail + high), strokeWidth = 2.dp.toPx())
            }
            drawLine(outline, Offset(0f, cy + rail), Offset(w, cy + rail), strokeWidth = 2.dp.toPx())
            drawLine(accent, Offset(0f, cy + rail), Offset(w * progress, cy + rail), strokeWidth = 2.dp.toPx())
        }
    }
}
