package org.francestudent.melo.ui

import android.view.SurfaceView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.core.graphics.scale
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.francestudent.melo.R
import org.francestudent.melo.data.RadioID
import org.francestudent.melo.graph
import org.francestudent.melo.model.Track
import org.francestudent.melo.model.formatDuration
import org.francestudent.melo.playback.ClipPlayer
import org.francestudent.melo.playback.PlayerState
import org.francestudent.melo.playback.PlayerViewModel
import kotlin.math.sin

private data class Progress(val positionMs: Long = 0, val durationMs: Long = 0) {
    val fraction get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

@Composable
private fun rememberProgress(player: PlayerViewModel, trackId: String?): State<Progress> =
    produceState(Progress(), trackId) {
        while (true) {
            value = Progress(player.positionMs, player.durationMs)
            delay(500)
        }
    }

/** Mini player of the current track: floating capsule, or docked bar on the theme panel. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiniPlayer(state: PlayerState, player: PlayerViewModel, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val track = state.track ?: return
    val look = Appearance.look
    val docked = Appearance.miniPlayerStyle == MiniPlayerStyle.Docked
    val shape = if (docked) look.panel.shape() else CircleShape
    val surface = if (docked) {
        Modifier.clip(shape).background(Palette.solid.copy(alpha = 0.98f)).border(look.outlineWidth.dp, Palette.outline, shape)
    } else {
        Modifier.glass()
    }
    var showsStopMenu by remember { mutableStateOf(false) }
    var draggedUp by remember { mutableFloatStateOf(0f) }
    Box(
        modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { draggedUp = 0f },
                    onDragEnd = {
                        if (draggedUp < -30.dp.toPx()) onOpen()
                        draggedUp = 0f
                    },
                    onDragCancel = { draggedUp = 0f },
                ) { _, amount -> draggedUp += amount }
            },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(surface)
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = { showsStopMenu = true },
                ),
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp),
                Arrangement.spacedBy(10.dp),
                Alignment.CenterVertically,
            ) {
                Artwork(track.artworkUrl, 34.dp)
                Column(Modifier.weight(1f)) {
                    Line(track.title, Type.body(15.sp, FontWeight.SemiBold))
                    when {
                        state.hasFailed -> Line(stringResource(R.string.playback_failed), Type.caption2, color = Palette.accent)
                        state.isPlaying && state.isLoading ->
                            Line(stringResource(R.string.loading), Type.caption2, color = Palette.accent)
                        else -> Line(track.artistName, Type.caption, color = Palette.textSecondary)
                    }
                }
                ActionIcon(
                    if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                    if (state.isPlaying) R.string.pause else R.string.play,
                    size = 28.dp,
                    onClick = player::togglePlay,
                )
                ActionIcon(R.drawable.ic_next, R.string.next, enabled = state.hasNext, onClick = player::next)
            }
            MiniProgress(state, player, track.id)
        }
        DropdownMenu(
            expanded = showsStopMenu,
            onDismissRequest = { showsStopMenu = false },
            shape = RoundedCornerShape(14.dp),
            containerColor = Palette.elevated,
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.stop_playback), style = Type.body(), color = Palette.accent) },
                onClick = {
                    showsStopMenu = false
                    player.stop()
                },
            )
        }
    }
}

/** Progress line at the bottom of the mini player; a scanning segment while the track loads. */
@Composable
private fun MiniProgress(state: PlayerState, player: PlayerViewModel, trackId: String) {
    if (state.isLoading && !state.isPlaying) {
        val transition = rememberInfiniteTransition(label = "miniScan")
        val phase by transition.animateFloat(
            initialValue = -0.3f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
            label = "miniScanPhase",
        )
        Canvas(Modifier.fillMaxWidth().height(6.dp)) {
            drawRect(Palette.outline, size = size)
            drawRect(Palette.accent, topLeft = Offset(size.width * phase, 0f), size = Size(size.width * 0.3f, size.height))
        }
        return
    }
    val progress by rememberProgress(player, trackId)
    val kind = Appearance.look.scrubber
    Canvas(Modifier.fillMaxWidth().height(6.dp)) {
        val w = size.width
        val h = size.height
        val x = w * progress.fraction
        val played = Palette.accent
        val rest = Palette.outline
        fun line(thickness: Float) {
            val y = h - thickness
            drawRect(rest, Offset(0f, y), Size(w, thickness))
            drawRect(played, Offset(0f, y), Size(x, thickness))
        }
        fun marks(step: Float, side: Float, round: Boolean) {
            var start = 0f
            while (start < w) {
                val markHeight = if (round) side else h - 1.dp.toPx()
                val top = Offset(start + (step - side) / 2f, h / 2f - markHeight / 2f)
                val color = if (start < x) played else rest
                if (round) drawOval(color, top, Size(side, markHeight)) else drawRect(color, top, Size(side, markHeight))
                start += step
            }
        }
        when (kind) {
            ScrubberKind.Line -> line(2.dp.toPx())
            ScrubberKind.Gloss -> line(4.dp.toPx())
            ScrubberKind.Ink -> line(h)
            ScrubberKind.Groove, ScrubberKind.Tape -> {
                line(2.dp.toPx())
                val knob = 6.dp.toPx()
                val left = (x - knob / 2f).coerceIn(0f, (w - knob).coerceAtLeast(0f))
                drawRoundRect(played, Offset(left, 0f), Size(knob, h), CornerRadius(2.dp.toPx()))
            }
            ScrubberKind.Meter -> marks(8.dp.toPx(), 6.dp.toPx(), round = false)
            ScrubberKind.Halftone -> marks(5.dp.toPx(), 3.5.dp.toPx(), round = true)
            ScrubberKind.Lights -> marks(11.dp.toPx(), 5.dp.toPx(), round = true)
            ScrubberKind.Wave -> {
                val on = Path()
                val off = Path()
                fun yAt(position: Float): Float = h / 2f + 2.dp.toPx() * sin(position / 6f)
                on.moveTo(0f, yAt(0f))
                off.moveTo(x, yAt(x))
                var position = 0f
                while (position <= w) {
                    val y = yAt(position)
                    if (position <= x) on.lineTo(position, y) else off.lineTo(position, y)
                    position += 2.dp.toPx()
                }
                drawPath(off, rest, style = Stroke(width = 1.5.dp.toPx()))
                drawPath(on, played, style = Stroke(width = 2.dp.toPx()))
            }
        }
    }
}

@Composable
fun FullPlayer(state: PlayerState, player: PlayerViewModel, library: LibraryViewModel, onClose: () -> Unit) {
    val track = state.track
    // Stopping the playback empties the track: leave the full player too.
    LaunchedEffect(track == null) { if (track == null) onClose() }
    if (track == null) return
    var showsQueue by rememberSaveable { mutableStateOf(false) }
    var showsLyrics by rememberSaveable { mutableStateOf(false) }
    var isRaving by rememberSaveable { mutableStateOf(false) }
    val graph = LocalContext.current.graph
    val sound = graph.sound
    val setup by sound.setup.collectAsStateWithLifecycle()
    val prefs by graph.playback.state.collectAsStateWithLifecycle()
    val isLive = track.isLive
    val showsClip = prefs.showsVideoClips && track.isDownloadable
    val showsVisualizer = setup.showsVisualizer && !isLive && !reducesMotion()
    // The rave mode has its own movements.
    val frame by rememberSoundFrame(showsVisualizer && state.isPlaying && !isRaving)
    val boost by animateFloatAsState(if (setup.booster.isActive) 1f else 0f, tween(400), label = "boost")
    val close by rememberUpdatedState(onClose)
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = drag.value }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (drag.value > 140.dp.toPx()) close() else scope.launch { drag.animateTo(0f) }
                    },
                    onDragCancel = { scope.launch { drag.animateTo(0f) } },
                ) { _, amount -> scope.launch { drag.snapTo((drag.value + amount).coerceAtLeast(0f)) } }
            },
    ) {
        PlayerBackdrop(track)
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                val glow = Palette.fill.copy(alpha = 0.42f * boost)
                val bottom = Offset(size.width / 2, size.height)
                drawRect(Brush.radialGradient(listOf(glow, Color.Transparent), bottom, 520.dp.toPx()))
            },
        )
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val coverSize = minOf(maxWidth - 32.dp, maxHeight * (if (showsVisualizer) 0.38f else 0.46f))
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Header(track, player, library, onRave = { isRaving = true }, onClose)
                Spacer(Modifier.heightIn(min = 12.dp).weight(1f))
                Stage(track, state, player, coverSize, setup.booster.isActive, showsClip) { frame.kick }
                if (showsVisualizer) {
                    SoundVisualizer(
                        { frame },
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 12.dp).height(40.dp),
                    )
                }
                Spacer(Modifier.heightIn(min = 16.dp).weight(1f))
                Column(
                    Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp),
                    Arrangement.spacedBy(24.dp),
                ) {
                    TitleRow(track, state, library)
                    if (isLive) LiveBadge() else SeekBar(player, track.id)
                    TransportControls(state, player)
                    SecondaryControls(
                        state,
                        player,
                        setup.booster.isEnabled,
                        isLive = isLive,
                        onLyrics = { showsLyrics = true },
                        onQueue = { showsQueue = true },
                    )
                }
            }
        }
    }
    AnimatedVisibility(showsLyrics, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
        LyricsScreen(track, player, onClose = { showsLyrics = false })
    }
    if (isRaving) RaveScreen(track, state, player, onClose = { isRaving = false })
    if (showsQueue) QueueSheet(track, state, player, library, onClose = { showsQueue = false })
}

/** Background of the full player: theme pattern, plain color, gradient, or blurred cover colors. */
@Composable
private fun PlayerBackdrop(track: Track) {
    val style = Appearance.playerBackground
    if (style == PlayerBackgroundStyle.Theme) {
        ThemeBackground()
        return
    }
    Box(Modifier.fillMaxSize().background(Palette.background)) {
        when (style) {
            PlayerBackgroundStyle.Plain -> Unit
            PlayerBackgroundStyle.Gradient -> Spacer(
                Modifier.fillMaxSize().drawBehind {
                    val bg = Palette.background
                    drawRect(
                        Brush.linearGradient(
                            listOf(
                                lerp(bg, Palette.fill, 0.55f),
                                lerp(bg, Palette.second, 0.30f),
                                bg,
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(size.width, size.height),
                        ),
                    )
                },
            )
            PlayerBackgroundStyle.ArtworkBlur -> ArtworkBackdrop(track.artworkUrl)
            else -> Unit
        }
    }
}

@Composable
private fun ArtworkBackdrop(url: String?) {
    val context = LocalContext.current
    val tint by produceState<Color?>(null, url) {
        value = if (url == null) {
            null
        } else {
            try {
                val request = ImageRequest.Builder(context).data(url).size(32).allowHardware(false).build()
                context.imageLoader.execute(request).image?.let { readableTint(it.toBitmap().scale(1, 1).getPixel(0, 0)) }
            } catch (_: Exception) {
                null
            }
        }
    }
    Spacer(
        Modifier.fillMaxSize().drawBehind {
            val bg = Palette.background
            val color = tint ?: Palette.fill
            drawRect(Brush.verticalGradient(listOf(lerp(bg, color, 0.60f), lerp(bg, color, 0.28f), bg)))
        },
    )
}

@Composable
private fun Header(
    track: Track,
    player: PlayerViewModel,
    library: LibraryViewModel,
    onRave: () -> Unit,
    onClose: () -> Unit,
) {
    var showsSound by rememberSaveable { mutableStateOf(false) }
    var setsTimer by rememberSaveable { mutableStateOf(false) }
    var setsSpeed by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        ActionIcon(R.drawable.ic_down, R.string.close, size = 30.dp, onClick = onClose)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Line(stringResource(R.string.now_playing), Type.label(13.sp, FontWeight.Bold), color = Palette.dimmed)
            track.albumTitle?.let { Line(it, Type.body(12.sp)) }
        }
        val graph = LocalContext.current.graph
        val prefs by graph.playback.state.collectAsStateWithLifecycle()
        val extras = buildList {
            add(MenuAction(R.string.sleep_timer) { setsTimer = true })
            // A live stream has no speed, effects or visualizer.
            if (!track.isLive) {
                add(MenuAction(R.string.playback_speed) { setsSpeed = true })
                add(MenuAction(R.string.equalizer_and_booster) { showsSound = true })
                add(MenuAction(R.string.rave_mode) { onRave() })
            }
            if (track.isDownloadable) {
                add(
                    MenuAction(if (prefs.showsVideoClips) R.string.hide_video_clips else R.string.show_video_clips) {
                        graph.playback.update { it.copy(showsVideoClips = !it.showsVideoClips) }
                    },
                )
            }
            add(MenuAction(R.string.stop_playback) { player.stop() })
        }
        TrackMenu(track, player, library, extras, tint = Palette.text)
    }
    if (showsSound) SoundSheet(onClose = { showsSound = false })
    if (setsTimer) SleepTimerDialog(player, onClose = { setsTimer = false })
    if (setsSpeed) SpeedDialog(player, onClose = { setsSpeed = false })
}

/** The cover follows the finger, then leaves on the side it was pushed to. */
@Composable
private fun Stage(
    track: Track,
    state: PlayerState,
    player: PlayerViewModel,
    size: Dp,
    isBoosted: Boolean,
    showsClip: Boolean,
    kick: () -> Float,
) {
    val scope = rememberCoroutineScope()
    val swipe = remember { Animatable(0f) }
    val hasNext by rememberUpdatedState(state.hasNext)
    var pulled by remember { mutableFloatStateOf(0f) }
    var isForward by remember { mutableStateOf(true) }
    val isPlaying = state.isPlaying

    AnimatedContent(
        track,
        Modifier
            .size(size)
            .graphicsLayer {
                translationX = swipe.value
                rotationZ = swipe.value / density / 40
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { pulled = 0f },
                    onDragCancel = { scope.launch { swipe.animateTo(0f) } },
                    onDragEnd = {
                        val limit = 60.dp.toPx()
                        if (pulled < -limit && hasNext) player.next()
                        if (pulled > limit) player.previous()
                        scope.launch { swipe.animateTo(0f, spring(0.85f, Spring.StiffnessMediumLow)) }
                    },
                ) { _, amount ->
                    pulled += amount
                    isForward = pulled < 0
                    // Harder to pull when there is nothing after.
                    val shown = if (pulled < 0 && !hasNext) pulled * 0.2f else pulled
                    scope.launch { swipe.snapTo(shown) }
                }
            },
        transitionSpec = {
            val side = if (isForward) 1 else -1
            slideInHorizontally(spring(0.85f, Spring.StiffnessLow)) { it * side } + fadeIn() togetherWith
                slideOutHorizontally(spring(0.85f, Spring.StiffnessLow)) { -it * side } + fadeOut()
        },
        contentAlignment = Alignment.Center,
        contentKey = { it.id },
        label = "track",
    ) { shown ->
        // The whole cover beats a little, the title much more.
        Box(
            Modifier.graphicsLayer {
                scaleX = 1 + 0.05f * kick()
                scaleY = scaleX
            },
        ) {
            ClipStage(shown, state, player, size * 0.96f, showsClip) {
                ThemeStage(shown, size * 0.96f, isPlaying, isBoosted, kick)
            }
        }
    }
}

/** The YouTube clip replaces the cover once its picture is ready; the sound stays the song's. */
@Composable
private fun ClipStage(
    track: Track,
    state: PlayerState,
    player: PlayerViewModel,
    size: Dp,
    visible: Boolean,
    fallback: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val clip = remember(track.id) { ClipPlayer(context) }
    var isShown by remember(track.id) { mutableStateOf(false) }
    val currentState by rememberUpdatedState(state)
    val currentPlayer by rememberUpdatedState(player)

    LaunchedEffect(track.id, visible) {
        if (!visible) {
            clip.unload()
            isShown = false
            return@LaunchedEffect
        }
        val url = try {
            withContext(Dispatchers.IO) { context.graph.clips.manifest(track) }
        } catch (_: Exception) {
            null
        }
        if (url != null) clip.load(url)
    }
    DisposableEffect(track.id) { onDispose { clip.unload() } }
    LaunchedEffect(track.id, visible) {
        if (!visible) return@LaunchedEffect
        while (true) {
            val ready = clip.isReady
            val show = ready && !clip.hasEnded
            if (isShown != show) isShown = show
            if (ready) clip.sync(currentPlayer.positionMs, currentState.isPlaying, currentState.speed)
            delay(200)
        }
    }
    val exo = clip.exo
    if (visible && isShown && exo != null) {
        Box(Modifier.size(size), Alignment.Center) {
            Box(
                Modifier.fillMaxWidth().height(size * 9 / 16).background(Color.Black, RoundedCornerShape(8.dp)),
                Alignment.Center,
            ) {
                AndroidView(
                    factory = { ctx -> SurfaceView(ctx).apply { setBackgroundColor(android.graphics.Color.BLACK) } },
                    update = { view -> clip.exo?.setVideoSurfaceView(view) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    } else {
        fallback()
    }
}

/** Shown in place of the progress bar on a live station. */
@Composable
private fun LiveBadge() {
    Row(
        Modifier.fillMaxWidth().height(44.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(Palette.accent, RoundedCornerShape(50)))
        Text(stringResource(R.string.on_air), color = Palette.accent, style = Type.label(13.sp, FontWeight.Bold))
    }
}

@Composable
private fun TitleRow(track: Track, state: PlayerState, library: LibraryViewModel) {
    val graph = LocalContext.current.graph
    val favorites by library.favorites.collectAsStateWithLifecycle()
    val radioFavorites by graph.radio.favorites.collectAsStateWithLifecycle()
    val isFavorite = if (track.isLive) {
        radioFavorites.any { it.id == RadioID.unwrap(track.id) }
    } else {
        favorites.any { it.id == track.id }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Text(track.title.uppercase(), style = Type.title2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Line(track.artistName, Type.label(20.sp), color = Palette.dimmed)
            if (state.hasFailed) {
                Text(stringResource(R.string.playback_failed), color = Color(0xFFFF9F0A), style = Type.body(13.sp))
            }
        }
        ActionIcon(
            if (isFavorite) R.drawable.ic_heart else R.drawable.ic_heart_outline,
            if (isFavorite) R.string.unlike else R.string.like,
            size = 28.dp,
            tint = if (isFavorite) Palette.accent else Palette.dimmed,
        ) { if (track.isLive) graph.radio.toggle(track) else library.toggleFavorite(track) }
    }
}

@Composable
private fun SeekBar(player: PlayerViewModel, trackId: String) {
    val progress by rememberProgress(player, trackId)
    var dragged by remember(trackId) { mutableStateOf<Float?>(null) }
    val fraction = dragged ?: progress.fraction
    val description = stringResource(R.string.position)
    val seek = { target: Float -> player.seekTo((target * progress.durationMs).toLong()) }
    val currentSeek by rememberUpdatedState(seek)

    Column {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .semantics {
                    contentDescription = description
                    progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    setProgress {
                        currentSeek(it.coerceIn(0f, 1f))
                        true
                    }
                }
                .pointerInput(trackId) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        dragged = (down.position.x / size.width).coerceIn(0f, 1f)
                        horizontalDrag(down.id) {
                            it.consume()
                            dragged = (it.position.x / size.width).coerceIn(0f, 1f)
                        }
                        dragged?.let(currentSeek)
                        dragged = null
                    }
                },
        ) { themedScrubber(Appearance.look.scrubber, fraction, isDragging = dragged != null) }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            val style = Type.label(13.sp, FontWeight.SemiBold).copy(fontFeatureSettings = "tnum")
            val elapsed = (fraction * progress.durationMs).toLong() / 1000
            Text(formatDuration(elapsed), color = Palette.dimmed, style = style)
            val left = if (progress.durationMs > 0) "-" + formatDuration(progress.durationMs / 1000 - elapsed) else "--:--"
            Text(left, color = Palette.dimmed, style = style)
        }
    }
}

@Composable
private fun TransportControls(state: PlayerState, player: PlayerViewModel) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        Arrangement.SpaceBetween,
        Alignment.CenterVertically,
    ) {
        ActionIcon(R.drawable.ic_previous, R.string.previous, Modifier.size(64.dp), 44.dp, onClick = player::previous)
        if (state.isPlaying && state.isLoading) {
            Box(Modifier.size(76.dp).pressable(onClick = player::togglePlay).clip(Appearance.look.play.shape()).background(Palette.fill), Alignment.Center) {
                CircularProgressIndicator(Modifier.size(36.dp), color = Palette.onFill, strokeWidth = 3.dp)
            }
        } else {
            BigPlayButton(state.isPlaying, 76.dp, onClick = player::togglePlay)
        }
        ActionIcon(R.drawable.ic_next, R.string.next, Modifier.size(64.dp), 44.dp, enabled = state.hasNext, onClick = player::next)
    }
}

@Composable
private fun SecondaryControls(
    state: PlayerState,
    player: PlayerViewModel,
    isBoosted: Boolean,
    isLive: Boolean,
    onLyrics: () -> Unit,
    onQueue: () -> Unit,
) {
    val sound = LocalContext.current.graph.sound
    Row(Modifier.fillMaxWidth(), if (isLive) Arrangement.End else Arrangement.SpaceBetween) {
        if (!isLive) {
            Toggle(R.drawable.ic_shuffle, R.string.shuffle, state.isShuffled, player::toggleShuffle)
            Toggle(
                if (isBoosted) R.drawable.ic_bolt else R.drawable.ic_bolt_outline,
                if (isBoosted) R.string.booster_on else R.string.booster_off,
                isBoosted,
            ) { sound.update { it.copy(booster = it.booster.toggled()) } }
            Toggle(R.drawable.ic_lyrics, R.string.lyrics, isOn = false, onClick = onLyrics)
        }
        Toggle(R.drawable.ic_queue, R.string.queue, isOn = false, onClick = onQueue)
        if (!isLive) {
            Toggle(
                if (state.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
                R.string.repeat,
                state.repeatMode != Player.REPEAT_MODE_OFF,
                player::cycleRepeat,
            )
        }
    }
}

@Composable
private fun Toggle(icon: Int, label: Int, isOn: Boolean, onClick: () -> Unit) {
    ActionIcon(
        icon,
        label,
        Modifier.background(if (isOn) Color.White.copy(alpha = 0.14f) else Color.Transparent),
        tint = if (isOn) Palette.accent else Palette.dimmed,
        onClick = onClick,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueSheet(
    track: Track,
    state: PlayerState,
    player: PlayerViewModel,
    library: LibraryViewModel,
    onClose: () -> Unit,
) {
    ModalBottomSheet(onClose, containerColor = Palette.background, contentColor = Palette.text, dragHandle = null) {
        Box {
            MarbleBackdrop(Modifier.matchParentSize())
            Queue(track, state, player, library)
        }
    }
}
