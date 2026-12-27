package org.francestudent.melo.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.ui.graphics.toArgb
import org.francestudent.melo.ui.AppSkin
import org.francestudent.melo.ui.Looks
import org.francestudent.melo.ui.SignatureThemes
import org.francestudent.melo.ui.ThemeJson

/** Colors and shapes of the widgets, read from the appearance preferences of the app. */
internal data class WidgetPalette(
    val background: Int,
    val glow: Int,
    val accent: Int,
    val text: Int,
    val secondary: Int,
    val outline: Int,
    val onAccent: Int,
    val elevated: Int,
    val cornerDp: Float,
    val playCornerDp: Float,
    val playPill: Boolean,
    val playCut: Boolean,
)

/**
 * Same role as the iOS `WidgetSkin`: the widgets always use the dark variant of the theme
 * in use (original, signature or custom), and follow it when it changes.
 */
internal object WidgetTheme {
    private const val OPAQUE = 0xFF000000.toInt()
    private const val KEY_SKIN = "appearance.skin"
    private const val KEY_CUSTOM_ID = "appearance.customThemeID"
    private const val KEY_CUSTOM_THEMES = "appearance.customThemes"

    private val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun palette(context: Context): WidgetPalette {
        val prefs = context.applicationContext.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        val skin = AppSkin.fromId(prefs.getString(KEY_SKIN, null)) ?: AppSkin.Vinyl
        val custom = prefs.getString(KEY_CUSTOM_ID, null)?.let { id ->
            runCatching {
                val saved = ThemeJson.decodeArray(prefs.getString(KEY_CUSTOM_THEMES, null).orEmpty())
                (saved + SignatureThemes.all).firstOrNull { it.id.equals(id, ignoreCase = true) }
            }.getOrNull()
        }
        val look = runCatching {
            if (custom != null) Looks.forCustom(custom, true) else Looks.forSkin(skin, true)
        }.getOrElse { Looks.forSkin(skin, true) }
        val colors = look.colors
        val background = colors.background.toArgb() or OPAQUE
        val accent = colors.accent.toArgb() or OPAQUE
        val panel = look.panel
        val corner = if (panel.pill) 24f else panel.radius.coerceIn(0f, 28f)
        return WidgetPalette(
            background = background,
            glow = blend(background, accent, 0.22f),
            accent = accent,
            text = colors.text.toArgb() or OPAQUE,
            secondary = colors.textSecondary.toArgb() or OPAQUE,
            outline = colors.outline.toArgb(),
            onAccent = contrastOn(accent),
            elevated = colors.elevated.toArgb() or OPAQUE,
            cornerDp = corner,
            playCornerDp = look.play.radius.coerceIn(0f, 40f),
            playPill = look.play.pill,
            playCut = look.play.cut,
        )
    }

    /** Rounded background with the gradient of the theme and its outline. */
    fun backgroundBitmap(palette: WidgetPalette, widthPx: Int, heightPx: Int, density: Float): Bitmap {
        val w = widthPx.coerceAtLeast(1)
        val h = heightPx.coerceAtLeast(1)
        val key = "bg:${palette.hashCode()}:$w:$h:$density"
        cache.get(key)?.let { return it }
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = palette.cornerDp * density
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), palette.background, palette.glow, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, paint)
        if (Color.alpha(palette.outline) > 0) {
            val strokeWidth = density.coerceAtLeast(1f)
            val inset = strokeWidth / 2f
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                setStrokeWidth(strokeWidth)
                color = palette.outline
            }
            canvas.drawRoundRect(RectF(inset, inset, w - inset, h - inset), radius, radius, stroke)
        }
        cache.put(key, bitmap)
        return bitmap
    }

    /** Play/pause button background, with the shape of the theme. */
    fun buttonBitmap(palette: WidgetPalette, sizePx: Int, density: Float): Bitmap {
        val size = sizePx.coerceAtLeast(8)
        val key = "btn:${palette.accent}:${palette.playCornerDp}:${palette.playPill}:${palette.playCut}:$size:$density"
        cache.get(key)?.let { return it }
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = when {
            palette.playPill -> size / 2f
            palette.playCut -> (palette.playCornerDp * density).coerceAtMost(size / 2f)
            else -> (palette.playCornerDp * density).coerceAtMost(size / 2f)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accent }
        canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), radius, radius, paint)
        cache.put(key, bitmap)
        return bitmap
    }

    private fun blend(base: Int, other: Int, amount: Float): Int {
        val br = (base ushr 16) and 0xFF
        val bg = (base ushr 8) and 0xFF
        val bb = base and 0xFF
        val or = (other ushr 16) and 0xFF
        val og = (other ushr 8) and 0xFF
        val ob = other and 0xFF
        val r = (br + (or - br) * amount).toInt().coerceIn(0, 255)
        val g = (bg + (og - bg) * amount).toInt().coerceIn(0, 255)
        val b = (bb + (ob - bb) * amount).toInt().coerceIn(0, 255)
        return OPAQUE or (r shl 16) or (g shl 8) or b
    }

    private fun contrastOn(color: Int): Int {
        val r = (color ushr 16) and 0xFF
        val g = (color ushr 8) and 0xFF
        val b = color and 0xFF
        val luminance = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        return if (luminance > 0.55) 0xFF0A0A0A.toInt() else 0xFFFFFFFF.toInt()
    }
}
