package org.francestudent.melo.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.francestudent.melo.data.Http
import java.io.File
import java.io.IOException

/** Small square covers kept in the cache: the widgets cannot download images while drawing. */
internal object WidgetCovers {
    private const val MAX_SIDE = 320
    private val memory = LruCache<String, Bitmap>(24)

    suspend fun load(context: Context, url: String?, sidePx: Int): Bitmap? {
        if (url.isNullOrBlank()) return null
        val target = sidePx.coerceIn(32, MAX_SIDE)
        val key = "${url.hashCode()}-$target"
        memory.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val directory = File(context.applicationContext.cacheDir, "widget_covers").apply { mkdirs() }
                val file = File(directory, key)
                val bytes = if (file.isFile) file.readBytes() else download(url)?.also { file.writeBytes(it) }
                val bitmap = decode(bytes, target)
                if (bitmap != null) memory.put(key, bitmap)
                bitmap
            } catch (_: IOException) {
                null
            } catch (_: RuntimeException) {
                null
            }
        }
    }

    private fun download(url: String): ByteArray? {
        val request = Request.Builder().url(url).header("User-Agent", "Melo").build()
        Http.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body.bytes()
        }
    }

    private fun decode(bytes: ByteArray?, sidePx: Int): Bitmap? {
        if (bytes == null || bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= sidePx && bounds.outHeight / (sample * 2) >= sidePx) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }
}
