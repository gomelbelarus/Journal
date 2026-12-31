package my.journal.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.journal.R
import my.journal.ui.theme.LocalUiScale
import kotlin.math.PI
import kotlin.math.sin

private val SmoothOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** Количество страниц Highlight при первом запуске. */
private const val HIGHLIGHT_PAGES = 6

/**
 * Динамический Highlight при первом запуске (без текстовых описаний, только живые сцены):
 *  - Страница 1: новый главный экран «Пульт смены» — карточка смены, плитки, нижнее меню
 *  - Страница 2: создание записи «ОТГРУЗКА ЭКСПОРТ»
 *  - Страница 3: 3D-рендер заполняемости склада хлористого калия
 *  - Страница 4: круглая кнопка «поделиться» с блеском (PNG + меню отправки)
 *  - Страница 5: прикрепление фото документа и просмотр из карточки
 *  - Страница 6: раздел «АНАЛИТИКА» (карточки статистики за месяц/год)
 *
 * Показывается только при первой установке: факт просмотра хранится в preferences
 * (ключ не переименовываем, иначе окно появится снова после обновления).
 */
@Composable
fun HighlightOverlay(
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalUiScale.current
    val haptics = rememberHaptics()
    var page by remember { mutableIntStateOf(0) }
    val cs = MaterialTheme.colorScheme

    val bgBrush = Brush.radialGradient(
        colors = listOf(
            cs.primaryContainer.copy(alpha = 0.28f),
            cs.surface,
        ),
        radius = 1600f,
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(cs.surface)
            .background(bgBrush)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = s.dp(20f), vertical = s.dp(16f)),
        ) {
            val isLandscape = maxWidth > maxHeight
            val stageMaxW = maxWidth
            val stageMaxH = maxHeight

            if (isLandscape) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(s.dp(28f), Alignment.CenterHorizontally),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        HighlightStage(
                            page = page,
                            modifier = Modifier
                                .fillMaxHeight(0.94f)
                                .aspectRatio(0.54f),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .widthIn(min = s.dp(160f), max = s.dp(240f))
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        HighlightDots(page = page, total = HIGHLIGHT_PAGES)
                        Spacer(modifier = Modifier.height(s.dp(24f)))
                        HighlightActionButton(
                            label = if (page < HIGHLIGHT_PAGES - 1) "ДАЛЕЕ" else "ГОТОВО",
                            onClick = {
                                if (page < HIGHLIGHT_PAGES - 1) {
                                    haptics.tap()
                                    page += 1
                                } else {
                                    haptics.confirm()
                                    onFinish()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(modifier = Modifier.height(s.dp(6f)))
                    HighlightDots(page = page, total = HIGHLIGHT_PAGES)
                    Spacer(modifier = Modifier.height(s.dp(18f)))

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val phoneWidth = minOf(stageMaxW * 0.86f, (stageMaxH - s.dp(140f)) * 0.53f)
                        HighlightStage(
                            page = page,
                            modifier = Modifier
                                .width(phoneWidth.coerceAtLeast(180.dp))
                                .aspectRatio(0.54f),
                        )
                    }

                    Spacer(modifier = Modifier.height(s.dp(18f)))
                    HighlightActionButton(
                        label = if (page < HIGHLIGHT_PAGES - 1) "ДАЛЕЕ" else "ГОТОВО",
                        onClick = {
                            if (page < HIGHLIGHT_PAGES - 1) {
                                haptics.tap()
                                page += 1
                            } else {
                                haptics.confirm()
                                onFinish()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 420.dp),
                    )
                    Spacer(modifier = Modifier.height(s.dp(6f)))
                }
            }
        }
    }
}

@Composable
private fun HighlightDots(page: Int, total: Int) {
    val cs = MaterialTheme.colorScheme
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until total) {
            val active = i == page
            val width by animateDpAsState(
                targetValue = if (active) 34.dp else 10.dp,
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                label = "dot_w_$i",
            )
            Box(
                modifier = Modifier
                    .height(8.dp)
                    .width(width)
                    .clip(CircleShape)
                    .background(if (active) cs.primary else cs.outlineVariant.copy(alpha = 0.65f)),
            )
        }
    }
}

@Composable
private fun HighlightActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalUiScale.current
    Button(
        onClick = onClick,
        modifier = modifier.height(s.dp(54f).coerceIn(48.dp, 62.dp)),
        shape = RoundedCornerShape(s.dp(20f)),
        contentPadding = PaddingValues(horizontal = s.dp(24f), vertical = s.dp(12f)),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        AutoScaledText(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
            ),
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun HighlightStage(
    page: Int,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    // Макет смартфона с мягкой тенью и динамическим переходом между двумя сценами
    Surface(
        modifier = modifier
            .shadow(
                elevation = 18.dp,
                shape = RoundedCornerShape(30.dp),
                ambientColor = cs.primary.copy(alpha = 0.18f),
                spotColor = cs.primary.copy(alpha = 0.22f),
            ),
        shape = RoundedCornerShape(30.dp),
        color = cs.surfaceContainerLowest,
        border = BorderStroke(2.dp, cs.outlineVariant.copy(alpha = 0.85f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
                .clip(RoundedCornerShape(23.dp))
                .background(cs.background),
        ) {
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { dir * it / 2 } +
                        fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(280, easing = FastOutSlowInEasing)) { -dir * it / 2 } +
                            fadeOut(tween(200)))
                },
                label = "highlight_page",
            ) { target ->
                when (target) {
                    0 -> HomePultDemo(modifier = Modifier.fillMaxSize())
                    1 -> ExportCreationDemo(modifier = Modifier.fillMaxSize())
                    2 -> FillRenderDemo(modifier = Modifier.fillMaxSize())
                    3 -> ShareReportDemo(modifier = Modifier.fillMaxSize())
                    4 -> DocumentDemo(modifier = Modifier.fillMaxSize())
                    else -> AnalyticsDemo(modifier = Modifier.fillMaxSize())
                }
            }

            // Аккуратная декоративная строка-островок вверху макета
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(cs.onSurface.copy(alpha = 0.16f)),
            )
        }
    }
}

private fun seg(t: Float, start: Float, end: Float): Float =
    ((t - start) / (end - start)).coerceIn(0f, 1f)

private fun easeOut(t: Float, start: Float, end: Float): Float =
    SmoothOut.transform(seg(t, start, end))

private fun lerpF(a: Float, b: Float, f: Float): Float = a + (b - a) * f

private fun pulseDip(t: Float, center: Float, halfWidth: Float): Float {
    val d = kotlin.math.abs(t - center) / halfWidth
    return if (d >= 1f) 0f else (1f - d) * (1f - d)
}

/**
 * Страница 1 — динамический показ создания записи в «ОТГРУЗКА НА ЭКСПОРТ» (без описательного текста).
 */
@Composable
private fun ExportCreationDemo(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "export_demo")
    val t by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "export_t",
    )

    val cs = MaterialTheme.colorScheme
    val fadeCycle = (1f - easeOut(t, 0.95f, 1f)) * easeOut(t, 0f, 0.04f)

    // Фазы: 0..0.22 нажатие на главном экране; 0.22..0.82 открыт диалог создания; 0.82..0.95 карточка в списке
    val homeTap = pulseDip(t, 0.16f, 0.055f)
    val homeGlow = if (t < 0.22f) (0.5f + 0.5f * sin(t * 28f)) else 0f
    val dialogOpen = easeOut(t, 0.21f, 0.30f) * (1f - easeOut(t, 0.79f, 0.85f))
    val listView = easeOut(t, 0.79f, 0.85f)

    val fBrand = easeOut(t, 0.33f, 0.38f)
    val fColor = easeOut(t, 0.40f, 0.45f)
    val fPlace = easeOut(t, 0.47f, 0.52f)
    val fPack = easeOut(t, 0.54f, 0.59f)
    val fTrans = easeOut(t, 0.61f, 0.66f)
    val fUnits = easeOut(t, 0.67f, 0.71f)
    val fTons = easeOut(t, 0.69f, 0.74f)
    val addTap = pulseDip(t, 0.765f, 0.045f)

    val cardSlide = easeOut(t, 0.82f, 0.90f)

    BoxWithConstraints(
        modifier = modifier
            .alpha(fadeCycle)
            .background(cs.background),
    ) {
        val w = maxWidth.value
        val h = maxHeight.value

        // Слой 1: Миниатюрный главный экран (исчезает под списком после сохранения)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha((1f - listView).coerceIn(0f, 1f))
                .padding(horizontal = (w * 0.06f).dp, vertical = (h * 0.065f).dp),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy((h * 0.018f).dp),
            ) {
                MiniHeaderBar()
                MiniShiftPill()
                MiniTrafficBar()
                Spacer(modifier = Modifier.height((h * 0.004f).dp))

                // Кнопка «ОТГРУЗКА НА ЭКСПОРТ» с мягким пульсом и нажатием
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((h * 0.09f).dp)
                        .scale(1f - homeTap * 0.06f),
                    shape = RoundedCornerShape(12.dp),
                    color = cs.primaryContainer,
                    border = BorderStroke(
                        width = (1.2f + homeGlow * 1.3f).dp,
                        color = cs.primary.copy(alpha = 0.35f + homeGlow * 0.55f),
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Icon(
                            painter = painterResource(R.drawable.ic_export),
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size((w * 0.068f).dp),
                        )
                        AutoScaledText(
                            text = "ОТГРУЗКА НА ЭКСПОРТ",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = (w * 0.036f).coerceIn(7f, 11f).sp,
                            ),
                            color = cs.onPrimaryContainer,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                repeat(4) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((h * 0.072f).dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(cs.surfaceContainerHigh.copy(alpha = 0.72f)),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    repeat(2) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height((h * 0.068f).dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(cs.surfaceContainer.copy(alpha = 0.9f)),
                        )
                    }
                }
            }
        }

        // Слой 2: Экран раздела с появившейся готовой карточкой записи
        if (listView > 0.01f) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(listView)
                    .padding(horizontal = (w * 0.06f).dp, vertical = (h * 0.07f).dp),
                verticalArrangement = Arrangement.spacedBy((h * 0.018f).dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(cs.surfaceContainerHigh),
                    )
                    AutoScaledText(
                        text = "ОТГРУЗКА НА ЭКСПОРТ",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = (w * 0.036f).coerceIn(7f, 11f).sp,
                        ),
                        color = cs.onSurface,
                        maxLines = 1,
                    )
                }

                Spacer(modifier = Modifier.height((h * 0.01f).dp))

                // Свежесохранённая карточка (1:1 со стилем приложения)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationY = (1f - cardSlide) * 44f
                            scaleX = lerpF(0.92f, 1f, cardSlide)
                            scaleY = lerpF(0.92f, 1f, cardSlide)
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = cs.surfaceContainerHigh,
                    border = BorderStroke(1.2.dp, cs.primary.copy(alpha = 0.55f * cardSlide)),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        AutoScaledText(
                            text = "16:16:16 · 10 · 690 т",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = (w * 0.044f).coerceIn(8f, 13f).sp,
                            ),
                            color = cs.onSurface,
                            maxLines = 1,
                        )
                        AutoScaledText(
                            text = "КРАСНЫЙ · 18 ПУТЬ · 1 ТРАФ · ПОЛУВАГОН",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = (w * 0.028f).coerceIn(6f, 9f).sp,
                            ),
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }

                // Зелёный/primary бейдж подтверждения (иконка галочки, без текста!)
                if (cardSlide > 0.35f) {
                    val ckAlpha = seg(cardSlide, 0.35f, 0.9f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = (h * 0.02f).dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            modifier = Modifier
                                .size((w * 0.16f).coerceIn(30f, 44f).dp)
                                .scale(lerpF(0.6f, 1f, SmoothOut.transform(ckAlpha))),
                            shape = CircleShape,
                            color = cs.primaryContainer,
                            border = BorderStroke(1.5.dp, cs.primary),
                        ) {
                            CheckmarkIcon(tint = cs.primary, modifier = Modifier.padding(7.dp))
                        }
                    }
                }
            }
        }

        // Слой 3: Мини-диалог «ОТГРУЗКА НА ЭКСПОРТ» (сетка 3+4)
        if (dialogOpen > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f * dialogOpen))
                    .padding(horizontal = (w * 0.055f).dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = dialogOpen
                            scaleX = lerpF(0.88f, 1f, dialogOpen)
                            scaleY = lerpF(0.88f, 1f, dialogOpen)
                        },
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfaceContainerHigh,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.7f)),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        AutoScaledText(
                            text = "ОТГРУЗКА НА ЭКСПОРТ",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = (w * 0.036f).coerceIn(7f, 11f).sp,
                            ),
                            color = cs.onSurface,
                            maxLines = 1,
                        )

                        // Ряд 1: 3 поля (марка, цвет, площадка)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            MiniFieldBox(
                                label = "марка",
                                value = "16:16:16",
                                fill = fBrand,
                                modifier = Modifier.weight(1f),
                            )
                            MiniFieldBox(
                                label = "цвет",
                                value = "Красный",
                                fill = fColor,
                                modifier = Modifier.weight(1f),
                            )
                            MiniFieldBox(
                                label = "площадка",
                                value = "18 путь",
                                fill = fPlace,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // Ряд 2: 4 поля (тара, транспорт, ед., тонн)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            MiniFieldBox(
                                label = "тара",
                                value = "1 траф",
                                fill = fPack,
                                modifier = Modifier.weight(1f),
                            )
                            MiniFieldBox(
                                label = "трансп.",
                                value = "полувагон ВИП",
                                fill = fTrans,
                                modifier = Modifier.weight(1.55f),
                            )
                            MiniFieldBox(
                                label = "ед.",
                                value = "10",
                                fill = fUnits,
                                modifier = Modifier.weight(0.68f),
                            )
                            MiniFieldBox(
                                label = "тонн",
                                value = "690",
                                fill = fTons,
                                highlightAuto = true,
                                modifier = Modifier.weight(0.82f),
                            )
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        // Кнопка «ДОБАВИТЬ»
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((h * 0.068f).dp)
                                .scale(1f - addTap * 0.06f),
                            shape = RoundedCornerShape(10.dp),
                            color = cs.primary,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                AutoScaledText(
                                    text = "ДОБАВИТЬ",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = (w * 0.036f).coerceIn(7f, 11f).sp,
                                    ),
                                    color = cs.onPrimary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Плавающий указатель касания с волной клика
        val pointerState = exportPointer(t)
        if (pointerState.alpha > 0.01f) {
            TouchPointer(
                xFraction = pointerState.x,
                yFraction = pointerState.y,
                tap = pointerState.tap,
                alpha = pointerState.alpha,
                stageW = maxWidth,
                stageH = maxHeight,
            )
        }
    }
}

private data class PointerKeyframe(val x: Float, val y: Float, val tap: Float, val alpha: Float)

private fun exportPointer(t: Float): PointerKeyframe {
    val stops = listOf(
        0.04f to Offset(0.50f, 0.56f),
        0.15f to Offset(0.52f, 0.34f), // кнопка «ОТГРУЗКА НА ЭКСПОРТ»
        0.22f to Offset(0.52f, 0.34f),
        0.34f to Offset(0.22f, 0.44f), // марка
        0.41f to Offset(0.50f, 0.44f), // цвет
        0.48f to Offset(0.78f, 0.44f), // площадка
        0.55f to Offset(0.19f, 0.52f), // тара
        0.62f to Offset(0.45f, 0.52f), // транспорт
        0.68f to Offset(0.68f, 0.52f), // ед.
        0.76f to Offset(0.50f, 0.60f), // ДОБАВИТЬ
        0.82f to Offset(0.50f, 0.60f),
    )
    val pos = interpolateStops(t, stops)
    val alpha = easeOut(t, 0.04f, 0.10f) * (1f - easeOut(t, 0.79f, 0.84f))
    val tap = maxOf(
        pulseDip(t, 0.16f, 0.04f),
        pulseDip(t, 0.35f, 0.028f),
        pulseDip(t, 0.42f, 0.028f),
        pulseDip(t, 0.49f, 0.028f),
        pulseDip(t, 0.56f, 0.028f),
        pulseDip(t, 0.63f, 0.028f),
        pulseDip(t, 0.69f, 0.028f),
        pulseDip(t, 0.765f, 0.036f),
    )
    return PointerKeyframe(pos.x, pos.y, tap, alpha)
}

/**
 * Страница 2 — динамический показ работы кнопки «ПОДЕЛИТЬСЯ» (генерация PNG A4 + системное меню отправки).
 */
@Composable
private fun ShareReportDemo(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "share_demo")
    val t by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "share_t",
    )

    val cs = MaterialTheme.colorScheme
    val fadeCycle = (1f - easeOut(t, 0.94f, 1f)) * easeOut(t, 0f, 0.04f)

    // Фазы: 0..0.24 тап по «ПОДЕЛИТЬСЯ»; 0.24..0.52 генерация A4 PNG; 0.50..0.94 системное меню отправки
    val shareTap = pulseDip(t, 0.19f, 0.055f)
    val shareGlow = if (t < 0.26f) (0.5f + 0.5f * sin(t * 28f)) else 0f
    val docEnter = easeOut(t, 0.24f, 0.36f)
    val docDraw = easeOut(t, 0.30f, 0.50f)
    val scanY = seg(t, 0.30f, 0.50f)
    val pngBadge = easeOut(t, 0.44f, 0.53f)
    val sheetUp = easeOut(t, 0.52f, 0.64f)
    val appTap = pulseDip(t, 0.78f, 0.05f)
    val sentOk = easeOut(t, 0.80f, 0.89f)

    BoxWithConstraints(
        modifier = modifier
            .alpha(fadeCycle)
            .background(cs.background),
    ) {
        val w = maxWidth.value
        val h = maxHeight.value

        // Слой 1: Миниатюрный главный экран с акцентом на нижней правой кнопке «ПОДЕЛИТЬСЯ»
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = (w * 0.06f).dp, vertical = (h * 0.065f).dp),
            verticalArrangement = Arrangement.spacedBy((h * 0.018f).dp),
        ) {
            MiniHeaderBar()
            MiniShiftPill()
            MiniTrafficBar()
            repeat(5) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((h * 0.07f).dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(cs.surfaceContainerHigh.copy(alpha = 0.65f)),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height((h * 0.074f).dp),
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceContainerHigh,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        AutoScaledText(
                            text = "НАСТРОЙКИ",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = (w * 0.032f).coerceIn(6.5f, 10f).sp,
                            ),
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height((h * 0.074f).dp)
                        .scale(1f - shareTap * 0.08f),
                    shape = RoundedCornerShape(12.dp),
                    color = cs.primaryContainer,
                    border = BorderStroke(
                        width = (1.2f + shareGlow * 1.3f).dp,
                        color = cs.primary.copy(alpha = 0.4f + shareGlow * 0.55f),
                    ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        AutoScaledText(
                            text = "ПОДЕЛИТЬСЯ",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = (w * 0.032f).coerceIn(6.5f, 10f).sp,
                            ),
                            color = cs.onPrimaryContainer,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Слой 2: Затемнение + лист отчёта PNG формата A4, который «отрисовывается» на глазах
        if (docEnter > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.46f * docEnter)),
            ) {
                val liftForSheet = lerpF(0f, -h * 0.14f, sheetUp)
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .graphicsLayer {
                            alpha = docEnter
                            translationY = (1f - docEnter) * 90f + liftForSheet * 2.1f
                            scaleX = lerpF(0.84f, 0.98f, docEnter) * lerpF(1f, 0.80f, sheetUp)
                            scaleY = lerpF(0.84f, 0.98f, docEnter) * lerpF(1f, 0.80f, sheetUp)
                        },
                ) {
                    Surface(
                        modifier = Modifier
                            .width((w * 0.72f).dp)
                            .aspectRatio(0.707f)
                            .shadow(14.dp, RoundedCornerShape(10.dp)),
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFDDE3EC)),
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // Фирменная тёмно-синяя полоса вверху A4-листа
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .background(Color(0xFF1B4B7A)),
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        AutoScaledText(
                                            text = "ЖУРНАЛ",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = (w * 0.044f).coerceIn(8f, 13f).sp,
                                            ),
                                            color = Color(0xFF14181F),
                                            maxLines = 1,
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(20.dp),
                                            color = Color(0xFFEAF1FA),
                                            border = BorderStroke(0.6.dp, Color(0xFFBFD1E8)),
                                        ) {
                                            AutoScaledText(
                                                text = "24/25.12.2026",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = (w * 0.022f).coerceIn(5.5f, 7.5f).sp,
                                                ),
                                                color = Color(0xFF1B4B7A),
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp),
                                            )
                                        }
                                    }

                                    // Разделитель «прорисовывается» слева направо
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(docDraw.coerceAtLeast(0.05f))
                                            .height(1.5.dp)
                                            .background(Color(0xFF1B4B7A)),
                                    )

                                    Spacer(modifier = Modifier.height(2.dp))

                                    // Карточки разделов проявляются последовательно
                                    ReportSectionPreviewRow(
                                        visible = seg(docDraw, 0.15f, 0.45f),
                                        accent = Color(0xFF1B4B7A),
                                    )
                                    ReportSectionPreviewRow(
                                        visible = seg(docDraw, 0.42f, 0.72f),
                                        accent = Color(0xFF2D6A4F),
                                    )
                                    ReportSectionPreviewRow(
                                        visible = seg(docDraw, 0.66f, 0.96f),
                                        accent = Color(0xFF5C6BC0),
                                    )
                                }
                            }

                            // Скан-полоса рендера PNG
                            if (scanY in 0.01f..0.99f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(18.dp)
                                        .offset(y = ((w * 0.72f / 0.707f) * scanY).dp)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color.Transparent,
                                                    Color(0xFF1B4B7A).copy(alpha = 0.18f),
                                                    Color.Transparent,
                                                ),
                                            ),
                                        ),
                                )
                            }
                        }
                    }

                    // Бейдж «PNG» в правом верхнем углу листа
                    if (pngBadge > 0.02f) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 8.dp, y = (-8).dp)
                                .scale(lerpF(0.4f, 1f, pngBadge)),
                            shape = RoundedCornerShape(8.dp),
                            color = cs.primary,
                            shadowElevation = 4.dp,
                        ) {
                            AutoScaledText(
                                text = "PNG",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (w * 0.029f).coerceIn(6.5f, 9f).sp,
                                ),
                                color = cs.onPrimary,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }

        // Слой 3: Системное меню отправки (bottom sheet) с иконками получателей и отметкой отправки
        if (sheetUp > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = (1f - sheetUp) * 260f
                    },
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    color = cs.surfaceContainerHigh,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.6f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(28.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(cs.outlineVariant),
                        )

                        // 4 анимированных получателя (иконки без текста!)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            val colors = listOf(
                                cs.primaryContainer to cs.onPrimaryContainer,
                                cs.secondaryContainer to cs.onSecondaryContainer,
                                cs.tertiaryContainer to cs.onTertiaryContainer,
                                cs.surfaceContainerHighest to cs.onSurfaceVariant,
                            )
                            colors.forEachIndexed { idx, (bg, fg) ->
                                val pop = easeOut(t, 0.58f + idx * 0.04f, 0.68f + idx * 0.04f)
                                val isTarget = idx == 0
                                val tapped = if (isTarget) appTap else 0f
                                Surface(
                                    modifier = Modifier
                                        .size((w * 0.14f).coerceIn(28f, 38f).dp)
                                        .scale(pop * (1f - tapped * 0.14f)),
                                    shape = CircleShape,
                                    color = if (isTarget && sentOk > 0.3f) cs.primary else bg,
                                    border = if (isTarget) BorderStroke(1.5.dp, cs.primary.copy(alpha = 0.65f)) else null,
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (isTarget && sentOk > 0.35f) {
                                            CheckmarkIcon(tint = cs.onPrimary, modifier = Modifier.padding(6.dp))
                                        } else {
                                            ShareGlyphIcon(
                                                variant = idx,
                                                tint = fg,
                                                modifier = Modifier.size((w * 0.068f).coerceIn(13f, 19f).dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Строка-заглушка действий внизу шторки отправки
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            repeat(2) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(10.dp)
                                        .clip(CircleShape)
                                        .background(cs.outlineVariant.copy(alpha = 0.45f)),
                                )
                            }
                        }
                    }
                }
            }
        }

        val ptr = sharePointer(t)
        if (ptr.alpha > 0.01f) {
            TouchPointer(
                xFraction = ptr.x,
                yFraction = ptr.y,
                tap = ptr.tap,
                alpha = ptr.alpha,
                stageW = maxWidth,
                stageH = maxHeight,
            )
        }
    }
}

private fun sharePointer(t: Float): PointerKeyframe {
    val stops = listOf(
        0.04f to Offset(0.55f, 0.72f),
        0.18f to Offset(0.73f, 0.90f), // кнопка «ПОДЕЛИТЬСЯ»
        0.25f to Offset(0.73f, 0.90f),
        0.65f to Offset(0.20f, 0.85f), // первый получатель в меню отправки
        0.82f to Offset(0.20f, 0.85f),
    )
    val pos = interpolateStops(t, stops)
    val alpha = (easeOut(t, 0.04f, 0.10f) * (1f - easeOut(t, 0.25f, 0.30f))) +
        (easeOut(t, 0.63f, 0.69f) * (1f - easeOut(t, 0.83f, 0.88f)))
    val tap = maxOf(
        pulseDip(t, 0.19f, 0.048f),
        pulseDip(t, 0.78f, 0.044f),
    )
    return PointerKeyframe(pos.x, pos.y, tap, alpha.coerceIn(0f, 1f))
}

private fun interpolateStops(t: Float, stops: List<Pair<Float, Offset>>): Offset {
    if (t <= stops.first().first) return stops.first().second
    for (i in 0 until stops.lastIndex) {
        val (t0, p0) = stops[i]
        val (t1, p1) = stops[i + 1]
        if (t <= t1) {
            val f = SmoothOut.transform(((t - t0) / (t1 - t0)).coerceIn(0f, 1f))
            return Offset(lerpF(p0.x, p1.x, f), lerpF(p0.y, p1.y, f))
        }
    }
    return stops.last().second
}

@Composable
private fun MiniHeaderBar() {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.38f)
                .height(8.dp)
                .clip(CircleShape)
                .background(cs.onSurface.copy(alpha = 0.8f)),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.68f)
                .height(4.dp)
                .clip(CircleShape)
                .background(cs.onSurfaceVariant.copy(alpha = 0.45f)),
        )
    }
}

@Composable
private fun MiniShiftPill() {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp),
        shape = RoundedCornerShape(10.dp),
        color = cs.surfaceContainerHigh,
        border = BorderStroke(0.8.dp, cs.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.45f)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(cs.onSurfaceVariant.copy(alpha = 0.6f)),
            )
            Box(
                modifier = Modifier
                    .width(26.dp)
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(cs.primaryContainer),
            )
        }
    }
}

@Composable
private fun MiniTrafficBar() {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(11.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(cs.surfaceContainerHigh.copy(alpha = 0.85f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat(4) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(cs.primary.copy(alpha = 0.55f)),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(cs.surfaceContainerHigh.copy(alpha = 0.65f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                repeat(2) {
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(cs.secondary.copy(alpha = 0.6f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniFieldBox(
    label: String,
    value: String,
    fill: Float,
    modifier: Modifier = Modifier,
    highlightAuto: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val filled = fill > 0.2f
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        AutoScaledText(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 6.sp),
            color = cs.onSurfaceVariant,
            maxLines = 1,
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .scale(1f + if (fill in 0.2f..0.7f) (0.06f * sin(fill * PI.toFloat())) else 0f),
            shape = RoundedCornerShape(6.dp),
            color = when {
                filled && highlightAuto -> cs.tertiaryContainer
                filled -> cs.primaryContainer
                else -> cs.surfaceContainerLowest
            },
            border = BorderStroke(
                width = if (filled) 1.dp else 0.7.dp,
                color = if (filled) (if (highlightAuto) cs.tertiary else cs.primary).copy(alpha = 0.75f)
                else cs.outlineVariant.copy(alpha = 0.7f),
            ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (filled) {
                    AutoScaledText(
                        text = value,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 6.2.sp,
                        ),
                        color = if (highlightAuto) cs.onTertiaryContainer else cs.onPrimaryContainer,
                        maxLines = 1,
                        modifier = Modifier.alpha(seg(fill, 0.2f, 0.75f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReportSectionPreviewRow(visible: Float, accent: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(visible)
            .graphicsLayer { translationX = (1f - visible) * -10f },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(4.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.85f)),
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp),
            shape = RoundedCornerShape(4.dp),
            color = Color(0xFFF4F7FB),
            border = BorderStroke(0.6.dp, Color(0xFFDDE3EC)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 5.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1F2A38).copy(alpha = 0.72f)),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .height(2.5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF6A788A).copy(alpha = 0.45f)),
                )
            }
        }
    }
}

@Composable
private fun TouchPointer(
    xFraction: Float,
    yFraction: Float,
    tap: Float,
    alpha: Float,
    stageW: Dp,
    stageH: Dp,
) {
    val cs = MaterialTheme.colorScheme
    val cx = stageW * xFraction
    val cy = stageH * yFraction
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .alpha(alpha),
    ) {
        val px = cx.toPx()
        val py = cy.toPx()
        val baseR = 11.dp.toPx()
        if (tap > 0.02f) {
            val rippleR = baseR * (1f + (1f - tap) * 2.2f)
            drawCircle(
                color = cs.primary.copy(alpha = tap * 0.48f),
                radius = rippleR,
                center = Offset(px, py),
                style = Stroke(width = 2.dp.toPx()),
            )
            drawCircle(
                color = cs.primary.copy(alpha = tap * 0.18f),
                radius = rippleR * 0.75f,
                center = Offset(px, py),
            )
        }
        val dotR = baseR * (1f - tap * 0.22f)
        drawCircle(
            color = cs.primary.copy(alpha = 0.90f),
            radius = dotR,
            center = Offset(px, py),
        )
        drawCircle(
            color = Color.White,
            radius = dotR * 0.48f,
            center = Offset(px, py),
        )
    }
}

@Composable
private fun CheckmarkIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val path = Path().apply {
            moveTo(size.width * 0.20f, size.height * 0.54f)
            lineTo(size.width * 0.42f, size.height * 0.75f)
            lineTo(size.width * 0.82f, size.height * 0.28f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun ShareGlyphIcon(variant: Int, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        when (variant % 4) {
            0 -> {
                // Самолётик отправки
                val p = Path().apply {
                    moveTo(w * 0.12f, h * 0.48f)
                    lineTo(w * 0.88f, h * 0.16f)
                    lineTo(w * 0.62f, h * 0.86f)
                    lineTo(w * 0.44f, h * 0.56f)
                    close()
                }
                drawPath(p, tint, style = stroke)
            }
            1 -> {
                // Диалог / мессенджер
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.14f, h * 0.20f),
                    size = Size(w * 0.72f, h * 0.52f),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = stroke,
                )
                drawLine(tint, Offset(w * 0.30f, h * 0.72f), Offset(w * 0.20f, h * 0.86f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
            }
            2 -> {
                // Почта
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.12f, h * 0.24f),
                    size = Size(w * 0.76f, h * 0.52f),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    style = stroke,
                )
                val p = Path().apply {
                    moveTo(w * 0.14f, h * 0.28f)
                    lineTo(w * 0.50f, h * 0.54f)
                    lineTo(w * 0.86f, h * 0.28f)
                }
                drawPath(p, tint, style = stroke)
            }
            else -> {
                // Три точки / ещё
                for (i in -1..1) {
                    drawCircle(
                        color = tint,
                        radius = w * 0.08f,
                        center = Offset(w * (0.5f + i * 0.26f), h * 0.5f),
                    )
                }
            }
        }
    }
}

/**
 * Страница 3 — прикрепление фото документа (ТТН) к записи и просмотр из карточки.
 * Фото живёт только внутри приложения и не попадает в PNG-отчёт.
 */
@Composable
private fun DocumentDemo(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "document_demo")
    val t by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "document_t",
    )
    val cs = MaterialTheme.colorScheme
    val fadeCycle = (1f - easeOut(t, 0.95f, 1f)) * easeOut(t, 0f, 0.04f)

    val dialogOpen = easeOut(t, 0.02f, 0.10f) * (1f - easeOut(t, 0.44f, 0.50f))
    val addTap = pulseDip(t, 0.18f, 0.045f)
    val addGlow = if (t < 0.22f) (0.4f + 0.6f * sin(t * 26f)) else 0f
    val pickerOpen = easeOut(t, 0.22f, 0.30f) * (1f - easeOut(t, 0.40f, 0.45f))
    val thumbTap = pulseDip(t, 0.36f, 0.05f)
    val thumbIn = easeOut(t, 0.30f, 0.36f) * (1f - easeOut(t, 0.38f, 0.42f))
    val docAttached = easeOut(t, 0.36f, 0.42f)
    val listView = easeOut(t, 0.50f, 0.56f)
    val cardTap = pulseDip(t, 0.62f, 0.04f)
    val viewerOpen = easeOut(t, 0.64f, 0.70f) * (1f - easeOut(t, 0.88f, 0.94f))
    val shareTap = pulseDip(t, 0.80f, 0.04f)
    val shareSheet = easeOut(t, 0.82f, 0.88f) * (1f - easeOut(t, 0.93f, 0.97f))

    BoxWithConstraints(
        modifier = modifier
            .alpha(fadeCycle)
            .background(cs.background),
    ) {
        val w = maxWidth.value
        val h = maxHeight.value
        val pad = (w * 0.055f).dp

        // Мини-главный экран под диалогом
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha((1f - listView).coerceIn(0f, 1f))
                .padding(horizontal = pad, vertical = (h * 0.06f).dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy((h * 0.02f).dp)) {
                MiniHeaderBar()
                MiniShiftPill()
                MiniTrafficBar()
            }
        }

        // Диалог новой записи с кнопкой документа справа сверху
        if (dialogOpen > 0.01f) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = (w * 0.035f).dp)
                    .alpha(dialogOpen)
                    .scale(lerpF(0.94f, 1f, dialogOpen)),
                shape = RoundedCornerShape(16.dp),
                color = cs.surfaceContainerLow,
                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.7f)),
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width((w * 0.30f).dp)
                                .height(18.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(cs.surfaceContainerHigh),
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        // Кнопка «добавить документ» — справа сверху, круглая контурная
                        Box(
                            modifier = Modifier
                                .size((w * 0.105f).dp)
                                .scale(1f - addTap * 0.16f)
                                .clip(CircleShape)
                                .background(cs.surface)
                                .border(
                                    width = (1f + addGlow * 1.4f).dp,
                                    color = cs.primary.copy(alpha = 0.45f + addGlow * 0.5f),
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.material3.Icon(
                                painter = painterResource(
                                    if (docAttached > 0.5f) R.drawable.ic_document else R.drawable.ic_document_add,
                                ),
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size((w * 0.062f).dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height((h * 0.014f).dp))
                    repeat(3) { i ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(if (i == 1) 0.72f else 0.94f)
                                .height(13.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(cs.surfaceContainerHigh.copy(alpha = 0.9f)),
                        )
                        Spacer(modifier = Modifier.height((h * 0.010f).dp))
                    }
                    Spacer(modifier = Modifier.height((h * 0.008f).dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(cs.primary.copy(alpha = 0.85f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width((w * 0.26f).dp)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(cs.onPrimary.copy(alpha = 0.85f)),
                        )
                    }
                }
            }
        }

        // Системный выбор фото: сетка миниатюр
        if (pickerOpen > 0.01f) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .alpha(pickerOpen),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                color = cs.surfaceContainerHigh,
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(34.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(cs.onSurface.copy(alpha = 0.2f)),
                    )
                    Spacer(modifier = Modifier.height((h * 0.016f).dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(3) { i ->
                            val isDoc = i == 0
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height((h * 0.16f).dp)
                                    .scale(if (isDoc) 1f - thumbTap * 0.10f else 1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isDoc) cs.surface else cs.surfaceContainerLow)
                                    .border(
                                        width = if (isDoc) (1f + thumbIn * 1.6f).dp else 1.dp,
                                        color = if (isDoc) cs.primary.copy(alpha = 0.5f + thumbIn * 0.5f) else cs.outlineVariant,
                                        shape = RoundedCornerShape(8.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isDoc) MiniDocumentPhoto(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(6.dp),
                                ) else Box(
                                    modifier = Modifier
                                        .fillMaxSize(0.55f)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(cs.outlineVariant.copy(alpha = 0.5f)),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Карточка записи: документ прикреплён, тап открывает просмотр
        if (listView > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha((listView * (1f - viewerOpen)).coerceIn(0f, 1f))
                    .padding(horizontal = pad, vertical = (h * 0.07f).dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy((h * 0.016f).dp)) {
                    MiniHeaderBar()
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .scale(1f - cardTap * 0.03f),
                        shape = RoundedCornerShape(12.dp),
                        color = cs.surfaceContainerLow,
                        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.6f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .width((w * 0.5f).dp)
                                        .height(9.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(cs.onSurface.copy(alpha = 0.55f)),
                                )
                                Spacer(modifier = Modifier.height(5.dp))
                                Box(
                                    modifier = Modifier
                                        .width((w * 0.34f).dp)
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(cs.onSurfaceVariant.copy(alpha = 0.5f)),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size((w * 0.085f).dp)
                                    .scale(if (cardTap > 0f) 1f + cardTap * 0.12f else 1f)
                                    .clip(CircleShape)
                                    .background(cs.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                androidx.compose.material3.Icon(
                                    painter = painterResource(R.drawable.ic_document),
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size((w * 0.05f).dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Полноэкранный просмотр документа с кнопкой «поделиться»
        if (viewerOpen > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(viewerOpen)
                    .background(cs.surfaceContainerLowest),
            ) {
                MiniDocumentPhoto(
                    modifier = Modifier
                        .fillMaxWidth(0.82f)
                        .fillMaxHeight(0.68f)
                        .align(Alignment.Center),
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size((w * 0.098f).dp)
                            .scale(if (shareTap > 0f) 1f - shareTap * 0.18f else 1f)
                            .clip(CircleShape)
                            .background(cs.primary.copy(alpha = 0.12f + shareTap * 0.25f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.Icon(
                            painter = painterResource(R.drawable.ic_share),
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size((w * 0.055f).dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size((w * 0.098f).dp)
                            .clip(CircleShape)
                            .background(cs.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = null,
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size((w * 0.05f).dp),
                        )
                    }
                }
                // Меню мессенджеров после нажатия «поделиться»
                if (shareSheet > 0.01f) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(0.9f)
                            .padding(bottom = 10.dp)
                            .alpha(shareSheet),
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfaceContainerHigh,
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            repeat(4) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height((h * 0.055f).dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(cs.surface),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Миниатюра фотографии документа (ТТН): белый лист с типографскими строками. */
@Composable
private fun MiniDocumentPhoto(
    modifier: Modifier = Modifier,
    rows: Int = 7,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = Color.White,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.8f)),
        shadowElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 7.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.62f)
                    .height(5.dp)
                    .background(Color(0xFF33404F).copy(alpha = 0.8f)),
            )
            Spacer(modifier = Modifier.height(1.dp))
            repeat(rows) { i ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (i % 3 == 2) 0.72f else 0.96f)
                        .height(2.5.dp)
                        .background(Color(0xFF5B6675).copy(alpha = 0.65f)),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.4f)
                    .height(2.5.dp)
                    .background(Color(0xFF5B6675).copy(alpha = 0.5f)),
            )
        }
    }
}

/**
 * Страница 4 — раздел «АНАЛИТИКА»: карточки статистики появляются сверху вниз,
 * переключатель «ЗА МЕСЯЦ / ЗА ГОД».
 */
@Composable
private fun AnalyticsDemo(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "analytics_demo")
    val t by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "analytics_t",
    )
    val cs = MaterialTheme.colorScheme
    val fadeCycle = (1f - easeOut(t, 0.96f, 1f)) * easeOut(t, 0f, 0.04f)

    val homeTap = pulseDip(t, 0.10f, 0.04f)
    val screenIn = easeOut(t, 0.13f, 0.20f)
    val yearTap = pulseDip(t, 0.46f, 0.035f)
    val toggleToYear = easeOut(t, 0.47f, 0.53f)
    val toggleToMonth = easeOut(t, 0.78f, 0.84f)

    BoxWithConstraints(
        modifier = modifier
            .alpha(fadeCycle)
            .background(cs.background),
    ) {
        val w = maxWidth.value
        val h = maxHeight.value
        val pad = (w * 0.055f).dp

        // Главный экран: внизу «НАСТРОЙКИ» и «АНАЛИТИКА», сверху справа круглая кнопка-поделиться
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha((1f - screenIn).coerceIn(0f, 1f))
                .padding(horizontal = pad, vertical = (h * 0.06f).dp),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width((w * 0.42f).dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(cs.onBackground.copy(alpha = 0.75f)),
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .size((w * 0.11f).dp)
                            .clip(CircleShape)
                            .border(1.dp, cs.primary.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.Icon(
                            painter = painterResource(R.drawable.ic_share),
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size((w * 0.058f).dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height((h * 0.075f).dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(cs.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width((w * 0.26f).dp)
                                .height(8.dp)
                                .background(cs.onSurfaceVariant.copy(alpha = 0.6f)),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height((h * 0.075f).dp)
                            .scale(1f - homeTap * 0.05f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(cs.primary.copy(alpha = 0.16f + homeTap * 0.3f))
                            .border(1.dp, cs.primary.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Icon(
                                painter = painterResource(R.drawable.ic_analytics),
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size((w * 0.055f).dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .width((w * 0.20f).dp)
                                    .height(8.dp)
                                    .background(cs.primary.copy(alpha = 0.85f)),
                            )
                        }
                    }
                }
            }
        }

        // Экран аналитики
        if (screenIn > 0.01f) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(screenIn)
                    .padding(horizontal = pad, vertical = (h * 0.055f).dp),
                verticalArrangement = Arrangement.spacedBy((h * 0.012f).dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width((w * 0.44f).dp)
                            .height(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(cs.onBackground.copy(alpha = 0.8f)),
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .size((w * 0.085f).dp)
                            .clip(CircleShape)
                            .background(cs.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = null,
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size((w * 0.042f).dp),
                        )
                    }
                }

                // Переключатель периода
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(cs.surfaceContainerHigh)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(20.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(cs.primary.copy(alpha = (1f - toggleToYear).coerceIn(0f, 1f))),
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(20.dp)
                            .scale(1f - yearTap * 0.06f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(cs.primary.copy(alpha = toggleToYear.coerceIn(0f, 1f))),
                    )
                }

                // Карточки статистики появляются сверху вниз
                val revealBase = if (toggleToYear > 0.5f) 0.54f else 0.20f
                val cardShift = toggleToYear.coerceIn(0f, 1f) * 0.02f - toggleToMonth.coerceIn(0f, 1f) * 0.02f
                repeat(4) { index ->
                    val appear = easeOut(t, revealBase + index * 0.05f + cardShift, revealBase + 0.06f + index * 0.05f + cardShift)
                    AnalyticsMiniCard(
                        appear = appear,
                        accent = listOf(
                            Color(0xFF8A8455),
                            Color(0xFF6C8FA6),
                            Color(0xFFB3AE6B),
                            Color(0xFFAD8B79),
                        )[index],
                        rows = 3 - (index % 2),
                        width = w,
                    )
                }
            }
        }
    }
}

@Composable
private fun AnalyticsMiniCard(
    appear: Float,
    accent: Color,
    rows: Int,
    width: Float,
) {
    val cs = MaterialTheme.colorScheme
    if (appear <= 0.01f) {
        Spacer(modifier = Modifier.height(0.dp))
        return
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(appear)
            .graphicsLayer { translationY = (1f - appear) * -18f },
        shape = RoundedCornerShape(12.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size((width * 0.022f).dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Box(
                    modifier = Modifier
                        .width((width * 0.30f).dp)
                        .height(7.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(cs.onSurface.copy(alpha = 0.6f)),
                )
            }
            repeat(rows) { i ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width((width * (0.16f + 0.05f * i)).dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(cs.onSurfaceVariant.copy(alpha = 0.45f)),
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .width((width * 0.10f).dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(accent.copy(alpha = 0.75f)),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(appear * (0.9f - i * 0.18f))
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accent.copy(alpha = 0.55f)),
                )
            }
        }
    }
}

/**
 * Страница 1 Highlight — новый главный экран «Пульт смены».
 *
 * Показывает то, что человек увидит сразу после установки: карточку смены с тонной
 * и заполняемостью чаши, шесть плиток разделов и нижнее меню, затем нажатие
 * «+ НОВАЯ ЗАПИСЬ» и лист выбора раздела.
 */
@Composable
private fun HomePultDemo(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "home_demo")
    val t by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "home_t",
    )
    val cs = MaterialTheme.colorScheme
    val fadeCycle = (1f - easeOut(t, 0.96f, 1f)) * easeOut(t, 0f, 0.04f)
    val heroIn = easeOut(t, 0.04f, 0.14f)
    val tonnesShown = 1677.37f * easeOut(t, 0.06f, 0.24f)
    val bowlShown = 0.54f * easeOut(t, 0.10f, 0.30f)
    val tileTap = pulseDip(t, 0.66f, 0.035f)
    val sectionIn = easeOut(t, 0.72f, 0.86f)

    val tiles = listOf(
        Triple("ОТГРУЗКА ЭКСПОРТ", R.drawable.ic_export, "3 записи · 412,5 т"),
        Triple("ОТГРУЗКА ПО РБ", R.drawable.ic_local_rb, "2 записи · 96,8 т"),
        Triple("ФАСОВКА НА ПЛОЩАДКИ", R.drawable.ic_packing, "1 запись · 41,2 т"),
        Triple("ТАРА", R.drawable.ic_tare, "остаток 1 240 шт"),
        Triple("СКЛАД КАЛИЯ", R.drawable.ic_warehouse, "54% · 1 677,37 т"),
        Triple("ПРОЧИЕ ПЕРЕМЕЩЕНИЯ", R.drawable.ic_transfer, "нет записей"),
    )

    BoxWithConstraints(
        modifier = modifier
            .alpha(fadeCycle)
            .background(cs.background),
    ) {
        val w = maxWidth.value
        val h = maxHeight.value
        val pad = (w * 0.05f).dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = pad, vertical = (h * 0.045f).dp),
            verticalArrangement = Arrangement.spacedBy((h * 0.012f).dp),
        ) {
            // Шапка
            Row(verticalAlignment = Alignment.CenterVertically) {
                AutoScaledText(
                    text = "ЖУРНАЛ",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.onBackground,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size((w * 0.09f).dp)
                        .clip(CircleShape)
                        .border(1.dp, cs.primary.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Icon(
                        painter = painterResource(R.drawable.ic_share),
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size((w * 0.05f).dp),
                    )
                }
            }

            // Карточка смены
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(heroIn)
                    .clip(RoundedCornerShape(14.dp))
                    .background(cs.primaryContainer)
                    .padding(horizontal = (w * 0.04f).dp, vertical = (h * 0.014f).dp),
                verticalArrangement = Arrangement.spacedBy((h * 0.005f).dp),
            ) {
                Text(
                    text = "СМЕНА «В» · НОЧЬ",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    fontWeight = FontWeight.Bold,
                    color = cs.onPrimaryContainer,
                    maxLines = 1,
                )
                Text(
                    text = "${(tonnesShown * 100).toInt() / 100f}".replace('.', ',') + " т",
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                    fontWeight = FontWeight.Bold,
                    color = cs.onPrimaryContainer,
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(cs.onPrimaryContainer.copy(alpha = 0.18f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(bowlShown.coerceIn(0f, 1f))
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFC19A8B)),
                    )
                }
                Text(
                    text = "чаша ${(bowlShown * 100).toInt()}% · 3D →",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp),
                    color = cs.onPrimaryContainer,
                    maxLines = 1,
                )
            }

            // Плитки 2 в ряд: появляются по очереди
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy((h * 0.010f).dp, Alignment.CenterVertically),
            ) {
                (0 until 3).forEach { rowIndex ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy((w * 0.03f).dp),
                    ) {
                        (0 until 2).forEach { colIndex ->
                            val index = rowIndex * 2 + colIndex
                            val appear = easeOut(t, 0.16f + index * 0.055f, 0.26f + index * 0.055f)
                            val (title, iconRes, subtitle) = tiles[index]
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .alpha(appear)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(cs.surfaceContainerLow)
                                    .border(1.dp, cs.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = (w * 0.02f).dp, vertical = (h * 0.008f).dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size((w * 0.11f).dp)
                                        .clip(CircleShape)
                                        .background(cs.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    androidx.compose.material3.Icon(
                                        painter = painterResource(iconRes),
                                        contentDescription = null,
                                        tint = cs.primary,
                                        modifier = Modifier.size((w * 0.06f).dp),
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 6.5.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 6.sp),
                                    color = cs.primary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Нижнее меню
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(cs.surface)
                    .padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(
                    "ГЛАВНАЯ" to R.drawable.ic_tile_journal,
                    "АРХИВ" to R.drawable.ic_archive,
                    "АНАЛИТИКА" to R.drawable.ic_analytics,
                    "НАСТРОЙКИ" to R.drawable.ic_settings,
                ).forEachIndexed { index, (label, icon) ->
                    val active = index == 0
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .width((w * 0.12f).dp)
                                .height((h * 0.026f).dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) cs.primaryContainer else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.material3.Icon(
                                painter = painterResource(icon),
                                contentDescription = null,
                                tint = if (active) cs.primary else cs.onSurfaceVariant,
                                modifier = Modifier.size((w * 0.05f).dp),
                            )
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 5.5.sp),
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) cs.primary else cs.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Нажатие на плитку раздела и переход в него
        if (sectionIn > 0f) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(sectionIn)
                    .background(cs.background)
                    .padding(horizontal = (w * 0.05f).dp, vertical = (h * 0.05f).dp),
                verticalArrangement = Arrangement.spacedBy((h * 0.012f).dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = null,
                        tint = cs.onSurface,
                        modifier = Modifier.size((w * 0.06f).dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "ОТГРУЗКА НА ЭКСПОРТ",
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 9.sp),
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        maxLines = 1,
                    )
                }
                Text(
                    text = "марка, цвет, место, тара, транспорт и тонны",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 6.5.sp),
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                )
                repeat(3) { index ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(easeOut(t, 0.76f + index * 0.035f, 0.84f + index * 0.035f))
                            .clip(RoundedCornerShape(10.dp))
                            .background(cs.surfaceContainerLow)
                            .padding(horizontal = (w * 0.035f).dp, vertical = (h * 0.012f).dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width((w * 0.09f).dp)
                                .height(7.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(cs.onSurface.copy(alpha = 0.35f)),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .width((w * (0.34f - index * 0.05f)).dp)
                                .height(7.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(cs.onSurface.copy(alpha = 0.18f)),
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((h * 0.055f).dp)
                        .clip(CircleShape)
                        .background(cs.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "ДОБАВИТЬ",
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 9.sp),
                        fontWeight = FontWeight.Bold,
                        color = cs.onPrimary,
                        maxLines = 1,
                    )
                }
            }
        }

        // Пульсирующее нажатие по первой плитке перед открытием раздела
        if (tileTap > 0f && sectionIn == 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(tileTap * 0.10f)
                    .background(cs.primary),
            ) {}
        }
    }
}

/**
 * Страница 3 Highlight — 3D-рендер заполняемости склада хлористого калия.
 *
 * Показывает то же, что открывается по тапу на карточку чаши: чаша заполняется,
 * процент набирается, подпись печатается по буквам.
 */
@Composable
private fun FillRenderDemo(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "fill_demo")
    val t by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "fill_t",
    )
    val cs = MaterialTheme.colorScheme
    val fadeCycle = (1f - easeOut(t, 0.96f, 1f)) * easeOut(t, 0f, 0.04f)
    val level = 0.54f * easeOut(t, 0.10f, 0.55f)
    val typed = easeOut(t, 0.58f, 0.78f)
    val caption = "заполнение большой чаши на конец смены"
    val captionShown = caption.substring(0, (caption.length * typed).toInt().coerceIn(0, caption.length))
    val ice = Color(0xFFD8E6F3)
    val iceSide = Color(0xFFB9D0E4)
    val ink = Color(0xFF8FE6F5)

    BoxWithConstraints(
        modifier = modifier
            .alpha(fadeCycle)
            .background(Color.Black),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.46f
            val s = minOf(w * 0.62f, h * 0.66f)

            fun point(x: Float, y: Float, z: Float): Offset {
                return Offset(cx + (x - y) * 0.866f * s, cy + (x + y) * 0.5f * s - z * s * 0.62f)
            }

            val foot = listOf(
                0.0f to 0.0f,
                1.0f to 0.0f,
                1.0f to 0.62f,
                0.42f to 0.62f,
                0.42f to 0.36f,
                0.0f to 0.36f,
            )

            // пол
            val floor = Path().apply {
                val p = point(foot[0].first, foot[0].second, 0f)
                moveTo(p.x, p.y)
                foot.drop(1).forEach { (x, y) ->
                    val q = point(x, y, 0f)
                    lineTo(q.x, q.y)
                }
                close()
            }
            drawPath(floor, Color(0xFF08141A))
            drawPath(floor, ink.copy(alpha = 0.4f), style = Stroke(width = 1.2f))

            // продукт
            listOf(1 to 2, 2 to 3, 0 to 1).forEach { (a, b) ->
                val (x1, y1) = foot[a]
                val (x2, y2) = foot[b]
                val quad = Path().apply {
                    val p1 = point(x1, y1, 0f)
                    val p2 = point(x2, y2, 0f)
                    val p3 = point(x2, y2, level)
                    val p4 = point(x1, y1, level)
                    moveTo(p1.x, p1.y)
                    lineTo(p2.x, p2.y)
                    lineTo(p3.x, p3.y)
                    lineTo(p4.x, p4.y)
                    close()
                }
                drawPath(quad, iceSide)
            }
            if (level > 0.01f) {
                val top = Path().apply {
                    val p = point(foot[0].first, foot[0].second, level)
                    moveTo(p.x, p.y)
                    foot.drop(1).forEach { (x, y) ->
                        val q = point(x, y, level)
                        lineTo(q.x, q.y)
                    }
                    close()
                }
                drawPath(top, ice)
                drawPath(top, ink.copy(alpha = 0.7f), style = Stroke(width = 1.4f))
            }

            // внешние стены
            listOf(3 to 4, 4 to 5, 5 to 0).forEach { (a, b) ->
                val (x1, y1) = foot[a]
                val (x2, y2) = foot[b]
                val wall = Path().apply {
                    val p1 = point(x1, y1, 0f)
                    val p2 = point(x2, y2, 0f)
                    val p3 = point(x2, y2, 1f)
                    val p4 = point(x1, y1, 1f)
                    moveTo(p1.x, p1.y)
                    lineTo(p2.x, p2.y)
                    lineTo(p3.x, p3.y)
                    lineTo(p4.x, p4.y)
                    close()
                }
                drawPath(wall, Color(0xFF0E2A33).copy(alpha = 0.9f))
                drawLine(ink, point(x1, y1, 1f), point(x2, y2, 1f), strokeWidth = 2.2f)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = (maxHeight.value * 0.06f).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "СКЛАД ХЛОРИСТОГО КАЛИЯ",
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 9.sp),
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                text = "Смена «В» · 31.12.2026",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp),
                color = Color(0xFF4FB6D6),
                maxLines = 1,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = (maxHeight.value * 0.06f).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "${(level * 100).toInt()}%",
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp),
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
            )
            Text(
                text = captionShown,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp),
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                text = "(1 677,37 т)",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp),
                color = ice,
                maxLines = 1,
            )
        }
    }
}
