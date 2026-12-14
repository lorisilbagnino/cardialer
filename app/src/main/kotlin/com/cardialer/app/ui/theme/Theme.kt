package com.cardialer.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.cardialer.core.model.ThemeMode

val CallGreen = Color(0xFF2E7D32)
val HangupRed = Color(0xFFC62828)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF66BB6A),
    onPrimary = Color(0xFF00390A),
    primaryContainer = Color(0xFF1B5E20),
    onPrimaryContainer = Color(0xFFC8E6C9),
    secondaryContainer = Color(0xFF2A3A4A),
    onSecondaryContainer = Color(0xFFD6E6FF),
    background = Color(0xFF0E1114),
    onBackground = Color(0xFFE8EAED),
    surface = Color(0xFF0E1114),
    onSurface = Color(0xFFE8EAED),
    onSurfaceVariant = Color(0xFFB0B6BD),
    surfaceContainerLow = Color(0xFF13171B),
    surfaceContainer = Color(0xFF161A1F),
    surfaceContainerHigh = Color(0xFF1F242A),
    surfaceContainerHighest = Color(0xFF292F36),
    outline = Color(0xFF5A6169),
    error = Color(0xFFEF5350),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF2E7D32),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC8E6C9),
    onPrimaryContainer = Color(0xFF002106),
    secondaryContainer = Color(0xFFD3E3FD),
    onSecondaryContainer = Color(0xFF0B1D36),
    background = Color(0xFFF5F6F7),
    onBackground = Color(0xFF15181B),
    surface = Color(0xFFF5F6F7),
    onSurface = Color(0xFF15181B),
    onSurfaceVariant = Color(0xFF4A5057),
    surfaceContainerLow = Color(0xFFEEF0F2),
    surfaceContainer = Color(0xFFE9ECEF),
    surfaceContainerHigh = Color(0xFFDEE2E6),
    surfaceContainerHighest = Color(0xFFD3D8DD),
    error = Color(0xFFC62828),
)

private fun TextStyle.sized(size: Int) = copy(fontSize = size.sp, lineHeight = (size * 1.25f).sp)

/** Tipografia più grande del Material standard: si legge a colpo d'occhio alla guida. */
private val CarTypography = Typography().run {
    copy(
        displayLarge = displayLarge.sized(64),
        displayMedium = displayMedium.sized(52),
        displaySmall = displaySmall.sized(44),
        headlineLarge = headlineLarge.sized(36),
        headlineMedium = headlineMedium.sized(30),
        headlineSmall = headlineSmall.sized(26),
        titleLarge = titleLarge.sized(24),
        titleMedium = titleMedium.sized(20),
        titleSmall = titleSmall.sized(18),
        bodyLarge = bodyLarge.sized(20),
        bodyMedium = bodyMedium.sized(18),
        bodySmall = bodySmall.sized(16),
        labelLarge = labelLarge.sized(18),
        labelMedium = labelMedium.sized(16),
        labelSmall = labelSmall.sized(14),
    )
}

/** @param headlightsOn stato dei fari dall'autoradio, `null` se non disponibile. */
@Composable
fun isDarkTheme(mode: ThemeMode, headlightsOn: Boolean?): Boolean = when (mode) {
    ThemeMode.AUTO -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.HEADLIGHTS -> headlightsOn ?: isSystemInDarkTheme()
    ThemeMode.SUN -> rememberSunNight()
}

/** Testo leggibile (bianco o quasi nero) sopra [background]. */
fun contentColorFor(background: Color): Color =
    if (background.luminance() > 0.4f) Color(0xFF111111) else Color.White

/**
 * Ricava dal colore d'accento i colori del tema: elementi attivi (primary), voce selezionata
 * della barra (secondaryContainer) e contenitori. Gli accenti troppo scuri su tema scuro, o
 * troppo chiari su tema chiaro, vengono corretti per restare leggibili.
 */
private fun ColorScheme.withAccent(accent: Color, dark: Boolean): ColorScheme {
    val lum = accent.luminance()
    val primary = when {
        dark && lum < 0.12f -> lerp(accent, Color.White, 0.35f)
        !dark && lum > 0.45f -> lerp(accent, Color.Black, 0.4f)
        else -> accent
    }
    return if (dark) copy(
        primary = primary,
        onPrimary = contentColorFor(primary),
        primaryContainer = lerp(primary, Color.Black, 0.55f),
        onPrimaryContainer = lerp(primary, Color.White, 0.75f),
        secondaryContainer = lerp(surfaceContainer, primary, 0.32f),
        onSecondaryContainer = lerp(primary, Color.White, 0.8f),
    ) else copy(
        primary = primary,
        onPrimary = contentColorFor(primary),
        primaryContainer = lerp(primary, Color.White, 0.7f),
        onPrimaryContainer = lerp(primary, Color.Black, 0.7f),
        secondaryContainer = lerp(surfaceContainer, primary, 0.28f),
        onSecondaryContainer = lerp(primary, Color.Black, 0.75f),
    )
}

@Composable
fun CarDialerTheme(darkTheme: Boolean, accent: Color, content: @Composable () -> Unit) {
    val scheme = remember(darkTheme, accent) {
        (if (darkTheme) DarkColors else LightColors).withAccent(accent, darkTheme)
    }
    MaterialTheme(colorScheme = scheme, typography = CarTypography, content = content)
}
