package org.francestudent.melo.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.francestudent.melo.R
import org.francestudent.melo.data.ListenBrainzStore
import org.francestudent.melo.data.MatchCache
import org.francestudent.melo.data.MeloBackupManager
import org.francestudent.melo.graph
import org.francestudent.melo.playback.PlayerViewModel
import java.io.File
import java.text.DecimalFormat
import java.io.IOException
import kotlin.math.roundToInt

/** Settings tab, in the same order as iOS: preview, theme, icon, colors, playback, data, then the rarer pages. */
@Composable
fun SettingsPage(library: LibraryViewModel, player: PlayerViewModel? = null) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val graph = context.graph
    val scope = rememberCoroutineScope()
    val prefs by graph.playback.state.collectAsStateWithLifecycle()
    val blockedTracks by graph.blocklist.trackIDs.collectAsStateWithLifecycle()
    val blockedArtists by graph.blocklist.artists.collectAsStateWithLifecycle()
    var notice by remember { mutableStateOf<String?>(null) }
    var isWorking by remember { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    val brainz = remember { ListenBrainzStore.get(context) }
    val brainzState by brainz.state.collectAsStateWithLifecycle()

    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            isWorking = true
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    } catch (_: IOException) {
                        null
                    } catch (_: SecurityException) {
                        null
                    }
                }
                if (text == null) {
                    notice = resources.getString(R.string.restore_failed, "")
                } else {
                    try {
                        val summary = library.restoreBackup(text)
                        Appearance.reload(context)
                        graph.downloads.syncAllAutoDownloads()
                        notice = resources.getString(
                            R.string.restore_done,
                            summary.playlists,
                            summary.favorites,
                            summary.plays,
                        )
                    } catch (error: Exception) {
                        notice = resources.getString(R.string.restore_failed, error.message ?: error.javaClass.simpleName)
                    }
                }
                isWorking = false
            }
        }
    }

    fun createBackup() {
        isWorking = true
        scope.launch {
            try {
                val now = System.currentTimeMillis()
                val text = library.createBackup(now)
                val file = withContext(Dispatchers.IO) {
                    val directory = File(context.cacheDir, "shared").apply { mkdirs() }
                    val target = File(directory, MeloBackupManager.fileName(now))
                    target.writeText(text)
                    target
                }
                context.shareFile(file, "application/json")
            } catch (error: Exception) {
                notice = resources.getString(R.string.backup_failed, error.message ?: error.javaClass.simpleName)
            }
            isWorking = false
        }
    }

    notice?.let { message ->
        AlertDialog(
            onDismissRequest = { notice = null },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { notice = null }) { Text(stringResource(R.string.close)) } },
        )
    }

    BackHandler(enabled = page != null) { page = null }
    when (page) {
        "advanced" -> { AdvancedPage(onBack = { page = null }); return }
        "themes" -> { ThemesPage(onBack = { page = null }); return }
        "recap" -> { RecapScreen(onBack = { page = null }, player = player); return }
        "listenbrainz" -> { ListenBrainzScreen(onBack = { page = null }); return }
        "about" -> { AboutPage(onBack = { page = null }); return }
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBarSpace.current + 16.dp)) {
            item(key = "title") { LargeTitle(stringResource(R.string.settings)) }
            item(key = "preview") { AppearancePreview() }
            item(key = "skins") {
                ThemeSection(stringResource(R.string.theme_title))
                SkinPickerGrid(Modifier.padding(horizontal = 16.dp))
            }
            item(key = "mine") {
                CollectionRow(stringResource(R.string.theme_mine), activeThemeName(), { page = "themes" }) {
                    SymbolArtwork(R.drawable.ic_edit, 52.dp)
                }
            }
            item(key = "auto") { AutoThemeSection() }
            item(key = "icon") {
                ThemeSection(stringResource(R.string.theme_icon))
                AppIconSection()
            }
            item(key = "colors") {
                ThemeSection(stringResource(R.string.theme_section_colors))
                ThemePanel {
                    ModeSelector()
                    Spacer(Modifier.height(6.dp))
                    AccentPicker()
                }
            }
            item(key = "playback") {
                SectionHeader(stringResource(R.string.playback_section), Modifier.padding(top = 8.dp, bottom = 8.dp))
                Column(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().panel().padding(16.dp),
                    Arrangement.spacedBy(12.dp),
                ) {
                    SettingSwitch(R.string.normalize_volume, prefs.normalizeVolume) { value ->
                        graph.playback.update { it.copy(normalizeVolume = value) }
                    }
                    NoteText(stringResource(R.string.normalize_note))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.fade_between), Modifier.weight(1f), style = Type.body(16.sp))
                        Text(
                            if (prefs.fadeDuration <= 0f) {
                                stringResource(R.string.disabled)
                            } else {
                                stringResource(R.string.seconds_short, prefs.fadeDuration.roundToInt())
                            },
                            color = Palette.accent,
                            style = Type.label(15.sp, FontWeight.SemiBold),
                        )
                    }
                    Slider(
                        value = prefs.fadeDuration,
                        onValueChange = { value ->
                            graph.playback.update { it.copy(fadeDuration = value.roundToInt().toFloat()) }
                        },
                        valueRange = 0f..12f,
                        steps = 11,
                        colors = SliderDefaults.colors(
                            thumbColor = Palette.accent,
                            activeTrackColor = Palette.accent,
                            inactiveTrackColor = Palette.outline,
                        ),
                    )
                    SettingSwitch(R.string.overlap_tracks, prefs.overlapsTracks, enabled = prefs.fadeDuration > 0f) { value ->
                        graph.playback.update { it.copy(overlapsTracks = value) }
                    }
                    SettingSwitch(R.string.show_video_clips, prefs.showsVideoClips) { value ->
                        graph.playback.update { it.copy(showsVideoClips = value) }
                    }
                    NoteText(stringResource(R.string.clips_note))
                    if (player != null) {
                        SpeedSetting(player)
                    }
                }
            }
            item(key = "data") {
                SectionHeader(stringResource(R.string.data), Modifier.padding(top = 24.dp, bottom = 8.dp))
                Column(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().panel().padding(16.dp),
                    Arrangement.spacedBy(12.dp),
                ) {
                    NoteText(stringResource(R.string.backup_note))
                    MeloButton(R.string.create_backup, Modifier.fillMaxWidth(), R.drawable.ic_share, enabled = !isWorking) {
                        createBackup()
                    }
                    MeloButton(
                        R.string.restore_backup,
                        Modifier.fillMaxWidth(),
                        R.drawable.ic_download,
                        primary = false,
                        enabled = !isWorking,
                    ) {
                        restore.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                    MeloButton(
                        R.string.reset_blocked,
                        Modifier.fillMaxWidth(),
                        R.drawable.ic_check,
                        primary = false,
                        enabled = (blockedTracks.isNotEmpty() || blockedArtists.isNotEmpty()) && !isWorking,
                    ) {
                        graph.blocklist.clear()
                    }
                    MeloButton(
                        R.string.settings_forget_matches,
                        Modifier.fillMaxWidth(),
                        R.drawable.ic_close,
                        primary = false,
                        enabled = !isWorking,
                    ) {
                        scope.launch {
                            withContext(Dispatchers.IO) { MatchCache.forContext(context).clear() }
                            notice = resources.getString(R.string.settings_matches_cleared)
                        }
                    }
                    NoteText(stringResource(R.string.settings_forget_matches_note))
                }
            }
            item(key = "more") {
                Column(
                    Modifier.padding(horizontal = 16.dp).padding(top = 20.dp).fillMaxWidth().panel().padding(16.dp),
                    Arrangement.spacedBy(12.dp),
                ) {
                    SettingLink(stringResource(R.string.recap_title)) { page = "recap" }
                    SettingLink(
                        stringResource(R.string.listenbrainz_title),
                        brainzState.userName ?: stringResource(R.string.listenbrainz_not_connected),
                    ) { page = "listenbrainz" }
                    SettingLink(
                        stringResource(R.string.settings_advanced),
                        stringResource(R.string.settings_advanced_detail),
                    ) { page = "advanced" }
                    SettingLink(stringResource(R.string.theme_about)) { page = "about" }
                }
            }
        }
    }
}

@Composable
private fun SpeedSetting(player: PlayerViewModel) {
    val state by player.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.playback_speed), Modifier.weight(1f), style = Type.body(16.sp))
            Text(
                "×" + DecimalFormat("0.##").format(state.speed),
                color = Palette.accent,
                style = Type.label(15.sp, FontWeight.SemiBold),
            )
        }
        Slider(
            value = state.speed,
            onValueChange = { value -> player.setSpeed((value * 20).roundToInt() / 20f) },
            valueRange = 0.5f..2f,
            steps = 29,
            colors = SliderDefaults.colors(
                thumbColor = Palette.accent,
                activeTrackColor = Palette.accent,
                inactiveTrackColor = Palette.outline,
            ),
        )
    }
}

@Composable
private fun SettingLink(label: String, detail: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = Type.body(16.sp))
            if (detail != null) NoteText(detail)
        }
        Text("›", color = Palette.textSecondary, style = Type.title3)
    }
}

@Composable
private fun NoteText(text: String) {
    Text(text, color = Palette.textSecondary, style = Type.caption)
}

@Composable
private fun SettingSwitch(@StringRes label: Int, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.4f), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f), style = Type.body(16.sp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedThumbColor = Palette.onFill, checkedTrackColor = Palette.fill),
        )
    }
}
