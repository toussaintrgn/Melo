package org.francestudent.melo.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.francestudent.melo.model.Track
import org.francestudent.melo.ui.AppSkin
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** Ids of stations, told apart from YouTube ids, which never contain a dot. */
object RadioID {
    const val PREFIX = "radio."

    fun isRadio(id: String): Boolean = id.startsWith(PREFIX)
    fun wrap(id: String): String = PREFIX + id
    fun unwrap(id: String): String = if (isRadio(id)) id.removePrefix(PREFIX) else id
}

/** Live station of the Radio Browser directory. */
data class RadioStation(
    val id: String,
    val name: String,
    val streamUrl: String,
    val artworkUrl: String? = null,
    val countryCode: String? = null,
    val tags: List<String> = emptyList(),
    val codec: String? = null,
    val bitrate: Int? = null,
    val isHls: Boolean = false,
) {
    val countryName: String?
        get() {
            val code = countryCode?.takeIf { it.isNotEmpty() } ?: return null
            val name = Locale("", code).getDisplayCountry(Locale.getDefault())
            return name.takeIf { it.isNotEmpty() && !it.equals(code, ignoreCase = true) }
        }

    /** What the player and the queue handle. */
    val track: Track
        get() {
            val live = if (Locale.getDefault().language == "en") "Live" else "En direct"
            return Track(
                id = RadioID.wrap(id),
                title = name,
                artistName = listOfNotNull(live, countryName).joinToString(" · "),
                artworkUrl = artworkUrl,
            )
        }

    /** "France · pop, rock · MP3 128 kbit/s" */
    val details: String
        get() {
            val parts = mutableListOf<String>()
            countryName?.let { parts += it }
            if (tags.isNotEmpty()) parts += tags.take(2).joinToString(", ")
            val codec = codec?.takeIf { it.isNotEmpty() && it != "UNKNOWN" }
            if (codec != null) {
                val rate = bitrate
                parts += if (rate != null && rate > 0) "$codec $rate kbit/s" else codec
            }
            return parts.joinToString(" · ")
        }

    companion object {
        private val playableCodecs = setOf("MP3", "AAC", "AAC+")

        /** Decodes a Radio Browser answer and drops what Android cannot play. */
        fun decode(json: String): List<RadioStation> = decodeWithCount(json).first

        /** Playable stations, with the number of raw answers (some may be unplayable). */
        fun decodeWithCount(json: String): Pair<List<RadioStation>, Int> {
            val root = try {
                Json.parseToJsonElement(json)
            } catch (_: SerializationException) {
                throw DecodingException("Invalid JSON")
            }
            val array = root as? JsonArray ?: throw DecodingException("Invalid JSON")
            return array.mapNotNull { it.stationOrNull() } to array.size
        }

        private fun JsonElement.stationOrNull(): RadioStation? {
            val id = this["stationuuid"].string?.takeIf { it.isNotEmpty() } ?: return null
            val codec = (this["codec"].string ?: "").uppercase()
            val hlsText = this["hls"].string
            val isHls = hlsText == "1" || hlsText == "true"
            if (!isHls && codec !in playableCodecs) return null
            val stream = secureUrl(this["url_resolved"].string) ?: secureUrl(this["url"].string) ?: return null
            val name = (this["name"].string ?: "").trim()
            if (name.isEmpty()) return null
            val tags = (this["tags"].string ?: "").split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            return RadioStation(
                id = id,
                name = name,
                streamUrl = stream,
                artworkUrl = secureUrl(this["favicon"].string),
                countryCode = this["countrycode"].string?.takeIf { it.isNotEmpty() },
                tags = tags,
                codec = codec.takeIf { it.isNotEmpty() },
                bitrate = this["bitrate"].string?.toIntOrNull(),
                isHls = isHls,
            )
        }

        private fun secureUrl(text: String?): String? {
            val value = text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val url = value.toHttpUrlOrNull() ?: return null
            if (!url.isHttps || url.host.isEmpty()) return null
            return url.toString()
        }

        fun listToJson(stations: List<RadioStation>): String = buildJsonArray {
            for (station in stations) {
                add(
                    buildJsonObject {
                        put("id", station.id)
                        put("name", station.name)
                        put("streamUrl", station.streamUrl)
                        put("artworkUrl", station.artworkUrl)
                        put("countryCode", station.countryCode)
                        putJsonArray("tags") { station.tags.forEach { add(it) } }
                        put("codec", station.codec)
                        put("bitrate", station.bitrate)
                        put("isHls", station.isHls)
                    },
                )
            }
        }.toString()

        fun listFromJson(text: String): List<RadioStation> = runCatching {
            val array = Json.parseToJsonElement(text) as? JsonArray ?: return emptyList()
            array.mapNotNull { element ->
                val id = element["id"].string ?: return@mapNotNull null
                val stream = element["streamUrl"].string ?: return@mapNotNull null
                RadioStation(
                    id = id,
                    name = element["name"].string.orEmpty(),
                    streamUrl = stream,
                    artworkUrl = element["artworkUrl"].string,
                    countryCode = element["countryCode"].string,
                    tags = element["tags"].items.mapNotNull { it.string },
                    codec = element["codec"].string,
                    bitrate = element["bitrate"].string?.toIntOrNull(),
                    isHls = element["isHls"].string == "true",
                )
            }
        }.getOrDefault(emptyList())
    }
}

/** Stations already seen, readable from any thread: most plays need no request to the directory. */
object RadioRegistry {
    private val stations = ConcurrentHashMap<String, RadioStation>()

    fun remember(stations: List<RadioStation>) {
        for (station in stations) this.stations[station.id] = station
    }

    fun station(id: String): RadioStation? = stations[id]

    fun clear() {
        stations.clear()
    }
}

/** Requests to Radio Browser (https://www.radio-browser.info), a free directory run by volunteers. */
class RadioDirectory(private val client: OkHttpClient = Http.client) {
    private val timed: OkHttpClient by lazy {
        client.newBuilder().callTimeout(10, TimeUnit.SECONDS).build()
    }

    /**
     * [hasMore] counts the answers before the ones Android cannot play are removed.
     * Blocking network calls run on the IO dispatcher.
     */
    suspend fun search(
        query: String,
        countryCode: String,
        tag: String?,
        offset: Int = 0,
    ): Pair<List<RadioStation>, Boolean> {
        val data = get("json/stations/search", queryParameters(query, countryCode, tag, offset))
        val (stations, answers) = RadioStation.decodeWithCount(data)
        RadioRegistry.remember(stations)
        return stations to (answers == PAGE_SIZE)
    }

    suspend fun station(id: String): RadioStation {
        val answers = RadioStation.decode(get("json/stations/byuuid/$id", emptyList()))
        val station = answers.firstOrNull()
            ?: throw StreamUnavailableException(StreamUnavailableException.Reason.Unavailable)
        RadioRegistry.remember(listOf(station))
        return station
    }

    /** The directory ranks stations by plays and asks apps to report them. */
    suspend fun countPlay(id: String) {
        try {
            get("json/url/$id", emptyList())
        } catch (_: IOException) {
        }
    }

    private suspend fun get(path: String, items: List<Pair<String, String>>): String = withContext(Dispatchers.IO) {
        var lastError: IOException = IOException("No host")
        for (host in HOSTS) {
            val url = "https://$host/$path".toHttpUrl().newBuilder().apply {
                items.forEach { (name, value) -> addQueryParameter(name, value) }
            }.build()
            val request = Request.Builder().url(url).header("User-Agent", AGENT).build()
            try {
                return@withContext timed.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                    response.body.string()
                }
            } catch (error: IOException) {
                lastError = error
            }
        }
        throw lastError
    }

    companion object {
        val HOSTS = listOf(
            "de1.api.radio-browser.info",
            "de2.api.radio-browser.info",
            "fi1.api.radio-browser.info",
            "all.api.radio-browser.info",
        )
        const val PAGE_SIZE = 60
        private const val AGENT = "Melo (github.com/toussaintrgn/Melo)"

        fun queryParameters(
            query: String,
            countryCode: String,
            tag: String?,
            offset: Int,
        ): List<Pair<String, String>> {
            val items = mutableListOf(
                "hidebroken" to "true",
                "is_https" to "true",
                "order" to "clickcount",
                "reverse" to "true",
                "limit" to PAGE_SIZE.toString(),
                "offset" to offset.toString(),
            )
            if (query.isNotEmpty()) items += "name" to query
            if (countryCode.isNotEmpty()) items += "countrycode" to countryCode
            if (tag != null) items += "tag" to tag
            return items
        }
    }
}

/** Genre of the directory, with its name on screen. */
data class RadioGenre(val tag: String) {
    val title: String
        get() = when (tag) {
            "00s" -> "Années 2000"
            "90s" -> "Années 90"
            "80s" -> "Années 80"
            "classical" -> "Classique"
            "news" -> "Infos"
            "lofi" -> "Lo-fi"
            "hip hop" -> "Hip-hop"
            else -> tag.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        }

    companion object {
        private val common = listOf(
            "pop", "rock", "hip hop", "electronic", "techno", "house", "hardstyle", "dance",
            "80s", "90s", "00s", "disco", "jazz", "soul", "metal", "reggae", "lofi", "ambient",
            "classical", "news",
        )

        /** Genres that match the theme, like `RadioGenre.suggestions(for:)` on iOS. */
        fun suggestions(skin: AppSkin): List<RadioGenre> {
            val tags = when (skin) {
                AppSkin.Vinyl -> listOf("soul", "jazz")
                AppSkin.Poster -> listOf("rock", "punk")
                AppSkin.Arcade -> listOf("synthwave", "electronic")
                AppSkin.Aurora -> listOf("ambient", "chillout")
                AppSkin.Hardtekk -> listOf("hardstyle", "techno")
                AppSkin.WhiteGirl -> listOf("00s", "pop")
                AppSkin.Disco -> listOf("disco", "funk")
                AppSkin.Lofi -> listOf("lofi", "chillout")
            }
            return tags.map(::RadioGenre)
        }

        /** Suggestions of the theme first, then the other genres. */
        fun all(skin: AppSkin): List<RadioGenre> {
            val first = suggestions(skin)
            val firstTags = first.map { it.tag }.toSet()
            return first + common.filter { it !in firstTags }.map(::RadioGenre)
        }

        /** Default list (Hardtekk), kept for callers without a theme. */
        fun all(): List<RadioGenre> = all(AppSkin.Hardtekk)
    }
}

/** Favourite stations and chosen country. */
class RadioStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("radio", Context.MODE_PRIVATE)
    private val _favorites = MutableStateFlow(RadioStation.listFromJson(preferences.getString(KEY_FAVORITES, null).orEmpty()))
    val favorites: StateFlow<List<RadioStation>> = _favorites.asStateFlow()

    /** Empty for every country. */
    var countryCode: String
        get() = preferences.getString(KEY_COUNTRY, null) ?: defaultCountry()
        set(value) {
            preferences.edit { putString(KEY_COUNTRY, value) }
        }

    init {
        RadioRegistry.remember(_favorites.value)
    }

    fun isFavorite(stationId: String): Boolean = _favorites.value.any { it.id == stationId }

    fun isFavorite(track: Track): Boolean = isFavorite(RadioID.unwrap(track.id))

    @Synchronized
    fun toggle(station: RadioStation) {
        val current = _favorites.value
        val next = if (current.any { it.id == station.id }) {
            current.filterNot { it.id == station.id }
        } else {
            current + station
        }
        _favorites.value = next
        preferences.edit { putString(KEY_FAVORITES, RadioStation.listToJson(next)) }
    }

    fun toggle(track: Track) {
        val id = RadioID.unwrap(track.id)
        val station = _favorites.value.firstOrNull { it.id == id } ?: RadioRegistry.station(id) ?: return
        toggle(station)
    }

    private companion object {
        const val KEY_FAVORITES = "favorites"
        const val KEY_COUNTRY = "country"

        fun defaultCountry(): String = Locale.getDefault().country.takeIf { it.length == 2 } ?: "FR"
    }
}
