package org.francestudent.melo.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.francestudent.melo.R
import org.francestudent.melo.data.PlaylistSummary
import org.francestudent.melo.model.ArtistRoute
import org.francestudent.melo.model.Track
import org.francestudent.melo.playback.PlayerState
import org.francestudent.melo.playback.PlayerViewModel
import java.time.LocalTime

/** Home page, built from what the user listens to. */
@Composable
fun HomeScreen(
    library: LibraryViewModel,
    player: PlayerViewModel,
    playing: PlayerState,
    onSearch: (String) -> Unit,
    onLibrary: () -> Unit,
) {
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    page?.let { return LibraryPage(it, library, player, playing, onBack = { page = null }) }

    val openPage = LocalOpenPage.current
    val history by library.history.collectAsStateWithLifecycle()
    val favorites by library.favorites.collectAsStateWithLifecycle()
    val playlists by library.playlists.collectAsStateWithLifecycle()
    val home = remember(history, favorites, playlists) {
        HomeContent(history.map { it.track }, favorites, playlists)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalBarSpace.current + 24.dp),
        Arrangement.spacedBy(28.dp),
    ) {
        Text(
            stringResource(greeting()).uppercase(),
            Modifier.padding(start = 16.dp, top = 12.dp),
            style = Type.largeTitle,
        )
        if (home.isEmpty) {
            Welcome(onSearch = { onSearch("") }, onImport = { page = IMPORT })
            return@Column
        }
        home.recent.firstOrNull()?.let { ResumeCard(it, home.recent, player, playing) }
        if (home.shortcuts.isNotEmpty()) Shortcuts(home, player, playing) { page = it }
        if (home.recent.isNotEmpty()) GiantList(home.recent, player, playing)
        if (home.artists.isNotEmpty()) {
            Shelf(stringResource(R.string.your_artists)) {
                for (artist in home.artists) {
                    val subtitle = stringResource(R.string.artist)
                    ArtworkCard(artist.name, subtitle, 104.dp, isRound = true, onClick = { openPage?.invoke(ArtistRoute(artist.id, artist.name)) }) {
                        Artwork(artist.artworkUrl, it)
                    }
                }
            }
        }
        if (home.top.isNotEmpty()) {
            Shelf(stringResource(R.string.your_top)) {
                home.top.forEachIndexed { index, track ->
                    ArtworkCard(track.title, track.artistName, onClick = { player.play(home.top, index) }) {
                        Artwork(track.artworkUrl, it)
                    }
                }
            }
        }
        if (playlists.isNotEmpty()) {
            Shelf(stringResource(R.string.your_playlists), R.string.see_all to onLibrary) {
                for (playlist in playlists) {
                    val count = pluralStringResource(R.plurals.track_count, playlist.trackCount, playlist.trackCount)
                    ArtworkCard(playlist.name, count, onClick = { page = playlistPage(playlist.id) }) {
                        Mosaic(playlist.artworkUrls, it)
                    }
                }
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
        Text(stringResource(R.string.welcome).uppercase(), style = Type.title2)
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
                                Mosaic(playlist.artworkUrls, 56.dp)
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
