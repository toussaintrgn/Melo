package org.francestudent.melo.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.francestudent.melo.R
import org.francestudent.melo.data.Lyrics
import org.francestudent.melo.graph
import org.francestudent.melo.model.Track
import org.francestudent.melo.playback.PlayerViewModel
import java.io.IOException
import kotlin.math.abs

sealed interface LyricsState {
    data object Loading : LyricsState
    data object NotFound : LyricsState
    data object Failed : LyricsState
    data class Loaded(val lyrics: Lyrics) : LyricsState
}

/** Small lead: the line lights up as it starts, not after. */
private const val LEAD_MS = 300L

/** After the user moved the list, it stays where it is for a while. */
private const val BROWSING_MS = 4000L
private const val SCALE_STEP = 0.15f
private const val MIN_SCALE = 0.7f
private const val MAX_SCALE = 1.6f

/** Lyrics of the current track, full screen. Synced lyrics follow playback; tap a line to seek. */
@Composable
fun LyricsScreen(track: Track, player: PlayerViewModel, onClose: () -> Unit) {
    val loader = LocalContext.current.graph.lyrics
    var attempt by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<LyricsState>(LyricsState.Loading) }
    // Reloads when the track changes while the lyrics are open.
    LaunchedEffect(track.id, attempt) {
        state = LyricsState.Loading
        state = try {
            loader.load(track)?.let { LyricsState.Loaded(it) } ?: LyricsState.NotFound
        } catch (_: IOException) {
            LyricsState.Failed
        }
    }
    BackHandler(onBack = onClose)
    LyricsPage(track, state, { player.positionMs }, player::seekTo, onRetry = { attempt++ }, onClose = onClose)
}

@Composable
fun LyricsPage(
    track: Track,
    state: LyricsState,
    position: () -> Long,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
) {
    val preferences = LocalContext.current.let { remember { it.getSharedPreferences("lyrics", Context.MODE_PRIVATE) } }
    var scale by remember { mutableFloatStateOf(preferences.getFloat("textScale", 1f)) }
    var isSharing by remember(track.id) { mutableStateOf(false) }
    val lines = (state as? LyricsState.Loaded)?.lyrics?.lines.orEmpty()

    // The empty gesture keeps touches away from the player behind.
    Box(Modifier.fillMaxSize().pointerInput(Unit) {}) {
        MarbleBackdrop()
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SizeMenu(scale) {
                    scale = it
                    preferences.edit { putFloat("textScale", it) }
                }
                ActionIcon(R.drawable.ic_share, R.string.share_extract, enabled = lines.isNotEmpty()) { isSharing = true }
                Line(track.title, Type.body(17.sp, FontWeight.SemiBold), Modifier.weight(1f).padding(horizontal = 8.dp))
                ActionIcon(R.drawable.ic_close, R.string.close, onClick = onClose)
            }
            when (state) {
                LyricsState.Loading -> Message { CircularProgressIndicator() }
                LyricsState.NotFound -> Message { MessageText(R.string.lyrics_not_found) }
                LyricsState.Failed -> Message {
                    MessageText(R.string.lyrics_failed)
                    MeloButton(R.string.retry, primary = false, onClick = onRetry)
                }
                is LyricsState.Loaded -> when {
                    state.lyrics.isInstrumental -> Message { MessageText(R.string.lyrics_instrumental) }
                    state.lyrics.synced.isNotEmpty() -> SyncedLyrics(state.lyrics.synced, scale, position, onSeek)
                    else -> PlainLyrics(state.lyrics.plain.orEmpty(), scale)
                }
            }
        }
    }
    if (isSharing) LyricsShareDialog(track, lines, onClose = { isSharing = false })
}

/** Stays open: several taps in a row are common. */
@Composable
private fun SizeMenu(scale: Float, onChange: (Float) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        ActionIcon(R.drawable.ic_text_size, R.string.text_size) { isOpen = true }
        DropdownMenu(isOpen, onDismissRequest = { isOpen = false }, containerColor = Palette.elevated) {
            DropdownMenuItem(
                { Text(stringResource(R.string.text_larger), style = Type.body()) },
                { onChange((scale + SCALE_STEP).coerceAtMost(MAX_SCALE)) },
                enabled = scale < MAX_SCALE,
            )
            DropdownMenuItem(
                { Text(stringResource(R.string.text_smaller), style = Type.body()) },
                { onChange((scale - SCALE_STEP).coerceAtLeast(MIN_SCALE)) },
                enabled = scale > MIN_SCALE,
            )
            DropdownMenuItem({ Text(stringResource(R.string.text_normal), style = Type.body()) }, { onChange(1f) })
        }
    }
}

@Composable
private fun PlainLyrics(text: String, scale: Float) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Text(text, style = Type.body((20 * scale).sp, FontWeight.SemiBold).copy(lineHeight = (27 * scale).sp))
        Text(
            stringResource(R.string.lyrics_plain_source),
            Modifier.padding(top = 24.dp),
            Palette.textSecondary,
            style = Type.caption2,
        )
    }
}

/** Look of the synced lyrics, chosen from the player stage of the theme, like on iOS. */
private enum class LyricsLook {
    Plain, Giant, Neon, Paper, Glow;

    companion object {
        fun of(stage: StageKind): LyricsLook = when (stage) {
            StageKind.Monument, StageKind.Drift, StageKind.Warehouse, StageKind.Metal -> Giant
            StageKind.Screen, StageKind.Glitch -> Neon
            StageKind.Poster, StageKind.Polaroid, StageKind.Acid, StageKind.Manga, StageKind.Jazz, StageKind.Woodblock -> Paper
            StageKind.Halo, StageKind.MirrorBall, StageKind.Disc, StageKind.Vapor, StageKind.Cathedral -> Glow
            StageKind.Cover, StageKind.Turntable, StageKind.Cassette -> Plain
        }

        /** Words already lit in the karaoke look; LRCLIB gives only the time of each line, words are spread evenly. */
        fun litWords(count: Int, progress: Float): Int {
            if (count <= 0) return 0
            return minOf(count, (progress.coerceIn(0f, 1f) * count).toInt() + 1)
        }
    }
}

/** Current synced line and how far through it the playback is (0 to 1). */
private data class LineProgress(val index: Int?, val progress: Float)

/** Longest time taken by a line: what follows is probably music. */
private const val LONGEST_LINE_MS = 6000L

private fun progressOf(lines: List<Lyrics.Line>, index: Int, timeMs: Long): Float {
    val start = lines[index].timeMs
    val end = if (index + 1 < lines.size) lines[index + 1].timeMs else start + LONGEST_LINE_MS
    val length = (end - start).coerceIn(100L, LONGEST_LINE_MS)
    return ((timeMs - start).toFloat() / length).coerceIn(0f, 1f)
}

/** Large lyrics: the current line stands out, the others are blurred until the user scrolls. */
@Composable
private fun SyncedLyrics(lines: List<Lyrics.Line>, scale: Float, position: () -> Long, onSeek: (Long) -> Unit) {
    val look = LyricsLook.of(Appearance.look.stage)
    val now by produceState(LineProgress(Lyrics.currentIndex(lines, position() + LEAD_MS), 0f), lines, look) {
        while (true) {
            val time = position() + LEAD_MS
            val index = Lyrics.currentIndex(lines, time)
            value = LineProgress(index, index?.let { progressOf(lines, it, time) } ?: 0f)
            delay(100)
        }
    }
    val current = now.index
    val list = rememberLazyListState(current ?: 0)
    var isBrowsing by remember { mutableStateOf(false) }
    var browsedAt by remember { mutableLongStateOf(0L) }
    val isDragged by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isDragged) {
        if (isDragged) isBrowsing = true
        if (isBrowsing) browsedAt = System.currentTimeMillis()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The first and last lines can also reach the middle.
        val margin = maxHeight * 0.4f
        LaunchedEffect(current) {
            val index = current ?: return@LaunchedEffect
            if (isDragged || System.currentTimeMillis() - browsedAt < BROWSING_MS) return@LaunchedEffect
            isBrowsing = false
            val layout = list.layoutInfo
            val height = layout.visibleItemsInfo.firstOrNull { it.index == index }?.size ?: 0
            // Offset 0 puts the top of the line at 40 % of the screen.
            list.animateScrollToItem(index, height / 2 - layout.viewportSize.height / 10)
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            list,
            PaddingValues(horizontal = 24.dp, vertical = margin),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            itemsIndexed(lines) { index, line ->
                LyricsLine(
                    text = line.text.ifEmpty { "♪" },
                    look = look,
                    scale = scale,
                    isCurrent = index == current,
                    progress = if (index == current) now.progress else 0f,
                    distance = abs(index - (current ?: 0)),
                    isBlurred = !isBrowsing,
                ) {
                    isBrowsing = false
                    browsedAt = 0
                    onSeek(line.timeMs)
                }
            }
            item {
                Text(stringResource(R.string.lyrics_synced_source), color = Palette.textSecondary, style = Type.caption2)
            }
        }
    }
}

/**
 * One synced line, styled by the theme: plain, giant capitals, karaoke neon, paper or glow.
 * [distance] counts the lines up to the current one; [progress] runs from 0 to 1 on the current line.
 */
@Composable
private fun LyricsLine(
    text: String,
    look: LyricsLook,
    scale: Float,
    isCurrent: Boolean,
    progress: Float,
    distance: Int,
    isBlurred: Boolean,
    onClick: () -> Unit,
) {
    val size by animateFloatAsState(if (isCurrent) 1f else 0.84f, spring(0.8f, 200f), label = "size")
    val opacity by animateFloatAsState(
        when {
            isCurrent -> 1f
            isBlurred -> (0.65f - distance * 0.08f).coerceAtLeast(0.25f)
            else -> 0.75f
        },
        label = "opacity",
    )
    val base = 32f * scale
    val shown = when (look) {
        LyricsLook.Neon -> karaokeText(text, if (isCurrent) progress else null)
        LyricsLook.Giant -> AnnotatedString(text.uppercase())
        else -> AnnotatedString(text)
    }
    val paper = paperModifier(look, isCurrent)
    Text(
        text = shown,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { selected = isCurrent }
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            // Scaled, not resized: the list does not move when the line changes.
            .graphicsLayer {
                scaleX = size
                scaleY = size
                alpha = opacity
                rotationZ = if (look == LyricsLook.Paper && isCurrent) -1.5f else 0f
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .blur(if (isCurrent || !isBlurred) 0.dp else (distance * 0.9f).coerceAtMost(4f).dp)
            .then(paper),
        color = when (look) {
            LyricsLook.Plain -> if (isCurrent) Palette.accent else Palette.text
            LyricsLook.Giant -> if (isCurrent) Palette.text else Palette.textSecondary
            LyricsLook.Neon -> Color.Unspecified
            LyricsLook.Paper -> if (isCurrent) Palette.onFill else Palette.text
            LyricsLook.Glow -> if (isCurrent) Color.Unspecified else Palette.text
        },
        style = lyricsStyle(look, base, isCurrent),
    )
}

@Composable
private fun paperModifier(look: LyricsLook, isCurrent: Boolean): Modifier {
    if (look != LyricsLook.Paper) return Modifier
    return Modifier
        .drawBehind {
            // Hard shadow of the paper sticker, visible on the bottom and right.
            if (isCurrent) drawRect(Palette.outline, topLeft = Offset(5.dp.toPx(), 5.dp.toPx()), size = size)
        }
        .background(if (isCurrent) Palette.fill else Color.Transparent)
        .border(if (isCurrent) 2.5.dp else 0.dp, if (isCurrent) Palette.outline else Color.Transparent)
        .padding(horizontal = if (isCurrent) 12.dp else 0.dp, vertical = 6.dp)
}

@Composable
private fun lyricsStyle(look: LyricsLook, base: Float, isCurrent: Boolean): TextStyle = when (look) {
    LyricsLook.Plain -> Type.label(base.sp, FontWeight.Bold).copy(lineHeight = (base * 1.15f).sp)
    LyricsLook.Giant -> Type.heading((base * 1.9f).sp).copy(lineHeight = (base * 1.9f * 1.05f).sp)
    LyricsLook.Neon -> TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = (base * 0.9f).sp,
        shadow = if (isCurrent) Shadow(Palette.accent.copy(alpha = 0.8f), Offset.Zero, 9f) else null,
    )
    LyricsLook.Paper -> Type.heading(base.sp).copy(
        fontWeight = FontWeight.Black,
        lineHeight = (base * 1.1f).sp,
    )
    LyricsLook.Glow -> Type.label(base.sp, FontWeight.SemiBold).copy(
        lineHeight = (base * 1.2f).sp,
        brush = if (isCurrent) Brush.linearGradient(listOf(Palette.accent, Palette.second)) else null,
        shadow = if (isCurrent) Shadow(Palette.second.copy(alpha = 0.6f), Offset.Zero, 14f) else null,
    )
}

/** Neon karaoke: words light up one by one across the current line. */
private fun karaokeText(text: String, progress: Float?): AnnotatedString {
    val words = text.split(" ").filter { it.isNotEmpty() }
    if (words.isEmpty()) return AnnotatedString(text)
    val lit = progress?.let { LyricsLook.litWords(words.size, it) } ?: 0
    return buildAnnotatedString {
        for ((index, word) in words.withIndex()) {
            val part = if (index == words.lastIndex) word else "$word "
            withStyle(SpanStyle(color = if (index < lit) Palette.accent else Palette.second)) { append(part) }
        }
    }
}

/** Picks a few consecutive lines, then shares them as a picture. */
@Composable
private fun LyricsShareDialog(track: Track, lines: List<String>, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selection by remember { mutableStateOf<IntRange?>(null) }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().pointerInput(Unit) {}) {
        MarbleBackdrop()
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                TextButton(onClose) { Text(stringResource(R.string.cancel)) }
                Text(stringResource(R.string.share_extract), style = Type.body(17.sp, FontWeight.SemiBold))
                TextButton(
                    {
                        val range = selection ?: return@TextButton
                        scope.launch {
                            context.shareLyrics(track, lines.slice(range))
                            onClose()
                        }
                    },
                    enabled = selection != null,
                ) { Text(stringResource(R.string.share)) }
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
                item {
                    Text(
                        stringResource(R.string.share_extract_hint, LyricsExtract.MAX_LINES),
                        color = Palette.textSecondary,
                        style = Type.body(13.sp),
                    )
                }
                itemsIndexed(lines) { index, line ->
                    val isSelected = selection?.contains(index) == true
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .semantics { selected = isSelected }
                            .clickable { selection = LyricsExtract.selecting(index, selection) }
                            .heightIn(min = 44.dp)
                            .padding(vertical = 8.dp),
                        Arrangement.spacedBy(8.dp),
                        Alignment.CenterVertically,
                    ) {
                        val weight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        Text(line, Modifier.weight(1f), style = Type.body(weight = weight))
                        if (isSelected) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp), Palette.accent)
                    }
                }
            }
        }
    }
}
