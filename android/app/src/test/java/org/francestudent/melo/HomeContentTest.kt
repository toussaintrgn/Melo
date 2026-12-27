package org.francestudent.melo

import org.francestudent.melo.data.PlaylistSummary
import org.francestudent.melo.model.Track
import org.francestudent.melo.ui.HomeContent
import org.francestudent.melo.ui.Shortcut
import org.francestudent.melo.ui.headline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeContentTest {
    private fun track(id: String, artist: String = "Artist $id") = Track(id, "Title $id", artist)

    private val playlist = PlaylistSummary(1, "uuid-1", "Focus", 2, "a\nb")

    @Test
    fun ranksSongsAndArtists() {
        val plays = listOf(track("1", "Léa feat. Tom"), track("2"), track("1", "Léa feat. Tom"), track("3", "Léa"))
        val home = HomeContent(plays, emptyList(), emptyList())
        assertEquals(listOf("1", "2", "3"), home.recent.map { it.id })
        assertEquals(listOf("1"), home.top.map { it.id })
        assertEquals("Léa", home.artists.first().name)
    }

    @Test
    fun keepsAnEvenNumberOfShortcuts() {
        val plays = listOf(track("1"), track("2"), track("3"))
        val home = HomeContent(plays, listOf(track("9")), listOf(playlist))
        // Liked songs, playlist, then two songs without the last one played.
        assertEquals(4, home.shortcuts.size)
        assertEquals(Shortcut.OfTrack(track("2")), home.shortcuts[2])
        assertEquals(2, HomeContent(plays.take(2), listOf(track("9")), listOf(playlist)).shortcuts.size)
    }

    @Test
    fun isEmptyOnFirstLaunch() {
        assertTrue(HomeContent(emptyList(), emptyList(), emptyList()).isEmpty)
    }

    @Test
    fun picksTheGiantWord() {
        assertEquals("NUIT", headline("La nuit d'été"))
        assertEquals("ABCDEFGHI", headline("abcdefghijkl"))
        assertEquals("HARDTEKK", headline("…"))
    }
}
