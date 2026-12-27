package org.francestudent.melo.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.francestudent.melo.R
import org.francestudent.melo.data.SmartPlaylist
import org.francestudent.melo.graph
import org.francestudent.melo.model.Track
import org.francestudent.melo.playback.PlayerState
import org.francestudent.melo.playback.PlayerViewModel

@StringRes
private fun SmartPlaylist.title(): Int = when (this) {
    SmartPlaylist.MostPlayed -> R.string.smart_most_played
    SmartPlaylist.NeverPlayed -> R.string.smart_never_played
    SmartPlaylist.LikedThisMonth -> R.string.smart_liked_this_month
}

@DrawableRes
private fun SmartPlaylist.icon(): Int = when (this) {
    SmartPlaylist.MostPlayed -> R.drawable.ic_history
    SmartPlaylist.NeverPlayed -> R.drawable.ic_wand
    SmartPlaylist.LikedThisMonth -> R.drawable.ic_heart_outline
}

/** Playlists computed from the library: most played, never played, liked this month. */
@Composable
fun SmartPlaylistsPage(library: LibraryViewModel, player: PlayerViewModel, playing: PlayerState, onBack: () -> Unit) {
    val history by library.history.collectAsStateWithLifecycle()
    val favoritesWithDate by library.favoritesWithDate.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val kind = selected?.let { runCatching { SmartPlaylist.valueOf(it) }.getOrNull() }

    if (kind == null) {
        Column(Modifier.fillMaxSize()) {
            BackBar(onBack, stringResource(R.string.smart_playlists))
            LazyColumn(contentPadding = PaddingValues(bottom = LocalBarSpace.current)) {
                item { LargeTitle(stringResource(R.string.smart_playlists)) }
                item {
                    for (value in SmartPlaylist.values()) {
                        val detail = when (value) {
                            SmartPlaylist.MostPlayed -> history.size
                            SmartPlaylist.NeverPlayed -> null
                            SmartPlaylist.LikedThisMonth -> favoritesWithDate.size
                        }
                        CollectionRow(
                            stringResource(value.title()),
                            if (detail != null) "${detail}" else stringResource(R.string.smart_playlists_detail),
                            onClick = { selected = value.name },
                        ) { SymbolArtwork(value.icon(), 52.dp, Palette.accent) }
                    }
                }
            }
        }
        return
    }

    val downloaded = library.downloadedIds()
    var tracks by remember(kind) { mutableStateOf<List<Track>?>(null) }
    LaunchedEffect(kind, history.size, favoritesWithDate.size) {
        tracks = library.smartPlaylistTracks(kind)
    }
    when (val list = tracks) {
        null -> Column(Modifier.fillMaxSize()) {
            BackBar({ selected = null }, stringResource(kind.title()))
            Message { CircularProgressIndicator(color = Palette.accent) }
        }
        else -> if (list.isEmpty()) {
            Column(Modifier.fillMaxSize()) {
                BackBar({ selected = null }, stringResource(kind.title()))
                EmptyPage(kind.icon(), kind.title(), R.string.nothing_yet)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBarSpace.current)) {
                item(key = "header") {
                    BackBar({ selected = null }, stringResource(kind.title()))
                    LargeTitle(stringResource(kind.title()))
                    PlayButtons(list, player)
                }
                itemsIndexed(list, key = { index, track -> "${track.id}:$index" }) { index, track ->
                    TrackRow(
                        track,
                        track.id == playing.track?.id,
                        onClick = { player.play(list, index) },
                        isPlaying = playing.isPlaying,
                        isDownloaded = track.id in downloaded,
                    ) { TrackMenu(track, player, library) }
                }
            }
        }
    }
}
