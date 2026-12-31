package my.journal.ui.theme

import kotlin.math.min

/**
 * Чистая математика адаптивного масштаба — вынесена из `@Composable`-функции, чтобы её
 * можно было покрыть обычными JVM-тестами (см. `UiScaleMathTest`).
 *
 * Правила:
 *  - планшет (минимальная сторона ≥ 600 dp): интерфейс крупнее, 1,02…1,20;
 *  - малая высота (< 520 dp, альбомная ориентация и раскрытые складные): компактнее, 0,80…0,94;
 *  - телефон: смесь по ширине и высоте, 0,84…1,10.
 */
fun uiScaleFor(widthDp: Int, heightDp: Int): UiScale {
    val w = widthDp.coerceAtLeast(320)
    val h = heightDp.coerceAtLeast(320)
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
    return UiScale(
        layout = layout,
        font = font,
        isCompactHeight = isCompactHeight,
        isTablet = isTablet,
    )
}
