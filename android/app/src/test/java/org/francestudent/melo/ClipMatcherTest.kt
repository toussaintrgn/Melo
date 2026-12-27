package org.francestudent.melo

import org.francestudent.melo.data.ClipMatcher
import org.francestudent.melo.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipMatcherTest {
    private val song = Track(
        id = "song",
        title = "Nuit étoilée",
        artistName = "Léa Moreau",
        durationSeconds = 214,
        artworkUrl = "https://lh3.googleusercontent.com/cover",
    )

    private fun video(
        id: String,
        title: String,
        artist: String = "Léa Moreau",
        duration: Int? = 214,
    ) = Track(
        id = id,
        title = title,
        artistName = artist,
        durationSeconds = duration,
        artworkUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
    )

    @Test
    fun tellsVideosFromCovers() {
        assertTrue(ClipMatcher.isVideo(video("v", "Clip")))
        assertFalse(ClipMatcher.isVideo(song))
        assertFalse(ClipMatcher.isVideo(song.copy(artworkUrl = null)))
        assertFalse(ClipMatcher.isVideo(song.copy(artworkUrl = "not a url")))
    }

    @Test
    fun removesBracketsFromTitles() {
        assertEquals("Title", ClipMatcher.withoutBrackets("Title (Official Video) [4K]"))
        assertEquals("Nuit étoilée", ClipMatcher.withoutBrackets("Nuit étoilée"))
        // Nothing left: the original title is kept.
        assertEquals("(Live)", ClipMatcher.withoutBrackets("(Live)"))
    }

    @Test
    fun picksTheBestMatchingClip() {
        val wrongArtist = video("wrong", "Nuit étoilée", artist = "Autre Artiste")
        val cover = video("cover", "Nuit étoilée (Cover)")
        val live = video("live", "Nuit étoilée (Live)")
        val tooLong = video("long", "Nuit étoilée", duration = 400)
        val official = video("official", "Nuit étoilée (Clip officiel)")

        assertEquals(official, ClipMatcher.best(listOf(wrongArtist, cover, live, tooLong, official), song))
        assertNull(ClipMatcher.best(listOf(cover, live, tooLong), song))
        assertNull(ClipMatcher.best(emptyList(), song))
    }

    @Test
    fun allowsAVersionWhenTheSongItselfIsOne() {
        val liveSong = Track("s", "Live Forever", "Oasis", durationSeconds = 276)
        val liveVideo = video("l", "Live Forever (Live)", artist = "Oasis", duration = 276)
        assertEquals(liveVideo, ClipMatcher.best(listOf(liveVideo), liveSong))
    }

    @Test
    fun ignoresUnknownDurationsWhenScoring() {
        val unknownSong = song.copy(durationSeconds = null)
        val unknownVideo = video("v", "Nuit étoilée", duration = null)
        assertEquals(unknownVideo, ClipMatcher.best(listOf(unknownVideo), unknownSong))
    }
}
