package org.francestudent.melo.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.francestudent.melo.R
import org.francestudent.melo.graph
import org.francestudent.melo.model.AlbumRoute
import org.francestudent.melo.model.ArtistPage
import org.francestudent.melo.model.ArtistRoute
import org.francestudent.melo.model.CollectionPage
import org.francestudent.melo.model.PlaylistRoute
import org.francestudent.melo.model.ReleasesPage
import org.francestudent.melo.model.ReleasesRoute
import org.francestudent.melo.model.Route
import org.francestudent.melo.model.SearchItem
import org.francestudent.melo.model.Track
import org.francestudent.melo.model.formatDuration
import org.francestudent.melo.playback.PlayerState
import org.francestudent.melo.playback.PlayerViewModel
import java.io.IOException

private val Route.title
get() = when (this) {
    is ArtistRoute -> name
    is AlbumRoute -> title
    is PlaylistRoute -> title
    is ReleasesRoute -> title
}

/** Artist, album, playlist or list of releases. */
@Composable
fun CatalogScreen(
    route: Route,
    player: PlayerViewModel,
    library: LibraryViewModel,
    playing: PlayerState,
    onBack: () -> Unit,
) {
    val catalog = LocalContext.current.graph.catalog
    var page by remember(route) { mutableStateOf(catalog.cached(route)) }
    var hasFailed by remember(route) { mutableStateOf(false) }
    var attempt by remember(route) { mutableIntStateOf(0) }
    LaunchedEffect(route, attempt) {
        if (page != null) return@LaunchedEffect
        hasFailed = false
        try {
            page = catalog.load(route)
        } catch (_: IOException) {
            hasFailed = true
        }
    }
    when (val current = page) {
        is ArtistPage -> ArtistContent(current, player, library, playing, onBack)
        is CollectionPage -> CollectionContent(current, player, library, playing, isAlbum = route is AlbumRoute, onBack = onBack)
        is ReleasesPage -> Releases(route.title, current, player, onBack)
        null -> Column(Modifier.fillMaxSize()) {
            BackBar(onBack, route.title)
            Message {
                if (hasFailed) {
                    MessageText(R.string.page_failed)
                    MeloButton(R.string.retry) { attempt++ }
                } else {
                    CircularProgressIndicator(color = Palette.accent)
                }
            }
        }
    }
}

@Composable
fun ArtistContent(
    page: ArtistPage,
    player: PlayerViewModel,
    library: LibraryViewModel,
    playing: PlayerState,
    onBack: () -> Unit,
) {
    val openPage = LocalOpenPage.current
    val downloaded = library.downloadedIds()
    val graph = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    val followedIds by graph.followed.followedIds.collectAsStateWithLifecycle()
    val artist = page.artist
    val isFollowing = artist.id in followedIds
    val popular = stringResource(R.string.popular)
    Box {
        CoverTint(artist.artworkUrl)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBarSpace.current + 24.dp)) {
            item {
                BackBar(onBack)
                Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), Alignment.Center) {
                    MonumentCover(artist.name, listOfNotNull(artist.artworkUrl))
                }
                Text(artist.name.uppercase(), Modifier.padding(horizontal = 16.dp), style = Type.title, maxLines = 3)
                artist.subtitle?.let {
                    Text(
                        it,
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        Palette.textSecondary,
                        style = Type.body(13.sp),
                    )
                }
                // Followed artists are checked for new releases on the home page.
                Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    MeloButton(
                        if (isFollowing) R.string.following else R.string.follow,
                        icon = if (isFollowing) R.drawable.ic_bell_filled else R.drawable.ic_bell,
                        primary = !isFollowing,
                    ) {
                        val wasFollowing = isFollowing
                        graph.followed.toggle(page)
                        if (!wasFollowing) {
                            scope.launch(Dispatchers.IO) {
                                runCatching { graph.followed.refresh(graph.innerTube, force = true) }
                            }
                        }
                    }
                }
                if (page.topTracks.isNotEmpty()) {
                    PlayButtons(page.topTracks, player)
                    val all = page.allTracksId?.let { id ->
                        R.string.see_all to { openPage?.invoke(PlaylistRoute(id, popular)) ?: Unit }
                    }
                    SectionHeader(popular, Modifier.padding(top = 12.dp, bottom = 8.dp), all)
                }
            }
            itemsIndexed(page.topTracks) { index, track ->
                TrackRow(
                    track,
                    track.id == playing.track?.id,
                    onClick = { player.play(page.topTracks, index) },
                    isPlaying = playing.isPlaying,
                    isDownloaded = track.id in downloaded,
                ) { TrackMenu(track, player, library) }
            }
            items(page.sections) { section ->
                Box(Modifier.padding(top = 28.dp)) {
                    val all = section.more?.let { more -> R.string.see_all to { openPage?.invoke(more) ?: Unit } }
                    Shelf(section.title, all) {
                        for (item in section.items) ItemCard(item, player)
                    }
                }
            }
            page.about?.let { about -> item { About(about) } }
        }
    }
}

@Composable
private fun About(text: String) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.padding(horizontal = 16.dp).padding(top = 28.dp).fillMaxWidth().panel().padding(16.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.about).uppercase(), style = Type.title3)
        Text(
            text,
            color = Palette.textSecondary,
            style = Type.body(15.sp),
            maxLines = if (isExpanded) Int.MAX_VALUE else 5,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            stringResource(if (isExpanded) R.string.read_less else R.string.read_more),
            Modifier.pressable { isExpanded = !isExpanded },
            Palette.accent,
            style = Type.label(15.sp, FontWeight.SemiBold),
        )
    }
}

@Composable
fun CollectionContent(
    page: CollectionPage,
    player: PlayerViewModel,
    library: LibraryViewModel,
    playing: PlayerState,
    isAlbum: Boolean = false,
    onBack: () -> Unit,
) {
    val openPage = LocalOpenPage.current
    val downloaded = library.downloadedIds()
    Box {
        CoverTint(page.artworkUrl)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBarSpace.current)) {
            item {
                BackBar(onBack)
                PlaylistHeader(
                    page.title,
                    listOfNotNull(page.artworkUrl),
                    page.tracks,
                    player,
                    library,
                    playing,
                    subtitle = {
                        val text = listOfNotNull(page.author.ifEmpty { null }, page.year).joinToString(" · ")
                        val id = page.authorId
                        if (text.isNotEmpty()) {
                            Text(
                                text,
                                if (id == null) {
                                    Modifier
                                } else {
                                    Modifier.pressable {
                                        openPage?.invoke(ArtistRoute(id, HomeContent.mainArtist(page.author)))
                                    }
                                },
                                if (id == null) Palette.textSecondary else Palette.accent,
                                style = Type.label(15.sp, FontWeight.SemiBold),
                            )
                        }
                    },
                    actions = { CollectionMenu(page, player, library) },
                )
            }
            // The same song can be in a playlist several times: no key.
            itemsIndexed(page.tracks) { index, track ->
                val isCurrent = track.id == playing.track?.id
                val isDownloaded = track.id in downloaded
                val onClick = { player.play(page.tracks, index) }
                if (isAlbum) {
                    AlbumTrackRow(index + 1, track, isCurrent, isDownloaded, onClick) {
                        TrackMenu(track, player, library)
                    }
                } else {
                    TrackRow(
                        track,
                        isCurrent,
                        onClick = onClick,
                        isPlaying = playing.isPlaying,
                        isDownloaded = isDownloaded,
                    ) { TrackMenu(track, player, library) }
                }
            }
        }
    }
}


/** Album row: track number instead of the cover, like iOS `TrackRow(showsArtwork: false, index:)`. */
@Composable
private fun AlbumTrackRow(
    index: Int,
    track: Track,
    isCurrent: Boolean,
    isDownloaded: Boolean,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Text(
            index.toString(),
            Modifier.width(28.dp),
            color = if (isCurrent) Palette.accent else Palette.textSecondary,
            style = Type.label(15.sp, FontWeight.SemiBold),
        )
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(
                track.title,
                color = if (isCurrent) Palette.accent else Palette.text,
                style = Type.body(weight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isDownloaded) {
                    Icon(
                        painterResource(R.drawable.ic_downloaded),
                        stringResource(R.string.downloaded),
                        Modifier.size(13.dp),
                        Palette.accent,
                    )
                }
                val duration = track.durationSeconds?.let { formatDuration(it.toLong()) }
                Text(
                    listOfNotNull(track.artistName.ifEmpty { null }, duration).joinToString(" · "),
                    color = Palette.textSecondary,
                    style = Type.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
    }
}

@Composable
private fun CollectionMenu(page: CollectionPage, player: PlayerViewModel, library: LibraryViewModel) {
    var isOpen by remember { mutableStateOf(false) }
    var picksPlaylist by remember { mutableStateOf(false) }
    Box {
        ActionIcon(
            R.drawable.ic_more,
            R.string.more,
            tint = Palette.textSecondary,
            enabled = page.tracks.isNotEmpty(),
        ) { isOpen = true }
        DropdownMenu(
            expanded = isOpen,
            onDismissRequest = { isOpen = false },
            shape = RoundedCornerShape(14.dp),
            containerColor = Palette.elevated,
        ) {
            val actions = listOf(
                MenuAction(R.string.add_to_queue) { player.addToQueue(page.tracks) },
                MenuAction(R.string.add_to_playlist) { picksPlaylist = true },
            )
            for (action in actions) {
                DropdownMenuItem(
                    text = { Text(stringResource(action.label), style = Type.body()) },
                    onClick = {
                        isOpen = false
                        action.run()
                    },
                )
            }
        }
    }
    if (picksPlaylist) PlaylistPicker(page.tracks, library, page.title, onClose = { picksPlaylist = false })
}

@Composable
private fun Releases(title: String, page: ReleasesPage, player: PlayerViewModel, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        BackBar(onBack, title)
        LazyVerticalGrid(
            GridCells.Adaptive(148.dp),
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, LocalBarSpace.current + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            items(page.items, key = { it.key }) { ItemCard(it, player) }
        }
    }
}

/** Card that opens a page, or plays the video. */
@Composable
private fun ItemCard(item: SearchItem, player: PlayerViewModel) {
    val openPage = LocalOpenPage.current
    when (item) {
        is SearchItem.Song -> ArtworkCard(
            item.track.title,
            item.track.artistName,
            onClick = { player.play(listOf(item.track), 0) },
        ) { Artwork(item.track.artworkUrl, it) }
        is SearchItem.Artist -> ArtworkCard(
            item.name,
            item.subtitle.orEmpty(),
            isRound = true,
            onClick = { openPage?.invoke(ArtistRoute(item.id, item.name)) },
        ) { Artwork(item.artworkUrl, it) }
        is SearchItem.Album -> ArtworkCard(
            item.title,
            item.year ?: item.artistName,
            onClick = { openPage?.invoke(AlbumRoute(item.id, item.title)) },
        ) { Artwork(item.artworkUrl, it) }
        is SearchItem.Playlist -> ArtworkCard(
            item.title,
            item.author.orEmpty(),
            onClick = { openPage?.invoke(PlaylistRoute(item.id, item.title)) },
        ) { Artwork(item.artworkUrl, it) }
    }
}

/** Search result that opens a page. Songs have their own row. */
@Composable
fun PageRow(item: SearchItem, onOpen: (Route) -> Unit) {
    when (item) {
        is SearchItem.Song -> Unit
        is SearchItem.Artist -> CollectionRow(
            item.name,
            details(R.string.artist, item.subtitle),
            onClick = { onOpen(ArtistRoute(item.id, item.name)) },
        ) { Artwork(item.artworkUrl, 52.dp, Modifier.clip(CircleShape)) }
        is SearchItem.Album -> CollectionRow(
            item.title,
            details(R.string.album, item.artistName, item.year),
            onClick = { onOpen(AlbumRoute(item.id, item.title)) },
        ) { Artwork(item.artworkUrl, 52.dp) }
        is SearchItem.Playlist -> CollectionRow(
            item.title,
            details(R.string.playlist, item.author),
            onClick = { onOpen(PlaylistRoute(item.id, item.title)) },
        ) { Artwork(item.artworkUrl, 52.dp) }
    }
}

@Composable
private fun details(kind: Int, vararg parts: String?): String =
    (listOf(stringResource(kind)) + parts.filterNot { it.isNullOrEmpty() }).joinToString(" · ")
