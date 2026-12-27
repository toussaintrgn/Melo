package org.francestudent.melo.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.FontRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.francestudent.melo.R
import org.francestudent.melo.model.Track
import java.io.File

/** Picture of a few lines of lyrics, drawn at three times the size of the iOS card. */
object LyricsExtract {
    /** Short extract only: the lyrics belong to their authors. */
    const val MAX_LINES = 4
    private const val WIDTH = 1080
    private const val MARGIN = 84

    /** Extends the selection when the lines stay consecutive and few, otherwise starts a new one. */
    fun selecting(index: Int, selection: IntRange?): IntRange? {
        if (selection == null) return index..index
        if (index in selection) return if (selection.first == selection.last) null else index..index
        val extended = minOf(selection.first, index)..maxOf(selection.last, index)
        return if (extended.last - extended.first < MAX_LINES) extended else index..index
    }

    fun draw(context: Context, track: Track, lines: List<String>): Bitmap {
        fun block(text: String, size: Float, color: Color, @FontRes font: Int): StaticLayout {
            val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
                textSize = size
                this.color = color.toArgb()
                typeface = ResourcesCompat.getFont(context, font)
            }
            return StaticLayout.Builder.obtain(text, 0, text.length, paint, WIDTH - 2 * MARGIN).build()
        }
        // Each block with the space above it.
        val blocks = lines.mapIndexed { index, line ->
            (if (index == 0) 0 else 30) to block(line, 66f, Palette.text, R.font.hardtekk_heading)
        } + listOf(
            60 to block(track.title, 51f, Palette.accent, R.font.hardtekk_bold),
            6 to block(track.artistName, 45f, Palette.textSecondary, R.font.hardtekk_regular),
            60 to block("Melo", 36f, Palette.textSecondary, R.font.hardtekk_bold),
        )
        val image = createBitmap(WIDTH, 2 * MARGIN + blocks.sumOf { (space, block) -> space + block.height })
        val canvas = Canvas(image)
        canvas.drawColor(Palette.background.toArgb())
        var top = MARGIN
        for ((space, block) in blocks) {
            top += space
            canvas.withTranslation(MARGIN.toFloat(), top.toFloat()) { block.draw(this) }
            top += block.height
        }
        return image
    }
}

suspend fun Context.shareLyrics(track: Track, lines: List<String>) {
    val file = File(cacheDir, "shared/lyrics.png")
    withContext(Dispatchers.IO) {
        file.parentFile?.mkdirs()
        val image = LyricsExtract.draw(this@shareLyrics, track, lines)
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    startActivity(Intent.createChooser(send, null))
}
