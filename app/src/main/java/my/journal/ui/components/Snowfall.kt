package my.journal.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Новогоднее оформление главного экрана: снег идёт с 31 декабря по 3 января
 * каждого года, без ручного включения и выключения.
 */
fun isNewYearWindow(date: LocalDate = LocalDate.now()): Boolean {
    val isDecemberEnd = date.monthValue == 12 && date.dayOfMonth >= 31
    val isJanuaryStart = date.monthValue == 1 && date.dayOfMonth <= 3
    return isDecemberEnd || isJanuaryStart
}

/** Параметры одной снежинки: детерминированные, чтобы анимация не «дёргалась». */
private data class Flake(
    val x: Float,
    val start: Float,
    val speed: Int,
    val radius: Float,
    val swayAmp: Float,
    val swayCycles: Int,
    val swayPhase: Float,
    val alpha: Float,
)

private fun buildFlakes(count: Int, seed: Int = 20270101): List<Flake> {
    val random = Random(seed)
    return List(count) {
        Flake(
            x = random.nextFloat(),
            start = random.nextFloat(),
            // целая скорость — чтобы на стыке циклов снежинки не прыгали
            speed = 1 + random.nextInt(3),
            radius = 1.7f + random.nextFloat() * 3.0f,
            swayAmp = 5f + random.nextFloat() * 16f,
            swayCycles = 1 + random.nextInt(3),
            swayPhase = random.nextFloat() * 2f * PI.toFloat(),
            alpha = 0.35f + random.nextFloat() * 0.5f,
        )
    }
}

/**
 * Падающие снежинки. Рисуется отдельным слоем над фоном: карточки и текст
 * лежат выше, поэтому снежинки уходят за них, как в Telegram.
 */
@Composable
fun SnowfallLayer(
    modifier: Modifier = Modifier,
    count: Int = 42,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val flakeColor = if (dark) Color(0xFFF4F9FF) else Color(0xFF9AB6CC)
    val flakes = remember(count) { buildFlakes(count) }
    val phase by rememberInfiniteTransition(label = "snowfall").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "snowfall_phase",
    )

    Canvas(modifier = modifier) {
        val height = size.height
        val width = size.width
        if (height <= 0f || width <= 0f) return@Canvas
        flakes.forEach { flake ->
            val progress = (phase * flake.speed + flake.start) % 1f
            val y = progress * (height + flake.radius * 4f) - flake.radius * 2f
            val sway = sin(progress * flake.swayCycles * 2f * PI.toFloat() + flake.swayPhase)
            val x = flake.x * width + sway * flake.swayAmp
            // у нижней кромки слоя снежинки тают, чтобы не было резкой границы
            val fade = ((1f - progress) / 0.22f).coerceIn(0f, 1f)
            drawCircle(
                color = flakeColor.copy(alpha = flake.alpha * fade),
                radius = flake.radius,
                center = Offset(x.coerceIn(0f, width), y),
            )
        }
    }
}

/**
 * Слой снега на верхней кромке карточки: неровный «сугроб» с мягкой тенью.
 * Карточка обрезает его по своей форме, поэтому снег лежит ровно по контуру.
 */
@Composable
fun SnowCap(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFFF7FBFF),
) {
    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        if (width <= 0f || height <= 0f) return@Canvas

        fun depthAt(x: Float): Float {
            val t = x / width
            val wave = 0.58f +
                0.24f * sin(t * 2f * PI.toFloat() * 2.3f) +
                0.10f * sin(t * 2f * PI.toFloat() * 5.7f + 1.3f) +
                0.05f * sin(t * 2f * PI.toFloat() * 11.1f + 0.7f)
            return (wave * height).coerceIn(height * 0.20f, height * 0.94f)
        }

        val path = Path()
        path.moveTo(0f, 0f)
        var x = 0f
        val step = width / 96f
        while (x <= width) {
            path.lineTo(x, depthAt(x))
            x += step
        }
        path.lineTo(width, depthAt(width))
        path.lineTo(width, 0f)
        path.close()

        // края сугроба растворяются, чтобы он не выглядел приклеенной полосой
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(
                0f to color.copy(alpha = 0f),
                0.07f to color.copy(alpha = 0.96f),
                0.93f to color.copy(alpha = 0.96f),
                1f to color.copy(alpha = 0f),
                startX = 0f,
                endX = width,
            ),
        )
        // мягкая тень под сугробом — снег «лежит», а не нарисован поверх
        drawPath(
            path = path,
            color = Color(0x160F1B24),
            style = Stroke(width = 3f),
        )
    }
}
