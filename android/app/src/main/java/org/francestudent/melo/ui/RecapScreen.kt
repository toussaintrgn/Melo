package org.francestudent.melo.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.annotation.StringRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.francestudent.melo.R
import org.francestudent.melo.data.ListeningRecap
import org.francestudent.melo.data.RecapComparison
import org.francestudent.melo.graph
import org.francestudent.melo.playback.PlayerViewModel
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.Instant
import java.time.ZoneId

@StringRes
fun ListeningRecap.Period.label(): Int = when (this) {
    ListeningRecap.Period.Week -> R.string.recap_period_week
    ListeningRecap.Period.Month -> R.string.recap_period_month
    ListeningRecap.Period.Year -> R.string.recap_period_year
    ListeningRecap.Period.All -> R.string.recap_period_all
}

/**
 * "Récap" : top tracks, top artists, listening time, listening hours and streak.
 * Port of the iOS `RecapView`; the year review opens from the button in the middle.
 */
@Composable
fun RecapScreen(onBack: () -> Unit, player: PlayerViewModel? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var history by remember { mutableStateOf<List<ListeningRecap.Play>?>(null) }
    var periodName by rememberSaveable { mutableStateOf(ListeningRecap.Period.Month.name) }
    var showsYear by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        history = loadPlays(context)
    }

    if (showsYear) {
        YearReviewScreen(onClose = { showsYear = false }, player = player)
        return
    }

    val period = runCatching { ListeningRecap.Period.valueOf(periodName) }.getOrDefault(ListeningRecap.Period.Month)
    val plays = history
    val now = remember(plays) { System.currentTimeMillis() }
    val recap = remember(plays, period, now) { plays?.let { ListeningRecap.make(it, period, now) } }
    val comparison = remember(plays, period, now) {
        val current = recap
        val range = period.previousRange(now)
        if (current == null || range == null) {
            null
        } else {
            val previous = ListeningRecap.make(
                plays.orEmpty().filter { it.playedAtMs in range },
                ListeningRecap.Period.All,
                now,
            )
            RecapComparison.make(current, previous)
        }
    }

    Column(Modifier.fillMaxSize()) {
        BackBar(onBack, stringResource(R.string.recap_title)) {
            recap?.takeIf { it.playCount > 0 }?.let { data ->
                GlassButton(R.drawable.ic_share, R.string.recap_share) {
                    scope.launch {
                        val file = withContext(Dispatchers.IO) { RecapCardImage.write(context, data, period) }
                        if (file != null) context.shareFile(file, "image/png")
                    }
                }
            }
        }
        val data = recap
        if (data == null) {
            Message { CircularProgressIndicator(color = Palette.accent) }
            return@Column
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = LocalBarSpace.current + 16.dp),
        ) {
            item(key = "period") {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                    Arrangement.spacedBy(8.dp),
                ) {
                    for (value in ListeningRecap.Period.values()) {
                        Chip(value.label(), period == value) { periodName = value.name }
                    }
                }
            }
            if (data.playCount == 0) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.recap_empty),
                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        Palette.textSecondary,
                        style = Type.body(15.sp),
                    )
                }
            } else {
                item(key = "stats") { StatsGrid(data) }
                comparison?.let { changes -> item(key = "comparison") { ComparisonRow(changes) } }
            }
            item(key = "year") {
                MeloButton(
                    R.string.recap_year_open,
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    R.drawable.ic_history,
                    primary = false,
                ) { showsYear = true }
            }
            if (data.playCount > 0) {
                item(key = "top_tracks_title") {
                    SectionHeader(stringResource(R.string.recap_top_tracks), Modifier.padding(top = 16.dp, bottom = 6.dp))
                }
                val topTracks = data.topTracks.map { it.item }
                itemsIndexed(data.topTracks, key = { _, ranked -> "track:${ranked.item.id}" }) { index, ranked ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${index + 1}",
                            Modifier.padding(start = 16.dp).width(24.dp),
                            color = Palette.accent,
                            style = Type.label(17.sp, FontWeight.Bold),
                        )
                        Box(Modifier.weight(1f)) {
                            TrackRow(
                                ranked.item,
                                isCurrent = false,
                                onClick = { player?.play(topTracks, index) },
                                isPlaying = false,
                            ) {
                                Text(
                                    stringResource(R.string.recap_track_plays, ranked.count),
                                    Modifier.padding(end = 8.dp),
                                    color = Palette.textSecondary,
                                    style = Type.caption,
                                )
                            }
                        }
                    }
                }
                item(key = "top_artists_title") {
                    SectionHeader(stringResource(R.string.recap_top_artists), Modifier.padding(top = 16.dp, bottom = 6.dp))
                }
                itemsIndexed(data.topArtists, key = { _, ranked -> "artist:${ranked.item}" }) { index, ranked ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        Arrangement.spacedBy(12.dp),
                        Alignment.CenterVertically,
                    ) {
                        Text(
                            "${index + 1}",
                            Modifier.width(24.dp),
                            color = Palette.accent,
                            style = Type.label(17.sp, FontWeight.Bold),
                        )
                        Text(
                            ranked.item,
                            Modifier.weight(1f),
                            style = Type.body(weight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            stringResource(R.string.recap_artist_plays, ranked.count),
                            color = Palette.textSecondary,
                            style = Type.caption,
                        )
                    }
                }
                item(key = "hours_title") {
                    SectionHeader(stringResource(R.string.recap_hours), Modifier.padding(top = 16.dp, bottom = 6.dp))
                }
                item(key = "hours") { HourChart(data.hours) }
            }
        }
    }
}

private suspend fun loadPlays(context: Context): List<ListeningRecap.Play> = withContext(Dispatchers.IO) {
    context.graph.library.allHistory().map { ListeningRecap.Play(it.track, it.playedAt) }
}

@Composable
private fun StatsGrid(recap: ListeningRecap) {
    val hours = (recap.listeningTimeSeconds / 3600).toInt()
    val minutes = (recap.listeningTimeSeconds / 60).toInt() % 60
    val time = if (hours > 0) {
        stringResource(R.string.recap_listening_hours, hours, minutes)
    } else {
        stringResource(R.string.recap_listening_minutes, minutes)
    }
    val stats = listOf(
        recap.playCount.toString() to stringResource(R.string.recap_stat_plays),
        time to stringResource(R.string.recap_stat_listening),
        recap.distinctTracks.toString() to stringResource(R.string.recap_stat_tracks),
        recap.distinctArtists.toString() to stringResource(R.string.recap_stat_artists),
        stringResource(R.string.recap_streak_days, recap.longestStreak) to stringResource(R.string.recap_stat_streak),
        (recap.busiestHour?.let { stringResource(R.string.recap_hour_value, it) } ?: stringResource(R.string.recap_no_value)) to
            stringResource(R.string.recap_stat_hour),
    )
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp)) {
        for (row in stats.chunked(2)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                for ((value, label) in row) {
                    Column(
                        Modifier.weight(1f).panel(Palette.field).padding(12.dp),
                        Arrangement.spacedBy(2.dp),
                    ) {
                        Line(value, Type.heading(22.sp), color = Palette.accent)
                        Text(label, color = Palette.textSecondary, style = Type.caption)
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonRow(comparison: RecapComparison) {
    Column(
        Modifier.padding(horizontal = 16.dp).padding(top = 10.dp),
        Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(R.string.recap_comparison_title),
            color = Palette.textSecondary,
            style = Type.caption,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                stringResource(R.string.recap_comparison_plays, RecapComparison.text(comparison.plays)),
                style = Type.label(15.sp, FontWeight.Bold),
            )
            comparison.listeningTime?.let { time ->
                Text(
                    stringResource(R.string.recap_comparison_time, RecapComparison.text(time)),
                    style = Type.label(15.sp, FontWeight.Bold),
                )
            }
        }
    }
}

@Composable
private fun HourChart(hours: List<Int>) {
    val peak = hours.max().coerceAtLeast(1)
    val description = stringResource(R.string.recap_hour_chart)
    Column(
        Modifier.padding(horizontal = 16.dp).semantics { contentDescription = description },
        Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(80.dp),
            Arrangement.spacedBy(4.dp),
            Alignment.Bottom,
        ) {
            for (hour in 0 until 24) {
                val count = hours.getOrElse(hour) { 0 }
                val barHeight = (80f * count / peak).coerceAtLeast(2f).dp
                Box(
                    Modifier
                        .weight(1f)
                        .height(barHeight)
                        .background(
                            if (count == peak && count > 0) Palette.accent else Palette.accent.copy(alpha = 0.35f),
                        ),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            for (label in listOf(R.string.recap_hour_start, R.string.recap_hour_mid, R.string.recap_hour_end)) {
                Text(stringResource(label), color = Palette.textSecondary, style = Type.caption2)
            }
        }
    }
}

private enum class YearPage { Intro, Time, Artist, Tracks, Habits, End }

/** The year in animated pages, in the style of the theme. Port of the iOS `YearReviewView`. */
@Composable
private fun YearReviewScreen(onClose: () -> Unit, player: PlayerViewModel?) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var history by remember { mutableStateOf<List<ListeningRecap.Play>?>(null) }
    val now = remember { System.currentTimeMillis() }
    val year = remember(now) { Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).year }

    LaunchedEffect(Unit) { history = loadPlays(context) }

    Column(Modifier.fillMaxSize()) {
        BackBar(onClose, stringResource(R.string.recap_year_title, year))
        val plays = history
        val recap = remember(plays, now) {
            plays?.let { ListeningRecap.make(it, ListeningRecap.Period.Year, now) }
        }
        if (recap == null) {
            Message { CircularProgressIndicator(color = Palette.accent) }
            return@Column
        }
        if (recap.playCount == 0) {
            EmptyPage(R.drawable.ic_history, R.string.recap_year_none, R.string.recap_year_open)
            return@Column
        }
        val share = {
            scope.launch {
                val file = withContext(Dispatchers.IO) {
                    RecapCardImage.write(context, recap, ListeningRecap.Period.Year)
                }
                if (file != null) context.shareFile(file, "image/png")
            }
            Unit
        }
        val pages = YearPage.values()
        val pagerState = rememberPagerState(pageCount = { pages.size })
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) { pageIndex ->
                val page = pages[pageIndex]
                val isShown = pagerState.currentPage == pageIndex
                val progress by animateFloatAsState(
                    targetValue = if (isShown) 1f else 0f,
                    animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow),
                    label = "year_page",
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = 0.3f + 0.7f * progress
                            scaleX = 0.8f + 0.2f * progress
                            scaleY = scaleX
                            translationY = (1f - progress) * 40.dp.toPx()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    YearPageContent(page, recap, year, isShown, player, onShare = share)
                }
            }
            Row(
                Modifier.padding(vertical = 14.dp).semantics {
                    contentDescription = resources.getString(
                        R.string.recap_page_indicator,
                        pagerState.currentPage + 1,
                        pages.size,
                    )
                },
                Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically,
            ) {
                for (index in pages.indices) {
                    Box(
                        Modifier.size(7.dp).background(
                            if (index == pagerState.currentPage) Palette.accent else Palette.outline,
                            CircleShape,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun YearPageContent(
    page: YearPage,
    recap: ListeningRecap,
    year: Int,
    isShown: Boolean,
    player: PlayerViewModel?,
    onShare: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 28.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterHorizontally,
    ) {
        when (page) {
            YearPage.Intro -> {
                MonumentEmblem(150.dp)
                Text("$year", color = Palette.accent, style = Type.heading(84.sp))
                Text(
                    stringResource(R.string.recap_year_intro_title),
                    style = Type.title2,
                    textAlign = TextAlign.Center,
                )
                YearCaption(stringResource(R.string.recap_year_intro_caption))
            }
            YearPage.Time -> {
                YearCaption(stringResource(R.string.recap_year_time_caption))
                val minutes = (recap.listeningTimeSeconds / 60).toInt()
                val displayed by animateIntAsState(
                    targetValue = if (isShown) minutes else 0,
                    animationSpec = tween(1200),
                    label = "minutes",
                )
                Text("$displayed", color = Palette.accent, style = Type.heading(72.sp))
                Text(
                    stringResource(R.string.recap_year_time_unit),
                    style = Type.title2,
                    textAlign = TextAlign.Center,
                )
                YearCaption(stringResource(R.string.recap_year_time_detail, recap.playCount, recap.distinctTracks))
            }
            YearPage.Artist -> {
                val top = recap.topArtists.firstOrNull()
                if (top != null) {
                    YearCaption(stringResource(R.string.recap_year_artist_title))
                    Icon(painterResource(R.drawable.ic_recap_crown), null, Modifier.size(64.dp), Palette.accent)
                    Text(
                        top.item,
                        style = Type.heading(48.sp),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    YearCaption(stringResource(R.string.recap_artist_plays, top.count))
                    for ((index, ranked) in recap.topArtists.drop(1).withIndex()) {
                        Text(
                            "${index + 2}. ${ranked.item}",
                            style = Type.body(weight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            YearPage.Tracks -> {
                Text(
                    stringResource(R.string.recap_year_tracks_title),
                    style = Type.title2,
                    textAlign = TextAlign.Center,
                )
                Column(
                    Modifier.fillMaxWidth().panel().padding(16.dp),
                    Arrangement.spacedBy(12.dp),
                ) {
                    for ((index, ranked) in recap.topTracks.withIndex()) {
                        Row(
                            Modifier.fillMaxWidth(),
                            Arrangement.spacedBy(12.dp),
                            Alignment.CenterVertically,
                        ) {
                            Text(
                                "${index + 1}",
                                Modifier.width(28.dp),
                                color = Palette.accent,
                                style = Type.heading(22.sp),
                            )
                            Artwork(ranked.item.artworkUrl, 54.dp)
                            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                                Line(ranked.item.title, Type.body(weight = FontWeight.SemiBold))
                                Line(ranked.item.artistName, Type.caption, color = Palette.textSecondary)
                            }
                        }
                    }
                }
                if (player != null) {
                    val topTracks = recap.topTracks.map { it.item }
                    MeloButton(R.string.recap_year_listen, Modifier.fillMaxWidth(), R.drawable.ic_play) {
                        player.play(topTracks, 0)
                    }
                }
            }
            YearPage.Habits -> {
                recap.busiestHour?.let { hour ->
                    Icon(
                        painterResource(if (hour in 7..19) R.drawable.ic_recap_sun else R.drawable.ic_recap_moon),
                        null,
                        Modifier.size(68.dp),
                        Palette.accent,
                    )
                    YearCaption(stringResource(R.string.recap_year_habits_hour))
                    Text(stringResource(R.string.recap_hour_value, hour), style = Type.heading(64.sp))
                }
                YearCaption(stringResource(R.string.recap_year_habits_streak))
                Text(
                    stringResource(R.string.recap_year_habits_streak_value, recap.longestStreak),
                    style = Type.title,
                    textAlign = TextAlign.Center,
                )
            }
            YearPage.End -> {
                MonumentEmblem(120.dp)
                Text(
                    stringResource(R.string.recap_year_end_title),
                    style = Type.title,
                    textAlign = TextAlign.Center,
                )
                YearCaption(stringResource(R.string.recap_year_end_artists, recap.distinctArtists))
                MeloButton(R.string.recap_year_share, Modifier.fillMaxWidth(), R.drawable.ic_share, onClick = onShare)
            }
        }
    }
}

@Composable
private fun YearCaption(text: String) {
    Text(text, color = Palette.textSecondary, style = Type.body(15.sp), textAlign = TextAlign.Center)
}

/** Picture of the recap, in the colors of the current theme, drawn on a Bitmap and shared. */
private object RecapCardImage {
    private const val SCALE = 3f

    fun write(context: Context, recap: ListeningRecap, period: ListeningRecap.Period): File? = try {
        val bitmap = render(context, recap, period)
        val directory = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(directory, "Melo-recap.png")
        FileOutputStream(file).use { output -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, output) }
        bitmap.recycle()
        file
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        null
    }

    private fun render(context: Context, recap: ListeningRecap, period: ListeningRecap.Period): Bitmap {
        val width = 360f * SCALE
        val pad = 24f * SCALE
        val gap = 18f * SCALE
        val trackRows = recap.topTracks.take(5)
        val artistRows = recap.topArtists.take(5)
        val titleHeight = 62f * SCALE
        val tileHeight = 66f * SCALE
        val rowHeight = 26f * SCALE
        val sectionTitleHeight = 28f * SCALE
        val height = pad + titleHeight + gap + tileHeight + gap * 1.4f +
            (sectionTitleHeight + trackRows.size * rowHeight + gap) +
            (sectionTitleHeight + artistRows.size * rowHeight + gap) + pad

        val bitmap = Bitmap.createBitmap(width.toInt(), height.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Palette.background.toArgb())

        val heading = runCatching { context.resources.getFont(R.font.hardtekk_heading) }
            .getOrDefault(Typeface.DEFAULT_BOLD)
        val regular = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val accent = Palette.accent.toArgb()
        val text = Palette.text.toArgb()
        val secondary = Palette.textSecondary.toArgb()
        val field = Palette.field.toArgb()

        fun paint(sizeDp: Float, color: Int, typeface: Typeface) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = sizeDp * SCALE
            this.color = color
            this.typeface = typeface
        }

        fun fit(paint: Paint, value: String, maxWidth: Float): String =
            TextUtils.ellipsize(value, TextPaint(paint), maxWidth.coerceAtLeast(0f), TextUtils.TruncateAt.END).toString()

        val titlePaint = paint(24f, accent, heading)
        val periodPaint = paint(13f, secondary, regular)
        val valuePaint = paint(22f, accent, heading)
        val labelPaint = paint(12f, secondary, regular)
        val sectionPaint = paint(16f, text, heading)
        val indexPaint = paint(14f, accent, heading)
        val rowPaint = paint(14f, text, bold)

        var y = pad
        val innerWidth = width - 2 * pad
        canvas.drawText(fit(titlePaint, context.getString(R.string.recap_card_title), innerWidth), pad, y + 26f * SCALE, titlePaint)
        canvas.drawText(fit(periodPaint, context.getString(period.label()), innerWidth), pad, y + 48f * SCALE, periodPaint)

        // Two figures in rounded tiles.
        y += titleHeight + gap
        val tileGap = 10f * SCALE
        val tileWidth = (innerWidth - tileGap) / 2f
        val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = field }
        val radius = 16f * SCALE
        canvas.drawRoundRect(pad, y, pad + tileWidth, y + tileHeight, radius, radius, tilePaint)
        canvas.drawRoundRect(pad + tileWidth + tileGap, y, width - pad, y + tileHeight, radius, radius, tilePaint)
        val minutes = (recap.listeningTimeSeconds / 60).toInt()
        val figures = listOf(
            "${recap.playCount}" to context.getString(R.string.recap_stat_plays),
            "$minutes min" to context.getString(R.string.recap_card_listening),
        )
        for ((index, figure) in figures.withIndex()) {
            val left = pad + (tileWidth + tileGap) * index + 12f * SCALE
            val textWidth = tileWidth - 24f * SCALE
            canvas.drawText(fit(valuePaint, figure.first, textWidth), left, y + 30f * SCALE, valuePaint)
            canvas.drawText(fit(labelPaint, figure.second, textWidth), left, y + 51f * SCALE, labelPaint)
        }

        // Rankings.
        y += tileHeight + gap * 1.4f
        fun drawSection(title: String, rows: List<String>) {
            canvas.drawText(title, pad, y + 18f * SCALE, sectionPaint)
            y += sectionTitleHeight
            rows.forEachIndexed { index, row ->
                canvas.drawText("${index + 1}", pad, y + 17f * SCALE, indexPaint)
                canvas.drawText(fit(rowPaint, row, innerWidth - 18f * SCALE), pad + 18f * SCALE, y + 17f * SCALE, rowPaint)
                y += rowHeight
            }
            y += gap
        }
        drawSection(
            context.getString(R.string.recap_top_tracks),
            trackRows.map { "${it.item.title} · ${it.item.artistName}" },
        )
        drawSection(context.getString(R.string.recap_top_artists), artistRows.map { it.item })
        return bitmap
    }
}
