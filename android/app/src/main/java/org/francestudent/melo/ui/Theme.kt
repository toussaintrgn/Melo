package org.francestudent.melo.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import org.francestudent.melo.R

/** Dark colors of `AppSkin.hardtekk` on iOS, where this theme is always dark. */
object Palette {
    val background = Color(0xFF0A0A0A)
    val surface = Color(0xFF161616)
    val elevated = Color(0xFF292929)
    val field = Color(0xFF1E1E1E)
    val solid = Color(0xFF1B1B1B)
    val text = Color.White
    val textSecondary = Color(0xFFADADAD)
    val accent = Color(0xFFFF4545)

    /** Filled buttons, always used with [onFill]. */
    val fill = Color(0xFFD91C26)
    val onFill = Color.White
    val second = Color(0xFFC9C9C9)
    val outline = Color.White.copy(alpha = 0.2f)

    /** Behind the row being played. */
    val wash = fill.copy(alpha = 0.18f)

    /** Unselected icons of the player, like `.secondary` on iOS. */
    val dimmed = Color(0x99EBEBF5)

    val categories = listOf(
        Color(0xFFFF9664), Color(0xFFD2E86A), Color(0xFF8FE0B0), Color(0xFFFF8095), Color(0xFFCDA8F0),
    )
}

/** Roboto Flex, as narrow as the widths of San Francisco used on iOS. */
private val Compressed = FontFamily(Font(R.font.hardtekk_heading, FontWeight.Black))
private val Condensed = FontFamily(
    Font(R.font.hardtekk_regular, FontWeight.Normal),
    Font(R.font.hardtekk_semibold, FontWeight.SemiBold),
    Font(R.font.hardtekk_bold, FontWeight.Bold),
)

/** Text styles of iOS, with the same sizes. */
object Type {
    val largeTitle = heading(34.sp)
    val title = heading(28.sp)
    val title2 = heading(22.sp)
    val title3 = heading(20.sp)

    fun heading(size: TextUnit) = TextStyle(fontFamily = Compressed, fontWeight = FontWeight.Black, fontSize = size)

    fun label(size: TextUnit, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontFamily = Condensed, fontWeight = weight, fontSize = size)

    fun body(size: TextUnit = 17.sp, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontWeight = weight, fontSize = size)

    val caption = label(12.sp)
    val caption2 = label(11.sp)
}

private val Colors = darkColorScheme(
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

@Composable
fun MeloTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = Typography()) {
        CompositionLocalProvider(
            LocalContentColor provides Palette.text,
            LocalTextStyle provides Type.body(),
            content = content,
        )
    }
}
