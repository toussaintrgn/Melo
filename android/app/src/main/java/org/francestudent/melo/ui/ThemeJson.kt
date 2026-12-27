package org.francestudent.melo.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import org.francestudent.melo.data.Http
import java.io.File
import java.io.IOException
import java.util.UUID

/** Errors when reading a shared theme. */
enum class ThemeReadError { Unreadable, NewerVersion }

class ThemeReadException(val error: ThemeReadError) : Exception(error.name)

/**
 * Themes as JSON files, `melo://theme` links or QR codes. Same format as the iOS `ThemeSharing`:
 * `{"format":"melo-theme","version":1,"theme":{...}}`.
 */
object ThemeJson {
    const val FORMAT = "melo-theme"
    const val VERSION = 1
    const val MAX_SIZE = 64_000

    private val compact = Json { prettyPrint = true }

    private fun stringOf(element: JsonObject, key: String): String? {
        val primitive = element[key] as? JsonPrimitive ?: return null
        return primitive.content
    }

    private fun JsonObject.string(key: String): String? = stringOf(this, key)

    private fun JsonObject.float(key: String): Float? = string(key)?.toFloatOrNull()

    private fun JsonObject.bool(key: String): Boolean? = string(key)?.toBooleanStrictOrNull()

    private fun JsonObject.int(key: String): Int? = string(key)?.toIntOrNull()

    fun encodeObject(theme: CustomTheme): JsonObject = buildJsonObject {
        put("id", theme.id)
        put("name", theme.name)
        put("base", theme.base.id)
        put("mode", theme.mode.id)
        put("colors", buildJsonObject {
            for (role in ThemeColorRole.entries) {
                val pair = theme.colors.get(role)
                put(role.key, "${hex(pair.light)}/${hex(pair.dark)}")
            }
        })
        put("typeface", theme.typeface.id)
        put("textWidth", theme.textWidth.id)
        put("headingWidth", theme.headingWidth.id)
        put("headingWeight", theme.headingWeight.id)
        put("uppercasesHeadings", theme.uppercasesHeadings)
        put("corner", theme.corner.id)
        put("panelRadius", theme.panelRadius.toDouble())
        put("tileRadius", theme.tileRadius.toDouble())
        put("controlRadius", theme.controlRadius.toDouble())
        put("playRadius", theme.playRadius.toDouble())
        put("artworkRatio", theme.artworkRatio.toDouble())
        put("outlineWidth", theme.outlineWidth.toDouble())
        put("outlineOpacity", theme.outlineOpacity.toDouble())
        put("panelOpacity", theme.panelOpacity.toDouble())
        put("hasHardShadow", theme.hasHardShadow)
        put("outlinesControls", theme.outlinesControls)
        put("backdrop", theme.backdrop.id)
        put("backdropStrength", theme.backdropStrength.toDouble())
        put("backdropWord", theme.backdropWord)
        put("stage", theme.stage.id)
        put("stageScale", theme.stageScale.toDouble())
        put("scrubber", theme.scrubber.id)
        put("mark", theme.mark.id)
    }

    /** Envelope shared between phones: format, version and theme. */
    fun encodeEnvelope(theme: CustomTheme): String = compact.encodeToString(
        JsonObject.serializer(),
        buildJsonObject {
            put("format", FORMAT)
            put("version", VERSION)
            put("theme", encodeObject(theme.sanitized()))
        },
    )

    private fun parseObject(text: String): JsonObject? =
        runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()

    /** Reads a theme object. Colors are required; missing or unknown values fall back to the defaults. */
    private fun decodeObject(element: JsonObject): CustomTheme? {
        val colorsObject = element["colors"] as? JsonObject ?: return null
        val pairs = HashMap<ThemeColorRole, HexPair>()
        for (role in ThemeColorRole.entries) {
            val raw = stringOf(colorsObject, role.key) ?: return null
            pairs[role] = HexPair.parse(raw) ?: return null
        }
        val defaults = CustomTheme()
        val colors = CustomColorSet(
            background = pairs.getValue(ThemeColorRole.Background),
            surface = pairs.getValue(ThemeColorRole.Surface),
            elevated = pairs.getValue(ThemeColorRole.Elevated),
            field = pairs.getValue(ThemeColorRole.Field),
            solid = pairs.getValue(ThemeColorRole.Solid),
            textSecondary = pairs.getValue(ThemeColorRole.TextSecondary),
            accent = pairs.getValue(ThemeColorRole.Accent),
            fill = pairs.getValue(ThemeColorRole.Fill),
            onFill = pairs.getValue(ThemeColorRole.OnFill),
            second = pairs.getValue(ThemeColorRole.Second),
            outline = pairs.getValue(ThemeColorRole.Outline),
        )
        return CustomTheme(
            id = element.string("id") ?: defaults.id,
            name = element.string("name") ?: defaults.name,
            base = AppSkin.fromId(element.string("base")) ?: defaults.base,
            mode = AppTheme.fromId(element.string("mode")),
            colors = colors,
            typeface = ThemeTypeface.fromId(element.string("typeface")),
            textWidth = ThemeTypeWidth.fromId(element.string("textWidth")),
            headingWidth = ThemeTypeWidth.fromId(element.string("headingWidth")),
            headingWeight = ThemeTypeWeight.fromId(element.string("headingWeight")),
            uppercasesHeadings = element.bool("uppercasesHeadings") ?: defaults.uppercasesHeadings,
            corner = ThemeCornerKind.fromId(element.string("corner")),
            panelRadius = element.float("panelRadius") ?: defaults.panelRadius,
            tileRadius = element.float("tileRadius") ?: defaults.tileRadius,
            controlRadius = element.float("controlRadius") ?: defaults.controlRadius,
            playRadius = element.float("playRadius") ?: defaults.playRadius,
            artworkRatio = element.float("artworkRatio") ?: defaults.artworkRatio,
            outlineWidth = element.float("outlineWidth") ?: defaults.outlineWidth,
            outlineOpacity = element.float("outlineOpacity") ?: defaults.outlineOpacity,
            panelOpacity = element.float("panelOpacity") ?: defaults.panelOpacity,
            hasHardShadow = element.bool("hasHardShadow") ?: defaults.hasHardShadow,
            outlinesControls = element.bool("outlinesControls") ?: defaults.outlinesControls,
            backdrop = BackdropKind.fromId(element.string("backdrop")),
            backdropStrength = element.float("backdropStrength") ?: defaults.backdropStrength,
            backdropWord = element.string("backdropWord") ?: defaults.backdropWord,
            stage = StageKind.fromId(element.string("stage")),
            stageScale = element.float("stageScale") ?: defaults.stageScale,
            scrubber = ScrubberKind.fromId(element.string("scrubber")),
            mark = MarkKind.fromId(element.string("mark")),
        ).sanitized()
    }

    /** Reads the envelope of a shared theme file. The identifier is kept: callers decide to renew it. */
    @Throws(ThemeReadException::class)
    fun parseEnvelope(text: String): CustomTheme {
        if (text.toByteArray().size > MAX_SIZE) throw ThemeReadException(ThemeReadError.Unreadable)
        val root = parseObject(text) ?: throw ThemeReadException(ThemeReadError.Unreadable)
        if (root.string("format") != FORMAT) throw ThemeReadException(ThemeReadError.Unreadable)
        val version = root.int("version") ?: 1
        if (version > VERSION) throw ThemeReadException(ThemeReadError.NewerVersion)
        val themeObject = root["theme"] as? JsonObject ?: throw ThemeReadException(ThemeReadError.Unreadable)
        return decodeObject(themeObject) ?: throw ThemeReadException(ThemeReadError.Unreadable)
    }

    /** Saved list of the user's themes (preferences). */
    fun encodeArray(themes: List<CustomTheme>): String = buildJsonArray {
        for (theme in themes) add(encodeObject(theme))
    }.toString()

    fun decodeArray(text: String): List<CustomTheme> {
        if (text.isBlank()) return emptyList()
        val array = runCatching { Json.parseToJsonElement(text) as? JsonArray }.getOrNull() ?: return emptyList()
        return array.mapNotNull { (it as? JsonObject)?.let(::decodeObject) }
    }
}

/** File sharing and import of custom themes. */
object ThemeSharing {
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
}

/** Themes of the `themes` folder of the GitHub repository. */
object ThemeGallery {
    const val BASE = "https://raw.githubusercontent.com/toussaintrgn/Melo/main/themes"

    data class Entry(val file: String, val author: String) {
        /** The name comes from the network: it must stay inside the folder. */
        val isSafe: Boolean
            get() = file.endsWith(".json") && file != "index.json" &&
                file.all { it.code < 128 && (it.isLetterOrDigit() || it == '-' || it == '.') } &&
                !file.contains("..") && !file.contains("/")
    }

    data class Item(val author: String, val theme: CustomTheme)

    fun entries(text: String): List<Entry> {
        val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return emptyList()
        val array = root["themes"] as? JsonArray ?: return emptyList()
        return array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val file = (obj["file"] as? JsonPrimitive)?.content ?: return@mapNotNull null
            val author = (obj["author"] as? JsonPrimitive)?.content.orEmpty()
            Entry(file, author).takeIf { it.isSafe }
        }
    }

    /** In the order of the index. A theme that cannot be read is skipped. */
    suspend fun load(client: OkHttpClient = Http.client): List<Item> = withContext(Dispatchers.IO) {
        val entries = entries(fetch(client, "index.json"))
        coroutineScope {
            entries.map { entry ->
                async {
                    val data = try {
                        fetch(client, entry.file)
                    } catch (_: IOException) {
                        return@async null
                    }
                    val theme = try {
                        ThemeSharing.galleryTheme(data)
                    } catch (_: ThemeReadException) {
                        return@async null
                    }
                    Item(entry.author, theme)
                }
            }.awaitAll().filterNotNull()
        }
    }

    private fun fetch(client: OkHttpClient, file: String): String {
        val request = Request.Builder().url("$BASE/$file").header("User-Agent", "Melo").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body.string()
            if (body.toByteArray().size > ThemeJson.MAX_SIZE) throw IOException("Too large")
            return body
        }
    }
}
