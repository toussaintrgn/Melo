package org.francestudent.melo.ui

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import org.francestudent.melo.R
import org.francestudent.melo.data.DecodingException
import org.francestudent.melo.data.ImportMatch
import org.francestudent.melo.data.ImportPlanner
import org.francestudent.melo.data.ImportSource
import org.francestudent.melo.model.Track
import org.francestudent.melo.model.formatDuration
import java.io.IOException

private val Found = Color(0xFF30D158)
private val Unsure = Color(0xFFFF9F0A)

/**
 * Paste, search, check, then save: nothing is added to the library before the last step.
 * A match can be replaced by hand, the destination can be an existing playlist, and the whole
 * import can be handed to the background worker.
 */
@Composable
fun ImportScreen(library: LibraryViewModel, onBack: () -> Unit) {
    val state by library.importState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var input by rememberSaveable { mutableStateOf("") }
    var pendingBackground by remember { mutableStateOf(false) }
    val close = {
        library.resetImport()
        onBack()
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (pendingBackground) {
            pendingBackground = false
            library.startBackgroundImport(input)
        }
    }
    val startBackground = {
        val needsPermission = Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            // Asked here (first background import): the reason is clear to the user.
            pendingBackground = true
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            library.startBackgroundImport(input)
        }
    }

    Column(Modifier.fillMaxSize()) {
        BackBar(close, stringResource(R.string.import_action)) { Box(Modifier.padding(horizontal = 22.dp)) }
        when (val current = state) {
            is ImportState.Input -> InputStep(
                input = input,
                error = current.error,
                onChange = { input = it },
                onStart = { library.startImport(input) },
                onBackground = startBackground,
            )
            ImportState.Reading -> Message {
                CircularProgressIndicator()
                MessageText(R.string.import_reading)
                MeloButton(R.string.cancel, primary = false) { library.resetImport() }
            }
            is ImportState.Matching -> Message {
                Text(stringResource(R.string.import_matching, current.done, current.total))
                LinearProgressIndicator(
                    progress = { current.total.toFloat().let { if (it == 0f) 0f else current.done / it } },
                    modifier = Modifier.fillMaxWidth(),
                )
                MeloButton(R.string.cancel, primary = false) { library.resetImport() }
            }
            is ImportState.Preview -> Preview(current, library, close)
            ImportState.Background -> Message {
                CircularProgressIndicator(color = Palette.accent)
                Text(
                    stringResource(R.string.import_background_running),
                    color = Palette.textSecondary,
                    style = Type.body(15.sp),
                    textAlign = TextAlign.Center,
                )
                MeloButton(R.string.close, primary = false, onClick = close)
            }
        }
    }
}

@Composable
private fun InputStep(
    input: String,
    error: Int?,
    onChange: (String) -> Unit,
    onStart: () -> Unit,
    onBackground: () -> Unit,
) {
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp).padding(bottom = LocalBarSpace.current),
        Arrangement.spacedBy(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.import_source), color = Palette.accent, style = Type.label(12.sp, FontWeight.Bold))
            Text(stringResource(R.string.import_help), color = Palette.textSecondary, style = Type.body(15.sp))
        }
        Box(Modifier.fillMaxWidth().panel(Palette.field, isFocused).padding(14.dp)) {
            val style = Type.label(13.sp)
            if (input.isEmpty()) {
                Line("https://open.spotify.com/playlist/…", style, color = Palette.textSecondary.copy(alpha = 0.6f))
            }
            BasicTextField(
                input,
                onChange,
                Modifier.fillMaxWidth().heightIn(min = 128.dp).onFocusChanged { isFocused = it.isFocused },
                textStyle = style.copy(color = Palette.text),
                maxLines = 12,
                cursorBrush = SolidColor(Palette.accent),
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ImportSource.detect(input)?.let { source ->
                Text(
                    stringResource(sourceName(source)),
                    Modifier.weight(1f),
                    color = Palette.accent,
                    style = Type.label(13.sp, FontWeight.SemiBold),
                )
            } ?: Box(Modifier.weight(1f))
            MeloButton(R.string.import_paste, primary = false) {
                val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val pasted = manager?.primaryClip?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)?.coerceToText(context)?.toString()
                if (!pasted.isNullOrBlank()) onChange(pasted)
            }
        }
        error?.let { Text(stringResource(it), color = Palette.accent, style = Type.body(15.sp)) }
        MeloButton(R.string.import_action, Modifier.fillMaxWidth(), enabled = input.isNotBlank(), onClick = onStart)
        MeloButton(
            R.string.import_background,
            Modifier.fillMaxWidth(),
            R.drawable.ic_download,
            primary = false,
            enabled = input.isNotBlank(),
            onClick = onBackground,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.import_limits_title),
                color = Palette.textSecondary,
                style = Type.label(11.sp, FontWeight.Bold),
            )
            Text(stringResource(R.string.import_limits), color = Palette.textSecondary, style = Type.body(13.sp))
        }
    }
}

/** Name of the source found in the pasted text, shown above the paste button. */
private fun sourceName(source: ImportSource): Int = when (source) {
    is ImportSource.YouTube -> R.string.import_source_youtube
    is ImportSource.Spotify -> R.string.import_source_spotify
    is ImportSource.Deezer, is ImportSource.DeezerShortLink -> R.string.import_source_deezer
    is ImportSource.AppleMusic -> R.string.import_source_apple
    is ImportSource.SoundCloud -> R.string.import_source_soundcloud
    is ImportSource.Text -> R.string.import_source_text
}

@Composable
private fun Preview(state: ImportState.Preview, library: LibraryViewModel, onDone: () -> Unit) {
    val defaultName = state.name ?: stringResource(R.string.imported_playlist)
    var name by rememberSaveable { mutableStateOf(defaultName) }
    var excluded by remember { mutableStateOf(emptySet<Int>()) }
    var targetId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showsDestinations by remember { mutableStateOf(false) }
    var existingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var replacing by remember { mutableStateOf<Int?>(null) }
    val playlists by library.playlists.collectAsStateWithLifecycle()

    val target = playlists.firstOrNull { it.id == targetId }
    LaunchedEffect(target?.id) {
        existingIds = target?.id?.let { library.playlistTrackIds(it) } ?: emptySet()
    }

    val selected = state.matches.filterIndexed { index, _ -> index !in excluded }.mapNotNull { it.track }
    val missing = ImportPlanner.missingTracks(selected, existingIds)
    val cachedCount = state.matches.count { it.fromCache }
    val foundCount = state.matches.count { it.track != null }
    val canSave = if (target == null) selected.isNotEmpty() && name.isNotBlank() else missing.isNotEmpty()

    replacing?.let { index ->
        state.matches.getOrNull(index)?.let { match ->
            ReplaceMatchDialog(index, match, library, onClose = { replacing = null })
        }
    }

    Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
        // Destination: a new playlist, or an existing one (tracks already in it are skipped).
        Box {
            Row(
                Modifier.fillMaxWidth().panel().pressable { showsDestinations = true }.padding(horizontal = 12.dp, vertical = 10.dp),
                Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(R.string.import_destination),
                        color = Palette.accent,
                        style = Type.label(11.sp, FontWeight.Bold),
                    )
                    Line(target?.name ?: stringResource(R.string.import_new_playlist), Type.body(weight = FontWeight.SemiBold))
                }
                Icon(painterResource(R.drawable.ic_down), null, Modifier.size(18.dp), Palette.dimmed)
            }
            DropdownMenu(
                expanded = showsDestinations,
                onDismissRequest = { showsDestinations = false },
                shape = RoundedCornerShape(14.dp),
                containerColor = Palette.elevated,
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.import_new_playlist), style = Type.body()) },
                    onClick = {
                        targetId = null
                        showsDestinations = false
                    },
                )
                for (playlist in playlists) {
                    DropdownMenuItem(
                        text = { Text(playlist.name, style = Type.body()) },
                        onClick = {
                            targetId = playlist.id
                            showsDestinations = false
                        },
                    )
                }
            }
        }
        if (target == null) {
            BasicTextField(
                name,
                { name = it.take(100) },
                Modifier.fillMaxWidth().panel(Palette.field).padding(10.dp),
                textStyle = Type.body(weight = FontWeight.SemiBold).copy(color = Palette.text),
                singleLine = true,
                cursorBrush = SolidColor(Palette.accent),
            )
        }
        Text(
            stringResource(R.string.import_selected_count, foundCount, state.matches.size, selected.size),
            color = Palette.textSecondary,
            style = Type.caption,
        )
        if (cachedCount > 0) {
            Text(
                stringResource(R.string.import_cached, cachedCount),
                color = Palette.textSecondary,
                style = Type.caption2,
            )
        }
        SaveImportButton(
            text = when {
                target == null -> stringResource(R.string.import_save_create, selected.size)
                else -> {
                    val skipped = selected.size - missing.size
                    if (skipped > 0) {
                        stringResource(R.string.import_save_add_skipped, missing.size, skipped)
                    } else {
                        stringResource(R.string.import_save_add, missing.size)
                    }
                }
            },
            enabled = canSave,
        ) {
            library.saveImported(name, selected, target?.id, state.sourceLink, onDone)
        }
    }
    LazyColumn(contentPadding = PaddingValues(bottom = LocalBarSpace.current)) {
        itemsIndexed(state.matches) { index, match ->
            MatchRow(
                match = match,
                isSelected = index !in excluded,
                onToggle = {
                    excluded = if (index in excluded) excluded - index else excluded + index
                },
                onChange = { replacing = index },
            )
        }
    }
}

/** Filled button with a formatted label (the label depends on the destination and the selection). */
@Composable
private fun SaveImportButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(0.97f, enabled, onClick)
            .alpha(if (enabled) 1f else 0.5f)
            .background(Palette.fill)
            .border(1.dp, Palette.outline)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        Line(text, Type.label(17.sp, FontWeight.Bold), color = Palette.text)
    }
}

/** What was asked, then what was found: green when sure, orange when it should be checked. */
@Composable
private fun MatchRow(match: ImportMatch, isSelected: Boolean, onToggle: () -> Unit, onChange: () -> Unit) {
    val track = match.track
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = track != null, onClick = onToggle)
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Artwork(track?.artworkUrl, 44.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Line(match.wanted.title, Type.body(15.sp, FontWeight.SemiBold))
            if (match.wanted.artist.isNotEmpty()) {
                Line(match.wanted.artist, Type.caption2, color = Palette.textSecondary)
            }
            when {
                track == null -> Line(
                    "× " + stringResource(if (match.failed) R.string.import_network_error else R.string.import_missing),
                    Type.caption2,
                    color = Palette.accent,
                )
                match.isUnsure -> Line("? ${track.title} · ${track.artistName}", Type.caption2, color = Unsure)
                else -> Line("→ ${track.title} · ${track.artistName}", Type.caption2, color = Found)
            }
        }
        if (track != null) {
            Checkbox(
                isSelected,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(checkedColor = Palette.fill, checkmarkColor = Palette.onFill),
            )
        }
        ActionIcon(
            if (match.isUnsure || track == null) R.drawable.ic_search else R.drawable.ic_edit,
            R.string.import_choose_other,
            tint = if (track != null && !match.isUnsure) Palette.textSecondary else Palette.accent,
            onClick = onChange,
        )
    }
}

/** Manual choice of the YouTube Music track for one imported row. */
@Composable
private fun ReplaceMatchDialog(index: Int, match: ImportMatch, library: LibraryViewModel, onClose: () -> Unit) {
    var query by rememberSaveable { mutableStateOf(match.wanted.searchQuery) }
    var debounced by remember { mutableStateOf(query) }
    var results by remember { mutableStateOf<List<Track>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(query) {
        if (debounced == query) return@LaunchedEffect
        delay(350)
        debounced = query
    }
    LaunchedEffect(index, debounced, attempt) {
        failed = false
        results = null
        try {
            results = library.importCandidates(index, debounced)
        } catch (_: IOException) {
            failed = true
        } catch (_: DecodingException) {
            failed = true
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.import_replace_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.import_searched, match.wanted.searchQuery),
                    color = Palette.textSecondary,
                    style = Type.caption,
                    maxLines = 2,
                )
                Row(
                    Modifier.fillMaxWidth().panel(Palette.field).padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (query.isEmpty()) {
                        Text(
                            stringResource(R.string.import_other_search),
                            color = Palette.textSecondary.copy(alpha = 0.6f),
                            style = Type.body(15.sp),
                        )
                    }
                    BasicTextField(
                        query,
                        { query = it.take(100) },
                        Modifier.weight(1f),
                        textStyle = Type.body(15.sp).copy(color = Palette.text),
                        singleLine = true,
                        cursorBrush = SolidColor(Palette.accent),
                    )
                }
                val list = results
                when {
                    failed -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.import_search_failed), color = Palette.accent, style = Type.caption)
                        MeloButton(R.string.retry, primary = false) { attempt += 1 }
                    }
                    list == null -> Box(Modifier.fillMaxWidth().height(120.dp), Alignment.Center) {
                        CircularProgressIndicator(color = Palette.accent)
                    }
                    list.isEmpty() -> Box(Modifier.fillMaxWidth().height(80.dp), Alignment.Center) {
                        Text(stringResource(R.string.import_no_result), color = Palette.textSecondary, style = Type.body(15.sp))
                    }
                    else -> LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        itemsIndexed(list, key = { _, track -> track.id }) { _, track ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        library.replaceMatch(index, track)
                                        onClose()
                                    }
                                    .padding(vertical = 6.dp),
                                Arrangement.spacedBy(12.dp),
                                Alignment.CenterVertically,
                            ) {
                                Artwork(track.artworkUrl, 44.dp)
                                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                                    Line(track.title, Type.body(15.sp, FontWeight.SemiBold))
                                    val detail = listOfNotNull(
                                        track.artistName.ifEmpty { null },
                                        track.durationSeconds?.let { formatDuration(it.toLong()) },
                                    ).joinToString(" · ")
                                    Line(detail, Type.caption2, color = Palette.textSecondary)
                                }
                                if (track.id == match.track?.id) {
                                    Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), Palette.accent)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
