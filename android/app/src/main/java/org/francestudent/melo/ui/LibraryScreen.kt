package org.francestudent.melo.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.francestudent.melo.R
import org.francestudent.melo.data.DownloadItem
import org.francestudent.melo.data.DownloadStatus
import org.francestudent.melo.data.PlaylistSummary
import org.francestudent.melo.data.TrackMatcher
import org.francestudent.melo.data.UpdateState
import org.francestudent.melo.data.folders
import org.francestudent.melo.graph
import org.francestudent.melo.model.Track
import org.francestudent.melo.playback.PlayerState
import org.francestudent.melo.playback.PlayerViewModel
import java.time.Instant
import java.time.ZoneId

const val FAVORITES = "favorites"
private const val HISTORY = "history"
private const val RECAP = "recap"
private const val DOWNLOADS = "downloads"
const val IMPORT = "import"
const val SMART = "smart"
const val LOCAL = "local"
const val BLIND = "blind"
const val SETTINGS_PAGE = "settings"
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
        null -> LibraryHome(library, player, playing, onOpen = { page = it })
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
            SMART -> SmartPlaylistsPage(library, player, playing, onBack)
            LOCAL -> LocalFilesPage(library, player, playing, onBack)
            BLIND -> BlindTestPage(library, player, playing, onBack)
            SETTINGS_PAGE -> SettingsPage(library, onBack, player)
            RECAP -> RecapScreen(onBack, player)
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
private fun LibraryHome(
    library: LibraryViewModel,
    player: PlayerViewModel,
    playing: PlayerState,
    onOpen: (String) -> Unit,
) {
    val playlists by library.playlists.collectAsStateWithLifecycle()
    val favorites by library.favorites.collectAsStateWithLifecycle()
    val history by library.history.collectAsStateWithLifecycle()
    val downloads by library.downloads.collectAsStateWithLifecycle()
    val order by library.order.collectAsStateWithLifecycle()
    var createsPlaylist by remember { mutableStateOf(false) }
    var showsSort by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(listOf<String>()) }
    var editing by remember { mutableStateOf<PlaylistSummary?>(null) }
    var deleting by remember { mutableStateOf<PlaylistSummary?>(null) }
    var moving by remember { mutableStateOf<PlaylistSummary?>(null) }
    var choosingFolder by remember { mutableStateOf<PlaylistSummary?>(null) }

    editing?.let { playlist -> PlaylistEditDialog(playlist, library, onClose = { editing = null }) }
    deleting?.let { playlist ->
        ConfirmDialog(R.string.delete_playlist, R.string.delete, { deleting = null }) {
            library.deletePlaylist(playlist.id)
        }
    }
    if (choosingFolder != null) {
        val target = choosingFolder
        FolderDialog(folders(playlists), target?.folder, onClose = { choosingFolder = null }) { folder ->
            target?.let { library.setFolder(it.id, folder) }
            choosingFolder = null
        }
    }
    if (showsSort) {
        AlertDialog(
            onDismissRequest = { showsSort = false },
            title = { Text(stringResource(R.string.sort_playlists)) },
            text = {
                Column {
                    for (value in org.francestudent.melo.data.LibraryOrder.values()) {
                        Row(
                            Modifier.fillMaxWidth().pressable {
                                library.setOrder(value)
                                showsSort = false
                            }.padding(vertical = 12.dp),
                            Arrangement.spacedBy(10.dp),
                            Alignment.CenterVertically,
                        ) {
                            if (order == value) {
                                Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp), Palette.accent)
                            }
                            Text(
                                stringResource(value.label()),
                                color = if (order == value) Palette.accent else Palette.text,
                                style = Type.body(),
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showsSort = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    val sorted = remember(playlists, order) { order.arrange(playlists) }
    val pinned = sorted.filter { it.isPinned }
    val allFolders = remember(playlists) { folders(playlists) }
    val inFolders = sorted.filter { !it.isPinned && it.folder != null }.groupBy { it.folder }
    val loose = sorted.filter { !it.isPinned && it.folder == null }

    fun row(playlist: PlaylistSummary, pinnedRow: Boolean = false): @Composable () -> Unit = {
        PlaylistRow(
            playlist = playlist,
            pinnedRow = pinnedRow,
            onClick = { onOpen(playlistPage(playlist.id)) },
            onEdit = { editing = playlist },
            onPin = { library.setPinned(playlist.id, !playlist.isPinned) },
            onFolder = { choosingFolder = playlist },
            onDelete = { deleting = playlist },
        )
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBarSpace.current)) {
        item(key = "header") {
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
            CollectionRow(stringResource(R.string.recap_title), stringResource(R.string.recap_top_tracks), { onOpen(RECAP) }) {
                SymbolArtwork(R.drawable.ic_recap_sun, 52.dp, Palette.second)
            }
            Row(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Line(stringResource(R.string.playlists).uppercase(), Type.title3, Modifier.weight(1f))
                Text(
                    stringResource(R.string.sort),
                    Modifier.pressable { showsSort = true }.padding(4.dp),
                    Palette.accent,
                    style = Type.label(15.sp, FontWeight.SemiBold),
                )
            }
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
        for (playlist in pinned) {
            item(key = "pinned:${playlist.id}") { PlaylistRow(
                playlist = playlist,
                pinnedRow = true,
                onClick = { onOpen(playlistPage(playlist.id)) },
                onEdit = { editing = playlist },
                onPin = { library.setPinned(playlist.id, !playlist.isPinned) },
                onFolder = { choosingFolder = playlist },
                onDelete = { deleting = playlist },
            ) }
        }
        for (folder in allFolders) {
            val isExpanded = folder in expanded
            item(key = "folder:$folder") {
                val count = inFolders[folder].orEmpty().size
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            expanded = if (isExpanded) expanded - folder else expanded + folder
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    Arrangement.spacedBy(12.dp),
                    Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.ic_folder), null, Modifier.size(22.dp), Palette.accent)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        Line(folder, Type.body(weight = FontWeight.SemiBold))
                        Line(trackCount(count), Type.caption, color = Palette.textSecondary)
                    }
                    Icon(
                        painterResource(R.drawable.ic_down),
                        null,
                        Modifier.size(18.dp).graphicsLayer { rotationZ = if (isExpanded) 0f else -90f },
                        Palette.dimmed,
                    )
                }
            }
            if (isExpanded) {
                items(inFolders[folder].orEmpty(), key = { "fp:${it.id}" }) { playlist ->
                    Box(Modifier.padding(start = 20.dp)) { PlaylistRow(
                        playlist = playlist,
                        onClick = { onOpen(playlistPage(playlist.id)) },
                        onEdit = { editing = playlist },
                        onPin = { library.setPinned(playlist.id, !playlist.isPinned) },
                        onFolder = { choosingFolder = playlist },
                        onDelete = { deleting = playlist },
                    ) }
                }
            }
        }
        items(loose, key = { it.id }) { playlist -> PlaylistRow(
            playlist = playlist,
            onClick = { onOpen(playlistPage(playlist.id)) },
            onEdit = { editing = playlist },
            onPin = { library.setPinned(playlist.id, !playlist.isPinned) },
            onFolder = { choosingFolder = playlist },
            onDelete = { deleting = playlist },
        ) }
        item(key = "smart") {
            CollectionRow(stringResource(R.string.smart_playlists), stringResource(R.string.smart_playlists_detail), { onOpen(SMART) }) {
                SymbolArtwork(R.drawable.ic_wand, 52.dp)
            }
            CollectionRow(stringResource(R.string.blind_test), stringResource(R.string.blind_test_detail), { onOpen(BLIND) }) {
                SymbolArtwork(R.drawable.ic_quiz, 52.dp, Palette.second)
            }
            CollectionRow(stringResource(R.string.local_files), trackCount(localCount()), { onOpen(LOCAL) }) {
                SymbolArtwork(R.drawable.ic_folder, 52.dp)
            }
            CollectionRow(stringResource(R.string.settings), stringResource(R.string.playback_section) + " · " + stringResource(R.string.data), { onOpen(SETTINGS_PAGE) }) {
                SymbolArtwork(R.drawable.ic_settings, 52.dp, Palette.second)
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
private fun PlaylistRow(
    playlist: PlaylistSummary,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onPin: () -> Unit,
    onFolder: () -> Unit,
    onDelete: () -> Unit,
    pinnedRow: Boolean = false,
) {
    val detail = listOfNotNull(
        stringResource(R.string.pinned).takeIf { pinnedRow },
        stringResource(R.string.playlist_detail, trackCount(playlist.trackCount)),
    ).joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        PlaylistCover(playlist, 52.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Line(playlist.name, Type.body(weight = FontWeight.SemiBold))
            Line(detail, Type.caption, color = Palette.textSecondary)
        }
        PlaylistRowMenu(
            playlist = playlist,
            onEdit = onEdit,
            onPin = onPin,
            onFolder = onFolder,
            onDelete = onDelete,
        )
    }
}

@Composable
private fun localCount(): Int {
    val tracks by LocalContext.current.graph.localMusic.tracks.collectAsStateWithLifecycle()
    return tracks.size
}

/** "…" menu of a playlist in the library: edit, pin, folder, delete. */
@Composable
private fun PlaylistRowMenu(
    playlist: PlaylistSummary,
    onEdit: () -> Unit,
    onPin: () -> Unit,
    onFolder: () -> Unit,
    onDelete: () -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        ActionIcon(R.drawable.ic_more, R.string.more, tint = Palette.textSecondary) { isOpen = true }
        DropdownMenu(
            expanded = isOpen,
            onDismissRequest = { isOpen = false },
            shape = RoundedCornerShape(14.dp),
            containerColor = Palette.elevated,
        ) {
            val actions = listOf(
                MenuAction(R.string.edit_playlist) { onEdit() },
                MenuAction(if (playlist.isPinned) R.string.unpin else R.string.pin) { onPin() },
                MenuAction(if (playlist.folder == null) R.string.move_to_folder else R.string.folder) { onFolder() },
                MenuAction(R.string.delete) { onDelete() },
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
    val downloads by library.downloads.collectAsStateWithLifecycle()
    val downloaded = library.downloadedIds()
    var filter by rememberSaveable { mutableStateOf("") }
    var onlyDownloaded by rememberSaveable { mutableStateOf(false) }
    var isSelecting by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var showsMenu by remember { mutableStateOf(false) }
    var picksPlaylist by remember { mutableStateOf(false) }
    var confirmsRemove by remember { mutableStateOf(false) }

    if (tracks.isEmpty()) {
        BackBar(onBack)
        EmptyPage(R.drawable.ic_heart_outline, R.string.no_favorite, R.string.no_favorite_help)
        return
    }
    val shown = remember(tracks, filter, onlyDownloaded, downloaded) {
        val needle = TrackMatcher.normalize(filter.trim())
        tracks.filter { track ->
            (!onlyDownloaded || track.id in downloaded) &&
                (needle.isEmpty() || TrackMatcher.normalize("${track.title} ${track.artistName} ${track.albumTitle.orEmpty()}").contains(needle))
        }
    }
    val selectedTracks = tracks.filter { it.id in selected }

    if (picksPlaylist) PlaylistPicker(selectedTracks, library, onClose = { picksPlaylist = false })
    if (confirmsRemove) {
        ConfirmDialog(R.string.remove_from_favorites, R.string.remove, { confirmsRemove = false }) {
            library.removeFavorites(selectedTracks)
            selected = emptySet()
            isSelecting = false
        }
    }
    Box {
        CoverTint(tracks.firstNotNullOfOrNull { it.artworkUrl })
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBarSpace.current)) {
            item(key = "header") {
                BackBar(onBack) {
                    if (isSelecting) {
                        GlassButton(R.drawable.ic_close, R.string.close) {
                            isSelecting = false
                            selected = emptySet()
                        }
                    } else {
                        Box(Modifier.glass()) {
                            ActionIcon(R.drawable.ic_more, R.string.favorites_options, size = 20.dp) { showsMenu = true }
                            DropdownMenu(
                                expanded = showsMenu,
                                onDismissRequest = { showsMenu = false },
                                shape = RoundedCornerShape(14.dp),
                                containerColor = Palette.elevated,
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.select), style = Type.body()) },
                                    onClick = {
                                        showsMenu = false
                                        isSelecting = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.only_downloaded) + if (onlyDownloaded) "  ✓" else "",
                                            style = Type.body(),
                                        )
                                    },
                                    onClick = {
                                        showsMenu = false
                                        onlyDownloaded = !onlyDownloaded
                                    },
                                )
                                for (action in downloadListActions(tracks, downloads, library)) {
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
                                            showsMenu = false
                                            action.run()
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                LargeTitle(stringResource(R.string.favorites))
                FavoritesSearchField(filter, { filter = it.take(60) })
                if (isSelecting) {
                    Row(
                        Modifier.padding(horizontal = 16.dp).padding(top = 10.dp),
                        Arrangement.spacedBy(16.dp),
                        Alignment.CenterVertically,
                    ) {
                        Line(
                            stringResource(R.string.selection_title, selected.size),
                            Type.label(14.sp, FontWeight.SemiBold),
                            Modifier.weight(1f),
                        )
                        Text(
                            stringResource(R.string.select_all),
                            Modifier.pressable { selected = shown.map { it.id }.toSet() }.padding(4.dp),
                            Palette.accent,
                            style = Type.label(14.sp, FontWeight.SemiBold),
                        )
                        Text(
                            stringResource(R.string.select_none),
                            Modifier.pressable { selected = emptySet() }.padding(4.dp),
                            Palette.textSecondary,
                            style = Type.label(14.sp, FontWeight.SemiBold),
                        )
                    }
                    Row(
                        Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                        Arrangement.spacedBy(8.dp),
                    ) {
                        MeloButton(R.string.download_all, icon = R.drawable.ic_download, enabled = selected.isNotEmpty()) {
                            library.download(selectedTracks)
                        }
                        MeloButton(R.string.add_to_playlist, icon = R.drawable.ic_add, primary = false, enabled = selected.isNotEmpty()) {
                            picksPlaylist = true
                        }
                        MeloButton(R.string.remove_from_favorites, icon = R.drawable.ic_delete, primary = false, enabled = selected.isNotEmpty()) {
                            confirmsRemove = true
                        }
                    }
                } else {
                    PlayButtons(shown, player)
                    if (onlyDownloaded && shown.isEmpty()) {
                        Text(
                            stringResource(R.string.no_downloaded_show),
                            Modifier.padding(16.dp),
                            Palette.textSecondary,
                            style = Type.body(15.sp),
                        )
                    } else if (shown.isEmpty()) {
                        Text(
                            stringResource(R.string.no_match, filter),
                            Modifier.padding(16.dp),
                            Palette.textSecondary,
                            style = Type.body(15.sp),
                        )
                    }
                }
            }
            itemsIndexed(shown, key = { _, track -> track.id }) { index, track ->
                TrackRow(
                    track,
                    track.id == playing.track?.id,
                    onClick = {
                        if (isSelecting) {
                            selected = if (track.id in selected) selected - track.id else selected + track.id
                        } else {
                            player.play(shown, index)
                        }
                    },
                    isPlaying = playing.isPlaying,
                    isDownloaded = track.id in downloaded,
                ) {
                    if (isSelecting) SelectionMark(track.id in selected) else TrackMenu(track, player, library)
                }
            }
        }
    }
}

@Composable
private fun FavoritesSearchField(text: String, onChange: (String) -> Unit) {
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().panel().height(44.dp).padding(horizontal = 12.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_search), null, Modifier.size(18.dp), Palette.dimmed)
        Box(Modifier.weight(1f)) {
            if (text.isEmpty()) {
                Text(stringResource(R.string.filter_favorites), color = Palette.dimmed, style = Type.body(15.sp))
            }
            BasicTextField(
                value = text,
                onValueChange = onChange,
                singleLine = true,
                textStyle = Type.body(15.sp).copy(color = Palette.text),
                cursorBrush = SolidColor(Palette.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (text.isNotEmpty()) {
            Icon(
                painterResource(R.drawable.ic_close),
                stringResource(R.string.clear),
                Modifier.size(18.dp).pressable { onChange("") },
                Palette.dimmed,
            )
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
                library.download(tracks.filter { it.isDownloadable })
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

private enum class DownloadsSort { Size, Title }

/** True when the current network is not metered (Wi-Fi, Ethernet…). */
private fun Context.isOnUnmeteredNetwork(): Boolean = try {
    val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    val capabilities = manager?.getNetworkCapabilities(manager.activeNetwork)
    capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
} catch (_: RuntimeException) {
    false
}

@Composable
private fun DownloadList(library: LibraryViewModel, player: PlayerViewModel, playing: PlayerState, onBack: () -> Unit) {
    val context = LocalContext.current
    val downloads by library.downloads.collectAsStateWithLifecycle()
    val done = downloads.filter { it.status == DownloadStatus.Done }
    val ready = done.map { it.track }
    val size by produceState(0L, ready.size, downloads.size) { value = library.offlineSize() }
    val sizes by produceState<Map<String, Long>>(emptyMap(), ready.map { it.id }) { value = library.downloadSizes() }
    var wifiOnly by remember { mutableStateOf(library.wifiOnly) }
    var sortName by rememberSaveable { mutableStateOf(DownloadsSort.Size.name) }
    val sortOrder = runCatching { DownloadsSort.valueOf(sortName) }.getOrDefault(DownloadsSort.Size)
    var confirmsRemoveAll by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val graph = context.graph

    val inProgress = downloads.filter { it.status == DownloadStatus.Pending }
        .sortedWith(compareBy<DownloadItem>({ it.track.title.lowercase() }, { it.track.id }))
    val failed = downloads.filter { it.status == DownloadStatus.Failed }
        .sortedWith(compareBy<DownloadItem>({ it.track.title.lowercase() }, { it.track.id }))
    val sortedDone = remember(done, sortOrder, sizes) {
        when (sortOrder) {
            DownloadsSort.Title -> done.sortedWith(compareBy<DownloadItem>({ it.track.title.lowercase() }, { it.track.id }))
            DownloadsSort.Size -> done.sortedWith(
                compareByDescending<DownloadItem> { sizes[it.track.id] ?: 0L }
                    .thenBy { it.track.title.lowercase() }
                    .thenBy { it.track.id },
            )
        }
    }
    val sortedTracks = sortedDone.map { it.track }

    if (confirmsRemoveAll) {
        AlertDialog(
            onDismissRequest = { confirmsRemoveAll = false },
            title = { Text(stringResource(R.string.offline_remove_all_question)) },
            text = { Text(stringResource(R.string.offline_remove_all_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmsRemoveAll = false
                        scope.launch { graph.downloads.removeAll() }
                    },
                ) { Text(stringResource(R.string.offline_remove_all_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirmsRemoveAll = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    BackBar(onBack) {
        if (downloads.isNotEmpty()) {
            GlassButton(R.drawable.ic_delete, R.string.offline_remove_all) { confirmsRemoveAll = true }
        }
    }
    LazyColumn(contentPadding = PaddingValues(bottom = LocalBarSpace.current)) {
        item(key = "header") {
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
                    stringResource(R.string.space_used, Formatter.formatShortFileSize(context, size)),
                    color = Palette.textSecondary,
                    style = Type.caption,
                )
            }
            if (downloads.isNotEmpty()) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 4.dp),
                    Arrangement.spacedBy(8.dp),
                ) {
                    Chip(R.string.offline_sort_size, sortOrder == DownloadsSort.Size) { sortName = DownloadsSort.Size.name }
                    Chip(R.string.offline_sort_title, sortOrder == DownloadsSort.Title) { sortName = DownloadsSort.Title.name }
                }
            }
            if (sortedTracks.isNotEmpty()) PlayButtons(sortedTracks, player)
            if (downloads.isEmpty()) {
                Text(
                    stringResource(R.string.no_download),
                    Modifier.padding(16.dp),
                    Palette.textSecondary,
                    style = Type.body(15.sp),
                )
            }
        }
        if (inProgress.isNotEmpty()) {
            item(key = "progress:header") {
                SectionHeader(
                    stringResource(R.string.offline_section_progress),
                    Modifier.padding(top = 16.dp, bottom = 4.dp),
                )
                if (wifiOnly && !context.isOnUnmeteredNetwork()) {
                    Text(
                        stringResource(R.string.offline_waiting_wifi),
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        Palette.textSecondary,
                        style = Type.caption,
                    )
                }
            }
            items(inProgress, key = { "progress:${it.track.id}" }) { download ->
                val track = download.track
                TrackRow(
                    track,
                    track.id == playing.track?.id,
                    { player.play(listOf(track), 0) },
                    playing.isPlaying,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ActionIcon(
                            R.drawable.ic_close,
                            R.string.offline_cancel_download,
                            size = 20.dp,
                            tint = Palette.textSecondary,
                        ) { library.cancelDownload(track.id) }
                        TrackMenu(track, player, library)
                    }
                }
                StatusOf(download.status, download.progress)
            }
        }
        if (failed.isNotEmpty()) {
            item(key = "failed:header") {
                SectionHeader(
                    stringResource(R.string.offline_section_failed),
                    Modifier.padding(top = 16.dp, bottom = 4.dp),
                    action = R.string.offline_retry_all to {
                        library.download(failed.map { it.track })
                    },
                )
            }
            items(failed, key = { "failed:${it.track.id}" }) { download ->
                val track = download.track
                TrackRow(
                    track,
                    track.id == playing.track?.id,
                    { player.play(listOf(track), 0) },
                    playing.isPlaying,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ActionIcon(
                            R.drawable.ic_update,
                            R.string.offline_retry_download,
                            size = 20.dp,
                            tint = Palette.textSecondary,
                        ) { library.download(listOf(track)) }
                        TrackMenu(track, player, library)
                    }
                }
                StatusOf(download.status, download.progress)
            }
        }
        if (sortedDone.isNotEmpty()) {
            item(key = "done:header") {
                SectionHeader(
                    stringResource(R.string.offline_section_downloaded),
                    Modifier.padding(top = 16.dp, bottom = 4.dp),
                )
            }
            itemsIndexed(sortedDone, key = { _, item -> "done:${item.track.id}" }) { index, download ->
                val track = download.track
                val bytes = sizes[track.id]
                TrackRow(
                    track,
                    track.id == playing.track?.id,
                    { player.play(sortedTracks, index) },
                    playing.isPlaying,
                    isDownloaded = true,
                    note = bytes?.let { Formatter.formatShortFileSize(context, it) },
                ) {
                    TrackMenu(track, player, library)
                }
            }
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
