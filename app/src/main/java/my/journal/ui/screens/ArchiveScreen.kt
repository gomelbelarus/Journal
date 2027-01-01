package my.journal.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.ui.unit.sp
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import my.journal.R
import my.journal.analytics.ArchiveFiltering
import my.journal.analytics.ArchiveFilters
import my.journal.analytics.ArchiveSort
import my.journal.data.JournalRecord
import my.journal.data.DocumentCaption
import my.journal.data.DocumentStore
import my.journal.data.RecordsStore
import my.journal.model.ExportDirections
import my.journal.model.ExportDisplay
import my.journal.model.ExportPayload
import my.journal.model.PotashDisplay
import my.journal.model.TareFields
import my.journal.model.ShiftSchedule
import my.journal.model.sectionTitleForKey
import my.journal.report.ShiftReportGenerator
import my.journal.ui.components.AnimatedDialog
import my.journal.ui.components.AutoScaledText
import my.journal.model.PotashFill
import my.journal.ui.components.DocumentViewerDialog
import my.journal.ui.components.PotashFillDialog
import my.journal.ui.components.computePotashSummary
import my.journal.ui.components.isPotashCalcCard
import my.journal.ui.components.TransportPartBracket
import my.journal.ui.components.rememberHaptics
import my.journal.ui.theme.LocalUiScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Экран «АРХИВ ЖУРНАЛОВ»:
 * - каждая запись показывает дату и название смены (как для сохранённых смен, так и для автоархивированных записей);
 * - любую запись можно удалить свайпом влево/вправо с отменой;
 * - нажатие на запись сохранённой смены открывает полный список записей этой смены;
 * - снизу кнопка «ОЧИСТИТЬ» для полной очистки архива.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveScreen(
    store: RecordsStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val s = LocalUiScale.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showClearDialog by remember { mutableStateOf(false) }
    var detailRecord by remember { mutableStateOf<JournalRecord?>(null) }
    // Раскрытая карточка в листе предпросмотра и открытый документ записи
    var expandedRecordId by remember { mutableStateOf<Long?>(null) }
    var viewerDocument by remember { mutableStateOf<String?>(null) }
    // Подпись под фото при отправке: дата · смена и строки карточки
    var viewerCaption by remember { mutableStateOf<DocumentCaption.Text?>(null) }
    // Карточка склада калия: мини-диалог и 3D-окно заполняемости
    var potashFill by remember { mutableStateOf<PotashArchiveEntry?>(null) }
    // Сортировка стрелкой: сначала новые или сначала старые
    var sort by remember { mutableStateOf(ArchiveSort.NEWEST_FIRST) }
    // Кнопки-фильтры: смена А/Б/В/Г, дневная/ночная, раздел журнала
    var filters by remember { mutableStateOf(ArchiveFilters()) }

    val items = store.archive
    val visibleItems = remember(items, filters, sort) {
        ArchiveFiltering.apply(items, filters, sort)
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        topBar = {
            TopAppBar(
                expandedHeight = s.dp(54f),
                title = {
                    AutoScaledText(
                        text = stringResource(R.string.btn_archive),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        textAlign = TextAlign.Start,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { haptics.tap(); onBack() }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "НАЗАД",
                            modifier = Modifier.size(s.dp(22f)),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = s.dp(18f), vertical = s.dp(12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.tap()
                            showClearDialog = true
                        },
                        enabled = items.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .heightIn(min = s.dp(50f)),
                        shape = RoundedCornerShape(s.dp(16f)),
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete),
                                contentDescription = null,
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .size(s.dp(20f)),
                            )
                            AutoScaledText(
                                text = "ОЧИСТИТЬ",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = s.dp(26f)),
                            )
                        }
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (items.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = s.dp(28f)),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(s.dp(64f)),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_archive),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(s.dp(30f)),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(s.dp(14f)))
                    AutoScaledText(
                        text = "Архив пуст",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(s.dp(6f)))
                    Text(
                        text = "Нажмите «ДОБАВИТЬ В АРХИВ» на главном экране или дождитесь автоархивации смены через 12 часов.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp),
                    contentPadding = PaddingValues(horizontal = s.dp(18f), vertical = s.dp(10f)),
                    verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
                ) {
                    item {
                        ArchiveToolbar(
                            sort = sort,
                            onSortToggle = {
                                haptics.toggle(true)
                                sort = if (sort == ArchiveSort.NEWEST_FIRST) {
                                    ArchiveSort.OLDEST_FIRST
                                } else {
                                    ArchiveSort.NEWEST_FIRST
                                }
                            },
                            filters = filters,
                            onFiltersChange = { next ->
                                haptics.tap()
                                filters = next
                            },
                            shown = visibleItems.size,
                            total = items.size,
                        )
                    }
                    if (visibleItems.isEmpty()) {
                        item {
                            Text(
                                text = "По выбранным фильтрам журналов нет. Нажмите на кнопку фильтра ещё раз, чтобы его снять.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = s.dp(8f), vertical = s.dp(24f)),
                            )
                        }
                    }
                    items(items = visibleItems, key = { it.id }) { record ->
                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                if (value == SwipeToDismissBoxValue.StartToEnd ||
                                    value == SwipeToDismissBoxValue.EndToStart
                                ) {
                                    haptics.confirm()
                                    val removed = store.deleteArchive(record.id)
                                    if (removed != null) {
                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            val res = snackbarHostState.showSnackbar(
                                                message = "Запись удалена из архива",
                                                actionLabel = "ОТМЕНА",
                                                duration = SnackbarDuration.Short,
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                haptics.tap()
                                                store.restoreArchive(removed.first, removed.second)
                                            }
                                        }
                                    }
                                    true
                                } else {
                                    false
                                }
                            },
                        )
                        val shiftName = record.shiftLabel.ifBlank {
                            val info = ShiftSchedule.shiftForTimestamp(record.createdAtMs)
                            "${info.shiftTitle} (${if (info.isDayShift) "день" else "ночь"})"
                        }
                        val dateText = remember(record.createdAtMs, shiftName) {
                            val isDay = when {
                                shiftName.contains("день", ignoreCase = true) -> true
                                shiftName.contains("ночь", ignoreCase = true) -> false
                                else -> ShiftSchedule.shiftForTimestamp(record.createdAtMs).isDayShift
                            }
                            val d = ShiftSchedule.formatShiftDateRange(record.createdAtMs, isDay)
                            val t = SimpleDateFormat("HH:mm", Locale("ru", "BY")).format(Date(record.createdAtMs))
                            "$d · $t"
                        }

                        SwipeToDismissBox(
                            state = dismissState,
                            backgroundContent = {
                                val active = dismissState.targetValue != SwipeToDismissBoxValue.Settled
                                val bg by animateColorAsState(
                                    if (active) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    label = "arch_swipe_bg",
                                )
                                val sc by animateFloatAsState(
                                    if (active) 1.05f else 0.9f,
                                    animationSpec = spring(),
                                    label = "arch_swipe_scale",
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(s.dp(18f)))
                                        .background(bg)
                                        .padding(horizontal = s.dp(18f)),
                                    contentAlignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) {
                                        Alignment.CenterStart
                                    } else {
                                        Alignment.CenterEnd
                                    },
                                ) {
                                    if (dismissState.dismissDirection != SwipeToDismissBoxValue.Settled) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_delete),
                                            contentDescription = "Удалить",
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier
                                                .size(s.dp(22f))
                                                .graphicsLayer { scaleX = sc; scaleY = sc },
                                        )
                                    }
                                }
                            },
                        ) {
                            ArchiveRecordCard(
                                record = record,
                                dateLabel = dateText,
                                shiftLabel = shiftName,
                                onClick = {
                                    haptics.tap()
                                    expandedRecordId = null
                                    detailRecord = record
                                },
                                onShare = {
                                    haptics.tap()
                                    ShiftReportGenerator.shareArchiveEntry(context, record)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    val openedSnapshot = detailRecord
    if (openedSnapshot != null) {
        AnimatedDialog(
            onDismissRequest = { detailRecord = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) { dismiss ->
            Surface(
                shape = RoundedCornerShape(s.dp(24f)),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = s.dp(14f))
                    .padding(vertical = s.dp(6f))
                    .widthIn(max = 580.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(s.dp(18f)),
                    verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
                ) {
                    val previewSections = remember(openedSnapshot) {
                        ShiftReportGenerator.decodeArchiveSections(openedSnapshot)
                    }
                    val headerDateShift = remember(openedSnapshot) {
                        ShiftReportGenerator.archiveDateShiftLabel(openedSnapshot)
                    }
                    // Подвал как в PNG: приложение, версия, время формирования
                    val genFooterLines = remember(openedSnapshot) {
                        ShiftReportGenerator.footerLines(openedSnapshot.createdAtMs)
                    }

                    // Высота листа предпросмотра: на телефоне ~62 % экрана, чтобы раскрытая
                    // карточка с фотографией документа читалась целиком
                    val sheetMaxHeight = (LocalConfiguration.current.screenHeightDp * 0.62f)
                        .dp
                        .coerceIn(s.dp(320f), s.dp(560f))

                    // Лист предпросмотра журнала (повторяет макет генерируемого PNG-отчёта)
                    Surface(
                        shape = RoundedCornerShape(s.dp(16f)),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = sheetMaxHeight)
                            .clip(RoundedCornerShape(s.dp(16f)))
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(s.dp(16f)),
                            ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(s.dp(16f)))
                                .verticalScroll(rememberScrollState()),
                        ) {
                            // Верхняя акцентная полоса листа
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(s.dp(5f))
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = s.dp(14f), vertical = s.dp(12f)),
                                verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
                            ) {
                                // Шапка листа: ЖУРНАЛ + плашка даты/смены, подзаголовок на всю ширину без обрезки
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(s.dp(2f)),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AutoScaledText(
                                            text = "ЖУРНАЛ",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                        Spacer(modifier = Modifier.width(s.dp(8f)))
                                        Surface(
                                            shape = RoundedCornerShape(s.dp(10f)),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                                        ) {
                                            AutoScaledText(
                                                text = headerDateShift,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                minFontSize = 6.0.sp,
                                                modifier = Modifier.padding(horizontal = s.dp(8f), vertical = s.dp(4f)),
                                            )
                                        }
                                    }
                                    AutoScaledText(
                                        text = "учета сырья и отгрузки готовой продукции",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        minFontSize = 6.0.sp,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }

                                HorizontalDivider(
                                    thickness = 1.5.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )

                                // Заполненные разделы листа (пустые разделы скрыты)
                                if (previewSections.isEmpty()) {
                                    Text(
                                        text = "— записей нет —",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontStyle = FontStyle.Italic,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                        modifier = Modifier.padding(horizontal = s.dp(10f), vertical = s.dp(6f)),
                                    )
                                }
                                previewSections.forEach { section ->
                                    val sectionTitle = section.title
                                    val sortedRecords = ExportDisplay.sortForDisplay(
                                        section.records.firstOrNull()?.sectionKey,
                                        section.records,
                                    )
                                    val sectionRecords = sortedRecords
                                    val sectionLines = section.lines
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(s.dp(5f)),
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(s.dp(8f)),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = s.dp(10f), vertical = s.dp(5f)),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                AutoScaledText(
                                                    text = sectionTitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Spacer(modifier = Modifier.width(s.dp(6f)))
                                                Text(
                                                    text = (sectionRecords.size + sectionLines.size).toString(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }

                                        if (sectionRecords.isEmpty() && sectionLines.isEmpty()) {
                                            Text(
                                                text = "— записей нет —",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontStyle = FontStyle.Italic,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                                modifier = Modifier.padding(horizontal = s.dp(10f), vertical = s.dp(2f)),
                                            )
                                        } else if (sectionLines.isNotEmpty()) {
                                            // Склад хлористого калия: по строке на каждое наименование.
                                            // Тап по блоку открывает мини-диалог с заполняемостью и 3D-рендером.
                                            val potashEntry = remember(sectionLines, sectionRecords, headerDateShift) {
                                                buildPotashArchiveEntry(
                                                    records = sectionRecords,
                                                    lines = sectionLines,
                                                    shiftLine = headerDateShift,
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(s.dp(10f)),
                                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(s.dp(10f)))
                                                    .clickable(enabled = potashEntry != null) {
                                                        haptics.tap()
                                                        potashFill = potashEntry
                                                    }
                                                    .border(
                                                        width = 1.dp,
                                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                                        shape = RoundedCornerShape(s.dp(10f)),
                                                    ),
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = s.dp(10f), vertical = s.dp(8f)),
                                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                                ) {
                                                    sectionLines.forEach { line ->
                                                        Text(
                                                            text = line,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                        )
                                                    }
                                                    // Кнопка 3D-рендера прямо в карточке архива
                                                    Surface(
                                                        shape = RoundedCornerShape(s.dp(12f)),
                                                        color = MaterialTheme.colorScheme.primaryContainer,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(top = s.dp(3f))
                                                            .clip(RoundedCornerShape(s.dp(12f)))
                                                            .clickable {
                                                                haptics.tap()
                                                                potashFill = potashEntry
                                                            },
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(
                                                                horizontal = s.dp(10f),
                                                                vertical = s.dp(7f),
                                                            ),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                        ) {
                                                            Icon(
                                                                painter = painterResource(R.drawable.ic_warehouse),
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                                modifier = Modifier.size(s.dp(15f)),
                                                            )
                                                            Spacer(modifier = Modifier.width(s.dp(6f)))
                                                            AutoScaledText(
                                                                text = "ЗАПОЛНЯЕМОСТЬ ${potashEntry.percentLabel} · 3D-РЕНДЕР",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.Bold,
                                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                                maxLines = 1,
                                                                minFontSize = 7.5.sp,
                                                                modifier = Modifier.weight(1f),
                                                            )
                                                            Icon(
                                                                painter = painterResource(R.drawable.ic_chevron_right),
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                                modifier = Modifier.size(s.dp(14f)),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            sectionRecords.forEach { rec ->
                                                val isPart = ExportDisplay.isPartOfTransport(rec.sectionKey, rec.title)
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                if (isPart) {
                                                    TransportPartBracket(
                                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                                        modifier = Modifier
                                                            .width(s.dp(11f))
                                                            .heightIn(min = s.dp(34f))
                                                            .offset(y = s.dp(-4f)),
                                                    )
                                                }
                                                ArchivePreviewRecord(
                                                    record = rec,
                                                    expanded = expandedRecordId == rec.id,
                                                    onToggle = {
                                                        haptics.tap()
                                                        if (isPotashCalcCard(rec)) {
                                                            // Склад калия: сразу окно 3D-рендера с заполняемостью
                                                            val closing = computePotashSummary(sectionRecords).total.closing
                                                            potashFill = PotashArchiveEntry(
                                                                recordId = rec.id,
                                                                percentLabel = PotashFill.percentLabel(closing),
                                                                tonnesLabel = PotashFill.tonnesLabel(closing),
                                                                shiftLine = headerDateShift,
                                                            )
                                                        } else {
                                                            expandedRecordId = if (expandedRecordId == rec.id) null else rec.id
                                                        }
                                                    },
                                                    onOpenDocument = { name, cardTitle, cardNote ->
                                                        haptics.tap()
                                                        viewerCaption = DocumentCaption.Text(
                                                            header = headerDateShift,
                                                            title = cardTitle,
                                                            subtitle = cardNote,
                                                        )
                                                        viewerDocument = name
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                )
                                                }
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    genFooterLines.forEach { line ->
                                        AutoScaledText(
                                            text = line,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                            maxLines = 1,
                                            minFontSize = 6.0.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                    ) {
                        OutlinedButton(
                            onClick = { haptics.tap(); dismiss() },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = s.dp(46f)),
                            shape = RoundedCornerShape(s.dp(16f)),
                        ) {
                            AutoScaledText("ЗАКРЫТЬ", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                haptics.confirm()
                                ShiftReportGenerator.shareArchiveEntry(context, openedSnapshot)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = s.dp(46f)),
                            shape = RoundedCornerShape(s.dp(16f)),
                        ) {
                            AutoScaledText(
                                text = "ПОДЕЛИТЬСЯ",
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }


    potashFill?.let { entry ->
        // В архиве рендер относится к смене снимка, а не к текущей
        val archivedShiftLine = remember(entry.recordId, entry.shiftLine) {
            entry.shiftLine ?: (store.archive.firstOrNull { it.id == entry.recordId }
                ?: store.records.firstOrNull { it.id == entry.recordId })
                ?.let { ShiftReportGenerator.archiveDateShiftLabel(it) }
        }
        PotashFillDialog(
            percentLabel = entry.percentLabel,
            tonnesLabel = entry.tonnesLabel,
            shiftLineOverride = archivedShiftLine,
            onDismiss = {
                haptics.tap()
                potashFill = null
            },
        )
    }

    // Просмотр фотографии документа, прикреплённого к записи журнала
    val openDocument = viewerDocument
    if (openDocument != null) {
        DocumentViewerDialog(
            documentName = openDocument,
            caption = viewerCaption,
            onDismiss = {
                viewerDocument = null
                viewerCaption = null
            },
        )
    }

    if (showClearDialog) {
        AnimatedDialog(onDismissRequest = { showClearDialog = false }) { dismiss ->
            Surface(
                shape = RoundedCornerShape(s.dp(24f)),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 380.dp),
            ) {
                Column(
                    modifier = Modifier.padding(s.dp(20f)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(s.dp(12f)),
                ) {
                    AutoScaledText(
                        text = "ОЧИСТИТЬ АРХИВ?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Все записи в архиве (${items.size}) будут удалены без возможности восстановления.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                    ) {
                        OutlinedButton(
                            onClick = { haptics.tap(); dismiss() },
                            modifier = Modifier.weight(1f).heightIn(min = s.dp(46f)),
                            shape = RoundedCornerShape(s.dp(16f)),
                        ) {
                            AutoScaledText("ОТМЕНА", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                        }
                        Button(
                            onClick = {
                                haptics.confirm()
                                store.clearArchive()
                                dismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                            modifier = Modifier.weight(1f).heightIn(min = s.dp(46f)),
                            shape = RoundedCornerShape(s.dp(16f)),
                        ) {
                            AutoScaledText("ОЧИСТИТЬ", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Панель архива вместо поисковой строки:
 *  - кнопка-стрелка сортировки («СНАЧАЛА НОВЫЕ» ⇄ «СНАЧАЛА СТАРЫЕ») — стрелка переворачивается;
 *  - кнопки-фильтры: смена А/Б/В/Г, дневная/ночная, раздел журнала.
 * Повторное нажатие на выбранную кнопку снимает фильтр.
 */
@Composable
private fun ArchiveToolbar(
    sort: ArchiveSort,
    onSortToggle: () -> Unit,
    filters: ArchiveFilters,
    onFiltersChange: (ArchiveFilters) -> Unit,
    shown: Int,
    total: Int,
) {
    val s = LocalUiScale.current
    val cs = MaterialTheme.colorScheme
    // Стрелка переворачивается при смене порядка
    val arrowTurn by animateFloatAsState(
        targetValue = if (sort == ArchiveSort.NEWEST_FIRST) 180f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "arch_sort_arrow",
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(s.dp(7f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
        ) {
            Surface(
                shape = RoundedCornerShape(s.dp(14f)),
                color = cs.surfaceContainerHigh,
                modifier = Modifier
                    .heightIn(min = s.dp(38f))
                    .clip(RoundedCornerShape(s.dp(14f)))
                    .clickable(onClick = onSortToggle),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = s.dp(12f), vertical = s.dp(7f)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(s.dp(7f)),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sort_arrow),
                        contentDescription = "Порядок журналов",
                        tint = cs.primary,
                        modifier = Modifier
                            .size(s.dp(18f))
                            .rotate(arrowTurn),
                    )
                    AutoScaledText(
                        text = sort.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                        minFontSize = 7.sp,
                        maxSteps = 6,
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = if (shown == total) "Журналов: $total" else "Показано $shown из $total",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.End,
            )
        }

        // Три ровных ряда без зазоров: смены (4), день/ночь (2), разделы (5).
        // Кнопки одинаковой ширины в ряду и стыкуются вплотную — и между собой, и между рядами.
        ArchiveFilterGrid(
            rows = listOf(
                ArchiveFiltering.SHIFT_LETTERS.map { letter ->
                    ArchiveFilterOption(
                        label = "СМЕНА $letter",
                        selected = filters.shiftLetter == letter,
                        next = filters.withShift(letter),
                    )
                },
                listOf(
                    ArchiveFilterOption(
                        label = "ДНЕВНАЯ",
                        selected = filters.dayShift == true,
                        next = filters.withDayShift(true),
                    ),
                    ArchiveFilterOption(
                        label = "НОЧНАЯ",
                        selected = filters.dayShift == false,
                        next = filters.withDayShift(false),
                    ),
                ),
                ArchiveFiltering.SECTIONS.map { (key, label) ->
                    ArchiveFilterOption(
                        label = label,
                        selected = filters.sectionKey == key,
                        next = filters.withSection(key),
                    )
                },
            ),
            onSelect = onFiltersChange,
        )
    }
}

/** Один вариант фильтра: подпись, выбран ли и каким станет состояние по нажатию. */
private data class ArchiveFilterOption(
    val label: String,
    val selected: Boolean,
    val next: ArchiveFilters,
)

/**
 * Сетка фильтров: три ряда, в каждом кнопки одинаковой ширины, стоят вплотную.
 * Выбранная кнопка подсвечена; повторное нажатие снимает фильтр.
 */
@Composable
private fun ArchiveFilterGrid(
    rows: List<List<ArchiveFilterOption>>,
    onSelect: (ArchiveFilters) -> Unit,
) {
    val s = LocalUiScale.current
    val cs = MaterialTheme.colorScheme
    val line = cs.outlineVariant.copy(alpha = 0.55f)
    Surface(
        shape = RoundedCornerShape(s.dp(12f)),
        color = cs.surfaceContainerLow,
        border = BorderStroke(1.dp, line),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            rows.forEachIndexed { rowIndex, row ->
                if (rowIndex > 0) {
                    // Разделитель рядов в один пиксель: ряды стыкуются без зазора
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(line),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                ) {
                    row.forEachIndexed { cellIndex, option ->
                        if (cellIndex > 0) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(line),
                            )
                        }
                        ArchiveFilterCell(
                            option = option,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            onClick = { onSelect(option.next) },
                        )
                    }
                }
            }
        }
    }
}

/** Кнопка фильтра: занимает всю клетку сетки, поэтому ряды идут без зазоров. */
@Composable
private fun ArchiveFilterCell(
    option: ArchiveFilterOption,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val s = LocalUiScale.current
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .background(if (option.selected) cs.secondaryContainer else cs.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(horizontal = s.dp(3f), vertical = s.dp(7f)),
        contentAlignment = Alignment.Center,
    ) {
        AutoScaledText(
            text = option.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (option.selected) FontWeight.Bold else FontWeight.Medium,
            color = if (option.selected) cs.onSecondaryContainer else cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            minFontSize = 6.5.sp,
            maxSteps = 8,
        )
    }
}

@Composable
private fun ArchiveRecordCard(
    record: JournalRecord,
    dateLabel: String,
    shiftLabel: String,
    onClick: () -> Unit,
    onShare: () -> Unit,
) {
    val s = LocalUiScale.current
    val isSnapshot = record.sectionKey == RecordsStore.SHIFT_SNAPSHOT_KEY
    val sectionTitleRes = sectionTitleForKey(record.sectionKey)
    val badgeText = if (isSnapshot) "ЖУРНАЛ СМЕНЫ" else {
        if (sectionTitleRes != null) stringResource(sectionTitleRes) else record.sectionKey
    }

    val shape = RoundedCornerShape(s.dp(18f))
    Surface(
        shape = shape,
        color = if (isSnapshot) {
            lerp(
                MaterialTheme.colorScheme.surfaceContainerLow,
                MaterialTheme.colorScheme.secondaryContainer,
                0.65f,
            )
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = s.dp(16f), end = s.dp(6f), top = s.dp(8f), bottom = s.dp(12f)),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AutoScaledText(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(s.dp(6f)))
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.size(s.dp(34f)),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_share),
                        contentDescription = "Поделиться",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(s.dp(18f)),
                    )
                }
            }
            Text(
                text = shiftLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = record.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Start,
            )
            if (record.note.isNotBlank()) {
                Text(
                    text = if (isSnapshot) "Нажмите, чтобы посмотреть все записи смены" else record.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                )
            }
        }
    }
}

/**
 * Миниатюра фотографии документа для раскрытой карточки.
 * Файл декодируется с понижением (inSampleSize), чтобы не держать в памяти снимок 3072 px.
 */
private fun loadDocumentThumb(context: Context, name: String): Bitmap? = runCatching {
    val file = DocumentStore.fileFor(context, name)
    if (!file.isFile) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 320) sample *= 2
    BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()

/**
 * Карточка записи в листе предпросмотра архива.
 *
 * Нажатие раскрывает карточку (анимация размера): снимаются ограничения на число строк,
 * а прикреплённый к записи документ показывается миниатюрой и открывается на весь экран.
 * Свёрнутая карточка помечает документ значком, чтобы о нём было видно сразу.
 */
@Composable
private fun ArchivePreviewRecord(
    record: JournalRecord,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenDocument: (name: String, cardTitle: String?, cardNote: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val s = LocalUiScale.current
    val hideCalcTitle = record.sectionKey == "potash_warehouse" &&
        record.title.trim().startsWith("РАСЧЁТ") &&
        record.note.isNotBlank()
    val shown = remember(record.sectionKey, record.title, record.note) {
        if (record.sectionKey == "tare") {
            TareFields.displayTexts(record.title, record.note)
        } else {
            ExportDisplay.displayTitle(record.sectionKey, record.title) to
                PotashDisplay.displayNote(record.sectionKey, record.title, record.note)
        }
    }
    val shownTitle = shown.first
    val shownNote = shown.second
    val direction = remember(record.payloadJson) { ExportDirections.fromPayload(record.payloadJson) }
    val document = remember(record.payloadJson) { ExportPayload.document(record.payloadJson) }
    val thumb = remember(document) { document?.let { loadDocumentThumb(context, it) } }
    val maxLines = if (expanded) Int.MAX_VALUE else 2

    Surface(
        shape = RoundedCornerShape(s.dp(10f)),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .clip(RoundedCornerShape(s.dp(10f)))
            .border(
                width = 1.dp,
                color = if (expanded) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                },
                shape = RoundedCornerShape(s.dp(10f)),
            )
            .clickable(onClick = onToggle)
            .animateContentSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = s.dp(10f), vertical = s.dp(8f)),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (hideCalcTitle) {
                        Text(
                            text = shownNote,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = maxLines,
                        )
                    } else {
                        Text(
                            text = shownTitle,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = maxLines,
                        )
                        if (shownNote.isNotBlank()) {
                            Text(
                                text = shownNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = maxLines,
                            )
                        }
                    }
                }

                // Направление как в PNG: справа флаг, под ним страна
                if (direction != null) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Image(
                            painter = painterResource(direction.flagRes),
                            contentDescription = direction.full,
                            modifier = Modifier
                                .width(s.dp(38f))
                                .height(s.dp(25f))
                                .border(
                                    width = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                ),
                        )
                        Text(
                            text = direction.full,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                } else if (document != null) {
                    // Документ есть: помечаем значком, раскрытие покажет миниатюру
                    Icon(
                        painter = painterResource(R.drawable.ic_document),
                        contentDescription = "Есть документ",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(s.dp(18f)),
                    )
                }
            }

            if (expanded) {
                if (document != null) {
                    val preview = thumb
                    if (preview != null) {
                        Image(
                            bitmap = preview.asImageBitmap(),
                            contentDescription = "Документ записи",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(s.dp(150f))
                                .clip(RoundedCornerShape(s.dp(8f)))
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(s.dp(8f)),
                                )
                                .clickable { onOpenDocument(document, if (hideCalcTitle) null else shownTitle, shownNote) },
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(s.dp(8f)))
                            .clickable { onOpenDocument(document, if (hideCalcTitle) null else shownTitle, shownNote) }
                            .padding(vertical = s.dp(4f)),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_document),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(s.dp(15f)),
                        )
                        Text(
                            text = if (preview != null) "ОТКРЫТЬ ДОКУМЕНТ" else "ДОКУМЕНТ НЕ НАЙДЕН",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_right),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            modifier = Modifier.size(s.dp(14f)),
                        )
                    }
                }
                Text(
                    text = "НАЖМИТЕ, ЧТОБЫ СВЕРНУТЬ",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1,
                )
            }
        }
    }
}

/** Данные карточки склада калия для мини-диалога и 3D-окна. */
private data class PotashArchiveEntry(
    val recordId: Long,
    val percentLabel: String,
    val tonnesLabel: String,
    val shiftLine: String? = null,
)

/**
 * Данные для мини-диалога склада калия в архиве.
 *
 * Считаем процент по записям раздела, если они сохранены в снимке смены;
 * если снимок содержит только готовые строки — берём конечный остаток из текста.
 */
private fun buildPotashArchiveEntry(
    records: List<JournalRecord>,
    lines: List<String>,
    shiftLine: String? = null,
): PotashArchiveEntry {
    val fromRecords = records.filter { it.sectionKey == "potash_warehouse" }
    val closing = if (fromRecords.isNotEmpty()) {
        computePotashSummary(fromRecords).total.closing
    } else {
        potashClosingFromLines(lines)
    }
    // Карточка есть всегда, даже если остаток нулевой: иначе из архива не открыть рендер
    return PotashArchiveEntry(
        recordId = -1L,
        percentLabel = PotashFill.percentLabel(closing),
        tonnesLabel = PotashFill.tonnesLabel(closing),
        shiftLine = shiftLine,
    )
}

/**
 * Достаёт «конечный остаток: 2 270,4 т» из готовой строки отчёта.
 *
 * Разряды в отчёте разделены неразрывным пробелом (U+00A0), поэтому перед переводом
 * в число убираем все виды пробелов, а не только обычный.
 */
internal fun potashClosingFromLines(lines: List<String>): Double {
    val regex = Regex("конечный остаток:\\s*([-0-9\\s\\u00A0\\u202F]+(?:[.,][0-9]+)?)")
    return lines.sumOf { line ->
        val raw = regex.find(line.lowercase())?.groupValues?.get(1) ?: return@sumOf 0.0
        raw.filter { !it.isWhitespace() && it != '\u00A0' && it != '\u202F' }
            .replace(',', '.')
            .toDoubleOrNull() ?: 0.0
    }
}
