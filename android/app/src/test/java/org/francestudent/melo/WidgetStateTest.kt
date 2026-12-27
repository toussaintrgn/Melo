package org.francestudent.melo

import org.francestudent.melo.model.Track
import org.francestudent.melo.widget.WidgetRecent
import org.francestudent.melo.widget.WidgetState
import org.francestudent.melo.widget.WidgetTrackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetStateTest {
    private fun track(id: String, title: String = "Title $id", artist: String = "Artist $id") =
        Track(id, title, artist, durationSeconds = 210, artworkUrl = "https://img/$id.jpg")

    @Test
    fun addRecentPutsTheLatestFirstWithoutDuplicates() {
        val recents = listOf(WidgetRecent("a", "A", "X"), WidgetRecent("b", "B", "Y"), WidgetRecent("c", "C", "Z"))
        val updated = WidgetState.addRecent(recents, WidgetRecent("b", "B", "Y"))
        assertEquals(listOf("b", "a", "c"), updated.map { it.id })
    }

    @Test
    fun addRecentStopsAtTheLimit() {
        val recents = (1..WidgetState.LIMIT).map { WidgetRecent("$it", "T$it", "A$it") }
        val updated = WidgetState.addRecent(recents, WidgetRecent("new", "New", "A"))
        assertEquals(WidgetState.LIMIT, updated.size)
        assertEquals("new", updated.first().id)
        assertEquals("${WidgetState.LIMIT - 1}", updated.last().id)
    }

    @Test
    fun recentsOfKeepsOnlyDistinctTracksInOrder() {
        val tracks = listOf(track("1"), track("2"), track("1"), track("3"))
        val recents = WidgetState.recentsOf(tracks)
        assertEquals(listOf("1", "2", "3"), recents.map { it.id })
        assertEquals("Title 1", recents.first().title)
        assertEquals("Artist 1", recents.first().artist)
        assertEquals(210, recents.first().durationSeconds)
        assertEquals("https://img/1.jpg", recents.first().artworkUrl)
    }

    @Test
    fun trackStateRoundTrips() {
        val state = WidgetTrackState(
            id = "abc", title = "One More Time", artist = "Daft Punk",
            artworkUrl = "https://img/abc.jpg", isPlaying = true,
            elapsedMs = 95_000, durationMs = 320_000, updatedAt = 1_700_000_000_000,
        )
        val decoded = WidgetState.trackFromJson(WidgetState.trackToJson(state))
        assertEquals(state, decoded)
    }

    @Test
    fun trackStateWithoutArtworkAndPausedRoundTrips() {
        val state = WidgetTrackState("x", "T", "A", artworkUrl = null, isPlaying = false)
        val decoded = WidgetState.trackFromJson(WidgetState.trackToJson(state))
        assertEquals(state, decoded)
        assertFalse(decoded!!.isPlaying)
    }

    @Test
    fun invalidTrackJsonGivesNull() {
        assertNull(WidgetState.trackFromJson(null))
        assertNull(WidgetState.trackFromJson(""))
        assertNull(WidgetState.trackFromJson("not json"))
        assertNull(WidgetState.trackFromJson("{}"))
        assertNull(WidgetState.trackFromJson("{\"id\":\"\"}"))
    }

    @Test
    fun recentsRoundTrip() {
        val recents = listOf(
            WidgetRecent("1", "Midnight City", "M83", "https://img/1.jpg", 243),
            WidgetRecent("2", "Nightcall", "Kavinsky", null, null),
        )
        val decoded = WidgetState.recentsFromJson(WidgetState.recentsToJson(recents))
        assertEquals(recents, decoded)
        assertTrue(WidgetState.recentsFromJson("oops").isEmpty())
        assertTrue(WidgetState.recentsFromJson(null).isEmpty())
    }
}
