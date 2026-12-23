package my.journal.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.isActive
import kotlin.math.min

/**
 * Анимация для верхней части главного экрана:
 * две стрелки (слева и справа) летят навстречу друг другу и встречаются в центре
 * с мягкой пульсирующей волной. Нажатие перезапускает анимацию.
 */
@Composable
fun MeetingArrowsAnimation(
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val rippleColor = MaterialTheme.colorScheme.primary
    val haptic = LocalHapticFeedback.current

    var replayKey by remember { mutableIntStateOf(0) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(enabled, replayKey) {
        if (!enabled) {
            progress.snapTo(0.55f)
            return@LaunchedEffect
        }
        while (isActive) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 2700, easing = LinearEasing),
            )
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
                replayKey++
            },
    ) {
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val cx = w / 2f

        val t = progress.value
        val unit = min(w * 0.14f, h * 0.42f).coerceAtLeast(18f)
        val strokeWidth = (unit * 0.18f).coerceIn(4.5f, 11f)
        val arrowLen = unit * 1.42f
        val headLen = unit * 0.50f
        val headHalfH = unit * 0.44f
        val meetingGap = unit * 0.14f

        // Flight timeline:
        // [0.00..0.44]: arrows fly inward from left & right edges toward center
        // [0.44..0.76]: hold meeting pose with ripple pulse & center diamond spark
        // [0.76..1.00]: smooth fade-out & gentle drift back before restart
        val flyRaw = (t / 0.44f).coerceIn(0f, 1f)
        val flyProgress = FastOutSlowInEasing.transform(flyRaw)

        val alpha = when {
            t < 0.08f -> (t / 0.08f).coerceIn(0f, 1f)
            t > 0.80f -> (1f - (t - 0.80f) / 0.20f).coerceIn(0f, 1f)
            else -> 1f
        }

        val exitDrift = if (t > 0.80f) {
            val e = ((t - 0.80f) / 0.20f).coerceIn(0f, 1f)
            e * unit * 0.35f
        } else {
            0f
        }

        // Subtle horizontal guide rails
        val railInset = w * 0.08f
        drawLine(
            color = trackColor,
            start = Offset(railInset, cy),
            end = Offset(w - railInset, cy),
            strokeWidth = (strokeWidth * 0.28f).coerceAtLeast(1.5f),
            cap = StrokeCap.Round,
        )

        // Vertical axis marker in the center
        val axisHalf = unit * 0.68f
        drawLine(
            color = trackColor.copy(alpha = trackColor.alpha * 0.85f),
            start = Offset(cx, cy - axisHalf),
            end = Offset(cx, cy + axisHalf),
            strokeWidth = (strokeWidth * 0.24f).coerceAtLeast(1.5f),
            cap = StrokeCap.Round,
        )

        // Calculate dynamic arrow tip X positions
        val startOffset = (cx - arrowLen * 0.15f).coerceAtLeast(unit * 1.4f)
        val leftTipStart = cx - startOffset
        val leftTipMeet = cx - meetingGap
        val leftTipX = leftTipStart + (leftTipMeet - leftTipStart) * flyProgress - exitDrift

        val rightTipStart = cx + startOffset
        val rightTipMeet = cx + meetingGap
        val rightTipX = rightTipStart + (rightTipMeet - rightTipStart) * flyProgress + exitDrift

        // Trailing motion streaks while flying in
        if (t in 0.02f..0.46f) {
            val streakAlpha = ((1f - flyRaw) * 0.38f * alpha).coerceIn(0f, 0.38f)
            val streakLen = unit * (1.1f * (1f - flyRaw * 0.6f))
            drawLine(
                color = primaryColor.copy(alpha = streakAlpha),
                start = Offset(leftTipX - arrowLen - streakLen, cy),
                end = Offset(leftTipX - arrowLen - strokeWidth * 0.8f, cy),
                strokeWidth = strokeWidth * 0.45f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = tertiaryColor.copy(alpha = streakAlpha),
                start = Offset(rightTipX + arrowLen + streakLen, cy),
                end = Offset(rightTipX + arrowLen + strokeWidth * 0.8f, cy),
                strokeWidth = strokeWidth * 0.45f,
                cap = StrokeCap.Round,
            )
        }

        // Impact ripple & center spark when arrows meet
        if (t in 0.42f..0.82f) {
            val impactT = ((t - 0.42f) / 0.40f).coerceIn(0f, 1f)
            val rippleEase = FastOutSlowInEasing.transform(impactT)
            val maxRadius = min(w * 0.24f, h * 0.46f)
            val rippleRadius = meetingGap + rippleEase * (maxRadius - meetingGap)
            val rippleAlpha = ((1f - impactT) * 0.48f).coerceIn(0f, 1f)

            drawCircle(
                color = rippleColor.copy(alpha = rippleAlpha),
                radius = rippleRadius,
                center = Offset(cx, cy),
                style = Stroke(width = (strokeWidth * (0.48f - 0.24f * impactT)).coerceAtLeast(1.5f)),
            )

            // Secondary subtle filled pulse
            val coreAlpha = when {
                t < 0.50f -> ((t - 0.42f) / 0.08f) * 0.85f
                t < 0.76f -> 0.85f - ((t - 0.50f) / 0.26f) * 0.45f
                else -> 0.40f * (1f - ((t - 0.76f) / 0.06f)).coerceIn(0f, 1f)
            }
            val diamondR = (unit * (0.16f + 0.07f * (1f - impactT))).coerceAtLeast(4f)
            val diamond = Path().apply {
                moveTo(cx, cy - diamondR)
                lineTo(cx + diamondR, cy)
                lineTo(cx, cy + diamondR)
                lineTo(cx - diamondR, cy)
                close()
            }
            drawPath(
                path = diamond,
                color = primaryColor.copy(alpha = coreAlpha),
            )
        }

        // Draw left arrow (pointing RIGHT →)
        drawArrowHorizontal(
            tipX = leftTipX,
            cy = cy,
            direction = 1f,
            shaftLength = arrowLen,
            headLength = headLen,
            headHalfHeight = headHalfH,
            color = primaryColor.copy(alpha = alpha),
            strokeWidth = strokeWidth,
        )

        // Draw right arrow (pointing LEFT ←)
        drawArrowHorizontal(
            tipX = rightTipX,
            cy = cy,
            direction = -1f,
            shaftLength = arrowLen,
            headLength = headLen,
            headHalfHeight = headHalfH,
            color = tertiaryColor.copy(alpha = alpha),
            strokeWidth = strokeWidth,
        )
    }
}

private fun DrawScope.drawArrowHorizontal(
    tipX: Float,
    cy: Float,
    direction: Float, // +1f pointing right, -1f pointing left
    shaftLength: Float,
    headLength: Float,
    headHalfHeight: Float,
    color: Color,
    strokeWidth: Float,
) {
    val tailX = tipX - direction * shaftLength
    val headBaseX = tipX - direction * headLength

    drawLine(
        color = color,
        start = Offset(tailX, cy),
        end = Offset(tipX, cy),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
    )

    val headPath = Path().apply {
        moveTo(headBaseX, cy - headHalfHeight)
        lineTo(tipX, cy)
        lineTo(headBaseX, cy + headHalfHeight)
    }
    drawPath(
        path = headPath,
        color = color,
        style = Stroke(
            width = strokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )
}
