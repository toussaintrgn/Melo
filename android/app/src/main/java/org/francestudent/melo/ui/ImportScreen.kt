package org.francestudent.melo.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.francestudent.melo.R
import org.francestudent.melo.data.ImportMatch

private val Found = Color(0xFF30D158)
private val Unsure = Color(0xFFFF9F0A)

/** Paste, search, check, then save: nothing is added to the library before the last step. */
@Composable
fun ImportScreen(library: LibraryViewModel, onBack: () -> Unit) {
    val state by library.importState.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    val close = {
        library.resetImport()
        onBack()
    }

    Column(Modifier.fillMaxSize()) {
        BackBar(close, stringResource(R.string.import_action)) { Box(Modifier.padding(horizontal = 22.dp)) }
        when (val current = state) {
            is ImportState.Input -> InputStep(input, current.error, { input = it }) { library.startImport(input) }
            ImportState.Reading -> Message {
                CircularProgressIndicator()
                MessageText(R.string.import_reading)
            }
            is ImportState.Matching -> Message {
                Text(stringResource(R.string.import_matching, current.done, current.total))
                LinearProgressIndicator(
                    progress = { current.done.toFloat() / current.total },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            is ImportState.Preview -> Preview(current, library, close)
        }
    }
}

@Composable
private fun InputStep(input: String, error: Int?, onChange: (String) -> Unit, onStart: () -> Unit) {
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
        error?.let { Text(stringResource(it), color = Palette.accent, style = Type.body(15.sp)) }
        MeloButton(R.string.import_action, Modifier.fillMaxWidth(), enabled = input.isNotBlank(), onClick = onStart)
    }
}

@Composable
private fun Preview(state: ImportState.Preview, library: LibraryViewModel, onDone: () -> Unit) {
    val defaultName = state.name ?: stringResource(R.string.imported_playlist)
    var name by rememberSaveable { mutableStateOf(defaultName) }
    var excluded by remember { mutableStateOf(emptySet<Int>()) }
    val selected = state.matches.filterIndexed { index, _ -> index !in excluded }.mapNotNull { it.track }

    Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
        BasicTextField(
            name,
            { name = it.take(100) },
            Modifier.fillMaxWidth().panel(Palette.field).padding(10.dp),
            textStyle = Type.body(weight = FontWeight.SemiBold).copy(color = Palette.text),
            singleLine = true,
            cursorBrush = SolidColor(Palette.accent),
        )
        Text(
            stringResource(R.string.import_found, state.matches.count { it.track != null }, state.matches.size),
            color = Palette.textSecondary,
            style = Type.caption,
        )
        MeloButton(
            R.string.save,
            Modifier.fillMaxWidth(),
            enabled = selected.isNotEmpty() && name.isNotBlank(),
        ) {
            library.createPlaylist(name.trim(), selected)
            onDone()
        }
    }
    LazyColumn(contentPadding = PaddingValues(bottom = LocalBarSpace.current)) {
        itemsIndexed(state.matches) { index, match ->
            MatchRow(match, isSelected = index !in excluded) {
                excluded = if (index in excluded) excluded - index else excluded + index
            }
        }
    }
}

/** What was asked, then what was found: green when sure, orange when it should be checked. */
@Composable
private fun MatchRow(match: ImportMatch, isSelected: Boolean, onToggle: () -> Unit) {
    val track = match.track
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = track != null, onClick = onToggle)
            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Artwork(track?.artworkUrl, 44.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Line(match.wanted.searchQuery, Type.body(15.sp, FontWeight.SemiBold))
            when {
                track == null -> Line("× " + stringResource(R.string.import_missing), Type.caption2, color = Palette.accent)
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
    }
}
