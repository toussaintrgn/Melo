package org.francestudent.melo.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.francestudent.melo.R
import org.francestudent.melo.data.LibraryOrder
import org.francestudent.melo.data.PlaylistItem
import org.francestudent.melo.data.PlaylistSummary
import org.francestudent.melo.data.PlaylistTools
import org.francestudent.melo.data.folders
import org.francestudent.melo.graph
import org.francestudent.melo.model.Track
import org.francestudent.melo.playback.PlayerState
import org.francestudent.melo.playback.PlayerViewModel
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

private const val ROW_HEIGHT = 56

@StringRes
fun PlaylistTools.SortOrder.label(): Int = when (this) {
    PlaylistTools.SortOrder.Custom -> R.string.order_custom
    PlaylistTools.SortOrder.Title -> R.string.order_title
    PlaylistTools.SortOrder.Artist -> R.string.order_artist
    PlaylistTools.SortOrder.Duration -> R.string.order_duration
    PlaylistTools.SortOrder.RecentlyAdded -> R.string.order_recently_added
}

@StringRes
fun LibraryOrder.label(): Int = when (this) {
    LibraryOrder.Recent -> R.string.order_recent
    LibraryOrder.Created -> R.string.order_created
    LibraryOrder.Name -> R.string.order_name
    LibraryOrder.TrackCount -> R.string.order_count
}

/** A playlist of the library: search, sort, drag to reorder, selection, export, edit. */
@Composable
fun PlaylistPage(
    id: Long,
    library: LibraryViewModel,
    player: PlayerViewModel,
    playing: PlayerState,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val items by remember(id) { library.playlistItems(id) }.collectAsStateWithLifecycle(emptyList())
    val playlists by library.playlists.collectAsStateWithLifecycle()
    val playlist = playlists.firstOrNull { it.id == id }
    val name = playlist?.name.orEmpty()
    val covers = playlist?.coverPath?.let { listOf(it) } ?: playlist?.artworkUrls.orEmpty()
    val tracks = items.map { it.track }
    val downloaded = library.downloadedIds()
    val downloads by library.downloads.collectAsStateWithLifecycle()
    val syncState by library.syncState.collectAsStateWithLifecycle()

    var filter by rememberSaveable(id) { mutableStateOf("") }
    var onlyDownloaded by rememberSaveable(id) { mutableStateOf(false) }
    var sortName by rememberSaveable(id) { mutableStateOf(PlaylistTools.SortOrder.Custom.name) }
    val sortOrder = runCatching { PlaylistTools.SortOrder.valueOf(sortName) }.getOrDefault(PlaylistTools.SortOrder.Custom)
    var isSelecting by rememberSaveable(id) { mutableStateOf(false) }
    var selected by remember(id) { mutableStateOf(setOf<Long>()) }
    var isEditing by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }
    var isReordering by rememberSaveable(id) { mutableStateOf(false) }
    var showsFolders by remember { mutableStateOf(false) }
    var showsExport by remember { mutableStateOf(false) }
    var removesDuplicates by remember { mutableStateOf<Int?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var picksPlaylist by remember { mutableStateOf(false) }
    var confirmsRemoval by remember { mutableStateOf(false) }
    var isMenuOpen by remember { mutableStateOf(false) }
    var duplicateCount by remember(id) { mutableStateOf(0) }

    val shown = remember(items, sortOrder, filter, onlyDownloaded, downloaded) {
        val rows = items.mapIndexed { index, item -> PlaylistTools.Row(index, item.track, item.addedAt) }
        PlaylistTools.arrange(rows, sortOrder, filter).mapIndexed { _, row -> items[row.index] }
            .filter { !onlyDownloaded || it.track.id in downloaded }
    }
    val shownTracks = shown.map { it.track }
    val selectedTracks = items.filter { it.entryId in selected }.map { it.track }

    androidx.compose.runtime.LaunchedEffect(items) {
        library.duplicateCount(id) { duplicateCount = it }
    }
    androidx.compose.runtime.LaunchedEffect(syncState) {
        when (val state = syncState) {
            is SyncState.Finished -> if (state.playlistId == id) {
                notice = if (state.added > 0) {
                    resources.getString(R.string.import_sync_done, state.added)
                } else {
                    resources.getString(R.string.import_sync_none)
                }
                library.clearSyncState()
            }
            is SyncState.Failed -> if (state.playlistId == id) {
                notice = resources.getString(state.error)
                library.clearSyncState()
            }
            else -> Unit
        }
    }

    fun export(format: PlaylistTools.ExportFormat) {
        showsExport = false
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                try {
                    val directory = File(context.cacheDir, "exports").apply { mkdirs() }
                    val target = File(directory, PlaylistTools.fileName(name, format))
                    target.writeText(PlaylistTools.export(tracks, format))
                    target
                } catch (_: IOException) {
                    null
                }
            }
            if (file == null) {
                notice = resources.getString(R.string.export_failed)
            } else {
                context.shareFile(file, if (format == PlaylistTools.ExportFormat.Csv) "text/csv" else "text/plain")
            }
        }
    }

    if (isEditing && playlist != null) {
        PlaylistEditDialog(playlist, library, onClose = { isEditing = false })
    }
    if (isDeleting) {
        ConfirmDialog(R.string.delete_playlist, R.string.delete, { isDeleting = false }) {
            library.deletePlaylist(id)
            onBack()
        }
    }
    removesDuplicates?.let { count ->
        AlertDialog(
            onDismissRequest = { removesDuplicates = null },
            title = { Text(stringResource(R.string.duplicates_removed_title)) },
            text = { Text(stringResource(R.string.duplicates_removed_message, count)) },
            confirmButton = {
                TextButton(onClick = {
                    removesDuplicates = null
                    library.removeDuplicates(id) { removed ->
                        notice = resources.getString(R.string.duplicates_removed_message, removed)
                    }
                }) { Text(stringResource(R.string.remove)) }
            },
            dismissButton = { TextButton(onClick = { removesDuplicates = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    notice?.let { message ->
        AlertDialog(
            onDismissRequest = { notice = null },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { notice = null }) { Text(stringResource(R.string.close)) } },
        )
    }
    if (showsFolders) {
        FolderDialog(folders(playlists), playlist?.folder, onClose = { showsFolders = false }) { folder ->
            library.setFolder(id, folder)
            showsFolders = false
        }
    }
    if (confirmsRemoval) {
        ConfirmDialog(R.string.remove_from_playlist, R.string.remove, { confirmsRemoval = false }) {
            library.removeEntries(id, selected)
            selected = emptySet()
            isSelecting = false
        }
    }
    if (showsExport) {
        AlertDialog(
            onDismissRequest = { showsExport = false },
            title = { Text(stringResource(R.string.export)) },
            text = {
                Column {
                    for ((label, format) in listOf(
                        R.string.export_text to PlaylistTools.ExportFormat.Text,
                        R.string.export_csv to PlaylistTools.ExportFormat.Csv,
                        R.string.export_youtube to PlaylistTools.ExportFormat.YouTubeMusic,
                    )) {
                        Text(
                            stringResource(label),
                            Modifier.fillMaxWidth().pressable { export(format) }.padding(vertical = 12.dp),
                            Palette.text,
                            style = Type.body(),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showsExport = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (picksPlaylist) PlaylistPicker(selectedTracks, library, suggestedName = name, onClose = { picksPlaylist = false })

    Box {
        CoverTint(playlist?.coverPath ?: playlist?.artworkUrls?.firstOrNull())
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBarSpace.current)) {
            item(key = "header") {
                BackBar(onBack) {
                    if (isSelecting) {
                        GlassButton(R.drawable.ic_close, R.string.close) {
                            isSelecting = false
                            selected = emptySet()
                        }
                    } else {
                        Box(Modifier.glass()) {
                            ActionIcon(R.drawable.ic_more, R.string.playlist_options, size = 20.dp) { isMenuOpen = true }
                            DropdownMenu(
                                expanded = isMenuOpen,
                                onDismissRequest = { isMenuOpen = false },
                                shape = RoundedCornerShape(14.dp),
                                containerColor = Palette.elevated,
                            ) {
                                val actions = buildList {
                                    add(MenuAction(R.string.edit_playlist) { isEditing = true })
                                    val pinned = playlist?.isPinned == true
                                    add(MenuAction(if (pinned) R.string.unpin else R.string.pin) { library.setPinned(id, !pinned) })
                                    add(MenuAction(if (playlist?.folder == null) R.string.move_to_folder else R.string.leave_folder) {
                                        if (playlist?.folder == null) showsFolders = true else library.setFolder(id, null)
                                    })
                                    if (playlist?.folder != null) add(MenuAction(R.string.folder) { showsFolders = true })
                                    add(MenuAction(R.string.select) { isSelecting = true })
                                    if (sortOrder == PlaylistTools.SortOrder.Custom && filter.isBlank() && !onlyDownloaded && items.size > 1) {
                                        add(MenuAction(R.string.reorder) { isReordering = true })
                                    }
                                    if (duplicateCount > 0) {
                                        add(MenuAction(R.string.remove_duplicates_count, listOf(duplicateCount)) { removesDuplicates = duplicateCount })
                                    } else {
                                        add(MenuAction(R.string.no_duplicates) { notice = resources.getString(R.string.no_duplicates) })
                                    }
                                    add(MenuAction(R.string.export) { showsExport = true })
                                    if (!playlist?.sourceLink.isNullOrBlank()) {
                                        val running = syncState is SyncState.Running && (syncState as SyncState.Running).playlistId == id
                                        add(MenuAction(R.string.import_sync) { if (!running) library.syncPlaylist(id) })
                                    }
                                    add(
                                        MenuAction(
                                            if (onlyDownloaded) R.string.offline_only_downloaded_active else R.string.only_downloaded,
                                        ) { onlyDownloaded = !onlyDownloaded },
                                    )
                                    addAll(downloadListActions(tracks, downloads, library))
                                    add(MenuAction(R.string.add_to_queue) { player.addToQueue(tracks) })
                                    add(MenuAction(R.string.delete) { isDeleting = true })
                                }
                                for (action in actions) {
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
                                            isMenuOpen = false
                                            action.run()
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                PlaylistHeader(
                    name,
                    covers,
                    tracks,
                    player,
                    library,
                    playing,
                    subtitle = {
                        playlist?.details?.takeIf { it.isNotBlank() }?.let {
                            Text(it, color = Palette.textSecondary, style = Type.body(15.sp))
                        }
                    },
                )
                if (items.isNotEmpty()) {
                    PlaylistSearchField(filter, { filter = it.take(60) })
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 8.dp),
                        Arrangement.spacedBy(8.dp),
                    ) {
                        for (order in PlaylistTools.SortOrder.values()) {
                            Chip(0, sortOrder == order, {
                                sortName = order.name
                                if (order != PlaylistTools.SortOrder.Custom) isReordering = false
                            }, title = stringResource(order.label()))
                        }
                    }
                }
                if (isReordering) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp),
                        Arrangement.spacedBy(10.dp),
                        Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_drag), null, Modifier.size(18.dp), Palette.dimmed)
                        Text(
                            stringResource(R.string.reorder),
                            Modifier.weight(1f),
                            color = Palette.textSecondary,
                            style = Type.caption,
                        )
                        Text(
                            stringResource(R.string.finish),
                            Modifier.pressable { isReordering = false }.padding(6.dp),
                            Palette.accent,
                            style = Type.label(15.sp, FontWeight.SemiBold),
                        )
                    }
                }
                if (isSelecting) {
                    Column(Modifier.padding(horizontal = 16.dp).padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Line(
                                stringResource(R.string.selection_title, selected.size),
                                Type.label(14.sp, FontWeight.SemiBold),
                                Modifier.weight(1f),
                            )
                            Text(
                                stringResource(R.string.select_all),
                                Modifier.pressable { selected = shown.map { it.entryId }.toSet() }.padding(4.dp),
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
                            Modifier.horizontalScroll(rememberScrollState()),
                            Arrangement.spacedBy(8.dp),
                        ) {
                            MeloButton(R.string.download_all, icon = R.drawable.ic_download, enabled = selected.isNotEmpty()) {
                                library.download(selectedTracks)
                            }
                            MeloButton(
                                R.string.add_to_playlist,
                                icon = R.drawable.ic_add,
                                primary = false,
                                enabled = selected.isNotEmpty(),
                            ) { picksPlaylist = true }
                            MeloButton(
                                R.string.remove_from_playlist,
                                icon = R.drawable.ic_delete,
                                primary = false,
                                enabled = selected.isNotEmpty(),
                            ) { confirmsRemoval = true }
                        }
                    }
                }
                if (items.isEmpty()) {
                    Text(
                        stringResource(R.string.playlist_empty_help),
                        Modifier.padding(16.dp),
                        Palette.textSecondary,
                        style = Type.body(15.sp),
                    )
                } else if (shown.isEmpty()) {
                    Text(
                        if (onlyDownloaded) stringResource(R.string.no_downloaded_show) else stringResource(R.string.no_match, filter),
                        Modifier.padding(16.dp),
                        Palette.textSecondary,
                        style = Type.body(15.sp),
                    )
                }
            }
            val runningSync = (syncState as? SyncState.Running)?.takeIf { it.playlistId == id }
            if (runningSync != null) {
                item(key = "sync") {
                    Column(
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().panel().padding(14.dp),
                        Arrangement.spacedBy(8.dp),
                    ) {
                        Text(stringResource(R.string.import_sync_running, runningSync.name), style = Type.body(15.sp))
                        if (runningSync.total > 0) {
                            LinearProgressIndicator(
                                progress = { runningSync.done.toFloat() / runningSync.total },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
            itemsIndexed(shown, key = { _, item -> item.entryId }) { index, item ->
                val track = item.track
                if (isReordering) {
                    ReorderRow(
                        item = item,
                        index = index,
                        items = shown,
                        onMove = { from, to -> library.moveEntryTo(id, from, to) },
                    )
                } else {
                    TrackRow(
                        track,
                        track.id == playing.track?.id,
                        onClick = {
                            if (isSelecting) {
                                selected = if (item.entryId in selected) selected - item.entryId else selected + item.entryId
                            } else {
                                player.play(shownTracks, index)
                            }
                        },
                        isPlaying = playing.isPlaying,
                        isDownloaded = track.id in downloaded,
                    ) {
                        if (isSelecting) {
                            SelectionMark(item.entryId in selected)
                        } else {
                            val extras = listOf(MenuAction(R.string.remove_from_playlist) { library.removeEntry(item.entryId) })
                            TrackMenu(track, player, library, extras)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistSearchField(text: String, onChange: (String) -> Unit) {
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().panel().height(44.dp).padding(horizontal = 12.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_search), null, Modifier.size(18.dp), Palette.dimmed)
        Box(Modifier.weight(1f)) {
            if (text.isEmpty()) {
                Text(stringResource(R.string.search_in_playlist), color = Palette.dimmed, style = Type.body(15.sp))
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

/** Drag handle: move the row up or down and drop it on the target position. */
@Composable
private fun ReorderRow(item: PlaylistItem, index: Int, items: List<PlaylistItem>, onMove: (Long, Long) -> Unit) {
    val rowHeightPx = with(LocalDensity.current) { ROW_HEIGHT.dp.toPx() }
    var offset by remember(item.entryId) { mutableFloatStateOf(0f) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT.dp)
            .graphicsLayer { translationY = offset }
            .zIndex(if (offset != 0f) 1f else 0f)
            .background(if (offset != 0f) Palette.elevated else Color.Transparent)
            .padding(horizontal = 16.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(R.drawable.ic_drag),
            stringResource(R.string.reorder),
            Modifier
                .size(36.dp)
                .pointerInput(item.entryId, items) {
                    detectDragGestures(
                        onDragStart = { offset = 0f },
                        onDragCancel = { offset = 0f },
                        onDragEnd = {
                            val shift = (offset / rowHeightPx).roundToInt()
                            val target = items.getOrNull((index + shift).coerceIn(0, items.lastIndex))
                            if (shift != 0 && target != null && target.entryId != item.entryId) {
                                onMove(item.entryId, target.entryId)
                            }
                            offset = 0f
                        },
                    ) { change, dragAmount ->
                        change.consume()
                        val limit = items.lastIndex * rowHeightPx
                        offset = (offset + dragAmount.y).coerceIn(-index * rowHeightPx, limit - index * rowHeightPx)
                    }
                },
            Palette.dimmed,
        )
        Artwork(item.track.artworkUrl, 40.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Line(item.track.title, Type.body(weight = FontWeight.Medium))
            Line(item.track.artistName, Type.caption, color = Palette.textSecondary)
        }
    }
}

@Composable
fun SelectionMark(isSelected: Boolean) {
    Box(
        Modifier
            .size(24.dp)
            .background(if (isSelected) Palette.fill else Color.Transparent, RoundedCornerShape(6.dp)),
        Alignment.Center,
    ) {
        if (isSelected) {
            Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp), Palette.onFill)
        } else {
            Box(Modifier.size(22.dp).panel(fill = Color.Transparent))
        }
    }
}

/** Edit the name, the description, the folder and the cover of a playlist. */
@Composable
fun PlaylistEditDialog(playlist: PlaylistSummary, library: LibraryViewModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val graph = LocalContext.current.graph
    var name by rememberSaveable { mutableStateOf(playlist.name) }
    var details by rememberSaveable { mutableStateOf(playlist.details.orEmpty()) }
    var folder by rememberSaveable { mutableStateOf(playlist.folder.orEmpty()) }
    var cover by remember { mutableStateOf(playlist.coverPath) }
    var autoDownload by rememberSaveable { mutableStateOf(playlist.autoDownload) }
    var coverFailed by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = library.saveCover(uri, playlist.uuid)
                if (saved == null) {
                    coverFailed = true
                } else {
                    coverFailed = false
                    cover = saved
                }
            }
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.edit_playlist)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(cover, 72.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            stringResource(R.string.choose_image),
                            Modifier.pressable { picker.launch(arrayOf("image/*")) }.padding(vertical = 4.dp),
                            Palette.accent,
                            style = Type.label(15.sp, FontWeight.SemiBold),
                        )
                        if (cover != null) {
                            Text(
                                stringResource(R.string.remove_image),
                                Modifier.pressable { cover = null }.padding(vertical = 4.dp),
                                Palette.textSecondary,
                                style = Type.label(15.sp, FontWeight.SemiBold),
                            )
                        }
                        if (coverFailed) {
                            Text(stringResource(R.string.image_failed), color = Palette.accent, style = Type.caption)
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(100) },
                    label = { Text(stringResource(R.string.name)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it.take(500) },
                    label = { Text(stringResource(R.string.description)) },
                )
                OutlinedTextField(
                    value = folder,
                    onValueChange = { folder = it.take(60) },
                    label = { Text(stringResource(R.string.folder)) },
                    singleLine = true,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.offline_auto_download),
                        Modifier.weight(1f),
                        style = Type.body(15.sp),
                    )
                    Switch(
                        checked = autoDownload,
                        onCheckedChange = { autoDownload = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Palette.onFill, checkedTrackColor = Palette.fill),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    library.updatePlaylist(playlist.id, name, details, folder, cover, playlist.coverPath)
                    if (autoDownload != playlist.autoDownload) {
                        val enabled = autoDownload
                        scope.launch {
                            graph.library.setAutoDownload(playlist.id, enabled)
                            if (enabled) graph.downloads.syncAutoDownload(playlist.id)
                        }
                    }
                    onClose()
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Folder chooser: none, an existing folder or a new one. */
@Composable
fun FolderDialog(folders: List<String>, current: String?, onClose: () -> Unit, onPick: (String?) -> Unit) {
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        NameDialog(R.string.new_folder, "", { creating = false }) { onPick(it) }
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.folder)) },
        text = {
            LazyColumn {
                item(key = "none") {
                    FolderOption(stringResource(R.string.no_folder), current == null) { onPick(null) }
                }
                items(folders, key = { it }) { folder ->
                    FolderOption(folder, current == folder) { onPick(folder) }
                }
                item(key = "new") {
                    FolderOption(stringResource(R.string.new_folder), false) { creating = true }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun FolderOption(text: String, isSelected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressable(onClick = onClick).padding(vertical = 12.dp),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_folder), null, Modifier.size(18.dp), if (isSelected) Palette.accent else Palette.dimmed)
        Text(text, color = if (isSelected) Palette.accent else Palette.text, style = Type.body())
    }
}

/** Track list of a playlist, read once (used by the blind test before it starts). */
suspend fun LibraryViewModel.playlistTracksOnce(id: Long): List<Track> = playlistItems(id).first().map { it.track }
