package org.francestudent.melo.data

import org.francestudent.melo.model.Track
import java.time.Instant
import java.time.ZoneId

enum class SmartPlaylist { MostPlayed, NeverPlayed, LikedThisMonth }

/// Playlists computed from the library, always up to date. Same rules as the iOS `SmartPlaylist`.
object SmartPlaylists {
    const val LIMIT = 100

    /** Most played songs over the whole stored history, most played first (ties: most recently played). */
    fun mostPlayed(history: List<HistoryItem>): List<Track> {
        class Count(val track: Track, var plays: Int, var latest: Long)

        val counts = LinkedHashMap<String, Count>()
        for (play in history) {
            val existing = counts[play.track.id]
            if (existing == null) {
                counts[play.track.id] = Count(play.track, 1, play.playedAt)
            } else {
                existing.plays++
                if (play.playedAt > existing.latest) existing.latest = play.playedAt
            }
        }
        return counts.values
            .sortedWith(compareByDescending<Count> { it.plays }.thenByDescending { it.latest })
            .take(LIMIT)
            .map { it.track }
    }

    /** Saved songs (liked songs and playlists) that were never played, without duplicates. */
    fun neverPlayed(history: List<HistoryItem>, saved: List<Track>): List<Track> {
        val seen = history.mapTo(mutableSetOf()) { it.track.id }
        return saved.filter { seen.add(it.id) }.take(LIMIT)
    }

    /** Liked songs added since the first day of the current month. */
    fun likedThisMonth(
        favorites: List<FavoriteWithDate>,
        nowMs: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<Track> {
        val start = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
            .withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return favorites.filter { it.addedAt >= start }.map { it.track }.take(LIMIT)
    }
}
