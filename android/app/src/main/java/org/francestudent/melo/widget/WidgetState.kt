package org.francestudent.melo.widget

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.francestudent.melo.model.Track
import kotlin.math.roundToInt

/** Last track shown by the widget, written by the app in its preferences (same role as `WidgetTrack` on iOS). */
data class WidgetTrackState(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val isPlaying: Boolean = false,
    val elapsedMs: Long = 0,
    val durationMs: Long = 0,
    val updatedAt: Long = 0,
)

/** Recently played track shown by the recents widget (same role as `WidgetRecent` on iOS). */
data class WidgetRecent(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val durationSeconds: Int? = null,
)

/** Pure state of the widgets: JSON stored in the preferences and list rules. */
object WidgetState {
    const val LIMIT = 6

    fun trackToJson(state: WidgetTrackState): String = buildJsonObject {
        put("id", state.id)
        put("title", state.title)
        put("artist", state.artist)
        put("artworkUrl", state.artworkUrl)
        put("isPlaying", state.isPlaying)
        put("elapsedMs", state.elapsedMs)
        put("durationMs", state.durationMs)
        put("updatedAt", state.updatedAt)
    }.toString()

    fun trackFromJson(text: String?): WidgetTrackState? {
        if (text.isNullOrBlank()) return null
        val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
        val id = root["id"].text?.takeIf { it.isNotEmpty() } ?: return null
        return WidgetTrackState(
            id = id,
            title = root["title"].text.orEmpty(),
            artist = root["artist"].text.orEmpty(),
            artworkUrl = root["artworkUrl"].text,
            isPlaying = root["isPlaying"].flag ?: false,
            elapsedMs = root["elapsedMs"].long?.coerceAtLeast(0L) ?: 0L,
            durationMs = root["durationMs"].long?.coerceAtLeast(0L) ?: 0L,
            updatedAt = root["updatedAt"].long ?: 0L,
        )
    }

    fun recentsToJson(recents: List<WidgetRecent>): String = buildJsonArray {
        for (recent in recents) {
            add(
                buildJsonObject {
                    put("id", recent.id)
                    put("title", recent.title)
                    put("artist", recent.artist)
                    put("artworkUrl", recent.artworkUrl)
                    put("durationSeconds", recent.durationSeconds)
                },
            )
        }
    }.toString()

    fun recentsFromJson(text: String?): List<WidgetRecent> {
        if (text.isNullOrBlank()) return emptyList()
        val array = runCatching { Json.parseToJsonElement(text) as? JsonArray }.getOrNull() ?: return emptyList()
        return array.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val id = item["id"].text?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            WidgetRecent(
                id = id,
                title = item["title"].text.orEmpty(),
                artist = item["artist"].text.orEmpty(),
                artworkUrl = item["artworkUrl"].text,
                durationSeconds = item["durationSeconds"].int?.takeIf { it > 0 },
            )
        }
    }

    /** Puts [recent] first without duplicates, within [limit], like `WidgetRecent.adding` on iOS. */
    fun addRecent(recents: List<WidgetRecent>, recent: WidgetRecent, limit: Int = LIMIT): List<WidgetRecent> =
        (listOf(recent) + recents.filter { it.id != recent.id }).take(limit)

    /** Recents from a history (most recent first): distinct tracks, in order. */
    fun recentsOf(tracks: List<Track>, limit: Int = LIMIT): List<WidgetRecent> {
        val seen = HashSet<String>()
        val result = ArrayList<WidgetRecent>()
        for (track in tracks) {
            if (!seen.add(track.id)) continue
            result += recentOf(track)
            if (result.size >= limit) break
        }
        return result
    }

    fun recentOf(track: Track) = WidgetRecent(
        id = track.id,
        title = track.title,
        artist = track.artistName,
        artworkUrl = track.artworkUrl,
        durationSeconds = track.durationSeconds,
    )

    private val JsonElement?.text: String? get() = (this as? JsonPrimitive)?.contentOrNull
    private val JsonElement?.flag: Boolean? get() = (this as? JsonPrimitive)?.booleanOrNull
    private val JsonElement?.long: Long? get() = (this as? JsonPrimitive)?.longOrNull
    private val JsonElement?.int: Int? get() = (this as? JsonPrimitive)?.intOrNull
}
