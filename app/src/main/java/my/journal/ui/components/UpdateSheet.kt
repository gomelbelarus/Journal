package my.journal.ui.components

import android.animation.ValueAnimator
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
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
import kotlin.math.roundToInt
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

    // Короткая плашка сверху: видно, что проверка обновлений при запуске действительно идёт
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            UpdateStatusPill(state = state, installedVersion = UpdateController.installedVersion)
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
 * Плашка состояния проверки обновлений (не модальная, не мешает работе):
 * «ПРОВЕРКА ОБНОВЛЕНИЙ…» → «ОБНОВЛЕНИЙ НЕТ · УСТАНОВЛЕНА 1.6» → сама исчезает.
 * Ошибка проверки тоже видна, но тоже исчезает сама.
 */
@Composable
private fun UpdateStatusPill(state: UpdateState, installedVersion: String) {
    val visible = state is UpdateState.Checking ||
        state is UpdateState.UpToDate ||
        state is UpdateState.CheckError
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(180)) + slideInVertically(animationSpec = tween(220)) { -it },
        exit = fadeOut(animationSpec = tween(180)) + slideOutVertically(animationSpec = tween(220)) { -it },
    ) {
        val checking = state is UpdateState.Checking
        val failed = state is UpdateState.CheckError
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when {
                    checking -> CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    else -> Icon(
                        painter = painterResource(
                            if (failed) R.drawable.ic_info else R.drawable.ic_check,
                        ),
                        contentDescription = null,
                        tint = if (failed) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(15.dp),
                    )
                }
                Text(
                    text = when {
                        checking -> "ПРОВЕРКА ОБНОВЛЕНИЙ…"
                        failed -> "НЕ УДАЛОСЬ ПРОВЕРИТЬ ОБНОВЛЕНИЯ"
                        else -> "ОБНОВЛЕНИЙ НЕТ · УСТАНОВЛЕНА " + installedVersion
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (failed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
        }
    }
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
        // «ОБНОВЛЕНИЕ ЗАГРУЖЕНО» — короткое состояние: окно подстраивается под содержимое
        // и не оставляет пустоту. Во время загрузки высота по-прежнему постоянная,
        // чтобы прогресс и кнопки не дёргались.
        val compactSheet = state is UpdateState.Ready
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (compactSheet) Modifier else Modifier.height(sheetContentHeight(config)))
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
                                .heightIn(min = 56.dp),
                            shape = CircleShape,
                        ) {
                            AutoScaledText("ОБНОВИТЬ", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = { close(onIgnore) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp),
                                shape = CircleShape,
                            ) {
                                AutoScaledText("ИГНОРИРОВАТЬ", style = MaterialTheme.typography.labelLarge, maxLines = 1, textAlign = TextAlign.Center)
                            }
                            OutlinedButton(
                                onClick = { close(onDismiss) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp),
                                shape = CircleShape,
                            ) {
                                AutoScaledText("ПОЗЖЕ", style = MaterialTheme.typography.labelLarge, maxLines = 1, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }

                is UpdateState.Downloading -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        SheetTitle("ОБНОВЛЕНИЕ", "${stringResource(R.string.app_name)} ${s.info.version}")
                        DownloadProgressCard(state = s)
                    }
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                        shape = CircleShape,
                    ) {
                        AutoScaledText("ОТМЕНА", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                    }
                }

                is UpdateState.Ready -> Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        SheetTitle("ОБНОВЛЕНИЕ ЗАГРУЖЕНО", "${stringResource(R.string.app_name)} ${s.info.version}")
                        UpdateResultCard(
                            iconRes = R.drawable.ic_check,
                            title = "Файл проверен",
                            subtitle = "Размер, SHA-256 и подпись совпадают — можно устанавливать",
                            stats = listOf(
                                "ВЕРСИЯ" to s.info.version,
                                "РАЗМЕР" to formatBytes(s.info.sizeBytes),
                            ),
                        )
                    }
                    Button(
                        onClick = onInstall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                        shape = CircleShape,
                    ) {
                        AutoScaledText("УСТАНОВИТЬ", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                    }
                    OutlinedButton(
                        onClick = { close(onDismiss) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp),
                        shape = CircleShape,
                    ) {
                        AutoScaledText("ПОЗЖЕ", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                    }
                }

                is UpdateState.DownloadError -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        SheetTitle("НЕ УДАЛОСЬ СКАЧАТЬ", "${stringResource(R.string.app_name)} ${s.info.version}")
                        UpdateResultCard(
                            iconRes = R.drawable.ic_info,
                            title = "Загрузка прервана",
                            subtitle = "Проверьте подключение и попробуйте снова. Повреждённый файл, несовпадение SHA-256 или подписи не устанавливаются.",
                            stats = listOf(
                                "ВЕРСИЯ" to s.info.version,
                                "РАЗМЕР" to formatBytes(s.info.sizeBytes),
                            ),
                        )
                    }
                    Button(
                        onClick = onDownload,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                        shape = CircleShape,
                    ) {
                        AutoScaledText("ПОВТОРИТЬ", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                    }
                    OutlinedButton(
                        onClick = { close(onDismiss) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp),
                        shape = CircleShape,
                    ) {
                        AutoScaledText("ПОЗЖЕ", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                    }
                }

                else -> Unit
            }
        }
    }
}

/**
 * Высота содержимого окна обновления: одна и та же во всех состояниях.
 *
 * Считается от высоты экрана, но никогда её не превышает: в альбомной ориентации
 * (например 360 dp по высоте) прежняя формула давала 400 dp — окно не помещалось.
 * Теперь высота ещё и оставляет место под системные панели и ручку шторки.
 */
private fun sheetContentHeight(config: android.content.res.Configuration): Dp {
    val available = config.screenHeightDp.coerceAtLeast(240)
    val target = (available * 0.62f).coerceIn(260f, 700f)
    val capped = minOf(target, available - 96f).coerceAtLeast(240f)
    return capped.dp
}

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
                shape = CircleShape,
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

/**
 * Карточка прогресса в духе Material 3 Expressive: стадия загрузки, крупный процент,
 * волнистый индикатор и две «плитки» со скоростью и остатком времени.
 */
@Composable
private fun DownloadProgressCard(state: UpdateState.Downloading) {
    val cs = MaterialTheme.colorScheme
    val fraction = if (state.total > 0) {
        (state.read.toFloat() / state.total.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }
    // Плавный счётчик процентов: цифры не дёргаются на каждом сетевом чанке
    val smooth by animateFloatAsState(
        targetValue = fraction ?: 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "download_percent",
    )
    val stage = when {
        state.read == 0L -> "ПОДКЛЮЧЕНИЕ"
        fraction != null && fraction >= 1f -> "ПРОВЕРКА ФАЙЛА"
        else -> "ЗАГРУЗКА"
    }
    val percentText = if (fraction == null) "—" else "${(smooth * 100f).roundToInt()} %"

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = cs.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StagePill(stage)
                Spacer(Modifier.weight(1f))
                if (state.total > 0) {
                    Text(
                        text = formatBytes(state.total),
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = percentText,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary,
                    maxLines = 1,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        state.read == 0L -> "ожидаем ответ сервера"
                        state.total > 0 -> "из ${formatBytes(state.total)}"
                        else -> formatBytes(state.read)
                    },
                    modifier = Modifier.padding(bottom = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            WavyProgressBar(
                progress = if (state.read == 0L || fraction == null) null else fraction,
                barHeight = 20.dp,
                strokeWidth = 5.dp,
                stopDot = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProgressStat(
                    label = "СКОРОСТЬ",
                    value = if (state.speedBps > 0) "${formatBytes(state.speedBps)}/с" else "—",
                    modifier = Modifier.weight(1f),
                )
                ProgressStat(
                    label = "ОСТАЛОСЬ",
                    value = if (state.etaSec >= 0) formatRemaining(state.etaSec) else "—",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** «Таблетка» со стадией обновления: точка-индикатор и текст, сменяющийся плавно. */
@Composable
private fun StagePill(text: String) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = CircleShape, color = cs.primaryContainer) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(cs.primary),
            )
            Spacer(Modifier.width(6.dp))
            Crossfade(
                targetState = text,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                label = "download_stage",
            ) { stage ->
                Text(
                    text = stage,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.onPrimaryContainer,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Плитка с подписью и значением: скорость загрузки, остаток времени, версия, размер. */
@Composable
private fun ProgressStat(label: String, value: String, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Surface(modifier = modifier, shape = CircleShape, color = cs.surfaceContainerHighest) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface,
                maxLines = 1,
            )
        }
    }
}

/** Карточка итога загрузки (готово к установке / ошибка): значок, пояснение и два факта. */
@Composable
private fun UpdateResultCard(
    iconRes: Int,
    title: String,
    subtitle: String,
    stats: List<Pair<String, String>>,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = cs.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(shape = CircleShape, color = cs.primaryContainer) {
                    Box(modifier = Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                stats.forEach { (label, value) ->
                    ProgressStat(label = label, value = value, modifier = Modifier.weight(1f))
                }
            }
        }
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
