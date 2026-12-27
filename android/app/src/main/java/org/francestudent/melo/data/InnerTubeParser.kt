package org.francestudent.melo.data

import kotlinx.serialization.json.JsonElement
import org.francestudent.melo.model.ArtistPage
import org.francestudent.melo.model.CollectionPage
import org.francestudent.melo.model.ReleasesPage
import org.francestudent.melo.model.ReleasesRoute
import org.francestudent.melo.model.SearchItem
import org.francestudent.melo.model.Track

data class SearchPage(val items: List<SearchItem>, val continuation: String?) {
    val tracks: List<Track> get() = items.filterIsInstance<SearchItem.Song>().map { it.track }
}

/** [title] is null on continuation pages. */
data class PlaylistPage(
    val title: String?,
    val tracks: List<Track>,
    val continuation: String?,
    val author: String = "",
    val artworkUrl: String? = null,
)

/**
* Converts InnerTube JSON into models. Port of the iOS `InnerTubeParser`.
 * Pure functions, tested with the same captured responses as the iOS app.
 */
object InnerTubeParser {
    private const val ARTIST = "MUSIC_PAGE_TYPE_ARTIST"
    private const val ALBUM = "MUSIC_PAGE_TYPE_ALBUM"
    private const val PLAYLIST = "MUSIC_PAGE_TYPE_PLAYLIST"
    private const val CHANNEL = "MUSIC_PAGE_TYPE_USER_CHANNEL"
    private const val PODCAST = "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE"

    private val typeLabels = setOf(
        "titre", "song", "vidéo", "video", "album", "single", "ep", "artiste", "artist",
        "playlist", "épisode", "episode", "profil", "profile", "podcast", "station",
    )
    private val statisticKeywords = listOf(
        "vues", "views", "lectures", "plays", "auditeurs", "listeners", "abonnés", "subscribers",
    )
    private val thumbnailSize = Regex("""=w\d+-h\d+""")

    private data class Run(val text: String, val browseId: String?, val pageType: String?)

    /** Runs between two " • " separators. */
    private class RunGroup(val runs: List<Run>) {
        val text = runs.joinToString("") { it.text }.trim()
        val looksLikeStatistic get() = statisticKeywords.any { it in text.lowercase() }
        fun has(type: String) = runs.any { it.pageType == type }
        fun browseId(type: String) = runs.firstOrNull { it.pageType == type }?.browseId
    }

    fun suggestions(json: String): List<String> = parseJson(json).findAll("searchSuggestionRenderer")
        .map { renderer -> runs(renderer["suggestion"]).joinToString("") { it.text } }
        .filter { it.isNotEmpty() }
        .distinct()
        .toList()

    /** Tracks of a radio queue (`next`), the seed first; rows without a video id are skipped. */
    fun radio(json: String): List<Track> {
        val rows = parseJson(json).findAll("playlistPanelVideoRenderer").toList()
        if (rows.isEmpty()) throw DecodingException("No radio queue")
        return rows.mapNotNull(::radioTrack).distinctBy { it.id }
    }

    private fun radioTrack(row: JsonElement): Track? {
        val id = row["videoId"].string ?: return null
        val title = runs(row["title"]).joinToString("") { it.text }
        if (title.isEmpty()) return null
        // "Artist • 62 M de vues • 514 k J'aime" or "Artist • Album • 2013".
        val byline = groups(runs(row["longBylineText"]))
        val artist = byline.firstOrNull()
        val album = byline.drop(1).firstOrNull { it.has(ALBUM) }
        return Track(
            id = id,
            title = title,
            artistName = artist?.text.orEmpty(),
            artistId = artist?.browseId(ARTIST),
            albumTitle = album?.text,
            albumId = album?.browseId(ALBUM),
            durationSeconds = parseDuration(runs(row["lengthText"]).joinToString("") { it.text }),
            artworkUrl = artworkUrl(row),
        )
    }

    fun searchPage(json: String, category: SearchCategory = SearchCategory.All): SearchPage {
        val root = parseJson(json)
        if (root["contents"] == null && root["continuationContents"] == null) {
            throw DecodingException("No search contents")
        }
        // "Top result" card of the "all" tab, usually the artist.
        val top = root.findAll("musicCardShelfRenderer").mapNotNull(::topResult)
        val rows = root.findAll("musicResponsiveListItemRenderer").mapNotNull(::item)
        val items = (top + rows).distinctBy { it.key }.filter(category::accepts).toList()
        val continuation = root.findAll("nextContinuationData").firstOrNull()["continuation"].string
        return SearchPage(items, continuation)
    }

    /** First page of a playlist, or a continuation page. */
    fun playlistPage(json: String): PlaylistPage {
        val root = parseJson(json)
        val header = root.findAll("musicResponsiveHeaderRenderer").firstOrNull()
        val title = header?.let { runs(it["title"]).joinToString("") { run -> run.text } }
        val tracks = root.findAll("musicResponsiveListItemRenderer").mapNotNull(::track).toList()
        val continuation = root.findAll("continuationCommand").firstOrNull()["token"].string
            ?: root.findAll("nextContinuationData").firstOrNull()["continuation"].string
        return PlaylistPage(title, tracks, continuation, text(header["straplineTextOne"]), artworkUrl(header["thumbnail"]))
    }

    fun albumPage(json: String, id: String): CollectionPage {
        val root = parseJson(json)
        val header = root.findAll("musicResponsiveHeaderRenderer").firstOrNull() ?: throw DecodingException("No album")
        val title = text(header["title"])
        val artists = runs(header["straplineTextOne"])
        val artistName = artists.joinToString("") { it.text }
        val artistId = artists.firstOrNull { it.pageType == ARTIST }?.browseId
        val artwork = artworkUrl(header["thumbnail"])
        val tracks = root.findAll("musicResponsiveListItemRenderer").mapNotNull(::track).map {
            it.completedWith(artistName, artistId).copy(
                albumTitle = it.albumTitle ?: title,
                albumId = it.albumId ?: id,
                artworkUrl = it.artworkUrl ?: artwork,
            )
        }.toList()
        return CollectionPage(title, artistName, artistId, year(groups(runs(header["subtitle"]))), artwork, tracks)
    }

    fun artistPage(json: String, id: String): ArtistPage {
        val root = parseJson(json)
        val header = root["header"]["musicImmersiveHeaderRenderer"] ?: root["header"]["musicVisualHeaderRenderer"]
        val name = text(header["title"])
        if (name.isEmpty()) throw DecodingException("No artist")

        val shelf = root.findAll("musicShelfRenderer").firstOrNull()
        val topTracks = shelf["contents"].items
            .mapNotNull { row -> row["musicResponsiveListItemRenderer"]?.let(::track) }
            .map { it.completedWith(name, id) }
        val sections = root.findAll("musicCarouselShelfRenderer").mapNotNull { carousel ->
            val heading = carousel["header"]["musicCarouselShelfBasicHeaderRenderer"]["title"]
            val title = text(heading)
            val items = carousel["contents"].items
                .mapNotNull { card -> card["musicTwoRowItemRenderer"]?.let { card(it, name, id) } }
                .distinctBy { it.key }
            // Only the discography pages ("MPAD…") are plain grids of releases.
            val browse = firstRunBrowse(heading)
            val more = browse["browseId"].string?.takeIf { it.startsWith("MPAD") }
                ?.let { ReleasesRoute(title, it, browse["params"].string) }
            ArtistPage.Section(title, items, more).takeIf { title.isNotEmpty() && items.isNotEmpty() }
        }.toList()
        return ArtistPage(
            artist = SearchItem.Artist(
                id, name, artworkUrl(header["thumbnail"]), text(header["monthlyListenerCount"]).ifEmpty { null },
            ),
            about = text(header["description"]).ifEmpty { null },
            topTracks = topTracks,
            allTracksId = firstRunBrowse(shelf["title"])["browseId"].string?.removePrefix("VL"),
            sections = sections,
        )
    }

    /** Grid of all the albums or singles of an artist. */
    fun releases(json: String): ReleasesPage {
        val root = parseJson(json)
        if (root["contents"] == null) throw DecodingException("No releases")
        val cards = root.findAll("musicTwoRowItemRenderer").mapNotNull { card(it, "", null) }
        return ReleasesPage(cards.distinctBy { it.key }.toList())
    }

    /** Row of a search result. */
    private fun item(renderer: JsonElement): SearchItem? {
        val browse = renderer["navigationEndpoint"]["browseEndpoint"]
        if (browse["browseId"].string == null) return track(renderer)?.let(SearchItem::Song)
        val columns = renderer["flexColumns"].items.map { it["musicResponsiveListItemFlexColumnRenderer"]["text"] }
        return page(browse, text(columns.firstOrNull()), columns.getOrNull(1), renderer["thumbnail"])
    }

    /** Card of a shelf or grid: album, playlist, artist or video. */
    private fun card(renderer: JsonElement, artistName: String, artistId: String?): SearchItem? {
        val title = text(renderer["title"])
        val thumbnail = renderer["thumbnailRenderer"]
        val endpoint = renderer["navigationEndpoint"]
        val videoId = endpoint["watchEndpoint"]["videoId"].string
            ?: return page(endpoint["browseEndpoint"], title, renderer["subtitle"], thumbnail, artistName)
        if (title.isEmpty()) return null
        val artist = groups(runs(renderer["subtitle"])).firstOrNull { it.has(ARTIST) }
        return SearchItem.Song(
            Track(
                id = videoId,
                title = title,
                artistName = artist?.text ?: artistName,
                artistId = artist?.browseId(ARTIST) ?: artistId,
                artworkUrl = artworkUrl(thumbnail),
            ),
        )
    }

    private fun topResult(card: JsonElement): SearchItem? {
        val browse = firstRunBrowse(card["title"])
        if (pageType(browse) != ARTIST) return null
        return page(browse, text(card["title"]), card["subtitle"], card["thumbnail"])
    }

    /** Null for podcasts, user profiles… */
    private fun page(
        browse: JsonElement?,
        title: String,
        subtitle: JsonElement?,
        thumbnail: JsonElement?,
        artistName: String = "",
    ): SearchItem? {
        val id = browse["browseId"].string
        if (id == null || title.isEmpty()) return null
        val all = groups(runs(subtitle))
        val details = if (all.firstOrNull()?.text?.lowercase() in typeLabels) all.drop(1) else all
        val artwork = artworkUrl(thumbnail)
        return when (pageType(browse)) {
            ARTIST -> SearchItem.Artist(id, title, artwork, details.joinToString(" • ") { it.text }.ifEmpty { null })
            ALBUM -> {
                val artist = details.firstOrNull { it.has(ARTIST) }?.text
                    ?: artistName.ifEmpty { details.firstOrNull { !isYear(it.text) }?.text.orEmpty() }
                SearchItem.Album(id, title, artist, year(details), artwork)
            }
            PLAYLIST -> SearchItem.Playlist(id.removePrefix("VL"), title, details.firstOrNull()?.text, artwork)
            else -> null
        }
    }

    private fun Track.completedWith(artist: String, id: String?) =
        copy(artistName = artistName.ifEmpty { artist }, artistId = artistId ?: id)

    private fun text(node: JsonElement?) = runs(node).joinToString("") { it.text }

    private fun firstRunBrowse(node: JsonElement?) =
        node["runs"].items.firstOrNull()["navigationEndpoint"]["browseEndpoint"]

    private fun pageType(browse: JsonElement?) =
        browse["browseEndpointContextSupportedConfigs"]["browseEndpointContextMusicConfig"]["pageType"].string

    private fun isYear(text: String) = text.length == 4 && text.toIntOrNull() != null

    private fun year(groups: List<RunGroup>) = groups.firstOrNull { isYear(it.text) }?.text

    private fun track(renderer: JsonElement): Track? {
        val columns = renderer["flexColumns"].items.map {
            runs(it["musicResponsiveListItemFlexColumnRenderer"]["text"])
        }
        val title = columns.firstOrNull()?.joinToString("") { it.text }.orEmpty()
        if (title.isEmpty()) return null
        // Rows opening a page are artists, albums or playlists.
        if (renderer["navigationEndpoint"]["browseEndpoint"]["browseId"].string != null) return null
        val id = renderer["playlistItemData"]["videoId"].string ?: return null

        val allGroups = groups(columns.getOrNull(1).orEmpty())
        if (allGroups.any { it.has(PODCAST) }) return null
        val subtitle = if (allGroups.firstOrNull()?.text?.lowercase() in typeLabels) allGroups.drop(1) else allGroups

        val album = columns.drop(1).flatMap(::groups).firstOrNull { it.has(ALBUM) }
        val artist = subtitle.firstOrNull { it.has(ARTIST) || it.has(CHANNEL) }
            ?: subtitle.firstOrNull { parseDuration(it.text) == null && !it.looksLikeStatistic }

        return Track(
            id = id,
            title = title,
            artistName = artist?.text.orEmpty(),
            artistId = artist?.browseId(ARTIST),
            albumTitle = album?.text,
            albumId = album?.browseId(ALBUM),
            durationSeconds = subtitle.lastOrNull()?.let { parseDuration(it.text) } ?: fixedDuration(renderer),
            artworkUrl = artworkUrl(renderer["thumbnail"]),
            isExplicit = renderer["badges"].findAll("iconType").any { it.string == "MUSIC_EXPLICIT_BADGE" },
        )
    }

    /** Playlist pages show the duration in its own column. */
    private fun fixedDuration(renderer: JsonElement): Int? = renderer["fixedColumns"].items.firstNotNullOfOrNull {
        val text = runs(it["musicResponsiveListItemFixedColumnRenderer"]["text"]).joinToString("") { run -> run.text }
        parseDuration(text)
    }

    private fun runs(text: JsonElement?): List<Run> = text["runs"].items.mapNotNull { run ->
        val value = run["text"].string ?: return@mapNotNull null
        val browse = run["navigationEndpoint"]["browseEndpoint"]
        val pageType = browse["browseEndpointContextSupportedConfigs"]["browseEndpointContextMusicConfig"]["pageType"]
        Run(value, browse["browseId"].string, pageType.string)
    }

    private fun groups(runs: List<Run>): List<RunGroup> {
        val groups = mutableListOf<List<Run>>()
        var current = mutableListOf<Run>()
        for (run in runs) {
            if (run.text.trim() == "•") {
                groups += current
                current = mutableListOf()
            } else {
                current += run
            }
        }
        groups += current
        return groups.map(::RunGroup).filter { it.text.isNotEmpty() }
    }

    /** "5:38" → 338, "1:02:05" → 3725. */
    fun parseDuration(text: String): Int? {
        val parts = text.trim().split(":")
        if (parts.size !in 2..3) return null
        val numbers = parts.map { it.toIntOrNull() ?: return null }
        return numbers.fold(0) { total, number -> total * 60 + number }
    }

    /** Biggest thumbnail, upscaled to 544 px for Google user-content URLs. */
    private fun artworkUrl(container: JsonElement?): String? =
        container.findAll("thumbnails").firstOrNull().items.lastOrNull()["url"].string
            ?.replace(thumbnailSize, "=w544-h544")
}
