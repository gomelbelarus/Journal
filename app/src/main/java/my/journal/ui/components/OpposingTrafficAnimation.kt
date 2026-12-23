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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.isActive
import kotlin.math.min

private data class TrafficPalette(
    val isDark: Boolean,
    val primary: Color,
    val onPrimary: Color,
    val carInterior: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val bedInterior: Color,
    val laneBg: Color,
    val outline: Color,
    val outlineVariant: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val windshield: Color,
    val headlight: Color,
    val headlightLens: Color,
    val tailLight: Color,
)

/**
 * Анимация для верхней части главного экрана (вид сверху, встречные полосы):
 * - сверху по ж/д пути движется состав с полувагонами влево (←);
 * - снизу по дороге движутся грузовые машины (фура и самосвал) вправо (→).
 * По нажатию с лёгкой вибрацией ненадолго ускоряется.
 */
@Composable
fun OpposingTrafficAnimation(
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f

    val palette = remember(scheme, isDark) {
        TrafficPalette(
            isDark = isDark,
            primary = scheme.primary,
            onPrimary = scheme.onPrimary,
            carInterior = if (isDark) {
                lerp(scheme.surfaceContainerLowest, scheme.primary, 0.22f)
            } else {
                lerp(scheme.surfaceContainerLowest, scheme.primary, 0.16f)
            },
            tertiary = scheme.tertiary,
            onTertiary = scheme.onTertiary,
            bedInterior = if (isDark) {
                lerp(scheme.surfaceContainerLowest, scheme.tertiary, 0.20f)
            } else {
                lerp(scheme.surfaceContainerLowest, scheme.tertiary, 0.15f)
            },
            laneBg = if (isDark) {
                scheme.surfaceContainerHigh.copy(alpha = 0.85f)
            } else {
                scheme.surfaceContainerHighest.copy(alpha = 0.68f)
            },
            outline = scheme.outline,
            outlineVariant = scheme.outlineVariant,
            onSurface = scheme.onSurface,
            onSurfaceVariant = scheme.onSurfaceVariant,
            windshield = if (isDark) Color(0xFF0D1A20) else Color(0xFF1E293B),
            headlight = if (isDark) Color(0xFFFFE082) else Color(0xFFF5C84C),
            headlightLens = if (isDark) Color(0xFFFFF8CC) else Color(0xFFFFF3B0),
            tailLight = if (isDark) Color(0xFFFF6B6B) else Color(0xFFC53929),
        )
    }

    val haptic = LocalHapticFeedback.current
    var railPhase by remember { mutableFloatStateOf(0.28f) }
    var roadPhase by remember { mutableFloatStateOf(0.14f) }
    var boostUntilMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(enabled) {
        if (!enabled) {
            railPhase = 0.28f
            roadPhase = 0.14f
            return@LaunchedEffect
        }
        var lastNs = 0L
        while (isActive) {
            withFrameNanos { nowNs ->
                if (lastNs != 0L) {
                    val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    val speedMul = if (SystemClock.uptimeMillis() < boostUntilMs) 2.0f else 1.0f
                    railPhase = (railPhase + dt * (speedMul / 3.8f)) % 1f
                    roadPhase = (roadPhase + dt * (speedMul / 6.2f)) % 1f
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
                boostUntilMs = SystemClock.uptimeMillis() + 1_600L
            },
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val dividerGap = (h * 0.14f).coerceIn(22f, 44f)
        val laneH = min((h - dividerGap) / 2f, w * 0.25f)
        val totalH = laneH * 2f + dividerGap
        val startY = (h - totalH) / 2f
        val railCy = startY + laneH / 2f
        val dividerY = startY + laneH + dividerGap / 2f
        val roadCy = startY + laneH + dividerGap + laneH / 2f
        val laneRadius = (laneH * 0.10f).coerceIn(6f, 14f)

        // --- ВЕРХНЯЯ ПОЛОСА: Ж/Д ПУТЬ С ПОЛУВАГОНАМИ (←) ---
        val bedH = laneH * 0.84f
        val bedTop = railCy - bedH / 2f
        drawRoundRect(
            color = palette.laneBg,
            topLeft = Offset(0f, bedTop),
            size = Size(w, bedH),
            cornerRadius = CornerRadius(laneRadius, laneRadius),
        )

        // Шпалы (неподвижные)
        val sleeperPitch = laneH * 0.20f
        val sleeperW = (laneH * 0.064f).coerceAtLeast(2.5f)
        val sleeperH = laneH * 0.72f
        val sleeperColor = palette.outline.copy(alpha = if (palette.isDark) 0.36f else 0.28f)
        var sx = sleeperPitch * 0.5f
        while (sx < w) {
            drawRoundRect(
                color = sleeperColor,
                topLeft = Offset(sx - sleeperW / 2f, railCy - sleeperH / 2f),
                size = Size(sleeperW, sleeperH),
                cornerRadius = CornerRadius(1.5f, 1.5f),
            )
            sx += sleeperPitch
        }

        // Две параллельные стальные рельсы
        val gauge = laneH * 0.36f
        val railStroke = (laneH * 0.042f).coerceAtLeast(1.8f)
        val railColor = palette.outline.copy(alpha = 0.76f)
        drawLine(railColor, Offset(0f, railCy - gauge / 2f), Offset(w, railCy - gauge / 2f), railStroke)
        drawLine(railColor, Offset(0f, railCy + gauge / 2f), Offset(w, railCy + gauge / 2f), railStroke)

        // Сцепленные полувагоны, движутся справа налево (←)
        val railClip = Path().apply {
            addRoundRect(RoundRect(Rect(0f, bedTop, w, bedTop + bedH), CornerRadius(laneRadius, laneRadius)))
        }
        clipPath(railClip) {
            val carW = laneH * 0.48f
            val carL = laneH * 1.92f
            val couplerGap = laneH * 0.36f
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

        // --- РАЗДЕЛИТЕЛЬНАЯ ПОЛОСА МЕЖДУ ВСТРЕЧНЫМИ НАПРАВЛЕНИЯМИ ---
        val dashLen = (laneH * 0.14f).coerceIn(8f, 16f)
        val dashGap = (laneH * 0.11f).coerceIn(7f, 13f)
        drawLine(
            color = palette.outlineVariant.copy(alpha = 0.75f),
            start = Offset(laneRadius, dividerY),
            end = Offset(w - laneRadius, dividerY),
            strokeWidth = (laneH * 0.022f).coerceIn(1.2f, 2.2f),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashLen, dashGap)),
        )

        // Деликатные симметричные стрелки-подсказки направлений (← сверху, → снизу)
        val chevColor = palette.onSurfaceVariant.copy(alpha = 0.56f)
        val chevSize = (dividerGap * 0.17f).coerceIn(4.5f, 9f)
        val chevStroke = (dividerGap * 0.065f).coerceIn(1.5f, 2.6f)
        val chevOffsetX = laneH * 0.18f
        val fractions = floatArrayOf(0.25f, 0.50f, 0.75f)
        fractions.forEach { f ->
            val ax = w * f
            drawDirectionChevron(ax - chevOffsetX, dividerY - dividerGap * 0.28f, chevSize, -1f, chevColor, chevStroke)
            drawDirectionChevron(ax + chevOffsetX, dividerY + dividerGap * 0.28f, chevSize, 1f, chevColor, chevStroke)
        }

        // --- НИЖНЯЯ ПОЛОСА: АВТОДОРОГА С ГРУЗОВЫМИ МАШИНАМИ (→) ---
        val roadH = laneH * 0.84f
        val roadTop = roadCy - roadH / 2f
        drawRoundRect(
            color = palette.laneBg,
            topLeft = Offset(0f, roadTop),
            size = Size(w, roadH),
            cornerRadius = CornerRadius(laneRadius, laneRadius),
        )

        // Сплошные линии обочины
        val shoulderOff = roadH * 0.42f
        val shoulderStroke = (laneH * 0.025f).coerceAtLeast(1.4f)
        val shoulderColor = palette.outline.copy(alpha = 0.45f)
        drawLine(shoulderColor, Offset(0f, roadCy - shoulderOff), Offset(w, roadCy - shoulderOff), shoulderStroke)
        drawLine(shoulderColor, Offset(0f, roadCy + shoulderOff), Offset(w, roadCy + shoulderOff), shoulderStroke)

        // Пунктирная осевая разметка
        drawLine(
            color = palette.outlineVariant.copy(alpha = 0.58f),
            start = Offset(0f, roadCy),
            end = Offset(w, roadCy),
            strokeWidth = (laneH * 0.022f).coerceIn(1.2f, 2.2f),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(laneH * 0.18f, laneH * 0.22f)),
        )

        // Грузовые машины (полуприцеп и самосвал), движутся слева направо (→)
        val roadClip = Path().apply {
            addRoundRect(RoundRect(Rect(0f, roadTop, w, roadTop + roadH), CornerRadius(laneRadius, laneRadius)))
        }
        clipPath(roadClip) {
            val truckW = laneH * 0.48f
            val semiL = laneH * 2.08f
            val gap1 = laneH * 0.88f
            val rigidL = laneH * 1.40f
            val gap2 = laneH * 0.92f
            val roadPitch = semiL + gap1 + rigidL + gap2
            var rx = -roadPitch + roadPhase * roadPitch
            while (rx < w + roadPitch) {
                drawSemiTruck(rx, roadCy, semiL, truckW, palette)
                drawDumpTruck(rx + semiL + gap1, roadCy, rigidL, truckW, palette)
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
    val r = width * 0.065f
    val wallT = width * 0.14f
    val endWallT = len * 0.052f
    val couplerReach = couplerHalfGap * 0.92f

    // Тень под вагоном
    drawRoundRect(
        color = c.onSurface.copy(alpha = if (c.isDark) 0.34f else 0.15f),
        topLeft = Offset(x + 2f, top + width * 0.11f),
        size = Size(len, width),
        cornerRadius = CornerRadius(r, r),
    )

    // Автосцепки СА-3 по концам вагона
    val cpH = width * 0.14f
    drawRect(c.outline, Offset(x - couplerReach, cy - cpH / 2f), Size(couplerReach + 2f, cpH))
    drawRect(c.outline, Offset(x + len - 2f, cy - cpH / 2f), Size(couplerReach + 2f, cpH))
    val khW = couplerReach * 0.36f
    val khH = width * 0.24f
    drawRect(c.outline, Offset(x - couplerReach, cy - khH / 2f), Size(khW, khH))
    drawRect(c.outline, Offset(x + len + couplerReach - khW, cy - khH / 2f), Size(khW, khH))

    // Торцевые площадки / ступени
    val stepColor = c.primary.copy(alpha = 0.78f)
    val stepW = len * 0.022f
    val stepH = width * 0.76f
    drawRoundRect(stepColor, Offset(x - stepW * 0.85f, cy - stepH / 2f), Size(stepW * 1.6f, stepH), CornerRadius(1.5f, 1.5f))
    drawRoundRect(stepColor, Offset(x + len - stepW * 0.75f, cy - stepH / 2f), Size(stepW * 1.6f, stepH), CornerRadius(1.5f, 1.5f))

    // Вертикальные стойки (рёбра жёсткости) по бортам полувагона
    val ribCount = 7
    val ribW = len * 0.032f
    val ribStick = width * 0.088f
    for (i in 0 until ribCount) {
        val frac = (i + 0.5f) / ribCount
        val rx = x + len * (0.06f + frac * 0.88f) - ribW / 2f
        drawRoundRect(
            color = c.primary,
            topLeft = Offset(rx, top - ribStick),
            size = Size(ribW, width + ribStick * 2f),
            cornerRadius = CornerRadius(ribW * 0.3f, ribW * 0.3f),
        )
    }

    // Внешняя рама (верхняя обвязка бортов)
    drawRoundRect(
        color = c.primary,
        topLeft = Offset(x, top),
        size = Size(len, width),
        cornerRadius = CornerRadius(r, r),
    )

    // Блик по верхней кромке обвязки
    drawRoundRect(
        color = c.onPrimary.copy(alpha = 0.28f),
        topLeft = Offset(x + wallT * 0.24f, top + wallT * 0.24f),
        size = Size(len - wallT * 0.48f, width - wallT * 0.48f),
        cornerRadius = CornerRadius(r * 0.7f, r * 0.7f),
        style = Stroke(width = (width * 0.03f).coerceAtLeast(1f)),
    )

    // Утопленный открытый кузов
    val ix = x + endWallT
    val iy = top + wallT
    val iw = len - endWallT * 2f
    val ih = width - wallT * 2f
    drawRoundRect(
        color = c.carInterior,
        topLeft = Offset(ix, iy),
        size = Size(iw, ih),
        cornerRadius = CornerRadius(r * 0.4f, r * 0.4f),
    )

    // Внутренняя тень от верхнего и левого бортов
    val innerShadow = Path().apply {
        moveTo(ix + 1f, iy + ih - 1f)
        lineTo(ix + 1f, iy + 1f)
        lineTo(ix + iw - 1f, iy + 1f)
    }
    drawPath(
        path = innerShadow,
        color = c.onSurface.copy(alpha = if (c.isDark) 0.38f else 0.22f),
        style = Stroke(width = (wallT * 0.32f).coerceAtLeast(1.2f)),
    )

    // Продольная хребтовая балка
    drawRect(
        color = c.primary.copy(alpha = if (c.isDark) 0.44f else 0.30f),
        topLeft = Offset(ix, cy - ih * 0.07f),
        size = Size(iw, ih * 0.14f),
    )

    // Поперечные перегородки и крышки разгрузочных люков
    val bays = 6
    val bayW = iw / bays
    val dividerColor = c.primary.copy(alpha = if (c.isDark) 0.55f else 0.36f)
    val dividerW = (width * 0.03f).coerceAtLeast(1f)
    for (i in 1 until bays) {
        val bx = ix + i * bayW
        drawLine(dividerColor, Offset(bx, iy + 1f), Offset(bx, iy + ih - 1f), dividerW)
    }
    val hatchColor = c.onSurface.copy(alpha = if (c.isDark) 0.18f else 0.08f)
    val padX = bayW * 0.16f
    val padY = ih * 0.11f
    val bh = ih * 0.5f - padY * 1.45f
    val bw = bayW - padX * 2f
    for (i in 0 until bays) {
        val bx = ix + i * bayW + padX
        drawRect(hatchColor, Offset(bx, iy + padY), Size(bw, bh))
        drawRect(hatchColor, Offset(bx, cy + padY * 0.55f), Size(bw, bh))
    }
}

private fun DrawScope.drawSemiTruck(
    x: Float,
    cy: Float,
    totalLen: Float,
    w: Float,
    c: TrafficPalette,
) {
    val trailerL = totalLen * 0.71f
    val gapL = totalLen * 0.065f
    val cabL = totalLen - trailerL - gapL
    val cabX = x + trailerL + gapL
    val top = cy - w / 2f
    val r = w * 0.095f

    // Рама / седельно-сцепное устройство между тягачом и полуприцепом
    drawRect(
        color = c.onSurface.copy(alpha = 0.54f),
        topLeft = Offset(x + trailerL - 3f, cy - w * 0.22f),
        size = Size(gapL + 8f, w * 0.44f),
    )

    // Тень под полуприцепом
    drawRoundRect(
        color = c.onSurface.copy(alpha = if (c.isDark) 0.34f else 0.15f),
        topLeft = Offset(x + 2f, top + w * 0.11f),
        size = Size(trailerL, w),
        cornerRadius = CornerRadius(r, r),
    )

    // Колёса задних осей полуприцепа
    val wheelColor = c.onSurface.copy(alpha = 0.55f)
    val wh = w * 0.075f
    val ww = trailerL * 0.12f
    drawRect(wheelColor, Offset(x + trailerL * 0.14f, top - wh * 0.55f), Size(ww, wh))
    drawRect(wheelColor, Offset(x + trailerL * 0.14f, top + w - wh * 0.45f), Size(ww, wh))
    drawRect(wheelColor, Offset(x + trailerL * 0.29f, top - wh * 0.55f), Size(ww, wh))
    drawRect(wheelColor, Offset(x + trailerL * 0.29f, top + w - wh * 0.45f), Size(ww, wh))

    // Корпус тентованного полуприцепа
    drawRoundRect(
        color = c.tertiary,
        topLeft = Offset(x, top),
        size = Size(trailerL, w),
        cornerRadius = CornerRadius(r, r),
    )

    // Объёмный градиент по крыше тента
    val tarpBrush = Brush.verticalGradient(
        0.0f to c.onSurface.copy(alpha = 0.10f),
        0.42f to c.onTertiary.copy(alpha = 0.19f),
        0.58f to c.onTertiary.copy(alpha = 0.10f),
        1.0f to c.onSurface.copy(alpha = 0.16f),
        startY = top,
        endY = top + w,
    )
    drawRoundRect(
        brush = tarpBrush,
        topLeft = Offset(x + w * 0.04f, top + w * 0.04f),
        size = Size(trailerL - w * 0.08f, w - w * 0.08f),
        cornerRadius = CornerRadius(r * 0.7f, r * 0.7f),
    )

    // Поперечные дуги тента
    val ribColor = c.onTertiary.copy(alpha = 0.26f)
    val ribStroke = (w * 0.032f).coerceAtLeast(1f)
    val ribs = 6
    for (i in 1..ribs) {
        val rx = x + (trailerL / (ribs + 1)) * i
        drawLine(ribColor, Offset(rx, top + w * 0.08f), Offset(rx, top + w * 0.92f), ribStroke)
    }

    // Задние фонари
    val tlW = (w * 0.065f).coerceAtLeast(2f)
    drawRoundRect(c.tailLight, Offset(x + 1.5f, top + w * 0.14f), Size(tlW, w * 0.16f), CornerRadius(1.2f, 1.2f))
    drawRoundRect(c.tailLight, Offset(x + 1.5f, top + w * 0.70f), Size(tlW, w * 0.16f), CornerRadius(1.2f, 1.2f))

    // Кабина тягача (смотрит вправо)
    drawTruckCab(cabX, cy, cabL, w * 0.90f, c)
}

private fun DrawScope.drawDumpTruck(
    x: Float,
    cy: Float,
    totalLen: Float,
    w: Float,
    c: TrafficPalette,
) {
    val bedL = totalLen * 0.64f
    val gapL = totalLen * 0.05f
    val cabL = totalLen - bedL - gapL
    val cabX = x + bedL + gapL
    val bedW = w * 0.96f
    val top = cy - bedW / 2f
    val r = bedW * 0.09f
    val wallT = bedW * 0.14f

    // Рама шасси
    drawRect(
        color = c.onSurface.copy(alpha = 0.54f),
        topLeft = Offset(x + bedL - 3f, cy - w * 0.22f),
        size = Size(gapL + 8f, w * 0.44f),
    )

    // Колёса задних осей
    val wheelColor = c.onSurface.copy(alpha = 0.55f)
    val wh = bedW * 0.075f
    val ww = bedL * 0.17f
    drawRect(wheelColor, Offset(x + bedL * 0.18f, top - wh * 0.55f), Size(ww, wh))
    drawRect(wheelColor, Offset(x + bedL * 0.18f, top + bedW - wh * 0.45f), Size(ww, wh))
    drawRect(wheelColor, Offset(x + bedL * 0.40f, top - wh * 0.55f), Size(ww, wh))
    drawRect(wheelColor, Offset(x + bedL * 0.40f, top + bedW - wh * 0.45f), Size(ww, wh))

    // Тень под кузовом
    drawRoundRect(
        color = c.onSurface.copy(alpha = if (c.isDark) 0.34f else 0.15f),
        topLeft = Offset(x + 2f, top + bedW * 0.11f),
        size = Size(bedL, bedW),
        cornerRadius = CornerRadius(r, r),
    )

    // Борта открытого кузова
    drawRoundRect(
        color = c.tertiary,
        topLeft = Offset(x, top),
        size = Size(bedL, bedW),
        cornerRadius = CornerRadius(r, r),
    )

    // Внутреннее пространство кузова
    val ix = x + wallT * 0.72f
    val iy = top + wallT
    val iw = bedL - wallT * 1.44f
    val ih = bedW - wallT * 2f
    drawRoundRect(
        color = c.bedInterior,
        topLeft = Offset(ix, iy),
        size = Size(iw, ih),
        cornerRadius = CornerRadius(r * 0.4f, r * 0.4f),
    )

    // Поперечные рёбра пола кузова
    val ribColor = c.tertiary.copy(alpha = if (c.isDark) 0.46f else 0.32f)
    val ribStroke = (bedW * 0.032f).coerceAtLeast(1f)
    for (i in 1..3) {
        val rx = ix + (iw / 4f) * i
        drawLine(ribColor, Offset(rx, iy + 1f), Offset(rx, iy + ih - 1f), ribStroke)
    }

    // Задние фонари
    val tlW = (bedW * 0.065f).coerceAtLeast(2f)
    drawRoundRect(c.tailLight, Offset(x + 1.5f, top + bedW * 0.14f), Size(tlW, bedW * 0.16f), CornerRadius(1.2f, 1.2f))
    drawRoundRect(c.tailLight, Offset(x + 1.5f, top + bedW * 0.70f), Size(tlW, bedW * 0.16f), CornerRadius(1.2f, 1.2f))

    // Кабина (смотрит вправо)
    drawTruckCab(cabX, cy, cabL, w * 0.90f, c)
}

private fun DrawScope.drawTruckCab(
    cabX: Float,
    cy: Float,
    cabL: Float,
    cabW: Float,
    c: TrafficPalette,
) {
    val cabTop = cy - cabW / 2f
    val rBack = cabW * 0.10f
    val rFront = cabW * 0.20f

    // Мягкие лучи фар вперёд
    val beamLen = cabL * 1.25f
    val beamBrush = Brush.horizontalGradient(
        colors = listOf(
            c.headlight.copy(alpha = if (c.isDark) 0.30f else 0.18f),
            c.headlight.copy(alpha = 0f),
        ),
        startX = cabX + cabL,
        endX = cabX + cabL + beamLen,
    )
    val topBeam = Path().apply {
        moveTo(cabX + cabL - 1f, cabTop + cabW * 0.16f)
        lineTo(cabX + cabL + beamLen, cabTop - cabW * 0.16f)
        lineTo(cabX + cabL + beamLen, cabTop + cabW * 0.42f)
        lineTo(cabX + cabL - 1f, cabTop + cabW * 0.29f)
        close()
    }
    val botBeam = Path().apply {
        moveTo(cabX + cabL - 1f, cabTop + cabW * 0.71f)
        lineTo(cabX + cabL + beamLen, cabTop + cabW * 0.58f)
        lineTo(cabX + cabL + beamLen, cabTop + cabW * 1.16f)
        lineTo(cabX + cabL - 1f, cabTop + cabW * 0.84f)
        close()
    }
    drawPath(topBeam, brush = beamBrush)
    drawPath(botBeam, brush = beamBrush)

    // Тень кабины
    drawRoundRect(
        color = c.onSurface.copy(alpha = if (c.isDark) 0.34f else 0.15f),
        topLeft = Offset(cabX + 2f, cabTop + cabW * 0.11f),
        size = Size(cabL, cabW),
        cornerRadius = CornerRadius(rFront * 0.85f, rFront * 0.85f),
    )

    // Боковые зеркала заднего вида
    val mirrorX = cabX + cabL * 0.68f
    val mirrorArmW = cabL * 0.08f
    val mirrorStick = cabW * 0.165f
    drawRect(c.onSurface, Offset(mirrorX, cabTop - mirrorStick), Size(mirrorArmW, mirrorStick + 2f))
    drawRect(c.onSurface, Offset(mirrorX, cabTop + cabW - 2f), Size(mirrorArmW, mirrorStick + 2f))
    drawRoundRect(
        color = c.onSurface,
        topLeft = Offset(mirrorX - cabL * 0.035f, cabTop - mirrorStick - cabW * 0.04f),
        size = Size(cabL * 0.15f, cabW * 0.085f),
        cornerRadius = CornerRadius(1.5f, 1.5f),
    )
    drawRoundRect(
        color = c.onSurface,
        topLeft = Offset(mirrorX - cabL * 0.035f, cabTop + cabW + mirrorStick - cabW * 0.045f),
        size = Size(cabL * 0.15f, cabW * 0.085f),
        cornerRadius = CornerRadius(1.5f, 1.5f),
    )

    // Корпус бескапотной кабины (вид сверху)
    val cabPath = Path().apply {
        moveTo(cabX + rBack, cabTop)
        lineTo(cabX + cabL - rFront, cabTop)
        quadraticTo(cabX + cabL, cabTop, cabX + cabL, cabTop + rFront)
        lineTo(cabX + cabL, cabTop + cabW - rFront)
        quadraticTo(cabX + cabL, cabTop + cabW, cabX + cabL - rFront, cabTop + cabW)
        lineTo(cabX + rBack, cabTop + cabW)
        quadraticTo(cabX, cabTop + cabW, cabX, cabTop + cabW - rBack)
        lineTo(cabX, cabTop + rBack)
        quadraticTo(cabX, cabTop, cabX + rBack, cabTop)
        close()
    }
    drawPath(cabPath, color = c.tertiary)

    // Панорамное лобовое стекло
    val wsX = cabX + cabL * 0.65f
    val wsW = cabL * 0.22f
    val wsPad = cabW * 0.095f
    val windshield = Path().apply {
        moveTo(wsX, cabTop + wsPad)
        quadraticTo(wsX + wsW * 0.42f, cy, wsX, cabTop + cabW - wsPad)
        lineTo(wsX + wsW * 0.78f, cabTop + cabW - wsPad * 1.15f)
        quadraticTo(wsX + wsW * 1.18f, cy, wsX + wsW * 0.78f, cabTop + wsPad * 1.15f)
        close()
    }
    drawPath(windshield, color = c.windshield)

    // Люк / обтекатель на крыше
    drawRoundRect(
        color = c.onTertiary.copy(alpha = 0.28f),
        topLeft = Offset(cabX + cabL * 0.14f, cabTop + cabW * 0.22f),
        size = Size(cabL * 0.34f, cabW * 0.56f),
        cornerRadius = CornerRadius(cabW * 0.07f, cabW * 0.07f),
        style = Stroke(width = (cabW * 0.03f).coerceAtLeast(1f)),
    )

    // Решётка / кромка козырька спереди
    drawRect(
        color = c.onTertiary.copy(alpha = 0.22f),
        topLeft = Offset(cabX + cabL - 3f, cabTop + cabW * 0.30f),
        size = Size(3f, cabW * 0.40f),
    )

    // Фары
    val hlW = (cabL * 0.075f).coerceAtLeast(2f)
    val hlH = cabW * 0.14f
    drawRoundRect(c.headlightLens, Offset(cabX + cabL - hlW * 0.65f, cabTop + cabW * 0.12f), Size(hlW, hlH), CornerRadius(1.2f, 1.2f))
    drawRoundRect(c.headlightLens, Offset(cabX + cabL - hlW * 0.65f, cabTop + cabW * 0.74f), Size(hlW, hlH), CornerRadius(1.2f, 1.2f))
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
