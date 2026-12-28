package org.francestudent.melo.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.francestudent.melo.R
import org.francestudent.melo.Tab

/**
 * First launch: notice, then three steps (theme, playlist import, first song).
 * [onFinish] receives the tab to open, or null for the home page.
 */
@Composable
fun Onboarding(onFinish: (Tab?) -> Unit) {
    val library: LibraryViewModel = viewModel()
    val playlists by library.playlists.collectAsStateWithLifecycle()
    val hasPlaylist = playlists.isNotEmpty()
    // 0 = notice, 1 = theme, 2 = import, 3 = first song.
    var step by rememberSaveable { mutableIntStateOf(0) }
    var importing by rememberSaveable { mutableStateOf(false) }

    if (importing) {
        Box(Modifier.fillMaxSize()) {
            ImportScreen(library, onBack = { importing = false })
        }
        return
    }

    Box(Modifier.fillMaxSize()) {
        MarbleBackdrop()
        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp).padding(top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) Text(
                    stringResource(R.string.step_of, step, 3),
                    Modifier.weight(1f),
                    color = Palette.dimmed,
                    style = Type.label(13.sp, FontWeight.Bold),
                ) else Spacer(Modifier.weight(1f))
                if (step > 0) Text(
                    stringResource(R.string.skip),
                    Modifier.pressable { onFinish(null) }.padding(8.dp),
                    Palette.textSecondary,
                    style = Type.label(15.sp, FontWeight.SemiBold),
                )
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (step) {
                    0 -> Notice()
                    1 -> ThemeStep()
                    2 -> ImportStep(hasPlaylist)
                    else -> FirstSongStep()
                }
            }
            when (step) {
                0 -> MeloButton(R.string.understood, Modifier.fillMaxWidth()) { step = 1 }
                1 -> MeloButton(R.string.continue_text, Modifier.fillMaxWidth()) { step = 2 }
                2 -> {
                    MeloButton(
                        R.string.import_playlist_button,
                        Modifier.fillMaxWidth(),
                        R.drawable.ic_download,
                        primary = !hasPlaylist,
                    ) {
                        importing = true
                    }
                    MeloButton(R.string.continue_text, Modifier.fillMaxWidth(), primary = hasPlaylist) { step = 3 }
                }
                else -> {
                    if (hasPlaylist) {
                        MeloButton(R.string.open_library, Modifier.fillMaxWidth(), R.drawable.ic_library) { onFinish(Tab.Library) }
                    }
                    MeloButton(
                        R.string.search_song,
                        Modifier.fillMaxWidth(),
                        R.drawable.ic_search,
                        primary = !hasPlaylist,
                    ) { onFinish(Tab.Search) }
                    MeloButton(R.string.listen_radio, Modifier.fillMaxWidth(), R.drawable.ic_radio, primary = false) { onFinish(Tab.Live) }
                }
            }
        }
    }
    BackHandler(enabled = step > 0) { step -= 1 }
}

@Composable
private fun StepTitle(@StringRes title: Int, @StringRes help: Int) {
    Text(
        stringResource(title),
        style = Type.title,
        textAlign = TextAlign.Center,
    )
    Text(
        stringResource(help),
        color = Palette.textSecondary,
        style = Type.body(15.sp),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun Notice() {
    MonumentEmblem(148.dp)
    Text(themedHeading(stringResource(R.string.welcome)), style = Type.title, textAlign = TextAlign.Center)
    Text(
        stringResource(R.string.onboarding_tagline),
        color = Palette.textSecondary,
        style = Type.body(15.sp),
        textAlign = TextAlign.Center,
    )
    Text(
        stringResource(R.string.disclaimer),
        Modifier.fillMaxWidth().panel().padding(16.dp),
        color = Palette.textSecondary,
        style = Type.caption.copy(fontSize = 13.sp),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun ThemeStep() {
    StepTitle(R.string.choose_theme, R.string.choose_theme_help)
    SkinPickerGrid(Modifier.fillMaxWidth())
}

@Composable
private fun ImportStep(hasPlaylist: Boolean) {
    MonumentEmblem(96.dp)
    StepTitle(R.string.import_playlist_title, R.string.import_playlist_help)
    if (hasPlaylist) {
        Row(
            Modifier.panel().padding(horizontal = 14.dp, vertical = 10.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), Palette.accent)
            Text(
                stringResource(R.string.onboarding_playlist_added),
                color = Palette.accent,
                style = Type.body(15.sp),
            )
        }
    }
}

@Composable
private fun FirstSongStep() {
    MonumentEmblem(96.dp)
    StepTitle(R.string.first_song_title, R.string.first_song_help)
}
