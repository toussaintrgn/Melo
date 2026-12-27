package org.francestudent.melo

import org.francestudent.melo.data.ListeningRecap
import org.francestudent.melo.data.RecapComparison
import org.francestudent.melo.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ListeningRecapTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val calendarZone = zone

    private fun at(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    private fun track(id: String = "a", title: String = "A", artist: String = "B", duration: Int? = 200) =
        Track(id, title, artist, durationSeconds = duration)

    private fun recap(plays: Int, duration: Int? = 200): ListeningRecap {
        val track = track(duration = duration)
        return ListeningRecap.make(
            (0 until plays).map { ListeningRecap.Play(track, it * 1_000L) },
            ListeningRecap.Period.All,
        )
    }

    // RecapComparisonTests on iOS

    @Test fun previousWeekEndsWhereThisOneStarts() {
        val now = at(2026, 12, 23)
        val range = ListeningRecap.Period.Week.previousRange(now, calendarZone)
        assertNotNull(range)
        assertEquals(ListeningRecap.Period.Week.start(now, calendarZone), range!!.upperBound)
        assertEquals(ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), zone).minusDays(14).toInstant().toEpochMilli(), range.lowerBound)
        assertNull(ListeningRecap.Period.All.previousRange(now, calendarZone))
    }

    @Test fun changesAreInPercent() {
        assertEquals(50, RecapComparison.make(recap(3), recap(2))?.plays)
        assertEquals(-50, RecapComparison.make(recap(1), recap(2))?.listeningTime)
        assertNull(RecapComparison.make(recap(1), recap(0)))
        assertEquals(0, RecapComparison.make(recap(1), recap(1, duration = null))?.plays)
        assertNull(RecapComparison.make(recap(1), recap(1, duration = null))?.listeningTime)
        assertEquals("+50 %", RecapComparison.text(50))
        assertEquals("-25 %", RecapComparison.text(-25))
        assertEquals("0 %", RecapComparison.text(0))
    }

    @Test fun yearComparesWithTheSameDatesLastYear() {
        val now = at(2026, 12, 23)
        val range = ListeningRecap.Period.Year.previousRange(now, zone)!!
        assertEquals(at(2025, 1, 1, hour = 0), range.lowerBound)
        assertEquals(at(2025, 12, 23), range.upperBound)
        assertFalse(now in range)
    }

    @Test fun monthCoversTheThirtyDaysBefore() {
        val now = at(2026, 12, 23)
        val range = ListeningRecap.Period.Month.previousRange(now, zone)!!
        assertEquals(at(2026, 10, 24), range.lowerBound)
        assertEquals(at(2026, 11, 23), range.upperBound)
    }

    // ListeningRecap on iOS

    @Test fun periodFiltersPlays() {
        val now = at(2026, 12, 23)
        val plays = listOf(
            ListeningRecap.Play(track(id = "old"), at(2025, 12, 31)),
            ListeningRecap.Play(track(id = "recent"), now - 60_000),
        )
        assertEquals(2, ListeningRecap.make(plays, ListeningRecap.Period.All, now, zone).playCount)
        assertEquals(1, ListeningRecap.make(plays, ListeningRecap.Period.Week, now, zone).playCount)
        assertEquals(1, ListeningRecap.make(plays, ListeningRecap.Period.Year, now, zone).playCount)
        val weekAgo = ListeningRecap.make(listOf(ListeningRecap.Play(track(id = "old"), at(2025, 12, 31))), ListeningRecap.Period.Year, now, zone)
        assertEquals(0, weekAgo.playCount)
    }

    @Test fun ranksTracksAndArtistsByCountThenRecency() {
        val now = at(2026, 12, 23)
        val a = track("a", "A", "Daft Punk, Pharrell")
        val b = track("b", "B", "Daft Punk")
        val c = track("c", "C", "Other")
        val plays = listOf(
            ListeningRecap.Play(a, now - 1_000),
            ListeningRecap.Play(b, now - 2_000),
            ListeningRecap.Play(b, now - 500),
            ListeningRecap.Play(c, now - 3_000),
            ListeningRecap.Play(c, now - 4_000),
        )
        val recap = ListeningRecap.make(plays, ListeningRecap.Period.All, now, zone)
        assertEquals(5, recap.playCount)
        assertEquals(3, recap.distinctTracks)
        assertEquals(2, recap.distinctArtists)
        // b and c are played twice; b was played more recently.
        assertEquals(listOf("b", "c", "a"), recap.topTracks.map { it.item.id })
        assertEquals(listOf(2, 2, 1), recap.topTracks.map { it.count })
        // Daft Punk (3 plays, including a) leads, Other follows.
        assertEquals(listOf("Daft Punk", "Other"), recap.topArtists.map { it.item })
        assertEquals(listOf(3, 2), recap.topArtists.map { it.count })
    }

    @Test fun listeningTimeSumsKnownDurationsOnly() {
        val plays = listOf(
            ListeningRecap.Play(track(id = "a", duration = 120), 1),
            ListeningRecap.Play(track(id = "b", duration = null), 2),
            ListeningRecap.Play(track(id = "a", duration = 120), 3),
        )
        val recap = ListeningRecap.make(plays, ListeningRecap.Period.All)
        assertEquals(240.0, recap.listeningTimeSeconds, 0.0)
    }

    @Test fun keepsTheLastMetadataOfEachTrack() {
        val plays = listOf(
            ListeningRecap.Play(track("a", "Old title", "Old artist"), 1),
            ListeningRecap.Play(track("a", "New title", "New artist"), 2),
        )
        val recap = ListeningRecap.make(plays, ListeningRecap.Period.All)
        // The first entry of the list wins, as the iOS dictionary built with `uniquingKeysWith: first`.
        assertEquals("Old title", recap.topTracks.single().item.title)
    }

    @Test fun limitsTopTracksAndArtists() {
        val plays = (0 until 10).map { ListeningRecap.Play(track("t$it", "T$it", "Artist $it"), it.toLong()) }
        val recap = ListeningRecap.make(plays, ListeningRecap.Period.All, limit = 3)
        assertEquals(3, recap.topTracks.size)
        assertEquals(3, recap.topArtists.size)
        assertEquals(10, recap.distinctTracks)
    }

    @Test fun countsHoursAndFindsTheBusiest() {
        val now = at(2026, 12, 23)
        val plays = listOf(
            ListeningRecap.Play(track(id = "a", artist = "A"), at(2026, 12, 20, hour = 9)),
            ListeningRecap.Play(track(id = "b", artist = "B"), at(2026, 12, 21, hour = 9)),
            ListeningRecap.Play(track(id = "c", artist = "C"), at(2026, 12, 22, hour = 21)),
        )
        val recap = ListeningRecap.make(plays, ListeningRecap.Period.Year, now, zone)
        assertEquals(24, recap.hours.size)
        assertEquals(2, recap.hours[9])
        assertEquals(1, recap.hours[21])
        assertEquals(9, recap.busiestHour)
    }

    @Test fun busiestHourIsNullWithoutPlays() {
        val recap = ListeningRecap.make(emptyList(), ListeningRecap.Period.All)
        assertEquals(0, recap.playCount)
        assertNull(recap.busiestHour)
        assertEquals(0, recap.longestStreak)
        assertTrue(recap.topTracks.isEmpty())
        assertTrue(recap.hours.all { it == 0 })
    }

    @Test fun streakCountsConsecutiveDays() {
        val play = track()
        val dates = listOf(
            at(2026, 12, 1), at(2026, 12, 2, hour = 20), at(2026, 12, 2, hour = 8),
            at(2026, 12, 4), at(2026, 12, 5), at(2026, 12, 6),
        )
        assertEquals(3, ListeningRecap.streak(dates.map { it }, zone))
        assertEquals(1, ListeningRecap.streak(listOf(at(2026, 12, 10)), zone))
        assertEquals(0, ListeningRecap.streak(emptyList(), zone))
        assertEquals(3, ListeningRecap.make(dates.map { ListeningRecap.Play(play, it) }, ListeningRecap.Period.All, zone = zone).longestStreak)
    }
}
