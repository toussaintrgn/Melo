package org.francestudent.melo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.francestudent.melo.R

/** Small picture of a theme, drawn like the iOS `ThemeEmblem`. */
@Composable
fun ThemeEmblem(look: ThemeLook, size: Dp) {
    val colors = look.colors
    when {
        // A signature scene is its own picture.
        look.stage.isSignature -> SignatureEmblem(look, size)
        look.base == AppSkin.Hardtekk -> Box(Modifier.size(size)) { MonumentArt(size) }
        else -> Canvas(Modifier.size(size)) {
            when (look.base) {
                AppSkin.Vinyl -> vinyl(colors)
                AppSkin.Poster -> poster(colors)
                AppSkin.Arcade -> arcade(colors)
                AppSkin.Aurora -> aurora(colors)
                AppSkin.WhiteGirl -> bow()
                AppSkin.Disco -> mirrorBall(colors)
                AppSkin.Lofi -> cassette(colors)
                AppSkin.Hardtekk -> Unit
            }
        }
    }
}

@Composable
private fun SignatureEmblem(look: ThemeLook, size: Dp) {
    val colors = look.colors
    Box(Modifier.size(size).clipToBounds().background(colors.background), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            // The stage decoration is sized for the full player: draw it large, then shrink it.
            val large = 220.dp.toPx()
            scale(this.size.width / large, Offset.Zero) {
                inset(0f, 0f, this.size.width - large, this.size.height - large) {
                    drawSignatureDecoration(look.stage, look, 0f, false)
                }
            }
        }
        Box(
            Modifier.size(size * 0.56f).background(Brush.linearGradient(listOf(colors.fill, colors.second))),
            Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_music_note), null, Modifier.size(size * 0.3f), colors.onFill)
        }
    }
}

private fun DrawScope.vinyl(colors: ThemeColors) {
    val s = size.width
    drawCircle(Color(0xFF100D0B), s / 2)
    for (index in 0 until 8) {
        val alpha = if (index % 3 == 0) 0.16f else 0.07f
        drawCircle(Color.White.copy(alpha = alpha), s / 2 - s * (0.03f + index * 0.034f), style = Stroke(1.dp.toPx()))
    }
    val shine = Color.White.copy(alpha = 0.16f)
    drawCircle(
        Brush.sweepGradient(
            listOf(Color.Transparent, shine, Color.Transparent, Color.Transparent, shine, Color.Transparent),
        ),
        s / 2,
    )
    drawCircle(colors.fill, s * 0.18f)
    drawCircle(colors.background, s * 0.03f)
}

private fun DrawScope.poster(colors: ThemeColors) {
    val s = size.width
    drawRect(colors.second, Offset(s * 0.05f, s * 0.33f), Size(s * 0.62f, s * 0.62f))
    val center = Offset(s * 0.64f, s * 0.38f)
    drawCircle(colors.fill, s * 0.33f, center)
    drawCircle(colors.outline, s * 0.31f, center, style = Stroke(s * 0.04f))
}

private fun DrawScope.arcade(colors: ThemeColors) {
    val s = size.width
    val counts = listOf(3, 5, 2, 6, 4)
    val left = (s - s * (0.13f * 5 + 0.05f * 4)) / 2
    counts.forEachIndexed { index, count ->
        val color = if (index % 2 == 0) colors.fill else colors.second
        for (row in 0 until count) {
            // Bars stand on the same line, the tallest one centered.
            val y = s * 0.91f - s * 0.1f - row * s * 0.14f
            drawRect(color, Offset(left + index * s * 0.18f, y), Size(s * 0.13f, s * 0.1f))
        }
    }
}

private fun DrawScope.aurora(colors: ThemeColors) {
    val s = size.width
    drawCircle(Brush.linearGradient(listOf(colors.fill, colors.second), Offset(s * 0.1f, s * 0.1f), Offset(s * 0.9f, s * 0.9f)), s * 0.4f)
    val light = Offset(s * 0.38f, s * 0.36f)
    drawCircle(
        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.5f), Color.Transparent), light, s * 0.26f),
        s * 0.26f,
        light,
    )
}

/** Shiny disc, satin bow and sparkle. */
private fun DrawScope.bow() {
    val s = size.width
    val disc = Offset(s / 2, s * 0.58f)
    val radius = s * 0.41f
    drawCircle(
        Brush.sweepGradient(
            listOf(
                Color(0xFFFFC1E3), Color(0xFFE3E8FF), Color(0xFFC5FFF1), Color(0xFFFFF7C2),
                Color(0xFFFF9FD4), Color(0xFFD9C7FF), Color.White, Color(0xFFFFC1E3),
            ),
            disc,
        ),
        radius,
        disc,
    )
    drawCircle(Color(0xFFFF3DA5), s * 0.12f, disc)
    drawCircle(Color.White, s * 0.04f, disc)

    val width = s * 0.7f
    val height = width * 0.78f
    val left = (s - width) / 2
    val top = s * 0.26f - height / 2
    val path = Path()
    for (mirrored in listOf(false, true)) {
        fun x(value: Float) = left + (if (mirrored) 1 - value else value) * width
        fun y(value: Float) = top + value * height
        path.moveTo(x(0.5f), y(0.42f))
        path.cubicTo(x(0.62f), y(0f), x(1f), y(0f), x(0.98f), y(0.36f))
        path.cubicTo(x(0.98f), y(0.72f), x(0.64f), y(0.7f), x(0.5f), y(0.42f))
        path.close()
        path.moveTo(x(0.5f), y(0.42f))
        path.cubicTo(x(0.62f), y(0.6f), x(0.7f), y(0.8f), x(0.82f), y(1f))
        path.lineTo(x(0.68f), y(0.92f))
        path.lineTo(x(0.6f), y(1f))
        path.cubicTo(x(0.57f), y(0.8f), x(0.53f), y(0.6f), x(0.5f), y(0.42f))
        path.close()
    }
    drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFF9AD2), Color(0xFFF0148C)), top, top + height))
    drawPath(path, Color.White.copy(alpha = 0.7f), style = Stroke(maxOf(1f, width * 0.015f)))
    drawOval(Color(0xFFD6006F), Offset(s / 2 - width * 0.085f, top + height * 0.3f), Size(width * 0.17f, height * 0.24f))

    sparkle(Offset(s * 0.82f, s * 0.8f), s * 0.13f)
}

private fun DrawScope.sparkle(center: Offset, radius: Float) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, Color.White)
}

private fun DrawScope.mirrorBall(colors: ThemeColors) {
    val s = size.width
    drawRect(colors.fill, Offset(s * 0.485f, 0f), Size(s * 0.03f, s * 0.2f))
    val side = s * 0.78f
    val origin = Offset((s - side) / 2, (s - side) / 2 + s * 0.07f)
    val ball = Path().apply { addOval(Rect(origin, Size(side, side))) }
    clipPath(ball) {
        drawRect(colors.background, origin, Size(side, side))
        val step = side / 7
        for (row in 0 until 7) {
            for (column in 0 until 7) {
                val shine = (row * 5 + column * 3) % 7
                val color = if (shine == 0) Color.White else if (shine == 3) colors.second else colors.fill
                drawRect(
                    color.copy(alpha = 1 - (row + column) * 0.05f),
                    origin + Offset(column * step, row * step),
                    Size(step - 1.dp.toPx(), step - 1.dp.toPx()),
                )
            }
        }
    }
}

private fun DrawScope.cassette(colors: ThemeColors) {
    val s = size.width
    val width = s * 0.96f
    val height = s * 0.64f
    val left = (s - width) / 2
    val top = (s - height) / 2
    drawRoundRect(colors.fill, Offset(left, top), Size(width, height), CornerRadius(s * 0.09f))
    drawRoundRect(
        Color(0xFFFAF7EC),
        Offset(left + s * 0.09f, top + s * 0.08f),
        Size(width - s * 0.18f, height - s * 0.24f),
        CornerRadius(s * 0.05f),
    )
    drawRect(colors.second, Offset(s * 0.11f, s * 0.31f), Size(s * 0.78f, s * 0.06f))
    for (x in listOf(0.32f, 0.68f)) {
        val reel = Offset(s * x, s * 0.53f)
        drawCircle(Color(0xFF2C3732), s * 0.09f, reel)
        drawCircle(Color.White, s * 0.05f, reel)
    }
}
