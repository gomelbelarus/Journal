package my.journal.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Плавный волнистый индикатор прогресса в стиле Material 3 Expressive:
 * - при [progress] == null работает в режиме бесконечной волны;
 * - при [progress] != null сглаживает скачки сетевых чанков через [animateFloatAsState]
 *   и рисует синусоиду с шагом 1 dp и переиспользуемым Path без лишних аллокаций.
 */
@Composable
fun WavyProgressBar(
    progress: Float? = null,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = color.copy(alpha = 0.18f),
    barHeight: Dp = 14.dp,
    strokeWidth: Dp = 3.8.dp,
    stopDot: Boolean = false,
) {
    val transition = rememberInfiniteTransition(label = "wavy_progress")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave_phase",
    )
    val sweep by transition.animateFloat(
        initialValue = -0.38f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave_sweep",
    )

    // Сглаживание дискретных обновлений прогресса скачивания APK
    val targetFraction = (progress ?: 0f).coerceIn(0f, 1f)
    val smoothProgress by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "smooth_download_progress",
    )

    val path = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight),
    ) {
        val w = size.width
        val cy = size.height / 2f
        val stroke = strokeWidth.toPx()
        val halfStroke = stroke / 2f
        val amplitude = (size.height - stroke) * 0.34f
        val wavelength = 26.dp.toPx().coerceAtLeast(20f)
        val twoPi = (2f * PI).toFloat()

        // Трек
        drawLine(
            color = trackColor,
            start = Offset(halfStroke, cy),
            end = Offset(w - halfStroke, cy),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )

        val startX: Float
        val endX: Float
        if (progress == null) {
            val segW = (w * 0.42f).coerceAtLeast(24f)
            startX = (sweep * w).coerceIn(halfStroke, w - halfStroke)
            endX = (sweep * w + segW).coerceIn(halfStroke, w - halfStroke)
        } else {
            startX = halfStroke
            endX = (halfStroke + (w - stroke) * smoothProgress).coerceIn(halfStroke, w - halfStroke)
        }

        if (endX <= startX + 1f) return@Canvas

        path.rewind()
        val step = 1.dp.toPx().coerceAtLeast(1f)
        val span = (endX - startX).coerceAtLeast(1f)
        val taperLen = (wavelength * 0.45f).coerceAtMost(span * 0.35f)
        var x = startX
        var first = true
        while (x <= endX) {
            val edgeFade = if (taperLen > 0.5f) {
                val dStart = (x - startX) / taperLen
                val dEnd = (endX - x) / taperLen
                minOf(dStart, dEnd, 1f).coerceIn(0f, 1f)
            } else {
                1f
            }
            val angle = (x / wavelength) * twoPi - phase
            val y = cy + sin(angle) * amplitude * edgeFade
            if (first) {
                path.moveTo(x, y)
                first = false
            } else {
                path.lineTo(x, y)
            }
            x += step
        }
        path.lineTo(endX, cy)

        drawPath(
            path = path,
            color = color,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // «Стоп-маркер» в конце трека — деталь индикатора Material 3 Expressive
        if (stopDot) {
            drawCircle(
                color = color.copy(alpha = 0.45f),
                radius = stroke * 0.72f,
                center = Offset(w - stroke * 0.72f, cy),
            )
        }
    }
}
