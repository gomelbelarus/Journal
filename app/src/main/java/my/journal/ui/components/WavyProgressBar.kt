package my.journal.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Волнистый индикатор прогресса в стиле Material 3 Expressive («червяк» как в A-Browser / Kucha / GomelBus),
 * написанный на чистом Compose Canvas без зависимости от alpha-версий Material 3.
 *
 * Если [progress] == null — работает в режиме бесконечной волны (во время проверки обновлений).
 * Если [progress] задан (0f..1f) — отображает волнистый ход загрузки APK.
 */
@Composable
fun WavyProgressBar(
    progress: Float? = null,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = color.copy(alpha = 0.18f),
) {
    val transition = rememberInfiniteTransition(label = "wavy_progress")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave_phase",
    )
    val sweep by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave_sweep",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp),
    ) {
        val w = size.width
        val cy = size.height / 2f
        val stroke = 3.8.dp.toPx()
        val amplitude = (size.height - stroke) * 0.38f
        val wavelength = 24.dp.toPx().coerceAtLeast(18f)

        // Track
        drawLine(
            color = trackColor,
            start = Offset(stroke / 2f, cy),
            end = Offset(w - stroke / 2f, cy),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )

        val startX: Float
        val endX: Float
        if (progress == null) {
            val segW = (w * 0.42f).coerceAtLeast(24f)
            startX = (sweep * w).coerceIn(stroke / 2f, w - stroke / 2f)
            endX = (sweep * w + segW).coerceIn(stroke / 2f, w - stroke / 2f)
        } else {
            startX = stroke / 2f
            endX = (stroke / 2f + (w - stroke) * progress.coerceIn(0f, 1f))
        }

        if (endX <= startX + 1f) return@Canvas

        val path = Path()
        val step = 3.dp.toPx()
        var x = startX
        var first = true
        while (x <= endX) {
            val angle = (x / wavelength) * (2f * PI).toFloat() - phase
            val y = cy + sin(angle) * amplitude
            if (first) {
                path.moveTo(x, y)
                first = false
            } else {
                path.lineTo(x, y)
            }
            x += step
        }
        val endY = cy + sin((endX / wavelength) * (2f * PI).toFloat() - phase) * amplitude
        path.lineTo(endX, endY)

        drawPath(
            path = path,
            color = color,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
