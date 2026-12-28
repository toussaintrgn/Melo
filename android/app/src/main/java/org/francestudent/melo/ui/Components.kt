package org.francestudent.melo.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlin.math.max
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import org.francestudent.melo.R
import org.francestudent.melo.data.PlaylistSummary
import org.francestudent.melo.model.Track
import org.francestudent.melo.model.formatDuration
import java.io.File
import kotlin.math.sin

/** Space taken by the floating bars at the bottom: lists scroll behind them. */
val LocalBarSpace = compositionLocalOf { 0.dp }

/** Tap with the small scale of the iOS buttons instead of a ripple. */
fun Modifier.pressable(
    scale: Float = 0.96f,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val isPressed by source.collectIsPressedAsState()
    val amount by animateFloatAsState(if (isPressed) 1f else 0f, label = "press")
    val haptic = LocalHapticFeedback.current
    graphicsLayer {
        scaleX = 1 - (1 - scale) * amount
        scaleY = scaleX
        alpha = 1 - 0.2f * amount
    }.clickable(source, indication = null, enabled = enabled, role = Role.Button) {
        if (Appearance.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
    }
}

/** Panel of the current theme: rounded or cut corners, outline width, optional hard ink shadow. */
fun Modifier.panel(fill: Color = Palette.surface, isHighlighted: Boolean = false): Modifier = composed {
    val look = Appearance.look
    val shape = look.panel.shape()
    val border = if (isHighlighted) Palette.accent else Palette.outline
    this
        .drawBehind {
            if (look.hasHardShadow) {
                val outline = shape.createOutline(size, layoutDirection, this)
                translate(left = 4.dp.toPx(), top = 4.dp.toPx()) { drawOutline(outline, Palette.outline) }
            }
        }
        .background(fill, shape)
        .background(if (isHighlighted) Palette.wash else Color.Transparent, shape)
        .border(look.outlineWidth.dp, border, shape)
}

/** Shape of a cover, following the theme or the user's choice. */
@Composable
fun artworkShape(size: Dp): Shape = when (Appearance.artworkCorners) {
    ArtworkCornerStyle.Theme -> Appearance.look.artworkShape(size)
    ArtworkCornerStyle.Rounded -> RoundedCornerShape(maxOf(8.dp, size * 0.14f))
    ArtworkCornerStyle.Square -> RoundedCornerShape(2.dp)
    ArtworkCornerStyle.Circle -> CircleShape
}

/** Text on one line, cut with an ellipsis. */
@Composable
fun Line(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    Text(text, modifier, color, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun Artwork(url: String?, size: Dp, modifier: Modifier = Modifier, filter: ColorFilter? = null) {
    // A leading slash is a file picked by the user as a playlist cover.
    val model: Any? = if (url != null && url.startsWith("/")) File(url) else url
    val shape = artworkShape(size)
    Box(modifier.size(size).clip(shape).background(Palette.elevated), Alignment.Center) {
        Icon(painterResource(R.drawable.ic_music_note), null, Modifier.size(size * 0.4f), Palette.dimmed)
        AsyncImage(model, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = filter)
    }
}

/** Cover of a local playlist: the image picked by the user, or the mosaic of its songs. */
@Composable
fun PlaylistCover(playlist: PlaylistSummary, size: Dp) {
    val cover = playlist.coverPath
    if (cover != null) Artwork(cover, size) else Mosaic(playlist.artworkUrls, size)
}

/** Cover of a playlist: its first four covers, or only the first one. */
@Composable
fun Mosaic(urls: List<String>, size: Dp, modifier: Modifier = Modifier, filter: ColorFilter? = null) {
    if (urls.size < 4) return Artwork(urls.firstOrNull(), size, modifier, filter)
    Box(modifier.size(size).clip(artworkShape(size))) {
        Column {
            for (row in urls.take(4).chunked(2)) {
                Row { for (url in row) Artwork(url, size / 2, filter = filter) }
            }
        }
    }
}

/** Square with an icon, used by the collections without a cover. */
@Composable
fun SymbolArtwork(@DrawableRes icon: Int, size: Dp, color: Color = Palette.accent) {
    Box(Modifier.size(size).clip(Appearance.look.tile.shape()).background(Palette.elevated), Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(size * 0.5f), color)
    }
}

@Composable
fun ActionIcon(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = LocalContentColor.current,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier.size(44.dp).pressable(enabled = enabled, onClick = onClick).alpha(if (enabled) 1f else 0.3f),
        Alignment.Center,
    ) { Icon(painterResource(icon), stringResource(label), Modifier.size(size), tint) }
}

/** Filled button, or a grey one when it is not [primary]. */
@Composable
fun MeloButton(
    @StringRes label: Int,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    primary: Boolean = true,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = Appearance.look.control.shape()
    Row(
        modifier
            .pressable(0.97f, enabled, onClick)
            .alpha(if (enabled) 1f else 0.5f)
            .clip(shape)
            .background(if (primary) Palette.fill else Palette.elevated)
            .border(1.dp, Palette.outline, shape)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp), Palette.text)
        Line(stringResource(label), Type.label(17.sp, FontWeight.Bold), color = Palette.text)
    }
}

@Composable
fun Chip(@StringRes label: Int, isSelected: Boolean, onClick: () -> Unit) {
    val shape = Appearance.look.control.shape()
    Box(
        Modifier
            .pressable(onClick = onClick)
            .clip(shape)
            .background(if (isSelected) Palette.fill else Palette.elevated)
            .border(1.dp, Palette.outline, shape)
            .heightIn(min = 36.dp)
            .padding(horizontal = 14.dp),
        Alignment.Center,
    ) { Text(stringResource(label), color = Palette.text, style = Type.label(15.sp, FontWeight.SemiBold)) }
}

/** Red square play button. */
@Composable
fun BigPlayButton(isPlaying: Boolean, size: Dp = 56.dp, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.pressable(enabled = enabled, onClick = onClick).size(size).clip(Appearance.look.play.shape()).background(Palette.fill),
        Alignment.Center,
    ) {
        Icon(
            painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
            stringResource(if (isPlaying) R.string.pause else R.string.play),
            Modifier.size(size * 0.6f),
            Palette.onFill,
        )
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: Pair<Int, () -> Unit>? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        val headingText = if (Appearance.look.uppercasesHeadings) title.uppercase() else title
        Line(headingText, Type.title3, Modifier.weight(1f).semantics { heading() })
        if (action != null) {
            Text(
                stringResource(action.first),
                Modifier.pressable(onClick = action.second),
                Palette.accent,
                style = Type.label(15.sp, FontWeight.SemiBold),
            )
        }
    }
}

/** Title in capitals only for the themes that write their headings that way. */
fun themedHeading(title: String): String = if (Appearance.look.uppercasesHeadings) title.uppercase() else title

/** Title of a tab, like the large titles of iOS. */
@Composable
fun LargeTitle(title: String, modifier: Modifier = Modifier) {
    Line(
        if (Appearance.look.uppercasesHeadings) title.uppercase() else title,
        Type.heading(37.4.sp),
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() },
    )
}

/** Round back button, with the actions of the page on the other side. */
@Composable
fun BackBar(onBack: () -> Unit, title: String = "", actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        GlassButton(R.drawable.ic_back, R.string.back, onClick = onBack)
        Text(
            title,
            Modifier.weight(1f),
            style = Type.heading(18.7.sp),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
fun GlassButton(@DrawableRes icon: Int, @StringRes label: Int, onClick: () -> Unit) {
    ActionIcon(icon, label, Modifier.glass(), size = 20.dp, onClick = onClick)
}

/** Round translucent surface of the floating bars and buttons. */
fun Modifier.glass(): Modifier =
    clip(CircleShape).background(Palette.solid.copy(alpha = 0.94f)).border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)

@Composable
fun Message(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 32.dp).padding(bottom = LocalBarSpace.current),
        Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) { content() }
}

@Composable
fun MessageText(@StringRes text: Int) {
    Text(stringResource(text), color = Palette.textSecondary, style = Type.body(15.sp), textAlign = TextAlign.Center)
}

/** Empty page: icon, title and what to do. */
@Composable
fun EmptyPage(@DrawableRes icon: Int, @StringRes title: Int, @StringRes message: Int) = Message {
    Icon(painterResource(icon), null, Modifier.size(56.dp), Palette.dimmed)
    Text(stringResource(title), style = Type.body(22.sp, FontWeight.Bold), textAlign = TextAlign.Center)
    MessageText(message)
}

/** Row of a song, the same in every list. */
@Composable
fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    onClick: () -> Unit,
    isPlaying: Boolean = isCurrent,
    isDownloaded: Boolean = false,
    note: String? = null,
    trailing: @Composable () -> Unit,
) {
    val density = Appearance.listDensity
    val artworkSize = density.artworkSize
    val rowPadding = density.rowPadding
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = rowPadding, bottom = rowPadding)
            .background(if (isCurrent) Palette.wash else Color.Transparent)
            .padding(vertical = rowPadding),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        SelectionBar(isCurrent)
        Box(contentAlignment = Alignment.Center) {
            Artwork(track.artworkUrl, artworkSize)
            if (isCurrent) {
                Spacer(Modifier.size(artworkSize).background(Color.Black.copy(alpha = 0.4f)))
                NowPlayingIndicator(isPlaying)
            }
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Line(
                track.title,
                Type.body(weight = FontWeight.Medium),
                color = if (isCurrent) Palette.accent else Palette.text,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                if (track.isExplicit) ExplicitBadge()
                if (isDownloaded) {
                    Icon(
                        painterResource(R.drawable.ic_downloaded),
                        stringResource(R.string.downloaded),
                        Modifier.size(13.dp),
                        Palette.accent,
                    )
                }
                val duration = track.durationSeconds?.let { formatDuration(it.toLong()) }
                Line(
                    note ?: listOfNotNull(track.artistName.ifEmpty { null }, duration).joinToString(" · "),
                    Type.caption,
                    color = Palette.textSecondary,
                )
            }
        }
        trailing()
    }
}

@Composable
private fun ExplicitBadge() {
    Box(Modifier.size(14.dp).border(1.dp, Palette.accent, androidx.compose.foundation.shape.RoundedCornerShape(4.dp)), Alignment.Center) {
        Text("E", color = Palette.accent, style = Type.body(9.sp, FontWeight.Bold))
    }
}

/** Three marks moving while the song plays. */
@Composable
private fun NowPlayingIndicator(isMoving: Boolean) {
    val time by produceState(0L, isMoving) {
        while (isMoving) withInfiniteAnimationFrameMillis { value = it }
    }
    Canvas(Modifier.size(19.dp, 16.dp)) {
        val mark = Size(2.5.dp.toPx(), 10.dp.toPx())
        for (index in 0..2) {
            val shift = if (isMoving) 3 * sin(time / 1000.0 * 6 - index * 0.9).toFloat() else 0f
            drawRect(Color.White, Offset((1.25f + index * 7).dp.toPx(), (3 + shift).dp.toPx()), mark)
        }
    }
}

/** Card of the horizontal shelves: cover and two lines. */
@Composable
fun ArtworkCard(
    title: String,
    subtitle: String,
    size: Dp = 148.dp,
    isRound: Boolean = false,
    onClick: () -> Unit,
    cover: @Composable (Dp) -> Unit,
) {
    val alignment = if (isRound) Alignment.CenterHorizontally else Alignment.Start
    Column(Modifier.pressable(onClick = onClick).width(size), horizontalAlignment = alignment) {
        Box(if (isRound) Modifier.clip(CircleShape) else Modifier) { cover(size) }
        Spacer(Modifier.height(8.dp))
        Line(title, Type.label(15.sp, FontWeight.SemiBold))
        Spacer(Modifier.height(2.dp))
        Line(subtitle, Type.caption, color = Palette.textSecondary)
    }
}
