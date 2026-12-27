package org.francestudent.melo.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.scale
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap

/** Color of a cover, fading over the background at the top of a page. */
@Composable
fun CoverTint(url: String?) {
    val context = LocalContext.current
    val color by produceState(Color.Transparent, url) {
        val request = ImageRequest.Builder(context).data(url).size(32).allowHardware(false).build()
        val image = context.imageLoader.execute(request).image
        value = image?.let { readableTint(it.toBitmap().scale(1, 1).getPixel(0, 0)) } ?: Color.Transparent
    }
    val shown by animateColorAsState(color, label = "tint")
    Spacer(
        Modifier.fillMaxWidth().height(480.dp).background(
            Brush.verticalGradient(listOf(shown.copy(alpha = shown.alpha * 0.6f), shown.copy(alpha = 0f))),
        ),
    )
}

/** The average of a cover is often too dark or too grey. */
internal fun readableTint(color: Int): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color, hsl)
    if (hsl[1] > 0.08f) hsl[1] = hsl[1].coerceAtLeast(0.45f)
    hsl[2] = hsl[2].coerceIn(0.3f, 0.6f)
    return Color(ColorUtils.HSLToColor(hsl))
}
