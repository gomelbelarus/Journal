package my.journal.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min

/**
 * Коэффициенты адаптивного масштабирования интерфейса и шрифтов.
 * Рассчитываются от размеров окна (`screenWidthDp`, `screenHeightDp`), чтобы
 * кнопки, карточки, отступы и шрифты гармонично подстраивались под маленькие телефоны,
 * обычные смартфоны, альбомную ориентацию и планшеты.
 */
@Immutable
data class UiScale(
    val layout: Float = 1f,
    val font: Float = 1f,
    val isCompactHeight: Boolean = false,
    val isTablet: Boolean = false,
) {
    fun dp(base: Float): Dp = (base * layout).dp
    fun dp(base: Int): Dp = (base * layout).dp
}

val LocalUiScale = staticCompositionLocalOf { UiScale() }

@Composable
fun rememberUiScale(): UiScale {
    val cfg = LocalConfiguration.current
    val w = cfg.screenWidthDp.coerceAtLeast(320)
    val h = cfg.screenHeightDp.coerceAtLeast(320)
    return remember(w, h) {
        val minDim = min(w, h)
        val isTablet = minDim >= 600
        val isCompactHeight = h < 520

        val layout = when {
            isTablet -> (minDim / 680f).coerceIn(1.02f, 1.20f)
            isCompactHeight -> (h / 420f).coerceIn(0.80f, 0.94f)
            else -> {
                val wf = (w / 412f).coerceIn(0.84f, 1.12f)
                val hf = (h / 860f).coerceIn(0.82f, 1.10f)
                (wf * 0.50f + hf * 0.50f).coerceIn(0.84f, 1.10f)
            }
        }
        val font = layout.coerceIn(0.86f, 1.16f)
        UiScale(
            layout = layout,
            font = font,
            isCompactHeight = isCompactHeight,
            isTablet = isTablet,
        )
    }
}

private fun TextUnit.scaled(factor: Float): TextUnit =
    if (this == TextUnit.Unspecified) this else (value * factor).sp

private fun TextStyle.scaled(factor: Float): TextStyle = copy(
    fontSize = fontSize.scaled(factor),
    lineHeight = lineHeight.scaled(factor),
)

/**
 * Масштабирует всю типографику Material Design 3 пропорционально экрану.
 * Системный `fontScale` Android применяется поверх автоматически через единицы `sp`.
 */
fun scaledTypography(factor: Float): Typography {
    val f = factor.coerceIn(0.82f, 1.20f)
    val base = Typography()
    return Typography(
        displayLarge = base.displayLarge.scaled(f),
        displayMedium = base.displayMedium.scaled(f),
        displaySmall = base.displaySmall.scaled(f),
        headlineLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = (30f * f).sp,
            lineHeight = (36f * f).sp,
            letterSpacing = (-0.4).sp,
        ),
        headlineMedium = JournalTypography.headlineMedium.scaled(f),
        headlineSmall = base.headlineSmall.scaled(f),
        titleLarge = JournalTypography.titleLarge.scaled(f),
        titleMedium = JournalTypography.titleMedium.scaled(f),
        titleSmall = base.titleSmall.scaled(f),
        bodyLarge = base.bodyLarge.scaled(f),
        bodyMedium = JournalTypography.bodyMedium.scaled(f),
        bodySmall = JournalTypography.bodySmall.scaled(f),
        labelLarge = JournalTypography.labelLarge.scaled(f),
        labelMedium = base.labelMedium.scaled(f),
        labelSmall = base.labelSmall.scaled(f),
    )
}
