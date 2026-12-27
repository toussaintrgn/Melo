package org.francestudent.melo.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.francestudent.melo.R
import org.francestudent.melo.playback.PlayerState
import org.francestudent.melo.playback.PlayerViewModel

/** Songs imported from the phone: copied by Melo, readable offline, no YouTube link. */
@Composable
fun LocalFilesPage(library: LibraryViewModel, player: PlayerViewModel, playing: PlayerState, onBack: () -> Unit) {
    val tracks by library.localTracks.collectAsStateWithLifecycle()
    var importing by remember { mutableStateOf(false) }
    var unreadable by remember { mutableStateOf(0) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            importing = true
            unreadable = 0
            library.importLocal(uris) { failures ->
                importing = false
                unreadable = failures
            }
        }
    }
    val add = { picker.launch(arrayOf("audio/*")) }

    Column(Modifier.fillMaxSize()) {
        BackBar(onBack) { GlassButton(R.drawable.ic_add, R.string.add_files, add) }
        if (tracks.isEmpty()) {
            Message {
                Icon(painterResource(R.drawable.ic_folder), null, Modifier.size(56.dp), Palette.dimmed)
                Text(stringResource(R.string.local_files), style = Type.body(22.sp), textAlign = TextAlign.Center)
                MessageText(R.string.local_files_help)
                if (importing) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = Palette.accent, strokeWidth = 2.dp)
                    MessageText(R.string.importing_files)
                } else {
                    MeloButton(R.string.add_files, icon = R.drawable.ic_add, onClick = add)
                }
                if (unreadable > 0) {
                    Text(stringResource(R.string.files_unreadable, unreadable), color = Palette.accent, style = Type.caption)
                }
            }
            return
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBarSpace.current)) {
            item(key = "header") {
                LargeTitle(stringResource(R.string.local_files))
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    Arrangement.spacedBy(12.dp),
                    Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.local_files_help),
                        Modifier.weight(1f),
                        Palette.textSecondary,
                        style = Type.caption,
                    )
                    if (importing) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = Palette.accent, strokeWidth = 2.dp)
                    } else {
                        MeloButton(R.string.add_files, icon = R.drawable.ic_add, primary = false, onClick = add)
                    }
                }
                if (importing) {
                    Text(
                        stringResource(R.string.importing_files),
                        Modifier.padding(horizontal = 16.dp),
                        Palette.textSecondary,
                        style = Type.caption,
                    )
                }
                if (unreadable > 0) {
                    Text(
                        stringResource(R.string.files_unreadable, unreadable),
                        Modifier.padding(horizontal = 16.dp),
                        Palette.accent,
                        style = Type.caption,
                    )
                }
                PlayButtons(tracks, player)
            }
            itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                TrackRow(
                    track,
                    track.id == playing.track?.id,
                    onClick = { player.play(tracks, index) },
                    isPlaying = playing.isPlaying,
                ) {
                    val extras = listOf(MenuAction(R.string.remove_file) { library.removeLocal(track) })
                    TrackMenu(track, player, library, extras)
                }
            }
        }
    }
}
