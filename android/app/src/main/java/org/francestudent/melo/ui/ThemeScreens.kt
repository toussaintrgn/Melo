package org.francestudent.melo.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.francestudent.melo.R
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

// MARK: - Labels of the options

@StringRes
fun AppSkin.titleRes(): Int = when (this) {
    AppSkin.Vinyl -> R.string.theme_skin_vinyl
    AppSkin.Poster -> R.string.theme_skin_poster
    AppSkin.Arcade -> R.string.theme_skin_arcade
    AppSkin.Aurora -> R.string.theme_skin_aurora
    AppSkin.Hardtekk -> R.string.theme_skin_hardtekk
    AppSkin.WhiteGirl -> R.string.theme_skin_whitegirl
    AppSkin.Disco -> R.string.theme_skin_disco
    AppSkin.Lofi -> R.string.theme_skin_lofi
}

@StringRes
fun AppSkin.taglineRes(): Int = when (this) {
    AppSkin.Vinyl -> R.string.theme_skin_vinyl_tag
    AppSkin.Poster -> R.string.theme_skin_poster_tag
    AppSkin.Arcade -> R.string.theme_skin_arcade_tag
    AppSkin.Aurora -> R.string.theme_skin_aurora_tag
    AppSkin.Hardtekk -> R.string.theme_skin_hardtekk_tag
    AppSkin.WhiteGirl -> R.string.theme_skin_whitegirl_tag
    AppSkin.Disco -> R.string.theme_skin_disco_tag
    AppSkin.Lofi -> R.string.theme_skin_lofi_tag
}

@StringRes
fun SignatureArt.titleRes(): Int = when (this) {
    SignatureArt.Acid -> R.string.theme_sig_acid
    SignatureArt.Drift -> R.string.theme_sig_drift
    SignatureArt.Warehouse -> R.string.theme_sig_warehouse
    SignatureArt.Vapor -> R.string.theme_sig_vapor
    SignatureArt.Metal -> R.string.theme_sig_metal
    SignatureArt.Glitch -> R.string.theme_sig_glitch
    SignatureArt.Manga -> R.string.theme_sig_manga
    SignatureArt.Jazz -> R.string.theme_sig_jazz
    SignatureArt.Cathedral -> R.string.theme_sig_cathedral
    SignatureArt.Woodblock -> R.string.theme_sig_woodblock
}

@StringRes
fun SignatureArt.taglineRes(): Int = when (this) {
    SignatureArt.Acid -> R.string.theme_sig_acid_tag
    SignatureArt.Drift -> R.string.theme_sig_drift_tag
    SignatureArt.Warehouse -> R.string.theme_sig_warehouse_tag
    SignatureArt.Vapor -> R.string.theme_sig_vapor_tag
    SignatureArt.Metal -> R.string.theme_sig_metal_tag
    SignatureArt.Glitch -> R.string.theme_sig_glitch_tag
    SignatureArt.Manga -> R.string.theme_sig_manga_tag
    SignatureArt.Jazz -> R.string.theme_sig_jazz_tag
    SignatureArt.Cathedral -> R.string.theme_sig_cathedral_tag
    SignatureArt.Woodblock -> R.string.theme_sig_woodblock_tag
}

@StringRes
fun AppTheme.titleRes(): Int = when (this) {
    AppTheme.System -> R.string.theme_mode_system
    AppTheme.Light -> R.string.theme_mode_light
    AppTheme.Dark -> R.string.theme_mode_dark
}

@StringRes
fun AccentChoice.titleRes(): Int = when (this) {
    AccentChoice.Theme -> R.string.theme_accent_theme
    AccentChoice.Artwork -> R.string.theme_accent_artwork
    AccentChoice.Crimson -> R.string.theme_accent_crimson
    AccentChoice.Green -> R.string.theme_accent_green
    AccentChoice.Rose -> R.string.theme_accent_rose
    AccentChoice.Coral -> R.string.theme_accent_coral
    AccentChoice.Amber -> R.string.theme_accent_amber
    AccentChoice.Mint -> R.string.theme_accent_mint
    AccentChoice.Ocean -> R.string.theme_accent_ocean
    AccentChoice.Indigo -> R.string.theme_accent_indigo
    AccentChoice.Violet -> R.string.theme_accent_violet
    AccentChoice.Graphite -> R.string.theme_accent_graphite
}

@StringRes
fun PlayerBackgroundStyle.titleRes(): Int = when (this) {
    PlayerBackgroundStyle.Theme -> R.string.theme_playerbg_theme
    PlayerBackgroundStyle.ArtworkBlur -> R.string.theme_playerbg_artwork
    PlayerBackgroundStyle.Gradient -> R.string.theme_playerbg_gradient
    PlayerBackgroundStyle.Plain -> R.string.theme_playerbg_plain
}

@StringRes
fun ArtworkCornerStyle.titleRes(): Int = when (this) {
    ArtworkCornerStyle.Theme -> R.string.theme_corner_theme
    ArtworkCornerStyle.Rounded -> R.string.theme_corner_rounded
    ArtworkCornerStyle.Square -> R.string.theme_corner_square
    ArtworkCornerStyle.Circle -> R.string.theme_corner_circle
}

@StringRes
fun ListDensity.titleRes(): Int = when (this) {
    ListDensity.Comfortable -> R.string.theme_density_comfortable
    ListDensity.Compact -> R.string.theme_density_compact
}

@StringRes
fun MiniPlayerStyle.titleRes(): Int = when (this) {
    MiniPlayerStyle.Floating -> R.string.theme_mini_floating
    MiniPlayerStyle.Docked -> R.string.theme_mini_docked
}

@StringRes
fun AppIconChoice.titleRes(): Int = when (this) {
    AppIconChoice.Melon -> R.string.theme_icon_melon
    AppIconChoice.Vinyl -> R.string.theme_icon_vinyl
    AppIconChoice.Poster -> R.string.theme_icon_poster
    AppIconChoice.Arcade -> R.string.theme_icon_arcade
    AppIconChoice.Aurora -> R.string.theme_icon_aurora
    AppIconChoice.Hardtekk -> R.string.theme_icon_hardtekk
    AppIconChoice.WhiteGirl -> R.string.theme_icon_whitegirl
    AppIconChoice.Disco -> R.string.theme_icon_disco
    AppIconChoice.Lofi -> R.string.theme_icon_lofi
}

fun AppIconChoice.iconRes(): Int = when (this) {
    AppIconChoice.Melon -> R.mipmap.ic_launcher
    AppIconChoice.Vinyl -> R.mipmap.theme_ic_vinyl
    AppIconChoice.Poster -> R.mipmap.theme_ic_poster
    AppIconChoice.Arcade -> R.mipmap.theme_ic_arcade
    AppIconChoice.Aurora -> R.mipmap.theme_ic_aurora
    AppIconChoice.Hardtekk -> R.mipmap.theme_ic_hardtekk
    AppIconChoice.WhiteGirl -> R.mipmap.theme_ic_whitegirl
    AppIconChoice.Disco -> R.mipmap.theme_ic_disco
    AppIconChoice.Lofi -> R.mipmap.theme_ic_lofi
}

@StringRes
fun ThemeColorRole.titleRes(): Int = when (this) {
    ThemeColorRole.Background -> R.string.theme_role_background
    ThemeColorRole.Accent -> R.string.theme_role_accent
    ThemeColorRole.Fill -> R.string.theme_role_fill
    ThemeColorRole.OnFill -> R.string.theme_role_onFill
    ThemeColorRole.Second -> R.string.theme_role_second
    ThemeColorRole.TextSecondary -> R.string.theme_role_textSecondary
    ThemeColorRole.Surface -> R.string.theme_role_surface
    ThemeColorRole.Elevated -> R.string.theme_role_elevated
    ThemeColorRole.Field -> R.string.theme_role_field
    ThemeColorRole.Solid -> R.string.theme_role_solid
    ThemeColorRole.Outline -> R.string.theme_role_outline
}

@StringRes
fun BackdropKind.titleRes(): Int = when (this) {
    BackdropKind.Plain -> R.string.theme_backdrop_plain
    BackdropKind.Gradient -> R.string.theme_backdrop_gradient
    BackdropKind.Stripes -> R.string.theme_backdrop_stripes
    BackdropKind.Stars -> R.string.theme_backdrop_stars
    BackdropKind.Wood -> R.string.theme_backdrop_wood
    BackdropKind.Halftone -> R.string.theme_backdrop_halftone
    BackdropKind.Grid -> R.string.theme_backdrop_grid
    BackdropKind.Lights -> R.string.theme_backdrop_lights
    BackdropKind.Marble -> R.string.theme_backdrop_marble
    BackdropKind.PopStar -> R.string.theme_backdrop_popstar
    BackdropKind.DanceFloor -> R.string.theme_backdrop_dancefloor
    BackdropKind.Rain -> R.string.theme_backdrop_rain
    BackdropKind.Acid -> R.string.theme_backdrop_acid
    BackdropKind.Drift -> R.string.theme_backdrop_drift
    BackdropKind.Warehouse -> R.string.theme_backdrop_warehouse
    BackdropKind.Vapor -> R.string.theme_backdrop_vapor
    BackdropKind.Metal -> R.string.theme_backdrop_metal
    BackdropKind.Glitch -> R.string.theme_backdrop_glitch
    BackdropKind.Manga -> R.string.theme_backdrop_manga
    BackdropKind.Jazz -> R.string.theme_backdrop_jazz
    BackdropKind.Cathedral -> R.string.theme_backdrop_cathedral
    BackdropKind.Woodblock -> R.string.theme_backdrop_woodblock
}

@StringRes
fun StageKind.titleRes(): Int = when (this) {
    StageKind.Cover -> R.string.theme_stage_cover
    StageKind.Polaroid -> R.string.theme_stage_polaroid
    StageKind.Turntable -> R.string.theme_stage_turntable
    StageKind.Poster -> R.string.theme_stage_poster
    StageKind.Screen -> R.string.theme_stage_screen
    StageKind.Halo -> R.string.theme_stage_halo
    StageKind.Monument -> R.string.theme_stage_monument
    StageKind.Disc -> R.string.theme_stage_disc
    StageKind.MirrorBall -> R.string.theme_stage_mirrorball
    StageKind.Cassette -> R.string.theme_stage_cassette
    StageKind.Acid -> R.string.theme_stage_acid
    StageKind.Drift -> R.string.theme_stage_drift
    StageKind.Warehouse -> R.string.theme_stage_warehouse
    StageKind.Vapor -> R.string.theme_stage_vapor
    StageKind.Metal -> R.string.theme_stage_metal
    StageKind.Glitch -> R.string.theme_stage_glitch
    StageKind.Manga -> R.string.theme_stage_manga
    StageKind.Jazz -> R.string.theme_stage_jazz
    StageKind.Cathedral -> R.string.theme_stage_cathedral
    StageKind.Woodblock -> R.string.theme_stage_woodblock
}

@StringRes
fun ScrubberKind.titleRes(): Int = when (this) {
    ScrubberKind.Line -> R.string.theme_scrub_line
    ScrubberKind.Groove -> R.string.theme_scrub_groove
    ScrubberKind.Ink -> R.string.theme_scrub_ink
    ScrubberKind.Meter -> R.string.theme_scrub_meter
    ScrubberKind.Wave -> R.string.theme_scrub_wave
    ScrubberKind.Halftone -> R.string.theme_scrub_halftone
    ScrubberKind.Gloss -> R.string.theme_scrub_gloss
    ScrubberKind.Lights -> R.string.theme_scrub_lights
    ScrubberKind.Tape -> R.string.theme_scrub_tape
}

@StringRes
fun MarkKind.titleRes(): Int = when (this) {
    MarkKind.Dot -> R.string.theme_mark_dot
    MarkKind.Block -> R.string.theme_mark_block
    MarkKind.Pixels -> R.string.theme_mark_pixels
    MarkKind.Capsule -> R.string.theme_mark_capsule
    MarkKind.Slab -> R.string.theme_mark_slab
    MarkKind.Heart -> R.string.theme_mark_heart
    MarkKind.Sparkle -> R.string.theme_mark_sparkle
    MarkKind.Square -> R.string.theme_mark_square
}

@StringRes
fun ThemeTypeface.titleRes(): Int = when (this) {
    ThemeTypeface.Standard -> R.string.theme_tf_standard
    ThemeTypeface.Serif -> R.string.theme_tf_serif
    ThemeTypeface.Rounded -> R.string.theme_tf_rounded
    ThemeTypeface.Monospaced -> R.string.theme_tf_monospaced
}

@StringRes
fun ThemeTypeWidth.titleRes(): Int = when (this) {
    ThemeTypeWidth.Compressed -> R.string.theme_tw_compressed
    ThemeTypeWidth.Condensed -> R.string.theme_tw_condensed
    ThemeTypeWidth.Standard -> R.string.theme_tw_standard
    ThemeTypeWidth.Expanded -> R.string.theme_tw_expanded
}

@StringRes
fun ThemeTypeWeight.titleRes(): Int = when (this) {
    ThemeTypeWeight.Light -> R.string.theme_weight_light
    ThemeTypeWeight.Regular -> R.string.theme_weight_regular
    ThemeTypeWeight.Medium -> R.string.theme_weight_medium
    ThemeTypeWeight.SemiBold -> R.string.theme_weight_semibold
    ThemeTypeWeight.Bold -> R.string.theme_weight_bold
    ThemeTypeWeight.Heavy -> R.string.theme_weight_heavy
    ThemeTypeWeight.Black -> R.string.theme_weight_black
}

@StringRes
fun ThemeCornerKind.titleRes(): Int = when (this) {
    ThemeCornerKind.Rounded -> R.string.theme_rounded
    ThemeCornerKind.Cut -> R.string.theme_cut
}

// MARK: - Small shared pieces

@Composable
private fun ThemeSwitchRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            Modifier.weight(1f).padding(end = 8.dp),
            color = if (enabled) Palette.text else Palette.textSecondary,
            style = Type.body(15.sp),
        )
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedThumbColor = Palette.onFill, checkedTrackColor = Palette.fill),
        )
    }
}

@Composable
private fun ThemeSwitchRow(@StringRes label: Int, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    ThemeSwitchRow(stringResource(label), checked, enabled, onChange)
}

@Composable
private fun OptionRow(@StringRes title: Int, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressable(onClick = onClick).padding(vertical = 10.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Text(stringResource(title), Modifier.weight(1f), color = Palette.text, style = Type.body(15.sp))
        Text(value, color = Palette.accent, style = Type.label(14.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Simple list dialog: the caller gets the index of the chosen option. */
@Composable
private fun OptionDialog(title: String, options: List<String>, selected: Int, onClose: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(options.size) { index ->
                    Row(
                        Modifier.fillMaxWidth().pressable {
                            onPick(index)
                            onClose()
                        }.padding(vertical = 11.dp),
                        Arrangement.spacedBy(10.dp),
                        Alignment.CenterVertically,
                    ) {
                        if (index == selected) {
                            Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp), Palette.accent)
                        } else {
                            Spacer(Modifier.width(16.dp))
                        }
                        Text(options[index], color = if (index == selected) Palette.accent else Palette.text, style = Type.body(15.sp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun MessageDialog(message: String?, onClose: () -> Unit) {
    if (message == null) return
    AlertDialog(
        onDismissRequest = onClose,
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
private fun ThemeSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    display: String,
    steps: Int = 0,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), color = Palette.text, style = Type.body(15.sp))
            Text(display, color = Palette.textSecondary, style = Type.caption.copy(fontFeatureSettings = "tnum"))
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = Palette.accent,
                activeTrackColor = Palette.accent,
                inactiveTrackColor = Palette.outline,
            ),
        )
    }
}

@Composable
private fun ThemeSection(title: String) {
    SectionHeader(title, Modifier.padding(top = 20.dp, bottom = 6.dp))
}

@Composable
private fun ThemePanel(content: @Composable () -> Unit) {
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().panel().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}

// MARK: - Preview and cards

/** Live preview of the current appearance on a small panel. */
@Composable
fun AppearancePreview() {
    val look = Appearance.look
    val colors = look.colors
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().panel(fill = colors.field).padding(14.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(56.dp).clip(Appearance.look.artworkShape(56.dp)).background(colors.elevated),
                Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_music_note), null, Modifier.size(24.dp), colors.textSecondary) }
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.theme_preview_title),
                    style = headingStyleFor(look, 19.sp),
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(R.string.theme_preview_artist),
                    style = labelStyleFor(look, 13.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
            Box(Modifier.size(40.dp).clip(look.play.shape()).background(colors.fill), Alignment.Center) {
                Icon(painterResource(R.drawable.ic_play), null, Modifier.size(22.dp), colors.onFill)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(look.control.shape()).background(colors.fill).padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(stringResource(R.string.theme_preview_chip1), color = colors.onFill, style = labelStyleFor(look, 13.sp, FontWeight.SemiBold))
            }
            Box(Modifier.clip(look.control.shape()).background(colors.elevated).padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(stringResource(R.string.theme_preview_chip2), color = colors.text, style = labelStyleFor(look, 13.sp, FontWeight.SemiBold))
            }
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.theme_preview_song), color = colors.accent, style = labelStyleFor(look, 13.sp, FontWeight.SemiBold))
        }
    }
}

/** Small emblem of a theme: its giant word on the theme panel. */
@Composable
fun ThemeEmblem(look: ThemeLook, size: Dp, label: String) {
    val shape = look.panel.shape()
    Box(
        Modifier.size(size).clip(shape).background(look.colors.elevated).border(look.outlineWidth.dp, look.colors.outline, shape),
        Alignment.Center,
    ) {
        Text(
            label.take(4).uppercase(),
            color = look.colors.accent,
            style = headingStyleFor(look, (size.value * 0.30f).sp),
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}

/** Card of a theme: drawn with its own colors, shapes and typeface. */
@Composable
fun ThemeCard(
    look: ThemeLook,
    title: String,
    tagline: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    emblemLabel: String = title,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = look.colors
    val shape = look.panel.shape()
    Column(
        Modifier
            .fillMaxWidth()
            .pressable(0.98f, onClick = onClick)
            .clip(shape)
            .background(colors.background)
            .border(if (isSelected) 3.dp else look.outlineWidth.dp, if (isSelected) colors.accent else colors.outline, shape)
            .padding(12.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Top) {
            ThemeEmblem(look, 48.dp, emblemLabel)
            if (isSelected) {
                Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp), colors.accent)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                color = colors.text,
                style = headingStyleFor(look, 15.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                tagline,
                color = colors.textSecondary,
                style = labelStyleFor(look, 11.sp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.heightIn(min = 28.dp),
            )
        }
    }
}

/** Grid of all themes, original ones first then the signature ones. Also used by the onboarding. */
@Composable
fun SkinPickerGrid(modifier: Modifier = Modifier) {
    // Subscribe to every visible change of the appearance.
    Appearance.version
    val active = Appearance.customTheme
    data class Entry(
        val look: ThemeLook,
        val title: String,
        val tagline: String,
        val selected: Boolean,
        val emblem: String,
        val onClick: () -> Unit,
    )
    val cards = buildList {
        for (skin in AppSkin.entries) {
            val title = stringResource(skin.titleRes())
            add(
                Entry(
                    look = Looks.forSkin(skin, dark = !skin.preferredLight),
                    title = title,
                    tagline = stringResource(skin.taglineRes()),
                    selected = active == null && Appearance.skin == skin,
                    emblem = title,
                    onClick = { Appearance.apply(skin) },
                ),
            )
        }
        for (art in SignatureArt.entries) {
            val theme = SignatureThemes.theme(art)
            val title = stringResource(art.titleRes())
            add(
                Entry(
                    look = Looks.forCustom(theme, dark = theme.mode != AppTheme.Light),
                    title = title,
                    tagline = stringResource(art.taglineRes()),
                    selected = active?.id == theme.id,
                    emblem = art.word,
                    onClick = { Appearance.apply(theme) },
                ),
            )
        }
    }
    val columns = 2
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        for (row in cards.chunked(columns)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                for (entry in row) {
                    Box(Modifier.weight(1f)) {
                        ThemeCard(
                            look = entry.look,
                            title = entry.title,
                            tagline = entry.tagline,
                            isSelected = entry.selected,
                            onClick = entry.onClick,
                            emblemLabel = entry.emblem,
                        )
                    }
                }
                if (row.size < columns) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// MARK: - Themes page

private const val SUB_CUSTOM = "custom"
private const val SUB_GALLERY = "gallery"

/**
 * Theme, colors, app icon, appearance options and automatic theme.
 * Opened from the settings page; the editor and the other pages live inside.
 */
@Composable
fun ThemesPage(onBack: () -> Unit) {
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    var editor by remember { mutableStateOf<CustomTheme?>(null) }

    val edit = editor
    if (edit != null) {
        ThemeEditorPage(
            theme = edit,
            onClose = { saved ->
                editor = null
                if (saved != null) {
                    if (Appearance.customTheme?.id == saved.id) {
                        Appearance.apply(saved)
                    } else {
                        Appearance.save(saved)
                    }
                }
            },
        )
        return
    }
    when (sub) {
        SUB_CUSTOM -> CustomThemesPage(
            onBack = { sub = null },
            onEdit = { editor = it },
            onGallery = { sub = SUB_GALLERY },
        )
        SUB_GALLERY -> GalleryPage(onBack = { sub = SUB_CUSTOM })
        else -> MainThemesPage(onBack = onBack, onOpenCustom = { sub = SUB_CUSTOM })
    }
}

@Composable
private fun MainThemesPage(onBack: () -> Unit, onOpenCustom: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var message by remember { mutableStateOf<String?>(null) }
    var asksReset by remember { mutableStateOf(false) }
    Appearance.version
    val custom = Appearance.customTheme
    val activeName = custom?.let { theme ->
        SignatureThemes.artOf(theme.id)?.let { stringResource(it.titleRes()) } ?: theme.name
    } ?: ""
    MessageDialog(message, onClose = { message = null })
    if (asksReset) {
        AlertDialog(
            onDismissRequest = { asksReset = false },
            title = { Text(stringResource(R.string.theme_reset_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    asksReset = false
                    Appearance.reset()
                }) { Text(stringResource(R.string.theme_reset_action)) }
            },
            dismissButton = { TextButton(onClick = { asksReset = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    Column(Modifier.fillMaxSize()) {
        BackBar(onBack, stringResource(R.string.theme_title))
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = LocalBarSpace.current + 20.dp),
        ) {
            item(key = "title") { LargeTitle(stringResource(R.string.theme_title)) }
            item(key = "preview") { AppearancePreview() }
            item(key = "skins") {
                Box(Modifier.padding(horizontal = 16.dp).padding(top = 14.dp)) { SkinPickerGrid() }
            }
            item(key = "mine") {
                Box(Modifier.padding(top = 12.dp)) {
                    CollectionRow(
                        stringResource(R.string.theme_mine),
                        activeName,
                        onOpenCustom,
                    ) { SymbolArtwork(R.drawable.ic_edit, 52.dp) }
                }
            }
            item(key = "auto") { AutoThemeSection() }
            item(key = "colors") {
                ThemeSection(stringResource(R.string.theme_section_colors))
                ThemePanel {
                    ModeSelector()
                    Spacer(Modifier.height(6.dp))
                    AccentPicker()
                }
            }
            item(key = "icon") {
                ThemeSection(stringResource(R.string.theme_icon))
                AppIconSection()
            }
            item(key = "appearance") {
                ThemeSection(stringResource(R.string.theme_section_appearance))
                AppearanceOptions()
            }
            item(key = "actions") {
                Column(
                    Modifier.padding(horizontal = 16.dp).padding(top = 20.dp).fillMaxWidth(),
                    Arrangement.spacedBy(10.dp),
                ) {
                    MeloButton(R.string.theme_clear_cache, Modifier.fillMaxWidth(), R.drawable.ic_delete, primary = false) {
                        clearImageCache(context)
                        message = resources.getString(R.string.theme_cache_cleared)
                    }
                    MeloButton(R.string.theme_reset, Modifier.fillMaxWidth(), R.drawable.ic_update, primary = false) {
                        asksReset = true
                    }
                }
            }
            item(key = "about_gap") { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun ModeSelector() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.theme_mode), color = Palette.text, style = Type.body(15.sp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (mode in AppTheme.entries) {
                Chip(mode.titleRes(), Appearance.theme == mode) { Appearance.setTheme(mode) }
            }
        }
    }
}

@Composable
private fun AccentPicker() {
    val selected = Appearance.accent
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.theme_accent), color = Palette.text, style = Type.body(15.sp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            Arrangement.spacedBy(10.dp),
            Alignment.CenterVertically,
        ) {
            for (choice in AccentChoice.entries) {
                Box(
                    Modifier.size(44.dp).pressable { Appearance.setAccent(choice) },
                    Alignment.Center,
                ) {
                    val swatch = Modifier.size(34.dp).border(
                        if (selected == choice) 2.dp else 1.dp,
                        if (selected == choice) Palette.text else Palette.outline,
                        CircleShape,
                    )
                    if (choice == AccentChoice.Artwork) {
                        Box(
                            swatch.clip(CircleShape).background(
                                Brush.sweepGradient(
                                    listOf(Color(0xFFFF4FA8), Color(0xFFFFA24F), Color(0xFFFFEB4F), Color(0xFF5FE07A), Color(0xFF4F9FFF), Color(0xFFB04FFF), Color(0xFFFF4FA8)),
                                ),
                            ),
                            Alignment.Center,
                        ) { Icon(painterResource(R.drawable.ic_music_note), null, Modifier.size(16.dp), Color.White) }
                    } else {
                        val color = when (choice) {
                            AccentChoice.Theme -> Appearance.look.colors.accent
                            else -> Color(choice.value ?: 0xFF888888)
                        }
                        Box(swatch.clip(CircleShape).background(color))
                    }
                }
            }
        }
        Text(
            stringResource(if (selected == AccentChoice.Artwork) R.string.theme_accent_artwork_note else R.string.theme_accent_fixed_note),
            color = Palette.textSecondary,
            style = Type.caption,
        )
    }
}

@Composable
private fun AppIconSection() {
    val context = LocalContext.current
    var hasFailed by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    MessageDialog(message, onClose = { message = null })
    ThemePanel {
        ThemeSwitchRow(R.string.theme_icon_follows, Appearance.iconFollowsTheme) { Appearance.setIconFollowsTheme(it) }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
            Arrangement.spacedBy(14.dp),
        ) {
            for (choice in AppIconChoice.entries) {
                val isSelected = Appearance.appIcon == choice
                Column(
                    Modifier.pressable {
                        val done = Appearance.applyIcon(context, choice)
                        hasFailed = !done
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Image(
                        painterResource(choice.iconRes()),
                        stringResource(choice.titleRes()),
                        Modifier.size(58.dp).clip(RoundedCornerShape(14.dp)).border(
                            if (isSelected) 3.dp else 1.dp,
                            if (isSelected) Palette.accent else Palette.outline,
                            RoundedCornerShape(14.dp),
                        ),
                    )
                    Text(
                        stringResource(choice.titleRes()),
                        color = if (isSelected) Palette.text else Palette.textSecondary,
                        style = Type.caption,
                        maxLines = 1,
                    )
                }
            }
        }
        if (hasFailed) {
            Text(stringResource(R.string.theme_icon_failed), color = Palette.accent, style = Type.caption)
        }
    }
}

@Composable
private fun AutoThemeSection() {
    var picksDay by remember { mutableStateOf(false) }
    var picksNight by remember { mutableStateOf(false) }
    var picksDayHour by remember { mutableStateOf(false) }
    var picksNightHour by remember { mutableStateOf(false) }
    val skins = AppSkin.entries
    if (picksDay || picksNight) {
        OptionDialog(
            title = stringResource(if (picksDay) R.string.theme_auto_day else R.string.theme_auto_night),
            options = skins.map { stringResource(it.titleRes()) },
            selected = skins.indexOf(if (picksDay) Appearance.daySkin else Appearance.nightSkin),
            onClose = {
                picksDay = false
                picksNight = false
            },
            onPick = { index ->
                if (picksDay) Appearance.setDaySkin(skins[index]) else Appearance.setNightSkin(skins[index])
            },
        )
    }
    if (picksDayHour || picksNightHour) {
        val current = if (picksDayHour) Appearance.dayStart else Appearance.nightStart
        OptionDialog(
            title = stringResource(if (picksDayHour) R.string.theme_auto_day_start else R.string.theme_auto_night_start),
            options = (0..23).map { stringResource(R.string.theme_auto_day_suffix, it) },
            selected = current,
            onClose = {
                picksDayHour = false
                picksNightHour = false
            },
            onPick = { index ->
                if (picksDayHour) Appearance.setDayStart(index) else Appearance.setNightStart(index)
            },
        )
    }
    ThemePanel {
        ThemeSwitchRow(R.string.theme_auto, Appearance.autoThemeEnabled) { Appearance.setAutoThemeEnabled(it) }
        if (Appearance.autoThemeEnabled) {
            OptionRow(R.string.theme_auto_day, stringResource(Appearance.daySkin.titleRes())) { picksDay = true }
            OptionRow(R.string.theme_auto_day_start, stringResource(R.string.theme_auto_day_suffix, Appearance.dayStart)) {
                picksDayHour = true
            }
            OptionRow(R.string.theme_auto_night, stringResource(Appearance.nightSkin.titleRes())) { picksNight = true }
            OptionRow(R.string.theme_auto_night_start, stringResource(R.string.theme_auto_day_suffix, Appearance.nightStart)) {
                picksNightHour = true
            }
        }
    }
}

@Composable
private fun AppearanceOptions() {
    var dialog by remember { mutableStateOf<String?>(null) }
    fun close() { dialog = null }
    when (dialog) {
        "player" -> OptionDialog(
            title = stringResource(R.string.theme_player_bg),
            options = PlayerBackgroundStyle.entries.map { stringResource(it.titleRes()) },
            selected = PlayerBackgroundStyle.entries.indexOf(Appearance.playerBackground),
            onClose = ::close,
            onPick = { Appearance.setPlayerBackground(PlayerBackgroundStyle.entries[it]) },
        )
        "mini" -> OptionDialog(
            title = stringResource(R.string.theme_mini_player),
            options = MiniPlayerStyle.entries.map { stringResource(it.titleRes()) },
            selected = MiniPlayerStyle.entries.indexOf(Appearance.miniPlayerStyle),
            onClose = ::close,
            onPick = { Appearance.setMiniPlayerStyle(MiniPlayerStyle.entries[it]) },
        )
        "corners" -> OptionDialog(
            title = stringResource(R.string.theme_corners),
            options = ArtworkCornerStyle.entries.map { stringResource(it.titleRes()) },
            selected = ArtworkCornerStyle.entries.indexOf(Appearance.artworkCorners),
            onClose = ::close,
            onPick = { Appearance.setArtworkCorners(ArtworkCornerStyle.entries[it]) },
        )
        "density" -> OptionDialog(
            title = stringResource(R.string.theme_density),
            options = ListDensity.entries.map { stringResource(it.titleRes()) },
            selected = ListDensity.entries.indexOf(Appearance.listDensity),
            onClose = ::close,
            onPick = { Appearance.setListDensity(ListDensity.entries[it]) },
        )
    }
    ThemePanel {
        OptionRow(R.string.theme_player_bg, stringResource(Appearance.playerBackground.titleRes())) { dialog = "player" }
        OptionRow(R.string.theme_mini_player, stringResource(Appearance.miniPlayerStyle.titleRes())) { dialog = "mini" }
        OptionRow(R.string.theme_corners, stringResource(Appearance.artworkCorners.titleRes())) { dialog = "corners" }
        OptionRow(R.string.theme_density, stringResource(Appearance.listDensity.titleRes())) { dialog = "density" }
        ThemeSwitchRow(R.string.theme_moving, Appearance.movingBackdrops) { Appearance.setMovingBackdrops(it) }
        ThemeSwitchRow(R.string.theme_haptics, Appearance.hapticsEnabled) { Appearance.setHapticsEnabled(it) }
    }
}

// MARK: - My themes

@Composable
private fun CustomThemesPage(onBack: () -> Unit, onEdit: (CustomTheme) -> Unit, onGallery: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var asksBase by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<CustomTheme?>(null) }
    var deleting by remember { mutableStateOf<CustomTheme?>(null) }
    var linkImport by remember { mutableStateOf(false) }
    var codeFor by remember { mutableStateOf<CustomTheme?>(null) }
    Appearance.version
    val custom = Appearance.customThemes
    MessageDialog(message, onClose = { message = null })
    BackHandler { onBack() }

    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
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
                    message = resources.getString(R.string.theme_import_error)
                    return@launch
                }
                try {
                    val theme = ThemeSharing.theme(text)
                    Appearance.save(theme)
                    message = theme.name
                } catch (error: ThemeReadException) {
                    message = resources.getString(
                        if (error.error == ThemeReadError.NewerVersion) R.string.theme_import_newer else R.string.theme_import_error,
                    )
                }
            }
        }
    }

    if (asksBase) {
        val skins = AppSkin.entries
        OptionDialog(
            title = stringResource(R.string.theme_create),
            options = skins.map { stringResource(it.titleRes()) },
            selected = -1,
            onClose = { asksBase = false },
            onPick = { index ->
                val skin = skins[index]
                onEdit(CustomTheme.copying(skin, resources.getString(skin.titleRes())))
            },
        )
    }
    deleting?.let { theme ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.theme_delete_confirm)) },
            text = { Text(theme.name) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    Appearance.delete(theme)
                }) { Text(stringResource(R.string.theme_delete_theme)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    menuFor?.let { theme ->
        val isActive = Appearance.customTheme?.id == theme.id
        val signature = SignatureThemes.contains(theme)
        AlertDialog(
            onDismissRequest = { menuFor = null },
            title = { Text(theme.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!signature) {
                        DialogAction(R.string.theme_edit) {
                            menuFor = null
                            onEdit(theme)
                        }
                    }
                    DialogAction(R.string.theme_copy_to_mine) {
                        menuFor = null
                        Appearance.save(theme.duplicated())
                    }
                    DialogAction(R.string.theme_share_qr) {
                        menuFor = null
                        codeFor = theme
                    }
                    DialogAction(R.string.theme_share_file) {
                        menuFor = null
                        scope.launch {
                            try {
                                val directory = File(context.cacheDir, "shared")
                                val file = withContext(Dispatchers.IO) { ThemeSharing.writeFile(directory, theme) }
                                context.shareFile(file, "application/json")
                            } catch (_: IOException) {
                                message = resources.getString(R.string.theme_file_failed)
                            }
                        }
                    }
                    if (!signature) {
                        DialogAction(R.string.theme_delete_theme) {
                            menuFor = null
                            deleting = theme
                        }
                    }
                    if (isActive) {
                        Text(stringResource(R.string.theme_preview_song), color = Palette.textSecondary, style = Type.caption)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { menuFor = null }) { Text(stringResource(R.string.close)) } },
        )
    }
    if (linkImport) {
        ImportLinkDialog(
            onClose = { linkImport = false },
            onImport = { input ->
                linkImport = false
                try {
                    val theme = ThemeSharing.themeFromText(input)
                    Appearance.save(theme)
                    message = theme.name
                } catch (error: ThemeReadException) {
                    message = resources.getString(
                        if (error.error == ThemeReadError.NewerVersion) R.string.theme_import_newer else R.string.theme_import_error,
                    )
                }
            },
        )
    }
    codeFor?.let { theme -> ThemeCodeDialog(theme, onClose = { codeFor = null }) }

    Column(Modifier.fillMaxSize()) {
        BackBar(onBack, stringResource(R.string.theme_mine))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBarSpace.current + 20.dp)) {
            item(key = "title") { LargeTitle(stringResource(R.string.theme_mine)) }
            item(key = "intro") {
                Text(
                    stringResource(R.string.theme_create_help),
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = Palette.textSecondary,
                    style = Type.body(14.sp),
                )
                Column(Modifier.padding(horizontal = 16.dp).padding(top = 10.dp), Arrangement.spacedBy(10.dp)) {
                    MeloButton(R.string.theme_create, Modifier.fillMaxWidth(), R.drawable.ic_add) { asksBase = true }
                    MeloButton(R.string.theme_import_file, Modifier.fillMaxWidth(), R.drawable.ic_download, primary = false) {
                        import.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                    MeloButton(R.string.theme_import_link, Modifier.fillMaxWidth(), R.drawable.ic_share, primary = false) {
                        linkImport = true
                    }
                    Text(
                        stringResource(R.string.theme_scan_hint),
                        Modifier.padding(top = 2.dp),
                        color = Palette.textSecondary,
                        style = Type.caption,
                    )
                }
                Box(Modifier.padding(top = 10.dp)) {
                    CollectionRow(stringResource(R.string.theme_gallery), stringResource(R.string.theme_section_signature), onGallery) {
                        SymbolArtwork(R.drawable.ic_wand, 52.dp)
                    }
                }
            }
            item(key = "mine_header") {
                ThemeSection(stringResource(R.string.theme_section_mine))
                if (custom.isEmpty()) {
                    Text(
                        stringResource(R.string.theme_no_custom),
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        color = Palette.textSecondary,
                        style = Type.body(14.sp),
                    )
                }
            }
            items(custom, key = { it.id }) { theme ->
                ThemeRow(theme, isActive = Appearance.customTheme?.id == theme.id, onApply = { Appearance.apply(theme) }, onMenu = { menuFor = theme })
            }
            item(key = "sig_header") { ThemeSection(stringResource(R.string.theme_section_signature)) }
            items(SignatureArt.entries.toList(), key = { it.id }) { art ->
                val theme = SignatureThemes.theme(art)
                ThemeRow(
                    theme = theme,
                    isActive = Appearance.customTheme?.id == theme.id,
                    onApply = { Appearance.apply(theme) },
                    onMenu = { menuFor = theme },
                    title = stringResource(art.titleRes()),
                    tagline = stringResource(art.taglineRes()),
                )
            }
        }
    }
}

/** Alert shown when a `melo://theme` link opens the app: add the theme, with or without using it. */
@Composable
fun ReceivedThemeDialog(theme: CustomTheme?, onClose: () -> Unit) {
    val current = theme ?: return
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.theme_title)) },
        text = { Text(current.name) },
        confirmButton = {
            TextButton(onClick = {
                Appearance.apply(current)
                onClose()
            }) { Text(stringResource(R.string.theme_received_use)) }
        },
        dismissButton = {
            TextButton(onClick = {
                Appearance.save(current)
                onClose()
            }) { Text(stringResource(R.string.theme_received_add)) }
        },
    )
}

@Composable
private fun ImportLinkDialog(onClose: () -> Unit, onImport: (String) -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    fun paste() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val pasted = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
        if (!pasted.isNullOrBlank()) text = pasted.trim()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.theme_import_link)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.theme_link_label)) },
                    minLines = 3,
                )
                TextButton(onClick = { paste() }) { Text(stringResource(R.string.theme_paste)) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onImport(text) }, enabled = text.isNotBlank()) {
                Text(stringResource(R.string.theme_import_action))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ThemeCodeDialog(theme: CustomTheme, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val link = remember(theme) { ThemeSharing.link(theme) }
    val bitmap = remember(theme) { ThemeSharing.qrBitmap(theme, 720) }
    var copied by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(theme.name) },
        text = {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap.asImageBitmap(),
                        stringResource(R.string.theme_qr_accessibility, theme.name),
                        Modifier.size(220.dp),
                    )
                    Text(
                        stringResource(R.string.theme_qr_hint),
                        color = Palette.textSecondary,
                        style = Type.caption,
                        textAlign = TextAlign.Center,
                    )
                }
                if (link != null) {
                    Chip(R.string.theme_copy_link, copied) {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("Melo theme", link))
                        copied = true
                    }
                    Chip(R.string.theme_share_link, false) {
                        runCatching {
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
                            context.startActivity(Intent.createChooser(send, null))
                        }
                    }
                    if (bitmap != null) {
                        Chip(R.string.theme_share_image, false) {
                            scope.launch {
                                try {
                                    val directory = File(context.cacheDir, "shared").apply { mkdirs() }
                                    val safe = theme.name.map { if (it.isLetterOrDigit()) it else '-' }.joinToString("")
                                    val file = File(directory, "Theme-${safe.ifEmpty { "Melo" }}.png")
                                    withContext(Dispatchers.IO) {
                                        file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
                                    }
                                    context.shareFile(file, "image/png")
                                } catch (_: IOException) {
                                    failed = true
                                }
                            }
                        }
                    }
                    if (copied) {
                        Text(stringResource(R.string.theme_link_copied), color = Palette.accent, style = Type.caption)
                    }
                } else {
                    Text(stringResource(R.string.theme_import_error), color = Palette.accent, style = Type.caption)
                }
                if (failed) {
                    Text(stringResource(R.string.theme_file_failed), color = Palette.accent, style = Type.caption)
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
private fun DialogAction(@StringRes label: Int, onClick: () -> Unit) {
    Text(
        stringResource(label),
        Modifier.fillMaxWidth().pressable(onClick = onClick).padding(vertical = 11.dp),
        Palette.text,
        style = Type.body(15.sp),
    )
}

@Composable
private fun ThemeRow(
    theme: CustomTheme,
    isActive: Boolean,
    onApply: () -> Unit,
    onMenu: () -> Unit,
    title: String = theme.name,
    tagline: String? = null,
) {
    val look = Looks.forCustom(theme, dark = theme.mode != AppTheme.Light || Appearance.systemDark)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).pressable(0.98f, onClick = onApply)
            .clip(look.panel.shape()).background(Palette.surface)
            .border(if (isActive) 2.dp else look.outlineWidth.dp, if (isActive) Palette.accent else Palette.outline, look.panel.shape())
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        ThemeEmblem(look, 44.dp, title)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Line(title, Type.body(weight = FontWeight.SemiBold), color = if (isActive) Palette.accent else Palette.text)
            if (tagline != null) Line(tagline, Type.caption, color = Palette.textSecondary)
            else Line(stringResource(theme.base.titleRes()), Type.caption, color = Palette.textSecondary)
        }
        if (isActive) {
            Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), Palette.accent)
        }
        ActionIcon(R.drawable.ic_more, R.string.more, tint = Palette.textSecondary, onClick = onMenu)
    }
}

// MARK: - Theme editor

@Composable
private fun ThemeEditorPage(theme: CustomTheme, onClose: (CustomTheme?) -> Unit) {
    var draft by remember { mutableStateOf(theme.sanitized()) }
    val original = remember { theme.sanitized() }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var editsDark by rememberSaveable { mutableStateOf(false) }
    var seedText by remember { mutableStateOf("7c5cff") }
    var colorRole by remember { mutableStateOf<ThemeColorRole?>(null) }
    var optionDialog by remember { mutableStateOf<String?>(null) }
    var asksCancel by remember { mutableStateOf(false) }
    val pages = listOf(R.string.theme_page_colors, R.string.theme_page_shapes, R.string.theme_page_type, R.string.theme_page_player)

    LaunchedEffect(draft) { Appearance.preview(draft) }
    DisposableEffect(Unit) { onDispose { Appearance.endPreview() } }
    BackHandler { if (draft == original) onClose(null) else asksCancel = true }

    if (asksCancel) {
        AlertDialog(
            onDismissRequest = { asksCancel = false },
            title = { Text(stringResource(R.string.theme_leave_title)) },
            confirmButton = {
                TextButton(onClick = {
                    asksCancel = false
                    Appearance.endPreview()
                    onClose(null)
                }) { Text(stringResource(R.string.theme_leave)) }
            },
            dismissButton = { TextButton(onClick = { asksCancel = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    colorRole?.let { role ->
        val current = draft.colors.get(role).inMode(editsDark)
        ColorDialog(
            title = stringResource(role.titleRes()),
            initial = current,
            onClose = { colorRole = null },
            onPick = { picked ->
                val old = draft.colors.get(role)
                val pair = if (editsDark) HexPair(old.light, picked) else HexPair(picked, old.dark)
                draft = draft.copy(colors = draft.colors.with(role, pair))
            },
        )
    }
    optionDialog?.let { which ->
        when (which) {
            "seed" -> ColorDialog(
                title = stringResource(R.string.theme_seed),
                initial = seedText.toLongOrNull(16) ?: 0x7C5CFF,
                onClose = { optionDialog = null },
                onPick = { picked -> seedText = hex(picked) },
            )
            "backdrop" -> OptionDialog(
                title = stringResource(R.string.theme_backdrop),
                options = BackdropKind.entries.map { stringResource(it.titleRes()) },
                selected = BackdropKind.entries.indexOf(draft.backdrop),
                onClose = { optionDialog = null },
                onPick = { draft = draft.copy(backdrop = BackdropKind.entries[it]) },
            )
            "stage" -> OptionDialog(
                title = stringResource(R.string.theme_player_stage),
                options = StageKind.entries.map { stringResource(it.titleRes()) },
                selected = StageKind.entries.indexOf(draft.stage),
                onClose = { optionDialog = null },
                onPick = { draft = draft.copy(stage = StageKind.entries[it]) },
            )
            "scrubber" -> OptionDialog(
                title = stringResource(R.string.theme_scrubber),
                options = ScrubberKind.entries.map { stringResource(it.titleRes()) },
                selected = ScrubberKind.entries.indexOf(draft.scrubber),
                onClose = { optionDialog = null },
                onPick = { draft = draft.copy(scrubber = ScrubberKind.entries[it]) },
            )
            "mark" -> OptionDialog(
                title = stringResource(R.string.theme_mark),
                options = MarkKind.entries.map { stringResource(it.titleRes()) },
                selected = MarkKind.entries.indexOf(draft.mark),
                onClose = { optionDialog = null },
                onPick = { draft = draft.copy(mark = MarkKind.entries[it]) },
            )
            "base" -> OptionDialog(
                title = stringResource(R.string.theme_base),
                options = AppSkin.entries.map { stringResource(it.titleRes()) },
                selected = AppSkin.entries.indexOf(draft.base),
                onClose = { optionDialog = null },
                onPick = { draft = draft.copy(base = AppSkin.entries[it]) },
            )
            "typeface" -> OptionDialog(
                title = stringResource(R.string.theme_family),
                options = ThemeTypeface.entries.map { stringResource(it.titleRes()) },
                selected = ThemeTypeface.entries.indexOf(draft.typeface),
                onClose = { optionDialog = null },
                onPick = { draft = draft.copy(typeface = ThemeTypeface.entries[it]) },
            )
            "textWidth" -> OptionDialog(
                title = stringResource(R.string.theme_text_width),
                options = ThemeTypeWidth.entries.map { stringResource(it.titleRes()) },
                selected = ThemeTypeWidth.entries.indexOf(draft.textWidth),
                onClose = { optionDialog = null },
                onPick = { draft = draft.copy(textWidth = ThemeTypeWidth.entries[it]) },
            )
            "headingWidth" -> OptionDialog(
                title = stringResource(R.string.theme_heading_width),
                options = ThemeTypeWidth.entries.map { stringResource(it.titleRes()) },
                selected = ThemeTypeWidth.entries.indexOf(draft.headingWidth),
                onClose = { optionDialog = null },
                onPick = { draft = draft.copy(headingWidth = ThemeTypeWidth.entries[it]) },
            )
            "weight" -> OptionDialog(
                title = stringResource(R.string.theme_heading_weight),
                options = ThemeTypeWeight.entries.map { stringResource(it.titleRes()) },
                selected = ThemeTypeWeight.entries.indexOf(draft.headingWeight),
                onClose = { optionDialog = null },
                onPick = { draft = draft.copy(headingWeight = ThemeTypeWeight.entries[it]) },
            )
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            GlassButton(R.drawable.ic_close, R.string.cancel) {
                if (draft == original) onClose(null) else asksCancel = true
            }
            Text(
                stringResource(R.string.theme_editor),
                Modifier.weight(1f),
                style = Type.heading(18.7.sp),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.theme_save),
                Modifier.pressable { onClose(draft.sanitized()) }.padding(8.dp),
                Palette.accent,
                style = Type.label(16.sp, FontWeight.Bold),
            )
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { DraftPreview(draft, editsDark) }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                for ((index, label) in pages.withIndex()) {
                    Chip(label, page == index) { page = index }
                }
            }
            when (page) {
                0 -> EditorColors(
                    draft = draft,
                    onChange = { draft = it },
                    editsDark = editsDark,
                    onEditsDark = { editsDark = it },
                    seedText = seedText,
                    onSeedText = { seedText = it },
                    onPickSeed = { optionDialog = "seed" },
                    onPickColor = { colorRole = it },
                )
                1 -> EditorShapes(draft, onChange = { draft = it })
                2 -> EditorType(draft, onChange = { draft = it }, onDialog = { optionDialog = it })
                else -> EditorPlayer(draft, onChange = { draft = it }, onDialog = { optionDialog = it })
            }
        }
    }
}

@Composable
private fun EditorColors(
    draft: CustomTheme,
    onChange: (CustomTheme) -> Unit,
    editsDark: Boolean,
    onEditsDark: (Boolean) -> Unit,
    seedText: String,
    onSeedText: (String) -> Unit,
    onPickSeed: () -> Unit,
    onPickColor: (ThemeColorRole) -> Unit,
) {
    ThemeSection(stringResource(R.string.theme_title))
    ThemePanel {
        OutlinedTextField(
            value = draft.name,
            onValueChange = { onChange(draft.copy(name = it.take(CustomTheme.NAME_LIMIT))) },
            label = { Text(stringResource(R.string.theme_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            for (mode in AppTheme.entries) {
                Chip(mode.titleRes(), draft.mode == mode) { onChange(draft.copy(mode = mode)) }
            }
        }
    }
    ThemeSection(stringResource(R.string.theme_seed))
    ThemePanel {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
                    .background(Color(seedText.toLongOrNull(16)?.and(0xFFFFFF) ?: 0x7C5CFF))
                    .pressable(onClick = onPickSeed),
            )
            OutlinedTextField(
                value = seedText,
                onValueChange = { onSeedText(it.filter { ch -> ch.isLetterOrDigit() }.take(6)) },
                label = { Text("#") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        MeloButton(R.string.theme_seed_add, Modifier.fillMaxWidth(), primary = false) {
            seedText.toLongOrNull(16)?.let { seed -> onChange(draft.copy(colors = CustomColors.generated(seed))) }
        }
        Text(stringResource(R.string.theme_seed_help), color = Palette.textSecondary, style = Type.caption)
    }
    ThemeSection(stringResource(R.string.theme_color_details))
    ThemePanel {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip(R.string.theme_light, !editsDark) { onEditsDark(false) }
            Chip(R.string.theme_dark, editsDark) { onEditsDark(true) }
        }
        for (role in ThemeColorRole.entries) {
            val rgb = draft.colors.get(role).inMode(editsDark)
            Row(
                Modifier.fillMaxWidth().pressable { onPickColor(role) }.padding(vertical = 8.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(Color(rgb)).border(1.dp, Palette.outline, RoundedCornerShape(8.dp)))
                Text(stringResource(role.titleRes()), Modifier.weight(1f), color = Palette.text, style = Type.body(15.sp))
                Text("#${hex(rgb)}", color = Palette.textSecondary, style = Type.caption.copy(fontFeatureSettings = "tnum"))
            }
        }
        val readable = draft.colors == CustomColors.madeReadable(draft.colors)
        if (!readable) {
            Text(stringResource(R.string.theme_unreadable), color = Color(0xFFFF9F0A), style = Type.caption)
            MeloButton(R.string.theme_fix_contrast, Modifier.fillMaxWidth(), primary = false) {
                onChange(draft.copy(colors = CustomColors.madeReadable(draft.colors)))
            }
        }
    }
}

@Composable
private fun EditorShapes(draft: CustomTheme, onChange: (CustomTheme) -> Unit) {
    ThemeSection(stringResource(R.string.theme_corners_style))
    ThemePanel {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            for (corner in ThemeCornerKind.entries) {
                Chip(corner.titleRes(), draft.corner == corner) { onChange(draft.copy(corner = corner)) }
            }
        }
        ThemeSlider(stringResource(R.string.theme_panels), draft.panelRadius, 0f..40f, { onChange(draft.copy(panelRadius = it.roundToInt().toFloat())) }, draft.panelRadius.roundToInt().toString())
        ThemeSlider(stringResource(R.string.theme_tiles), draft.tileRadius, 0f..40f, { onChange(draft.copy(tileRadius = it.roundToInt().toFloat())) }, draft.tileRadius.roundToInt().toString())
        ThemeSlider(stringResource(R.string.theme_controls), draft.controlRadius, 0f..40f, { onChange(draft.copy(controlRadius = it.roundToInt().toFloat())) }, draft.controlRadius.roundToInt().toString())
        ThemeSlider(stringResource(R.string.theme_play_radius), draft.playRadius, 0f..40f, { onChange(draft.copy(playRadius = it.roundToInt().toFloat())) }, draft.playRadius.roundToInt().toString())
        ThemeSlider(stringResource(R.string.theme_artworks), draft.artworkRatio, 0f..0.5f, { onChange(draft.copy(artworkRatio = it)) }, "${(draft.artworkRatio * 100).roundToInt()} %")
    }
    ThemeSection(stringResource(R.string.theme_section_edges))
    ThemePanel {
        ThemeSlider(stringResource(R.string.theme_outline_width), draft.outlineWidth, 0f..5f, { onChange(draft.copy(outlineWidth = (it * 10).roundToInt() / 10f)) }, "${(draft.outlineWidth * 10).roundToInt() / 10f}")
        ThemeSlider(stringResource(R.string.theme_outline_opacity), draft.outlineOpacity, 0f..1f, { onChange(draft.copy(outlineOpacity = it)) }, "${(draft.outlineOpacity * 100).roundToInt()} %")
        ThemeSwitchRow(R.string.theme_outline_controls, draft.outlinesControls) { onChange(draft.copy(outlinesControls = it)) }
        ThemeSwitchRow(R.string.theme_hard_shadow, draft.hasHardShadow) { onChange(draft.copy(hasHardShadow = it)) }
    }
    ThemeSection(stringResource(R.string.theme_section_transparency))
    ThemePanel {
        ThemeSlider(stringResource(R.string.theme_panel_opacity), draft.panelOpacity, 0.2f..1f, { onChange(draft.copy(panelOpacity = it)) }, "${(draft.panelOpacity * 100).roundToInt()} %")
    }
}

@Composable
private fun EditorType(draft: CustomTheme, onChange: (CustomTheme) -> Unit, onDialog: (String) -> Unit) {
    ThemeSection(stringResource(R.string.theme_family))
    ThemePanel {
        OptionRow(R.string.theme_family, stringResource(draft.typeface.titleRes())) { onDialog("typeface") }
        OptionRow(R.string.theme_text_width, stringResource(draft.textWidth.titleRes())) { onDialog("textWidth") }
    }
    ThemeSection(stringResource(R.string.theme_section_titles))
    ThemePanel {
        OptionRow(R.string.theme_heading_width, stringResource(draft.headingWidth.titleRes())) { onDialog("headingWidth") }
        OptionRow(R.string.theme_heading_weight, stringResource(draft.headingWeight.titleRes())) { onDialog("weight") }
        ThemeSwitchRow(R.string.theme_uppercase, draft.uppercasesHeadings) { onChange(draft.copy(uppercasesHeadings = it)) }
    }
}

@Composable
private fun EditorPlayer(draft: CustomTheme, onChange: (CustomTheme) -> Unit, onDialog: (String) -> Unit) {
    ThemeSection(stringResource(R.string.theme_section_backdrop))
    ThemePanel {
        OptionRow(R.string.theme_backdrop, stringResource(draft.backdrop.titleRes())) { onDialog("backdrop") }
        if (draft.backdrop == BackdropKind.Marble) {
            OutlinedTextField(
                value = draft.backdropWord,
                onValueChange = { onChange(draft.copy(backdropWord = it.filter { ch -> ch.isLetterOrDigit() }.take(CustomTheme.WORD_LIMIT).uppercase())) },
                label = { Text(stringResource(R.string.theme_word)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (draft.backdrop != BackdropKind.Plain) {
            ThemeSlider(stringResource(R.string.theme_intensity), draft.backdropStrength, 0f..1f, { onChange(draft.copy(backdropStrength = it)) }, "${(draft.backdropStrength * 100).roundToInt()} %")
        }
    }
    ThemeSection(stringResource(R.string.theme_section_stage))
    ThemePanel {
        OptionRow(R.string.theme_player_stage, stringResource(draft.stage.titleRes())) { onDialog("stage") }
        ThemeSlider(stringResource(R.string.theme_stage_size), draft.stageScale, 0.6f..1f, { onChange(draft.copy(stageScale = it)) }, "${(draft.stageScale * 100).roundToInt()} %")
        OptionRow(R.string.theme_scrubber, stringResource(draft.scrubber.titleRes())) { onDialog("scrubber") }
    }
    ThemeSection(stringResource(R.string.theme_section_details))
    ThemePanel {
        OptionRow(R.string.theme_mark, stringResource(draft.mark.titleRes())) { onDialog("mark") }
        OptionRow(R.string.theme_base, stringResource(draft.base.titleRes())) { onDialog("base") }
        Text(stringResource(R.string.theme_base_help), color = Palette.textSecondary, style = Type.caption)
    }
}

/** Live preview of the theme being edited, in the chosen version (light or dark). */
@Composable
private fun DraftPreview(draft: CustomTheme, editsDark: Boolean) {
    val look = Looks.forCustom(draft, editsDark)
    val colors = look.colors
    val shape = look.panel.shape()
    Column(
        Modifier.fillMaxWidth().clip(shape).background(colors.background)
            .border(look.outlineWidth.dp, colors.outline, shape).padding(14.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(54.dp).clip(look.artworkShape(54.dp)).background(colors.elevated),
                Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_music_note), null, Modifier.size(24.dp), colors.textSecondary) }
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.theme_preview_title), style = headingStyleFor(look, 18.sp), color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.theme_preview_artist), style = labelStyleFor(look, 13.sp), color = colors.textSecondary, maxLines = 1)
            }
            Box(Modifier.size(38.dp).clip(look.play.shape()).background(colors.fill), Alignment.Center) {
                Icon(painterResource(R.drawable.ic_play), null, Modifier.size(22.dp), colors.onFill)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(look.control.shape()).background(colors.fill).padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(stringResource(R.string.theme_preview_chip1), color = colors.onFill, style = labelStyleFor(look, 13.sp, FontWeight.SemiBold))
            }
            Box(Modifier.clip(look.control.shape()).background(colors.elevated).padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(stringResource(R.string.theme_preview_chip2), color = colors.text, style = labelStyleFor(look, 13.sp, FontWeight.SemiBold))
            }
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.theme_preview_song), color = colors.accent, style = labelStyleFor(look, 13.sp, FontWeight.SemiBold))
        }
    }
}

/** Color picker without a library: hex field and red, green, blue sliders. */
@Composable
private fun ColorDialog(title: String, initial: Long, onClose: () -> Unit, onPick: (Long) -> Unit) {
    var rgb by remember { mutableStateOf(initial and 0xFFFFFF) }
    var hexText by remember { mutableStateOf(hex(initial)) }
    fun set(value: Long) {
        rgb = value and 0xFFFFFF
        hexText = hex(rgb)
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Color(rgb)).border(1.dp, Palette.outline, RoundedCornerShape(10.dp)))
                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { text ->
                            hexText = text.filter { it.isLetterOrDigit() }.take(6)
                            hexText.toLongOrNull(16)?.let { rgb = it and 0xFFFFFF }
                        },
                        label = { Text("#") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                for ((label, shift) in listOf("R" to 16, "G" to 8, "B" to 0)) {
                    val channel = ((rgb shr shift) and 0xFF).toInt()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$label $channel", Modifier.width(52.dp), color = Palette.textSecondary, style = Type.caption.copy(fontFeatureSettings = "tnum"))
                        Slider(
                            value = channel.toFloat(),
                            onValueChange = { value ->
                                val next = value.roundToInt().coerceIn(0, 255).toLong()
                                set((rgb and (0xFFL shl shift).inv()) or (next shl shift))
                            },
                            valueRange = 0f..255f,
                            colors = SliderDefaults.colors(thumbColor = Palette.accent, activeTrackColor = Palette.accent, inactiveTrackColor = Palette.outline),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onPick(rgb)
                onClose()
            }) { Text(stringResource(R.string.theme_save)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

// MARK: - Gallery

@Composable
private fun GalleryPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var loaded by remember { mutableStateOf<List<ThemeGallery.Item>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        failed = false
        loaded = null
        try {
            loaded = ThemeGallery.load()
        } catch (_: IOException) {
            failed = true
        }
    }
    BackHandler { onBack() }
    Column(Modifier.fillMaxSize()) {
        BackBar(onBack, stringResource(R.string.theme_gallery))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBarSpace.current + 20.dp)) {
            item(key = "title") { LargeTitle(stringResource(R.string.theme_gallery)) }
            when {
                failed -> item(key = "failed") {
                    Column(Modifier.fillMaxWidth().padding(24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                        MessageText(R.string.theme_gallery_failed)
                        MeloButton(R.string.retry) { attempt += 1 }
                    }
                }
                loaded == null -> item(key = "loading") {
                    Text(
                        stringResource(R.string.loading),
                        Modifier.fillMaxWidth().padding(24.dp),
                        Palette.textSecondary,
                        style = Type.body(15.sp),
                        textAlign = TextAlign.Center,
                    )
                }
                loaded!!.isEmpty() -> item(key = "empty") {
                    Text(
                        stringResource(R.string.theme_gallery_empty),
                        Modifier.fillMaxWidth().padding(24.dp),
                        Palette.textSecondary,
                        style = Type.body(15.sp),
                        textAlign = TextAlign.Center,
                    )
                }
                else -> items(loaded!!, key = { it.theme.id }) { item ->
                    GalleryRow(item, onApply = {
                        Appearance.apply(item.theme)
                        onBack()
                    })
                }
            }
            if (loaded != null) {
                item(key = "suggest") {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            stringResource(R.string.theme_gallery_suggest_note),
                            color = Palette.textSecondary,
                            style = Type.caption,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            stringResource(R.string.theme_gallery_suggest),
                            Modifier.pressable {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/toussaintrgn/Melo/tree/main/themes")),
                                    )
                                }
                            }.padding(4.dp),
                            Palette.accent,
                            style = Type.body(15.sp, FontWeight.SemiBold),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryRow(item: ThemeGallery.Item, onApply: () -> Unit) {
    val theme = item.theme
    val look = Looks.forCustom(theme, dark = theme.mode != AppTheme.Light || Appearance.systemDark)
    val isActive = Appearance.customTheme?.id == theme.id
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).pressable(0.98f, onClick = onApply)
            .clip(look.panel.shape()).background(Palette.surface)
            .border(if (isActive) 2.dp else look.outlineWidth.dp, if (isActive) Palette.accent else Palette.outline, look.panel.shape())
            .padding(12.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        ThemeEmblem(look, 48.dp, theme.name)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Line(theme.name, Type.body(weight = FontWeight.SemiBold), color = if (isActive) Palette.accent else Palette.text)
            Line(stringResource(R.string.theme_gallery_by, item.author), Type.caption, color = Palette.textSecondary)
            Line(stringResource(theme.base.titleRes()), Type.caption, color = Palette.textSecondary)
        }
        if (isActive) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), Palette.accent)
    }
}

// MARK: - About

@Composable
fun AboutPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
        } catch (_: Exception) {
            "?"
        }
    }
    BackHandler { onBack() }
    Column(Modifier.fillMaxSize()) {
        BackBar(onBack, stringResource(R.string.theme_about_title))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBarSpace.current + 20.dp)) {
            item(key = "title") {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_radio), null, Modifier.size(64.dp), Palette.accent)
                    Text("Melo", style = Type.title, color = Palette.text)
                    Text(stringResource(R.string.theme_about_version, version), color = Palette.textSecondary, style = Type.caption)
                }
            }
            item(key = "warning") {
                SectionHeader(stringResource(R.string.theme_about_warning), Modifier.padding(top = 8.dp, bottom = 8.dp))
                Column(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().panel().padding(14.dp),
                    Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.disclaimer), color = Palette.text, style = Type.body(15.sp))
                    Text(stringResource(R.string.theme_about_streaming), color = Palette.textSecondary, style = Type.body(14.sp))
                }
            }
            item(key = "privacy") {
                SectionHeader(stringResource(R.string.theme_about_privacy_title), Modifier.padding(top = 20.dp, bottom = 8.dp))
                Column(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().panel().padding(14.dp),
                    Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.theme_about_privacy), color = Palette.textSecondary, style = Type.body(14.sp))
                }
            }
            item(key = "libs") {
                SectionHeader(stringResource(R.string.theme_about_libs), Modifier.padding(top = 20.dp, bottom = 8.dp))
                Column(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().panel().padding(14.dp),
                    Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.theme_about_libs_note), color = Palette.textSecondary, style = Type.caption)
                    for ((name, url) in listOf(
                        "Media3" to "https://github.com/androidx/media",
                        "OkHttp" to "https://square.github.io/okhttp/",
                        "Coil" to "https://coil-kt.github.io/coil/",
                    )) {
                        Text(
                            name,
                            Modifier.fillMaxWidth().pressable {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                } catch (_: Exception) {
                                    // No browser on the device.
                                }
                            }.padding(vertical = 6.dp),
                            Palette.accent,
                            style = Type.body(15.sp, FontWeight.SemiBold),
                        )
                    }
                }
            }
        }
    }
}
