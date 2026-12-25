package app.waraq.pdf.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Paper & Ink palette (exact tokens)
private val EmeraldLight = Color(0xFF0E7C66)
private val EmeraldDark = Color(0xFF2CC5A6)
private val AmberLight = Color(0xFFD97706)
private val AmberDark = Color(0xFFF59E0B)

private val PaperBackgroundLight = Color(0xFFF6F4EF)
private val PaperSurfaceLight = Color(0xFFFFFFFF)
private val PaperSurfaceVariantLight = Color(0xFFECE8DF)
private val InkOnPaperLight = Color(0xFF1A2220)
private val InkMutedLight = Color(0xFF4F5E5A)

private val InkBackgroundDark = Color(0xFF111615)
private val InkSurfaceDark = Color(0xFF1A2220)
private val InkSurfaceVariantDark = Color(0xFF25302D)
private val PaperOnInkDark = Color(0xFFF2EFE9)
private val PaperMutedDark = Color(0xFFB5C0BC)

private val WaraqLightColorScheme = lightColorScheme(
    primary = EmeraldLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEEE5),
    onPrimaryContainer = Color(0xFF073B30),
    secondary = AmberLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFDE9C9),
    onSecondaryContainer = Color(0xFF4A2500),
    background = PaperBackgroundLight,
    onBackground = InkOnPaperLight,
    surface = PaperSurfaceLight,
    onSurface = InkOnPaperLight,
    surfaceVariant = PaperSurfaceVariantLight,
    onSurfaceVariant = InkMutedLight,
)

private val WaraqDarkColorScheme = darkColorScheme(
    primary = EmeraldDark,
    onPrimary = Color(0xFF052B23),
    primaryContainer = Color(0xFF0B5748),
    onPrimaryContainer = Color(0xFFCDEEE5),
    secondary = AmberDark,
    onSecondary = Color(0xFF3A1C00),
    secondaryContainer = Color(0xFF6B3A00),
    onSecondaryContainer = Color(0xFFFDE9C9),
    background = InkBackgroundDark,
    onBackground = PaperOnInkDark,
    surface = InkSurfaceDark,
    onSurface = PaperOnInkDark,
    surfaceVariant = InkSurfaceVariantDark,
    onSurfaceVariant = PaperMutedDark,
)

/** Material 3 theme using the Paper & Ink palette. */
@Composable
fun WaraqTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) WaraqDarkColorScheme else WaraqLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
