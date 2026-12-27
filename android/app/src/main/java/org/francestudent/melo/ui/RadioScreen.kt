package org.francestudent.melo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.francestudent.melo.R
import org.francestudent.melo.data.DecodingException
import org.francestudent.melo.data.RadioDirectory
import org.francestudent.melo.data.RadioGenre
import org.francestudent.melo.data.RadioStation
import org.francestudent.melo.graph
import org.francestudent.melo.playback.PlayerViewModel
import java.io.IOException
import java.util.Locale

/** Live radios of Radio Browser: search by name or genre, favourites, country filter. */
@Composable
fun RadioScreen(player: PlayerViewModel, directory: RadioDirectory = remember { RadioDirectory() }) {
    val context = LocalContext.current
    val graph = context.graph
    val radio = graph.radio
    val favorites by radio.favorites.collectAsStateWithLifecycle()
    val playing by player.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var query by rememberSaveable { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }
    var tag by rememberSaveable { mutableStateOf<String?>(null) }
    var country by rememberSaveable { mutableStateOf(radio.countryCode) }
    var showCountries by remember { mutableStateOf(false) }

    var stations by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var hasMore by remember { mutableStateOf(false) }
    var nextOffset by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var hasFailed by remember { mutableStateOf(false) }
    var reloads by remember { mutableIntStateOf(0) }

    val showsFavorites = debouncedQuery.isEmpty() && tag == null

    LaunchedEffect(query) {
        delay(400)
        debouncedQuery = query.trim()
    }

    LaunchedEffect(debouncedQuery, tag, country, reloads) {
        isLoading = true
        hasFailed = false
        try {
            val (found, more) = directory.search(debouncedQuery, country, tag, 0)
            stations = found
            hasMore = more
            nextOffset = RadioDirectory.PAGE_SIZE
        } catch (_: IOException) {
            stations = emptyList()
            hasMore = false
            hasFailed = true
        } catch (_: DecodingException) {
            stations = emptyList()
            hasMore = false
            hasFailed = true
        }
        isLoading = false
    }

    fun loadMore() {
        if (isLoadingMore || !hasMore) return
        isLoadingMore = true
        scope.launch {
            try {
                val (found, more) = directory.search(debouncedQuery, country, tag, nextOffset)
                val known = stations.mapTo(HashSet()) { it.id }
                stations = stations + found.filter { known.add(it.id) }
                hasMore = more
                nextOffset += RadioDirectory.PAGE_SIZE
            } catch (_: IOException) {
                hasMore = false
            } catch (_: DecodingException) {
                hasMore = false
            }
            isLoadingMore = false
        }
    }

    val play = { station: RadioStation ->
        player.play(listOf(station.track), 0)
        scope.launch { directory.countPlay(station.id) }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalBarSpace.current + 16.dp),
    ) {
        item(key = "header") {
            LargeTitle(stringResource(R.string.live).uppercase())
            RadioSearchField(query, { query = it.take(60) })
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 10.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                for (genre in RadioGenre.all(Appearance.skin)) {
                    val isSelected = tag == genre.tag
                    Chip(0, isSelected, { tag = if (isSelected) null else genre.tag }, title = genre.title)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp),
                Arrangement.spacedBy(10.dp),
                Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.pressable { showCountries = true }.panel().height(38.dp).padding(horizontal = 12.dp),
                    Arrangement.spacedBy(6.dp),
                    Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.ic_radio), null, Modifier.size(16.dp), Palette.dimmed)
                    Line(
                        if (country.isEmpty()) stringResource(R.string.all_countries) else countryName(country),
                        Type.label(14.sp, FontWeight.SemiBold),
                    )
                }
                if (favorites.isNotEmpty()) {
                    Text(
                        stringResource(R.string.my_stations),
                        Modifier.pressable {
                            query = ""
                            tag = null
                        }.padding(8.dp),
                        if (showsFavorites) Palette.accent else Palette.textSecondary,
                        style = Type.label(14.sp, FontWeight.SemiBold),
                    )
                }
            }
        }

        if (showsFavorites && favorites.isNotEmpty()) {
            item(key = "favorites_title") {
                SectionHeader(stringResource(R.string.my_stations), Modifier.padding(top = 16.dp, bottom = 6.dp))
            }
            items(favorites, key = { "fav:${it.id}" }) { station ->
                StationRow(station, isFavorite = true, playing = playing, onClick = { play(station) }) {
                    radio.toggle(station)
                }
            }
        }
        item(key = "results_title") {
            SectionHeader(
                if (country.isEmpty()) stringResource(R.string.all_countries) else countryName(country),
                Modifier.padding(top = 16.dp, bottom = 6.dp),
            )
        }
        when {
            isLoading -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) {
                    CircularProgressIndicator(color = Palette.accent)
                }
            }
            hasFailed -> item(key = "failed") {
                Column(
                    Modifier.fillMaxWidth().padding(24.dp),
                    Arrangement.spacedBy(12.dp),
                    Alignment.CenterHorizontally,
                ) {
                    MessageText(R.string.radio_failed)
                    MeloButton(R.string.retry) { reloads++ }
                }
            }
            stations.isEmpty() -> item(key = "empty") {
                Column(
                    Modifier.fillMaxWidth().padding(24.dp),
                    Arrangement.spacedBy(12.dp),
                    Alignment.CenterHorizontally,
                ) {
                    MessageText(R.string.radio_empty)
                    if (country.isNotEmpty()) {
                        MeloButton(R.string.search_all_countries, primary = false) {
                            country = ""
                            radio.countryCode = ""
                        }
                    }
                }
            }
            else -> {
                items(stations, key = { it.id }) { station ->
                    StationRow(
                        station,
                        isFavorite = radio.isFavorite(station.id),
                        playing = playing,
                        onClick = { play(station) },
                    ) { radio.toggle(station) }
                }
                if (hasMore) item(key = "more") {
                    Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
                        MeloButton(
                            R.string.more_stations,
                            primary = false,
                            enabled = !isLoadingMore,
                            onClick = ::loadMore,
                        )
                    }
                }
            }
        }
    }

    if (showCountries) {
        CountryDialog(
            selected = country,
            onClose = { showCountries = false },
            onPick = {
                country = it
                radio.countryCode = it
                showCountries = false
            },
        )
    }
}

@Composable
private fun RadioSearchField(text: String, onChange: (String) -> Unit) {
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().panel().height(48.dp).padding(horizontal = 12.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp), Palette.dimmed)
        Box(Modifier.weight(1f)) {
            if (text.isEmpty()) {
                Text(stringResource(R.string.radio_search_hint), color = Palette.dimmed, style = Type.body(16.sp))
            }
            BasicTextField(
                value = text,
                onValueChange = onChange,
                singleLine = true,
                textStyle = Type.body(16.sp).copy(color = Palette.text),
                cursorBrush = SolidColor(Palette.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (text.isNotEmpty()) {
            Icon(
                painterResource(R.drawable.ic_close),
                stringResource(R.string.clear),
                Modifier.size(20.dp).pressable { onChange("") },
                Palette.dimmed,
            )
        }
    }
}

@Composable
private fun StationRow(
    station: RadioStation,
    isFavorite: Boolean,
    playing: org.francestudent.melo.playback.PlayerState,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val isCurrent = playing.track?.id == station.track.id
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Artwork(station.artworkUrl, 52.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(
                station.name,
                color = if (isCurrent) Palette.accent else Palette.text,
                style = Type.body(weight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isCurrent && playing.hasFailed) {
                Text(
                    stringResource(R.string.radio_failed),
                    color = Color(0xFFFF9800),
                    style = Type.caption,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    station.details.ifEmpty { station.countryName ?: stringResource(R.string.live) },
                    color = Palette.textSecondary,
                    style = Type.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        ActionIcon(
            if (isFavorite) R.drawable.ic_heart else R.drawable.ic_heart_outline,
            if (isFavorite) R.string.remove_station else R.string.add_station,
            tint = if (isFavorite) Palette.accent else Palette.textSecondary,
            onClick = onToggleFavorite,
        )
    }
}

private fun countryName(code: String): String =
    Locale("", code).getDisplayCountry(Locale.getDefault()).ifEmpty { code }

@Composable
private fun CountryDialog(selected: String, onClose: () -> Unit, onPick: (String) -> Unit) {
    val countries = remember {
        Locale.getAvailableLocales()
            .mapNotNull { locale ->
                val code = locale.country
                if (code.length != 2) return@mapNotNull null
                val name = Locale("", code).getDisplayCountry(Locale.getDefault())
                if (name.isEmpty() || name == code) null else code to name
            }
            .distinctBy { it.first }
            .sortedBy { it.second }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.country)) },
        text = {
            LazyColumn {
                item(key = "all") {
                    Text(
                        stringResource(R.string.all_countries),
                        Modifier.fillMaxWidth().clickable { onPick("") }.padding(vertical = 12.dp),
                        if (selected.isEmpty()) Palette.accent else Palette.text,
                        style = Type.body(),
                    )
                }
                items(countries, key = { it.first }) { (code, name) ->
                    Text(
                        name,
                        Modifier.fillMaxWidth().clickable { onPick(code) }.padding(vertical = 10.dp),
                        if (selected == code) Palette.accent else Palette.text,
                        style = Type.body(),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}

/** Chip with a free label (genres have their own names, not resources). */
@Composable
fun Chip(label: Int, isSelected: Boolean, onClick: () -> Unit, title: String) {
    Box(
        Modifier
            .pressable(onClick = onClick)
            .background(if (isSelected) Palette.fill else Palette.elevated)
            .border(1.dp, Palette.outline, RoundedCornerShape(0.dp))
            .height(36.dp)
            .padding(horizontal = 14.dp),
        Alignment.Center,
    ) {
        Text(title, color = Palette.text, style = Type.label(15.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
