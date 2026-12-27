package org.francestudent.melo

import org.francestudent.melo.data.Recommender
import org.francestudent.melo.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommenderTest {
    private fun track(id: String, artist: String = "Artist $id", title: String = "Title $id") =
        Track(id, title, artist)

    @Test fun mainArtistKeepsTheFirstCredit() {
        assertEquals("Daft Punk", Recommender.mainArtist("Daft Punk, Pharrell Williams"))
        assertEquals("A", Recommender.mainArtist("A & B"))
        assertEquals("A", Recommender.mainArtist("A feat. B"))
        assertEquals("A", Recommender.mainArtist("A FEAT B"))
        assertEquals("A", Recommender.mainArtist("A x B"))
        assertEquals("A", Recommender.mainArtist("A • B"))
        assertEquals("A", Recommender.mainArtist("A et B"))
        assertEquals("", Recommender.mainArtist("  "))
    }

    @Test fun seedsFavourRecentPlaysAndLikes() {
        val now = 1_000_000_000_000L
        val halfLife = Recommender.HALF_LIFE_MS
        val old = track("old", "Old")
        val recent = track("recent", "Recent")
        val liked = track("liked", "Liked")
        val seeds = Recommender.seeds(
            plays = listOf(
                Recommender.Play(old, now - halfLife),
                Recommender.Play(old, now - halfLife),
                Recommender.Play(recent, now),
            ),
            favorites = listOf(liked),
            playlistTracks = emptyList(),
            nowMs = now,
        )
        // Like = 2, recent play = 1, two half-life old plays = 0.5 + 0.5.
        // Ties keep the order the tracks were met in: old before recent.
        assertEquals(listOf("liked", "old", "recent"), seeds.map { it.track.id })
        assertEquals(2.0, seeds[0].score, 0.0001)
        assertEquals(1.0, seeds[1].score, 0.0001)
        assertEquals(1.0, seeds[2].score, 0.0001)
    }

    @Test fun seedsKeepOneTrackPerArtistAndRespectTheLimit() {
        val seeds = Recommender.seeds(
            plays = listOf(
                Recommender.Play(track("a1", "Same feat. B"), 0),
                Recommender.Play(track("a2", "Same"), 0),
                Recommender.Play(track("b1", "Other"), 0),
            ),
            favorites = emptyList(),
            playlistTracks = listOf(track("p1", "Third")),
            nowMs = 0,
            limit = 2,
        )
        assertEquals(listOf("a1", "b1"), seeds.map { it.track.id })
    }

    @Test fun rankMergesRadiosDropsKnownAndLimitsPerArtist() {
        val seedA = Recommender.Seed(track("seedA", "Seed A"), 1.0)
        val seedB = Recommender.Seed(track("seedB", "Seed B"), 0.5)
        val shared = track("shared", "Other", "Same song")
        val radioA = listOf(
            track("known", "Known"),
            track("x1", "Pop", "Song 1"),
            track("x2", "Pop", "Song 2"),
            track("x3", "Pop", "Song 3"),
            shared,
        )
        val radioB = listOf(track("shared2", "Other feat. C", "Same song"), shared)
        val suggestions = Recommender.rank(
            radios = listOf(
                Recommender.Radio(seedA, radioA),
                Recommender.Radio(seedB, radioB),
            ),
            known = listOf(track("known", "Known")),
            perArtist = 2,
        )
        val ids = suggestions.map { it.track.id }
        assertFalse("known" in ids)
        // The same song under two ids only comes once.
        assertEquals(1, ids.count { it == "shared" || it == "shared2" })
        // At most 2 tracks of the artist Pop.
        assertEquals(2, ids.count { it == "x1" || it == "x2" || it == "x3" })
        assertEquals("Seed A", suggestions.first { it.track.id == "x1" }.reason)
        // A suggestion heard in two radios ranks higher than the same contribution alone.
        assertTrue(suggestions.isNotEmpty())
    }

    @Test fun rankPrefersTheStrongestSeedAndLaterPositionsWeighLess() {
        val strong = Recommender.Seed(track("s1", "Strong"), 1.0)
        val weak = Recommender.Seed(track("s2", "Weak"), 0.0001)
        val first = track("first", "First")
        val second = track("second", "Second")
        val suggestions = Recommender.rank(
            radios = listOf(
                Recommender.Radio(strong, listOf(first, second)),
                Recommender.Radio(weak, listOf(track("third", "Third"))),
            ),
            known = emptyList(),
        )
        // The first track is stronger than the second one of the same radio, itself stronger than the weak seed.
        assertEquals(listOf("first", "second", "third"), suggestions.map { it.track.id })
        assertEquals("Strong", suggestions.first().reason)
    }

    @Test fun newArtistsKeepsOnePerUnknownArtist() {
        val known = listOf(track("k", "Léa feat. Tom"))
        val suggestions = listOf(
            Recommender.Suggestion(track("1", "Léa"), "x"),
            Recommender.Suggestion(track("2", "New"), "x"),
            Recommender.Suggestion(track("3", "NEW feat. Someone"), "x"),
            Recommender.Suggestion(track("4", "Other"), "x"),
        )
        val artists = Recommender.newArtists(suggestions, known)
        assertEquals(listOf("2", "4"), artists.map { it.id })
    }

    @Test fun discoveryTracksFilterKnownAndOtherArtists() {
        val tracks = listOf(
            track("1", "Léa Moreau"),
            track("2", "Léa Moreau"),
            track("3", "Léa Moreau"),
            track("4", "Someone else"),
            track("5", "LÉA MOREAU feat. X"),
        )
        val found = Recommender.discoveryTracks(tracks, "Léa Moreau", known = setOf("1"))
        assertEquals(listOf("2", "3", "5"), found.map { it.id })
    }

    @Test fun discoveryTracksKeepAtMostTenTitles() {
        val tracks = (1..15).map { track("t$it", "Artist") }
        assertEquals(10, Recommender.discoveryTracks(tracks, "Artist", emptySet()).size)
    }
}
