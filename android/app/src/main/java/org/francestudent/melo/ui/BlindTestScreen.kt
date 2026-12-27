package org.francestudent.melo.ui

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.francestudent.melo.R
import org.francestudent.melo.data.BlindTest
import org.francestudent.melo.data.BlindTestQuestion
import org.francestudent.melo.graph
import org.francestudent.melo.model.Track
import org.francestudent.melo.playback.PlayerState
import org.francestudent.melo.playback.PlayerViewModel

private const val EXTRACT_SECONDS = 15.0
private const val ANSWER_SECONDS = 15

/** Blind test: an extract of a song, four titles to choose from. The main player is paused while it runs. */
@OptIn(UnstableApi::class)
@Composable
fun BlindTestPage(library: LibraryViewModel, player: PlayerViewModel, playing: PlayerState, onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val playlists by library.playlists.collectAsStateWithLifecycle()
    val favorites by library.favorites.collectAsStateWithLifecycle()

    // Only lists with at least 4 different playable songs, like iOS BlindTestView.
    val playableFavorites = remember(favorites) { BlindTest.playable(favorites) }
    var eligiblePlaylists by remember { mutableStateOf<List<org.francestudent.melo.data.PlaylistSummary>?>(null) }
    LaunchedEffect(playlists) {
        eligiblePlaylists = playlists.filter { playlist ->
            playlist.trackCount >= BlindTest.CHOICE_COUNT &&
                BlindTest.playable(library.playlistTracksOnce(playlist.id)).size >= BlindTest.CHOICE_COUNT
        }
    }

    var pool by remember { mutableStateOf<List<Track>?>(null) }
    var questions by remember { mutableStateOf<List<BlindTestQuestion>>(emptyList()) }
    var index by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<Track?>(null) }
    var revealed by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    var remaining by remember { mutableIntStateOf(ANSWER_SECONDS) }
    var attempt by remember { mutableIntStateOf(0) }
    var hasFailed by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

    val exo = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context)))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true,
            )
            .build()
    }
    DisposableEffect(Unit) { onDispose { exo.release() } }

    val isRunning = pool != null
    LaunchedEffect(isRunning) {
        if (isRunning && player.state.value.isPlaying) player.pause()
    }

    fun start(tracks: List<Track>) {
        val generated = BlindTest.questions(tracks)
        if (generated.isEmpty()) {
            notice = resources.getString(R.string.blind_test_need)
            return
        }
        pool = tracks
        questions = generated
        index = 0
        score = 0
        picked = null
        revealed = false
        finished = false
        attempt = 0
    }

    fun stopGame() {
        exo.stop()
        pool = null
        questions = emptyList()
        finished = false
    }

    notice?.let { message ->
        AlertDialog(
            onDismissRequest = { notice = null },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { notice = null }) { Text(stringResource(R.string.close)) } },
        )
    }

    if (pool == null) {
        Column(Modifier.fillMaxSize()) {
            BackBar(onBack, stringResource(R.string.blind_test))
            LazyColumn(contentPadding = PaddingValues(bottom = LocalBarSpace.current)) {
                item(key = "intro") {
                    LargeTitle(stringResource(R.string.blind_test))
                    Text(
                        stringResource(R.string.blind_test_help),
                        Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        Palette.textSecondary,
                        style = Type.body(15.sp),
                    )
                }
                val hasFavorites = playableFavorites.size >= BlindTest.CHOICE_COUNT
                val eligible = eligiblePlaylists.orEmpty()
                if (hasFavorites) {
                    item(key = "favorites") {
                        CollectionRow(
                            stringResource(R.string.favorites),
                            pluralStringResource(R.plurals.track_count, playableFavorites.size, playableFavorites.size),
                            onClick = { start(playableFavorites) },
                        ) { SymbolArtwork(R.drawable.ic_heart, 52.dp) }
                    }
                }
                items(eligible.size, key = { "playlist:${eligible.getOrNull(it)?.id ?: it}" }) { position ->
                    val playlist = eligible[position]
                    CollectionRow(
                        playlist.name,
                        pluralStringResource(R.plurals.track_count, playlist.trackCount, playlist.trackCount),
                        onClick = {
                            scope.launch {
                                val tracks = library.playlistTracksOnce(playlist.id)
                                start(tracks)
                            }
                        },
                    ) { PlaylistCover(playlist, 52.dp) }
                }
                if (eligiblePlaylists != null && !hasFavorites && eligible.isEmpty()) {
                    item(key = "need") {
                        Text(
                            stringResource(R.string.blind_test_need),
                            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            Palette.textSecondary,
                            style = Type.body(15.sp),
                        )
                    }
                }
            }
        }
        return
    }

    val question = questions.getOrNull(index)

    LaunchedEffect(question, attempt, finished) {
        if (question == null || finished) return@LaunchedEffect
        revealed = false
        picked = null
        remaining = ANSWER_SECONDS
        hasFailed = false
        exo.stop()
        try {
            val url = withContext(Dispatchers.IO) { context.graph.streams.resolve(question.answer.id) }
            exo.setMediaItem(MediaItem.Builder().setUri(url).setMimeType(MimeTypes.APPLICATION_M3U8).build())
            val start = BlindTest.extractStart(question.answer.durationSeconds?.toDouble(), EXTRACT_SECONDS)
            exo.seekTo((start * 1000).toLong())
            exo.prepare()
            exo.play()
            delay((EXTRACT_SECONDS * 1000).toLong())
            if (!revealed) exo.pause()
        } catch (_: Exception) {
            hasFailed = true
        }
    }

    LaunchedEffect(index, finished) {
        if (finished || question == null) return@LaunchedEffect
        while (!revealed && remaining > 0) {
            delay(1000)
            remaining -= 1
        }
        if (!revealed) {
            revealed = true
            exo.pause()
        }
    }

    Column(
        Modifier.fillMaxSize().padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BackBar({ stopGame() }) {
            if (!finished) {
                GlassButton(R.drawable.ic_close, R.string.close) { stopGame() }
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = LocalBarSpace.current),
        ) {
            if (finished) {
                item(key = "result") {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 24.dp),
                        Arrangement.spacedBy(18.dp),
                        Alignment.CenterHorizontally,
                    ) {
                        MonumentEmblem(110.dp)
                        Text(
                            stringResource(R.string.score_label, score) + " / ${questions.size}",
                            style = Type.title,
                        )
                        val ratio = if (questions.isEmpty()) 0f else score.toFloat() / questions.size
                        Text(
                            stringResource(
                                when {
                                    ratio >= 1f -> R.string.blind_perfect
                                    ratio >= 0.6f -> R.string.blind_good
                                    else -> R.string.blind_better
                                },
                            ),
                            color = Palette.textSecondary,
                            style = Type.body(16.sp),
                        )
                        MeloButton(R.string.replay, Modifier.fillMaxWidth(), R.drawable.ic_update) {
                            pool?.let(::start)
                        }
                        MeloButton(R.string.finish, Modifier.fillMaxWidth(), primary = false) { stopGame() }
                    }
                }
            } else if (question != null) {
                item(key = "question") {
                    Column(
                        Modifier.padding(horizontal = 16.dp),
                        Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Line(
                                stringResource(R.string.question_of, index + 1, questions.size),
                                Type.label(15.sp, FontWeight.SemiBold),
                                Modifier.weight(1f),
                                Palette.textSecondary,
                            )
                            Text(
                                stringResource(R.string.score_label, score),
                                color = Palette.accent,
                                style = Type.label(15.sp, FontWeight.Bold),
                            )
                        }
                        Text(
                            remaining.toString(),
                            color = if (remaining <= 5) Palette.accent else Palette.text,
                            style = Type.heading(56.sp),
                        )
                        if (hasFailed) {
                            MessageText(R.string.blind_failed)
                            MeloButton(R.string.retry) { attempt++ }
                        } else {
                            val isCorrect = picked?.id == question.answer.id
                            if (revealed) {
                                Text(
                                    stringResource(
                                        when {
                                            picked == null -> R.string.time_up
                                            isCorrect -> R.string.good_answer
                                            else -> R.string.bad_answer
                                        },
                                    ),
                                    color = if (isCorrect) Palette.accent else Palette.text,
                                    style = Type.title3,
                                )
                                if (picked == null || !isCorrect) {
                                    Text(
                                        "${question.answer.title} — ${question.answer.artistName}",
                                        color = Palette.textSecondary,
                                        style = Type.body(15.sp),
                                    )
                                }
                            }
                            for (choice in question.choices) {
                                val isAnswer = choice.id == question.answer.id
                                val isPicked = choice.id == picked?.id
                                val showAnswer = revealed && isAnswer
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .background(
                                            when {
                                                showAnswer -> Palette.wash
                                                isPicked -> Palette.elevated
                                                else -> Palette.surface
                                            },
                                        )
                                        .border(1.dp, if (showAnswer) Palette.accent else Palette.outline)
                                        .pressable(enabled = !revealed) {
                                            picked = choice
                                            revealed = true
                                            if (isAnswer) score += 1
                                            exo.pause()
                                        }
                                        .padding(14.dp),
                                    Arrangement.spacedBy(3.dp),
                                ) {
                                    Line(
                                        choice.title,
                                        Type.body(weight = FontWeight.SemiBold),
                                        color = if (showAnswer) Palette.accent else Palette.text,
                                    )
                                    Line(choice.artistName, Type.caption, color = Palette.textSecondary)
                                }
                            }
                            if (revealed) {
                                MeloButton(
                                    if (index == questions.lastIndex) R.string.see_result else R.string.next_question,
                                    Modifier.fillMaxWidth(),
                                ) {
                                    exo.stop()
                                    if (index == questions.lastIndex) {
                                        finished = true
                                    } else {
                                        index += 1
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
