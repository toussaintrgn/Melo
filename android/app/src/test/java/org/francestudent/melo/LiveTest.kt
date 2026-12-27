package org.francestudent.melo

import kotlinx.coroutines.runBlocking
import org.francestudent.melo.data.ImportReading
import org.francestudent.melo.data.ImportSource
import org.francestudent.melo.data.InnerTubeClient
import org.francestudent.melo.data.LyricsService
import org.francestudent.melo.data.PlaylistImporter
import org.francestudent.melo.data.SearchCategory
import org.francestudent.melo.data.StreamResolver
import org.francestudent.melo.model.SearchItem
import org.francestudent.melo.model.Track
import org.francestudent.melo.offline.OfflineFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Talks to the real services. Skipped unless `MELO_LIVE=1`. */
class LiveTest {
    @get:Rule val folder = TemporaryFolder()
    private val client = InnerTubeClient()
    private val importer = PlaylistImporter(client)

    @Before fun onlyWhenAsked() = assumeTrue(System.getenv("MELO_LIVE") == "1")

    @Test fun searchThenDownload() {
        val page = runBlocking { client.search("daft punk", SearchCategory.Songs) }
        assertTrue(page.tracks.isNotEmpty())
        val more = runBlocking { client.more(checkNotNull(page.continuation)) }
        assertTrue(more.tracks.isNotEmpty())

        val id = page.tracks.first().id
        val files = OfflineFiles(folder.root, StreamResolver())
        var progress = 0f
        files.download(id) { progress = it }
        assertEquals(1f, progress)
        assertNotNull(files.playlist(id))
        println("LIVE ${files.sizeInBytes()} bytes for ${page.tracks.first().durationSeconds} s")
        assertTrue(files.sizeInBytes() > 500_000)
        files.delete(id)
        assertEquals(0L, files.sizeInBytes())
    }

    @Test fun catalogPages() = runBlocking {
        val artists = client.search("daft punk", SearchCategory.Artists).items
        val artist = client.artist((artists.first() as SearchItem.Artist).id)
        assertTrue(artist.topTracks.isNotEmpty())
        val section = artist.sections.first { it.more != null }
        assertTrue(client.releases(section.more!!).items.isNotEmpty())
        val album = client.search("random access memories", SearchCategory.Albums).items.first() as SearchItem.Album
        assertTrue(client.album(album.id).tracks.isNotEmpty())
        val playlist = client.search("daft punk", SearchCategory.Playlists).items.first() as SearchItem.Playlist
        assertTrue(client.collection(playlist.id).tracks.isNotEmpty())
    }

    @Test fun youTubePlaylist() =
        checkImport("https://music.youtube.com/playlist?list=PL4fGSI1pDJn6puJdseH2Rt9sMvt9E2M4i")

    @Test fun spotifyPlaylist() = checkImport("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M")

    @Test fun deezerPlaylist() = checkImport("https://www.deezer.com/fr/playlist/908622995")

    private fun checkImport(link: String) = runBlocking {
        val reading = importer.read(checkNotNull(ImportSource.detect(link)))
        when (reading) {
            is ImportReading.Playable -> {
                println("LIVE ${reading.name}: ${reading.tracks.size} tracks")
                assertTrue(reading.tracks.size > 10)
            }
            is ImportReading.ToMatch -> {
                val matches = reading.tracks.take(5).map { importer.match(it) }
                val good = matches.count { it.track != null && !it.isUnsure }
                println("LIVE ${reading.name}: ${reading.tracks.size} tracks, $good/5 matched")
                assertTrue(reading.tracks.size > 10)
                assertTrue(matches.count { it.track != null } >= 3)
            }
        }
    }

    @Test fun suggestionsAndRadio() = runBlocking {
 val client = InnerTubeClient()
        assertTrue(client.suggestions("daft p").isNotEmpty())
 val tracks = client.radio("khnokW3Mw24")
        assertTrue(tracks.size > 10)
 assertEquals("khnokW3Mw24", tracks.first().id)
    }

    @Test fun lyrics() = runBlocking {
        val track = Track("a", "Get Lucky", "Daft Punk", durationSeconds = 369)
        assertTrue(checkNotNull(LyricsService().find(track)).lyrics.synced.size > 10)
    }
}
