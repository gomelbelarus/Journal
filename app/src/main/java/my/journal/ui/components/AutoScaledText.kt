package my.journal.ui.components

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Текст с автоматическим адаптивным уменьшением шрифта (auto-sizing),
 * чтобы подписи на всех кнопках, диалогах, вкладках и заголовках никогда не переносились,
 * не обрезались и не вызывали смещений на любых разрешениях экрана и масштабах шрифта Android.
 */
@Composable
fun AutoScaledText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    style: TextStyle = LocalTextStyle.current,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign = TextAlign.Start,
    maxLines: Int = 1,
    minFontSize: TextUnit = 6.0.sp,
    stepRatio: Float = 0.90f,
    maxSteps: Int = 16,
) {
    val densityScale = LocalDensity.current.fontScale
    val baseSize = if (style.fontSize != TextUnit.Unspecified) style.fontSize else 14.sp
    val baseLine = if (style.lineHeight != TextUnit.Unspecified) style.lineHeight else (baseSize.value * 1.24f).sp
    val minSp = minFontSize.value.coerceAtMost(baseSize.value)

    var fontSizeSp by remember(text, baseSize, maxLines, densityScale) { mutableStateOf(baseSize.value) }
    var steps by remember(text, baseSize, maxLines, densityScale) { mutableIntStateOf(0) }
    var readyToDraw by remember(text, baseSize, maxLines, densityScale) { mutableStateOf(false) }

    val lineScale = (fontSizeSp / baseSize.value).coerceIn(0.45f, 1.0f)

    Text(
        text = text,
        modifier = modifier.drawWithContent {
            if (readyToDraw) drawContent()
        },
        color = color,
        style = style.copy(
            fontSize = fontSizeSp.sp,
            lineHeight = (baseLine.value * lineScale).sp,
            fontWeight = fontWeight ?: style.fontWeight,
        ),
        textAlign = textAlign,
        softWrap = maxLines > 1,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { result ->
            val overflow = result.didOverflowWidth || result.didOverflowHeight
            if (overflow && steps < maxSteps && fontSizeSp > minSp + 0.15f) {
                val next = (fontSizeSp * stepRatio).coerceAtLeast(minSp)
                if (next < fontSizeSp - 0.05f) {
                    fontSizeSp = next
                    steps += 1
                } else {
                    readyToDraw = true
                }
            } else {
                readyToDraw = true
            }
        },
    )
}
