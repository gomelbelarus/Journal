package my.journal.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Живой 3D-рендер заполняемости склада хлористого калия.
 *
 * Рисуется прямо в приложении по фактическим данным журнала, поэтому процент
 * и тоннаж всегда совпадают с архивом.
 *
 * Раскладка жёсткая и одинаково работает в портретной и альбомной ориентации:
 * заголовок сверху, чаша в середине, процент с подписью снизу. Текст никогда
 * не накладывается на рендер, потому что у каждой части своя полоса.
 *
 * Цикл анимации: медленное заполнение чаши снизу вверх с набором процента →
 * набор подписи по буквам → пауза с пробегающим блеском → повтор.
 */
@Composable
fun WarehouseFillRender(
    percent: Float,
    tonnesLabel: String,
    shiftLine: String,
    modifier: Modifier = Modifier,
) {
    val value = percent.coerceIn(0f, 1f)

    val transition = rememberInfiniteTransition(label = "fill_render")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 11_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "fill_phase",
    )

    val fill = ((phase - 0.06f) / 0.46f).coerceIn(0f, 1f)
    val eased = fill * fill * (3f - 2f * fill)
    val level = value * eased
    val shownPercent = (value * eased * 100f).toInt()
    val typed = ((phase - 0.58f) / 0.22f).coerceIn(0f, 1f)
    val shine = ((phase - 0.82f) / 0.18f).coerceIn(0f, 1f)

    val caption = "заполнение большой чаши на конец смены"
    val captionShown = caption.substring(0, (caption.length * typed).toInt().coerceIn(0, caption.length))

    BoxWithConstraints(modifier = modifier) {
        val compact = maxHeight < 260.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // ——— заголовок
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "СКЛАД ХЛОРИСТОГО КАЛИЯ",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = if (compact) 10.sp else 12.sp),
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
                Text(
                    text = shiftLine,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = if (compact) 7.sp else 8.sp),
                    color = Color(0xFF4FB6D6),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }

            // ——— чаша
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawBowl(level = level, shine = shine)
                }
                // метки высоты справа — в своей полосе, чашу не перекрывают
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 4.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(if (compact) 18.dp else 30.dp),
                ) {
                    Text(
                        text = "3,4 м",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp),
                        color = Color(0xFF9DB2C6),
                        maxLines = 1,
                    )
                    Text(
                        text = "2,48 м",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp),
                        color = Color(0xFFD8E6F3),
                        maxLines = 1,
                    )
                }
            }

            // ——— процент и подпись
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "$shownPercent%",
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = if (compact) 20.sp else 26.sp),
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                )
                Text(
                    text = captionShown,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = if (compact) 7.sp else 9.sp),
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "($tonnesLabel)",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = if (compact) 7.sp else 8.sp),
                    color = Color(0xFFD8E6F3),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Рисует чашу склада в изометрии: пол, продукт до уровня [level], внешние стены,
 * рёбра, метки высоты и пробегающий блеск.
 *
 * L-контур чаши (вид сверху, x — вправо-вперёд, y — влево-вперёд):
 * (0,0) → (1,0) → (1,0,36) → (0,42,0,36) → (0,42,0,62) → (0,0,62).
 * Ближние к зрителю грани E2…E5 видны, дальние E1 и E6 — стены.
 */
private fun DrawScope.drawBowl(level: Float, shine: Float) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    val foot = listOf(
        0.00f to 0.00f,
        1.00f to 0.00f,
        1.00f to 0.36f,
        0.42f to 0.36f,
        0.42f to 0.62f,
        0.00f to 0.62f,
    )
    val heightVis = 1.0f
    val cosA = 0.866f
    val sinA = 0.5f
    val zK = 0.62f

    // Единичная проекция — чтобы потом подогнать масштаб по фактическим границам
    fun raw(x: Float, y: Float, z: Float): Offset =
        Offset((x - y) * cosA, (x + y) * sinA - z * zK)

    val boundsPoints = mutableListOf<Offset>()
    foot.forEach { (x, y) ->
        boundsPoints += raw(x, y, 0f)
        boundsPoints += raw(x, y, heightVis)
    }
    val minX = boundsPoints.minOf { it.x }
    val maxX = boundsPoints.maxOf { it.x }
    val minY = boundsPoints.minOf { it.y }
    val maxY = boundsPoints.maxOf { it.y }

    // Справа оставляем полосу под метки высоты
    val rightReserve = w * 0.16f
    val availW = (w - rightReserve) * 0.92f
    val availH = h * 0.94f
    val scale = minOf(availW / (maxX - minX), availH / (maxY - minY))
    val offsetX = (w - rightReserve - (maxX - minX) * scale) / 2f - minX * scale
    val offsetY = (h - (maxY - minY) * scale) / 2f - minY * scale

    fun project(x: Float, y: Float, z: Float): Offset {
        val p = raw(x, y, z)
        return Offset(p.x * scale + offsetX, p.y * scale + offsetY)
    }

    fun polygon(points: List<Offset>): Path = Path().apply {
        moveTo(points[0].x, points[0].y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
        close()
    }

    val steel = Color(0xFF1C7896)
    val ink = Color(0xFF8FE6F5)
    val iceTop = Color(0xFFDCE9F5)
    val iceLight = Color(0xFFBED4E7)
    val iceMid = Color(0xFFA8C3DA)
    val iceDark = Color(0xFF8FAEC7)
    val wallColor = Color(0xFF0B2028)

    // ——— пол
    val floor = polygon(foot.map { (x, y) -> project(x, y, 0f) })
    drawPath(floor, color = Color(0xFF07131A))
    drawPath(floor, color = steel.copy(alpha = 0.5f), style = Stroke(width = 1.2f))

    // ——— продукт: боковые грани (ближние к зрителю), затем верхняя площадка
    // Порядок граней — от дальней к ближней, чтобы перекрытия были корректными
    val visibleEdges = listOf(
        Triple(4, 5, iceLight),
        Triple(3, 4, iceMid),
        Triple(2, 3, iceLight),
        Triple(1, 2, iceDark),
    )
    if (level > 0.004f) {
        visibleEdges.forEach { (a, b, shade) ->
            val (x1, y1) = foot[a]
            val (x2, y2) = foot[b]
            val p1 = project(x1, y1, 0f)
            val p2 = project(x2, y2, 0f)
            val p3 = project(x2, y2, level)
            val p4 = project(x1, y1, level)
            drawPath(
                polygon(listOf(p1, p2, p3, p4)),
                color = shade,
            )
        }

        val top = polygon(foot.map { (x, y) -> project(x, y, level) })
        drawPath(
            top,
            brush = Brush.linearGradient(
                colors = listOf(iceTop, iceTop.copy(alpha = 0.88f)),
                start = project(0f, 0f, level),
                end = project(1f, 0.62f, level),
            ),
        )

        // Блеск пробегает по верхней площадке продукта, за её границы не выходит
        if (shine > 0f && shine < 1f) {
            val bandW = w * 0.16f
            val startX = -bandW + shine * (w + bandW * 2f)
            clipPath(top) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0f),
                            Color.White.copy(alpha = 0.35f),
                            Color.White.copy(alpha = 0f),
                        ),
                        startX = startX,
                        endX = startX + bandW,
                    ),
                    topLeft = Offset(0f, 0f),
                    size = Size(w, h),
                )
            }
        }

        drawPath(top, color = ink.copy(alpha = 0.85f), style = Stroke(width = 1.6f))
    }

    // ——— дальние стены (E1 и E6) — они за чашей
    listOf(0 to 1, 5 to 0).forEach { (a, b) ->
        val (x1, y1) = foot[a]
        val (x2, y2) = foot[b]
        val p1 = project(x1, y1, 0f)
        val p2 = project(x2, y2, 0f)
        val p3 = project(x2, y2, heightVis)
        val p4 = project(x1, y1, heightVis)
        drawPath(polygon(listOf(p1, p2, p3, p4)), color = wallColor)
        drawLine(
            color = ink,
            start = project(x1, y1, heightVis),
            end = project(x2, y2, heightVis),
            strokeWidth = 2.4f,
        )
    }

    // ——— рёбра чаши: вертикали по вершинам и верхний контур
    foot.forEach { (x, y) ->
        drawLine(
            color = steel.copy(alpha = 0.55f),
            start = project(x, y, 0f),
            end = project(x, y, heightVis),
            strokeWidth = 1.1f,
        )
    }
    foot.indices.forEach { index ->
        val (x1, y1) = foot[index]
        val (x2, y2) = foot[(index + 1) % foot.size]
        val near = index in listOf(1, 2, 3, 4)
        drawLine(
            color = if (near) ink.copy(alpha = 0.55f) else ink,
            start = project(x1, y1, heightVis),
            end = project(x2, y2, heightVis),
            strokeWidth = if (near) 1.3f else 2.2f,
        )
    }

    // ——— метки высоты справа: ось и риски
    val axisX = w - rightReserve * 0.55f
    val topY = project(0f, 0f, heightVis).y
    val bottomY = project(0f, 0f, 0f).y
    drawLine(
        color = Color(0xFF3A4750),
        start = Offset(axisX, topY),
        end = Offset(axisX, bottomY),
        strokeWidth = 2f,
    )
    listOf(1f, 0.73f).forEach { fraction ->
        val y = bottomY - (bottomY - topY) * fraction
        drawLine(
            color = Color(0xFF5A6B77),
            start = Offset(axisX - w * 0.02f, y),
            end = Offset(axisX + w * 0.02f, y),
            strokeWidth = 1.6f,
        )
    }

    // ——— уголки кадра
    val corner = Color(0xFF2B3A44)
    val len = minOf(w, h) * 0.04f
    fun cornerMarks(x: Float, y: Float, dx: Float, dy: Float) {
        drawLine(corner, Offset(x, y), Offset(x + dx * len, y), strokeWidth = 2f)
        drawLine(corner, Offset(x, y), Offset(x, y + dy * len), strokeWidth = 2f)
    }
    cornerMarks(0f, 0f, 1f, 1f)
    cornerMarks(w, 0f, -1f, 1f)
    cornerMarks(0f, h, 1f, -1f)
    cornerMarks(w, h, -1f, -1f)
}
