package org.francestudent.melo.model

import java.io.Serializable

/** One item of a search result, a shelf or a grid. */
sealed interface SearchItem {
    /** Prefixed, so that an artist and a song can never collide in a list. */
    val key: String

    data class Song(val track: Track) : SearchItem {
        override val key get() = "track:${track.id}"
    }

    data class Artist(
        val id: String,
        val name: String,
        val artworkUrl: String? = null,
        val subtitle: String? = null,
    ) : SearchItem {
        override val key get() = "artist:$id"
    }

    data class Album(
        val id: String,
        val title: String,
        val artistName: String = "",
        val year: String? = null,
        val artworkUrl: String? = null,
    ) : SearchItem {
        override val key get() = "album:$id"
    }

    data class Playlist(
        val id: String,
        val title: String,
        val author: String? = null,
        val artworkUrl: String? = null,
    ) : SearchItem {
        override val key get() = "playlist:$id"
    }
}

/** Address of a page. Serializable, so that open pages survive when Android closes the app. */
sealed interface Route : Serializable

/** [id] is null when only the name is known. */
data class ArtistRoute(val id: String?, val name: String) : Route
data class AlbumRoute(val id: String, val title: String) : Route
data class PlaylistRoute(val id: String, val title: String) : Route

/** All the albums or all the singles of an artist. */
data class ReleasesRoute(val title: String, val browseId: String, val params: String?) : Route

/** Content of a page. */
sealed interface CatalogPage

data class ArtistPage(
    val artist: SearchItem.Artist,
    val about: String?,
    val topTracks: List<Track>,
    /** Playlist with all the popular songs, when there is one. */
    val allTracksId: String?,
    val sections: List<Section>,
) : CatalogPage {
    data class Section(val title: String, val items: List<SearchItem>, val more: ReleasesRoute?)
}

/** Album or playlist. */
data class CollectionPage(
    val title: String,
    val author: String,
    val authorId: String?,
    val year: String?,
    val artworkUrl: String?,
    val tracks: List<Track>,
) : CatalogPage

data class ReleasesPage(val items: List<SearchItem>) : CatalogPage
