package org.francestudent.melo.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

// Appearance engine of Melo on Android, ported from the iOS `AppSkin`, `ThemeLook`, `CustomTheme`
// and `AppearanceOptions` models.

/** The 8 original themes. Never modified: a custom theme is always a separate copy. */
enum class AppSkin(val id: String) {
    Vinyl("vinyl"),
    Poster("poster"),
    Arcade("arcade"),
    Aurora("aurora"),
    Hardtekk("hardtekk"),
    WhiteGirl("whitegirl"),
    Disco("disco"),
    Lofi("lofi");

    /** Light or dark mode in which the theme was designed. */
    val preferredLight: Boolean get() = this == Poster || this == WhiteGirl

    companion object {
        fun fromId(id: String?): AppSkin? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

enum class AppTheme(val id: String) { System("system"), Light("light"), Dark("dark");

    companion object { fun fromId(id: String?): AppTheme = entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: System }
}

/** Shortcut for the chosen accent color. `value` is null for the theme color and the cover color. */
enum class AccentChoice(val id: String, val value: Long?) {
    Theme("theme", null),
    Artwork("artwork", null),
    Crimson("crimson", 0xFFFF3B3B),
    Green("green", 0xFF1DB954),
    Rose("rose", 0xFFFF4066),
    Coral("coral", 0xFFFF734D),
    Amber("amber", 0xFFFAB319),
    Mint("mint", 0xFF33C799),
    Ocean("ocean", 0xFF268CF2),
    Indigo("indigo", 0xFF5C5CF2),
    Violet("violet", 0xFFAD59F2),
    Graphite("graphite", 0xFF8E8E93);

    companion object { fun fromId(id: String?): AccentChoice = entries.firstOrNull { it.id == id } ?: Theme }
}

enum class PlayerBackgroundStyle(val id: String) { Theme("theme"), ArtworkBlur("artworkBlur"), Gradient("gradient"), Plain("plain");

    companion object { fun fromId(id: String?): PlayerBackgroundStyle = entries.firstOrNull { it.id == id } ?: Theme }
}

enum class ArtworkCornerStyle(val id: String) { Theme("theme"), Rounded("rounded"), Square("square"), Circle("circle");

    companion object { fun fromId(id: String?): ArtworkCornerStyle = entries.firstOrNull { it.id == id } ?: Theme }
}

enum class ListDensity(val id: String) {
    Comfortable("comfortable"), Compact("compact");

    val artworkSize: Dp get() = if (this == Comfortable) 52.dp else 40.dp
    val rowPadding: Dp get() = if (this == Comfortable) 4.dp else 0.dp

    companion object { fun fromId(id: String?): ListDensity = entries.firstOrNull { it.id == id } ?: Comfortable }
}

enum class MiniPlayerStyle(val id: String) { Floating("floating"), Docked("docked");

    companion object { fun fromId(id: String?): MiniPlayerStyle = entries.firstOrNull { it.id == id } ?: Floating }
}

/** App icon choices: the original melon and one per original theme. */
enum class AppIconChoice(val id: String, val alias: String) {
    Melon("melon", "IconMelon"),
    Vinyl("vinyl", "IconVinyl"),
    Poster("poster", "IconPoster"),
    Arcade("arcade", "IconArcade"),
    Aurora("aurora", "IconAurora"),
    Hardtekk("hardtekk", "IconHardtekk"),
    WhiteGirl("whitegirl", "IconWhitegirl"),
    Disco("disco", "IconDisco"),
    Lofi("lofi", "IconLofi");

    companion object {
        fun fromId(id: String?): AppIconChoice = entries.firstOrNull { it.id == id } ?: Melon
        fun of(skin: AppSkin): AppIconChoice = when (skin) {
            AppSkin.Vinyl -> Vinyl
            AppSkin.Poster -> Poster
            AppSkin.Arcade -> Arcade
            AppSkin.Aurora -> Aurora
            AppSkin.Hardtekk -> Hardtekk
            AppSkin.WhiteGirl -> WhiteGirl
            AppSkin.Disco -> Disco
            AppSkin.Lofi -> Lofi
        }
    }
}

enum class FontDesign { Default, Serif, Rounded, Monospaced }

enum class ThemeTypeface(val id: String, val design: FontDesign) {
    Standard("standard", FontDesign.Default),
    Serif("serif", FontDesign.Serif),
    Rounded("rounded", FontDesign.Rounded),
    Monospaced("monospaced", FontDesign.Monospaced);

    companion object { fun fromId(id: String?): ThemeTypeface = entries.firstOrNull { it.id == id } ?: Standard }
}

enum class ThemeTypeWidth(val id: String) {
    Compressed("compressed"), Condensed("condensed"), Standard("standard"), Expanded("expanded");

    companion object { fun fromId(id: String?): ThemeTypeWidth = entries.firstOrNull { it.id == id } ?: Standard }
}

enum class ThemeTypeWeight(val id: String, val weight: FontWeight) {
    Light("light", FontWeight.Light),
    Regular("regular", FontWeight.Normal),
    Medium("medium", FontWeight.Medium),
    SemiBold("semibold", FontWeight.SemiBold),
    Bold("bold", FontWeight.Bold),
    Heavy("heavy", FontWeight.ExtraBold),
    Black("black", FontWeight.Black);

    companion object { fun fromId(id: String?): ThemeTypeWeight = entries.firstOrNull { it.id == id } ?: Bold }
}

enum class ThemeCornerKind(val id: String) { Rounded("rounded"), Cut("cut");

    companion object { fun fromId(id: String?): ThemeCornerKind = entries.firstOrNull { it.id == id } ?: Rounded }
}

/** Drawing behind every screen. */
enum class BackdropKind(val id: String) {
    Plain("plain"), Gradient("gradient"), Stripes("stripes"), Stars("stars"), Wood("wood"),
    Halftone("halftone"), Grid("grid"), Lights("lights"), Marble("marble"), PopStar("popStar"),
    DanceFloor("danceFloor"), Rain("rain"),
    Acid("acid"), Drift("drift"), Warehouse("warehouse"), Vapor("vapor"), Metal("metal"),
    Glitch("glitch"), Manga("manga"), Jazz("jazz"), Cathedral("cathedral"), Woodblock("woodblock");

    val isSignature: Boolean get() = ordinal >= Acid.ordinal

    companion object {
        fun fromId(id: String?): BackdropKind = entries.firstOrNull { it.id == id } ?: Gradient
        fun of(skin: AppSkin): BackdropKind = when (skin) {
            AppSkin.Vinyl -> Wood
            AppSkin.Poster -> Halftone
            AppSkin.Arcade -> Grid
            AppSkin.Aurora -> Lights
            AppSkin.Hardtekk -> Marble
            AppSkin.WhiteGirl -> PopStar
            AppSkin.Disco -> DanceFloor
            AppSkin.Lofi -> Rain
        }
    }
}

/** Cover area of the full player. */
enum class StageKind(val id: String) {
    Cover("cover"), Polaroid("polaroid"), Turntable("turntable"), Poster("poster"), Screen("screen"),
    Halo("halo"), Monument("monument"), Disc("disc"), MirrorBall("mirrorBall"), Cassette("cassette"),
    Acid("acid"), Drift("drift"), Warehouse("warehouse"), Vapor("vapor"), Metal("metal"),
    Glitch("glitch"), Manga("manga"), Jazz("jazz"), Cathedral("cathedral"), Woodblock("woodblock");

    val isSignature: Boolean get() = ordinal >= Acid.ordinal

    companion object {
        fun fromId(id: String?): StageKind = entries.firstOrNull { it.id == id } ?: Cover
        fun of(skin: AppSkin): StageKind = when (skin) {
            AppSkin.Vinyl -> Turntable
            AppSkin.Poster -> Poster
            AppSkin.Arcade -> Screen
            AppSkin.Aurora -> Halo
            AppSkin.Hardtekk -> Monument
            AppSkin.WhiteGirl -> Disc
            AppSkin.Disco -> MirrorBall
            AppSkin.Lofi -> Cassette
        }
    }
}

enum class ScrubberKind(val id: String) {
    Line("line"), Groove("groove"), Ink("ink"), Meter("meter"), Wave("wave"), Halftone("halftone"),
    Gloss("gloss"), Lights("lights"), Tape("tape");

    companion object {
        fun fromId(id: String?): ScrubberKind = entries.firstOrNull { it.id == id } ?: Line
        fun of(skin: AppSkin): ScrubberKind = when (skin) {
            AppSkin.Vinyl -> Groove
            AppSkin.Poster -> Ink
            AppSkin.Arcade -> Meter
            AppSkin.Aurora -> Wave
            AppSkin.Hardtekk -> Halftone
            AppSkin.WhiteGirl -> Gloss
            AppSkin.Disco -> Lights
            AppSkin.Lofi -> Tape
        }
    }
}

enum class MarkKind(val id: String) {
    Dot("dot"), Block("block"), Pixels("pixels"), Capsule("capsule"), Slab("slab"), Heart("heart"),
    Sparkle("sparkle"), Square("square");

    companion object {
        fun fromId(id: String?): MarkKind = entries.firstOrNull { it.id == id } ?: Capsule
        fun of(skin: AppSkin): MarkKind = when (skin) {
            AppSkin.Vinyl -> Dot
            AppSkin.Poster -> Block
            AppSkin.Arcade -> Pixels
            AppSkin.Aurora -> Capsule
            AppSkin.Hardtekk -> Slab
            AppSkin.WhiteGirl -> Heart
            AppSkin.Disco -> Sparkle
            AppSkin.Lofi -> Square
        }
    }
}

/** Fill color to font setting, from a skin. */
internal fun AppSkin.fontDesign(): FontDesign = when (this) {
    AppSkin.Vinyl -> FontDesign.Serif
    AppSkin.Poster, AppSkin.Aurora, AppSkin.Hardtekk -> FontDesign.Default
    AppSkin.Arcade, AppSkin.Lofi -> FontDesign.Monospaced
    AppSkin.WhiteGirl -> FontDesign.Rounded
    AppSkin.Disco -> FontDesign.Serif
}

internal fun AppSkin.headingWeight(): ThemeTypeWeight = when (this) {
    AppSkin.Vinyl, AppSkin.Arcade -> ThemeTypeWeight.Bold
    AppSkin.Poster -> ThemeTypeWeight.Black
    AppSkin.Aurora -> ThemeTypeWeight.Light
    AppSkin.Hardtekk -> ThemeTypeWeight.Black
    AppSkin.WhiteGirl -> ThemeTypeWeight.Bold
    AppSkin.Disco -> ThemeTypeWeight.Heavy
    AppSkin.Lofi -> ThemeTypeWeight.SemiBold
}

// MARK: - Shapes

/** Rectangle with round corners, pill, or two cut opposite corners like an arcade panel. */
data class ThemeShapeSpec(val radius: Float, val cut: Boolean = false, val pill: Boolean = false) {
    fun shape(): Shape = when {
        pill -> RoundedCornerShape(percent = 50)
        cut -> CutCornerShape(topStart = radius.dp, bottomEnd = radius.dp)
        else -> RoundedCornerShape(radius.dp)
    }
}

// MARK: - Colors (pure ARGB values, light and dark)

/** Colors of one mode, as ARGB values (alpha included). */
data class ArgbColors(
    val background: Long,
    val surface: Long,
    val elevated: Long,
    val field: Long,
    val solid: Long,
    val textSecondary: Long,
    val accent: Long,
    val fill: Long,
    val onFill: Long,
    val second: Long,
    val outline: Long,
)

/** Resolved colors ready to draw. */
data class ThemeColors(
    val background: Color,
    val surface: Color,
    val elevated: Color,
    val field: Color,
    val solid: Color,
    val textSecondary: Color,
    val accent: Color,
    val fill: Color,
    val onFill: Color,
    val second: Color,
    val outline: Color,
    val text: Color,
)

private fun c(argb: Long): Color = Color(argb)

internal fun ArgbColors.resolve(dark: Boolean): ThemeColors {
    val bg = c(background)
    return ThemeColors(
        background = bg,
        surface = c(surface),
        elevated = c(elevated),
        field = c(field),
        solid = c(solid),
        textSecondary = c(textSecondary),
        accent = c(accent),
        fill = c(fill),
        onFill = c(onFill),
        second = c(second),
        outline = c(outline),
        text = if (dark) Color.White else Color.Black,
    )
}

/** Pure color math on 0xRRGGBB values: contrast, mixing, readable variants. Same as iOS `ThemeContrast`. */
object ThemeContrast {
    const val MINIMUM = 4.5

    fun luminance(hex: Long): Double {
        fun linear(shift: Int): Double {
            val value = ((hex shr shift) and 0xFF) / 255.0
            return if (value <= 0.03928) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(16) + 0.7152 * linear(8) + 0.0722 * linear(0)
    }

    fun ratio(first: Long, second: Long): Double {
        val a = luminance(first)
        val b = luminance(second)
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }

    /** `amount` 0 gives `from`, 1 gives `to`. RGB only. */
    fun mix(from: Long, to: Long, amount: Double): Long {
        fun channel(shift: Int): Long {
            val start = ((from shr shift) and 0xFF).toDouble()
            val end = ((to shr shift) and 0xFF).toDouble()
            return (start + (end - start) * amount).roundToInt().coerceIn(0, 255).toLong() shl shift
        }
        return channel(16) or channel(8) or channel(0)
    }

    /** Closest variant of `color` that can be read against `other`. */
    fun readable(color: Long, against: Long): Long {
        val target = if (ratio(0xFFFFFFL, against) > ratio(0x000000L, against)) 0xFFFFFFL else 0x000000L
        for (step in 0..20) {
            val candidate = mix(color, target, step / 20.0)
            if (ratio(candidate, against) >= MINIMUM) return candidate
        }
        return target
    }
}

// MARK: - Built-in themes

private data class SkinPalette(val light: ArgbColors, val dark: ArgbColors)

private fun colors(
    background: Pair<Number, Number>, surface: Pair<Number, Number>, elevated: Pair<Number, Number>,
    field: Pair<Number, Number>, solid: Pair<Number, Number>, textSecondary: Pair<Number, Number>,
    accent: Pair<Number, Number>, fill: Long, onFill: Long, second: Pair<Number, Number>, outline: Pair<Number, Number>,
) = SkinPalette(
    light = ArgbColors(background.first.toLong(), surface.first.toLong(), elevated.first.toLong(), field.first.toLong(), solid.first.toLong(), textSecondary.first.toLong(), accent.first.toLong(), fill, onFill, second.first.toLong(), outline.first.toLong()),
    dark = ArgbColors(background.second.toLong(), surface.second.toLong(), elevated.second.toLong(), field.second.toLong(), solid.second.toLong(), textSecondary.second.toLong(), accent.second.toLong(), fill, onFill, second.second.toLong(), outline.second.toLong()),
)

private fun SkinPalette.resolve(dark: Boolean): ThemeColors =
    (if (dark) this.dark else this.light).resolve(dark)

private val skinPalettes: Map<AppSkin, SkinPalette> = mapOf(
    AppSkin.Vinyl to colors(
        background = 0xFFF5EBDA to 0xFF1A120D, surface = 0xFFFFF9EE to 0xFF281C14,
        elevated = 0xFFE8D9C0 to 0xFF3A2A1F, field = 0xFFEFE3CF to 0xFF2F2219,
        solid = 0xFFFFF9EE to 0xFF33251B, textSecondary = 0xFF6B5443 to 0xFFC2AC96,
        accent = 0xFF9A430D to 0xFFE9A23B, fill = 0xFFE9A23B, onFill = 0xFF2A1703,
        second = 0xFFA83E1C to 0xFFE07B57, outline = 0x598A6A4E to 0x59C79B6B,
    ),
    AppSkin.Poster to colors(
        background = 0xFFF4F1E8 to 0xFF141414, surface = 0xFFFFFFFF to 0xFF1F1F1F,
        elevated = 0xFFFFD93B to 0xFF343434, field = 0xFFFFFFFF to 0xFF1F1F1F,
        solid = 0xFFFFFFFF to 0xFF262626, textSecondary = 0xFF4A4A4A to 0xFFC4C1B8,
        accent = 0xFFC41D0C to 0xFFFF6A55, fill = 0xFFFF5A40, onFill = 0xFF000000,
        second = 0xFF1F44D6 to 0xFF8FA6FF, outline = 0xFF111111 to 0xFFF4F1E8,
    ),
    AppSkin.Arcade to colors(
        background = 0xFFECEBFA to 0xFF08061A, surface = 0xFFFFFFFF to 0xFF130F30,
        elevated = 0xFFDAD6F5 to 0xFF221A4E, field = 0xFFE4E1F8 to 0xFF19143C,
        solid = 0xFFFFFFFF to 0xFF1A1440, textSecondary = 0xFF54498A to 0xFFB0A8E0,
        accent = 0xFFA80F78 to 0xFFFF5CC8, fill = 0xFFFF5CC8, onFill = 0xFF1F0018,
        second = 0xFF006B79 to 0xFF35F0E0, outline = 0x8C006B79 to 0x8C35F0E0,
    ),
    AppSkin.Aurora to colors(
        background = 0xFFEAF1F8 to 0xFF0A1224, surface = 0x99FFFFFF to 0x14FFFFFF,
        elevated = 0xCCFFFFFF to 0x21FFFFFF, field = 0xB3FFFFFF to 0x1AFFFFFF,
        solid = 0xFFF8FBFE to 0xFF1B2740, textSecondary = 0xFF48596E to 0xFFAFC0D6,
        accent = 0xFF0B6660 to 0xFF8FF0D0, fill = 0xFF8FF0D0, onFill = 0xFF04241C,
        second = 0xFF6248B8 to 0xFFB7A4FF, outline = 0x407D93AD to 0x29FFFFFF,
    ),
    AppSkin.Hardtekk to colors(
        background = 0xFFE9E9E7 to 0xFF0A0A0A, surface = 0xFFFAFAF9 to 0xFF161616,
        elevated = 0xFFD2D2D0 to 0xFF292929, field = 0xFFDDDDDB to 0xFF1E1E1E,
        solid = 0xFFF5F5F4 to 0xFF1B1B1B, textSecondary = 0xFF4A4A4A to 0xFFADADAD,
        accent = 0xFFB00012 to 0xFFFF4545, fill = 0xFFD91C26, onFill = 0xFFFFFFFF,
        second = 0xFF3A3A3A to 0xFFC9C9C9, outline = 0x592A2A2A to 0x33FFFFFF,
    ),
    AppSkin.WhiteGirl to colors(
        background = 0xFFFFE3F1 to 0xFF26061A, surface = 0xFFFFFFFF to 0xFF3A0F2A,
        elevated = 0xFFFFC4E2 to 0xFF541A3E, field = 0xFFFFD6EB to 0xFF451433,
        solid = 0xFFFFF7FB to 0xFF431230, textSecondary = 0xFF8A2C5E to 0xFFF0B3D3,
        accent = 0xFFB80064 to 0xFFFF7CC4, fill = 0xFFFF3DA5, onFill = 0xFF300019,
        second = 0xFF7A4FB5 to 0xFFCDB8FF, outline = 0x80FF3DA5 to 0x80FF7CC4,
    ),
    AppSkin.Disco to colors(
        background = 0xFFF8EFE6 to 0xFF170A24, surface = 0xFFFFFFFF to 0xFF25123A,
        elevated = 0xFFEBDCF0 to 0xFF381D55, field = 0xFFF0E4F3 to 0xFF2D1645,
        solid = 0xFFFFFBF5 to 0xFF2F184A, textSecondary = 0xFF5F4A70 to 0xFFC9B3DC,
        accent = 0xFF7A4E00 to 0xFFFFD166, fill = 0xFFFFD166, onFill = 0xFF2B1700,
        second = 0xFF9A1FA0 to 0xFFFF7AE0, outline = 0x668A6420 to 0x66FFD166,
    ),
    AppSkin.Lofi to colors(
        background = 0xFFEFEBDD to 0xFF1A211E, surface = 0xFFFAF7EC to 0xFF242D29,
        elevated = 0xFFDDE0CC to 0xFF33403A, field = 0xFFE5E4D3 to 0xFF2B3631,
        solid = 0xFFFAF7EC to 0xFF2C3732, textSecondary = 0xFF55604F to 0xFFAEBDB2,
        accent = 0xFF2F6148 to 0xFFA9D6B4, fill = 0xFFA9D6B4, onFill = 0xFF10281A,
        second = 0xFF9B4A34 to 0xFFF0A88C, outline = 0x596F7D68 to 0x59A9D6B4,
    ),
)

private data class SkinShapes(
    val panel: ThemeShapeSpec, val tile: ThemeShapeSpec, val control: ThemeShapeSpec, val play: ThemeShapeSpec,
    val artworkRatio: Float, val artworkMin: Float, val artworkCut: Boolean, val outlineWidth: Float,
    val hasHardShadow: Boolean, val outlinesControls: Boolean,
)

private val skinShapes: Map<AppSkin, SkinShapes> = mapOf(
    AppSkin.Vinyl to SkinShapes(
        ThemeShapeSpec(12f), ThemeShapeSpec(8f), ThemeShapeSpec(10f), ThemeShapeSpec(0f, pill = true),
        0.05f, 4f, false, 1f, false, false,
    ),
    AppSkin.Poster to SkinShapes(
        ThemeShapeSpec(0f), ThemeShapeSpec(0f), ThemeShapeSpec(0f), ThemeShapeSpec(0f),
        0f, 0f, false, 2.5f, true, true,
    ),
    AppSkin.Arcade to SkinShapes(
        ThemeShapeSpec(14f, cut = true), ThemeShapeSpec(9f, cut = true), ThemeShapeSpec(9f, cut = true),
        ThemeShapeSpec(14f, cut = true), 0.1f, 6f, true, 1.5f, false, true,
    ),
    AppSkin.Aurora to SkinShapes(
        ThemeShapeSpec(28f), ThemeShapeSpec(18f), ThemeShapeSpec(0f, pill = true), ThemeShapeSpec(0f, pill = true),
        0.18f, 10f, false, 1f, false, false,
    ),
    AppSkin.Hardtekk to SkinShapes(
        ThemeShapeSpec(0f), ThemeShapeSpec(0f), ThemeShapeSpec(0f), ThemeShapeSpec(0f),
        0f, 0f, false, 1f, false, true,
    ),
    AppSkin.WhiteGirl to SkinShapes(
        ThemeShapeSpec(24f), ThemeShapeSpec(18f), ThemeShapeSpec(0f, pill = true), ThemeShapeSpec(0f, pill = true),
        0.14f, 8f, false, 1.5f, false, false,
    ),
    AppSkin.Disco to SkinShapes(
        ThemeShapeSpec(18f), ThemeShapeSpec(14f), ThemeShapeSpec(0f, pill = true), ThemeShapeSpec(0f, pill = true),
        0.1f, 6f, false, 1f, false, false,
    ),
    AppSkin.Lofi to SkinShapes(
        ThemeShapeSpec(10f), ThemeShapeSpec(8f), ThemeShapeSpec(8f), ThemeShapeSpec(14f),
        0.06f, 4f, false, 1.5f, false, false,
    ),
)

/** Everything the views need to draw a theme, whether original, signature or custom. */
data class ThemeLook(
    /** Null for a custom or signature theme. */
    val builtIn: AppSkin?,
    /** Original theme that gives the emblem, app icon and widgets style. */
    val base: AppSkin,
    val isDark: Boolean,
    val colors: ThemeColors,
    val lightColors: ThemeColors,
    val darkColors: ThemeColors,
    val fontDesign: FontDesign,
    val headingWeight: FontWeight,
    val uppercasesHeadings: Boolean,
    val panel: ThemeShapeSpec,
    val tile: ThemeShapeSpec,
    val control: ThemeShapeSpec,
    val play: ThemeShapeSpec,
    val artworkRatio: Float,
    val artworkMin: Float,
    val artworkCut: Boolean,
    val outlineWidth: Float,
    val hasHardShadow: Boolean,
    val outlinesControls: Boolean,
    val backdrop: BackdropKind,
    val backdropStrength: Float,
    val backdropWord: String,
    val stage: StageKind,
    val stageScale: Float,
    val scrubber: ScrubberKind,
    val mark: MarkKind,
    /** Hardtekk keeps its monument drawers and its two condensed fonts. */
    val usesMonumentArt: Boolean,
    /** Text and labels use the Hardtekk condensed fonts. */
    val usesHardtekkFonts: Boolean,
) {
    fun artworkShape(size: Dp): Shape {
        val radius = if (artworkRatio <= 0f) 0.dp else max(artworkMin.dp, size * artworkRatio)
        return if (artworkCut) CutCornerShape(topStart = radius, bottomEnd = radius) else RoundedCornerShape(radius)
    }
}

/** Builders of [ThemeLook] from a skin or a custom theme. */
object Looks {
    fun forSkin(skin: AppSkin, dark: Boolean): ThemeLook {
        val palette = skinPalettes.getValue(skin)
        val shapes = skinShapes.getValue(skin)
        return ThemeLook(
            builtIn = skin,
            base = skin,
            isDark = dark,
            colors = palette.resolve(dark),
            lightColors = palette.light.resolve(false),
            darkColors = palette.dark.resolve(true),
            fontDesign = skin.fontDesign(),
            headingWeight = skin.headingWeight().weight,
            uppercasesHeadings = skin == AppSkin.Poster || skin == AppSkin.Hardtekk,
            panel = shapes.panel,
            tile = shapes.tile,
            control = shapes.control,
            play = shapes.play,
            artworkRatio = shapes.artworkRatio,
            artworkMin = shapes.artworkMin,
            artworkCut = shapes.artworkCut,
            outlineWidth = shapes.outlineWidth,
            hasHardShadow = shapes.hasHardShadow,
            outlinesControls = shapes.outlinesControls,
            backdrop = BackdropKind.of(skin),
            backdropStrength = 1f,
            backdropWord = if (skin == AppSkin.Hardtekk) "HARDTEKK" else "MELO",
            stage = StageKind.of(skin),
            stageScale = 1f,
            scrubber = ScrubberKind.of(skin),
            mark = MarkKind.of(skin),
            usesMonumentArt = skin == AppSkin.Hardtekk,
            usesHardtekkFonts = skin == AppSkin.Hardtekk,
        )
    }

    fun forCustom(theme: CustomTheme, dark: Boolean): ThemeLook {
        val source = theme.colors
        fun color(pair: HexPair, opacity: Float = 1f): Color {
            val rgb = if (dark) pair.dark else pair.light
            return Color(rgb).copy(alpha = opacity)
        }
        val text = if (dark) Color.White else Color.Black
        val outline = color(source.outline, theme.outlineOpacity)
        val colors = ThemeColors(
            background = color(source.background),
            surface = color(source.surface, theme.panelOpacity),
            elevated = color(source.elevated, theme.panelOpacity),
            field = color(source.field, theme.panelOpacity),
            solid = color(source.solid),
            textSecondary = color(source.textSecondary),
            accent = color(source.accent),
            fill = color(source.fill),
            onFill = color(source.onFill),
            second = color(source.second),
            outline = outline,
            text = text,
        )
        fun resolved(darkMode: Boolean): ThemeColors {
            fun col(pair: HexPair, opacity: Float = 1f) = Color(if (darkMode) pair.dark else pair.light).copy(alpha = opacity)
            return ThemeColors(
                background = col(source.background),
                surface = col(source.surface, theme.panelOpacity),
                elevated = col(source.elevated, theme.panelOpacity),
                field = col(source.field, theme.panelOpacity),
                solid = col(source.solid),
                textSecondary = col(source.textSecondary),
                accent = col(source.accent),
                fill = col(source.fill),
                onFill = col(source.onFill),
                second = col(source.second),
                outline = col(source.outline, theme.outlineOpacity),
                text = if (darkMode) Color.White else Color.Black,
            )
        }
        val shape = { radius: Float -> if (theme.corner == ThemeCornerKind.Cut) ThemeShapeSpec(radius, cut = true) else ThemeShapeSpec(radius) }
        val hardtekkFonts = theme.base == AppSkin.Hardtekk && theme.typeface == ThemeTypeface.Standard
        return ThemeLook(
            builtIn = null,
            base = theme.base,
            isDark = dark,
            colors = colors,
            lightColors = resolved(false),
            darkColors = resolved(true),
            fontDesign = theme.typeface.design,
            headingWeight = theme.headingWeight.weight,
            uppercasesHeadings = theme.uppercasesHeadings,
            panel = shape(theme.panelRadius),
            tile = shape(theme.tileRadius),
            control = shape(theme.controlRadius),
            play = shape(theme.playRadius),
            artworkRatio = theme.artworkRatio,
            artworkMin = 0f,
            artworkCut = theme.corner == ThemeCornerKind.Cut,
            outlineWidth = theme.outlineWidth,
            hasHardShadow = theme.hasHardShadow,
            outlinesControls = theme.outlinesControls,
            backdrop = theme.backdrop,
            backdropStrength = theme.backdropStrength,
            backdropWord = theme.backdropWord,
            stage = theme.stage,
            stageScale = theme.stageScale,
            scrubber = theme.scrubber,
            mark = theme.mark,
            usesMonumentArt = false,
            usesHardtekkFonts = hardtekkFonts,
        )
    }
}


/** True when [hour] (0..23) is in the night range of the automatic theme. */
fun isNightHour(hour: Int, dayStart: Int, nightStart: Int): Boolean =
    if (dayStart <= nightStart) hour < dayStart || hour >= nightStart
    else hour >= nightStart && hour < dayStart

// MARK: - Custom themes

/** One color for light mode, one for dark mode (0xRRGGBB). */
data class HexPair(val light: Long, val dark: Long) {
    fun inMode(dark: Boolean): Long = if (dark) this.dark else this.light

    companion object {
        fun parse(text: String): HexPair? {
            val parts = text.trim().split("/")
            if (parts.size != 2) return null
            val light = parts[0].removePrefix("#").toLongOrNull(16) ?: return null
            val dark = parts[1].removePrefix("#").toLongOrNull(16) ?: return null
            return HexPair(light and 0xFFFFFF, dark and 0xFFFFFF)
        }
    }
}

fun hex(value: Long): String = "%06x".format(value and 0xFFFFFF)

/** The 11 editable colors of a custom theme. Order of the editor like on iOS. */
enum class ThemeColorRole(val key: String) {
    Background("background"), Accent("accent"), Fill("fill"), OnFill("onFill"), Second("second"),
    TextSecondary("textSecondary"), Surface("surface"), Elevated("elevated"), Field("field"),
    Solid("solid"), Outline("outline");

    companion object { fun fromKey(key: String): ThemeColorRole? = entries.firstOrNull { it.key == key } }
}

data class CustomColorSet(
    val background: HexPair,
    val surface: HexPair,
    val elevated: HexPair,
    val field: HexPair,
    val solid: HexPair,
    val textSecondary: HexPair,
    val accent: HexPair,
    val fill: HexPair,
    val onFill: HexPair,
    val second: HexPair,
    val outline: HexPair,
) {
    fun get(role: ThemeColorRole): HexPair = when (role) {
        ThemeColorRole.Background -> background
        ThemeColorRole.Accent -> accent
        ThemeColorRole.Fill -> fill
        ThemeColorRole.OnFill -> onFill
        ThemeColorRole.Second -> second
        ThemeColorRole.TextSecondary -> textSecondary
        ThemeColorRole.Surface -> surface
        ThemeColorRole.Elevated -> elevated
        ThemeColorRole.Field -> field
        ThemeColorRole.Solid -> solid
        ThemeColorRole.Outline -> outline
    }

    fun with(role: ThemeColorRole, pair: HexPair): CustomColorSet = when (role) {
        ThemeColorRole.Background -> copy(background = pair)
        ThemeColorRole.Accent -> copy(accent = pair)
        ThemeColorRole.Fill -> copy(fill = pair)
        ThemeColorRole.OnFill -> copy(onFill = pair)
        ThemeColorRole.Second -> copy(second = pair)
        ThemeColorRole.TextSecondary -> copy(textSecondary = pair)
        ThemeColorRole.Surface -> copy(surface = pair)
        ThemeColorRole.Elevated -> copy(elevated = pair)
        ThemeColorRole.Field -> copy(field = pair)
        ThemeColorRole.Solid -> copy(solid = pair)
        ThemeColorRole.Outline -> copy(outline = pair)
    }
}

object CustomColors {
    private fun rgbToHsv(hex: Long): FloatArray {
        val r = ((hex shr 16) and 0xFF) / 255f
        val g = ((hex shr 8) and 0xFF) / 255f
        val b = (hex and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        var h = 0f
        if (delta > 0f) {
            h = when (max) {
                r -> ((g - b) / delta) % 6f
                g -> (b - r) / delta + 2f
                else -> (r - g) / delta + 4f
            } / 6f
            if (h < 0f) h += 1f
        }
        val s = if (max == 0f) 0f else delta / max
        return floatArrayOf(h, s, max)
    }

    private fun hsvToRgb(hue: Float, sat: Float, value: Float): Long {
        val h = ((hue % 1f) + 1f) % 1f * 6f
        val i = h.toInt()
        val f = h - i
        val p = value * (1f - sat)
        val q = value * (1f - sat * f)
        val t = value * (1f - sat * (1f - f))
        val (r, g, b) = when (i % 6) {
            0 -> Triple(value, t, p)
            1 -> Triple(q, value, p)
            2 -> Triple(p, value, t)
            3 -> Triple(p, q, value)
            4 -> Triple(t, p, value)
            else -> Triple(value, p, q)
        }
        return ((r * 255f).roundToInt().coerceIn(0, 255).toLong() shl 16) or
            ((g * 255f).roundToInt().coerceIn(0, 255).toLong() shl 8) or
            (b * 255f).roundToInt().coerceIn(0, 255).toLong()
    }

    /** Whole palette, light and dark, built from one color. Same rules as iOS. */
    fun generated(seed: Long): CustomColorSet {
        val seedRgb = seed and 0xFFFFFF
        val hsv = rgbToHsv(seedRgb)
        val baseHue = hsv[0]
        val strength = min(1f, hsv[1] * 1.5f)
        fun tone(sat: Float, brightness: Float, shift: Float = 0f): Long =
            hsvToRgb(baseHue + shift, sat * strength, brightness)
        fun pair(light: Long, dark: Long) = HexPair(light, dark)
        return CustomColorSet(
            background = pair(tone(0.06f, 0.97f), tone(0.55f, 0.1f)),
            surface = pair(tone(0.02f, 1f), tone(0.5f, 0.17f)),
            elevated = pair(tone(0.16f, 0.95f), tone(0.5f, 0.27f)),
            field = pair(tone(0.1f, 0.95f), tone(0.5f, 0.21f)),
            solid = pair(tone(0.02f, 1f), tone(0.5f, 0.21f)),
            textSecondary = pair(tone(0.5f, 0.42f), tone(0.18f, 0.8f)),
            accent = pair(tone(0.9f, 0.6f), tone(0.55f, 1f)),
            fill = pair(seedRgb, seedRgb),
            onFill = pair(0xFFFFFFL, 0xFFFFFFL),
            second = pair(tone(0.8f, 0.55f, 0.42f), tone(0.5f, 1f, 0.42f)),
            outline = pair(tone(0.6f, 0.5f), tone(0.35f, 0.9f)),
        ).let { madeReadable(it) }
    }

    /** Adjusts only the colors that could not be read, in both modes. Same rules as iOS. */
    fun madeReadable(colors: CustomColorSet): CustomColorSet {
        var result = colors
        for (dark in listOf(false, true)) {
            val text = if (dark) 0xFFFFFFL else 0x000000L
            fun fix(pair: HexPair, against: Long): HexPair {
                val fixed = ThemeContrast.readable(pair.inMode(dark), against)
                return if (dark) HexPair(pair.light, fixed) else HexPair(fixed, pair.dark)
            }
            for (role in listOf(ThemeColorRole.Background, ThemeColorRole.Surface, ThemeColorRole.Elevated, ThemeColorRole.Field, ThemeColorRole.Solid)) {
                result = result.with(role, fix(result.get(role), text))
            }
            val back = result.background.inMode(dark)
            result = result.with(ThemeColorRole.TextSecondary, fix(result.textSecondary, back))
            result = result.with(ThemeColorRole.Accent, fix(result.accent, back))
            val fixedOnFill = ThemeContrast.readable(result.onFill.inMode(dark), result.fill.inMode(dark))
            result = result.with(
                ThemeColorRole.OnFill,
                if (dark) HexPair(result.onFill.light, fixedOnFill) else HexPair(fixedOnFill, result.onFill.dark),
            )
        }
        return result
    }
}

/** Theme made by the user. The 8 original themes are never modified. */
data class CustomTheme(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    /** Original theme it comes from: gives the emblem, the app icon and the widgets style. */
    val base: AppSkin = AppSkin.Vinyl,
    val mode: AppTheme = AppTheme.System,
    val colors: CustomColorSet = CustomColors.generated(0x7C5CFF),
    val typeface: ThemeTypeface = ThemeTypeface.Standard,
    val textWidth: ThemeTypeWidth = ThemeTypeWidth.Standard,
    val headingWidth: ThemeTypeWidth = ThemeTypeWidth.Standard,
    val headingWeight: ThemeTypeWeight = ThemeTypeWeight.Bold,
    val uppercasesHeadings: Boolean = false,
    val corner: ThemeCornerKind = ThemeCornerKind.Rounded,
    val panelRadius: Float = 16f,
    val tileRadius: Float = 12f,
    val controlRadius: Float = 24f,
    val playRadius: Float = 40f,
    /** Corner of the covers, as a part of their size. 0.5 is a circle. */
    val artworkRatio: Float = 0.1f,
    val outlineWidth: Float = 1f,
    val outlineOpacity: Float = 0.35f,
    val panelOpacity: Float = 1f,
    val hasHardShadow: Boolean = false,
    val outlinesControls: Boolean = false,
    val backdrop: BackdropKind = BackdropKind.Gradient,
    val backdropStrength: Float = 1f,
    /** Only used by the giant word background. */
    val backdropWord: String = "MELO",
    val stage: StageKind = StageKind.Cover,
    val stageScale: Float = 1f,
    val scrubber: ScrubberKind = ScrubberKind.Line,
    val mark: MarkKind = MarkKind.Capsule,
) {
    /** Independent copy of this theme. */
    fun duplicated(): CustomTheme = copy(id = UUID.randomUUID().toString(), name = "$name copie").sanitized()

    /** Values kept in the range of the editor, whatever a received file contains. */
    fun sanitized(): CustomTheme {
        fun clamp(value: Float, low: Float, high: Float): Float {
            if (!value.isFinite()) return low
            return ((value.coerceIn(low, high) * 100f).roundToInt() / 100f)
        }
        val trimmed = name.trim()
        val word = backdropWord.filter { it.isLetterOrDigit() }
        return copy(
            name = trimmed.ifEmpty { DEFAULT_NAME }.take(NAME_LIMIT),
            backdropWord = word.ifEmpty { "MELO" }.take(WORD_LIMIT).uppercase(),
            panelRadius = clamp(panelRadius, 0f, 40f),
            tileRadius = clamp(tileRadius, 0f, 40f),
            controlRadius = clamp(controlRadius, 0f, 40f),
            playRadius = clamp(playRadius, 0f, 40f),
            artworkRatio = clamp(artworkRatio, 0f, 0.5f),
            outlineWidth = clamp(outlineWidth, 0f, 5f),
            outlineOpacity = clamp(outlineOpacity, 0f, 1f),
            panelOpacity = clamp(panelOpacity, 0.2f, 1f),
            backdropStrength = clamp(backdropStrength, 0f, 1f),
            stageScale = clamp(stageScale, 0.6f, 1f),
        )
    }

    companion object {
        const val NAME_LIMIT = 40
        const val WORD_LIMIT = 9
        const val DEFAULT_NAME = "Mon thème"

        /**
         * Starting point of the editor: same look as [skin], every value can then be changed.
         * Translucent panels are flattened on the background, so they can be edited.
         */
        fun copying(skin: AppSkin, displayName: String): CustomTheme {
            val palette = skinPalettes.getValue(skin)
            fun flat(pair: (ArgbColors) -> Long): HexPair {
                val lightPair = pair(palette.light)
                val darkPair = pair(palette.dark)
                fun on(background: Long, color: Long): Long {
                    val alpha = ((color shr 24) and 0xFF) / 255.0
                    return ThemeContrast.mix(background and 0xFFFFFF, color and 0xFFFFFF, alpha)
                }
                return HexPair(on(palette.light.background, lightPair), on(palette.dark.background, darkPair))
            }
            fun plain(pair: (ArgbColors) -> Long): HexPair =
                HexPair(pair(palette.light) and 0xFFFFFF, pair(palette.dark) and 0xFFFFFF)
            val shapes = skinShapes.getValue(skin)
            val font = skin.fontDesign()
            val outlineAlpha = (((palette.light.outline shr 24) and 0xFF) / 255f)
            return CustomTheme(
                name = "$displayName perso",
                base = skin,
                mode = if (skin.preferredLight) AppTheme.Light else AppTheme.Dark,
                colors = CustomColorSet(
                    background = plain { it.background },
                    surface = flat { it.surface },
                    elevated = flat { it.elevated },
                    field = flat { it.field },
                    solid = flat { it.solid },
                    textSecondary = plain { it.textSecondary },
                    accent = plain { it.accent },
                    fill = plain { it.fill },
                    onFill = plain { it.onFill },
                    second = plain { it.second },
                    outline = plain { it.outline },
                ),
                typeface = when (font) {
                    FontDesign.Serif -> ThemeTypeface.Serif
                    FontDesign.Monospaced -> ThemeTypeface.Monospaced
                    FontDesign.Rounded -> ThemeTypeface.Rounded
                    FontDesign.Default -> ThemeTypeface.Standard
                },
                textWidth = if (skin == AppSkin.Poster || skin == AppSkin.Hardtekk) ThemeTypeWidth.Condensed else ThemeTypeWidth.Standard,
                headingWidth = if (skin == AppSkin.Hardtekk) ThemeTypeWidth.Compressed else if (skin == AppSkin.Poster) ThemeTypeWidth.Condensed else ThemeTypeWidth.Standard,
                headingWeight = skin.headingWeight(),
                uppercasesHeadings = skin == AppSkin.Poster || skin == AppSkin.Hardtekk,
                corner = if (shapes.panel.cut) ThemeCornerKind.Cut else ThemeCornerKind.Rounded,
                panelRadius = shapes.panel.radius,
                tileRadius = shapes.tile.radius,
                controlRadius = shapes.control.radius,
                playRadius = shapes.play.radius,
                artworkRatio = shapes.artworkRatio,
                outlineWidth = shapes.outlineWidth,
                outlineOpacity = outlineAlpha,
                hasHardShadow = shapes.hasHardShadow,
                outlinesControls = shapes.outlinesControls,
                backdrop = BackdropKind.of(skin),
                backdropWord = if (skin == AppSkin.Hardtekk) "HARDTEKK" else "MELO",
                stage = StageKind.of(skin),
                scrubber = ScrubberKind.of(skin),
                mark = MarkKind.of(skin),
            ).sanitized()
        }
    }
}

// MARK: - Signature themes (ready-made illustrated themes, fixed identifiers)

enum class SignatureArt(val id: String, val word: String) {
    Acid("acid", "ACID"), Drift("drift", "DRIFT"), Warehouse("warehouse", "RAVE"), Vapor("vapor", "VAPOR"),
    Metal("metal", "METAL"), Glitch("glitch", "GLITCH"), Manga("manga", "MANGA"), Jazz("jazz", "JAZZ"),
    Cathedral("cathedral", "REQUIEM"), Woodblock("woodblock", "EDO");

    /** Never change these values: the theme in use is remembered by its identifier. */
    val themeId: String get() = "4D454C4F-0000-4000-8000-" + "%012d".format(ordinal + 1)

    companion object { fun fromThemeId(id: String): SignatureArt? = entries.firstOrNull { it.themeId.equals(id, ignoreCase = true) } }
}

object SignatureThemes {
    /** Signature themes are `CustomTheme` values with fixed identifiers, never saved in "Mes thèmes". */
    val all: List<CustomTheme> by lazy { SignatureArt.entries.map(::make) }

    fun theme(art: SignatureArt): CustomTheme = all[art.ordinal]

    fun contains(theme: CustomTheme): Boolean = all.any { it.id == theme.id }

    fun artOf(id: String): SignatureArt? = SignatureArt.fromThemeId(id)

    private fun make(art: SignatureArt): CustomTheme {
        fun colors(
            fill: Long, onFill: Long, background: Long, surface: Long, elevated: Long, text: Long,
            accent: Long, second: Long, outline: Long, light: Boolean = false,
        ): CustomColorSet {
            val generated = CustomColors.generated(fill)
            fun set(pair: HexPair, value: Long) = if (light) HexPair(value, pair.dark) else HexPair(pair.light, value)
            var result = generated
            result = result.copy(
                background = set(result.background, background),
                surface = set(result.surface, surface),
                elevated = set(result.elevated, elevated),
                field = set(result.field, ThemeContrast.mix(surface, elevated, 0.5)),
                solid = set(result.solid, ThemeContrast.mix(surface, elevated, 0.3)),
                textSecondary = set(result.textSecondary, text),
                accent = set(result.accent, accent),
                onFill = set(result.onFill, onFill),
                second = set(result.second, second),
                outline = set(result.outline, outline),
            )
            return CustomColors.madeReadable(result)
        }
        val theme = when (art) {
            SignatureArt.Acid -> CustomTheme(
                base = AppSkin.Arcade, mode = AppTheme.Dark, backdrop = BackdropKind.Acid, stage = StageKind.Acid, backdropWord = art.word,
                colors = colors(0xE4FF1A, 0x101400, 0x0B0D02, 0x181C06, 0x2B330A, 0xC5CF93, 0xE4FF1A, 0xFF4FB8, 0xE4FF1A),
                typeface = ThemeTypeface.Rounded, headingWidth = ThemeTypeWidth.Standard, headingWeight = ThemeTypeWeight.Black, uppercasesHeadings = true,
                panelRadius = 26f, tileRadius = 20f, controlRadius = 40f, playRadius = 40f, artworkRatio = 0.12f, outlineWidth = 2f,
                scrubber = ScrubberKind.Wave, mark = MarkKind.Dot,
            )
            SignatureArt.Drift -> CustomTheme(
                base = AppSkin.Hardtekk, mode = AppTheme.Dark, backdrop = BackdropKind.Drift, stage = StageKind.Drift, backdropWord = art.word,
                colors = colors(0x8F45FF, 0xFFFFFF, 0x07060D, 0x14111F, 0x261F3B, 0xB7AED0, 0xB98CFF, 0xFF2E4D, 0x9A6BFF),
                typeface = ThemeTypeface.Standard, textWidth = ThemeTypeWidth.Condensed, headingWidth = ThemeTypeWidth.Expanded,
                headingWeight = ThemeTypeWeight.Black, uppercasesHeadings = true, corner = ThemeCornerKind.Cut,
                panelRadius = 16f, tileRadius = 10f, controlRadius = 10f, playRadius = 18f, artworkRatio = 0.08f, outlineWidth = 1f,
                scrubber = ScrubberKind.Meter, mark = MarkKind.Slab,
            )
            SignatureArt.Warehouse -> CustomTheme(
                base = AppSkin.Hardtekk, mode = AppTheme.Dark, backdrop = BackdropKind.Warehouse, stage = StageKind.Warehouse, backdropWord = art.word,
                colors = colors(0xFFC400, 0x141000, 0x0E0F10, 0x1A1C1E, 0x2D3033, 0xB5BABF, 0xFFC400, 0x39FF88, 0xFFC400),
                typeface = ThemeTypeface.Monospaced, headingWidth = ThemeTypeWidth.Standard, headingWeight = ThemeTypeWeight.Heavy, uppercasesHeadings = true,
                panelRadius = 2f, tileRadius = 2f, controlRadius = 2f, playRadius = 2f, artworkRatio = 0f, outlineWidth = 1.5f, outlinesControls = true,
                scrubber = ScrubberKind.Ink, mark = MarkKind.Block,
            )
            SignatureArt.Vapor -> CustomTheme(
                base = AppSkin.Arcade, mode = AppTheme.Dark, backdrop = BackdropKind.Vapor, stage = StageKind.Vapor, backdropWord = art.word,
                colors = colors(0xFF71CE, 0x2B0020, 0x1A0B3B, 0x2A1557, 0x432279, 0xD3BDF2, 0xFF8AD8, 0x2DE2FF, 0x2DE2FF),
                typeface = ThemeTypeface.Serif, headingWidth = ThemeTypeWidth.Expanded, headingWeight = ThemeTypeWeight.Bold,
                panelRadius = 6f, tileRadius = 6f, controlRadius = 6f, playRadius = 40f, artworkRatio = 0.02f, outlineWidth = 1.5f,
                scrubber = ScrubberKind.Lights, mark = MarkKind.Sparkle,
            )
            SignatureArt.Metal -> CustomTheme(
                base = AppSkin.Hardtekk, mode = AppTheme.Dark, backdrop = BackdropKind.Metal, stage = StageKind.Metal, backdropWord = art.word,
                colors = colors(0xD43A12, 0xFFFFFF, 0x080808, 0x151414, 0x2A2626, 0xB4ACA8, 0xFF6A3D, 0xC8CDD2, 0x9A9FA5),
                typeface = ThemeTypeface.Serif, textWidth = ThemeTypeWidth.Condensed, headingWidth = ThemeTypeWidth.Compressed,
                headingWeight = ThemeTypeWeight.Black, uppercasesHeadings = true, corner = ThemeCornerKind.Cut,
                panelRadius = 12f, tileRadius = 8f, controlRadius = 8f, playRadius = 22f, artworkRatio = 0f, outlineWidth = 1.5f, outlinesControls = true,
                scrubber = ScrubberKind.Halftone, mark = MarkKind.Slab,
            )
            SignatureArt.Glitch -> CustomTheme(
                base = AppSkin.Arcade, mode = AppTheme.Dark, backdrop = BackdropKind.Glitch, stage = StageKind.Glitch, backdropWord = art.word,
                colors = colors(0xFCEE0A, 0x111100, 0x050507, 0x121218, 0x242430, 0xAEB0C0, 0xFCEE0A, 0x00F0FF, 0x00F0FF),
                typeface = ThemeTypeface.Monospaced, textWidth = ThemeTypeWidth.Condensed, headingWidth = ThemeTypeWidth.Condensed,
                headingWeight = ThemeTypeWeight.Black, uppercasesHeadings = true, corner = ThemeCornerKind.Cut,
                panelRadius = 20f, tileRadius = 12f, controlRadius = 10f, playRadius = 20f, artworkRatio = 0.08f, outlineWidth = 1f, outlinesControls = true,
                scrubber = ScrubberKind.Meter, mark = MarkKind.Pixels,
            )
            SignatureArt.Manga -> CustomTheme(
                base = AppSkin.Poster, mode = AppTheme.Light, backdrop = BackdropKind.Manga, stage = StageKind.Manga, backdropWord = art.word,
                colors = colors(0xE60023, 0xFFFFFF, 0xFFFFFF, 0xF6F6F6, 0xE4E4E4, 0x444444, 0xC4001A, 0x111111, 0x111111, light = true),
                typeface = ThemeTypeface.Standard, textWidth = ThemeTypeWidth.Condensed, headingWidth = ThemeTypeWidth.Compressed,
                headingWeight = ThemeTypeWeight.Black, uppercasesHeadings = true,
                panelRadius = 0f, tileRadius = 0f, controlRadius = 0f, playRadius = 40f, artworkRatio = 0f, outlineWidth = 3f, outlineOpacity = 1f,
                hasHardShadow = true, outlinesControls = true, scrubber = ScrubberKind.Ink, mark = MarkKind.Block,
            )
            SignatureArt.Jazz -> CustomTheme(
                base = AppSkin.Vinyl, mode = AppTheme.Dark, backdrop = BackdropKind.Jazz, stage = StageKind.Jazz, backdropWord = art.word,
                colors = colors(0xFF7A1A, 0x1E0C00, 0x061A33, 0x0C2748, 0x163B66, 0xA9C2DC, 0xFF9F45, 0xF3E9D2, 0xF3E9D2),
                typeface = ThemeTypeface.Standard, headingWidth = ThemeTypeWidth.Condensed, headingWeight = ThemeTypeWeight.Heavy,
                panelRadius = 0f, tileRadius = 0f, controlRadius = 0f, playRadius = 40f, artworkRatio = 0f, outlineWidth = 0f,
                scrubber = ScrubberKind.Groove, mark = MarkKind.Dot,
            )
            SignatureArt.Cathedral -> CustomTheme(
                base = AppSkin.Disco, mode = AppTheme.Dark, backdrop = BackdropKind.Cathedral, stage = StageKind.Cathedral, backdropWord = art.word,
                colors = colors(0xE0B04A, 0x221500, 0x0D0714, 0x1B1028, 0x312046, 0xC4B2D6, 0xE9C46A, 0x5FA8FF, 0xE0B04A),
                typeface = ThemeTypeface.Serif, headingWidth = ThemeTypeWidth.Condensed, headingWeight = ThemeTypeWeight.Bold,
                panelRadius = 20f, tileRadius = 16f, controlRadius = 20f, playRadius = 40f, artworkRatio = 0.1f, outlineWidth = 1f,
                scrubber = ScrubberKind.Lights, mark = MarkKind.Sparkle,
            )
            SignatureArt.Woodblock -> CustomTheme(
                base = AppSkin.Poster, mode = AppTheme.Light, backdrop = BackdropKind.Woodblock, stage = StageKind.Woodblock, backdropWord = art.word,
                colors = colors(0xC73A26, 0xFFFFFF, 0xF3E8D0, 0xFBF4E2, 0xE3D3B0, 0x59503F, 0xA92A1B, 0x1D3F72, 0x1D2B44, light = true),
                typeface = ThemeTypeface.Serif, headingWidth = ThemeTypeWidth.Standard, headingWeight = ThemeTypeWeight.Bold,
                panelRadius = 3f, tileRadius = 3f, controlRadius = 3f, playRadius = 40f, artworkRatio = 0f, outlineWidth = 1f,
                scrubber = ScrubberKind.Wave, mark = MarkKind.Dot,
            )
        }
        return theme.copy(id = art.themeId, name = art.word.lowercase().replaceFirstChar { it.uppercase() }).sanitized()
    }
}
