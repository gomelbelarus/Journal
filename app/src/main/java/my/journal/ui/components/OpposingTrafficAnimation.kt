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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.isActive
import kotlin.math.min

private data class TrafficPalette(
    val isDark: Boolean,
    val laneBg: Color,
    val laneBorder: Color,
    val sleeper: Color,
    val rail: Color,
    val roadMark: Color,
    val roadEdge: Color,
    val dividerDash: Color,
    val chevron: Color,
    val shadow: Color,
    val ink: Color,
    val inkStrong: Color,
    val inkMid: Color,
    val inkSoft: Color,
    val interior: Color,
    val interiorSub: Color,
    val tarpHi: Color,
    val tarpLo: Color,
    val glass: Color,
    val glassHi: Color,
    val wheel: Color,
    val wheelEdge: Color,
    val beam: Color,
    val lamp: Color,
)

/**
 * Монохромная минималистичная анимация для верхней части главного экрана
 * (вид сверху, встречные полосы, палитра Material You):
 * - сверху по ж/д пути медленно движется состав с полувагонами 12-132 влево (←);
 * - снизу по дороге неторопливо движутся фура и 3-осный самосвал вправо (→).
 * По нажатию с лёгкой вибрацией ненадолго ускоряется.
 */
@Composable
fun OpposingTrafficAnimation(
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f

    // Чисто монохромная схема на основе onSurface / surfaceContainer (адаптируется к теме и Material You)
    val palette = remember(scheme, isDark) {
        val onS = scheme.onSurface
        val surf = scheme.surfaceContainerLowest
        if (isDark) {
            val ink = lerp(onS, Color.White, 0.08f)
            TrafficPalette(
                isDark = true,
                laneBg = onS.copy(alpha = 0.055f),
                laneBorder = onS.copy(alpha = 0.07f),
                sleeper = onS.copy(alpha = 0.14f),
                rail = onS.copy(alpha = 0.34f),
                roadMark = onS.copy(alpha = 0.22f),
                roadEdge = onS.copy(alpha = 0.16f),
                dividerDash = onS.copy(alpha = 0.24f),
                chevron = onS.copy(alpha = 0.44f),
                shadow = Color.Black.copy(alpha = 0.44f),
                ink = ink,
                inkStrong = Color.White.copy(alpha = 0.94f),
                inkMid = lerp(surf, onS, 0.64f),
                inkSoft = lerp(surf, onS, 0.42f),
                interior = lerp(surf, onS, 0.09f),
                interiorSub = lerp(surf, onS, 0.15f),
                tarpHi = lerp(onS, Color.White, 0.18f),
                tarpLo = lerp(surf, onS, 0.80f),
                glass = lerp(surf, Color.Black, 0.35f),
                glassHi = Color.White.copy(alpha = 0.20f),
                wheel = lerp(surf, Color.Black, 0.52f),
                wheelEdge = lerp(surf, onS, 0.28f),
                beam = onS.copy(alpha = 0.11f),
                lamp = Color.White.copy(alpha = 0.90f),
            )
        } else {
            val ink = lerp(onS, Color.Black, 0.05f)
            TrafficPalette(
                isDark = false,
                laneBg = onS.copy(alpha = 0.052f),
                laneBorder = onS.copy(alpha = 0.065f),
                sleeper = onS.copy(alpha = 0.14f),
                rail = onS.copy(alpha = 0.34f),
                roadMark = onS.copy(alpha = 0.22f),
                roadEdge = onS.copy(alpha = 0.16f),
                dividerDash = onS.copy(alpha = 0.22f),
                chevron = onS.copy(alpha = 0.42f),
                shadow = onS.copy(alpha = 0.18f),
                ink = ink,
                inkStrong = Color.Black.copy(alpha = 0.90f),
                inkMid = lerp(surf, onS, 0.68f),
                inkSoft = lerp(surf, onS, 0.44f),
                interior = lerp(surf, onS, 0.10f),
                interiorSub = lerp(surf, onS, 0.18f),
                tarpHi = lerp(surf, onS, 0.72f),
                tarpLo = lerp(surf, onS, 0.86f),
                glass = lerp(surf, onS, 0.06f),
                glassHi = Color.White.copy(alpha = 0.55f),
                wheel = lerp(onS, Color.Black, 0.35f),
                wheelEdge = lerp(surf, onS, 0.72f),
                beam = onS.copy(alpha = 0.065f),
                lamp = Color.White.copy(alpha = 0.85f),
            )
        }
    }

    val haptic = LocalHapticFeedback.current
    var railPhase by remember { mutableFloatStateOf(0.24f) }
    var roadPhase by remember { mutableFloatStateOf(0.12f) }
    var boostUntilMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(enabled) {
        if (!enabled) {
            railPhase = 0.24f
            roadPhase = 0.12f
            return@LaunchedEffect
        }
        var lastNs = 0L
        while (isActive) {
            withFrameNanos { nowNs ->
                if (lastNs != 0L) {
                    val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    val speedMul = if (SystemClock.uptimeMillis() < boostUntilMs) 1.75f else 1.0f
                    // Спокойное реалистичное движение: поезд в ~2.1× и грузовики в ~2.6× медленнее прежнего (по фактической скорости в px/s)
                    railPhase = (railPhase + dt * (speedMul / 11.5f)) % 1f
                    roadPhase = (roadPhase + dt * (speedMul / 22.0f)) % 1f
                }
                lastNs = nowNs
            }
        }
    }

    val interactionSource = remember { MutableInteractionSource() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                boostUntilMs = SystemClock.uptimeMillis() + 1_800L
            },
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val dividerGap = (h * 0.16f).coerceIn(22f, 44f)
        val laneH = min((h - dividerGap) / 2f, w * 0.24f)
        val totalH = laneH * 2f + dividerGap
        val startY = (h - totalH) / 2f
        val railCy = startY + laneH / 2f
        val dividerY = startY + laneH + dividerGap / 2f
        val roadCy = startY + laneH + dividerGap + laneH / 2f
        val laneRadius = (laneH * 0.13f).coerceIn(6f, 14f)

        // --- ВЕРХНЯЯ ПОЛОСА: Ж/Д ПУТЬ С ПОЛУВАГОНАМИ 12-132 (←) ---
        val bedTop = railCy - laneH / 2f
        drawRoundRect(
            color = palette.laneBg,
            topLeft = Offset(0f, bedTop),
            size = Size(w, laneH),
            cornerRadius = CornerRadius(laneRadius, laneRadius),
        )
        drawRoundRect(
            color = palette.laneBorder,
            topLeft = Offset(0f, bedTop),
            size = Size(w, laneH),
            cornerRadius = CornerRadius(laneRadius, laneRadius),
            style = Stroke(width = 1f),
        )

        // Железобетонные шпалы
        val sleeperPitch = laneH * 0.22f
        val sleeperW = (laneH * 0.056f).coerceAtLeast(2.2f)
        val sleeperH = laneH * 0.74f
        var sx = sleeperPitch * 0.5f
        while (sx < w) {
            drawRoundRect(
                color = palette.sleeper,
                topLeft = Offset(sx - sleeperW / 2f, railCy - sleeperH / 2f),
                size = Size(sleeperW, sleeperH),
                cornerRadius = CornerRadius(1.4f, 1.4f),
            )
            sx += sleeperPitch
        }

        // Стальные рельсы (колея 1520 мм пропорционально ширине вагона)
        val gauge = laneH * 0.39f
        val railStroke = (laneH * 0.030f).coerceAtLeast(1.6f)
        drawLine(palette.rail, Offset(0f, railCy - gauge / 2f), Offset(w, railCy - gauge / 2f), railStroke)
        drawLine(palette.rail, Offset(0f, railCy + gauge / 2f), Offset(w, railCy + gauge / 2f), railStroke)

        // Сцепленные полувагоны (справа налево ←)
        val railClip = Path().apply {
            addRoundRect(RoundRect(Rect(0f, bedTop, w, bedTop + laneH), CornerRadius(laneRadius, laneRadius)))
        }
        clipPath(railClip) {
            val carW = laneH * 0.61f
            val carL = carW * 4.94f
            val couplerGap = carW * 0.73f
            val railPitch = carL + couplerGap
            var cx = -railPitch - railPhase * railPitch
            while (cx < w + railPitch) {
                drawGondolaCar(
                    x = cx,
                    cy = railCy,
                    len = carL,
                    width = carW,
                    couplerHalfGap = couplerGap / 2f,
                    c = palette,
                )
                cx += railPitch
            }
        }

        // --- РАЗДЕЛИТЕЛЬНАЯ ЛИНИЯ И СИММЕТРИЧНЫЕ НАПРАВЛЕНИЯ ---
        val dashLen = (laneH * 0.12f).coerceIn(7f, 14f)
        val dashGap = (laneH * 0.12f).coerceIn(7f, 14f)
        drawLine(
            color = palette.dividerDash,
            start = Offset(laneRadius, dividerY),
            end = Offset(w - laneRadius, dividerY),
            strokeWidth = (laneH * 0.015f).coerceIn(1.1f, 1.8f),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashLen, dashGap)),
        )
        val chevSize = (dividerGap * 0.16f).coerceIn(4f, 8f)
        val chevStroke = (dividerGap * 0.055f).coerceIn(1.3f, 2.2f)
        val chevOffsetX = laneH * 0.15f
        floatArrayOf(0.25f, 0.50f, 0.75f).forEach { f ->
            val ax = w * f
            drawDirectionChevron(ax - chevOffsetX, dividerY - dividerGap * 0.27f, chevSize, -1f, palette.chevron, chevStroke)
            drawDirectionChevron(ax + chevOffsetX, dividerY + dividerGap * 0.27f, chevSize, 1f, palette.chevron, chevStroke)
        }

        // --- НИЖНЯЯ ПОЛОСА: ДОРОГА С ФУРОЙ И САМОСВАЛОМ (→) ---
        val roadTop = roadCy - laneH / 2f
        drawRoundRect(
            color = palette.laneBg,
            topLeft = Offset(0f, roadTop),
            size = Size(w, laneH),
            cornerRadius = CornerRadius(laneRadius, laneRadius),
        )
        drawRoundRect(
            color = palette.laneBorder,
            topLeft = Offset(0f, roadTop),
            size = Size(w, laneH),
            cornerRadius = CornerRadius(laneRadius, laneRadius),
            style = Stroke(width = 1f),
        )

        val shoulderOff = laneH * 0.40f
        val shoulderStroke = (laneH * 0.016f).coerceAtLeast(1.2f)
        drawLine(palette.roadEdge, Offset(0f, roadCy - shoulderOff), Offset(w, roadCy - shoulderOff), shoulderStroke)
        drawLine(palette.roadEdge, Offset(0f, roadCy + shoulderOff), Offset(w, roadCy + shoulderOff), shoulderStroke)
        drawLine(
            color = palette.roadMark,
            start = Offset(0f, roadCy),
            end = Offset(w, roadCy),
            strokeWidth = (laneH * 0.016f).coerceIn(1.2f, 1.8f),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(laneH * 0.18f, laneH * 0.24f)),
        )

        // Грузовые машины (слева направо →)
        val roadClip = Path().apply {
            addRoundRect(RoundRect(Rect(0f, roadTop, w, roadTop + laneH), CornerRadius(laneRadius, laneRadius)))
        }
        clipPath(roadClip) {
            val truckW = laneH * 0.59f
            val semiL = truckW * 5.25f
            val gap1 = truckW * 2.15f
            val dumpL = truckW * 3.22f
            val gap2 = truckW * 2.25f
            val roadPitch = semiL + gap1 + dumpL + gap2
            var rx = -roadPitch + roadPhase * roadPitch
            while (rx < w + roadPitch) {
                drawSemiTruck(rx, roadCy, semiL, truckW, palette)
                drawDumpTruck(rx + semiL + gap1, roadCy, dumpL, truckW, palette)
                rx += roadPitch
            }
        }
    }
}

private fun DrawScope.drawGondolaCar(
    x: Float,
    cy: Float,
    len: Float,
    width: Float,
    couplerHalfGap: Float,
    c: TrafficPalette,
) {
    val top = cy - width / 2f
    val r = width * 0.048f
    val wallT = width * 0.105f
    val endWallT = len * 0.028f
    val shankLen = couplerHalfGap * 0.76f

    // Тень под вагоном
    drawRoundRect(
        color = c.shadow,
        topLeft = Offset(x + width * 0.03f, top + width * 0.085f),
        size = Size(len, width),
        cornerRadius = CornerRadius(r, r),
    )

    // Автосцепки СА-3 (узкий стержень и плотная сплошная головка без пустоты)
    val shankH = width * 0.10f
    drawRoundRect(
        color = c.inkMid,
        topLeft = Offset(x - shankLen, cy - shankH / 2f),
        size = Size(shankLen + 2f, shankH),
        cornerRadius = CornerRadius(1f, 1f),
    )
    drawRoundRect(
        color = c.inkMid,
        topLeft = Offset(x + len - 2f, cy - shankH / 2f),
        size = Size(shankLen + 2f, shankH),
        cornerRadius = CornerRadius(1f, 1f),
    )

    val headW = couplerHalfGap * 0.38f
    val headH = width * 0.22f
    val leftHeadX = x - couplerHalfGap + couplerHalfGap * 0.02f
    val rightHeadX = x + len + couplerHalfGap - couplerHalfGap * 0.02f - headW
    val leftHead = Path().apply {
        moveTo(leftHeadX + headW, cy - headH * 0.36f)
        lineTo(leftHeadX + headW * 0.33f, cy - headH * 0.50f)
        lineTo(leftHeadX, cy - headH * 0.33f)
        lineTo(leftHeadX + headW * 0.13f, cy)
        lineTo(leftHeadX, cy + headH * 0.33f)
        lineTo(leftHeadX + headW * 0.33f, cy + headH * 0.50f)
        lineTo(leftHeadX + headW, cy + headH * 0.36f)
        close()
    }
    val rightHead = Path().apply {
        moveTo(rightHeadX, cy - headH * 0.36f)
        lineTo(rightHeadX + headW * 0.67f, cy - headH * 0.50f)
        lineTo(rightHeadX + headW, cy - headH * 0.33f)
        lineTo(rightHeadX + headW * 0.87f, cy)
        lineTo(rightHeadX + headW, cy + headH * 0.33f)
        lineTo(rightHeadX + headW * 0.67f, cy + headH * 0.50f)
        lineTo(rightHeadX, cy + headH * 0.36f)
        close()
    }
    drawPath(leftHead, color = c.ink)
    drawPath(rightHead, color = c.ink)
    // Тонкая линия стыка между головками сцепок
    drawLine(
        color = c.interior.copy(alpha = 0.85f),
        start = Offset(x - couplerHalfGap, cy - headH * 0.45f),
        end = Offset(x - couplerHalfGap, cy + headH * 0.45f),
        strokeWidth = (width * 0.022f).coerceAtLeast(1f),
    )

    // Колесо ручного тормоза слева
    val brakeLen = width * 0.07f
    drawLine(
        color = c.inkMid,
        start = Offset(x - brakeLen, cy - width * 0.24f),
        end = Offset(x, cy - width * 0.24f),
        strokeWidth = (width * 0.024f).coerceAtLeast(1.1f),
    )
    drawRoundRect(
        color = c.inkStrong,
        topLeft = Offset(x - brakeLen - width * 0.03f, cy - width * 0.34f),
        size = Size(width * 0.042f, width * 0.20f),
        cornerRadius = CornerRadius(1f, 1f),
    )

    // Угловые подножки
    val stepW = len * 0.034f
    val stepH = width * 0.052f
    drawRoundRect(c.inkMid, Offset(x + len - stepW - len * 0.01f, top + width), Size(stepW, stepH), CornerRadius(1f, 1f))
    drawRoundRect(c.inkMid, Offset(x + len * 0.01f, top - stepH), Size(stepW, stepH), CornerRadius(1f, 1f))

    // 11 частых наружных вертикальных рёбер жёсткости
    val ribCount = 11
    val ribW = len * 0.017f
    val ribOut = width * 0.088f
    for (i in 0 until ribCount) {
        val frac = i / (ribCount - 1f)
        val rx = x + len * (0.045f + frac * 0.91f) - ribW / 2f
        drawRoundRect(
            color = c.inkMid,
            topLeft = Offset(rx, top - ribOut),
            size = Size(ribW, width + ribOut * 2f),
            cornerRadius = CornerRadius(1.2f, 1.2f),
        )
    }

    // Наружная верхняя обвязка бортов
    drawRoundRect(
        color = c.ink,
        topLeft = Offset(x, top),
        size = Size(len, width),
        cornerRadius = CornerRadius(r, r),
    )

    // Угловые косынки
    val gs = width * 0.09f
    val gussetColor = c.inkStrong.copy(alpha = 0.35f)
    drawRoundRect(gussetColor, Offset(x, top), Size(gs, gs), CornerRadius(1f, 1f))
    drawRoundRect(gussetColor, Offset(x + len - gs, top), Size(gs, gs), CornerRadius(1f, 1f))
    drawRoundRect(gussetColor, Offset(x, top + width - gs), Size(gs, gs), CornerRadius(1f, 1f))
    drawRoundRect(gussetColor, Offset(x + len - gs, top + width - gs), Size(gs, gs), CornerRadius(1f, 1f))

    // Утопленный открытый кузов
    val ix = x + endWallT
    val iy = top + wallT
    val iw = len - endWallT * 2f
    val ih = width - wallT * 2f
    drawRoundRect(
        color = c.interior,
        topLeft = Offset(ix, iy),
        size = Size(iw, ih),
        cornerRadius = CornerRadius(r * 0.45f, r * 0.45f),
    )

    // Внутренняя тень от верхнего и левого бортов
    val innerShadow = Path().apply {
        moveTo(ix + 1f, iy + ih - 1f)
        lineTo(ix + 1f, iy + 1f)
        lineTo(ix + iw - 1f, iy + 1f)
    }
    drawPath(
        path = innerShadow,
        color = c.shadow.copy(alpha = 0.70f),
        style = Stroke(width = (wallT * 0.34f).coerceAtLeast(1.2f)),
    )

    // Продольная хребтовая балка
    val sillHalfH = ih * 0.085f
    drawRect(
        color = c.interiorSub,
        topLeft = Offset(ix, cy - sillHalfH),
        size = Size(iw, sillHalfH * 2f),
    )
    val sillStroke = (width * 0.014f).coerceAtLeast(0.8f)
    drawLine(c.inkSoft.copy(alpha = 0.55f), Offset(ix, cy - sillHalfH), Offset(ix + iw, cy - sillHalfH), sillStroke)
    drawLine(c.inkSoft.copy(alpha = 0.55f), Offset(ix, cy + sillHalfH), Offset(ix + iw, cy + sillHalfH), sillStroke)

    // 7 поперечных балок и крышек разгрузочных люков
    val bays = 7
    val bayW = iw / bays
    val beamStroke = (width * 0.020f).coerceAtLeast(1f)
    for (i in 1 until bays) {
        val bx = ix + i * bayW
        drawLine(c.inkSoft.copy(alpha = 0.72f), Offset(bx, iy), Offset(bx, iy + ih), beamStroke)
    }
    val padX = bayW * 0.14f
    val padY = ih * 0.10f
    val hatchH = ih * 0.5f - sillHalfH - padY * 1.3f
    val hatchW = bayW - padX * 2f
    val hatchFill = c.inkSoft.copy(alpha = 0.17f)
    val hatchStroke = c.inkSoft.copy(alpha = 0.35f)
    val hatchLineW = (width * 0.012f).coerceAtLeast(0.7f)
    for (i in 0 until bays) {
        val hx = ix + i * bayW + padX
        drawRoundRect(hatchFill, Offset(hx, iy + padY * 0.85f), Size(hatchW, hatchH), CornerRadius(1f, 1f))
        drawRoundRect(hatchStroke, Offset(hx, iy + padY * 0.85f), Size(hatchW, hatchH), CornerRadius(1f, 1f), style = Stroke(hatchLineW))
        drawRoundRect(hatchFill, Offset(hx, cy + sillHalfH + padY * 0.45f), Size(hatchW, hatchH), CornerRadius(1f, 1f))
        drawRoundRect(hatchStroke, Offset(hx, cy + sillHalfH + padY * 0.45f), Size(hatchW, hatchH), CornerRadius(1f, 1f), style = Stroke(hatchLineW))
    }
}

private fun DrawScope.drawSemiTruck(
    x: Float,
    cy: Float,
    totalLen: Float,
    w: Float,
    c: TrafficPalette,
) {
    val trailerL = totalLen * 0.70f
    val gapL = totalLen * 0.075f
    val cabL = totalLen - trailerL - gapL
    val cabX = x + trailerL + gapL
    val top = cy - w / 2f
    val r = w * 0.047f

    // Рама тягача, мостик и баки вплотную к лонжеронам
    val frameX = x + trailerL - 3f
    val frameW = gapL + 8f
    drawRect(c.inkMid, Offset(frameX, cy - w * 0.22f), Size(frameW, w * 0.09f))
    drawRect(c.inkMid, Offset(frameX, cy + w * 0.13f), Size(frameW, w * 0.09f))
    drawRoundRect(
        color = c.interiorSub,
        topLeft = Offset(frameX + frameW * 0.12f, cy - w * 0.115f),
        size = Size(frameW * 0.70f, w * 0.23f),
        cornerRadius = CornerRadius(1f, 1f),
    )
    drawRoundRect(
        color = c.inkSoft,
        topLeft = Offset(frameX + frameW * 0.12f, cy - w * 0.115f),
        size = Size(frameW * 0.70f, w * 0.23f),
        cornerRadius = CornerRadius(1f, 1f),
        style = Stroke(width = (w * 0.011f).coerceAtLeast(0.7f)),
    )
    drawRoundRect(c.inkMid, Offset(frameX + frameW * 0.12f, cy - w * 0.36f), Size(frameW * 0.48f, w * 0.145f), CornerRadius(2.5f, 2.5f))
    drawRoundRect(c.inkMid, Offset(frameX + frameW * 0.12f, cy + w * 0.215f), Size(frameW * 0.48f, w * 0.145f), CornerRadius(2.5f, 2.5f))

    // Трёхосный блок колёс полуприцепа и ведущая ось тягача
    drawSideWheels(x, top, w, trailerL, floatArrayOf(0.15f, 0.26f, 0.37f), trailerL * 0.082f, w * 0.068f, c)
    drawSideWheels(frameX, top + 1f, w - 2f, frameW, floatArrayOf(0.38f), trailerL * 0.082f, w * 0.068f, c)

    // Тень под полуприцепом
    drawRoundRect(
        color = c.shadow,
        topLeft = Offset(x + w * 0.03f, top + w * 0.085f),
        size = Size(trailerL, w),
        cornerRadius = CornerRadius(r, r),
    )

    // Задний бампер и аккуратные фонари
    val bpW = (w * 0.055f).coerceAtLeast(2.2f)
    drawRoundRect(c.inkMid, Offset(x - bpW, top + w * 0.047f), Size(bpW, w * 0.906f), CornerRadius(1f, 1f))
    drawRoundRect(c.inkSoft, Offset(x - bpW * 1.18f, top + w * 0.12f), Size(bpW * 0.6f, w * 0.15f), CornerRadius(0.8f, 0.8f))
    drawRoundRect(c.inkSoft, Offset(x - bpW * 1.18f, top + w * 0.73f), Size(bpW * 0.6f, w * 0.15f), CornerRadius(0.8f, 0.8f))

    // Тентованный полуприцеп с мягким объёмом крыши
    val tarpBrush = Brush.verticalGradient(
        0.0f to c.tarpLo,
        0.46f to c.tarpHi,
        0.54f to c.tarpHi,
        1.0f to c.tarpLo,
        startY = top,
        endY = top + w,
    )
    drawRoundRect(tarpBrush, Offset(x, top), Size(trailerL, w), CornerRadius(r, r))
    drawRoundRect(c.inkStrong.copy(alpha = 0.35f), Offset(x, top), Size(trailerL, w), CornerRadius(r, r), style = Stroke((w * 0.014f).coerceAtLeast(0.8f)))

    // Едва заметный продольный конёк и поперечные дуги тента
    val ribStroke = (w * 0.014f).coerceAtLeast(0.8f)
    drawLine(c.inkSoft.copy(alpha = 0.35f), Offset(x + w * 0.08f, cy), Offset(x + trailerL - w * 0.08f, cy), ribStroke)
    val ribs = 10
    for (i in 1 until ribs) {
        val rx = x + (trailerL / ribs) * i
        drawLine(c.inkSoft.copy(alpha = 0.38f), Offset(rx, top + w * 0.047f), Offset(rx, top + w * 0.953f), ribStroke)
    }

    // Угловые фитинги
    val b = w * 0.078f
    val bracketColor = c.inkMid.copy(alpha = 0.60f)
    drawRoundRect(bracketColor, Offset(x, top), Size(b, b), CornerRadius(0.8f, 0.8f))
    drawRoundRect(bracketColor, Offset(x + trailerL - b, top), Size(b, b), CornerRadius(0.8f, 0.8f))
    drawRoundRect(bracketColor, Offset(x, top + w - b), Size(b, b), CornerRadius(0.8f, 0.8f))
    drawRoundRect(bracketColor, Offset(x + trailerL - b, top + w - b), Size(b, b), CornerRadius(0.8f, 0.8f))

    // Кабина тягача (→)
    drawCabOver(cabX, cy, cabL, w * 0.92f, isSemi = true, c = c)
}

private fun DrawScope.drawDumpTruck(
    x: Float,
    cy: Float,
    totalLen: Float,
    w: Float,
    c: TrafficPalette,
) {
    val bedL = totalLen * 0.625f
    val gapL = totalLen * 0.062f
    val cabL = totalLen - bedL - gapL
    val cabX = x + bedL + gapL
    val bedW = w * 0.98f
    val top = cy - bedW / 2f
    val wall = bedW * 0.115f
    val r = bedW * 0.04f

    // Спаренные задние оси
    drawSideWheels(x, top, bedW, bedL, floatArrayOf(0.22f, 0.49f), bedL * 0.19f, bedW * 0.085f, c)

    // Короткая рама и вертикальный выхлоп
    val frameX = x + bedL - 3f
    val frameW = gapL + 8f
    drawRect(c.inkMid, Offset(frameX, cy - w * 0.18f), Size(frameW, w * 0.08f))
    drawRect(c.inkMid, Offset(frameX, cy + w * 0.10f), Size(frameW, w * 0.08f))
    drawCircle(
        color = c.ink,
        radius = bedW * 0.054f,
        center = Offset(frameX + frameW * 0.45f, top + bedW * 0.78f),
    )
    drawCircle(
        color = c.inkSoft,
        radius = bedW * 0.054f,
        center = Offset(frameX + frameW * 0.45f, top + bedW * 0.78f),
        style = Stroke(width = (bedW * 0.016f).coerceAtLeast(0.8f)),
    )

    // Тень под кузовом
    drawRoundRect(
        color = c.shadow,
        topLeft = Offset(x + bedW * 0.03f, top + bedW * 0.085f),
        size = Size(bedL, bedW),
        cornerRadius = CornerRadius(r, r),
    )

    // Наружные вертикальные рёбра бортов самосвала
    val sideRibW = bedL * 0.028f
    val sideRibOut = bedW * 0.042f
    for (i in 0 until 4) {
        val rx = x + bedL * (0.14f + i * 0.22f)
        drawRoundRect(
            color = c.inkMid,
            topLeft = Offset(rx, top - sideRibOut),
            size = Size(sideRibW, bedW + sideRibOut * 2f),
            cornerRadius = CornerRadius(1f, 1f),
        )
    }

    // Стальные борта кузова
    drawRoundRect(c.ink, Offset(x, top), Size(bedL, bedW), CornerRadius(r, r))

    // Утопленное стальное дно кузова
    val ix = x + wall * 0.72f
    val iy = top + wall
    val iw = bedL - wall * 1.95f
    val ih = bedW - wall * 2f
    drawRoundRect(c.interior, Offset(ix, iy), Size(iw, ih), CornerRadius(r * 0.6f, r * 0.6f))
    val innerShadow = Path().apply {
        moveTo(ix + 1f, iy + ih - 1f)
        lineTo(ix + 1f, iy + 1f)
        lineTo(ix + iw - 1f, iy + 1f)
    }
    drawPath(innerShadow, color = c.shadow.copy(alpha = 0.65f), style = Stroke((wall * 0.28f).coerceAtLeast(1.1f)))

    // Продольные рёбра пола кузова
    val floorRibStroke = (bedW * 0.021f).coerceAtLeast(1f)
    for (i in 1..4) {
        val ry = iy + (ih / 5f) * i
        drawLine(c.inkSoft.copy(alpha = 0.36f), Offset(ix + 2f, ry), Offset(ix + iw - 2f, ry), floorRibStroke)
    }

    // Защитный козырёк над передним бортом
    drawRoundRect(
        color = c.ink,
        topLeft = Offset(x + bedL - wall * 1.25f, top + 1f),
        size = Size(wall * 1.55f, bedW - 2f),
        cornerRadius = CornerRadius(1.5f, 1.5f),
    )
    drawLine(
        color = c.inkStrong.copy(alpha = 0.30f),
        start = Offset(x + bedL - wall * 1.2f, top + 3f),
        end = Offset(x + bedL - wall * 1.2f, top + bedW - 3f),
        strokeWidth = (bedW * 0.016f).coerceAtLeast(0.8f),
    )

    // Задний откидной борт
    drawRoundRect(c.inkMid, Offset(x - bedL * 0.02f, top + bedW * 0.047f), Size(bedL * 0.028f, bedW * 0.906f), CornerRadius(1f, 1f))

    // Кабина самосвала (→)
    drawCabOver(cabX, cy, cabL, w * 0.90f, isSemi = false, c = c)
}

private fun DrawScope.drawSideWheels(
    x: Float,
    top: Float,
    bodyW: Float,
    len: Float,
    fractions: FloatArray,
    wheelL: Float,
    wheelT: Float,
    c: TrafficPalette,
) {
    val edgeStroke = (wheelT * 0.14f).coerceAtLeast(0.6f)
    fractions.forEach { f ->
        val wx = x + len * f - wheelL / 2f
        val topY = top - wheelT * 0.72f
        val botY = top + bodyW - wheelT * 0.28f
        drawRoundRect(c.wheel, Offset(wx, topY), Size(wheelL, wheelT), CornerRadius(1.5f, 1.5f))
        drawRoundRect(c.wheelEdge, Offset(wx, topY), Size(wheelL, wheelT), CornerRadius(1.5f, 1.5f), style = Stroke(edgeStroke))
        drawRoundRect(c.wheel, Offset(wx, botY), Size(wheelL, wheelT), CornerRadius(1.5f, 1.5f))
        drawRoundRect(c.wheelEdge, Offset(wx, botY), Size(wheelL, wheelT), CornerRadius(1.5f, 1.5f), style = Stroke(edgeStroke))
    }
}

private fun DrawScope.drawCabOver(
    cabX: Float,
    cy: Float,
    cabL: Float,
    cabW: Float,
    isSemi: Boolean,
    c: TrafficPalette,
) {
    val top = cy - cabW / 2f
    val rB = cabW * 0.10f
    val rF = cabW * 0.22f

    // Едва заметный монохромный ореол света фар (минимализм, без жёлтых треугольников)
    val beamLen = cabL * 0.85f
    val beamBrush = Brush.horizontalGradient(
        colors = listOf(c.beam, c.beam.copy(alpha = 0f)),
        startX = cabX + cabL,
        endX = cabX + cabL + beamLen,
    )
    val topBeam = Path().apply {
        moveTo(cabX + cabL - 1f, top + cabW * 0.14f)
        lineTo(cabX + cabL + beamLen, top - cabW * 0.08f)
        lineTo(cabX + cabL + beamLen, top + cabW * 0.36f)
        lineTo(cabX + cabL - 1f, top + cabW * 0.26f)
        close()
    }
    val botBeam = Path().apply {
        moveTo(cabX + cabL - 1f, top + cabW * 0.74f)
        lineTo(cabX + cabL + beamLen, top + cabW * 0.64f)
        lineTo(cabX + cabL + beamLen, top + cabW * 1.08f)
        lineTo(cabX + cabL - 1f, top + cabW * 0.86f)
        close()
    }
    drawPath(topBeam, brush = beamBrush)
    drawPath(botBeam, brush = beamBrush)

    // Передние управляемые колёса
    drawSideWheels(cabX, top + 1f, cabW - 2f, cabL, floatArrayOf(0.56f), cabL * 0.29f, cabW * 0.08f, c)

    // Тень кабины
    drawRoundRect(
        color = c.shadow,
        topLeft = Offset(cabX + cabW * 0.03f, top + cabW * 0.09f),
        size = Size(cabL, cabW),
        cornerRadius = CornerRadius(rF * 0.72f, rF * 0.72f),
    )

    // Аэродинамические боковые зеркала на тонких кронштейнах
    val mx = cabX + cabL * 0.78f
    val ms = cabW * 0.175f
    val armBack = cabL * 0.055f
    val armStroke = (cabW * 0.034f).coerceAtLeast(1.4f)
    drawLine(c.inkMid, Offset(mx, top + 1f), Offset(mx - armBack, top - ms), armStroke, StrokeCap.Round)
    drawLine(c.inkMid, Offset(mx, top + cabW - 1f), Offset(mx - armBack, top + cabW + ms), armStroke, StrokeCap.Round)
    val mirrorW = cabL * 0.09f
    val mirrorH = cabW * 0.075f
    rotate(-14f, pivot = Offset(mx - armBack, top - ms)) {
        drawRoundRect(c.ink, Offset(mx - armBack - mirrorW * 0.55f, top - ms - mirrorH * 0.65f), Size(mirrorW, mirrorH), CornerRadius(1.5f, 1.5f))
    }
    rotate(14f, pivot = Offset(mx - armBack, top + cabW + ms)) {
        drawRoundRect(c.ink, Offset(mx - armBack - mirrorW * 0.55f, top + cabW + ms - mirrorH * 0.35f), Size(mirrorW, mirrorH), CornerRadius(1.5f, 1.5f))
    }

    // Обтекаемый корпус бескапотной кабины
    val cabPath = Path().apply {
        moveTo(cabX + rB, top)
        lineTo(cabX + cabL * 0.72f, top)
        quadraticTo(cabX + cabL * 0.94f, top + cabW * 0.02f, cabX + cabL, top + rF)
        lineTo(cabX + cabL, top + cabW - rF)
        quadraticTo(cabX + cabL * 0.94f, top + cabW * 0.98f, cabX + cabL * 0.72f, top + cabW)
        lineTo(cabX + rB, top + cabW)
        quadraticTo(cabX, top + cabW, cabX, top + cabW - rB)
        lineTo(cabX, top + rB)
        quadraticTo(cabX, top, cabX + rB, top)
        close()
    }
    drawPath(cabPath, color = c.ink)
    drawPath(cabPath, color = c.inkStrong.copy(alpha = 0.35f), style = Stroke((cabW * 0.015f).coerceAtLeast(0.8f)))

    // Изогнутое панорамное лобовое стекло с мягким бликом
    val wsX = cabX + cabL * 0.68f
    val wsW = cabL * 0.21f
    val pad = cabW * 0.11f
    val windshield = Path().apply {
        moveTo(wsX, top + pad)
        quadraticTo(wsX + wsW * 0.32f, cy, wsX, top + cabW - pad)
        lineTo(wsX + wsW * 0.80f, top + cabW - pad * 1.18f)
        quadraticTo(wsX + wsW * 1.06f, cy, wsX + wsW * 0.80f, top + pad * 1.18f)
        close()
    }
    drawPath(windshield, color = c.glass)
    val sheen = Path().apply {
        moveTo(wsX + wsW * 0.24f, top + pad * 1.45f)
        quadraticTo(wsX + wsW * 0.42f, cy - cabW * 0.06f, wsX + wsW * 0.26f, cy + cabW * 0.18f)
    }
    drawPath(sheen, color = c.glassHi, style = Stroke((cabW * 0.026f).coerceAtLeast(1.1f), cap = StrokeCap.Round))

    // Щётки стеклоочистителя
    val wx = wsX + wsW * 0.82f
    val wiperStroke = (cabW * 0.018f).coerceAtLeast(0.9f)
    drawLine(c.inkMid.copy(alpha = 0.70f), Offset(wx, top + pad * 1.7f), Offset(wx - wsW * 0.28f, top + pad * 2.9f), wiperStroke, StrokeCap.Round)
    drawLine(c.inkMid.copy(alpha = 0.70f), Offset(wx, cy + cabW * 0.04f), Offset(wx - wsW * 0.28f, cy + cabW * 0.22f), wiperStroke, StrokeCap.Round)

    // Обтекатель крыши у магистрального тягача
    if (isSemi) {
        val fairingStroke = (cabW * 0.022f).coerceAtLeast(1f)
        val topFairing = Path().apply {
            moveTo(cabX + 2f, top + cabW * 0.14f)
            quadraticTo(cabX + cabL * 0.32f, top + cabW * 0.12f, cabX + cabL * 0.38f, top + cabW * 0.30f)
        }
        val botFairing = Path().apply {
            moveTo(cabX + 2f, top + cabW * 0.86f)
            quadraticTo(cabX + cabL * 0.32f, top + cabW * 0.88f, cabX + cabL * 0.38f, top + cabW * 0.70f)
        }
        drawPath(topFairing, c.inkSoft.copy(alpha = 0.55f), style = Stroke(fairingStroke))
        drawPath(botFairing, c.inkSoft.copy(alpha = 0.55f), style = Stroke(fairingStroke))
    }

    // Люк на крыше
    drawRoundRect(
        color = c.inkSoft.copy(alpha = 0.65f),
        topLeft = Offset(cabX + cabL * 0.28f, cy - cabW * 0.19f),
        size = Size(cabL * 0.26f, cabW * 0.38f),
        cornerRadius = CornerRadius(cabW * 0.06f, cabW * 0.06f),
        style = Stroke((cabW * 0.020f).coerceAtLeast(1f)),
    )

    // Тонкая решётка радиатора и минималистичные фары
    drawLine(
        color = c.inkSoft.copy(alpha = 0.45f),
        start = Offset(cabX + cabL - 1.5f, top + cabW * 0.32f),
        end = Offset(cabX + cabL - 1.5f, top + cabW * 0.68f),
        strokeWidth = (cabL * 0.024f).coerceAtLeast(1.2f),
    )
    val hlW = (cabL * 0.042f).coerceAtLeast(1.8f)
    val hlH = cabW * 0.13f
    drawRoundRect(c.lamp, Offset(cabX + cabL - hlW * 1.15f, top + cabW * 0.14f), Size(hlW, hlH), CornerRadius(1f, 1f))
    drawRoundRect(c.lamp, Offset(cabX + cabL - hlW * 1.15f, top + cabW * 0.73f), Size(hlW, hlH), CornerRadius(1f, 1f))
}

private fun DrawScope.drawDirectionChevron(
    cx: Float,
    cy: Float,
    size: Float,
    dir: Float,
    color: Color,
    strokeWidth: Float,
) {
    val path = Path().apply {
        moveTo(cx - dir * size * 0.50f, cy - size * 0.62f)
        lineTo(cx + dir * size * 0.50f, cy)
        lineTo(cx - dir * size * 0.50f, cy + size * 0.62f)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = strokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )
}
