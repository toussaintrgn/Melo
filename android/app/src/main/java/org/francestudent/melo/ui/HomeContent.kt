package org.francestudent.melo.ui

import org.francestudent.melo.data.PlaylistSummary
import org.francestudent.melo.model.Track

sealed interface Shortcut {
    data object Favorites : Shortcut
    data class OfPlaylist(val playlist: PlaylistSummary) : Shortcut
    data class OfTrack(val track: Track) : Shortcut
}

data class TopArtist(val name: String, val artworkUrl: String?, val id: String? = null)

/** What the home page shows, with the same rules as `HomeViewModel` on iOS. [plays] starts with the last one. */
class HomeContent(plays: List<Track>, favorites: List<Track>, playlists: List<PlaylistSummary>) {
    val isEmpty = plays.isEmpty() && favorites.isEmpty() && playlists.isEmpty()

    /** Distinct songs, most recent first. */
    val recent: List<Track> = plays.distinctBy { it.id }.take(12)

    /** Songs played several times, most played first. */
    val top: List<Track> = plays.groupBy { it.id }.values
        .filter { it.size > 1 }
        .sortedByDescending { it.size }
        .take(8)
        .map { it.first() }

    val artists: List<TopArtist> = (plays + favorites)
        .groupBy { mainArtist(it.artistName) }
        .filterKeys { it.isNotEmpty() }
        .entries
        .sortedWith(compareByDescending<Map.Entry<String, List<Track>>> { it.value.size }.thenBy { it.key })
        .take(10)
        .map { (name, tracks) -> TopArtist(name, tracks.firstNotNullOfOrNull { it.artworkUrl }, tracks.firstNotNullOfOrNull { it.artistId }) }

    val shortcuts: List<Shortcut> = buildList {
        if (favorites.isNotEmpty()) add(Shortcut.Favorites)
        playlists.take(3).mapTo(this) { Shortcut.OfPlaylist(it) }
        // The last song already has its own card.
        recent.drop(1).take(MAX_SHORTCUTS - size).mapTo(this) { Shortcut.OfTrack(it) }
        if (size > 1 && size % 2 == 1) removeAt(lastIndex)
    }

    companion object {
        private const val MAX_SHORTCUTS = 6
        private val separators = listOf(",", " & ", " et ", " feat. ", " feat ", " ft. ", " x ", " • ")

        /** First artist of a credit such as "A feat. B". */
        fun mainArtist(name: String): String =
            separators.fold(name) { rest, separator ->
                val index = rest.indexOf(separator, ignoreCase = true)
                if (index < 0) rest else rest.take(index)
            }.trim()
    }
}
