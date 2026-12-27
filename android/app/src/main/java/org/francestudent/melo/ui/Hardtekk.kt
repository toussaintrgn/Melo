package org.francestudent.melo.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import org.francestudent.melo.model.Track
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

// Hardtekk: black and white marble, giant narrow letters, small red type, film grain and halftone light.
// Same drawings and proportions as ThemeHardtekk.swift.

private val Ink = Color(0xFF070707)
private val CreditsRed = Color(0xFFFF3B3B)
private val BoostedRed = Color(0xFFFF1020)

/** One word stretched to fill the whole area, like the title of a gym phonk cover. */
@Composable
fun GiantWord(word: String, modifier: Modifier = Modifier, color: Color = Color(0xFF8C8C8C)) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier.clearAndSetSemantics {}) {
        val text = measurer.measure(word, Type.heading(100.sp), softWrap = false, maxLines = 1)
        if (text.size.width == 0) return@Canvas
        val fontSize = 100.sp.toPx()
        // Only the height of the capitals is kept: the empty space around them is cropped.
        val visible = fontSize * CAPITAL_HEIGHT
        clipRect {
            withTransform({
                scale(size.width / text.size.width, size.height / visible, Offset.Zero)
                translate(top = visible - text.firstBaseline)
            }) { drawText(text, color) }
        }
    }
}

private const val CAPITAL_HEIGHT = 0.711f

/** First word long enough to be read, in capitals. */
fun headline(title: String, artist: String = ""): String {
    val words = "$title $artist".split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
    val word = words.firstOrNull { it.length >= 3 } ?: words.firstOrNull() ?: "HARDTEKK"
    return word.take(9).uppercase()
}

/** Fixed film grain: it never moves between two redraws. */
@Composable
fun FilmGrain(modifier: Modifier = Modifier, count: Int = 900) {
    Spacer(
        modifier.fillMaxSize().drawWithCache {
            val dots = List(count) { index ->
                Offset(
                    (index * 7919 % 10_007) / 10_007f * size.width,
                    (index * 6101 % 9_973) / 9_973f * size.height,
                )
            }
            val light = dots.filterIndexed { index, _ -> index % 2 == 0 }
            val dark = dots.filterIndexed { index, _ -> index % 2 == 1 }
            val side = 1.2.dp.toPx()
            onDrawBehind {
                drawPoints(light, PointMode.Points, Color.White.copy(alpha = 0.13f), side)
                drawPoints(dark, PointMode.Points, Color.Black.copy(alpha = 0.3f), side)
            }
        },
    )
}

/** Burst of light made of printed dots. */
@Composable
fun HalftoneBurst(modifier: Modifier = Modifier, color: Color = Color.White) {
    Canvas(modifier) {
        val step = size.minDimension / 17
        for (row in -8..8) {
            for (column in -8..8) {
                val distance = hypot(row.toFloat(), column.toFloat()) / 8.5f
                val diameter = step * 1.35f * (1 - distance).coerceAtLeast(0f)
                if (diameter > 0.3f) {
                    drawCircle(color, diameter / 2, center + Offset(column * step, row * step))
                }
            }
        }
    }
}

/** Full-screen background of the app: the pattern of the current theme. */
@Composable
fun MarbleBackdrop(modifier: Modifier = Modifier) {
    ThemeBackground(modifier)
}

/** Hardtekk background: marble glow, giant word and fixed film grain. */
@Composable
internal fun HardtekkBackdrop(strength: Float = 1f) {
    Box(
        Modifier.fillMaxSize().background(Palette.background).drawWithCache {
            val glow = Brush.radialGradient(
                listOf(Palette.second.copy(alpha = 0.2f * strength), Palette.second.copy(alpha = 0f)),
                center = Offset(size.width, 0f),
                radius = 460.dp.toPx(),
            )
            onDrawBehind { drawRect(glow) }
        },
    ) {
        GiantWord(
            "HARDTEKK",
            Modifier.padding(top = 50.dp).padding(horizontal = 10.dp).fillMaxWidth().height(330.dp),
            Palette.second.copy(alpha = 0.07f * strength),
        )
        FilmGrain(count = 2_400)
    }
}

/** Black and white, with more contrast: the look of every big cover of the theme. */
fun blackAndWhite(contrast: Float): ColorFilter {
    val red = 0.2126f * contrast
    val green = 0.7152f * contrast
    val blue = 0.0722f * contrast
    val shift = 127.5f * (1 - contrast)
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                red, green, blue, 0f, shift,
                red, green, blue, 0f, shift,
                red, green, blue, 0f, shift,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}

private val StageFilter = blackAndWhite(1.25f)
private val CoverFilter = blackAndWhite(1.2f)

/**
* Player: black and white cover in front of the giant title, with red credits in the corners.
* The title hits with the kicks when the visualizer is on; the red spreads with the booster.
*/
@Composable
fun MonumentStage(track: Track, size: Dp, isPlaying: Boolean, isBoosted: Boolean = false, kick: () -> Float = { 0f }) {
    val scale by animateFloatAsState(if (isPlaying) 1f else 0.94f, label = "cover")
    val light by animateFloatAsState(if (isPlaying) 1f else 0.35f, label = "light")
    Box(Modifier.size(size).clipToBounds().background(Ink)) {
        GiantWord(
            headline(track.title, track.artistName),
            Modifier.align(Alignment.TopCenter).padding(top = size * 0.08f).size(size * 0.92f, size * 0.8f).graphicsLayer {
                val strength = kick()
                val time = System.nanoTime() / 1e9
                scaleX = 1 + 0.14f * strength
                scaleY = scaleX
                translationX = 3.dp.toPx() * strength * sin(time * 71).toFloat()
                translationY = 3.dp.toPx() * strength * sin(time * 53).toFloat()
            },
            if (isBoosted) Color(0xFFC4141F) else Color(0xFF8C8C8C),
        )
        Artwork(
            track.artworkUrl,
            size * 0.7f,
            Modifier
                .align(Alignment.BottomCenter)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .dropShadow(RectangleShape, Shadow(radius = 26.dp, color = Color.Black)),
            StageFilter,
        )
        Spacer(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.65f)),
            ),
        )
        HalftoneBurst(
            Modifier.offset(size * 0.72f, size * 0.59f).size(size * 0.26f).alpha(light),
        )
        FilmGrain()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = size * 0.04f).padding(top = size * 0.022f)
                .clearAndSetSemantics {},
            Arrangement.spacedBy(20.dp),
        ) {
            val red = if (isBoosted) BoostedRed else CreditsRed
            Credit(track.artistName, red, Modifier.weight(1f), TextAlign.Start)
            Credit(track.title, red, Modifier.weight(1f), TextAlign.End)
        }
        Spacer(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.16f)))
    }
}

@Composable
private fun Credit(text: String, color: Color, modifier: Modifier, align: TextAlign) {
    Text(
        text.uppercase(),
        modifier,
        color = color,
        style = Type.body(11.sp, FontWeight.Bold),
        textAlign = align,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Cover of a playlist page, in front of the first word of its name. */
@Composable
fun MonumentCover(title: String, urls: List<String>, size: Dp = 230.dp) {
    val look = Appearance.look
    if (!look.usesMonumentArt) {
        Box(Modifier.size(size * 1.2f, size * 1.06f).padding(top = 6.dp), Alignment.Center) {
            Mosaic(urls, size * 0.86f, filter = null)
        }
        return
    }
    Box(Modifier.size(size * 1.36f, size * 1.12f)) {
        GiantWord(
            headline(title),
            Modifier.fillMaxWidth().height(size * 0.85f),
            Palette.second.copy(alpha = 0.45f),
        )
        Mosaic(
            urls,
            size * 0.86f,
            Modifier
                .align(Alignment.BottomCenter)
                .dropShadow(RectangleShape, Shadow(radius = 20.dp, color = Color.Black.copy(alpha = 0.6f))),
            CoverFilter,
        )
    }
}

/** Marble column in front of giant letters; the emblem of the other themes is their giant word. */
@Composable
fun MonumentEmblem(size: Dp, modifier: Modifier = Modifier) {
    val look = Appearance.look
    if (!look.usesMonumentArt) {
        Box(
            modifier.size(size).clip(look.panel.shape()).background(Palette.elevated)
                .border(look.outlineWidth.dp, Palette.outline, look.panel.shape()),
            Alignment.Center,
        ) {
            GiantWord("MELO", Modifier.fillMaxSize().padding(size * 0.12f), Palette.accent.copy(alpha = 0.9f))
        }
        return
    }
    val marble = Brush.horizontalGradient(listOf(Color(0xFFF2F2F2), Color(0xFF8A8A8A), Color(0xFF2A2A2A)))
    Box(modifier.size(size).clipToBounds().background(Ink)) {
        GiantWord("HT", Modifier.fillMaxSize().padding(size * 0.08f), Color(0xFF707070))
        Column(
            Modifier.fillMaxSize().padding(top = size * 0.24f),
            Arrangement.spacedBy(size * 0.02f),
            Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.size(size * 0.5f, size * 0.08f).background(marble))
            Spacer(Modifier.size(size * 0.4f, size * 0.05f).background(marble))
            Row(Modifier.width(size * 0.32f).weight(1f), Arrangement.spacedBy(size * 0.02f)) {
                repeat(4) { Spacer(Modifier.weight(1f).fillMaxHeight().background(marble)) }
            }
        }
        HalftoneBurst(Modifier.offset(size * 0.56f, size * 0.48f).size(size * 0.4f))
        Spacer(
            Modifier.offset(size * 0.06f, size * 0.0425f).size(size * 0.24f, size * 0.035f)
                .background(Color(0xFFE0202A)),
        )
    }
}

/** Seek bar: printed dots shaped like a sound wave. */
fun DrawScope.halftoneWave(progress: Float, isDragging: Boolean) {
    val step = 6.dp.toPx()
    val columns = (size.width / step).toInt().coerceAtLeast(1)
    val force = if (isDragging) 1.25f else 1f
    for (column in 0 until columns) {
        val beat = 1 - (column % 9) / 9f
        val color = if (column.toFloat() / columns < progress) Palette.accent else Color.White.copy(alpha = 0.25f)
        for (row in -3..3) {
            val diameter = (step * force * (0.35f + beat - abs(row) * 0.28f)).coerceAtMost(step)
            if (diameter > 0.8.dp.toPx()) {
                drawCircle(color, diameter / 2, Offset((column + 0.5f) * step, center.y + row * step))
            }
        }
    }
}

/** Progress of the mini player: one line of dots. */
fun DrawScope.halftoneLine(progress: Float) {
    val step = 5.dp.toPx()
    val end = size.width * progress
    var start = 0f
    while (start < size.width) {
        drawCircle(
            if (start < end) Palette.accent else Palette.outline,
            1.75.dp.toPx(),
            Offset(start + step / 2, center.y),
        )
        start += step
    }
}

/** Mark of the selected row: the shape follows the theme (dot, block, pixels, heart…). */
@Composable
fun SelectionBar(isOn: Boolean) {
    val mark = Appearance.look.mark
    Canvas(Modifier.size(6.dp, 14.dp)) {
        if (!isOn) return@Canvas
        val color = Palette.accent
        val w = size.width
        val h = size.height
        when (mark) {
            MarkKind.Dot -> drawCircle(color, size.minDimension / 2, center)
            MarkKind.Block -> drawRect(color)
            MarkKind.Pixels -> {
                drawRect(color, Offset(0f, 0f), Size(w, h * 0.36f))
                drawRect(color, Offset(0f, h * 0.64f), Size(w, h * 0.36f))
            }
            MarkKind.Capsule -> drawRoundRect(color, cornerRadius = CornerRadius(size.minDimension / 2))
            MarkKind.Slab -> drawRect(color, Offset(w * 0.25f, 0f), Size(w * 0.5f, h))
            MarkKind.Heart -> {
                val path = Path().apply {
                    moveTo(w / 2f, h)
                    lineTo(0f, h * 0.38f)
                    lineTo(w, h * 0.38f)
                    close()
                }
                drawPath(path, color)
                drawCircle(color, w * 0.3f, Offset(w * 0.28f, h * 0.28f))
                drawCircle(color, w * 0.3f, Offset(w * 0.72f, h * 0.28f))
            }
            MarkKind.Sparkle -> {
                val path = Path().apply {
                    moveTo(w / 2f, 0f)
                    lineTo(w * 0.62f, h * 0.38f)
                    lineTo(w, h / 2f)
                    lineTo(w * 0.62f, h * 0.62f)
                    lineTo(w / 2f, h)
                    lineTo(w * 0.38f, h * 0.62f)
                    lineTo(0f, h / 2f)
                    lineTo(w * 0.38f, h * 0.38f)
                    close()
                }
                drawPath(path, color)
            }
            MarkKind.Square -> drawRoundRect(color, cornerRadius = CornerRadius(2.dp.toPx()))
        }
    }
}
