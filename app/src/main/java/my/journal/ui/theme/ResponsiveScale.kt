package my.journal.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    val w = cfg.screenWidthDp
    val h = cfg.screenHeightDp
    // Сама математика живёт в uiScaleFor() — она покрыта тестами на 5 конфигурациях экранов
    return remember(w, h) { uiScaleFor(w, h) }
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
    // Все стили — со встроенным шрифтом приложения (в том числе базовые стили Material)
    return Typography(
        displayLarge = base.displayLarge.scaled(f).withJournalFont(),
        displayMedium = base.displayMedium.scaled(f).withJournalFont(),
        displaySmall = base.displaySmall.scaled(f).withJournalFont(),
        headlineLarge = TextStyle(
            fontFamily = JournalFont,
            fontWeight = FontWeight.Bold,
            fontSize = (30f * f).sp,
            lineHeight = (36f * f).sp,
            letterSpacing = (-0.4).sp,
        ),
        headlineMedium = JournalTypography.headlineMedium.scaled(f),
        headlineSmall = base.headlineSmall.scaled(f).withJournalFont(),
        titleLarge = JournalTypography.titleLarge.scaled(f),
        titleMedium = JournalTypography.titleMedium.scaled(f),
        titleSmall = base.titleSmall.scaled(f).withJournalFont(),
        bodyLarge = base.bodyLarge.scaled(f).withJournalFont(),
        bodyMedium = JournalTypography.bodyMedium.scaled(f),
        bodySmall = JournalTypography.bodySmall.scaled(f),
        labelLarge = JournalTypography.labelLarge.scaled(f),
        labelMedium = base.labelMedium.scaled(f).withJournalFont(),
        labelSmall = base.labelSmall.scaled(f).withJournalFont(),
    )
}
