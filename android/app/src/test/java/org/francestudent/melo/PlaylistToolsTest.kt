package org.francestudent.melo

import org.francestudent.melo.data.FavoriteWithDate
import org.francestudent.melo.data.HistoryItem
import org.francestudent.melo.data.PlaylistTools
import org.francestudent.melo.data.PlaylistTools.ExportFormat
import org.francestudent.melo.data.PlaylistTools.Row
import org.francestudent.melo.data.PlaylistTools.SortOrder
import org.francestudent.melo.data.SmartPlaylists
import org.francestudent.melo.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class PlaylistToolsTest {
    private fun track(id: String, title: String, artist: String = "Artiste", duration: Int? = null, album: String? = null) =
        Track(id = id, title = title, artistName = artist, durationSeconds = duration, albumTitle = album)

    private val rows = listOf(
        Row(0, track("1", "Été 10", "Zé", 200, "Soleil"), addedAt = 100),
        Row(1, track("2", "Ete 2", "Alpha", null, "Hiver"), addedAt = 300),
        Row(2, track("3", "Pluie", "Alpha", 120), addedAt = 200),
        Row(3, track("4", "Pluie", "Beta", 120), addedAt = 50),
    )

    @Test fun filterIgnoresCaseAndAccents() {
        val found = PlaylistTools.arrange(rows, SortOrder.Custom, "ete")
        assertEquals(listOf("1", "2"), found.map { it.track.id })
        // "hiv" matches only the album "Hiver" of the second row.
        assertEquals(listOf("2"), PlaylistTools.arrange(rows, SortOrder.Custom, "hiv").map { it.track.id })
        assertEquals(listOf("1", "2", "3", "4"), PlaylistTools.arrange(rows, SortOrder.Custom, "  ").map { it.track.id })
    }

    @Test fun sortsByTitleWithNumbersByValue() {
        assertEquals(listOf("2", "1", "3", "4"), PlaylistTools.arrange(rows, SortOrder.Title, "").map { it.track.id })
    }

    @Test fun sortsByArtistThenTitleAndIsStable() {
        assertEquals(listOf("2", "3", "4", "1"), PlaylistTools.arrange(rows, SortOrder.Artist, "").map { it.track.id })
    }

    @Test fun sortsByDurationWithUnknownLast() {
        assertEquals(listOf("3", "4", "1", "2"), PlaylistTools.arrange(rows, SortOrder.Duration, "").map { it.track.id })
    }

    @Test fun sortsRecentlyAddedFirst() {
        assertEquals(listOf("2", "3", "1", "4"), PlaylistTools.arrange(rows, SortOrder.RecentlyAdded, "").map { it.track.id })
    }

    @Test fun customOrderKeepsOriginalPositions() {
        val shuffled = listOf(rows[2], rows[0])
        assertEquals(listOf(0, 2), PlaylistTools.arrange(shuffled, SortOrder.Custom, "").map { it.index })
    }

    @Test fun exportsText() {
        val tracks = listOf(track("a", "Titre", "Artiste"), track("b", "Sans artiste", ""))
        assertEquals("Artiste - Titre\nSans artiste\n", PlaylistTools.export(tracks, ExportFormat.Text))
    }

    @Test fun exportsCsvWithQuotes() {
        val tracks = listOf(
            track("abc", "Titre, avec virgule", "Dit \"oui\"", 214, "Album"),
        )
        assertEquals(
            "Track Name,Artist Name(s),Album Name,Duration (ms),YouTube ID\n" +
                "\"Titre, avec virgule\",\"Dit \"\"oui\"\"\",Album,214000,abc\n",
            PlaylistTools.export(tracks, ExportFormat.Csv),
        )
    }

    @Test fun exportsYouTubeLinks() {
        val tracks = listOf(track("a", "A"), track("local-1", "Fichier"), track("radio.x", "Station"), track("b", "B"))
        assertEquals(
            "https://www.youtube.com/watch_videos?video_ids=a,b\n",
            PlaylistTools.export(tracks, ExportFormat.YouTubeMusic),
        )
        val many = (1..51).map { track("id$it", "T$it") }
        val links = PlaylistTools.youtubeMusicLinks(many)
        assertEquals(2, links.size)
        assertEquals(50, links[0].substringAfter("video_ids=").split(",").size)
        assertEquals("https://www.youtube.com/watch_videos?video_ids=id51", links[1])
        assertTrue(PlaylistTools.youtubeMusicLinks(emptyList()).isEmpty())
    }

    @Test fun escapesCsvFields() {
        assertEquals("simple", PlaylistTools.csvField("simple"))
        assertEquals("\"a;b\"", PlaylistTools.csvField("a;b"))
        assertEquals("\"a\nb\"", PlaylistTools.csvField("a\nb"))
        assertEquals("\"a\"\"b\"", PlaylistTools.csvField("a\"b"))
    }

    @Test fun makesSafeFileNames() {
        assertEquals("Ma playlist.csv", PlaylistTools.fileName("Ma playlist", ExportFormat.Csv))
        assertEquals("a-b-c.txt", PlaylistTools.fileName("a/b:c", ExportFormat.Text))
        assertEquals("Playlist.txt", PlaylistTools.fileName("   ", ExportFormat.YouTubeMusic))
        assertEquals("Mix.txt", PlaylistTools.fileName("Mix", ExportFormat.YouTubeMusic))
    }

    @Test fun smartMostPlayedRanksAndBreaksTiesByRecentPlay() {
        val a = track("a", "A")
        val b = track("b", "B")
        val c = track("c", "C")
        val history = listOf(
            HistoryItem(1, 10, a), HistoryItem(2, 20, b), HistoryItem(3, 30, a),
            HistoryItem(4, 40, c), HistoryItem(5, 50, b), HistoryItem(6, 60, b),
        )
        assertEquals(listOf("b", "a", "c"), SmartPlaylists.mostPlayed(history).map { it.id })
    }

    @Test fun smartNeverPlayedKeepsSavedOrderWithoutDuplicates() {
        val a = track("a", "A")
        val b = track("b", "B")
        val history = listOf(HistoryItem(1, 10, a))
        assertEquals(listOf("b", "c"), SmartPlaylists.neverPlayed(history, listOf(b, a, b, track("c", "C"))).map { it.id })
    }

    @Test fun smartLikedThisMonth() {
        val zone = ZoneId.of("Europe/Paris")
        val now = Instant.parse("2026-12-27T12:00:00Z").toEpochMilli()
        val startOfMonth = Instant.parse("2026-11-30T23:00:00Z").toEpochMilli() // 1 December, Paris
        val old = track("old", "Old")
        val recent = track("recent", "Recent")
        val edge = track("edge", "Edge")
        val favorites = listOf(
            FavoriteWithDate(startOfMonth - 1, old),
            FavoriteWithDate(startOfMonth, edge),
            FavoriteWithDate(now, recent),
        )
        assertEquals(listOf("edge", "recent"), SmartPlaylists.likedThisMonth(favorites, now, zone).map { it.id })
    }
}
