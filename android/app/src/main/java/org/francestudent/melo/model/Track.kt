package org.francestudent.melo.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.net.URI
import java.util.Locale

/** Prefix of the ids of audio files imported by the user. YouTube ids never contain it. */
const val LOCAL_PREFIX = "local-"

/** A playable song or music video. [id] is the YouTube video id. */
@Entity(tableName = "tracks")
data class Track(
    @PrimaryKey
    val id: String,
    val title: String,
    val artistName: String,
    val artistId: String? = null,
    val albumTitle: String? = null,
    val albumId: String? = null,
    val durationSeconds: Int? = null,
    val artworkUrl: String? = null,
    val isExplicit: Boolean = false,
) {
    /** File imported by the user (MP3, M4A, FLAC…). */
    val isLocal: Boolean get() = id.startsWith(LOCAL_PREFIX)

    /** Live radio station: no duration, no seeking, never in the history. */
    val isLive: Boolean get() = id.startsWith("radio.")

    /** Downloads only handle YouTube's HLS playlists. Files and stations are already on the device. */
    val isDownloadable: Boolean get() = !isLocal && !isLive

    /** `null` for a file or a station, which have no YouTube Music page. */
    val shareUrl: String? get() = if (isDownloadable) "https://music.youtube.com/watch?v=$id" else null
}

/** Formats a duration as `m:ss` or `h:mm:ss`. */
fun formatDuration(totalSeconds: Long): String {
    val total = totalSeconds.coerceAtLeast(0)
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val seconds = total % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
    }
}
