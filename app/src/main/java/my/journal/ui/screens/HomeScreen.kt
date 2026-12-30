package my.journal.ui.screens

import android.content.res.Configuration
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlinx.coroutines.delay
import my.journal.R
import my.journal.data.RecordsStore
import my.journal.model.AppScreen
import my.journal.model.MainSections
import my.journal.model.ShiftInfo
import my.journal.model.ShiftSchedule
import my.journal.ui.components.AutoScaledText
import my.journal.ui.components.OpposingTrafficAnimation
import my.journal.ui.components.UpdateCheckNotice
import my.journal.ui.components.WavyProgressBar
import my.journal.ui.components.rememberHaptics
import my.journal.ui.theme.LocalUiScale
import my.journal.update.UpdateController
import my.journal.update.UpdateState

private val RU_LOCALE = Locale("ru", "BY")

@Composable
fun HomeScreen(
    animationsEnabled: Boolean,
    store: RecordsStore,
    onNavigate: (AppScreen) -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val onArchiveCurrentShift: (ShiftInfo) -> Unit = { info ->
        val (count, replaced) = store.archiveCurrentShift(info)
        val msg = when {
            count <= 0 -> "Нет активных записей за текущую смену"
            replaced -> "Запись в архиве обновлена (${info.shiftTitle}, записей: $count)"
            else -> "${info.shiftTitle} сохранена в архив (записей: $count)"
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Живая текущая дата и смена (автообновление каждые 15 секунд для точного переключения в 07:30 / 19:30 / 00:00)
    var shiftInfo by remember { mutableStateOf(ShiftSchedule.currentShift()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            shiftInfo = ShiftSchedule.currentShift()
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
        ) {
            val useTwoPane = isLandscape || maxWidth >= 600.dp
            val isCompactHeight = maxHeight < 460.dp
            val isExpandedTablet = maxWidth >= 840.dp

            if (useTwoPane) {
                LandscapeOrTabletLayout(
                    animationsEnabled = animationsEnabled,
                    shiftInfo = shiftInfo,
                    isCompactHeight = isCompactHeight,
                    isExpandedTablet = isExpandedTablet,
                    onNavigate = onNavigate,
                    onArchiveCurrentShift = { onArchiveCurrentShift(shiftInfo) },
                    onShare = onShare,
                )
            } else {
                PortraitPhoneLayout(
                    animationsEnabled = animationsEnabled,
                    shiftInfo = shiftInfo,
                    onNavigate = onNavigate,
                    onArchiveCurrentShift = { onArchiveCurrentShift(shiftInfo) },
                    onShare = onShare,
                )
            }
        }
    }
}

@Composable
private fun PortraitPhoneLayout(
    animationsEnabled: Boolean,
    shiftInfo: ShiftInfo,
    onNavigate: (AppScreen) -> Unit,
    onArchiveCurrentShift: () -> Unit,
    onShare: () -> Unit,
) {
    val s = LocalUiScale.current
    val fontScale = LocalDensity.current.fontScale.coerceIn(0.9f, 1.35f)
    val updateState by UpdateController.state.collectAsState()
    val checking = updateState is UpdateState.Checking

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val totalH = maxHeight
        val isShort = totalH < 720.dp
        val vPad = if (isShort) 8.dp else 12.dp
        val sectionGap = if (isShort) 7.dp else 10.dp
        val spacing = if (isShort) 6.dp else 9.dp
        // 7 рядов кнопок: вычисляем высоту консервативно с учётом fontScale,
        // а карточка анимации гибко занимает ровно оставшуюся высоту через weight(1f),
        // чтобы карточка даты/смены НИКОГДА не сжималась и не обрезалась.
        val topReserve = ((if (isShort) 128f else 148f) * fontScale.coerceAtMost(1.25f)).dp
        val animReserve = if (isShort) 110.dp else 148.dp
        // Кнопки занимают не больше реально доступного места: на низком экране
        // высота кнопок уменьшается, а карточка анимации (weight(1f)) забирает остаток —
        // так нижний ряд кнопок никогда не уезжает за пределы экрана.
        val buttonsAvail = (totalH - vPad * 2 - topReserve - animReserve - sectionGap * 2)
            .coerceAtLeast(0.dp)
        val buttonHeight = ((buttonsAvail - spacing * 6) / 7f).coerceIn(40.dp, 58.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 580.dp)
                .padding(horizontal = s.dp(16f), vertical = vPad),
            horizontalAlignment = Alignment.Start,
        ) {
            // Заголовок строго вровень с левым краем карточки даты, анимации и всех кнопок
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AutoScaledText(
                    text = stringResource(R.string.app_name).uppercase(RU_LOCALE),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        lineHeight = MaterialTheme.typography.headlineLarge.fontSize,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = s.dp(14f)),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = checking,
                        modifier = Modifier.fillMaxWidth(),
                        enter = expandHorizontally(
                            spring(dampingRatio = 0.8f, stiffness = 300f),
                            expandFrom = Alignment.End,
                        ) + fadeIn(),
                        exit = shrinkHorizontally(shrinkTowards = Alignment.End) + fadeOut(),
                    ) {
                        WavyProgressBar(progress = null)
                    }
                    UpdateCheckNotice(state = updateState, textAlign = TextAlign.End)
                }
                Spacer(modifier = Modifier.width(s.dp(8f)))
                ShareIconButton(onClick = onShare)
            }
            Spacer(modifier = Modifier.height(if (isShort) 2.dp else 4.dp))
            AutoScaledText(
                text = stringResource(R.string.app_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(sectionGap))

            DateAndShiftCard(
                shiftInfo = shiftInfo,
                compact = isShort,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(sectionGap))

            AnimationHeroCard(
                animationsEnabled = animationsEnabled,
                height = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )

            Spacer(modifier = Modifier.height(sectionGap))

            // Основной блок кнопок — крупнее, без скролла, строго по краям карточек
            ButtonsStack(
                buttonHeight = buttonHeight,
                spacing = spacing,
                onNavigate = onNavigate,
                onArchiveCurrentShift = onArchiveCurrentShift,
                onShare = onShare,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun LandscapeOrTabletLayout(
    animationsEnabled: Boolean,
    shiftInfo: ShiftInfo,
    isCompactHeight: Boolean,
    isExpandedTablet: Boolean,
    onNavigate: (AppScreen) -> Unit,
    onArchiveCurrentShift: () -> Unit,
    onShare: () -> Unit,
) {
    val s = LocalUiScale.current
    val horizontalPad = if (isExpandedTablet) s.dp(28f) else s.dp(18f)
    val verticalPad = if (isCompactHeight) s.dp(10f) else s.dp(18f)
    val paneGap = if (isExpandedTablet) s.dp(28f) else s.dp(18f)
    val buttonSpacing = if (isCompactHeight) 5.dp else 8.dp

    val updateState by UpdateController.state.collectAsState()
    val checking = updateState is UpdateState.Checking

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = horizontalPad, vertical = verticalPad),
        horizontalArrangement = Arrangement.spacedBy(paneGap),
        verticalAlignment = Alignment.Top,
    ) {
        // Левая панель: строго на всю высоту, как и правый блок кнопок.
        // Верхняя граница букв «ЖУРНАЛ» вровень с верхом кнопки «ОТГРУЗКА НА ЭКСПОРТ»,
        // нижняя граница карточки анимации — вровень с низом «НАСТРОЙКИ» / «ПОДЕЛИТЬСЯ».
        Column(
            modifier = Modifier
                .weight(0.46f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AutoScaledText(
                        text = stringResource(R.string.app_name).uppercase(RU_LOCALE),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            lineHeight = MaterialTheme.typography.headlineLarge.fontSize,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        modifier = Modifier.offset(y = (-2).dp),
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        androidx.compose.animation.AnimatedVisibility(visible = checking, enter = fadeIn(), exit = fadeOut()) {
                            WavyProgressBar(progress = null)
                        }
                        UpdateCheckNotice(state = updateState, textAlign = TextAlign.End)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    ShareIconButton(onClick = onShare)
                }
                Spacer(modifier = Modifier.height(if (isCompactHeight) 2.dp else 4.dp))
                AutoScaledText(
                    text = stringResource(R.string.app_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 12.dp))

            DateAndShiftCard(
                shiftInfo = shiftInfo,
                compact = isCompactHeight,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
            )

            Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 12.dp))

            AnimationHeroCard(
                animationsEnabled = animationsEnabled,
                height = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .weight(1f),
            )
        }

        // Правая панель: кнопки строго на всю высоту (полная симметрия с левой панелью)
        BoxWithConstraints(
            modifier = Modifier
                .weight(0.54f)
                .fillMaxHeight(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val btnH = ((maxHeight - buttonSpacing * 6) / 7f).coerceIn(36.dp, 64.dp)
            ButtonsStack(
                buttonHeight = btnH,
                spacing = buttonSpacing,
                onNavigate = onNavigate,
                onArchiveCurrentShift = onArchiveCurrentShift,
                onShare = onShare,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 500.dp),
            )
        }
    }
}

@Composable
private fun DateAndShiftCard(
    shiftInfo: ShiftInfo,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val s = LocalUiScale.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(s.dp(20f)),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = s.dp(16f), vertical = if (compact) s.dp(9f) else s.dp(12f)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = s.dp(10f)),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                AutoScaledText(
                    text = shiftInfo.dateLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                )
                AutoScaledText(
                    text = shiftInfo.periodLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                )
            }
            Surface(
                shape = RoundedCornerShape(s.dp(14f)),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                AutoScaledText(
                    text = shiftInfo.shiftTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = s.dp(12f), vertical = s.dp(6f)),
                )
            }
        }
    }
}

@Composable
private fun AnimationHeroCard(
    animationsEnabled: Boolean,
    height: Dp?,
    modifier: Modifier = Modifier,
) {
    // Без внешней карточки и рамки — полосы анимации лежат прямо на фоне экрана
    Box(
        modifier = if (height != null) modifier.height(height) else modifier,
    ) {
        OpposingTrafficAnimation(
            enabled = animationsEnabled,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun ButtonsStack(
    buttonHeight: Dp,
    spacing: Dp,
    onNavigate: (AppScreen) -> Unit,
    onArchiveCurrentShift: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        MainSections.forEach { section ->
            if (section.screen == AppScreen.Tare) {
                // «ТАРА» уже отрисована в одной строке с «ПРОЧИЕ ПЕРЕМЕЩЕНИЯ»
            } else if (section.screen == AppScreen.OtherTransfers) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                ) {
                    SectionActionButton(
                        text = stringResource(R.string.btn_other_transfers),
                        iconRes = R.drawable.ic_transfer,
                        height = buttonHeight,
                        compact = true,
                        onClick = {
                            haptics.tap()
                            onNavigate(AppScreen.OtherTransfers)
                        },
                        modifier = Modifier.weight(1f),
                    )
                    SectionActionButton(
                        text = stringResource(R.string.btn_tare),
                        iconRes = R.drawable.ic_tare,
                        height = buttonHeight,
                        compact = true,
                        onClick = {
                            haptics.tap()
                            onNavigate(AppScreen.Tare)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            } else if (section.screen == AppScreen.Archive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                ) {
                    SectionActionButton(
                        text = "СМОТРЕТЬ АРХИВ",
                        iconRes = R.drawable.ic_archive,
                        height = buttonHeight,
                        compact = true,
                        onClick = {
                            haptics.tap()
                            onNavigate(AppScreen.Archive)
                        },
                        modifier = Modifier.weight(1f),
                    )
                    SectionActionButton(
                        text = "ДОБАВИТЬ В АРХИВ",
                        iconRes = R.drawable.ic_add,
                        height = buttonHeight,
                        compact = true,
                        onClick = {
                            haptics.confirm()
                            onArchiveCurrentShift()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                SectionActionButton(
                    text = stringResource(section.titleRes),
                    iconRes = section.iconRes,
                    height = buttonHeight,
                    compact = false,
                    onClick = {
                        haptics.tap()
                        onNavigate(section.screen)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            SecondaryActionButton(
                text = stringResource(R.string.btn_settings),
                height = buttonHeight,
                onClick = {
                    haptics.tap()
                    onNavigate(AppScreen.Settings)
                },
                modifier = Modifier.weight(1f),
            )
            SecondaryActionButton(
                text = stringResource(R.string.btn_analytics),
                height = buttonHeight,
                onClick = {
                    haptics.tap()
                    onNavigate(AppScreen.Analytics)
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Круглая контурная кнопка «поделиться» в правом верхнем углу главного экрана.
 * По кнопке периодически пробегает блик (анимация блеска).
 */
@Composable
private fun ShareIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalUiScale.current
    val haptics = rememberHaptics()
    val shimmerTransition = rememberInfiniteTransition(label = "share_shimmer")
    val shimmer by shimmerTransition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "share_shimmer_progress",
    )

    OutlinedIconButton(
        onClick = {
            haptics.tap()
            onClick()
        },
        shape = CircleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = modifier.size(s.dp(40f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_share),
                contentDescription = "Поделиться отчётом",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(s.dp(19f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val w = size.width
                        val startX = shimmer * w * 2f - w
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.38f),
                                    Color.Transparent,
                                ),
                                start = Offset(startX, 0f),
                                end = Offset(startX + w * 0.8f, size.height),
                            ),
                        )
                    },
            )
        }
    }
}

@Composable
private fun SectionActionButton(
    text: String,
    @DrawableRes iconRes: Int,
    height: Dp,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalUiScale.current
    val upperText = text.uppercase(RU_LOCALE)
    val iconSize = if (compact) s.dp(17f) else s.dp(23f)
    val sidePad = if (compact) s.dp(9f) else s.dp(16f)
    val textInset = if (compact) s.dp(19f) else s.dp(32f)
    val baseFont = MaterialTheme.typography.labelLarge
    val fontStyle = if (compact) {
        baseFont.copy(fontSize = (baseFont.fontSize.value * 0.96f).sp, fontWeight = FontWeight.SemiBold)
    } else {
        baseFont.copy(fontSize = (baseFont.fontSize.value * 1.07f).sp, fontWeight = FontWeight.SemiBold)
    }

    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.height(height),
        shape = RoundedCornerShape(s.dp(20f)),
        contentPadding = PaddingValues(horizontal = sidePad, vertical = 2.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(iconSize),
            )
            AutoScaledText(
                text = upperText,
                style = fontStyle,
                textAlign = TextAlign.Center,
                maxLines = 1,
                minFontSize = 6.0.sp,
                maxSteps = 16,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = textInset),
            )
        }
    }
}

@Composable
private fun SecondaryActionButton(
    text: String,
    height: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalUiScale.current
    val upperText = text.uppercase(RU_LOCALE)
    val baseFont = MaterialTheme.typography.labelLarge
    val fontStyle = baseFont.copy(
        fontSize = (baseFont.fontSize.value * 1.04f).sp,
        fontWeight = FontWeight.SemiBold,
    )
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(height),
        shape = RoundedCornerShape(s.dp(20f)),
        contentPadding = PaddingValues(horizontal = s.dp(14f), vertical = 2.dp),
    ) {
        AutoScaledText(
            text = upperText,
            style = fontStyle,
            textAlign = TextAlign.Center,
            maxLines = 1,
            minFontSize = 6.0.sp,
            maxSteps = 16,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
