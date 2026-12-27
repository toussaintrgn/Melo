package org.francestudent.melo.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.francestudent.melo.model.Track
import java.io.File
import java.io.IOException

/** A match remembered from an earlier import. */
data class CachedMatch(val track: Track, val score: Double, val savedAt: Long)

/**
 * Remembered matches between an imported row and a YouTube Music track.
 * Port of the iOS `MatchCache`: a confident match (or a hand-picked one) is reused without
 * searching. Written once per import, not once per track. Thread-safe.
 */
class MatchCache(private val file: File?, private val limit: Int = 20_000) {
    private val entries = LinkedHashMap<String, CachedMatch>()

    init {
        if (file != null && file.exists()) {
            try {
                entries.putAll(decode(file.readText()))
            } catch (_: IOException) {
                // A broken cache only costs searches: start empty.
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    val count: Int @Synchronized get() = entries.size

    @Synchronized
    fun lookup(wanted: ImportedTrack): CachedMatch? = entries[key(wanted)]

    @Synchronized
    fun store(track: Track, score: Double, wanted: ImportedTrack, at: Long = System.currentTimeMillis()) {
        val wantedKey = key(wanted)
        entries.remove(wantedKey)
        entries[wantedKey] = CachedMatch(track, score, at)
        if (entries.size > limit) {
            val overflow = entries.size - limit
            entries.entries.sortedBy { it.value.savedAt }.take(overflow).map { it.key }.forEach { entries.remove(it) }
        }
    }

    @Synchronized
    fun clear() {
        entries.clear()
        persist()
    }

    /** Blocking file write; call it off the main thread. */
    @Synchronized
    fun persist() {
        val target = file ?: return
        try {
            target.parentFile?.mkdirs()
            val temporary = File(target.path + ".tmp")
            temporary.writeText(encode())
            if (!temporary.renameTo(target)) {
                target.writeText(temporary.readText())
                temporary.delete()
            }
        } catch (_: IOException) {
            // The cache only saves searches: losing it is harmless.
        }
    }

    private fun encode(): String = buildJsonObject {
        for ((wantedKey, entry) in entries) {
            putJsonObject(wantedKey) {
                putJsonObject("track") { putTrack(entry.track) }
                put("score", entry.score)
                put("savedAt", entry.savedAt)
            }
        }
    }.toString()

    private fun decode(text: String): Map<String, CachedMatch> {
        val root = Json.parseToJsonElement(text) as? JsonObject ?: return emptyMap()
        val result = LinkedHashMap<String, CachedMatch>()
        for ((wantedKey, value) in root) {
            val node = value as? JsonObject ?: continue
            val track = (node["track"] as? JsonObject)?.let(::trackFrom) ?: continue
            result[wantedKey] = CachedMatch(
                track = track,
                score = node["score"].text()?.toDoubleOrNull() ?: 0.0,
                savedAt = node["savedAt"].text()?.toLongOrNull() ?: 0L,
            )
        }
        return result
    }

    companion object {
        const val FILE_NAME = "match-cache.json"

        /** Key that ignores case, accents, "(feat. …)" and "(Remastered …)" noise. */
        fun key(wanted: ImportedTrack): String =
            "${TrackMatcher.normalize(wanted.artist)}|${TrackMatcher.normalize(wanted.title)}"

        /** Cache stored in the app files, shared by the screens and the background import. */
        fun forContext(context: android.content.Context): MatchCache =
            MatchCache(File(context.applicationContext.filesDir, FILE_NAME))
    }
}

/** Rules to pick the tracks to write into a playlist. Pure, unit-tested. */
object ImportPlanner {
    /**
     * Tracks that the playlist does not contain yet, without repeats inside [tracks].
     * Used when adding an import to an existing playlist and when synchronising it.
     */
    fun missingTracks(tracks: List<Track>, existingIds: Set<String>): List<Track> {
        val known = existingIds.toMutableSet()
        return tracks.filter { known.add(it.id) }
    }

    /** Tracks found during matching, in source order. */
    fun matchedTracks(matches: List<ImportMatch>): List<Track> = matches.mapNotNull { it.track }
}

private fun JsonObjectBuilder.putTrack(track: Track) {
    put("id", track.id)
    put("title", track.title)
    put("artistName", track.artistName)
    put("artistId", track.artistId)
    put("albumTitle", track.albumTitle)
    put("albumId", track.albumId)
    put("durationSeconds", track.durationSeconds)
    put("artworkUrl", track.artworkUrl)
    put("isExplicit", track.isExplicit)
}

private fun trackFrom(node: JsonObject): Track? {
    val id = node["id"].text() ?: return null
    val title = node["title"].text() ?: return null
    return Track(
        id = id,
        title = title,
        artistName = node["artistName"].text().orEmpty(),
        artistId = node["artistId"].text(),
        albumTitle = node["albumTitle"].text(),
        albumId = node["albumId"].text(),
        durationSeconds = node["durationSeconds"].text()?.toIntOrNull(),
        artworkUrl = node["artworkUrl"].text(),
        isExplicit = node["isExplicit"].text() == "true",
    )
}

private fun JsonElement?.text(): String? {
    val primitive = this as? JsonPrimitive ?: return null
    if (primitive is JsonNull) return null
    return primitive.contentOrNull
}
