package org.francestudent.melo

import kotlinx.serialization.json.Json
import org.francestudent.melo.data.Lyrics
import org.francestudent.melo.data.LyricsRecord
import org.francestudent.melo.data.LyricsService
import org.francestudent.melo.model.Track
import org.francestudent.melo.ui.LyricsExtract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Same cases as `Lot3Tests` on iOS. */
class LyricsTest {
    private val track = Track("a", "One More Time (Official Video)", "Daft Punk", durationSeconds = 320)

    private fun record(title: String, artist: String, duration: Double, synced: String?) =
        LyricsRecord(title, artist, duration, isInstrumental = false, plain = "x", synced = synced)

    @Test fun parsesSeveralTimestampsAndIgnoresMetadata() {
        val lines = Lyrics.parseLrc("[ar:Daft Punk]\n[00:17.12] One more time\n[00:20.50][01:10.00] We're gonna\n[00:25.3]\n")
        assertEquals(listOf(17120L, 20500L, 25300L, 70000L), lines.map { it.timeMs })
        assertEquals("We're gonna", lines[1].text)
        assertEquals("", lines[2].text)
    }

    @Test fun currentLineFollowsTime() {
        val lines = Lyrics.parseLrc("[00:10.00]a\n[00:20.00]b\n[00:30.00]c")
        assertNull(Lyrics.currentIndex(lines, 5000))
        assertEquals(0, Lyrics.currentIndex(lines, 10000))
        assertEquals(1, Lyrics.currentIndex(lines, 29900))
        assertEquals(2, Lyrics.currentIndex(lines, 400000))
    }

    @Test fun titleNoiseIsRemoved() {
        assertEquals(
            "Missing (Todd Terry Remix)",
            LyricsService.cleanTitle("Missing (Todd Terry Remix) [Official Music Video]"),
        )
        assertEquals("Tout va bien", LyricsService.cleanTitle("Tout va bien (Clip officiel)"))
    }

    @Test fun bestRecordIsMatchingAndSynced() {
        val plain = record("One More Time", "Daft Punk", 320.0, null)
        val synced = record("One More Time", "Daft Punk", 321.0, "[00:01.00]One more time")
        val other = record("Other Song", "Someone", 100.0, "[00:01.00]x")
        assertEquals(synced, LyricsService.best(listOf(plain, synced, other), track))
        assertNull(LyricsService.best(listOf(other), track))
    }

    @Test fun savedRecordIsReadBack() {
        val record = record("One \"More\" Time", "Daft Punk", 321.5, "[00:01.00]One\n[00:02.00]more")
        assertEquals(record, LyricsRecord.from(Json.parseToJsonElement(record.toJson())))
        val plain = record("a", "b", 1.0, null)
        assertEquals(plain, LyricsRecord.from(Json.parseToJsonElement(plain.toJson())))
    }

    @Test fun extractIsShortAndConsecutive() {
        assertEquals(2..2, LyricsExtract.selecting(2, null))
        assertEquals(2..5, LyricsExtract.selecting(5, 2..2))
        assertEquals(6..6, LyricsExtract.selecting(6, 2..5))
        assertNull(LyricsExtract.selecting(2, 2..2))
    }
}
