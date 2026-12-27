package org.francestudent.melo.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.francestudent.melo.model.Track
import org.francestudent.melo.widget.MeloWidgets
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** This backup comes from a newer version of Melo. */
class BackupException(message: String) : IOException(message)

data class BackupSummary(val favorites: Int = 0, val playlists: Int = 0, val plays: Int = 0)

/**
 * Complete copy of the library and settings, saved as one JSON file, like on iOS:
 * audio (downloads and local files) is not included.
 * Dates are seconds since 1 January 2001, the format of the iPhone backups, so a backup
 * made on one phone can be restored on the other.
 */
class MeloBackupManager(private val context: Context, private val library: LibraryDao) {
    companion object {
        const val CURRENT_VERSION = 1
        private const val REFERENCE_OFFSET_SECONDS = 978_307_200.0

        private data class DatedTrack(val track: Track, val dateMs: Long)

        private data class Backup(
            val version: Int,
            val createdAtMs: Long,
            val favorites: List<DatedTrack>,
            val playlists: List<PlaylistBackup>,
            val history: List<DatedTrack>,
            val settings: JsonObject?,
        )

        private data class PlaylistBackup(
            val id: String,
            val name: String,
            val sourceLink: String?,
            val isPinned: Boolean,
            val createdAtMs: Long,
            val updatedAtMs: Long,
            val entries: List<DatedTrack>,
            val details: String?,
            val folder: String?,
            val autoDownload: Boolean,
            val cover: ByteArray?,
        )

        /** Settings kept in the backup: preferences file, then keys. */
        private val SETTINGS = mapOf(
            "playback" to setOf("speed", "normalizeVolume", "fadeDuration", "overlapsTracks", "showsVideoClips"),
            "sound" to setOf("equalizer", "gains", "booster", "power", "kick", "visualizer"),
            "recommendations" to setOf("blockedTracks", "blockedArtists"),
            "radio" to setOf("favorites", "country"),
            "followed_artists" to setOf("followedArtists", "checkedAt"),
            "library" to setOf("order"),
            "downloads" to setOf("wifiOnly"),
            // Appearance keys all start with "appearance.": every one is kept.
            "appearance" to emptySet(),
        )

        /** Keeps the listed keys, and every "appearance.*" key in the appearance file. */
        private fun keepSetting(file: String, key: String): Boolean =
            key in SETTINGS[file].orEmpty() || (file == "appearance" && key.startsWith("appearance."))

        private fun File.writeTemporary(text: String) {
            val temporary = File(path + ".tmp")
            temporary.writeText(text)
            if (!temporary.renameTo(this)) throw IOException("Cannot save backup")
        }

        /** A safe file name for the share sheet: Melo-YYYY-MM-DD.json. */
        fun fileName(nowMs: Long): String {
            val day = Instant.ofEpochMilli(nowMs).atZone(ZoneOffset.UTC).toLocalDate()
            return "Melo-" + DateTimeFormatter.ISO_LOCAL_DATE.format(day) + ".json"
        }

        // Track JSON uses the keys of the iPhone model.
        private fun trackJson(track: Track): JsonObject = buildJsonObject {
            put("id", track.id)
            put("title", track.title)
            put("artistName", track.artistName)
            track.artistId?.let { put("artistID", it) }
            track.albumTitle?.let { put("albumTitle", it) }
            track.albumId?.let { put("albumID", it) }
            track.durationSeconds?.let { put("duration", it) }
            track.artworkUrl?.let { put("artworkURL", it) }
            put("isExplicit", track.isExplicit)
        }

        private fun trackFromJson(node: JsonElement?): Track? {
            val item = node as? JsonObject ?: return null
            fun text(key: String) = item[key]?.jsonPrimitive?.contentOrNull
            val id = text("id") ?: return null
            return Track(
                id = id,
                title = text("title").orEmpty(),
                artistName = text("artistName").orEmpty(),
                artistId = text("artistID") ?: text("artistId"),
                albumTitle = text("albumTitle"),
                albumId = text("albumID") ?: text("albumId"),
                durationSeconds = item["duration"]?.jsonPrimitive?.doubleOrNull?.toInt()
                    ?: item["duration"]?.jsonPrimitive?.intOrNull
                    ?: item["durationSeconds"]?.jsonPrimitive?.intOrNull,
                artworkUrl = text("artworkURL") ?: text("artworkUrl"),
                isExplicit = item["isExplicit"]?.jsonPrimitive?.booleanOrNull ?: false,
            )
        }

        private fun dateFromReference(seconds: Double): Long = ((seconds + REFERENCE_OFFSET_SECONDS) * 1000).toLong()
        private fun referenceFromDate(ms: Long): Double = ms / 1000.0 - REFERENCE_OFFSET_SECONDS

        private fun datedJson(entry: DatedTrack): JsonObject = buildJsonObject {
            put("track", trackJson(entry.track))
            put("date", referenceFromDate(entry.dateMs))
        }

        private fun datedFromJson(node: JsonElement): DatedTrack? {
            val item = node as? JsonObject ?: return null
            val track = trackFromJson(item["track"]) ?: return null
            val date = item["date"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            return DatedTrack(track, dateFromReference(date))
        }
    }

    // MARK: - Create

    suspend fun create(nowMs: Long = System.currentTimeMillis()): String {
        val playlists = library.playlists().first()
        val backup = Backup(
            version = CURRENT_VERSION,
            createdAtMs = nowMs,
            favorites = library.allFavorites().map { DatedTrack(it.track, it.addedAt) },
            playlists = playlists.map { playlist ->
                PlaylistBackup(
                    id = playlist.uuid,
                    name = playlist.name,
                    sourceLink = playlist.sourceLink,
                    isPinned = playlist.isPinned,
                    createdAtMs = playlist.createdAt,
                    updatedAtMs = playlist.updatedAt,
                    entries = library.playlistItemsOnce(playlist.id).map { DatedTrack(it.track, it.addedAt) },
                    details = playlist.details,
                    folder = playlist.folder,
                    autoDownload = playlist.autoDownload,
                    cover = playlist.coverPath?.let { path -> File(path).takeIf { it.exists() }?.readBytes() },
                )
            },
            history = library.allHistory().map { DatedTrack(it.track, it.playedAt) },
            settings = settingsSnapshot(context),
        )
        return encode(backup)
    }

    private fun encode(backup: Backup): String = buildJsonObject {
        put("version", backup.version)
        put("createdAt", referenceFromDate(backup.createdAtMs))
        putJsonArray("favorites") { backup.favorites.forEach { add(datedJson(it)) } }
        putJsonArray("playlists") {
            for (playlist in backup.playlists) add(buildJsonObject {
                put("id", playlist.id)
                put("name", playlist.name)
                playlist.sourceLink?.let { put("sourceLink", it) }
                put("isPinned", playlist.isPinned)
                put("createdAt", referenceFromDate(playlist.createdAtMs))
                put("updatedAt", referenceFromDate(playlist.updatedAtMs))
                putJsonArray("entries") { playlist.entries.forEach { add(datedJson(it)) } }
                playlist.details?.let { put("details", it) }
                playlist.folder?.let { put("folder", it) }
                put("autoDownload", playlist.autoDownload)
                playlist.cover?.let { put("coverData", Base64.encodeToString(it, Base64.NO_WRAP)) }
            })
        }
        putJsonArray("history") { backup.history.forEach { add(datedJson(it)) } }
        backup.settings?.let { put("settings", it) }
    }.toString()

    // MARK: - Restore

    /** Adds what is missing. Nothing already in the library is deleted, so restoring twice is harmless. */
    suspend fun restore(text: String): BackupSummary {
        val root = try {
            Json.parseToJsonElement(text).jsonObject
        } catch (_: Exception) {
            throw BackupException("Invalid backup file")
        }
        val version = root["version"]?.jsonPrimitive?.intOrNull ?: 1
        if (version > CURRENT_VERSION) throw BackupException("This backup comes from a newer version of Melo")

        var summary = BackupSummary()
        val covers = File(context.filesDir, "covers").apply { mkdirs() }

        // Favorites
        val knownFavorites = library.allFavorites().map { it.track.id }.toMutableSet()
        for (node in root["favorites"]?.jsonArray.orEmpty()) {
            val entry = datedFromJson(node) ?: continue
            if (!knownFavorites.add(entry.track.id)) continue
            library.restoreFavorite(entry.track, entry.dateMs)
            summary = summary.copy(favorites = summary.favorites + 1)
        }

        // Playlists
        for (node in root["playlists"]?.jsonArray.orEmpty()) {
            val item = node as? JsonObject ?: continue
            fun text(key: String) = item[key]?.jsonPrimitive?.contentOrNull
            val uuid = text("id") ?: continue
            val name = text("name") ?: continue
            val entries = item["entries"]?.jsonArray.orEmpty().mapNotNull(::datedFromJson)
            val existing = library.playlistByUuid(uuid)
            if (existing != null) {
                val known = library.entries(existing.id).map { it.trackId }.toSet()
                val missing = entries.filter { it.track.id !in known }
                if (missing.isNotEmpty()) {
                    library.saveTracks(missing.map { it.track })
                    val start = library.nextPosition(existing.id)
                    library.insertEntries(
                        missing.mapIndexed { index, entry ->
                            PlaylistEntry(
                                playlistId = existing.id, trackId = entry.track.id,
                                position = start + index, addedAt = entry.dateMs,
                            )
                        },
                    )
                    library.touchPlaylist(existing.id)
                }
            } else {
                val coverPath = item["coverData"]?.jsonPrimitive?.contentOrNull?.let { encoded ->
                    try {
                        val file = File(covers, "$uuid.jpg")
                        file.writeBytes(Base64.decode(encoded, Base64.DEFAULT))
                        file.path
                    } catch (_: Exception) {
                        null
                    }
                }
                val id = library.createPlaylist(
                    name = name,
                    now = dateFromReference(item["updatedAt"]?.jsonPrimitive?.doubleOrNull ?: 0.0),
                    uuid = uuid,
                    isPinned = item["isPinned"]?.jsonPrimitive?.booleanOrNull ?: false,
                    details = text("details"),
                    folder = text("folder"),
                    coverPath = coverPath,
                    sourceLink = text("sourceLink"),
                    createdAt = dateFromReference(item["createdAt"]?.jsonPrimitive?.doubleOrNull ?: 0.0),
                )
                library.restoreEntries(id, entries.map { it.track }, entries.map { it.dateMs })
                summary = summary.copy(playlists = summary.playlists + 1)
            }
        }

        // History
        val knownPlays = library.historyRows().map { "${it.trackId}|${it.playedAt}" }.toMutableSet()
        for (node in root["history"]?.jsonArray.orEmpty()) {
            val entry = datedFromJson(node) ?: continue
            if (!knownPlays.add("${entry.track.id}|${entry.dateMs}")) continue
            library.saveTracks(listOf(entry.track))
            library.insertHistory(HistoryEntry(trackId = entry.track.id, playedAt = entry.dateMs))
            summary = summary.copy(plays = summary.plays + 1)
        }

        (root["settings"] as? JsonObject)?.let {
            applySettings(context, it)
            MeloWidgets.refreshTheme(context)
        }
        return summary
    }

    private fun settingsSnapshot(context: Context): JsonObject = buildJsonObject {
        for (file in SETTINGS.keys) {
            val preferences = context.getSharedPreferences(file, Context.MODE_PRIVATE)
            val values = preferences.all.filterKeys { keepSetting(file, it) }
            if (values.isEmpty()) continue
            put(file, buildJsonObject {
                for ((key, value) in values) put(key, encodeValue(value))
            })
        }
    }

    private fun encodeValue(value: Any?): JsonObject = when (value) {
        is Boolean -> buildJsonObject { put("t", "b"); put("v", value) }
        is Int -> buildJsonObject { put("t", "i"); put("v", value) }
        is Long -> buildJsonObject { put("t", "l"); put("v", value) }
        is Float -> buildJsonObject { put("t", "f"); put("v", value) }
        is Set<*> -> buildJsonObject { put("t", "a"); putJsonArray("v") { value.forEach { add(it.toString()) } } }
        else -> buildJsonObject { put("t", "s"); put("v", value?.toString().orEmpty()) }
    }

    private fun applySettings(context: Context, settings: JsonObject) {
        for (file in SETTINGS.keys) {
            val values = settings[file] as? JsonObject ?: continue
            val preferences: SharedPreferences = context.getSharedPreferences(file, Context.MODE_PRIVATE)
            val editor = preferences.edit()
            for ((key, encoded) in values) {
                if (!keepSetting(file, key)) continue
                val value = encoded as? JsonObject ?: continue
                val raw = value["v"] ?: continue
                when (value["t"]?.jsonPrimitive?.contentOrNull) {
                    "b" -> raw.jsonPrimitive.booleanOrNull?.let { editor.putBoolean(key, it) }
                    "i" -> raw.jsonPrimitive.intOrNull?.let { editor.putInt(key, it) }
                    "l" -> raw.jsonPrimitive.longOrNull?.let { editor.putLong(key, it) }
                    "f" -> raw.jsonPrimitive.doubleOrNull?.let { editor.putFloat(key, it.toFloat()) }
                    "a" -> (raw as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }?.let { editor.putStringSet(key, it.toSet()) }
                    "s" -> raw.jsonPrimitive.contentOrNull?.let { editor.putString(key, it) }
                }
            }
            editor.apply()
        }
    }
}

private suspend fun LibraryDao.playlistItemsOnce(playlistId: Long): List<PlaylistItem> {
    // A playlist is short: reading it once avoids collecting a Flow.
    val entries = entries(playlistId)
    if (entries.isEmpty()) return emptyList()
    return entries.mapNotNull { entry ->
        track(entry.trackId)?.let { PlaylistItem(entry.id, entry.addedAt, it) }
    }
}

private suspend fun LibraryDao.restoreEntries(playlistId: Long, tracks: List<Track>, dates: List<Long>) {
    if (tracks.isEmpty()) return
    saveTracks(tracks)
    val start = nextPosition(playlistId)
    insertEntries(
        tracks.mapIndexed { index, track ->
            PlaylistEntry(playlistId = playlistId, trackId = track.id, position = start + index, addedAt = dates.getOrElse(index) { 0L })
        },
    )
    touchPlaylist(playlistId)
}
