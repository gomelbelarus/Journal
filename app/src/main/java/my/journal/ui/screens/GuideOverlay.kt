package my.journal.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import my.journal.R
import my.journal.model.GuideContent
import my.journal.model.GuideStep
import my.journal.model.GuideTopic
import my.journal.ui.components.AnimatedDialog
import my.journal.ui.components.AutoScaledText
import my.journal.ui.components.TypingText
import my.journal.ui.components.rememberHaptics
import my.journal.ui.theme.LocalUiScale

/**
 * Раздел «Ознакомление»: плавно печатающийся текст «Как это работает?»,
 * выбор раздела журнала и пошаговый туториал (что нажимать, как считается),
 * с живой анимацией и кнопкой «ЗАКОНЧИТЬ».
 */
@Composable
fun GuideOverlay(onDismiss: () -> Unit) {
    val s = LocalUiScale.current
    val haptics = rememberHaptics()

    var topicKey by remember { mutableStateOf<String?>(null) }
    var stepIndex by remember { mutableIntStateOf(0) }
    val topic = remember(topicKey) { GuideContent.topics.firstOrNull { it.key == topicKey } }

    AnimatedDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) { dismiss ->
        Surface(
            shape = RoundedCornerShape(s.dp(26f)),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = s.dp(8f), vertical = s.dp(6f))
                .widthIn(max = 760.dp)
                .fillMaxHeight(0.94f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = s.dp(14f), vertical = s.dp(10f)),
            ) {
                // Шапка: назад/значок, название, закрыть
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(s.dp(4f)),
                ) {
                    IconButton(
                        onClick = {
                            haptics.tap()
                            if (topic != null) {
                                topicKey = null
                                stepIndex = 0
                            } else {
                                dismiss()
                            }
                        },
                        modifier = Modifier.size(s.dp(38f)),
                    ) {
                        Icon(
                            painter = painterResource(
                                if (topic != null) R.drawable.ic_arrow_back else R.drawable.ic_guide,
                            ),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(s.dp(21f)),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        AutoScaledText(
                            text = topic?.title ?: GuideContent.TITLE,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                        )
                        AutoScaledText(
                            text = topic?.let {
                                "шаг ${(stepIndex + 1).coerceAtMost(it.steps.size)} из ${it.steps.size} · ${it.subtitle}"
                            } ?: "как считать и что нажимать",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                        )
                    }
                    IconButton(
                        onClick = {
                            haptics.tap()
                            dismiss()
                        },
                        modifier = Modifier.size(s.dp(38f)),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = "ЗАКРЫТЬ",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(s.dp(19f)),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(s.dp(6f)))

                AnimatedContent(
                    targetState = topicKey to stepIndex,
                    transitionSpec = {
                        (fadeIn(tween(300, easing = FastOutSlowInEasing)) +
                            slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it / 14 }) togetherWith
                            (fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                                slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { -it / 18 })
                    },
                    label = "guide_content",
                    modifier = Modifier.weight(1f),
                ) { state ->
                    val activeTopic = GuideContent.topics.firstOrNull { it.key == state.first }
                    if (activeTopic == null) {
                        GuideMenu(onPick = { picked ->
                            haptics.confirm()
                            topicKey = picked.key
                            stepIndex = 0
                        })
                    } else {
                        GuideStepView(
                            topic = activeTopic,
                            stepIndex = state.second.coerceIn(0, activeTopic.steps.lastIndex),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(s.dp(8f)))

                // Нижние кнопки
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                ) {
                    if (topic == null) {
                        Button(
                            onClick = {
                                haptics.confirm()
                                dismiss()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = s.dp(46f)),
                            contentPadding = PaddingValues(horizontal = s.dp(12f), vertical = s.dp(8f)),
                            shape = RoundedCornerShape(s.dp(16f)),
                        ) {
                            AutoScaledText(
                                text = "ЗАКОНЧИТЬ",
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                haptics.tap()
                                if (stepIndex > 0) {
                                    stepIndex -= 1
                                } else {
                                    topicKey = null
                                    stepIndex = 0
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = s.dp(46f)),
                            contentPadding = PaddingValues(horizontal = s.dp(10f), vertical = s.dp(8f)),
                            shape = RoundedCornerShape(s.dp(16f)),
                        ) {
                            AutoScaledText(
                                text = if (stepIndex > 0) "НАЗАД" else "К РАЗДЕЛАМ",
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                        }
                        val isLast = stepIndex >= topic.steps.lastIndex
                        Button(
                            onClick = {
                                haptics.tap()
                                if (isLast) {
                                    // последний шаг — назад к списку разделов, а не выход
                                    topicKey = null
                                    stepIndex = 0
                                } else {
                                    stepIndex += 1
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = s.dp(46f)),
                            contentPadding = PaddingValues(horizontal = s.dp(10f), vertical = s.dp(8f)),
                            shape = RoundedCornerShape(s.dp(16f)),
                        ) {
                            AutoScaledText(
                                text = "ДАЛЕЕ",
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideMenu(onPick: (GuideTopic) -> Unit) {
    val s = LocalUiScale.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        TypingText(
            text = GuideContent.MENU_TITLE,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
            charsPerSecond = 11,
            startDelayMs = 60,
        )
        Spacer(modifier = Modifier.height(s.dp(8f)))
        TypingText(
            text = GuideContent.MENU_INTRO,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            charsPerSecond = 40,
            startDelayMs = 420,
        )
        Spacer(modifier = Modifier.height(s.dp(14f)))

        GuideContent.topics.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = s.dp(8f)),
                horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
            ) {
                pair.forEach { topic ->
                    TopicButton(
                        topic = topic,
                        onClick = { onPick(topic) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }

        Spacer(modifier = Modifier.height(s.dp(6f)))
        AutoScaledText(
            text = "Архив журналов закрывается автоматически — отдельного обучения не требует.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            textAlign = TextAlign.Start,
            maxLines = 2,
            minFontSize = 8.sp,
        )
    }
}

@Composable
private fun TopicButton(
    topic: GuideTopic,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalUiScale.current
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = s.dp(62f)),
        contentPadding = PaddingValues(horizontal = s.dp(9f), vertical = s.dp(8f)),
        shape = RoundedCornerShape(s.dp(18f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(s.dp(7f)),
        ) {
            Icon(
                painter = painterResource(topic.iconRes),
                contentDescription = null,
                tint = Color(topic.accentHex),
                modifier = Modifier.size(s.dp(18f)),
            )
            AutoScaledText(
                text = topic.title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                textAlign = TextAlign.Start,
                maxLines = 2,
                minFontSize = 7.sp,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun GuideStepView(topic: GuideTopic, stepIndex: Int) {
    val s = LocalUiScale.current
    val step: GuideStep = topic.steps[stepIndex]
    val accent = Color(topic.accentHex)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        GuideArtwork(topic = topic, modifier = Modifier
            .fillMaxWidth()
            .height(s.dp(104f)))

        Spacer(modifier = Modifier.height(s.dp(10f)))

        Text(
            text = "${stepIndex + 1}. ${step.title}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(s.dp(5f)))
        TypingText(
            text = step.body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            charsPerSecond = 45,
            startDelayMs = 80,
        )

        if (step.bullets.isNotEmpty()) {
            Spacer(modifier = Modifier.height(s.dp(8f)))
            step.bullets.forEachIndexed { index, bullet ->
                GuideBullet(
                    text = bullet,
                    accent = accent,
                    delayMs = 280L + index * 130L,
                    key = step.title,
                )
            }
        }

        step.formula?.let { formula ->
            Spacer(modifier = Modifier.height(s.dp(9f)))
            Surface(
                shape = RoundedCornerShape(s.dp(14f)),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = formula,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = s.dp(10f), vertical = s.dp(9f)),
                )
            }
        }

        step.example?.let { example ->
            Spacer(modifier = Modifier.height(s.dp(7f)))
            Text(
                text = example,
                style = MaterialTheme.typography.bodySmall,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(s.dp(8f)))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(s.dp(5f)),
        ) {
            topic.steps.indices.forEach { index ->
                val active = index == stepIndex
                Box(
                    modifier = Modifier
                        .height(s.dp(4f))
                        .weight(if (active) 2.2f else 1f)
                        .clip(RoundedCornerShape(s.dp(2f)))
                        .background(
                            if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f),
                        ),
                )
            }
        }
    }
}

@Composable
private fun GuideBullet(text: String, accent: Color, delayMs: Long, key: String) {
    val s = LocalUiScale.current
    var visible by remember(key, text) { mutableStateOf(false) }
    LaunchedEffect(key, text) {
        delay(delayMs)
        visible = true
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "bullet_alpha",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = s.dp(5f))
            .graphicsLayer {
                this.alpha = alpha
                translationX = (1f - alpha) * 28f
            },
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(s.dp(7f)),
    ) {
        Box(
            modifier = Modifier
                .padding(top = s.dp(5f))
                .size(s.dp(6f))
                .clip(RoundedCornerShape(s.dp(3f)))
                .background(accent.copy(alpha = 0.35f + 0.45f * alpha)),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * «Живая картинка» раздела: иконки раздела плавно едут по полосе,
 * в центре — пульсирующая иконка, поверх — бегущий блик.
 */
@Composable
private fun GuideArtwork(topic: GuideTopic, modifier: Modifier = Modifier) {
    val s = LocalUiScale.current
    val accent = Color(topic.accentHex)
    val transition = rememberInfiniteTransition(label = "guide_art")
    val travel by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6200, easing = LinearEasing), RepeatMode.Restart),
        label = "travel",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    val shimmer by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmer",
    )

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(s.dp(20f)))
            .background(
                Brush.horizontalGradient(
                    listOf(accent.copy(alpha = 0.24f), accent.copy(alpha = 0.06f)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        val width = maxWidth

        repeat(3) { index ->
            val phase = (travel + index / 3f) % 1f
            val iconAlpha = (1f - kotlin.math.abs(phase - 0.5f) * 1.7f).coerceIn(0.10f, 0.55f)
            Icon(
                painter = painterResource(topic.iconRes),
                contentDescription = null,
                tint = accent.copy(alpha = iconAlpha),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (width - s.dp(34f)) * phase)
                    .size(s.dp(26f)),
            )
        }

        Icon(
            painter = painterResource(topic.iconRes),
            contentDescription = null,
            tint = accent,
            modifier = Modifier
                .size(s.dp(46f))
                .scale(pulse),
        )

        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = (width - s.dp(64f)) * shimmer)
                .width(s.dp(64f))
                .fillMaxHeight()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.18f), Color.Transparent),
                    ),
                ),
        )
    }
}
