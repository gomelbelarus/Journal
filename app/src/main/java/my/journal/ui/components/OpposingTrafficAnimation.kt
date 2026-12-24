package my.journal.ui.components

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.isActive
import my.journal.R
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Верхняя анимация главного экрана (вид сверху, встречные полосы, Material Design 3 / Material You):
 * - сверху по ж/д пути неторопливо движется состав из полувагонов с биг-бэгами (3 в ширину × 12) влево (←);
 * - снизу по дороге медленно движутся бортовая фура (2 × 7 биг-бэгов) и 3-осный самосвал (2 × 4 биг-бэга) вправо (→).
 *
 * Иллюстрации окрашиваются динамически через единый duotone ColorMatrix в роли MaterialTheme.colorScheme
 * (`primary`/`primaryContainer` для вагонов и грузовиков одновременно),
 * поэтому автоматически подстраиваются под обои Android 12+ и светлую/тёмную темы.
 * Вагоны заметно крупнее машин. По нажатию с лёгкой вибрацией ненадолго ускоряются.
 */
@Composable
fun OpposingTrafficAnimation(
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f

    val gondolaBmp = ImageBitmap.imageResource(R.drawable.sprite_gondola)
    val semiBmp = ImageBitmap.imageResource(R.drawable.sprite_semi_truck)
    val dumpBmp = ImageBitmap.imageResource(R.drawable.sprite_dump_truck)

    // Единый двухтоновый фильтр Material Design 3 для вагонов и машин (подстраивается под обои и тему)
    val vehicleFilter = remember(scheme, isDark) {
        val shadowTone = if (isDark) {
            lerp(scheme.primaryContainer, Color.Black, 0.22f)
        } else {
            lerp(scheme.onPrimaryContainer, scheme.primary, 0.35f)
        }
        val highlightTone = if (isDark) {
            scheme.onPrimaryContainer
        } else {
            scheme.primaryContainer
        }
        duotoneColorFilter(shadowTone, highlightTone)
    }

    val laneBg = if (isDark) scheme.surfaceContainerHigh.copy(alpha = 0.72f) else scheme.surfaceContainerHigh.copy(alpha = 0.85f)
    val laneBorder = scheme.outlineVariant.copy(alpha = if (isDark) 0.55f else 0.70f)
    val sleeperColor = scheme.outline.copy(alpha = if (isDark) 0.30f else 0.28f)
    val railMetalColor = scheme.outline.copy(alpha = if (isDark) 0.72f else 0.68f)
    val roadEdgeColor = scheme.outlineVariant.copy(alpha = if (isDark) 0.65f else 0.80f)
    val dividerColor = scheme.outlineVariant.copy(alpha = if (isDark) 0.75f else 0.85f)
    val chevronColor = scheme.onSurfaceVariant.copy(alpha = if (isDark) 0.62f else 0.58f)
    val shadowFilter = remember(isDark) {
        ColorFilter.tint(Color.Black.copy(alpha = if (isDark) 0.40f else 0.16f), BlendMode.SrcIn)
    }
    val headlightBeamColor = Color(0xFFFFF1B8)
    val headlightBulbColor = Color(0xFFFFFBE6)
    val taillightColor = Color(0xFFFF4D4D)

    var railPhase by remember { mutableFloatStateOf(0.18f) }
    var roadPhase by remember { mutableFloatStateOf(0.08f) }
    var boostUntilMs by remember { mutableLongStateOf(0L) }
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }

    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val boost = if (SystemClock.uptimeMillis() < boostUntilMs) BOOST_FACTOR else 1f
                    // Спокойный ритм: грузовики движутся заметно медленнее (22 с/цикл), вагоны — 11.5 с/цикл
                    railPhase = (railPhase + dt * (1f / RAIL_CYCLE_SECONDS) * boost) % 1f
                    roadPhase = (roadPhase + dt * (1f / ROAD_CYCLE_SECONDS) * boost) % 1f
                }
                lastNanos = nanos
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                boostUntilMs = SystemClock.uptimeMillis() + BOOST_DURATION_MS
            },
    ) {
        val w = size.width
        val h = size.height
        if (w < 60f || h < 60f) return@Canvas

        val strokeThin = 1.dp.toPx()
        // Минимальный отступ в половину толщины контура, чтобы края полос шли вровень с карточкой даты и кнопками
        val padX = strokeThin / 2f
        val divGap = (h * 0.14f).coerceIn(18f, 32f)
        val availH = (h - divGap).coerceAtLeast(48f)
        // Верхняя полоса шире нижней, чтобы полувагоны были заметно крупнее грузовых машин
        val railLaneH = availH * 0.57f
        val roadLaneH = availH * 0.43f
        val railRadius = min(railLaneH * 0.22f, 18.dp.toPx())
        val roadRadius = min(roadLaneH * 0.26f, 16.dp.toPx())
        val railCy = railLaneH / 2f
        val divY = railLaneH + divGap / 2f
        val roadTop = railLaneH + divGap
        val roadCy = roadTop + roadLaneH / 2f

        // ---- 1. Верхняя полоса: ж/д путь + полувагоны с биг-бэгами (3 в ширину) влево (←) ----
        val railRect = RoundRect(
            rect = Rect(padX, 0f, w - padX, railLaneH),
            cornerRadius = CornerRadius(railRadius, railRadius),
        )
        val railClip = Path().apply { addRoundRect(railRect) }
        drawRoundRect(
            color = laneBg,
            topLeft = Offset(padX, 0f),
            size = Size(w - padX * 2f, railLaneH),
            cornerRadius = CornerRadius(railRadius, railRadius),
        )
        clipPath(railClip) {
            drawRailBed(
                left = padX,
                right = w - padX,
                cy = railCy,
                laneH = railLaneH,
                sleeperColor = sleeperColor,
                railColor = railMetalColor,
            )

            val gH = railLaneH * 0.90f
            val gW = gH * (gondolaBmp.width.toFloat() / gondolaBmp.height.toFloat())
            // Минимальный зазор, чтобы автосцепки СА-3 визуально стыковались
            val pitch = (gW * 0.985f).coerceAtLeast(48f)
            val offset = railPhase * pitch
            val shadowDx = 1.5.dp.toPx()
            val shadowDy = 3.dp.toPx()

            var x = padX - offset
            while (x > padX - pitch) x -= pitch
            while (x < w - padX + pitch) {
                drawSprite(
                    bitmap = gondolaBmp,
                    x = x,
                    cy = railCy,
                    width = gW,
                    height = gH,
                    colorFilter = vehicleFilter,
                    shadowFilter = shadowFilter,
                    shadowOffset = Offset(shadowDx, shadowDy),
                )
                x += pitch
            }
        }
        drawRoundRect(
            color = laneBorder,
            topLeft = Offset(padX, 0f),
            size = Size(w - padX * 2f, railLaneH),
            cornerRadius = CornerRadius(railRadius, railRadius),
            style = Stroke(width = strokeThin),
        )

        // ---- 2. Разделитель полос со встречными шевронами (← сверху, → снизу) ----
        drawLaneDivider(
            left = padX + 10.dp.toPx(),
            right = w - padX - 10.dp.toPx(),
            y = divY,
            dashColor = dividerColor,
            chevronColor = chevronColor,
        )

        // ---- 3. Нижняя полоса: автодорога + фура (2×7) и самосвал (2×4) вправо (→) ----
        val roadRect = RoundRect(
            rect = Rect(padX, roadTop, w - padX, roadTop + roadLaneH),
            cornerRadius = CornerRadius(roadRadius, roadRadius),
        )
        val roadClip = Path().apply { addRoundRect(roadRect) }
        drawRoundRect(
            color = laneBg,
            topLeft = Offset(padX, roadTop),
            size = Size(w - padX * 2f, roadLaneH),
            cornerRadius = CornerRadius(roadRadius, roadRadius),
        )
        clipPath(roadClip) {
            drawRoadSurface(
                left = padX,
                right = w - padX,
                cy = roadCy,
                laneH = roadLaneH,
                edgeColor = roadEdgeColor,
                dashColor = dividerColor,
            )

            // Машины заметно компактнее вагонов (высота ~60% от высоты полувагона)
            val semiH = roadLaneH * 0.72f
            val semiW = semiH * (semiBmp.width.toFloat() / semiBmp.height.toFloat())
            val dumpH = roadLaneH * 0.76f
            val dumpW = dumpH * (dumpBmp.width.toFloat() / dumpBmp.height.toFloat())
            val truckGap = (roadLaneH * 1.15f).coerceAtLeast(36f)
            val cycleW = (semiW + truckGap + dumpW + truckGap).coerceAtLeast(w + semiW)
            val shift = roadPhase * cycleW
            val shadowDx = 1.5.dp.toPx()
            val shadowDy = 2.5.dp.toPx()

            var base = padX - cycleW + shift
            while (base < w - padX + cycleW) {
                val semiX = base
                val dumpX = base + semiW + truckGap

                val beamMargin = roadLaneH * 2.2f
                if (semiX + semiW + beamMargin > padX && semiX - 10.dp.toPx() < w - padX) {
                    if (isDark) {
                        drawTruckHeadlights(
                            frontX = semiX + semiW - 2.dp.toPx(),
                            rearX = semiX + 2.dp.toPx(),
                            cy = roadCy,
                            truckH = semiH,
                            beamColor = headlightBeamColor,
                            bulbColor = headlightBulbColor,
                            tailColor = taillightColor,
                        )
                    }
                    drawSprite(
                        bitmap = semiBmp,
                        x = semiX,
                        cy = roadCy,
                        width = semiW,
                        height = semiH,
                        colorFilter = vehicleFilter,
                        shadowFilter = shadowFilter,
                        shadowOffset = Offset(shadowDx, shadowDy),
                    )
                    if (isDark) {
                        drawTruckBulbs(
                            frontX = semiX + semiW - 2.dp.toPx(),
                            rearX = semiX + 2.dp.toPx(),
                            cy = roadCy,
                            truckH = semiH,
                            bulbColor = headlightBulbColor,
                            tailColor = taillightColor,
                        )
                    }
                }

                if (dumpX + dumpW + beamMargin > padX && dumpX - 10.dp.toPx() < w - padX) {
                    if (isDark) {
                        drawTruckHeadlights(
                            frontX = dumpX + dumpW - 2.dp.toPx(),
                            rearX = dumpX + 2.dp.toPx(),
                            cy = roadCy,
                            truckH = dumpH,
                            beamColor = headlightBeamColor,
                            bulbColor = headlightBulbColor,
                            tailColor = taillightColor,
                        )
                    }
                    drawSprite(
                        bitmap = dumpBmp,
                        x = dumpX,
                        cy = roadCy,
                        width = dumpW,
                        height = dumpH,
                        colorFilter = vehicleFilter,
                        shadowFilter = shadowFilter,
                        shadowOffset = Offset(shadowDx, shadowDy),
                    )
                    if (isDark) {
                        drawTruckBulbs(
                            frontX = dumpX + dumpW - 2.dp.toPx(),
                            rearX = dumpX + 2.dp.toPx(),
                            cy = roadCy,
                            truckH = dumpH,
                            bulbColor = headlightBulbColor,
                            tailColor = taillightColor,
                        )
                    }
                }

                base += cycleW
            }
        }
        drawRoundRect(
            color = laneBorder,
            topLeft = Offset(padX, roadTop),
            size = Size(w - padX * 2f, roadLaneH),
            cornerRadius = CornerRadius(roadRadius, roadRadius),
            style = Stroke(width = strokeThin),
        )
    }
}

private fun duotoneColorFilter(shadowColor: Color, highlightColor: Color): ColorFilter {
    val r0 = shadowColor.red
    val g0 = shadowColor.green
    val b0 = shadowColor.blue
    val r1 = highlightColor.red
    val g1 = highlightColor.green
    val b1 = highlightColor.blue
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                r1 - r0, 0f, 0f, 0f, r0 * 255f,
                g1 - g0, 0f, 0f, 0f, g0 * 255f,
                b1 - b0, 0f, 0f, 0f, b0 * 255f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}

private fun DrawScope.drawSprite(
    bitmap: ImageBitmap,
    x: Float,
    cy: Float,
    width: Float,
    height: Float,
    colorFilter: ColorFilter,
    shadowFilter: ColorFilter,
    shadowOffset: Offset,
) {
    val dstSize = IntSize(width.roundToInt().coerceAtLeast(1), height.roundToInt().coerceAtLeast(1))
    val left = x.roundToInt()
    val top = (cy - height / 2f).roundToInt()
    val sx = shadowOffset.x.roundToInt()
    val sy = shadowOffset.y.roundToInt()

    drawImage(
        image = bitmap,
        dstOffset = IntOffset(left + sx, top + sy),
        dstSize = dstSize,
        colorFilter = shadowFilter,
        filterQuality = FilterQuality.Medium,
    )
    drawImage(
        image = bitmap,
        dstOffset = IntOffset(left, top),
        dstSize = dstSize,
        colorFilter = colorFilter,
        filterQuality = FilterQuality.High,
    )
}

private fun DrawScope.drawRailBed(
    left: Float,
    right: Float,
    cy: Float,
    laneH: Float,
    sleeperColor: Color,
    railColor: Color,
) {
    val sleeperStep = (laneH * 0.24f).coerceAtLeast(12f)
    val sleeperW = (sleeperStep * 0.26f).coerceAtLeast(3f)
    val sleeperH = laneH * 0.74f
    val corner = CornerRadius(sleeperW * 0.35f, sleeperW * 0.35f)
    var sx = left + sleeperStep * 0.5f
    while (sx < right) {
        drawRoundRect(
            color = sleeperColor,
            topLeft = Offset(sx - sleeperW / 2f, cy - sleeperH / 2f),
            size = Size(sleeperW, sleeperH),
            cornerRadius = corner,
        )
        sx += sleeperStep
    }
    val gaugeHalf = laneH * 0.195f
    val railStroke = 2.dp.toPx()
    drawLine(railColor, Offset(left, cy - gaugeHalf), Offset(right, cy - gaugeHalf), strokeWidth = railStroke)
    drawLine(railColor, Offset(left, cy + gaugeHalf), Offset(right, cy + gaugeHalf), strokeWidth = railStroke)
}

private fun DrawScope.drawRoadSurface(
    left: Float,
    right: Float,
    cy: Float,
    laneH: Float,
    edgeColor: Color,
    dashColor: Color,
) {
    val shoulderOffset = laneH * 0.40f
    val edgeStroke = 1.2.dp.toPx()
    drawLine(edgeColor, Offset(left, cy - shoulderOffset), Offset(right, cy - shoulderOffset), strokeWidth = edgeStroke)
    drawLine(edgeColor, Offset(left, cy + shoulderOffset), Offset(right, cy + shoulderOffset), strokeWidth = edgeStroke)
    drawLine(
        color = dashColor,
        start = Offset(left + 6.dp.toPx(), cy),
        end = Offset(right - 6.dp.toPx(), cy),
        strokeWidth = 1.4.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12.dp.toPx(), 16.dp.toPx()), 0f),
    )
}

private fun DrawScope.drawLaneDivider(
    left: Float,
    right: Float,
    y: Float,
    dashColor: Color,
    chevronColor: Color,
) {
    drawLine(
        color = dashColor,
        start = Offset(left, y),
        end = Offset(right, y),
        strokeWidth = 1.1.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 8.dp.toPx()), 0f),
    )
    val chevW = 4.5.dp.toPx()
    val chevH = 3.2.dp.toPx()
    val chevGapY = 5.5.dp.toPx()
    val chevStroke = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    val span = right - left
    for (f in floatArrayOf(0.24f, 0.50f, 0.76f)) {
        val cx = left + span * f
        val topX = cx - 7.dp.toPx()
        val topArrow = Path().apply {
            moveTo(topX + chevW, y - chevGapY - chevH)
            lineTo(topX, y - chevGapY)
            lineTo(topX + chevW, y - chevGapY + chevH)
        }
        drawPath(topArrow, color = chevronColor, style = chevStroke)

        val botX = cx + 7.dp.toPx()
        val botArrow = Path().apply {
            moveTo(botX - chevW, y + chevGapY - chevH)
            lineTo(botX, y + chevGapY)
            lineTo(botX - chevW, y + chevGapY + chevH)
        }
        drawPath(botArrow, color = chevronColor, style = chevStroke)
    }
}

/** Два расходящихся тёплых луча фар впереди грузовика в тёмном режиме. */
private fun DrawScope.drawTruckHeadlights(
    frontX: Float,
    rearX: Float,
    cy: Float,
    truckH: Float,
    beamColor: Color,
    bulbColor: Color,
    tailColor: Color,
) {
    val beamLen = truckH * 2.65f
    val lampOffsetY = truckH * 0.24f
    val nearHalfW = truckH * 0.08f
    val farHalfW = truckH * 0.34f
    val beamBrush = Brush.horizontalGradient(
        colors = listOf(
            beamColor.copy(alpha = 0.44f),
            beamColor.copy(alpha = 0.18f),
            Color.Transparent,
        ),
        startX = frontX,
        endX = frontX + beamLen,
    )
    for (dir in floatArrayOf(-1f, 1f)) {
        val ly = cy + dir * lampOffsetY
        val cone = Path().apply {
            moveTo(frontX, ly - nearHalfW)
            lineTo(frontX + beamLen, ly - farHalfW + dir * truckH * 0.06f)
            lineTo(frontX + beamLen, ly + farHalfW + dir * truckH * 0.06f)
            lineTo(frontX, ly + nearHalfW)
            close()
        }
        drawPath(path = cone, brush = beamBrush)
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(bulbColor.copy(alpha = 0.28f), Color.Transparent),
            center = Offset(frontX + truckH * 0.18f, cy),
            radius = truckH * 0.75f,
        ),
        radius = truckH * 0.75f,
        center = Offset(frontX + truckH * 0.18f, cy),
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(tailColor.copy(alpha = 0.20f), Color.Transparent),
            center = Offset(rearX - truckH * 0.06f, cy),
            radius = truckH * 0.45f,
        ),
        radius = truckH * 0.45f,
        center = Offset(rearX - truckH * 0.06f, cy),
    )
}

/** Яркие точки передних фар и красные задние габариты поверх спрайта в тёмном режиме. */
private fun DrawScope.drawTruckBulbs(
    frontX: Float,
    rearX: Float,
    cy: Float,
    truckH: Float,
    bulbColor: Color,
    tailColor: Color,
) {
    val lampOffsetY = truckH * 0.24f
    val frontR = (truckH * 0.075f).coerceAtLeast(1.8.dp.toPx())
    val rearR = (truckH * 0.052f).coerceAtLeast(1.2.dp.toPx())
    for (dir in floatArrayOf(-1f, 1f)) {
        drawCircle(
            color = bulbColor.copy(alpha = 0.95f),
            radius = frontR,
            center = Offset(frontX, cy + dir * lampOffsetY),
        )
        drawCircle(
            color = tailColor.copy(alpha = 0.85f),
            radius = rearR,
            center = Offset(rearX, cy + dir * truckH * 0.26f),
        )
    }
}

private const val RAIL_CYCLE_SECONDS = 11.5f
private const val ROAD_CYCLE_SECONDS = 22.0f
private const val BOOST_FACTOR = 1.75f
private const val BOOST_DURATION_MS = 1_800L
