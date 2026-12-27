package org.francestudent.melo.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.francestudent.melo.R
import org.francestudent.melo.data.SearchCategory
import org.francestudent.melo.model.SearchItem
import org.francestudent.melo.playback.PlayerState
import org.francestudent.melo.playback.PlayerViewModel

/** Tile that launches a ready-made search. */
private class Genre(@StringRes val title: Int, val query: String, @DrawableRes val icon: Int)

private val genres = listOf(
    Genre(R.string.genre_hits, "hits du moment", R.drawable.ic_genre_hits),
    Genre(R.string.genre_rap, "rap français", R.drawable.ic_genre_rap),
    Genre(R.string.genre_pop, "pop hits", R.drawable.ic_genre_pop),
    Genre(R.string.genre_lofi, "lofi chill beats", R.drawable.ic_genre_lofi),
    Genre(R.string.genre_electro, "electro", R.drawable.ic_genre_electro),
    Genre(R.string.genre_rock, "rock classics", R.drawable.ic_genre_rock),
    Genre(R.string.genre_rnb, "rnb hits", R.drawable.ic_heart),
    Genre(R.string.genre_afro, "afrobeats", R.drawable.ic_genre_afro),
    Genre(R.string.genre_jazz, "jazz classics", R.drawable.ic_genre_jazz),
    Genre(R.string.genre_chill, "chill vibes", R.drawable.ic_genre_chill),
    Genre(R.string.genre_sport, "workout music", R.drawable.ic_genre_sport),
    Genre(R.string.genre_2000s, "hits années 2000", R.drawable.ic_history),
)

private val SearchCategory.label
get() = when (this) {
    SearchCategory.All -> R.string.all
    SearchCategory.Songs -> R.string.songs
    SearchCategory.Videos -> R.string.videos
    SearchCategory.Artists -> R.string.artists
    SearchCategory.Albums -> R.string.albums
    SearchCategory.Playlists -> R.string.playlists
}

@Composable
fun SearchScreen(
    search: SearchViewModel,
    player: PlayerViewModel,
    library: LibraryViewModel,
    playing: PlayerState,
) {
    val state by search.state.collectAsStateWithLifecycle()
    val downloaded = library.downloadedIds()
    val focus = LocalFocusManager.current
    val openPage = LocalOpenPage.current

    Column(Modifier.fillMaxSize()) {
        LargeTitle(stringResource(R.string.search))
        SearchField(state.query, search::setQuery) {
            focus.clearFocus()
            search.submit()
        }
        val submit = { text: String ->
            focus.clearFocus()
            search.search(text)
        }
        if (state.showsSuggestions) {
            Suggestions(listOf(state.query) + state.suggestions, submit)
            return@Column
        }
        if (state.submitted.isEmpty()) {
            Idle(state.recents, submit, search::removeRecent, search::clearRecents)
            return@Column
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            Arrangement.spacedBy(8.dp),
        ) {
            for (category in SearchCategory.entries) {
                Chip(category.label, state.category == category) { search.setCategory(category) }
            }
        }
        when {
            state.items.isNotEmpty() -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = LocalBarSpace.current),
            ) {
                items(state.items, key = { it.key }) { item ->
                    if (item !is SearchItem.Song) {
                        PageRow(item) {
                            focus.clearFocus()
                            openPage?.invoke(it)
                        }
                        return@items
                    }
                    val track = item.track
                    TrackRow(
                        track,
                        track.id == playing.track?.id,
                        onClick = {
                            focus.clearFocus()
                            val tracks = state.items.filterIsInstance<SearchItem.Song>().map { it.track }
                            player.play(tracks, tracks.indexOf(track))
                        },
                        isPlaying = playing.isPlaying,
                        isDownloaded = track.id in downloaded,
                    ) { TrackMenu(track, player, library) }
                }
                if (state.continuation != null) {
                    item(key = "more") {
                        if (!state.loadMoreFailed) LaunchedEffect(state.continuation) { search.loadMore() }
                        Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
                            if (state.loadMoreFailed) {
                                MeloButton(R.string.load_more_results, primary = false) { search.loadMore() }
                            } else {
                                CircularProgressIndicator()
                            }
                        }
                    }
                }
            }
            state.isLoading -> Message { CircularProgressIndicator() }
            state.hasFailed -> Message {
                MessageText(R.string.search_failed)
                MeloButton(R.string.retry) { search.search(state.submitted) }
            }
            state.isComplete -> EmptyPage(R.drawable.ic_queue, R.string.search_empty_title, R.string.search_empty_message)
        }
    }
}

/** What was typed first, then what YouTube Music proposes. */
@Composable
private fun Suggestions(queries: List<String>, onSearch: (String) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = LocalBarSpace.current),
    ) {
        items(queries) { query -> QueryRow(query) { onSearch(query) } }
    }
}

@Composable
private fun QueryRow(query: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 44.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp), Palette.textSecondary)
        Line(query, Type.body())
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, onSearch: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(CircleShape)
            .background(Palette.elevated.copy(alpha = 0.85f))
            .heightIn(min = 44.dp)
            .padding(start = 14.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp), Palette.dimmed)
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Line(stringResource(R.string.search_hint), Type.body(), color = Palette.dimmed)
            BasicTextField(
                query,
                onChange,
                Modifier.fillMaxWidth(),
                textStyle = Type.body().copy(color = Palette.text),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                cursorBrush = SolidColor(Palette.accent),
            )
        }
        if (query.isNotEmpty()) {
            ActionIcon(R.drawable.ic_close, R.string.clear, size = 18.dp, tint = Palette.dimmed) { onChange("") }
        }
    }
}

@Composable
private fun Idle(
    recents: List<String>,
    onSearch: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = LocalBarSpace.current + 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (recents.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.recent_searches),
                        Modifier.weight(1f),
                        style = Type.body(20.sp, FontWeight.Bold),
                    )
                    Text(
                        stringResource(R.string.clear),
                        Modifier.clickable(onClick = onClear).padding(8.dp),
                        Palette.textSecondary,
                        style = Type.body(13.sp, FontWeight.SemiBold),
                    )
                }
                for (recent in recents.take(6)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        QueryRow(recent, Modifier.weight(1f)) { onSearch(recent) }
                        ActionIcon(R.drawable.ic_close, R.string.remove_recent, tint = Palette.textSecondary) {
                            onRemove(recent)
                        }
                    }
                }
            }
        }
        item { Text(stringResource(R.string.browse), style = Type.body(20.sp, FontWeight.Bold)) }
        items(genres.chunked(2)) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (genre in row) GenreTile(genre, Modifier.weight(1f)) { onSearch(genre.query) }
            }
        }
    }
}

@Composable
private fun GenreTile(genre: Genre, modifier: Modifier, onClick: () -> Unit) {
    val color = Palette.categories[genres.indexOf(genre) % Palette.categories.size]
    Box(
        modifier
            .pressable(onClick = onClick)
            .height(88.dp)
            .background(Palette.surface)
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, Palette.outline),
    ) {
        Icon(
            painterResource(genre.icon),
            null,
            Modifier.align(Alignment.BottomEnd).padding(8.dp).size(48.dp),
            color.copy(alpha = 0.35f),
        )
        Text(stringResource(genre.title), Modifier.padding(12.dp), color, style = Type.label(17.sp, FontWeight.Bold))
    }
}
