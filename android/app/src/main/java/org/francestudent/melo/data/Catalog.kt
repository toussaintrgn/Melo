package org.francestudent.melo.data

import android.util.LruCache
import org.francestudent.melo.model.AlbumRoute
import org.francestudent.melo.model.ArtistPage
import org.francestudent.melo.model.ArtistRoute
import org.francestudent.melo.model.CatalogPage
import org.francestudent.melo.model.PlaylistRoute
import org.francestudent.melo.model.ReleasesRoute
import org.francestudent.melo.model.Route
import org.francestudent.melo.model.SearchItem

/** Artist, album and playlist pages. The last ones stay in memory, so going back is immediate. */
class Catalog(private val client: InnerTubeClient) {
    private val cache = LruCache<Route, CatalogPage>(30)

    fun cached(route: Route): CatalogPage? = cache.get(route)

    suspend fun load(route: Route): CatalogPage {
        val page = when (route) {
            is ArtistRoute -> artist(route)
            is AlbumRoute -> client.album(route.id)
            is PlaylistRoute -> playlist(route)
            is ReleasesRoute -> client.releases(route)
        }
        cache.put(route, page)
        return page
    }

    /** Private and deleted playlists are reported like any other failure. */
    private suspend fun playlist(route: PlaylistRoute) = try {
        client.collection(route.id)
    } catch (_: PlaylistNotFoundException) {
        throw DecodingException("Unknown playlist")
    }

    private suspend fun artist(route: ArtistRoute): ArtistPage {
        val id = route.id ?: client.search(route.name, SearchCategory.Artists).items
            .filterIsInstance<SearchItem.Artist>()
            .firstOrNull { it.name.equals(route.name, ignoreCase = true) }?.id
            ?: throw DecodingException("Unknown artist")
        return client.artist(id)
    }
}
