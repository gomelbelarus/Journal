package my.journal.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Скобка-«крючок» слева от карточки: показывает, что запись без единиц транспорта
 * относится к карточке с вагонами выше (продукт уехал в том же транспорте).
 *
 * Рисуется как «└»: вертикальная линия сверху вниз и скруглённый поворот вправо,
 * к самой карточке.
 */
@Composable
fun TransportPartBracket(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val x = w * 0.38f
        val radius = minOf(w - x, h * 0.22f)
        val midY = h * 0.5f
        val path = Path().apply {
            moveTo(x, 0f)
            lineTo(x, midY - radius)
            quadraticBezierTo(x, midY, x + radius, midY)
            lineTo(w, midY)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
        )
    }
}
