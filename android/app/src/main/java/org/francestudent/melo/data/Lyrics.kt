package org.francestudent.melo.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.francestudent.melo.model.Track
import org.francestudent.melo.ui.HomeContent
import java.io.IOException
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Lyrics of a track: time-synced when available, plain text otherwise. */
data class Lyrics(val synced: List<Line>, val plain: String? = null, val isInstrumental: Boolean = false) {
    data class Line(val timeMs: Long, val text: String)

    val isEmpty get() = synced.isEmpty() && plain.isNullOrEmpty() && !isInstrumental

    /** Lines that can be shared. */
    val lines: List<String>
    get() = (if (synced.isEmpty()) plain.orEmpty().lines() else synced.map { it.text })
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    companion object {
        private val timestamp = Regex("""\[(\d{1,3}):(\d{1,2}(?:[.:]\d{1,3})?)\]\s*""")

        /** Parses LRC: "[mm:ss.xx] text", several timestamps per line allowed, metadata tags ignored. */
        fun parseLrc(lrc: String): List<Line> = lrc.lines().flatMap { raw ->
            val times = mutableListOf<Long>()
            var position = 0
            while (true) {
                val match = timestamp.matchAt(raw, position) ?: break
                val (minutes, seconds) = match.destructured
                times += ((minutes.toInt() * 60 + seconds.replace(':', '.').toDouble()) * 1000).roundToLong()
                position = match.range.last + 1
            }
            val text = raw.substring(position).trim()
            times.map { Line(it, text) }
        }.sortedBy { it.timeMs }

        /** Index of the line being sung (the last one that started), null before the first one. */
        fun currentIndex(lines: List<Line>, timeMs: Long): Int? {
            val found = lines.binarySearchBy(timeMs) { it.timeMs }
            val index = if (found >= 0) found else -found - 2
            return index.takeIf { it >= 0 }
        }
    }
}

/** Answer of LRCLIB, also the format of the lyrics kept with a download. */
data class LyricsRecord(
    val title: String,
    val artist: String,
    val duration: Double?,
    val isInstrumental: Boolean,
    val plain: String?,
    val synced: String?,
) {
    val lyrics by lazy { Lyrics(synced?.let(Lyrics::parseLrc).orEmpty(), plain, isInstrumental) }

    fun toJson(): String = buildJsonObject {
        put("trackName", title)
        put("artistName", artist)
        put("duration", duration)
        put("instrumental", isInstrumental)
        put("plainLyrics", plain)
        put("syncedLyrics", synced)
    }.toString()

    companion object {
        fun from(json: JsonElement) = LyricsRecord(
            title = json["trackName"].string.orEmpty(),
            artist = json["artistName"].string.orEmpty(),
            duration = json["duration"].string?.toDoubleOrNull(),
            isInstrumental = json["instrumental"].string == "true",
            plain = json["plainLyrics"].string,
            synced = json["syncedLyrics"].string,
        )
    }
}

/** LRCLIB (lrclib.net): free lyrics database, no key. */
class LyricsService(private val client: OkHttpClient = Http.client) {

    /** Exact signature first (title, artist, duration), then a search scored like the importer. */
    suspend fun find(track: Track): LyricsRecord? = withContext(Dispatchers.IO) {
        val names = mapOf(
            "track_name" to cleanTitle(track.title),
            "artist_name" to HomeContent.mainArtist(track.artistName),
        )
        if (track.durationSeconds != null) {
            val album = track.albumTitle?.let { mapOf("album_name" to it) }.orEmpty()
            val record = get("get", names + ("duration" to "${track.durationSeconds}") + album)?.let(LyricsRecord::from)
            if (record != null && !record.lyrics.isEmpty) return@withContext record
        }
        best(get("search", names).items.map(LyricsRecord::from), track)
    }

    /** Null on 404 (no lyrics). */
    private fun get(path: String, parameters: Map<String, String>): JsonElement? {
        val url = "https://lrclib.net/api/$path".toHttpUrl().newBuilder()
        parameters.forEach { (name, value) -> url.addQueryParameter(name, value) }
        // LRCLIB asks clients to identify themselves.
        val request = Request.Builder().url(url.build())
            .header("User-Agent", "Melo Android (https://github.com/toussaintrgn/Melo)")
            .build()
        return client.newCall(request).execute().use { response ->
            if (response.code == 404) return null
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            try {
                Json.parseToJsonElement(response.body.string())
            } catch (_: SerializationException) {
                throw DecodingException("Invalid JSON")
            }
        }
    }

    companion object {
        private val noise = Regex(
            """\s*[(\[][^)\]]*(official|officiel|clip|video|vidéo|lyrics|paroles|audio|visualizer|hd|4k)[^)\]]*[)\]]""",
            RegexOption.IGNORE_CASE,
        )

        /** Drops "(Official Video)", "[Clip officiel]", "(Lyrics)"…, which LRCLIB does not have. */
        fun cleanTitle(title: String): String = title.replace(noise, "").trim()

        /** Prefers synced lyrics, close duration and a matching title. */
        fun best(records: List<LyricsRecord>, track: Track): LyricsRecord? {
            val wanted = ImportedTrack(
                cleanTitle(track.title),
                HomeContent.mainArtist(track.artistName),
                track.durationSeconds?.toDouble(),
            )
            return records.filterNot { it.lyrics.isEmpty }
                .map { record ->
                    val candidate = Track(
                        id = "",
                        title = record.title,
                        artistName = record.artist,
                        durationSeconds = record.duration?.roundToInt(),
                    )
                    val bonus = if (record.synced.isNullOrEmpty()) 0.0 else 0.05
                    record to TrackMatcher.score(candidate, wanted) + bonus
                }
                .filter { it.second >= 0.6 }
                .maxByOrNull { it.second }?.first
        }
    }
}
