package org.francestudent.melo.ui

import android.text.format.DateFormat
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.francestudent.melo.R
import org.francestudent.melo.data.DownloadStatus
import org.francestudent.melo.data.UpdateState
import org.francestudent.melo.graph
import org.francestudent.melo.model.Track
import org.francestudent.melo.playback.PlayerState
import org.francestudent.melo.playback.PlayerViewModel
import java.time.Instant
import java.time.ZoneId

const val FAVORITES = "favorites"
private const val HISTORY = "history"
private const val DOWNLOADS = "downloads"
const val IMPORT = "import"
private const val PLAYLIST = "playlist:"

fun playlistPage(id: Long) = PLAYLIST + id

@Composable
fun LibraryViewModel.downloadedIds(): Set<String> {
    val items by downloads.collectAsStateWithLifecycle()
    return remember(items) { items.filter { it.status == DownloadStatus.Done }.map { it.track.id }.toSet() }
}

@Composable
fun LibraryScreen(library: LibraryViewModel, player: PlayerViewModel, playing: PlayerState) {
    // Null is the library itself; every page goes back to it.
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    when (val current = page) {
        null -> LibraryHome(library, onOpen = { page = it })
        else -> LibraryPage(current, library, player, playing, onBack = { page = null })
    }
}

/** One page of the library, opened from the library or from the home page. */
@Composable
fun LibraryPage(
    page: String,
    library: LibraryViewModel,
    player: PlayerViewModel,
    playing: PlayerState,
    onBack: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        when (page) {
            FAVORITES -> Favorites(library, player, playing, onBack)
            HISTORY -> History(library, player, playing, onBack)
            DOWNLOADS -> DownloadList(library, player, playing, onBack)
            IMPORT -> ImportScreen(library, onBack)
            else -> PlaylistPage(page.removePrefix(PLAYLIST).toLong(), library, player, playing, onBack)
        }
    }
    BackHandler {
        if (page == IMPORT) library.resetImport()
        onBack()
    }
}

@Composable
private fun trackCount(count: Int) = pluralStringResource(R.plurals.track_count, count, count)

@Composable
private fun LibraryHome(library: LibraryViewModel, onOpen: (String) -> Unit) {
    val playlists by library.playlists.collectAsStateWithLifecycle()
    val favorites by library.favorites.collectAsStateWithLifecycle()
    val history by library.history.collectAsStateWithLifecycle()
    val downloads by library.downloads.collectAsStateWithLifecycle()
    var createsPlaylist by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBarSpace.current)) {
        item {
            LargeTitle(stringResource(R.string.library))
            CollectionRow(stringResource(R.string.favorites), trackCount(favorites.size), { onOpen(FAVORITES) }) {
                SymbolArtwork(R.drawable.ic_heart, 52.dp)
            }
            val plays = pluralStringResource(R.plurals.play_count, history.size, history.size)
            CollectionRow(stringResource(R.string.history), plays, { onOpen(HISTORY) }) {
                SymbolArtwork(R.drawable.ic_history, 52.dp, Palette.second)
            }
            CollectionRow(stringResource(R.string.downloads), trackCount(downloads.size), { onOpen(DOWNLOADS) }) {
                SymbolArtwork(R.drawable.ic_download, 52.dp)
            }
            SectionHeader(stringResource(R.string.playlists), Modifier.padding(top = 24.dp, bottom = 8.dp))
            Row(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp),
                Arrangement.spacedBy(10.dp),
            ) {
                MeloButton(R.string.new_short, Modifier.weight(1f), R.drawable.ic_add, primary = false) {
                    createsPlaylist = true
                }
                MeloButton(R.string.import_action, Modifier.weight(1f), R.drawable.ic_download) { onOpen(IMPORT) }
            }
            if (playlists.isEmpty()) {
                Text(
                    stringResource(R.string.no_playlist),
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    Palette.textSecondary,
                    style = Type.body(13.sp),
                )
            }
        }
        items(playlists, key = { it.id }) { playlist ->
            val detail = stringResource(R.string.playlist_detail, trackCount(playlist.trackCount))
            CollectionRow(playlist.name, detail, { onOpen(playlistPage(playlist.id)) }) {
                Mosaic(playlist.artworkUrls, 52.dp)
            }
        }
        item(key = "version") {
            val updates = LocalContext.current.graph.updates
            val update by updates.state.collectAsStateWithLifecycle()
            val detail = when (update) {
                UpdateState.Checking -> stringResource(R.string.update_checking)
                UpdateState.UpToDate -> stringResource(R.string.update_none, updates.version)
                UpdateState.CheckFailed -> stringResource(R.string.update_check_failed)
                else -> stringResource(R.string.version, updates.version)
            }
            SectionHeader(stringResource(R.string.application), Modifier.padding(top = 24.dp, bottom = 8.dp))
            CollectionRow(stringResource(R.string.update_check), detail, { updates.check() }) {
                SymbolArtwork(R.drawable.ic_update, 52.dp, Palette.second)
            }
        }
    }
    if (createsPlaylist) {
        NameDialog(R.string.new_playlist, "", { createsPlaylist = false }) { library.createPlaylist(it) }
    }
}

@Composable
fun CollectionRow(title: String, detail: String, onClick: () -> Unit, artwork: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        artwork()
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Line(title, Type.body(weight = FontWeight.SemiBold))
            Line(detail, Type.caption, color = Palette.textSecondary)
        }
        Icon(painterResource(R.drawable.ic_forward), null, Modifier.size(20.dp), Palette.dimmed)
    }
}

/** Play and shuffle buttons above a list. */
@Composable
fun PlayButtons(tracks: List<Track>, player: PlayerViewModel) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp)) {
        MeloButton(R.string.play, Modifier.weight(1f), R.drawable.ic_play, enabled = tracks.isNotEmpty()) {
            player.play(tracks, 0)
        }
        MeloButton(R.string.shuffle, Modifier.weight(1f), R.drawable.ic_shuffle, enabled = tracks.isNotEmpty()) {
            player.shuffle(tracks)
        }
    }
}

@Composable
private fun Favorites(library: LibraryViewModel, player: PlayerViewModel, playing: PlayerState, onBack: () -> Unit) {
    val tracks by library.favorites.collectAsStateWithLifecycle()
    val downloaded = library.downloadedIds()
    BackBar(onBack) {
        if (tracks.isNotEmpty()) GlassButton(R.drawable.ic_download, R.string.download_all) { library.download(tracks) }
    }
    if (tracks.isEmpty()) return EmptyPage(R.drawable.ic_heart_outline, R.string.no_favorite, R.string.no_favorite_help)
    LazyColumn(contentPadding = PaddingValues(bottom = LocalBarSpace.current)) {
        item {
            LargeTitle(stringResource(R.string.favorites))
            PlayButtons(tracks, player)
        }
        itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
            TrackRow(
                track,
                track.id == playing.track?.id,
                { player.play(tracks, index) },
                playing.isPlaying,
                track.id in downloaded,
            ) { TrackMenu(track, player, library) }
        }
    }
}

@Composable
private fun PlaylistPage(
    id: Long,
    library: LibraryViewModel,
    player: PlayerViewModel,
    playing: PlayerState,
    onBack: () -> Unit,
) {
    val items by remember(id) { library.playlistItems(id) }.collectAsStateWithLifecycle(emptyList())
    val playlists by library.playlists.collectAsStateWithLifecycle()
    val playlist = playlists.firstOrNull { it.id == id }
    val name = playlist?.name.orEmpty()
    val tracks = items.map { it.track }
    val downloaded = library.downloadedIds()
    var isRenaming by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }

    if (isRenaming) NameDialog(R.string.rename, name, { isRenaming = false }) { library.renamePlaylist(id, it) }
    if (isDeleting) {
        ConfirmDialog(R.string.delete_playlist, R.string.delete, { isDeleting = false }) {
            library.deletePlaylist(id)
            onBack()
        }
    }
    Box {
        CoverTint(playlist?.artworkUrls?.firstOrNull())
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBarSpace.current)) {
            item {
                BackBar(onBack) {
                    GlassButton(R.drawable.ic_edit, R.string.rename) { isRenaming = true }
                    GlassButton(R.drawable.ic_delete, R.string.delete) { isDeleting = true }
                }
                PlaylistHeader(name, playlist?.artworkUrls.orEmpty(), tracks, player, library, playing)
                if (items.isEmpty()) {
                    Text(
                        stringResource(R.string.empty_playlist),
                        Modifier.padding(16.dp),
                        Palette.textSecondary,
                        style = Type.body(15.sp),
                    )
                }
            }
            itemsIndexed(items, key = { _, item -> item.entryId }) { index, item ->
                val track = item.track
                TrackRow(
                    track,
                    track.id == playing.track?.id,
                    { player.play(tracks, index) },
                    playing.isPlaying,
                    track.id in downloaded,
                ) {
                    val extras = listOfNotNull(
                        MenuAction(R.string.move_up) { library.moveEntry(id, item.entryId, -1) }.takeIf { index > 0 },
                        MenuAction(R.string.move_down) { library.moveEntry(id, item.entryId, 1) }
                            .takeIf { index < items.lastIndex },
                        MenuAction(R.string.remove) { library.removeEntry(item.entryId) },
                    )
                    TrackMenu(track, player, library, extras)
                }
            }
        }
    }
}

@Composable
fun PlaylistHeader(
    name: String,
    covers: List<String>,
    tracks: List<Track>,
    player: PlayerViewModel,
    library: LibraryViewModel,
    playing: PlayerState,
    subtitle: @Composable () -> Unit = {},
    actions: @Composable () -> Unit = {},
) {
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp), Arrangement.spacedBy(14.dp)) {
        Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), Alignment.Center) { MonumentCover(name, covers) }
        Text(name.uppercase(), style = Type.title, maxLines = 3)
        subtitle()
        val minutes = tracks.sumOf { it.durationSeconds ?: 0 } / 60
        val length = when {
            minutes >= 60 -> stringResource(R.string.length_hours, minutes / 60, minutes % 60)
            minutes > 0 -> stringResource(R.string.length_minutes, minutes)
            else -> null
        }
        Text(
            listOfNotNull(trackCount(tracks.size), length).joinToString(" · "),
            color = Palette.textSecondary,
            style = Type.body(13.sp),
        )
        val hasTracks = tracks.isNotEmpty()
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            ActionIcon(R.drawable.ic_download, R.string.download_all, tint = Palette.textSecondary, enabled = hasTracks) {
                library.download(tracks)
            }
            actions()
            Spacer(Modifier.weight(1f))
            ActionIcon(
                R.drawable.ic_shuffle,
                R.string.shuffle,
                size = 28.dp,
                tint = Palette.textSecondary,
                enabled = hasTracks,
            ) { player.shuffle(tracks) }
            val isHere = tracks.any { it.id == playing.track?.id }
            BigPlayButton(isHere && playing.isPlaying, enabled = hasTracks) {
                if (isHere) player.togglePlay() else player.play(tracks, 0)
            }
        }
    }
}

@Composable
private fun History(library: LibraryViewModel, player: PlayerViewModel, playing: PlayerState, onBack: () -> Unit) {
    val entries by library.history.collectAsStateWithLifecycle()
    val downloaded = library.downloadedIds()
    val time = DateFormat.getTimeFormat(LocalContext.current)
    var isClearing by remember { mutableStateOf(false) }
    BackBar(onBack) {
        if (entries.isNotEmpty()) GlassButton(R.drawable.ic_delete, R.string.clear) { isClearing = true }
    }
    if (isClearing) {
        ConfirmDialog(R.string.clear_history, R.string.clear, { isClearing = false }) { library.clearHistory() }
    }
    if (entries.isEmpty()) return EmptyPage(R.drawable.ic_history, R.string.no_history, R.string.no_history_help)
    val days = remember(entries) {
        entries.groupBy { Instant.ofEpochMilli(it.playedAt).atZone(ZoneId.systemDefault()).toLocalDate() }
    }
    LazyColumn(contentPadding = PaddingValues(bottom = LocalBarSpace.current)) {
        item { LargeTitle(stringResource(R.string.history)) }
        for ((day, plays) in days) {
            item(key = day.toString()) {
                val title = DateUtils.getRelativeTimeSpanString(
                    plays.first().playedAt, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS,
                )
                SectionHeader(title.toString(), Modifier.padding(top = 16.dp, bottom = 8.dp))
            }
            items(plays, key = { it.entryId }) { play ->
                TrackRow(
                    play.track,
                    play.track.id == playing.track?.id,
                    { player.play(listOf(play.track), 0) },
                    playing.isPlaying,
                    play.track.id in downloaded,
                    note = "${play.track.artistName} · ${time.format(play.playedAt)}",
                ) {
                    val remove = MenuAction(R.string.remove) { library.removeFromHistory(play.entryId) }
                    TrackMenu(play.track, player, library, listOf(remove))
                }
            }
        }
    }
}

@Composable
private fun DownloadList(library: LibraryViewModel, player: PlayerViewModel, playing: PlayerState, onBack: () -> Unit) {
    val downloads by library.downloads.collectAsStateWithLifecycle()
    val ready = downloads.filter { it.status == DownloadStatus.Done }.map { it.track }
    val size by produceState(0L, ready.size, downloads.size) { value = library.offlineSize() }
    var wifiOnly by remember { mutableStateOf(library.wifiOnly) }

    BackBar(onBack)
    LazyColumn(contentPadding = PaddingValues(bottom = LocalBarSpace.current)) {
        item {
            LargeTitle(stringResource(R.string.downloads))
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().panel().padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.wifi_only), Modifier.weight(1f))
                    Switch(
                        wifiOnly,
                        onCheckedChange = {
                            wifiOnly = it
                            library.wifiOnly = it
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Palette.onFill,
                            checkedTrackColor = Palette.fill,
                        ),
                    )
                }
                Text(
                    stringResource(R.string.space_used, Formatter.formatShortFileSize(LocalContext.current, size)),
                    color = Palette.textSecondary,
                    style = Type.caption,
                )
            }
            if (ready.isNotEmpty()) PlayButtons(ready, player)
            if (downloads.isEmpty()) {
                Text(
                    stringResource(R.string.no_download),
                    Modifier.padding(16.dp),
                    Palette.textSecondary,
                    style = Type.body(15.sp),
                )
            }
        }
        items(downloads, key = { it.track.id }) { download ->
            val track = download.track
            val isReady = download.status == DownloadStatus.Done
            val play = { if (isReady) player.play(ready, ready.indexOf(track)) else player.play(listOf(track), 0) }
            TrackRow(track, track.id == playing.track?.id, play, playing.isPlaying, isReady) {
                val retry = MenuAction(R.string.retry) { library.download(listOf(track)) }
                TrackMenu(track, player, library, listOf(retry).filter { download.status == DownloadStatus.Failed })
            }
            StatusOf(download.status, download.progress)
        }
    }
}

@Composable
private fun StatusOf(status: DownloadStatus, progress: Float) {
    when (status) {
        DownloadStatus.Pending -> LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        DownloadStatus.Failed -> Text(
            stringResource(R.string.download_failed),
            Modifier.padding(horizontal = 16.dp),
            Palette.accent,
            style = Type.caption,
        )
        DownloadStatus.Done -> Unit
    }
}
