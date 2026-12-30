package my.journal.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import kotlinx.coroutines.delay

/**
 * Текст, который «печатается» посимвольно с мягким появлением и мигающим курсором.
 * Используется в разделе «Ознакомление», чтобы справка читалась как живой текст,
 * а не как стена букв.
 *
 * При [reserveLayout] = true под печатающимся текстом лежит невидимая копия полного
 * текста: она сразу занимает итоговую высоту, поэтому кнопки и карточки ниже не
 * съезжают вниз по мере появления строк — анимируется только сам текст.
 */
@Composable
fun TypingText(
    text: String,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    charsPerSecond: Int = 90,
    startDelayMs: Long = 90,
    reserveLayout: Boolean = true,
) {
    var shown by remember(text) { mutableIntStateOf(0) }
    var finished by remember(text) { mutableStateOf(false) }

    LaunchedEffect(text) {
        shown = 0
        finished = false
        if (startDelayMs > 0L) delay(startDelayMs)
        val stepMs = (1000f / charsPerSecond.coerceAtLeast(6)).toLong().coerceAtLeast(16L)
        var index = 0
        while (index < text.length) {
            index = (index + 1).coerceAtMost(text.length)
            shown = index
            delay(stepMs)
        }
        finished = true
    }

    val caretTransition = rememberInfiniteTransition(label = "typing_caret")
    val caretAlpha by caretTransition.animateFloat(
        initialValue = 0.15f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "caret_alpha",
    )

    val visibleText = buildAnnotatedString {
        append(text.take(shown))
        if (!finished) {
            withStyle(SpanStyle(color = color.copy(alpha = caretAlpha))) { append("|") }
        }
    }

    if (!reserveLayout) {
        Text(
            text = visibleText,
            style = style,
            color = color,
            modifier = modifier,
        )
        return
    }

    // Невидимая копия полного текста задаёт итоговый размер блока,
    // а печатающийся текст рисуется поверх неё и ничего не сдвигает
    Box(modifier = modifier) {
        Text(
            text = text,
            style = style,
            color = Color.Transparent,
        )
        Text(
            text = visibleText,
            style = style,
            color = color,
        )
    }
}
