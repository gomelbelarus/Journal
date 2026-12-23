package my.journal.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import my.journal.data.ThemeMode

private val FallbackLightColorScheme = lightColorScheme(
    primary = Color(0xFF285E45),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDEBD8),
    onPrimaryContainer = Color(0xFF0A2E1E),
    secondary = Color(0xFF476354),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCEAE1),
    onSecondaryContainer = Color(0xFF15281E),
    tertiary = Color(0xFF39656E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCDEBF2),
    onTertiaryContainer = Color(0xFF082D34),
    background = Color(0xFFF6FBF7),
    onBackground = Color(0xFF171D19),
    surface = Color(0xFFF6FBF7),
    onSurface = Color(0xFF171D19),
    surfaceVariant = Color(0xFFDCE5DD),
    onSurfaceVariant = Color(0xFF404943),
    outline = Color(0xFF707972),
    outlineVariant = Color(0xFFC0C9C1),
)

private val FallbackDarkColorScheme = darkColorScheme(
    primary = Color(0xFF93D4B3),
    onPrimary = Color(0xFF003824),
    primaryContainer = Color(0xFF104630),
    onPrimaryContainer = Color(0xFFCDEBD8),
    secondary = Color(0xFFB4CCBC),
    onSecondary = Color(0xFF20352A),
    secondaryContainer = Color(0xFF304B3D),
    onSecondaryContainer = Color(0xFFDCEAE1),
    tertiary = Color(0xFFA0CED9),
    onTertiary = Color(0xFF00363F),
    tertiaryContainer = Color(0xFF1E4D56),
    onTertiaryContainer = Color(0xFFCDEBF2),
    background = Color(0xFF101512),
    onBackground = Color(0xFFDFE4DF),
    surface = Color(0xFF101512),
    onSurface = Color(0xFFDFE4DF),
    surfaceVariant = Color(0xFF404943),
    onSurfaceVariant = Color(0xFFC0C9C1),
    outline = Color(0xFF8A938C),
    outlineVariant = Color(0xFF404943),
)

/** AMOLED: фон и панели — чистый чёрный, карточки — едва заметный серый, акценты из Material You (как в Kucha). */
private fun amoledColors(base: ColorScheme): ColorScheme = base.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0B0B0C),
    surfaceContainer = Color.Black,
    surfaceContainerHigh = Color(0xFF17171A),
    surfaceContainerHighest = Color(0xFF222226),
)

@Composable
fun JournalTheme(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }

    val context = LocalContext.current
    // minSdk = 31 (Android 12+), so dynamic wallpaper-adaptive color schemes are always available
    val baseScheme = if (dynamicColor) {
        if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (useDark) FallbackDarkColorScheme else FallbackLightColorScheme
    }

    val colorScheme = if (themeMode == ThemeMode.AMOLED) amoledColors(baseScheme) else baseScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = JournalTypography,
        content = content,
    )
}
