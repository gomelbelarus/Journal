package my.journal.ui.components

import android.animation.ValueAnimator
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import my.journal.R
import my.journal.update.ChangelogEntry
import my.journal.update.UpdateController
import my.journal.update.UpdateState

/**
 * Короткое плавное уведомление о результате ручной проверки обновлений
 * («ЭТА ВЕРСИЯ АКТУАЛЬНА» / «НЕВОЗМОЖНО ПРОВЕРИТЬ») — без фона, как в A-Browser / Kucha / GomelBus.
 */
@Composable
fun UpdateCheckNotice(
    state: UpdateState,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.End,
) {
    val upToDateText = stringResource(R.string.update_up_to_date)
    val errorText = stringResource(R.string.update_check_error)

    val message = when (state) {
        UpdateState.UpToDate -> upToDateText
        is UpdateState.CheckError -> if (state.detail.isNullOrBlank()) errorText else "$errorText · ${state.detail}"
        else -> null
    }
    var last by remember { mutableStateOf(message) }
    SideEffect { if (message != null) last = message }

    AnimatedVisibility(
        visible = message != null,
        modifier = modifier,
        enter = fadeIn(tween(600, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(800, easing = FastOutSlowInEasing)),
    ) {
        Text(
            text = message ?: last.orEmpty(),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                lineHeight = 13.sp,
                letterSpacing = 0.4.sp,
            ),
            fontWeight = FontWeight.Medium,
            textAlign = textAlign,
        )
    }
}

/**
 * Подключает модальное окно обновления к общему состоянию [UpdateController]
 * и управляет автоматическим сбросом статусов «актуально» / «ошибка».
 */
@Composable
fun UpdateSheetHost() {
    val state by UpdateController.state.collectAsState()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(state) {
        when (state) {
            UpdateState.UpToDate -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                delay(2600L)
                UpdateController.clearNotice()
            }
            is UpdateState.CheckError -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                delay(3200L)
                UpdateController.clearNotice()
            }
            is UpdateState.Available -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            else -> Unit
        }
    }

    UpdateSheet(
        state = state,
        installedVersion = UpdateController.installedVersion,
        onDismiss = { UpdateController.dismiss() },
        onDownload = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            UpdateController.startDownload(context)
        },
        onIgnore = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            UpdateController.ignore(context)
        },
        onCancel = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            UpdateController.cancelDownload()
        },
        onInstall = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            UpdateController.install(context)
        },
    )
}

/**
 * Окно обновления в стиле A-Browser / GomelBus / Kucha:
 * - всегда полностью раскрыто в landscape и на планшетах, включая после поворота экрана (правка A-Browser v1.5);
 * - «ДОСТУПНО ОБНОВЛЕНИЕ»: монохромная иконка №5, плавное проявление заголовка по буквам,
 *   карточка УСТАНОВЛЕНО → НОВОЕ, размер, «ИЗМЕНЕНИЯ В НОВОЙ ВЕРСИИ:», кнопки «ОБНОВИТЬ», «ИГНОРИРОВАТЬ», «ПОЗЖЕ»;
 * - «ЗАГРУЗКА ОБНОВЛЕНИЯ…»: объём, проценты, волнистый прогресс, скорость, ETA, защита от закрытия, кнопка «ОТМЕНА»;
 * - «ОБНОВЛЕНИЕ ЗАГРУЖЕНО»: «УСТАНОВИТЬ» / «ПОЗЖЕ»;
 * - «НЕ УДАЛОСЬ СКАЧАТЬ ОБНОВЛЕНИЕ»: «ПОВТОРИТЬ» / «ПОЗЖЕ».
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpdateSheet(
    state: UpdateState,
    installedVersion: String,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onIgnore: () -> Unit,
    onCancel: () -> Unit,
    onInstall: () -> Unit,
) {
    val visible = state is UpdateState.Available ||
        state is UpdateState.Downloading ||
        state is UpdateState.Ready ||
        state is UpdateState.DownloadError
    if (!visible) return

    val downloading = state is UpdateState.Downloading
    val latestDownloading by rememberUpdatedState(downloading)
    val sheet = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !latestDownloading },
    )
    val scope = rememberCoroutineScope()
    val close: (() -> Unit) -> Unit = { action ->
        scope.launch {
            sheet.hide()
            action()
        }
    }
    val context = LocalContext.current
    val config = LocalConfiguration.current

    // Гарантирует, что шторка полностью раскрыта и видна в landscape, на планшетах и после поворота экрана
    LaunchedEffect(visible, config.orientation, config.screenWidthDp, config.screenHeightDp) {
        if (visible) {
            runCatching { sheet.expand() }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!downloading) onDismiss() },
        sheetState = sheet,
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = !downloading,
        ),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        sheetMaxWidth = 640.dp,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        // Окно обновления одного размера во всех состояниях: смена заголовка, чейнджлога,
        // загрузки и кнопок не меняет ни высоту, ни положение шторки
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(sheetContentHeight(config))
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
        ) {
            when (val s = state) {
                is UpdateState.Available -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_launcher_monochrome),
                                    contentDescription = stringResource(R.string.app_name),
                                    modifier = Modifier.size(56.dp),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            UpdateHeading(
                                text = "ДОСТУПНО ОБНОВЛЕНИЕ",
                                start = sheet.currentValue == SheetValue.Expanded,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        UpdateCard(
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                            spacing = 8.dp,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VersionColumn(
                                    label = "УСТАНОВЛЕНО",
                                    version = installedVersion,
                                    accent = false,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    painter = painterResource(R.drawable.ic_chevron_right),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                                VersionColumn(
                                    label = "НОВОЕ",
                                    version = s.info.version,
                                    accent = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (s.info.sizeBytes > 0) {
                                HorizontalDivider()
                                SecondaryText(
                                    text = "РАЗМЕР ОБНОВЛЕНИЯ: ${Formatter.formatShortFileSize(context, s.info.sizeBytes)}",
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }

                        if (s.info.notes.isNotEmpty()) {
                            Text(
                                text = "ИЗМЕНЕНИЯ В НОВОЙ ВЕРСИИ:",
                                modifier = Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            ReleaseNotes(notes = s.info.notes)
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onDownload,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            AutoScaledText("ОБНОВИТЬ", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = { close(onIgnore) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp),
                                shape = RoundedCornerShape(18.dp),
                            ) {
                                AutoScaledText("ИГНОРИРОВАТЬ", style = MaterialTheme.typography.labelLarge, maxLines = 1, textAlign = TextAlign.Center)
                            }
                            OutlinedButton(
                                onClick = { close(onDismiss) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp),
                                shape = RoundedCornerShape(18.dp),
                            ) {
                                AutoScaledText("ПОЗЖЕ", style = MaterialTheme.typography.labelLarge, maxLines = 1, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }

                is UpdateState.Downloading -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    SheetTitle("ЗАГРУЗКА ОБНОВЛЕНИЯ…", "${stringResource(R.string.app_name)} ${s.info.version}")
                    UpdateCard {
                        val fraction = if (s.total > 0) (s.read.toFloat() / s.total).coerceIn(0f, 1f) else null
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = when {
                                    s.read == 0L -> "Подключение…"
                                    s.total > 0 -> "${formatBytes(s.read)} из ${formatBytes(s.total)}"
                                    else -> formatBytes(s.read)
                                },
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (fraction != null && s.read > 0) {
                                Text(
                                    text = "${(fraction * 100).toInt()} %",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        WavyProgressBar(
                            progress = if (s.read == 0L || fraction == null) null else fraction,
                        )
                        if (s.speedBps > 0) {
                            SecondaryText(
                                text = if (s.etaSec >= 0) {
                                    "${formatBytes(s.speedBps)}/с · Осталось ${formatRemaining(s.etaSec)}"
                                } else {
                                    "${formatBytes(s.speedBps)}/с"
                                },
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        AutoScaledText("ОТМЕНА", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                    }
                }

                is UpdateState.Ready -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    SheetTitle("ОБНОВЛЕНИЕ ЗАГРУЖЕНО", "${stringResource(R.string.app_name)} ${s.info.version}")
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = onInstall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        AutoScaledText("УСТАНОВИТЬ", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                    }
                    OutlinedButton(
                        onClick = { close(onDismiss) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        AutoScaledText("ПОЗЖЕ", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                    }
                }

                is UpdateState.DownloadError -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    SheetTitle("НЕ УДАЛОСЬ СКАЧАТЬ ОБНОВЛЕНИЕ", null)
                    SecondaryText(
                        text = "Проверьте подключение и повторите загрузку. Если файл повреждён, не совпадает SHA-256 или подпись, установка не предлагается.",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = onDownload,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        AutoScaledText("ПОВТОРИТЬ", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                    }
                    OutlinedButton(
                        onClick = { close(onDismiss) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        AutoScaledText("ПОЗЖЕ", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                    }
                }

                else -> Unit
            }
        }
    }
}

/** Высота содержимого окна обновления: одна и та же во всех состояниях. */
private fun sheetContentHeight(config: android.content.res.Configuration): Dp =
    (config.screenHeightDp * 0.62f).dp.coerceIn(400.dp, 700.dp)

/**
 * Модальное окно «ЖУРНАЛ ОБНОВЛЕНИЙ» — отображает историю релизов из GitHub Releases
 * в том же оформлении, что и окно обновления (в landscape/на планшете всегда раскрыто).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangelogSheet(
    entries: List<ChangelogEntry>,
    loading: Boolean,
    onDismiss: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val config = LocalConfiguration.current

    LaunchedEffect(config.orientation, config.screenWidthDp, config.screenHeightDp) {
        runCatching { sheet.expand() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        sheetMaxWidth = 640.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = (config.screenHeightDp * 0.86f).dp)
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SheetTitle("ЖУРНАЛ ОБНОВЛЕНИЙ", "История изменений релизов GitHub")

            if (loading && entries.isEmpty()) {
                WavyProgressBar(progress = null, modifier = Modifier.padding(vertical = 12.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                entries.forEach { entry ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (entry.date.isNotBlank()) {
                                    Text(
                                        text = entry.date,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (entry.notes.isEmpty()) {
                                SecondaryText("Описание изменений не указано")
                            } else {
                                entry.notes.forEach { line ->
                                    Text(
                                        text = "- $line",
                                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        sheet.hide()
                        onDismiss()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                AutoScaledText("ЗАКРЫТЬ", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun SheetTitle(title: String, subtitle: String?) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        if (subtitle != null) {
            SecondaryText(subtitle, Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun VersionColumn(label: String, version: String, accent: Boolean, modifier: Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelSmall,
            color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Text(
            text = version,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.titleLarge,
            color = if (accent) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun UpdateCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    spacing: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

@Composable
private fun SecondaryText(
    text: String,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start,
) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = textAlign,
    )
}

private const val NOTES_LINES = 6
private val NOTES_LINE_HEIGHT = 20.sp

/**
 * Список изменений высотой на 6 строк (масштабируется вместе с системным шрифтом).
 * Короткий список выравнивается по центру, длинный прокручивается.
 */
@Composable
private fun ReleaseNotes(notes: List<String>) {
    val height = with(LocalDensity.current) { (NOTES_LINE_HEIGHT * NOTES_LINES).toDp() } + 32.dp
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(height),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = height - 32.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                notes.forEach { item ->
                    Text(
                        text = "- $item",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = NOTES_LINE_HEIGHT,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

private const val HEADING_DURATION_MS = 4000
private const val GLYPH_FADE_MS = 420

private fun glyphAlpha(index: Int, count: Int, elapsedMs: Float): Float {
    if (count <= 1) return 1f
    val start = index.toFloat() / (count - 1) * (HEADING_DURATION_MS - GLYPH_FADE_MS)
    return FastOutSlowInEasing.transform(((elapsedMs - start) / GLYPH_FADE_MS).coerceIn(0f, 1f))
}

@Composable
private fun UpdateHeading(text: String, start: Boolean, modifier: Modifier = Modifier) {
    val animations = remember { ValueAnimator.areAnimatorsEnabled() }
    val elapsed = remember(text) { Animatable(if (animations) 0f else HEADING_DURATION_MS.toFloat()) }
    LaunchedEffect(text, start, animations) {
        when {
            !animations -> elapsed.snapTo(HEADING_DURATION_MS.toFloat())
            start -> elapsed.animateTo(
                targetValue = HEADING_DURATION_MS.toFloat(),
                animationSpec = tween(HEADING_DURATION_MS, easing = LinearEasing),
            )
            else -> elapsed.snapTo(0f)
        }
    }
    val color = MaterialTheme.colorScheme.onSurface
    val painted = buildAnnotatedString {
        text.forEachIndexed { i, ch ->
            withStyle(
                SpanStyle(color = color.copy(alpha = color.alpha * glyphAlpha(i, text.length, elapsed.value))),
            ) {
                append(ch)
            }
        }
    }
    Text(
        text = painted,
        modifier = modifier,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Normal,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun formatBytes(value: Long): String = Formatter.formatShortFileSize(LocalContext.current, value)

private fun formatRemaining(seconds: Long): String = when {
    seconds >= 3600 -> "${(seconds + 3599) / 3600} ч"
    seconds >= 60 -> "${(seconds + 59) / 60} мин"
    else -> "$seconds с"
}
