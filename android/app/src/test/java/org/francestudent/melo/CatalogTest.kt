package org.francestudent.melo

import org.francestudent.melo.data.DecodingException
import org.francestudent.melo.data.InnerTubeParser
import org.francestudent.melo.data.SearchCategory
import org.francestudent.melo.model.AlbumRoute
import org.francestudent.melo.model.ArtistRoute
import org.francestudent.melo.model.SearchItem
import org.francestudent.melo.ui.Navigator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Same captured responses as the iOS tests. */
class CatalogTest {
    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResource("/$name.json")) { "Missing fixture $name.json" }.readText()

    private fun search(name: String, category: SearchCategory) = InnerTubeParser.searchPage(fixture(name), category).items

    @Test fun allSearchMixesEveryKind() {
        val items = search("search_all", SearchCategory.All)
        assertEquals("Daft Punk", (items.first() as SearchItem.Artist).name)
        assertEquals(
            setOf(
                SearchItem.Song::class, SearchItem.Artist::class, SearchItem.Album::class, SearchItem.Playlist::class,
            ),
            items.map { it::class }.toSet(),
        )
        assertEquals(items.size, items.distinctBy { it.key }.size)
    }

    @Test fun albumsSearch() {
        val album = search("search_albums", SearchCategory.Albums).first() as SearchItem.Album
        assertTrue(album.id.startsWith("MPREb_"))
        assertEquals("Random Access Memories", album.title)
        assertEquals("Daft Punk", album.artistName)
        assertEquals("2013", album.year)
    }

    @Test fun artistsSearch() {
        val items = search("search_artists", SearchCategory.Artists)
        assertTrue(items.isNotEmpty() && items.all { it is SearchItem.Artist })
    }

    @Test fun playlistsSearchStripsThePrefix() {
        val playlist = search("search_playlists", SearchCategory.Playlists).first() as SearchItem.Playlist
        assertEquals("PLRTT1eLEoNHc", playlist.id)
        assertEquals("Daft Punk", playlist.title)
    }

    @Test fun artistPage() {
        val page = InnerTubeParser.artistPage(fixture("artist"), "UC-test")
        assertEquals("Daft Punk", page.artist.name)
        assertTrue(page.artist.subtitle!!.contains("auditeurs"))
        assertNotNull(page.artist.artworkUrl)
        assertEquals(3, page.topTracks.size)
        assertTrue(page.topTracks.all { it.title.isNotEmpty() && it.artistName.isNotEmpty() })
        assertTrue(page.allTracksId!!.startsWith("OLAK"))
        val albums = page.sections.first { it.title == "Albums" }
        assertTrue(albums.more!!.browseId.startsWith("MPAD"))
        assertTrue(albums.items.all { it is SearchItem.Album })
        val videos = page.sections.first { it.title == "Vidéos" }
        assertNull(videos.more)
        assertTrue(videos.items.all { it is SearchItem.Song })
    }

    @Test fun albumPage() {
        val page = InnerTubeParser.albumPage(fixture("album"), "MPREb_test")
        assertTrue(page.title.isNotEmpty() && page.author.isNotEmpty())
        assertEquals(4, page.year?.length)
        assertTrue(page.tracks.isNotEmpty())
        for (track in page.tracks) {
            assertTrue(track.artistName.isNotEmpty())
            assertEquals(page.title, track.albumTitle)
            assertNotNull(track.albumId)
            assertNotNull(track.artworkUrl)
            assertNotNull(track.durationSeconds)
        }
    }

    @Test fun unexpectedPagesAreRefused() {
        assertThrows(DecodingException::class.java) { InnerTubeParser.artistPage("{}", "x") }
        assertThrows(DecodingException::class.java) { InnerTubeParser.albumPage("{}", "x") }
        assertThrows(DecodingException::class.java) { InnerTubeParser.releases("{}") }
    }

    @Test fun eachTabKeepsItsPages() {
        val artist = ArtistRoute("a", "A")
        val album = AlbumRoute("b", "B")
        val navigator = Navigator(Tab.Search)
        navigator.open(artist)
        navigator.open(album)
        navigator.open(album)
        navigator.select(Tab.Library)
        assertNull(navigator.page)
        navigator.select(Tab.Search)
        assertEquals(album, navigator.page)
        navigator.back()
        assertEquals(artist, navigator.page)
        navigator.select(Tab.Search)
        assertNull(navigator.page)
    }
}
