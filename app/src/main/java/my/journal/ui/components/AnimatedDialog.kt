package my.journal.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

/**
 * Обёртка над Material Dialog с плавным появлением и исчезновением:
 * мягкое проявление, лёгкий «наплыв» снизу и рост из 94% до 100%.
 * Вызывайте переданный `dismiss()` для закрытия с анимацией выхода.
 */
@Composable
fun AnimatedDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable (dismiss: () -> Unit) -> Unit,
) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }

    fun dismissAnimated() {
        if (closing) return
        closing = true
        scope.launch {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
            )
            onDismissRequest()
        }
    }

    Dialog(
        onDismissRequest = { dismissAnimated() },
        properties = properties,
    ) {
        val t = progress.value
        val scale = 0.94f + 0.06f * t
        Box(
            modifier = Modifier.graphicsLayer {
                alpha = t
                scaleX = scale
                scaleY = scale
                // Лёгкий наплыв снизу вверх — диалог «приезжает», а не возникает
                translationY = (1f - t) * 28f
            },
        ) {
            content(::dismissAnimated)
        }
    }
}
