package org.francestudent.melo.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.annotation.StringRes
import org.francestudent.melo.R
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.Base64
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.math.max

/** Result of a received `melo://theme` link. */
sealed interface ThemeLinkResult {
    data class Theme(val theme: CustomTheme) : ThemeLinkResult

    data class Error(@StringRes val message: Int) : ThemeLinkResult
}

/**
 * Themes as a file, a `melo://theme` link or a QR code containing that link.
 * Same format as the iOS `ThemeSharing`: the link carries the zlib-compressed envelope in
 * base64url without padding.
 */
object ThemeSharing {
    const val LINK_SCHEME = "melo"
    const val LINK_HOST = "theme"
    const val LINK_LIMIT = 4_000

    /** New identifier: importing never replaces a theme. */
    @Throws(ThemeReadException::class)
    fun theme(text: String): CustomTheme = ThemeJson.parseEnvelope(text).copy(id = UUID.randomUUID().toString())

    /** Theme from the gallery: unreadable colors are corrected, whoever made the theme. */
    @Throws(ThemeReadException::class)
    fun galleryTheme(text: String): CustomTheme = theme(text).let { it.copy(colors = CustomColors.madeReadable(it.colors)) }

    fun fileName(theme: CustomTheme): String {
        val safe = theme.name.map { if (it.isLetterOrDigit()) it else '-' }.joinToString("")
        return "Theme-${safe.ifEmpty { "Melo" }}.json"
    }

    /** Writes the theme in [directory] for the share sheet. */
    fun writeFile(directory: File, theme: CustomTheme): File {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create folder")
        val file = File(directory, fileName(theme))
        file.writeText(ThemeJson.encodeEnvelope(theme))
        return file
    }

    // MARK: - Link

    /** Link of the theme, or null when it is too large to be shared as a link. */
    fun link(theme: CustomTheme): String? {
        return try {
            val raw = ThemeJson.encodeEnvelope(theme.sanitized()).toByteArray(Charsets.UTF_8)
            val deflater = Deflater()
            val packed = ByteArrayOutputStream()
            try {
                deflater.setInput(raw)
                deflater.finish()
                val buffer = ByteArray(1024)
                while (!deflater.finished()) {
                    val count = deflater.deflate(buffer)
                    if (count > 0) packed.write(buffer, 0, count)
                }
            } finally {
                deflater.end()
            }
            val text = Base64.getUrlEncoder().withoutPadding().encodeToString(packed.toByteArray())
            val link = "melo://theme?d=$text"
            link.takeIf { it.length <= LINK_LIMIT }
        } catch (_: Exception) {
            null
        }
    }

    fun isThemeLink(uri: Uri?): Boolean =
        uri != null &&
            uri.scheme.equals(LINK_SCHEME, ignoreCase = true) &&
            uri.host.equals(LINK_HOST, ignoreCase = true)

    fun isThemeLink(link: String): Boolean = isThemeLink(Uri.parse(link.trim()))

    /** Reads a theme from a `melo://theme` link. The result always has a new identifier. */
    @Throws(ThemeReadException::class)
    fun themeFromLink(link: String): CustomTheme {
        val text = link.trim()
        if (text.length > LINK_LIMIT) throw ThemeReadException(ThemeReadError.Unreadable)
        val uri = Uri.parse(text)
        if (!isThemeLink(uri)) throw ThemeReadException(ThemeReadError.Unreadable)
        val packedText = uri.getQueryParameter("d") ?: throw ThemeReadException(ThemeReadError.Unreadable)
        val packed = try {
            Base64.getUrlDecoder().decode(packedText)
        } catch (_: IllegalArgumentException) {
            throw ThemeReadException(ThemeReadError.Unreadable)
        }
        val raw = inflate(packed) ?: throw ThemeReadException(ThemeReadError.Unreadable)
        return theme(String(raw, Charsets.UTF_8))
    }

    /** Accepts either a `melo://theme` link or the text of a theme file. */
    @Throws(ThemeReadException::class)
    fun themeFromText(text: String): CustomTheme {
        val trimmed = text.trim()
        return if (isThemeLink(trimmed)) themeFromLink(trimmed) else theme(trimmed)
    }

    /** Reads the link carried by an intent. Never throws. */
    fun readLink(uri: Uri): ThemeLinkResult {
        if (!isThemeLink(uri)) return ThemeLinkResult.Error(R.string.theme_import_error)
        return try {
            ThemeLinkResult.Theme(themeFromLink(uri.toString()))
        } catch (error: ThemeReadException) {
            ThemeLinkResult.Error(
                if (error.error == ThemeReadError.NewerVersion) R.string.theme_import_newer else R.string.theme_import_error,
            )
        } catch (_: Exception) {
            ThemeLinkResult.Error(R.string.theme_import_error)
        }
    }

    /** Saves a theme received by link, or applies it directly when [applyNow] is true. */
    fun receive(context: Context, uri: Uri, applyNow: Boolean = false): ThemeLinkResult {
        val result = readLink(uri)
        if (result is ThemeLinkResult.Theme) {
            if (applyNow) Appearance.apply(result.theme) else Appearance.save(result.theme)
        }
        return result
    }

    private fun inflate(packed: ByteArray): ByteArray? {
        val inflater = Inflater()
        val output = ByteArrayOutputStream()
        return try {
            inflater.setInput(packed)
            val buffer = ByteArray(2048)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) return null
                } else {
                    output.write(buffer, 0, count)
                    if (output.size() > ThemeJson.MAX_SIZE) return null
                }
            }
            output.toByteArray()
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }

    // MARK: - QR code

    /** QR code of the theme's link, or null when the link cannot be encoded. */
    fun qrBitmap(theme: CustomTheme, sizePx: Int = 1024): Bitmap? {
        val link = link(theme) ?: return null
        return qrBitmapForText(link, sizePx)
    }

    fun qrBitmapForText(text: String, sizePx: Int = 1024): Bitmap? {
        val modules = QrEncoder.encode(text) ?: return null
        val count = modules.size
        val quiet = 4
        val total = count + quiet * 2
        val cell = max(1, sizePx / total)
        val side = cell * total
        val pixels = IntArray(side * side) { Color.WHITE }
        for (y in 0 until count) {
            val row = modules[y]
            for (x in 0 until count) {
                if (!row[x]) continue
                val left = (x + quiet) * cell
                val top = (y + quiet) * cell
                for (dy in 0 until cell) {
                    val start = (top + dy) * side + left
                    for (dx in 0 until cell) pixels[start + dx] = Color.BLACK
                }
            }
        }
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, side, 0, 0, side, side)
        return bitmap
    }
}

/**
 * Small QR code encoder in pure Kotlin: byte mode, error correction level L, versions 1 to 40.
 * Same output as the standard encoder (verified against qrencode).
 */
private object QrEncoder {
    private val ECC_PER_BLOCK = intArrayOf(
        0, 7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28,
        28, 28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30,
    )

    private val NUM_BLOCKS = intArrayOf(
        0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7,
        8, 8, 9, 9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25,
    )

    fun encode(text: String): Array<BooleanArray>? {
        val bytes = text.toByteArray(Charsets.UTF_8)
        var version = 0
        for (v in 1..40) {
            val countBits = if (v <= 9) 8 else 16
            val needed = 4 + countBits + bytes.size * 8
            if (needed <= dataCapacity(v) * 8) {
                version = v
                break
            }
        }
        if (version == 0) return null
        val data = encodeData(bytes, version)
        val codewords = addEcc(data, version)
        var best: Array<BooleanArray>? = null
        var bestPenalty = Int.MAX_VALUE
        for (mask in 0..7) {
            val qr = Qr(version)
            qr.drawFunctionPatterns()
            qr.drawFormatBits(mask)
            qr.drawCodewords(codewords)
            qr.applyMask(mask)
            val penalty = qr.penalty()
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                best = qr.modules
            }
        }
        return best
    }

    private fun dataCapacity(version: Int): Int =
        numRawModules(version) / 8 - ECC_PER_BLOCK[version] * NUM_BLOCKS[version]

    private fun numRawModules(version: Int): Int {
        var result = (16 * version + 128) * version + 64
        if (version >= 2) {
            val align = version / 7 + 2
            result -= (25 * align - 10) * align - 55
            if (version >= 7) result -= 36
        }
        return result
    }

    private fun gfMul(x: Int, y: Int): Int {
        var z = 0
        for (i in 7 downTo 0) {
            z = (z shl 1) xor ((z ushr 7) * 0x11D)
            z = z xor (((y ushr i) and 1) * x)
        }
        return z and 0xFF
    }

    private fun rsDivisor(degree: Int): IntArray {
        val result = IntArray(degree)
        result[degree - 1] = 1
        var root = 1
        for (i in 0 until degree) {
            for (j in 0 until degree) {
                result[j] = gfMul(result[j], root)
                if (j + 1 < degree) result[j] = result[j] xor result[j + 1]
            }
            root = gfMul(root, 2)
        }
        return result
    }

    private fun rsRemainder(data: ByteArray, divisor: IntArray): IntArray {
        val result = IntArray(divisor.size)
        for (byte in data) {
            val factor = (byte.toInt() and 0xFF) xor result[0]
            for (i in 0 until result.size - 1) result[i] = result[i + 1]
            result[result.size - 1] = 0
            for (i in divisor.indices) result[i] = result[i] xor gfMul(divisor[i], factor)
        }
        return result
    }

    private fun addEcc(data: ByteArray, version: Int): ByteArray {
        val numBlocks = NUM_BLOCKS[version]
        val blockEccLen = ECC_PER_BLOCK[version]
        val rawCodewords = numRawModules(version) / 8
        val numShortBlocks = numBlocks - rawCodewords % numBlocks
        val shortBlockLen = rawCodewords / numBlocks
        val divisor = rsDivisor(blockEccLen)
        val blocks = ArrayList<IntArray>(numBlocks)
        var offset = 0
        for (i in 0 until numBlocks) {
            val dataLen = shortBlockLen - blockEccLen + if (i < numShortBlocks) 0 else 1
            val dat = ByteArray(dataLen) { data[offset + it] }
            offset += dataLen
            val ecc = rsRemainder(dat, divisor)
            val block = IntArray(shortBlockLen + 1)
            for (j in 0 until dataLen) block[j] = dat[j].toInt() and 0xFF
            // Short blocks get a padding byte so all blocks have the same length before interleaving.
            for (j in ecc.indices) block[dataLen + (if (i < numShortBlocks) 1 else 0) + j] = ecc[j]
            blocks.add(block)
        }
        val result = ByteArray(rawCodewords)
        var index = 0
        for (i in 0..shortBlockLen) {
            for (j in 0 until numBlocks) {
                if (i != shortBlockLen - blockEccLen || j >= numShortBlocks) {
                    result[index++] = blocks[j][i].toByte()
                }
            }
        }
        return result
    }

    private fun encodeData(bytes: ByteArray, version: Int): ByteArray {
        val capacity = dataCapacity(version)
        val capacityBits = capacity * 8
        val bits = ArrayList<Int>(capacityBits)
        fun add(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add((value ushr i) and 1)
        }
        add(4, 4)
        add(bytes.size, if (version <= 9) 8 else 16)
        for (byte in bytes) add(byte.toInt() and 0xFF, 8)
        add(0, minOf(4, capacityBits - bits.size))
        while (bits.size % 8 != 0) bits.add(0)
        val result = ByteArray(capacity)
        var index = 0
        var i = 0
        while (i < bits.size) {
            var value = 0
            for (k in 0 until 8) value = (value shl 1) or bits[i + k]
            result[index++] = value.toByte()
            i += 8
        }
        val pad = intArrayOf(0xEC, 0x11)
        var padIndex = 0
        while (index < capacity) {
            result[index++] = pad[padIndex].toByte()
            padIndex = padIndex xor 1
        }
        return result
    }

    private fun alignmentPositions(version: Int): IntArray {
        if (version == 1) return IntArray(0)
        val size = version * 4 + 17
        val count = version / 7 + 2
        val step = if (version == 32) 26 else (version * 4 + count * 2 + 1) / (count * 2 - 2) * 2
        val result = IntArray(count)
        result[0] = 6
        for (i in count - 1 downTo 1) result[i] = size - 7 - (count - 1 - i) * step
        return result
    }

    private class Qr(val version: Int) {
        val size = version * 4 + 17
        val modules = Array(size) { BooleanArray(size) }
        private val isFunction = Array(size) { BooleanArray(size) }

        private fun setFunction(x: Int, y: Int, dark: Boolean) {
            modules[y][x] = dark
            isFunction[y][x] = true
        }

        fun drawFunctionPatterns() {
            for (i in 0 until size) {
                setFunction(6, i, i % 2 == 0)
                setFunction(i, 6, i % 2 == 0)
            }
            for ((cx, cy) in listOf(3 to 3, size - 4 to 3, 3 to size - 4)) {
                for (dy in -4..4) {
                    for (dx in -4..4) {
                        val x = cx + dx
                        val y = cy + dy
                        if (x in 0 until size && y in 0 until size) {
                            val dist = max(kotlin.math.abs(dx), kotlin.math.abs(dy))
                            setFunction(x, y, dist != 2 && dist != 4)
                        }
                    }
                }
            }
            val positions = QrEncoder.alignmentPositions(version)
            val last = positions.size - 1
            for (i in positions.indices) {
                for (j in positions.indices) {
                    if ((i == 0 && j == 0) || (i == 0 && j == last) || (i == last && j == 0)) continue
                    for (dy in -2..2) {
                        for (dx in -2..2) {
                            setFunction(
                                positions[i] + dx,
                                positions[j] + dy,
                                max(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1,
                            )
                        }
                    }
                }
            }
            drawFormatBits(0)
            drawVersion()
        }

        fun drawFormatBits(mask: Int) {
            val data = (1 shl 3) or mask // Error correction L = 01.
            var rem = data
            for (i in 0 until 10) rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
            val bits = ((data shl 10) or rem) xor 0x5412
            for (i in 0..5) setFunction(8, i, ((bits ushr i) and 1) != 0)
            setFunction(8, 7, ((bits ushr 6) and 1) != 0)
            setFunction(8, 8, ((bits ushr 7) and 1) != 0)
            setFunction(7, 8, ((bits ushr 8) and 1) != 0)
            for (i in 9..14) setFunction(14 - i, 8, ((bits ushr i) and 1) != 0)
            for (i in 0..7) setFunction(size - 1 - i, 8, ((bits ushr i) and 1) != 0)
            for (i in 8..14) setFunction(8, size - 15 + i, ((bits ushr i) and 1) != 0)
            setFunction(8, size - 8, true)
        }

        private fun drawVersion() {
            if (version < 7) return
            var rem = version
            for (i in 0 until 12) rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25)
            val bits = (version shl 12) or rem
            for (i in 0 until 18) {
                val dark = ((bits ushr i) and 1) != 0
                val a = size - 11 + i % 3
                val b = i / 3
                setFunction(a, b, dark)
                setFunction(b, a, dark)
            }
        }

        fun drawCodewords(data: ByteArray) {
            var bitIndex = 0
            val totalBits = data.size * 8
            var right = size - 1
            while (right >= 1) {
                if (right == 6) right = 5
                for (vert in 0 until size) {
                    for (j in 0..1) {
                        val x = right - j
                        val upward = ((right + 1) and 2) == 0
                        val y = if (upward) size - 1 - vert else vert
                        if (!isFunction[y][x] && bitIndex < totalBits) {
                            val byte = data[bitIndex ushr 3].toInt()
                            modules[y][x] = ((byte ushr (7 - (bitIndex and 7))) and 1) != 0
                            bitIndex++
                        }
                    }
                }
                right -= 2
            }
        }

        fun applyMask(mask: Int) {
            for (y in 0 until size) {
                for (x in 0 until size) {
                    if (isFunction[y][x]) continue
                    val invert = when (mask) {
                        0 -> (x + y) % 2 == 0
                        1 -> y % 2 == 0
                        2 -> x % 3 == 0
                        3 -> (x + y) % 3 == 0
                        4 -> (x / 3 + y / 2) % 2 == 0
                        5 -> x * y % 2 + x * y % 3 == 0
                        6 -> (x * y % 2 + x * y % 3) % 2 == 0
                        else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                    }
                    if (invert) modules[y][x] = !modules[y][x]
                }
            }
        }

        fun penalty(): Int {
            var result = 0
            // Rule 1: runs of five or more modules of the same color.
            for (y in 0 until size) {
                var run = 1
                for (x in 1 until size) {
                    if (modules[y][x] == modules[y][x - 1]) {
                        run++
                    } else {
                        if (run >= 5) result += 3 + run - 5
                        run = 1
                    }
                }
                if (run >= 5) result += 3 + run - 5
            }
            for (x in 0 until size) {
                var run = 1
                for (y in 1 until size) {
                    if (modules[y][x] == modules[y - 1][x]) {
                        run++
                    } else {
                        if (run >= 5) result += 3 + run - 5
                        run = 1
                    }
                }
                if (run >= 5) result += 3 + run - 5
            }
            // Rule 2: blocks of four modules of the same color.
            for (y in 0 until size - 1) {
                for (x in 0 until size - 1) {
                    val color = modules[y][x]
                    if (color == modules[y][x + 1] && color == modules[y + 1][x] && color == modules[y + 1][x + 1]) {
                        result += 3
                    }
                }
            }
            // Rule 3: finder-like patterns with four light modules on one side.
            for (y in 0 until size) {
                for (x in 0..size - 11) {
                    var value = 0
                    for (k in 0..10) value = (value shl 1) or if (modules[y][x + k]) 1 else 0
                    if (value == 0x05D || value == 0x5D0) result += 40
                }
            }
            for (x in 0 until size) {
                for (y in 0..size - 11) {
                    var value = 0
                    for (k in 0..10) value = (value shl 1) or if (modules[y + k][x]) 1 else 0
                    if (value == 0x05D || value == 0x5D0) result += 40
                }
            }
            // Rule 4: dark module ratio.
            var dark = 0
            for (row in modules) for (cell in row) if (cell) dark++
            val total = size * size
            val k = kotlin.math.abs(dark * 20 - total * 10) / total
            result += k * 10
            return result
        }
    }
}
