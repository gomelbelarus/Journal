package my.journal.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Живой 3D-рендер заполняемости склада хлористого калия (согласованный вид 1.4).
 *
 * Логика повторяет утверждённый прототип:
 *  - контур чаши в метрах: (0,0) → (24,0) → (24,36) → (10,36) → (10,42) → (0,42), высота стен
 *    на рендере 9,4 м (реальные 3,4 м), чтобы была видна анимация заполнения;
 *  - камера: наклон 90° → 14°, поворот 20° — как в согласованной анимации;
 *  - пол — неоновая сетка 4 × 4 м внутри контура, стены — прозрачные грани с неоновым контуром
 *    и стойками по углам, материал — призма того же контура с верхней площадкой «лёд»;
 *  - справа шкала высоты 3,4 м и текущий уровень.
 *
 * Данные всегда настоящие: процент и тоннаж приходят из журнала, поэтому окно и архив совпадают.
 */
@Composable
fun WarehouseFillRender(
    percent: Float,
    tonnesLabel: String,
    shiftLine: String,
    modifier: Modifier = Modifier,
    // если задано, кадр рисуется по этой фазе 0…1 — так записывается видео для «Поделиться»
    phaseOverride: Float? = null,
) {
    val value = percent.coerceIn(0f, 1f)
    val measurer = rememberTextMeasurer()

    val transition = rememberInfiniteTransition(label = "fill_render")
    val animatedPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 11_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "fill_phase",
    )
    val phase = phaseOverride ?: animatedPhase

    // наклон камеры в начале цикла, затем медленное заполнение
    val tilt = ((phase - 0.02f) / 0.12f).coerceIn(0f, 1f)
    val phi = 90f - 76f * (tilt * tilt * (3f - 2f * tilt))
    val fill = ((phase - 0.10f) / 0.45f).coerceIn(0f, 1f)
    val eased = fill * fill * (3f - 2f * fill)
    val level = value * eased
    val shownPercent = (value * eased * 100f).toInt()

    val typed = ((phase - 0.58f) / 0.22f).coerceIn(0f, 1f)
    val sweep = ((phase - 0.84f) / 0.16f).coerceIn(0f, 1f)
    val caption = "заполнение большой чаши на конец смены"
    val captionShown = caption.substring(0, (caption.length * typed).toInt().coerceIn(0, caption.length))
    val levelMeters = level * WALL_HEIGHT

    BoxWithConstraints(modifier = modifier.clipToBounds()) {
        // Три режима по высоте: обычный, компактный и совсем низкий (телефон в альбоме)
        val compact = maxHeight < 300.dp
        val tiny = maxHeight < 210.dp
        Column(modifier = Modifier.fillMaxSize().clipToBounds()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (tiny) 0.dp else 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "СКЛАД ХЛОРИСТОГО КАЛИЯ",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = if (tiny) 10.sp else if (compact) 12.sp else 15.sp,
                    ),
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFECF4FF),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
                if (!tiny) {
                    Text(
                        text = shiftLine,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = if (compact) 8.sp else 10.sp),
                        color = Color(0xFF3CE2FF).copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds(),
            ) {
                drawNeonBowl(
                    level = level,
                    phi = phi,
                    sweep = sweep,
                    levelMeters = levelMeters,
                    measurer = measurer,
                    compact = compact,
                    tiny = tiny,
                )
            }

            // Подпись снизу: в альбоме — одной строкой, чтобы ничего не срезалось
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (tiny) 0.dp else 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (tiny) {
                    Text(
                        text = "$shownPercent%  ·  ($tonnesLabel)",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE2EEFA),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.padding(vertical = 1.dp),
                    )
                } else {
                    Text(
                        text = "$shownPercent%",
                        style = MaterialTheme.typography.headlineLarge.copy(fontSize = if (compact) 26.sp else 38.sp),
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFBCCEE4),
                        maxLines = 1,
                    )
                    Text(
                        text = captionShown,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = if (compact) 9.sp else 12.sp),
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE2EEFA),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "($tonnesLabel)",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = if (compact) 9.sp else 11.sp),
                        color = Color(0xFFECF4FF),
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

/** Реальная высота стен склада, м. */
private const val WALL_HEIGHT = 3.4f

/** Высота стен на рендере: выше реальной, чтобы анимация заполнения была видна. */
private const val WALL_HEIGHT_VIS = 9.4f

/** Контур чаши в метрах — один внешний L-контур, без внутренних секторов. */
private val OUTLINE = listOf(
    0f to 0f,
    24f to 0f,
    24f to 36f,
    10f to 36f,
    10f to 42f,
    0f to 42f,
)

private data class V3(val x: Float, val y: Float, val z: Float)

private class Camera(val dir: V3, val right: V3, val up: V3)

private fun camera(phiDeg: Float, thetaDeg: Float): Camera {
    val p = Math.toRadians(phiDeg.toDouble())
    val t = Math.toRadians(thetaDeg.toDouble())
    val sp = sin(p).toFloat()
    val cp = cos(p).toFloat()
    val st = sin(t).toFloat()
    val ct = cos(t).toFloat()
    return Camera(
        dir = V3(st * cp, ct * cp, sp),
        right = V3(ct, -st, 0f),
        up = V3(-st * sp, -ct * sp, cp),
    )
}

private fun DrawScope.drawNeonBowl(
    level: Float,
    phi: Float,
    sweep: Float,
    levelMeters: Float,
    measurer: TextMeasurer,
    compact: Boolean,
    tiny: Boolean = false,
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    val cam = camera(phi, 20f)

    fun flat(x: Float, y: Float, z: Float): Offset {
        val px = x * cam.right.x + y * cam.right.y + z * cam.right.z
        val py = -(x * cam.up.x + y * cam.up.y + z * cam.up.z)
        return Offset(px, py)
    }

    val all = OUTLINE.flatMap { (x, y) -> listOf(flat(x, y, 0f), flat(x, y, WALL_HEIGHT_VIS)) }
    val minX = all.minOf { it.x }
    val maxX = all.maxOf { it.x }
    val minY = all.minOf { it.y }
    val maxY = all.maxOf { it.y }
    // справа оставляем полосу под шкалу высоты, чаша занимает остальное и масштабируется сама
    val axisReserve = minOf(w * 0.17f, 60f)
    val usable = w - axisReserve
    val scale = minOf(usable * 0.97f / (maxX - minX), h * 0.74f / (maxY - minY))
    val cx = usable / 2f + 2f - (minX + maxX) / 2f * scale
    val cy = h * 0.48f - (minY + maxY) / 2f * scale

    fun project(x: Float, y: Float, z: Float): Offset {
        val p = flat(x, y, z)
        return Offset(cx + p.x * scale, cy + p.y * scale)
    }

    fun pathOf(points: List<Offset>): Path = Path().apply {
        moveTo(points[0].x, points[0].y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
        close()
    }

    val cyan = Color(0xFF3CE2FF)
    val cyanDim = Color(0xFF1A6E8C)
    val materialSide = Color(0xFF96B0CD)
    val materialTop = Color(0xFFE2EEFA)

    // ——— мягкое свечение под чашей
    drawCircle(
        brush = androidx.compose.ui.graphics.Brush.radialGradient(
            colors = listOf(Color(0xFF0E2A36), Color(0xFF000000)),
            center = project(12f, 21f, 0f),
            radius = maxOf(w, h) * 0.55f,
        ),
        radius = maxOf(w, h) * 0.55f,
        center = project(12f, 21f, 0f),
    )

    // ——— пол: неоновая сетка внутри контура
    val floorPath = pathOf(OUTLINE.map { (x, y) -> project(x, y, 0f) })
    clipPath(floorPath) {
        var x = 0f
        while (x <= 24.01f) {
            val a = project(x, 0f, 0f)
            val b = project(x, 42f, 0f)
            drawLine(cyan.copy(alpha = 0.10f), a, b, strokeWidth = 1f)
            x += 4f
        }
        var y = 0f
        while (y <= 42.01f) {
            val a = project(0f, y, 0f)
            val b = project(24f, y, 0f)
            drawLine(cyan.copy(alpha = 0.10f), a, b, strokeWidth = 1f)
            y += 4f
        }
    }
    drawPath(floorPath, color = cyanDim.copy(alpha = 0.65f), style = Stroke(width = 1.2f))

    // ——— материал: призма того же контура до уровня fill
    val fillHeight = level * WALL_HEIGHT_VIS
    if (level > 0.004f) {
        // depth, точки грани, это верхняя площадка
        val faces = mutableListOf<Triple<Float, List<Offset>, Boolean>>()
        val topPoints = OUTLINE.map { (x, y) -> project(x, y, fillHeight) }
        val centreX = OUTLINE.sumOf { it.first.toDouble() }.toFloat() / OUTLINE.size
        val centreY = OUTLINE.sumOf { it.second.toDouble() }.toFloat() / OUTLINE.size
        faces += Triple(
            centreX * cam.dir.x + centreY * cam.dir.y + fillHeight * cam.dir.z,
            topPoints,
            true,
        )
        OUTLINE.indices.forEach { index ->
            val (x1, y1) = OUTLINE[index]
            val (x2, y2) = OUTLINE[(index + 1) % OUTLINE.size]
            val nx = y2 - y1
            val ny = -(x2 - x1)
            if (nx * cam.dir.x + ny * cam.dir.y <= 0.001f) return@forEach
            val mx = (x1 + x2) / 2f
            val my = (y1 + y2) / 2f
            faces += Triple(
                mx * cam.dir.x + my * cam.dir.y + fillHeight * 0.5f * cam.dir.z,
                listOf(
                    project(x1, y1, 0f),
                    project(x2, y2, 0f),
                    project(x2, y2, fillHeight),
                    project(x1, y1, fillHeight),
                ),
                false,
            )
        }
        faces.sortedBy { it.first }.forEach { (_, points, isTop) ->
            if (isTop) {
                drawPath(pathOf(points), color = materialTop)
                drawPath(
                    pathOf(points),
                    color = Color(0xFFFFF4D6).copy(alpha = 0.9f),
                    style = Stroke(width = 1.2f),
                )
            } else {
                drawPath(pathOf(points), color = materialSide)
            }
        }
    }

    // ——— стены: прозрачные грани по всему контуру
    OUTLINE.indices.forEach { index ->
        val (x1, y1) = OUTLINE[index]
        val (x2, y2) = OUTLINE[(index + 1) % OUTLINE.size]
        drawPath(
            pathOf(
                listOf(
                    project(x1, y1, 0f),
                    project(x2, y2, 0f),
                    project(x2, y2, WALL_HEIGHT_VIS),
                    project(x1, y1, WALL_HEIGHT_VIS),
                ),
            ),
            color = cyan.copy(alpha = 0.07f),
        )
    }

    // ——— неоновый контур: верх, низ и стойки по углам
    val topRim = OUTLINE.map { (x, y) -> project(x, y, WALL_HEIGHT_VIS) }
    val rimPath = pathOf(topRim)
    // свечение: широкая полупрозрачная обводка + тонкая яркая
    drawPath(rimPath, color = cyan.copy(alpha = 0.16f), style = Stroke(width = 7f))
    drawPath(rimPath, color = cyan.copy(alpha = 0.40f), style = Stroke(width = 3.5f))
    drawPath(rimPath, color = cyan, style = Stroke(width = 1.8f))

    OUTLINE.forEach { (x, y) ->
        val start = project(x, y, fillHeight)
        val end = project(x, y, WALL_HEIGHT_VIS)
        drawLine(cyan.copy(alpha = 0.25f), start, end, strokeWidth = 5f)
        drawLine(cyan.copy(alpha = 0.85f), start, end, strokeWidth = 1.8f)
    }

    // ——— шкала высоты справа
    val axisX = w - maxOf(14f, w * 0.05f)
    val axisTop = h * 0.16f
    val axisBottom = h * 0.88f
    drawLine(cyan.copy(alpha = 0.30f), Offset(axisX, axisTop), Offset(axisX, axisBottom), strokeWidth = 1.2f)
    repeat(11) { index ->
        val y = axisBottom - (axisBottom - axisTop) * index / 10f
        val len = if (index % 5 == 0) w * 0.016f else w * 0.009f
        drawLine(
            color = cyan.copy(alpha = if (index % 5 == 0) 0.65f else 0.35f),
            start = Offset(axisX - len, y),
            end = Offset(axisX + len, y),
            strokeWidth = 1.2f,
        )
    }
    val levelY = axisBottom - (axisBottom - axisTop) * level.coerceIn(0f, 1f)
    drawLine(
        color = Color(0xFFE8F2FC),
        start = Offset(axisX - w * 0.045f, levelY),
        end = Offset(axisX + w * 0.02f, levelY),
        strokeWidth = 2.2f,
    )

    val labelStyle = TextStyle(color = Color(0xFF7A8CA2), fontSize = if (tiny) 7.sp else if (compact) 8.sp else 10.sp)
    val levelStyle = TextStyle(color = Color(0xFFE8F2FC), fontSize = if (tiny) 7.sp else if (compact) 8.sp else 10.sp)
    val topLabel = measurer.measure(AnnotatedString("3,4 м"), labelStyle)
    val topLabelAt = Offset(axisX - 6f - topLabel.size.width, axisTop - topLabel.size.height / 2f)
    // подложка, чтобы цифры читались поверх материала
    drawRect(
        color = Color(0xCC000000),
        topLeft = Offset(topLabelAt.x - 4f, topLabelAt.y - 1f),
        size = Size(topLabel.size.width + 8f, topLabel.size.height + 2f),
    )
    drawText(topLabel, topLeft = topLabelAt)

    val levelLabelText = String.format("%.2f м", levelMeters).replace('.', ',')
    val levelLabel = measurer.measure(AnnotatedString(levelLabelText), levelStyle)
    val levelLabelAt = Offset(axisX - 6f - levelLabel.size.width, levelY - levelLabel.size.height / 2f)
    drawRect(
        color = Color(0xCC000000),
        topLeft = Offset(levelLabelAt.x - 4f, levelLabelAt.y - 1f),
        size = Size(levelLabel.size.width + 8f, levelLabel.size.height + 2f),
    )
    drawText(levelLabel, topLeft = levelLabelAt)

    // ——— блик, пробегающий по материалу в паузе
    if (level > 0.02f && sweep > 0f && sweep < 1f) {
        val bandW = w * 0.10f
        val startX = -bandW + sweep * (w + bandW * 2f)
        val topPath = pathOf(OUTLINE.map { (x, y) -> project(x, y, fillHeight) })
        clipPath(topPath) {
            drawLine(
                color = Color.White.copy(alpha = 0.22f),
                start = Offset(startX, 0f),
                end = Offset(startX + bandW * 0.5f, h),
                strokeWidth = bandW,
            )
        }
    }

    // ——— уголки кадра
    val corner = cyan.copy(alpha = 0.45f)
    val len = minOf(w, h) * 0.045f
    fun cornerMarks(x: Float, y: Float, dx: Float, dy: Float) {
        drawLine(corner, Offset(x, y), Offset(x + dx * len, y), strokeWidth = 1.5f)
        drawLine(corner, Offset(x, y), Offset(x, y + dy * len), strokeWidth = 1.5f)
    }
    cornerMarks(0f, 0f, 1f, 1f)
    cornerMarks(w, 0f, -1f, 1f)
    cornerMarks(0f, h, 1f, -1f)
    cornerMarks(w, h, -1f, -1f)
}
