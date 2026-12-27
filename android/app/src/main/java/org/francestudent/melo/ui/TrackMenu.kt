package org.francestudent.melo.ui

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.francestudent.melo.R
import org.francestudent.melo.data.DownloadItem
import org.francestudent.melo.data.DownloadStatus
import org.francestudent.melo.data.RadioID
import org.francestudent.melo.graph
import org.francestudent.melo.model.AlbumRoute
import org.francestudent.melo.model.ArtistRoute
import org.francestudent.melo.model.Route
import org.francestudent.melo.model.Track
import org.francestudent.melo.playback.PlayerViewModel

class MenuAction(@StringRes val label: Int, val args: List<Any> = emptyList(), val run: () -> Unit)

/**
 * "…" menu of a track; [extras] are the actions of the current list.
 * [isRecommendation] adds "don't recommend again" for the track and its artist.
 */
@Composable
fun TrackMenu(
    track: Track,
    player: PlayerViewModel,
    library: LibraryViewModel,
    extras: List<MenuAction> = emptyList(),
    tint: Color = Palette.textSecondary,
    isRecommendation: Boolean = false,
) {
    var isOpen by remember { mutableStateOf(false) }
    var picksPlaylist by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val graph = context.graph
    val openPage = LocalOpenPage.current
    Box {
        ActionIcon(R.drawable.ic_more, R.string.more, tint = tint) { isOpen = true }
        DropdownMenu(
            expanded = isOpen,
            onDismissRequest = { isOpen = false },
            shape = RoundedCornerShape(14.dp),
            containerColor = Palette.elevated,
        ) {
            val favorites by library.favorites.collectAsStateWithLifecycle()
            val downloads by library.downloads.collectAsStateWithLifecycle()
            val radioFavorites by graph.radio.favorites.collectAsStateWithLifecycle()
            val isFavorite = if (track.isLive) {
                radioFavorites.any { it.id == RadioID.unwrap(track.id) }
            } else {
                favorites.any { it.id == track.id }
            }
            val download = downloads.firstOrNull { it.track.id == track.id }
            val actions = buildList {
                // A station has no similar tracks, a local file is not on YouTube.
                if (track.isDownloadable) add(MenuAction(R.string.start_radio) { player.startRadio(track) })
                add(MenuAction(R.string.play_next) { player.playNext(track) })
                add(MenuAction(R.string.add_to_queue) { player.addToQueue(track) })
                add(
                    MenuAction(if (isFavorite) R.string.unlike else R.string.like) {
                        if (track.isLive) graph.radio.toggle(track) else library.toggleFavorite(track)
                    },
                )
                add(MenuAction(R.string.add_to_playlist) { picksPlaylist = true })
                if (track.shareUrl != null) add(MenuAction(R.string.share_track) { context.share(track) })
                if (track.isDownloadable) {
                    add(
                        when (download?.status) {
                            DownloadStatus.Done -> MenuAction(R.string.remove_download) { library.removeDownload(track.id) }
                            DownloadStatus.Pending -> MenuAction(R.string.offline_cancel_download) { library.cancelDownload(track.id) }
                            DownloadStatus.Failed -> MenuAction(R.string.offline_retry_download) { library.download(listOf(track)) }
                            null -> MenuAction(R.string.download) { library.download(listOf(track)) }
                        },
                    )
                }
                if (isRecommendation) {
                    add(MenuAction(R.string.do_not_recommend) { graph.blocklist.block(track) })
                    add(MenuAction(R.string.do_not_recommend_artist) { graph.blocklist.blockArtist(track) })
                }
            }
            for (action in actions + pageActions(track, openPage) + extras) {
                DropdownMenuItem(
                    text = {
                        val text = if (action.args.isEmpty()) {
                            stringResource(action.label)
                        } else {
                            stringResource(action.label, *action.args.toTypedArray())
                        }
                        Text(text, style = Type.body())
                    },
                    onClick = {
                        isOpen = false
                        action.run()
                    },
                )
            }
        }
    }
    if (picksPlaylist) PlaylistPicker(listOf(track), library, onClose = { picksPlaylist = false })
}

/**
 * Download actions of a whole list (playlist, liked songs), like the iOS `DownloadListButtons`:
 * download the missing tracks, cancel the ones in progress and remove the finished ones.
 */
fun downloadListActions(tracks: List<Track>, downloads: List<DownloadItem>, library: LibraryViewModel): List<MenuAction> {
    val downloadable = tracks.filter { it.isDownloadable }.distinctBy { it.id }
    if (downloadable.isEmpty()) return emptyList()
    val states = downloads.associate { it.track.id to it.status }
    val downloadedCount = downloadable.count { states[it.id] == DownloadStatus.Done }
    val inProgress = downloadable.count { states[it.id] == DownloadStatus.Pending }
    val missing = downloadable.size - downloadedCount - inProgress
    return buildList {
        if (missing > 0) {
            if (missing == downloadable.size) {
                add(MenuAction(R.string.download_all) { library.download(downloadable) })
            } else {
                add(MenuAction(R.string.offline_download_rest, listOf(missing)) { library.download(downloadable) })
            }
        }
        if (inProgress > 0) {
            val pending = downloadable.filter { states[it.id] == DownloadStatus.Pending }.map { it.id }
            add(MenuAction(R.string.offline_cancel_downloads, listOf(inProgress)) { library.cancelDownloads(pending) })
        }
        if (downloadedCount > 0) {
            val done = downloadable.filter { states[it.id] == DownloadStatus.Done }.map { it.id }
            add(MenuAction(R.string.offline_remove_downloads) { library.removeDownloaded(done) })
        }
    }
}

private fun pageActions(track: Track, open: ((Route) -> Unit)?): List<MenuAction> {
    if (open == null) return emptyList()
    val artist = HomeContent.mainArtist(track.artistName)
    return listOfNotNull(
        MenuAction(R.string.go_to_artist) { open(ArtistRoute(track.artistId, artist)) }
            .takeIf { artist.isNotEmpty() && !track.isLive && !track.isLocal },
        track.albumId?.let { id ->
            MenuAction(R.string.go_to_album) { open(AlbumRoute(id, track.albumTitle.orEmpty())) }
        },
    )
}

/** Shares the YouTube Music link of [track]. */
private fun Context.share(track: Track) {
    val url = track.shareUrl ?: return
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, "${track.title} – ${track.artistName}")
        .putExtra(Intent.EXTRA_TEXT, url)
    startActivity(Intent.createChooser(send, null))
}

@Composable
fun PlaylistPicker(tracks: List<Track>, library: LibraryViewModel, suggestedName: String = "", onClose: () -> Unit) {
    val playlists by library.playlists.collectAsStateWithLifecycle()
    var createsNew by remember { mutableStateOf(false) }
    if (createsNew) {
        NameDialog(R.string.new_playlist, suggestedName, onClose) { library.createPlaylist(it, tracks) }
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.add_to_playlist)) },
        text = {
            LazyColumn {
                items(playlists, key = { it.id }) { playlist ->
                    Text(
                        playlist.name,
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                library.addToPlaylist(playlist.id, tracks)
                                onClose()
                            }
                            .padding(vertical = 12.dp),
                        Palette.text,
                        style = Type.body(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { createsNew = true }) { Text(stringResource(R.string.new_playlist)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Asks for a playlist name. */
@Composable
fun NameDialog(@StringRes title: Int, initialName: String, onClose: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(100) },
                label = { Text(stringResource(R.string.playlist_name)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(name.trim())
                    onClose()
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun ConfirmDialog(@StringRes question: Int, @StringRes action: Int, onClose: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        text = { Text(stringResource(question)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onClose()
                    onConfirm()
                },
            ) { Text(stringResource(action)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
