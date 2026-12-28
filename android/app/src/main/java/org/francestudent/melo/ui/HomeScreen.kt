package org.francestudent.melo.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.francestudent.melo.R
import org.francestudent.melo.data.PlaylistSummary
import org.francestudent.melo.data.Recommender
import org.francestudent.melo.graph
import org.francestudent.melo.model.AlbumRoute
import org.francestudent.melo.model.ArtistRoute
import org.francestudent.melo.model.SearchItem
import org.francestudent.melo.model.Track
import org.francestudent.melo.playback.PlayerState
import org.francestudent.melo.playback.PlayerViewModel
import java.time.LocalTime

/** Home page, built from what the user listens to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    library: LibraryViewModel,
    player: PlayerViewModel,
    playing: PlayerState,
    onSearch: (String) -> Unit,
    onLibrary: () -> Unit,
    home: HomeViewModel = viewModel(),
) {
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    page?.let { return LibraryPage(it, library, player, playing, onBack = { page = null }) }

    val openPage = LocalOpenPage.current
    val graph = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    val history by library.history.collectAsStateWithLifecycle()
    val favorites by library.favorites.collectAsStateWithLifecycle()
    val playlists by library.playlists.collectAsStateWithLifecycle()
    val ui by home.state.collectAsStateWithLifecycle()
    val releases by graph.followed.releases.collectAsStateWithLifecycle()
    val blockedTracks by graph.blocklist.trackIDs.collectAsStateWithLifecycle()
    val blockedArtists by graph.blocklist.artists.collectAsStateWithLifecycle()
    var isRefreshing by remember { mutableStateOf(false) }
    val content = remember(history, favorites, playlists) {
        HomeContent(history.map { it.track }, favorites, playlists)
    }
    val trigger = "${history.size}:${favorites.size}:${playlists.size}"

    LaunchedEffect(trigger) {
        home.loadRecommendations(trigger = trigger)
        home.loadDiscoveries()
    }
    LaunchedEffect(Unit) { home.refreshFollowed() }

    val forYou = remember(ui.forYou, blockedTracks, blockedArtists) {
        ui.forYou.filter { graph.blocklist.allows(it.track) && graph.blocklist.allowsArtist(Recommender.mainArtist(it.track.artistName)) }
    }
    val mixes = remember(ui.mixes, blockedTracks, blockedArtists) {
        ui.mixes.mapNotNull { mix ->
            if (!graph.blocklist.allowsArtist(mix.artist)) return@mapNotNull null
            val tracks = mix.tracks.filter { graph.blocklist.allows(it) }
            if (tracks.size >= 2) mix.copy(tracks = tracks) else null
        }
    }
    val newArtists = remember(ui.newArtists, blockedTracks, blockedArtists) {
        ui.newArtists.filter { graph.blocklist.allows(it) && graph.blocklist.allowsArtist(Recommender.mainArtist(it.artistName)) }
    }
    val discoveries = remember(ui.discoveries, blockedTracks, blockedArtists) {
        ui.discoveries.filter { graph.blocklist.allowsArtist(it.artist) }.map { discovery ->
            Discovery(discovery.artist, discovery.tracks.filter { graph.blocklist.allows(it) })
        }.filter { it.tracks.size >= 3 }
    }

    val refresh: () -> Unit = {
        isRefreshing = true
        scope.launch {
            home.loadRecommendations(force = true, trigger = trigger)
            home.loadDiscoveries(force = true)
            home.refreshFollowed(force = true)
            delay(900)
            isRefreshing = false
        }
    }

    if (content.isEmpty) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalBarSpace.current + 24.dp),
            Arrangement.spacedBy(28.dp),
        ) {
            Text(themedHeading(stringResource(greeting())), Modifier.padding(start = 16.dp, top = 12.dp), style = Type.largeTitle)
            Welcome(onSearch = { onSearch("") }, onImport = { page = IMPORT })
        }
        return
    }

    PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = refresh, Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = LocalBarSpace.current + 24.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            item(key = "greeting") {
                Text(themedHeading(stringResource(greeting())), Modifier.padding(start = 16.dp, top = 12.dp), style = Type.largeTitle)
            }
            item(key = "resume") {
                content.recent.firstOrNull()?.let { ResumeCard(it, content.recent, player, playing) }
            }
            if (content.shortcuts.isNotEmpty()) item(key = "shortcuts") {
                Shortcuts(content, player, playing) { page = it }
            }
            if (releases.isNotEmpty()) item(key = "releases") {
                val albums = releases.map { it.album }.distinctBy { it.id }
                Shelf(stringResource(R.string.new_releases)) {
                    for (album in albums.take(12)) {
                        ArtworkCard(album.title, album.artistName, onClick = { openPage?.invoke(AlbumRoute(album.id, album.title)) }) {
                            Artwork(album.artworkUrl, it)
                        }
                    }
                }
            }
            item(key = "for_you") {
                ForYouShelf(
                    forYou = forYou,
                    tracks = forYou.map { it.track },
                    isLoading = ui.isLoadingRecommendations,
                    failed = ui.recommendationsFailed,
                    player = player,
                    onRetry = { home.loadRecommendations(force = true, trigger = trigger) },
                    onBlockTrack = { graph.blocklist.block(it) },
                    onBlockArtist = { graph.blocklist.blockArtist(it) },
                )
            }
            item(key = "recent") { GiantList(content.recent, player, playing) }
            if (content.artists.isNotEmpty()) item(key = "artists") {
                Shelf(stringResource(R.string.your_artists)) {
                    for (artist in content.artists) {
                        // Long press: fresh mix of the artist's songs, like on iOS.
                        PickCard(
                            title = artist.name,
                            subtitle = stringResource(R.string.artist),
                            isRound = true,
                            onClick = { openPage?.invoke(ArtistRoute(artist.id, artist.name)) },
                            blocks = listOf(
                                R.string.launch_mix to {
                                    home.playMix(artist.name) { tracks -> if (tracks.isNotEmpty()) player.shuffle(tracks) }
                                },
                            ),
                        ) { size -> Artwork(artist.artworkUrl, size) }
                    }
                }
            }
            if (content.top.isNotEmpty()) item(key = "top") {
                Shelf(stringResource(R.string.your_top)) {
                    content.top.forEachIndexed { index, track ->
                        ArtworkCard(track.title, track.artistName, onClick = { player.play(content.top, index) }) {
                            Artwork(track.artworkUrl, it)
                        }
                    }
                }
            }
            if (mixes.isNotEmpty()) item(key = "mixes") {
                Shelf(stringResource(R.string.your_mixes)) {
                    for (mix in mixes) {
                        val title = stringResource(R.string.mix_title, mix.artist)
                        ArtworkCard(title, mix.subtitle, onClick = { player.shuffle(mix.tracks) }) {
                            Mosaic(mix.artworkUrls, it)
                        }
                    }
                }
            }
            if (newArtists.isNotEmpty()) item(key = "discover_artists") {
                Shelf(stringResource(R.string.artists_to_discover)) {
                    newArtists.forEach { track ->
                        val artistName = HomeContent.mainArtist(track.artistName)
                        if (artistName.isNotEmpty()) {
                            PickCard(
                                title = artistName,
                                subtitle = stringResource(R.string.artist),
                                isRound = true,
                                onClick = { openPage?.invoke(ArtistRoute(track.artistId, artistName)) },
                                blocks = listOf(
                                    R.string.do_not_recommend_artist to { graph.blocklist.blockArtist(track) },
                                ),
                            ) { size -> Artwork(track.artworkUrl, size) }
                        }
                    }
                }
            }
            for (discovery in discoveries) {
                item(key = "discovery:${discovery.artist}") {
                    Shelf(
                        stringResource(R.string.because_you_listen, discovery.artist),
                        R.string.play_all to { player.play(discovery.tracks, 0) },
                    ) {
                        discovery.tracks.forEachIndexed { index, track ->
                            PickCard(
                                title = track.title,
                                subtitle = track.artistName,
                                onClick = { player.play(discovery.tracks, index) },
                                blocks = listOf(
                                    R.string.do_not_recommend to { graph.blocklist.block(track) },
                                    R.string.do_not_recommend_artist to { graph.blocklist.blockArtist(track) },
                                ),
                            ) { size -> Artwork(track.artworkUrl, size) }
                        }
                    }
                }
            }
            if (ui.isLoadingDiscoveries) item(key = "discoveries_loading") {
                Row(
                    Modifier.padding(horizontal = 16.dp),
                    Arrangement.spacedBy(10.dp),
                    Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = Palette.accent, strokeWidth = 2.dp)
                    Text(stringResource(R.string.searching_new), color = Palette.textSecondary, style = Type.caption)
                }
            }
            if (playlists.isNotEmpty()) item(key = "playlists") {
                Shelf(stringResource(R.string.your_playlists), R.string.see_all to onLibrary) {
                    for (playlist in playlists) {
                        val count = pluralStringResource(R.plurals.track_count, playlist.trackCount, playlist.trackCount)
                        ArtworkCard(playlist.name, count, onClick = { page = playlistPage(playlist.id) }) {
                            PlaylistCover(playlist, it)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ForYouShelf(
    forYou: List<Recommender.Suggestion>,
    tracks: List<Track>,
    isLoading: Boolean,
    failed: Boolean,
    player: PlayerViewModel,
    onRetry: () -> Unit,
    onBlockTrack: (Track) -> Unit,
    onBlockArtist: (Track) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val header = if (tracks.isNotEmpty()) R.string.play_all to { player.play(tracks, 0) } else null
        SectionHeader(stringResource(R.string.for_you), action = header)
        when {
            forYou.isEmpty() && isLoading -> Row(
                Modifier.padding(horizontal = 16.dp),
                Arrangement.spacedBy(10.dp),
                Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.size(16.dp), color = Palette.accent, strokeWidth = 2.dp)
                Text(stringResource(R.string.preparing_recommendations), color = Palette.textSecondary, style = Type.caption)
            }
            forYou.isEmpty() && failed -> Row(
                Modifier.padding(horizontal = 16.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.recommendations_failed),
                    Modifier.weight(1f),
                    color = Palette.textSecondary,
                    style = Type.caption,
                )
                MeloButton(R.string.retry, primary = false, onClick = onRetry)
            }
            forYou.isNotEmpty() -> Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                Arrangement.spacedBy(14.dp),
            ) {
                forYou.forEachIndexed { index, suggestion ->
                    val track = suggestion.track
                    PickCard(
                        title = track.title,
                        subtitle = stringResource(R.string.near_of, suggestion.reason),
                        onClick = { player.play(tracks, index.coerceAtMost(tracks.lastIndex.coerceAtLeast(0))) },
                        blocks = listOf(
                            R.string.do_not_recommend to { onBlockTrack(track) },
                            R.string.do_not_recommend_artist to { onBlockArtist(track) },
                        ),
                    ) { size -> Artwork(track.artworkUrl, size) }
                }
            }
        }
    }
}

/** Card of a shelf that opens a "don't recommend again" menu on a long press. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PickCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    isRound: Boolean = false,
    blocks: List<Pair<Int, () -> Unit>> = emptyList(),
    cover: @Composable (Dp) -> Unit,
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    val size = if (isRound) 104.dp else 148.dp
    Box {
        Column(
            Modifier
                .width(size)
                .combinedClickable(onClick = onClick, onLongClick = { if (blocks.isNotEmpty()) isMenuOpen = true }),
            horizontalAlignment = if (isRound) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            Box(if (isRound) Modifier.clip(CircleShape) else Modifier) { cover(size) }
            Spacer(Modifier.height(8.dp))
            Line(title, Type.label(15.sp, FontWeight.SemiBold))
            Spacer(Modifier.height(2.dp))
            Line(subtitle, Type.caption, color = Palette.textSecondary)
        }
        DropdownMenu(
            expanded = isMenuOpen,
            onDismissRequest = { isMenuOpen = false },
            shape = RoundedCornerShape(14.dp),
            containerColor = Palette.elevated,
        ) {
            for ((label, action) in blocks) {
                DropdownMenuItem(
                    text = { Text(stringResource(label), style = Type.body()) },
                    onClick = {
                        isMenuOpen = false
                        action()
                    },
                )
            }
        }
    }
}

private fun greeting() = when (LocalTime.now().hour) {
    in 5..11 -> R.string.good_morning
    in 12..17 -> R.string.good_afternoon
    else -> R.string.good_evening
}

/** First launch: two clear ways to get started instead of an empty page. */
@Composable
private fun Welcome(onSearch: () -> Unit, onImport: () -> Unit) {
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().panel().padding(16.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        MonumentEmblem(96.dp)
        Text(themedHeading(stringResource(R.string.welcome)), style = Type.title2)
        Text(stringResource(R.string.welcome_help), color = Palette.textSecondary, style = Type.body(15.sp))
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(10.dp)) {
            MeloButton(R.string.search, icon = R.drawable.ic_search, onClick = onSearch)
            MeloButton(R.string.import_action, icon = R.drawable.ic_download, primary = false, onClick = onImport)
        }
    }
}

/** Big card to pick up where the user left off. */
@Composable
private fun ResumeCard(track: Track, recent: List<Track>, player: PlayerViewModel, playing: PlayerState) {
    val isCurrent = playing.track?.id == track.id
    Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().panel().clipToBounds()) {
        MonumentEmblem(130.dp, Modifier.align(Alignment.CenterEnd).offset(x = 20.dp).alpha(0.16f))
        Row(Modifier.padding(12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Artwork(track.artworkUrl, 76.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(if (isCurrent) R.string.current else R.string.resume),
                    color = Palette.accent,
                    style = Type.label(13.sp, FontWeight.Bold),
                )
                Text(
                    track.title,
                    style = Type.body(weight = FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Line(track.artistName, Type.caption, color = Palette.textSecondary)
            }
            BigPlayButton(isCurrent && playing.isPlaying, 48.dp) {
                if (isCurrent) player.togglePlay() else player.play(recent, 0)
            }
        }
        Spacer(Modifier.matchParentSize().border(1.dp, Palette.outline))
    }
}

/** Grid of quick-access tiles, two per row. */
@Composable
private fun Shortcuts(home: HomeContent, player: PlayerViewModel, playing: PlayerState, onOpen: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
        for (row in home.shortcuts.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (shortcut in row) {
                    val modifier = Modifier.weight(1f)
                    when (shortcut) {
                        Shortcut.Favorites ->
                            Tile(stringResource(R.string.favorites), modifier, onClick = { onOpen(FAVORITES) }) {
                                SymbolArtwork(R.drawable.ic_heart, 56.dp)
                            }
                        is Shortcut.OfPlaylist -> {
                            val playlist: PlaylistSummary = shortcut.playlist
                            Tile(playlist.name, modifier, onClick = { onOpen(playlistPage(playlist.id)) }) {
                                PlaylistCover(playlist, 56.dp)
                            }
                        }
                        is Shortcut.OfTrack -> {
                            val track = shortcut.track
                            val play = { player.play(home.recent, home.recent.indexOf(track)) }
                            Tile(track.title, modifier, track.id == playing.track?.id, play) {
                                Artwork(track.artworkUrl, 56.dp)
                            }
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Tile(
    title: String,
    modifier: Modifier,
    isCurrent: Boolean = false,
    onClick: () -> Unit,
    artwork: @Composable () -> Unit,
) {
    Row(
        modifier.pressable(0.97f, onClick = onClick).height(56.dp).panel(isHighlighted = isCurrent),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        artwork()
        Text(
            title,
            Modifier.weight(1f).padding(end = 6.dp),
            if (isCurrent) Palette.accent else Palette.text,
            style = Type.label(13.sp, FontWeight.Bold),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Last songs, in giant letters. */
@Composable
private fun GiantList(tracks: List<Track>, player: PlayerViewModel, playing: PlayerState) {
    Column {
        SectionHeader(stringResource(R.string.recently_played), Modifier.padding(bottom = 12.dp))
        tracks.take(6).forEachIndexed { index, track ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { player.play(tracks, index) }
                    .padding(horizontal = 16.dp)
                    .height(54.dp),
                Arrangement.spacedBy(10.dp),
            ) {
                val color = if (track.id == playing.track?.id) Palette.accent else Palette.text
                BasicText(
                    track.title.uppercase(),
                    Modifier.weight(1f, fill = false).alignByBaseline(),
                    Type.heading(50.sp).copy(color = color),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased(30.sp, 50.sp, 1.sp),
                )
                Line(
                    track.artistName.uppercase(),
                    Type.label(11.sp, FontWeight.Bold),
                    Modifier.alignByBaseline(),
                    Palette.accent,
                )
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Palette.outline)
        }
    }
}

@Composable
fun Shelf(title: String, action: Pair<Int, () -> Unit>? = null, cards: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(title, action = action)
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            Arrangement.spacedBy(14.dp),
        ) { cards() }
    }
}
