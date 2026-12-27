package org.francestudent.melo.data

import org.francestudent.melo.model.Track
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Listening recap computed from the history (no network, no extra storage).
 * Port of the iOS `ListeningRecap`.
 */
data class ListeningRecap(
    val playCount: Int,
    /** Sum of the known track durations, in seconds (an estimate: a play may have been skipped early). */
    val listeningTimeSeconds: Double,
    val distinctTracks: Int,
    val distinctArtists: Int,
    val topTracks: List<Ranked<Track>>,
    val topArtists: List<Ranked<String>>,
    /** Plays per hour of the day (0–23). */
    val hours: List<Int>,
    val busiestHour: Int?,
    /** Longest run of consecutive days with at least one play. */
    val longestStreak: Int,
) {
    data class Play(val track: Track, val playedAtMs: Long)

    data class Ranked<T>(val item: T, val count: Int)

    /** Half-open time range `[fromMs, toMs)`, as in Swift's `Range<Date>`. */
    data class TimeRange(val fromMs: Long, val toMs: Long) {
        val lowerBound: Long get() = fromMs
        val upperBound: Long get() = toMs
        operator fun contains(playedAtMs: Long): Boolean = playedAtMs >= fromMs && playedAtMs < toMs
    }

    enum class Period {
        Week, Month, Year, All;

        /** Start of the period, or null for "all". */
        fun start(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
            val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMs), zone)
            return when (this) {
                Week -> now.minusDays(7).toInstant().toEpochMilli()
                Month -> now.minusDays(30).toInstant().toEpochMilli()
                Year -> now.toLocalDate().withDayOfYear(1).atStartOfDay(zone).toInstant().toEpochMilli()
                All -> null
            }
        }

        /**
         * Period of the same length just before this one. Null for "all".
         * The current year is compared with the same dates of the previous year.
         */
        fun previousRange(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): TimeRange? {
            val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMs), zone)
            val start = start(nowMs, zone) ?: return null
            val startTime = ZonedDateTime.ofInstant(Instant.ofEpochMilli(start), zone)
            val previous: Pair<Long, Long>? = when (this) {
                Week -> startTime.minusDays(7).toInstant().toEpochMilli() to start
                Month -> startTime.minusDays(30).toInstant().toEpochMilli() to start
                Year -> startTime.minusYears(1).toInstant().toEpochMilli() to now.minusYears(1).toInstant().toEpochMilli()
                All -> null
            }
            val range = previous ?: return null
            if (range.first >= range.second) return null
            return TimeRange(range.first, range.second)
        }
    }

    companion object {
        fun make(
            plays: List<Play>,
            period: Period,
            nowMs: Long = System.currentTimeMillis(),
            zone: ZoneId = ZoneId.systemDefault(),
            limit: Int = 5,
        ): ListeningRecap {
            val start = period.start(nowMs, zone)
            val kept = plays.filter { start == null || it.playedAtMs >= start }

            class Entry(var count: Int, var latest: Long)

            fun <K> ranked(key: (Play) -> K): List<Pair<K, Int>> {
                val counts = HashMap<K, Entry>()
                for (play in kept) {
                    val k = key(play)
                    val entry = counts[k]
                    if (entry == null) {
                        counts[k] = Entry(1, play.playedAtMs)
                    } else {
                        entry.count++
                        if (play.playedAtMs > entry.latest) entry.latest = play.playedAtMs
                    }
                }
                // Ties: most recently played first, so the order is stable and meaningful.
                return counts.entries
                    .sortedWith(
                        compareByDescending<Map.Entry<K, Entry>> { it.value.count }
                            .thenByDescending { it.value.latest },
                    )
                    .map { it.key to it.value.count }
            }

            val trackRanking = ranked { it.track.id }
            // The last known metadata of each track wins: the dictionary keeps the first entry of `plays`.
            val latestTrack = HashMap<String, Track>()
            for (play in kept) latestTrack.putIfAbsent(play.track.id, play.track)
            val artistRanking = ranked { Recommender.mainArtist(it.track.artistName) }
                .filter { it.first.isNotEmpty() }

            val hourCounts = IntArray(24)
            for (play in kept) {
                val hour = Instant.ofEpochMilli(play.playedAtMs).atZone(zone).hour
                hourCounts[hour]++
            }
            val peak = hourCounts.max()
            val busiest = if (peak > 0) hourCounts.indexOf(peak) else null

            return ListeningRecap(
                playCount = kept.size,
                listeningTimeSeconds = kept.sumOf { (it.track.durationSeconds ?: 0).toDouble() },
                distinctTracks = trackRanking.size,
                distinctArtists = artistRanking.size,
                topTracks = trackRanking.take(limit).mapNotNull { (id, count) ->
                    latestTrack[id]?.let { Ranked(it, count) }
                },
                topArtists = artistRanking.take(limit).map { Ranked(it.first, it.second) },
                hours = hourCounts.toList(),
                busiestHour = busiest,
                longestStreak = streak(kept.map { it.playedAtMs }, zone),
            )
        }

        fun streak(playTimesMs: List<Long>, zone: ZoneId = ZoneId.systemDefault()): Int {
            val days = playTimesMs
                .map { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
                .distinct()
                .sorted()
            var best = 0
            var current = 0
            var previous: LocalDate? = null
            for (day in days) {
                current = if (previous != null && previous.plusDays(1) == day) current + 1 else 1
                if (current > best) best = current
                previous = day
            }
            return best
        }
    }
}

/** Change of the main figures from one period to the next, in percent. Port of the iOS `RecapComparison`. */
data class RecapComparison(val plays: Int, /** Null when no duration was known in the previous period. */ val listeningTime: Int?) {
    companion object {
        /** Null when there is nothing to compare with. */
        fun make(current: ListeningRecap, previous: ListeningRecap): RecapComparison? {
            val plays = change(previous.playCount.toDouble(), current.playCount.toDouble()) ?: return null
            return RecapComparison(plays, change(previous.listeningTimeSeconds, current.listeningTimeSeconds))
        }

        fun change(from: Double, to: Double): Int? {
            if (from <= 0.0) return null
            return swiftRound((to - from) / from * 100.0)
        }

        fun text(change: Int): String = if (change > 0) "+$change %" else "$change %"

        /** Swift's `rounded()`: halves go away from zero, unlike `Math.round`. */
        private fun swiftRound(value: Double): Int =
            (if (value >= 0) floor(value + 0.5) else ceil(value - 0.5)).toInt()
    }
}
