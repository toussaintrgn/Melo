package org.francestudent.melo.playback

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.francestudent.melo.model.Track
import java.io.File

/** What was playing, to find it again when the app reopens. */
data class SavedQueue(
    val tracks: List<Track>,
    val index: Int,
    val positionMs: Long,
    val isShuffled: Boolean = false,
    val repeatMode: Int = 0,
    /** Indices of [tracks] in the order they are played, when shuffled. */
    val order: List<Int> = emptyList(),
) {
    fun toJson(): String = buildJsonObject {
        put("index", index)
        put("positionMs", positionMs)
        put("isShuffled", isShuffled)
        put("repeatMode", repeatMode)
        putJsonArray("order") { order.forEach { add(it) } }
        putJsonArray("tracks") {
            for (track in tracks) {
                addJsonObject {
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
            }
        }
    }.toString()

    companion object {
        /** `null` when the text is damaged or holds no valid position. */
        fun fromJson(text: String): SavedQueue? = runCatching {
            val root = Json.parseToJsonElement(text).jsonObject
            val tracks = root.getValue("tracks").jsonArray.map { element ->
                val item = element.jsonObject
                fun text(key: String) = item[key]?.jsonPrimitive?.contentOrNull
                Track(
                    id = item.getValue("id").jsonPrimitive.content,
                    title = text("title").orEmpty(),
                    artistName = text("artistName").orEmpty(),
                    artistId = text("artistId"),
                    albumTitle = text("albumTitle"),
                    albumId = text("albumId"),
                    durationSeconds = item["durationSeconds"]?.jsonPrimitive?.intOrNull,
                    artworkUrl = text("artworkUrl"),
                    isExplicit = item.getValue("isExplicit").jsonPrimitive.boolean,
                )
            }
            SavedQueue(
                tracks = tracks,
                index = root.getValue("index").jsonPrimitive.int,
                positionMs = root.getValue("positionMs").jsonPrimitive.long.coerceAtLeast(0),
                isShuffled = root.getValue("isShuffled").jsonPrimitive.boolean,
                repeatMode = root.getValue("repeatMode").jsonPrimitive.int.takeIf { it in 0..2 } ?: 0,
                order = root["order"]?.jsonArray?.map { it.jsonPrimitive.int }.orEmpty()
                    .takeIf { it.sorted() == tracks.indices.toList() }.orEmpty(),
            ).takeIf { it.index in tracks.indices }
        }.getOrNull()
    }
}

class QueueStore(private val file: File) {
    @Synchronized
    fun read(): SavedQueue? = runCatching { file.readText() }.getOrNull()?.let(SavedQueue::fromJson)

    /** Goes through a second file: a crash while writing keeps the previous queue. */
    @Synchronized
    fun write(queue: SavedQueue) {
        runCatching {
            val draft = File(file.path + ".tmp")
            draft.writeText(queue.toJson())
            draft.renameTo(file)
        }
    }
}
