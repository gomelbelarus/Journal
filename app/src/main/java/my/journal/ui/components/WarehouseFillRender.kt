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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Живой 3D-рендер заполняемости склада хлористого калия.
 *
 * Рисуется прямо в приложении, поэтому всегда совпадает с данными: процент, подпись
 * и тоннаж берутся из журнала, а не «зашиты» в готовое видео.
 *
 * Цикл: наклон камеры → медленное заполнение чаши снизу вверх с набором процента →
 * набор подписи по буквам → пауза 4 секунды с пробегающим блеском. Затем повтор.
 *
 * Оформление: чистый чёрный фон, палитра «сталь и лёд», один L-контур чаши (без секторов
 * и подписей внутри), высокие внешние стены, метки высоты справа.
 */
@Composable
fun WarehouseFillRender(
    percent: Float,
    percentLabel: String,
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

    // Этапы цикла
    val fill = ((phase - 0.06f) / 0.46f).coerceIn(0f, 1f)
    val typed = ((phase - 0.58f) / 0.22f).coerceIn(0f, 1f)
    val shine = ((phase - 0.84f) / 0.16f).coerceIn(0f, 1f)
    // Плавное начало и конец заполнения
    val eased = fill * fill * (3f - 2f * fill)
    val level = value * eased
    val shownPercent = (value * eased * 100f)

    val caption = "заполнение большой чаши на конец смены"
    val captionShown = caption.substring(0, (caption.length * typed).toInt().coerceIn(0, caption.length))

    val ink = Color(0xFF8FE6F5)
    val steel = Color(0xFF1C7896)
    val iceTop = Color(0xFFD8E6F3)
    val iceSideLight = Color(0xFFB9D0E4)
    val iceSideDark = Color(0xFF9FBBD2)
    val wall = Color(0xFF0E2A33)

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawWarehouse(
                percentLevel = level,
                shine = shine,
                ink = ink,
                steel = steel,
                iceTop = iceTop,
                iceSideLight = iceSideLight,
                iceSideDark = iceSideDark,
                wall = wall,
            )
        }

        // ——— заголовок
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "СКЛАД ХЛОРИСТОГО КАЛИЯ",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                text = shiftLine,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = Color(0xFF4FB6D6),
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }

        // ——— метки высоты справа
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .offset(y = (-14).dp)
                .padding(end = 2.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            Text("3,4 м", style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp), color = Color(0xFF9DB2C6))
            Text("2,48 м", style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp), color = Color(0xFFD8E6F3))
        }

        // ——— процент, подпись, тоннаж
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "${shownPercent.toInt()}%",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
            )
            Text(
                text = captionShown,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp),
            ) {
                Row(
                    modifier = Modifier
                        .size(width = 1.dp, height = 1.dp)
                        .padding(0.dp),
                ) {}
                Text(
                    text = "($tonnesLabel)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFD8E6F3),
                    modifier = Modifier
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }
    }
}

/** Рисует чашу: стены, продукт до уровня [percentLevel], блики и уголки кадра. */
private fun DrawScope.drawWarehouse(
    percentLevel: Float,
    shine: Float,
    ink: Color,
    steel: Color,
    iceTop: Color,
    iceSideLight: Color,
    iceSideDark: Color,
    wall: Color,
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    val cx = w * 0.46f
    val cy = h * 0.52f
    val s = minOf(w * 0.56f, h * 0.62f)

    // Изометрия: мир (x — вправо-вперёд, y — влево-вперёд, z — вверх)
    fun project(x: Float, y: Float, z: Float): Offset {
        val px = cx + (x - y) * 0.866f * s
        val py = cy + (x + y) * 0.5f * s - z * s * 0.62f
        return Offset(px, py)
    }

    // L-контур чаши (единый контур, без секторов)
    val foot = listOf(
        0.00f to 0.00f,
        1.00f to 0.00f,
        1.00f to 0.62f,
        0.42f to 0.62f,
        0.42f to 0.36f,
        0.00f to 0.36f,
    )
    val heightVis = 1.0f

    // ——— пол
    val floor = Path().apply {
        val p0 = project(foot[0].first, foot[0].second, 0f)
        moveTo(p0.x, p0.y)
        foot.drop(1).forEach { (x, y) ->
            val p = project(x, y, 0f)
            lineTo(p.x, p.y)
        }
        close()
    }
    drawPath(floor, color = Color(0xFF08141A))
    drawPath(floor, color = steel.copy(alpha = 0.55f), style = Stroke(width = 1.2f))

    // ——— продукт: боковые грани, затем верхняя площадка
    val visibleEdges = listOf(1 to 2, 2 to 3, 0 to 1)
    visibleEdges.forEachIndexed { index, (a, b) ->
        val (x1, y1) = foot[a]
        val (x2, y2) = foot[b]
        val bottomA = project(x1, y1, 0f)
        val bottomB = project(x2, y2, 0f)
        val topA = project(x1, y1, percentLevel)
        val topB = project(x2, y2, percentLevel)
        val side = Path().apply {
            moveTo(bottomA.x, bottomA.y)
            lineTo(bottomB.x, bottomB.y)
            lineTo(topB.x, topB.y)
            lineTo(topA.x, topA.y)
            close()
        }
        val color = when (index) {
            0 -> iceSideDark
            1 -> iceSideLight
            else -> iceSideLight.copy(alpha = 0.92f)
        }
        drawPath(side, color = color)
    }
    if (percentLevel > 0.01f) {
        val top = Path().apply {
            val p0 = project(foot[0].first, foot[0].second, percentLevel)
            moveTo(p0.x, p0.y)
            foot.drop(1).forEach { (x, y) ->
                val p = project(x, y, percentLevel)
                lineTo(p.x, p.y)
            }
            close()
        }
        drawPath(
            top,
            brush = Brush.linearGradient(
                colors = listOf(iceTop, iceTop.copy(alpha = 0.9f)),
                start = project(0f, 0f, percentLevel),
                end = project(1f, 0.62f, percentLevel),
            ),
        )
        drawPath(top, color = ink.copy(alpha = 0.75f), style = Stroke(width = 1.4f))
    }

    // ——— внешние стены (дальние грани) с кромкой
    val backEdges = listOf(3 to 4, 4 to 5, 5 to 0)
    backEdges.forEach { (a, b) ->
        val (x1, y1) = foot[a]
        val (x2, y2) = foot[b]
        val bottomA = project(x1, y1, 0f)
        val bottomB = project(x2, y2, 0f)
        val topA = project(x1, y1, heightVis)
        val topB = project(x2, y2, heightVis)
        val wallPath = Path().apply {
            moveTo(bottomA.x, bottomA.y)
            lineTo(bottomB.x, bottomB.y)
            lineTo(topB.x, topB.y)
            lineTo(topA.x, topA.y)
            close()
        }
        drawPath(wallPath, color = wall.copy(alpha = 0.9f))
        drawPath(wallPath, color = steel.copy(alpha = 0.85f), style = Stroke(width = 1.2f))
        drawLine(
            color = ink,
            start = topA,
            end = topB,
            strokeWidth = 2.2f,
        )
    }

    // ——— блик, пробегающий по продукту в паузе
    if (percentLevel > 0.02f && shine > 0f && shine < 1f) {
        val startX = -w * 0.2f + shine * (w * 1.4f)
        drawLine(
            color = Color.White.copy(alpha = 0.18f),
            start = Offset(startX, 0f),
            end = Offset(startX + w * 0.12f, h),
            strokeWidth = w * 0.05f,
        )
    }

    // ——— уголки кадра
    val corner = Color(0xFF2B3A44)
    val len = w * 0.035f
    fun cornerPath(x: Float, y: Float, dx: Float, dy: Float) {
        drawLine(corner, Offset(x, y), Offset(x + dx * len, y), strokeWidth = 2f)
        drawLine(corner, Offset(x, y), Offset(x, y + dy * len), strokeWidth = 2f)
    }
    cornerPath(0f, 0f, 1f, 1f)
    cornerPath(w, 0f, -1f, 1f)
    cornerPath(0f, h, 1f, -1f)
    cornerPath(w, h, -1f, -1f)
}

/** Текстовая метка процента для бейджа в шапке — формат «73%». */
fun formatPercentBadge(percent: Float): String = "${(percent * 100f).toInt()}%"
