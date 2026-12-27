package org.francestudent.melo.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.francestudent.melo.model.LOCAL_PREFIX
import org.francestudent.melo.model.Track
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Audio files (MP3, M4A, FLAC…) copied from the phone, as on iOS.
 * The copy stays readable if the original file moves or is deleted.
 */
class LocalMusic(private val context: Context, private val directory: File = File(context.filesDir, "LocalMusic")) {
    private val index = File(directory, "index.json")
    private val _tracks = MutableStateFlow(read())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    /** The file of [trackId], whatever its extension. */
    fun file(trackId: String): File? {
        require(trackId.startsWith(LOCAL_PREFIX)) { "Not a local track" }
        return directory.listFiles()?.firstOrNull { it.nameWithoutExtension == trackId }
    }

    /** Copies [uris] and reads their tags. Returns how many files could not be read. Blocking. */
    fun import(uris: List<Uri>): Int {
        if (!directory.isDirectory && !directory.mkdirs()) return uris.size
        var failures = 0
        val tracks = _tracks.value.toMutableList()
        for (uri in uris) {
            try {
                val track = copy(uri)
                tracks += track
                save(tracks)
            } catch (_: IOException) {
                failures++
            } catch (_: RuntimeException) {
                failures++
            }
        }
        tracks.sortBy { it.title.lowercase() }
        save(tracks)
        _tracks.value = tracks
        return failures
    }

    fun remove(track: Track) {
        file(track.id)?.delete()
        File(directory, "art-${track.id}.jpg").delete()
        save(_tracks.value.filter { it.id != track.id })
    }

    private fun copy(uri: Uri): Track {
        val resolver = context.contentResolver
        val id = LOCAL_PREFIX + UUID.randomUUID()
        val extension = extensionOf(uri)
        val target = File(directory, "$id.$extension")
        try {
            resolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output, 256 * 1024) }
            } ?: throw IOException("Cannot read $uri")
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(target.path)
                val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
                val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }
                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                val artwork = retriever.embeddedPicture
                val artworkUrl = artwork?.takeIf { it.isNotEmpty() }?.let { bytes ->
                    val file = File(directory, "art-$id.jpg")
                    file.writeBytes(bytes)
                    Uri.fromFile(file).toString()
                }
                return Track(
                    id = id,
                    title = title ?: displayName(uri)?.substringBeforeLast('.') ?: id,
                    artistName = artist.orEmpty(),
                    albumTitle = album,
                    durationSeconds = duration?.let { (it / 1000).toInt() }?.takeIf { it > 0 },
                    artworkUrl = artworkUrl,
                )
            } finally {
                retriever.release()
            }
        } catch (error: Throwable) {
            target.delete()
            File(directory, "art-$id.jpg").delete()
            if (error is IOException) throw error
            throw IOException(error.message, error)
        }
    }

    private fun extensionOf(uri: Uri): String {
        val mime = context.contentResolver.getType(uri).orEmpty()
        val fromMime = when (mime.lowercase()) {
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/mp4", "audio/x-m4a", "audio/m4a" -> "m4a"
            "audio/flac", "audio/x-flac" -> "flac"
            "audio/ogg" -> "ogg"
            "audio/wav", "audio/x-wav" -> "wav"
            else -> null
        }
        if (fromMime != null) return fromMime
        val name = displayName(uri).orEmpty()
        val ext = name.substringAfterLast('.', "").lowercase()
        return if (ext.matches(Regex("[a-z0-9]{2,5}"))) ext else "audio"
    }

    private fun displayName(uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (_: RuntimeException) {
        null
    }

    private fun read(): List<Track> = try {
        if (index.exists()) decodeTracks(index.readText()) else emptyList()
    } catch (_: IOException) {
        emptyList()
    }

    private fun save(tracks: List<Track>) {
        try {
            directory.mkdirs()
            index.writeText(encodeTracks(tracks))
        } catch (_: IOException) {
        }
    }

    private companion object {
        fun encodeTracks(tracks: List<Track>): String = buildJsonArray {
            for (track in tracks) add(buildJsonObject {
                put("id", track.id)
                put("title", track.title)
                put("artistName", track.artistName)
                put("albumTitle", track.albumTitle)
                put("durationSeconds", track.durationSeconds)
                put("artworkUrl", track.artworkUrl)
            })
        }.toString()

        fun decodeTracks(text: String): List<Track> = Json.parseToJsonElement(text).jsonArray.map { element ->
            val item = element.jsonObject
            fun text(key: String) = item[key]?.jsonPrimitive?.contentOrNull
            Track(
                id = item.getValue("id").jsonPrimitive.content,
                title = text("title").orEmpty(),
                artistName = text("artistName").orEmpty(),
                albumTitle = text("albumTitle"),
                durationSeconds = item["durationSeconds"]?.jsonPrimitive?.intOrNull,
                artworkUrl = text("artworkUrl"),
                isExplicit = item["isExplicit"]?.jsonPrimitive?.boolean ?: false,
            )
        }
    }
}

/** Suspending wrapper for screens. */
suspend fun LocalMusic.importAsync(uris: List<Uri>): Int = withContext(Dispatchers.IO) { import(uris) }
