package org.francestudent.melo.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.core.graphics.scale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.francestudent.melo.R
import org.francestudent.melo.playback.PlayerViewModel

/**
 * Colors of the theme currently applied (original or custom). Every value reads the
 * [Appearance] state, so composables using it are redrawn when the theme changes.
 */
object Palette {
    val background: Color get() = Appearance.look.colors.background
    val surface: Color get() = Appearance.look.colors.surface
    val elevated: Color get() = Appearance.look.colors.elevated
    val field: Color get() = Appearance.look.colors.field
    val solid: Color get() = Appearance.look.colors.solid
    val text: Color get() = Appearance.look.colors.text
    val textSecondary: Color get() = Appearance.look.colors.textSecondary
    val accent: Color get() = Appearance.look.colors.accent

    /** Filled buttons, always used with [onFill]. */
    val fill: Color get() = Appearance.look.colors.fill
    val onFill: Color get() = Appearance.look.colors.onFill
    val second: Color get() = Appearance.look.colors.second
    val outline: Color get() = Appearance.look.colors.outline

    /** Behind the row being played. */
    val wash: Color get() = Appearance.look.colors.fill.copy(alpha = 0.18f)

    /** Unselected icons of the player, like `.secondary` on iOS. */
    val dimmed: Color get() = Appearance.look.colors.textSecondary.copy(alpha = 0.85f)

    val categories: List<Color>
        get() = if (Appearance.look.isDark) {
            listOf(Color(0xFFFF9664), Color(0xFFD2E86A), Color(0xFF8FE0B0), Color(0xFFFF8095), Color(0xFFCDA8F0))
        } else {
            listOf(Color(0xFFB83E12), Color(0xFF5B7309), Color(0xFF1F7A4D), Color(0xFFBD2C48), Color(0xFF7A4AA8))
        }
}

// Hardtekk: the two condensed fonts of the theme.
private val HardtekkHeading = FontFamily(Font(R.font.hardtekk_heading, FontWeight.Black))
private val HardtekkText = FontFamily(
    Font(R.font.hardtekk_regular, FontWeight.Normal),
    Font(R.font.hardtekk_semibold, FontWeight.SemiBold),
    Font(R.font.hardtekk_bold, FontWeight.Bold),
)

private fun familyOf(design: FontDesign): FontFamily = when (design) {
    FontDesign.Serif -> FontFamily.Serif
    FontDesign.Monospaced -> FontFamily.Monospace
    FontDesign.Rounded, FontDesign.Default -> FontFamily.SansSerif
}

/** Text styles of iOS, with the same sizes; the typeface follows the theme. */
object Type {
    val largeTitle: TextStyle get() = heading(34.sp)
    val title: TextStyle get() = heading(28.sp)
    val title2: TextStyle get() = heading(22.sp)
    val title3: TextStyle get() = heading(20.sp)

    fun heading(size: TextUnit): TextStyle = headingStyleFor(Appearance.look, size)

    fun label(size: TextUnit, weight: FontWeight = FontWeight.Normal): TextStyle = labelStyleFor(Appearance.look, size, weight)

    fun body(size: TextUnit = 17.sp, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontWeight = weight, fontSize = size)

    val caption: TextStyle get() = label(12.sp)
    val caption2: TextStyle get() = label(11.sp)
}


/** Heading style of a given look, used by the theme cards and the editor preview. */
internal fun headingStyleFor(look: ThemeLook, size: TextUnit): TextStyle = TextStyle(
    fontFamily = if (look.usesHardtekkFonts) HardtekkHeading else familyOf(look.fontDesign),
    fontWeight = if (look.usesHardtekkFonts) FontWeight.Black else look.headingWeight,
    fontSize = size,
)

/** Label style of a given look. */
internal fun labelStyleFor(look: ThemeLook, size: TextUnit, weight: FontWeight = FontWeight.Normal): TextStyle = TextStyle(
    fontFamily = if (look.usesHardtekkFonts) HardtekkText else familyOf(look.fontDesign),
    fontWeight = weight,
    fontSize = size,
)

private fun meloColorScheme(dark: Boolean) = (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = Palette.accent,
    onPrimary = Palette.onFill,
    primaryContainer = Palette.fill,
    onPrimaryContainer = Palette.onFill,
    secondaryContainer = Palette.elevated,
    onSecondaryContainer = Palette.text,
    background = Palette.background,
    onBackground = Palette.text,
    surface = Palette.background,
    onSurface = Palette.text,
    surfaceVariant = Palette.elevated,
    onSurfaceVariant = Palette.textSecondary,
    surfaceContainerLowest = Palette.background,
    surfaceContainerLow = Palette.surface,
    surfaceContainer = Palette.solid,
    surfaceContainerHigh = Palette.field,
    surfaceContainerHighest = Palette.elevated,
    outline = Palette.outline,
    outlineVariant = Palette.outline,
    error = Palette.accent,
    onError = Palette.onFill,
)

/** Root of every screen: loads the appearance, applies the theme and the automatic change by hour. */
@Composable
fun MeloTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    Appearance.init(context)
    val systemDark = isSystemInDarkTheme()
    LaunchedEffect(systemDark) { Appearance.setSystemDark(systemDark) }
    LaunchedEffect(Unit) {
        while (true) {
            Appearance.applyAutoTheme(context)
            delay(60_000L)
        }
    }
    ArtworkAccentEffect()
    val dark = Appearance.isDark
    val scheme = meloColorScheme(dark)
    MaterialTheme(colorScheme = scheme, typography = Typography()) {
        CompositionLocalProvider(
            LocalContentColor provides Palette.text,
            LocalTextStyle provides Type.body(),
            content = content,
        )
    }
}

/** With the "cover" accent, extracts the dominant color of the song being played. */
@Composable
private fun ArtworkAccentEffect() {
    if (Appearance.accent != AccentChoice.Artwork) return
    val context = LocalContext.current
    val owner = LocalViewModelStoreOwner.current ?: return
    val player: PlayerViewModel = viewModel(viewModelStoreOwner = owner)
    val state by player.state.collectAsStateWithLifecycle()
    val url = state.track?.artworkUrl
    LaunchedEffect(url) {
        if (url == null) {
            Appearance.setArtworkColor(null)
            return@LaunchedEffect
        }
        val color = withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context).data(url).size(32).allowHardware(false).build()
                context.imageLoader.execute(request).image?.let { readableTint(it.toBitmap().scale(1, 1).getPixel(0, 0)) }
            } catch (_: Exception) {
                null
            }
        }
        Appearance.setArtworkColor(color)
    }
}
