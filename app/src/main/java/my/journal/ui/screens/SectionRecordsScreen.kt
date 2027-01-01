package my.journal.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.journal.ui.components.AnimatedDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import my.journal.R
import my.journal.data.JournalRecord
import my.journal.data.RecordsStore
import my.journal.model.AppScreen
import my.journal.model.ExportDisplay
import my.journal.model.ExportPayload
import my.journal.model.SectionMeta
import my.journal.ui.components.AutoScaledText
import my.journal.ui.components.TransportPartBracket
import my.journal.ui.components.ExportRecordDialog
import my.journal.ui.theme.LocalUiScale
import my.journal.ui.components.PackingRecordDialog
import my.journal.ui.components.parseExportRecord
import my.journal.model.PotashDisplay
import my.journal.model.TareFields
import my.journal.ui.components.OtherTransferDialog
import my.journal.ui.components.isStructuredOtherTransfer
import my.journal.ui.components.PotashCalcFields
import my.journal.ui.components.PotashCalculatorDialog
import my.journal.ui.components.PotashFillDialog
import my.journal.ui.components.PotashRecordDialog
import my.journal.ui.components.TareRecordDialog
import my.journal.model.PotashFill
import my.journal.ui.components.computePotashSummary
import my.journal.ui.components.isPotashCalcCard
import my.journal.ui.components.parsePackingRecord
import my.journal.ui.components.parsePotashCalcCard
import my.journal.ui.components.parsePotashRecord
import my.journal.ui.components.rememberHaptics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val UNDO_TIMEOUT_MS = 3_000

/**
 * Полнофункциональный экран раздела с симметричным интерфейсом:
 * - верхняя панель по центру и кнопка «Назад»;
 * - список записей с удалением свайпом влево ИЛИ вправо (+ отмена в течение 3 с);
 * - симметричные нижние кнопки «ОЧИСТИТЬ ВСЁ» и «ДОБАВИТЬ ЗАПИСЬ»;
 * - автоматическая очистка записей старше 12 часов;
 * - тактильный отклик на каждом действии.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionRecordsScreen(
    meta: SectionMeta,
    store: RecordsStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val s = LocalUiScale.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showAddDialog by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<JournalRecord?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showPotashCalcDialog by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Проверяем срок жизни 12 ч при открытии и каждую минуту, пока экран открыт
    LaunchedEffect(meta.key) {
        store.pruneExpired()
        while (true) {
            delay(60_000L)
            nowMs = System.currentTimeMillis()
            store.pruneExpired(nowMs)
        }
    }

    val items = store.recordsFor(meta.key)
    // Заполняемость склада хлористого калия: процент в карточке + тоннаж для 3D-окна
    val potashFillState = remember(items) {
        if (meta.screen == AppScreen.PotashWarehouse) {
            val closing = computePotashSummary(items).total.closing
            PotashFillViewState(
                percentLabel = PotashFill.percentLabel(closing),
                tonnesLabel = PotashFill.tonnesLabel(closing),
                hasCalculation = items.any { isPotashCalcCard(it) },
            )
        } else {
            null
        }
    }
    val potashPercentLabel = potashFillState?.percentLabel
    var showFillDialog by remember { mutableStateOf(false) }
    // Поиск по записям раздела: заголовок, примечание и то, что видно на карточке
    var query by remember { mutableStateOf("") }
    // Записи без единиц транспорта (продукт в том же транспорте) показываем ниже карточек с вагонами
    val shownItems = remember(items) { ExportDisplay.sortForDisplay(meta.key, items) }
    // Ручной порядок карточек с текстовой записью: зажал пальцем и потянул вверх/вниз
    val listState = rememberLazyListState()
    var orderIds by remember(meta.key, shownItems) {
        mutableStateOf(store.applySavedOrder(meta.key, shownItems).map { it.id })
    }
    // перетаскивание доступно только для текстовых записей и когда список не отфильтрован
    val reorderEnabled = meta.screen == AppScreen.OtherTransfers && query.isBlank()
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    val orderedItems = remember(orderIds, shownItems) {
        val byId = shownItems.associateBy { it.id }
        orderIds.mapNotNull { byId[it] } + shownItems.filter { it.id !in orderIds }
    }
    val visibleItems = remember(orderedItems, query) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) {
            orderedItems
        } else {
            orderedItems.filter { rec ->
                rec.title.lowercase().contains(needle) ||
                    rec.note.lowercase().contains(needle) ||
                    ExportDisplay.displayTitle(meta.key, rec.title).lowercase().contains(needle)
            }
        }
    }

    fun removeWithUndo(record: JournalRecord) {
        val removed = store.delete(record.id) ?: return
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = "Запись удалена",
                actionLabel = "ОТМЕНИТЬ",
                withDismissAction = true,
                duration = SnackbarDuration.Indefinite,
            )
            if (result == SnackbarResult.ActionPerformed) {
                haptics.confirm()
                store.restore(removed.first, removed.second)
            }
        }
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
                        text = stringResource(meta.titleRes).uppercase(),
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
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                UndoSnackbar(data)
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 1.dp,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = s.dp(18f), vertical = s.dp(12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp),
                        verticalArrangement = Arrangement.spacedBy(s.dp(8f)),
                    ) {
                        if (meta.screen == AppScreen.PotashWarehouse) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        haptics.tap()
                                        showFillDialog = true
                                    },
                                    enabled = potashFillState?.hasCalculation == true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = s.dp(46f)),
                                    shape = RoundedCornerShape(s.dp(16f)),
                                    contentPadding = PaddingValues(horizontal = s.dp(10f), vertical = s.dp(6f)),
                                ) {
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_warehouse),
                                            contentDescription = null,
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .size(s.dp(19f)),
                                        )
                                        AutoScaledText(
                                            text = "ЗАПОЛНЯЕМОСТЬ",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            textAlign = TextAlign.Center,
                                            minFontSize = 8.sp,
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .padding(horizontal = s.dp(20f)),
                                        )
                                    }
                                }
                                FilledTonalButton(
                                    onClick = {
                                        haptics.tap()
                                        showPotashCalcDialog = true
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = s.dp(46f)),
                                    shape = RoundedCornerShape(s.dp(16f)),
                                    contentPadding = PaddingValues(horizontal = s.dp(10f), vertical = s.dp(6f)),
                                ) {
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_calculate),
                                            contentDescription = null,
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .size(s.dp(19f)),
                                        )
                                        AutoScaledText(
                                            text = "РАССЧИТАТЬ",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .padding(horizontal = s.dp(22f)),
                                        )
                                    }
                                }
                            }
                        }
                        if (meta.screen == AppScreen.OtherTransfers) {
                            FilledTonalButton(
                                onClick = {
                                    haptics.tap()
                                    showTextDialog = true
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = s.dp(46f)),
                                shape = RoundedCornerShape(s.dp(16f)),
                                contentPadding = PaddingValues(horizontal = s.dp(10f), vertical = s.dp(6f)),
                            ) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_text),
                                        contentDescription = null,
                                        modifier = Modifier
                                            .align(Alignment.CenterStart)
                                            .size(s.dp(19f)),
                                    )
                                    AutoScaledText(
                                        text = stringResource(R.string.btn_text_record).uppercase(),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .padding(horizontal = s.dp(22f)),
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                        ) {
                        OutlinedButton(
                            onClick = {
                                haptics.tap()
                                showClearDialog = true
                            },
                            enabled = items.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = s.dp(52f)),
                            shape = RoundedCornerShape(s.dp(16f)),
                            contentPadding = PaddingValues(horizontal = s.dp(10f), vertical = s.dp(8f)),
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_delete),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .size(s.dp(19f)),
                                )
                                AutoScaledText(
                                    text = stringResource(R.string.btn_clear_all).uppercase(),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(horizontal = s.dp(22f)),
                                )
                            }
                        }
                        Button(
                            onClick = {
                                haptics.tap()
                                showAddDialog = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = s.dp(52f)),
                            shape = RoundedCornerShape(s.dp(16f)),
                            contentPadding = PaddingValues(horizontal = s.dp(10f), vertical = s.dp(8f)),
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_add),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .size(s.dp(20f)),
                                )
                                AutoScaledText(
                                    text = stringResource(R.string.btn_add_record).uppercase(),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(horizontal = s.dp(22f)),
                                )
                            }
                        }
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Симметричная плашка-сводка
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 12.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_schedule),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (items.isEmpty()) {
                                    "Автоочистка записей через 12 ч"
                                } else {
                                    "Записей: ${items.size} · автоочистка через 12 ч"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Start,
                            )
                            if (meta.screen == AppScreen.OtherTransfers && items.size > 1) {
                                Text(
                                    text = "Зажмите карточку и потяните — порядок",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                    textAlign = TextAlign.Start,
                                )
                            }
                        }
                    }
                }

                // В складе хлористого калия поиск не нужен: там карточки расчёта,
                // а не список записей. Ищем только там, где записей действительно много.
                if (items.size > 2 && meta.screen != AppScreen.PotashWarehouse) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        shape = RoundedCornerShape(16.dp),
                        placeholder = {
                            Text(
                                text = "Поиск по записям",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        trailingIcon = if (query.isNotEmpty()) {
                            {
                                IconButton(onClick = { haptics.tap(); query = "" }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_close),
                                        contentDescription = "Очистить",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        } else {
                            null
                        },
                    )
                }

                if (items.isEmpty()) {
                    EmptyRecordsState(
                        iconRes = meta.iconRes,
                        description = if (meta.screen == AppScreen.PotashWarehouse) {
                            "Для полного расчёта введите исходные данные, затем нажмите кнопку «РАССЧИТАТЬ».\n" +
                                "После расчёта будет доступен просмотр 3D-рендера заполняемости склада."
                        } else {
                            null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (visibleItems.isEmpty() && query.isNotBlank()) {
                            item {
                                Text(
                                    text = "Ничего не найдено по запросу «$query»",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                )
                            }
                        }
                        items(visibleItems, key = { it.id }) { record ->
                            val canDrag = reorderEnabled &&
                                record.payloadJson.isBlank() &&
                                visibleItems.size > 1
                            SwipeableRecordCard(
                                record = record,
                                percentLabel = if (isPotashCalcCard(record)) potashPercentLabel else null,
                                isPartOfTransport = ExportDisplay.isPartOfTransport(meta.key, record.title),
                                shownTitle = ExportDisplay.displayTitle(meta.key, record.title),
                                shownNote = PotashDisplay.displayNote(meta.key, record.title, record.note),
                                onEdit = {
                                    haptics.tap()
                                    editingRecord = record
                                },
                                onDelete = { removeWithUndo(record) },
                                modifier = Modifier
                                    .zIndex(if (draggingId == record.id) 1f else 0f)
                                    .graphicsLayer {
                                        translationY = if (draggingId == record.id) dragOffset else 0f
                                    }
                                    .then(
                                        if (canDrag) {
                                            Modifier.pointerInput(record.id) {
                                                detectDragGesturesAfterLongPress(
                                                    onDragStart = {
                                                        haptics.threshold()
                                                        draggingId = record.id
                                                        dragOffset = 0f
                                                    },
                                                    onDrag = { change, amount ->
                                                        change.consume()
                                                        dragOffset += amount.y
                                                        val info = listState.layoutInfo
                                                        val current = info.visibleItemsInfo.firstOrNull {
                                                            it.key == record.id
                                                        } ?: return@detectDragGesturesAfterLongPress
                                                        val draggedCenter = current.offset + dragOffset + current.size / 2f
                                                        val target = info.visibleItemsInfo.firstOrNull { item ->
                                                            item.key != record.id &&
                                                                draggedCenter >= item.offset &&
                                                                draggedCenter <= item.offset + item.size
                                                        } ?: return@detectDragGesturesAfterLongPress
                                                        val from = orderIds.indexOf(record.id)
                                                        val to = orderIds.indexOf(target.key as? Long ?: -1L)
                                                        if (from >= 0 && to >= 0 && from != to) {
                                                            orderIds = orderIds.toMutableList().also {
                                                                it.add(to, it.removeAt(from))
                                                            }
                                                            // сдвиг компенсируем, чтобы карточка не «прыгала» под пальцем
                                                            dragOffset -= (target.offset - current.offset)
                                                            haptics.tap()
                                                        }
                                                    },
                                                    onDragEnd = {
                                                        draggingId = null
                                                        dragOffset = 0f
                                                        store.saveOrder(meta.key, orderIds)
                                                        haptics.confirm()
                                                    },
                                                    onDragCancel = {
                                                        draggingId = null
                                                        dragOffset = 0f
                                                    },
                                                )
                                            }
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .then(if (draggingId == record.id) Modifier else Modifier.animateItem()),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        if (meta.screen == AppScreen.Export || meta.screen == AppScreen.LocalRb) {
            ExportRecordDialog(
                onDismiss = {
                    haptics.tap()
                    showAddDialog = false
                },
                showDirection = meta.screen == AppScreen.Export,
                showDocument = meta.screen == AppScreen.LocalRb,
                onConfirm = { title, note, direction, document ->
                    haptics.confirm()
                    store.add(meta.key, title, note, ExportPayload.build(direction, document))
                    nowMs = System.currentTimeMillis()
                    showAddDialog = false
                },
            )
        } else if (meta.screen == AppScreen.PackingSites) {
            PackingRecordDialog(
                onDismiss = {
                    haptics.tap()
                    showAddDialog = false
                },
                onConfirm = { title, note ->
                    haptics.confirm()
                    store.add(meta.key, title, note)
                    nowMs = System.currentTimeMillis()
                    showAddDialog = false
                },
            )
        } else if (meta.screen == AppScreen.PotashWarehouse) {
            PotashRecordDialog(
                onDismiss = {
                    haptics.tap()
                    showAddDialog = false
                },
                onConfirm = { title, note ->
                    haptics.confirm()
                    store.add(meta.key, title, note)
                    nowMs = System.currentTimeMillis()
                    showAddDialog = false
                },
            )
        } else if (meta.screen == AppScreen.Tare) {
            TareRecordDialog(
                onDismiss = {
                    haptics.tap()
                    showAddDialog = false
                },
                onConfirm = { title, note ->
                    haptics.confirm()
                    store.add(meta.key, title, note)
                    nowMs = System.currentTimeMillis()
                    showAddDialog = false
                },
            )
        } else if (meta.screen == AppScreen.OtherTransfers) {
            OtherTransferDialog(
                onDismiss = {
                    haptics.tap()
                    showAddDialog = false
                },
                onConfirm = { title, note ->
                    haptics.confirm()
                    store.add(meta.key, title, note)
                    nowMs = System.currentTimeMillis()
                    showAddDialog = false
                },
            )
        } else {
            AddRecordDialog(
                hintText = meta.hintText,
                onDismiss = {
                    haptics.tap()
                    showAddDialog = false
                },
                onConfirm = { title, note ->
                    haptics.confirm()
                    store.add(meta.key, title, note)
                    nowMs = System.currentTimeMillis()
                    showAddDialog = false
                },
            )
        }
    }

    if (showTextDialog && meta.screen == AppScreen.OtherTransfers) {
        AddRecordDialog(
            hintText = "Например: ремонт пути, простой вагонов, замечание по смене",
            dialogTitle = "ТЕКСТОВАЯ ЗАПИСЬ",
            titleLabel = "Текст записи",
            onDismiss = {
                haptics.tap()
                showTextDialog = false
            },
            onConfirm = { title, note ->
                haptics.confirm()
                store.add(meta.key, title, note)
                nowMs = System.currentTimeMillis()
                showTextDialog = false
            },
        )
    }

    val recordToEdit = editingRecord
    if (recordToEdit != null) {
        if (meta.screen == AppScreen.Export || meta.screen == AppScreen.LocalRb) {
            ExportRecordDialog(
                initial = parseExportRecord(recordToEdit.title, recordToEdit.note),
                isEdit = true,
                showDirection = meta.screen == AppScreen.Export,
                showDocument = meta.screen == AppScreen.LocalRb,
                initialDirection = ExportPayload.direction(recordToEdit.payloadJson)?.short,
                initialDocument = ExportPayload.document(recordToEdit.payloadJson),
                onDismiss = {
                    haptics.tap()
                    editingRecord = null
                },
                onConfirm = { title, note, direction, document ->
                    haptics.confirm()
                    store.update(
                        recordToEdit.id,
                        title,
                        note,
                        ExportPayload.build(direction, document),
                    )
                    nowMs = System.currentTimeMillis()
                    editingRecord = null
                },
            )
        } else if (meta.screen == AppScreen.PackingSites) {
            PackingRecordDialog(
                initial = parsePackingRecord(recordToEdit.title, recordToEdit.note),
                isEdit = true,
                onDismiss = {
                    haptics.tap()
                    editingRecord = null
                },
                onConfirm = { title, note ->
                    haptics.confirm()
                    store.update(recordToEdit.id, title, note)
                    nowMs = System.currentTimeMillis()
                    editingRecord = null
                },
            )
        } else if (meta.screen == AppScreen.PotashWarehouse && isPotashCalcCard(recordToEdit)) {
            PotashCalculatorDialog(
                records = items,
                initialCalc = parsePotashCalcCard(recordToEdit),
                isEdit = true,
                onDismiss = {
                    haptics.tap()
                    editingRecord = null
                },
                onSave = { title, note ->
                    store.update(recordToEdit.id, title, note)
                    nowMs = System.currentTimeMillis()
                    editingRecord = null
                },
            )
        } else if (meta.screen == AppScreen.PotashWarehouse) {
            PotashRecordDialog(
                initial = parsePotashRecord(recordToEdit.title, recordToEdit.note),
                isEdit = true,
                onDismiss = {
                    haptics.tap()
                    editingRecord = null
                },
                onConfirm = { title, note ->
                    haptics.confirm()
                    store.update(recordToEdit.id, title, note)
                    nowMs = System.currentTimeMillis()
                    editingRecord = null
                },
            )
        } else if (meta.screen == AppScreen.Tare) {
            TareRecordDialog(
                initial = TareFields.parse(recordToEdit.title, recordToEdit.note),
                isEdit = true,
                onDismiss = {
                    haptics.tap()
                    editingRecord = null
                },
                onConfirm = { title, note ->
                    haptics.confirm()
                    store.update(recordToEdit.id, title, note)
                    nowMs = System.currentTimeMillis()
                    editingRecord = null
                },
            )
        } else if (
            meta.screen == AppScreen.OtherTransfers &&
            isStructuredOtherTransfer(recordToEdit.title, recordToEdit.note)
        ) {
            OtherTransferDialog(
                initialTitle = recordToEdit.title,
                initialNote = recordToEdit.note,
                isEdit = true,
                onDismiss = {
                    haptics.tap()
                    editingRecord = null
                },
                onConfirm = { title, note ->
                    haptics.confirm()
                    store.update(recordToEdit.id, title, note)
                    nowMs = System.currentTimeMillis()
                    editingRecord = null
                },
            )
        } else if (meta.screen == AppScreen.OtherTransfers) {
            AddRecordDialog(
                hintText = "Например: ремонт пути, простой вагонов, замечание по смене",
                dialogTitle = "ТЕКСТОВАЯ ЗАПИСЬ",
                titleLabel = "Текст записи",
                initialTitle = recordToEdit.title,
                initialNote = recordToEdit.note,
                isEdit = true,
                onDismiss = {
                    haptics.tap()
                    editingRecord = null
                },
                onConfirm = { title, note ->
                    haptics.confirm()
                    store.update(recordToEdit.id, title, note)
                    nowMs = System.currentTimeMillis()
                    editingRecord = null
                },
            )
        } else {
            AddRecordDialog(
                hintText = meta.hintText,
                initialTitle = recordToEdit.title,
                initialNote = recordToEdit.note,
                isEdit = true,
                onDismiss = {
                    haptics.tap()
                    editingRecord = null
                },
                onConfirm = { title, note ->
                    haptics.confirm()
                    store.update(recordToEdit.id, title, note)
                    nowMs = System.currentTimeMillis()
                    editingRecord = null
                },
            )
        }
    }

    if (showFillDialog && potashFillState != null) {
        PotashFillDialog(
            percentLabel = potashFillState.percentLabel,
            tonnesLabel = potashFillState.tonnesLabel,
            onDismiss = {
                haptics.tap()
                showFillDialog = false
            },
        )
    }

    if (showPotashCalcDialog && meta.screen == AppScreen.PotashWarehouse) {
        PotashCalculatorDialog(
            records = items,
            initialCalc = PotashCalcFields(),
            isEdit = false,
            onDismiss = {
                haptics.tap()
                showPotashCalcDialog = false
            },
            onSave = { title, note ->
                store.add(meta.key, title, note)
                nowMs = System.currentTimeMillis()
                showPotashCalcDialog = false
            },
        )
    }

    if (showClearDialog) {
        ClearAllDialog(
            count = items.size,
            onDismiss = {
                haptics.tap()
                showClearDialog = false
            },
            onConfirm = {
                haptics.confirm()
                val moved = store.clearSection(meta.key)
                showClearDialog = false
                if (moved > 0) {
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            message = "Удалено записей: $moved",
                            duration = SnackbarDuration.Short,
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun EmptyRecordsState(
    iconRes: Int,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    val s = LocalUiScale.current
    val iconBox = if (s.isCompactHeight) 52f else 64f
    Column(
        // Прокрутка: на малой высоте (альбомная ориентация, разложенные складные
        // телефоны) длинная подсказка не обрезается, а прокручивается.
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = s.dp(12f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(s.dp(iconBox)),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(s.dp(iconBox * 0.47f)),
                )
            }
        }
        Spacer(modifier = Modifier.height(s.dp(if (s.isCompactHeight) 10f else 16f)))
        Text(
            text = if (description != null) "Нет данных для расчёта" else "Записей пока нет",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = description
                ?: "Нажмите «ДОБАВИТЬ ЗАПИСЬ».\nНажмите на запись для редактирования или смахните влево/вправо для удаления.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            // На планшете/в альбомной ориентации строки не растягиваем на всю ширину
            modifier = Modifier.widthIn(max = 520.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableRecordCard(
    record: JournalRecord,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    shownTitle: String = record.title,
    shownNote: String = record.note,
    isPartOfTransport: Boolean = false,
    percentLabel: String? = null,
) {
    val haptics = rememberHaptics()
    val s = LocalUiScale.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) {
                haptics.confirm()
                onDelete()
                true
            } else {
                false
            }
        },
    )

    // Виброотклик при пересечении порога удаления
    LaunchedEffect(dismissState.targetValue) {
        if (dismissState.targetValue != SwipeToDismissBoxValue.Settled) {
            haptics.threshold()
        }
    }

    val shape = RoundedCornerShape(20.dp)

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.fillMaxWidth(),
        enableDismissFromStartToEnd = true,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            val armed = dismissState.targetValue != SwipeToDismissBoxValue.Settled
            val bg by animateColorAsState(
                targetValue = if (armed) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                label = "swipe_bg",
            )
            val iconScale by animateFloatAsState(
                targetValue = if (armed) 1.22f else 0.9f,
                animationSpec = spring(dampingRatio = 0.6f, stiffness = 400f),
                label = "swipe_icon_scale",
            )
            val iconAlign = when (dismissState.dismissDirection) {
                SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                else -> Alignment.CenterStart
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(bg)
                    .padding(horizontal = 24.dp),
                contentAlignment = iconAlign,
            ) {
                if (dismissState.dismissDirection != SwipeToDismissBoxValue.Settled) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = "Удалить",
                        tint = if (armed) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            },
                    )
                }
            }
        },
    ) {
        val isCalcCard = isPotashCalcCard(record)
        val cardHeight = if (isCalcCard) (if (percentLabel != null) 126f else 98f) else 86f
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
        // Карточка «часть отгрузки»: скобка слева, связывает её с транспортом выше
        if (isPartOfTransport) {
            TransportPartBracket(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                modifier = Modifier
                    .width(s.dp(15f))
                    // начинаем чуть выше карточки, чтобы скобка «дотягивалась» до транспорта сверху
                    .height(s.dp(cardHeight + 10f))
                    .offset(y = s.dp(-10f)),
            )
        }
        Surface(
            shape = shape,
            color = if (isCalcCard) {
                lerp(
                    MaterialTheme.colorScheme.surfaceContainerLow,
                    MaterialTheme.colorScheme.secondaryContainer,
                    0.75f,
                )
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
            border = if (isCalcCard) {
                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            } else {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
            },
            modifier = Modifier
                .weight(1f)
                .height(s.dp(cardHeight))
                .clip(shape)
                .clickable(onClick = onEdit),
        ) {
            val direction = remember(record.payloadJson) {
                ExportPayload.direction(record.payloadJson)
            }
            val hasDocument = remember(record.payloadJson) {
                ExportPayload.document(record.payloadJson) != null
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = s.dp(if (isCalcCard) 14f else 12f), vertical = s.dp(if (isCalcCard) 14f else 10f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(s.dp(if (isCalcCard) 6f else 3f), Alignment.CenterVertically),
            ) {
                if (percentLabel != null) {
                    // Заполняемость склада на конец смены — крупно по центру карточки расчёта.
                    // Размер шрифта масштабируется по экрану и ужимается под ширину карточки,
                    // чтобы «100 %» не обрезалось на узких/складных экранах.
                    AutoScaledText(
                        text = percentLabel,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = (26f * s.font).sp,
                            lineHeight = (30f * s.font).sp,
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        minFontSize = 13.sp,
                        maxSteps = 12,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                // Один кегль на все карточки: длинный текст переносится и обрезается,
                // а не мельчает — карточки выглядят одинаково
                Text(
                    text = shownTitle,
                    style = if (isCalcCard) {
                        MaterialTheme.typography.titleMedium.copy(
                            fontSize = (17f * s.font).sp,
                            lineHeight = (21f * s.font).sp,
                        )
                    } else {
                        MaterialTheme.typography.titleSmall.copy(
                            fontSize = (15f * s.font).sp,
                            lineHeight = (19f * s.font).sp,
                        )
                    },
                    fontWeight = FontWeight.Bold,
                    color = if (isCalcCard) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (shownNote.isNotBlank()) {
                    Text(
                        text = shownNote,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = (12f * s.font).sp,
                            lineHeight = (16f * s.font).sp,
                        ),
                        color = if (isCalcCard) {
                            MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.90f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

                // Прикреплённый документ — маленькая иконка справа в карточке
                if (hasDocument) {
                    Icon(
                        painter = painterResource(R.drawable.ic_document),
                        contentDescription = "Есть документ",
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                        modifier = Modifier
                            .padding(start = s.dp(6f))
                            .size(s.dp(13f)),
                    )
                }

                // Направление отгрузки — жирным шрифтом справа в карточке
                if (direction != null) {
                    Box(
                        modifier = Modifier
                            .padding(start = s.dp(6f))
                            .width(1.dp)
                            .height(s.dp(if (isCalcCard) 44f else 30f))
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                    )
                    AutoScaledText(
                        text = direction.short.uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        minFontSize = 7.sp,
                        maxSteps = 8,
                        modifier = Modifier
                            .padding(start = s.dp(8f))
                            .widthIn(max = s.dp(104f)),
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun AddRecordDialog(
    hintText: String,
    onDismiss: () -> Unit,
    onConfirm: (title: String, note: String) -> Unit,
    initialTitle: String = "",
    initialNote: String = "",
    isEdit: Boolean = false,
    dialogTitle: String? = null,
    titleLabel: String = "Описание записи",
) {
    var title by remember { mutableStateOf(initialTitle) }
    var note by remember { mutableStateOf(initialNote) }
    val focusRequester = remember { FocusRequester() }
    val haptics = rememberHaptics()

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    AnimatedDialog(onDismissRequest = onDismiss) { dismiss ->
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(if (isEdit) R.drawable.ic_check else R.drawable.ic_add),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                Text(
                    text = dialogTitle ?: if (isEdit) "РЕДАКТИРОВАТЬ ЗАПИСЬ" else "НОВАЯ ЗАПИСЬ",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(titleLabel) },
                    placeholder = { Text(hintText) },
                    singleLine = false,
                    maxLines = 2,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Примечание / объём (необязательно)") },
                    singleLine = false,
                    maxLines = 2,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (title.isNotBlank()) onConfirm(title, note)
                            else haptics.reject()
                        },
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = dismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        AutoScaledText("ОТМЕНА", style = MaterialTheme.typography.labelLarge, maxLines = 1, textAlign = TextAlign.Center)
                    }
                    Button(
                        onClick = {
                            if (title.isNotBlank()) onConfirm(title, note)
                            else haptics.reject()
                        },
                        enabled = title.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        AutoScaledText(if (isEdit) "СОХРАНИТЬ" else "ДОБАВИТЬ", style = MaterialTheme.typography.labelLarge, maxLines = 1, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClearAllDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AnimatedDialog(onDismissRequest = onDismiss) { dismiss ->
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                Text(
                    text = "ОЧИСТИТЬ ВСЁ?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = "Будут удалены все записи в этом разделе ($count).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = dismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        AutoScaledText("ОТМЕНА", style = MaterialTheme.typography.labelLarge, maxLines = 1, textAlign = TextAlign.Center)
                    }
                    Button(
                        onClick = onConfirm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        AutoScaledText("ОЧИСТИТЬ", style = MaterialTheme.typography.labelLarge, maxLines = 1, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun UndoSnackbar(data: SnackbarData) {
    val haptics = rememberHaptics()
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val appear = remember(data) { Animatable(0f) }
    val countdown = remember(data) { Animatable(1f) }

    LaunchedEffect(data) {
        haptics.tick()
        launch { appear.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 420f)) }
        countdown.animateTo(0f, tween(UNDO_TIMEOUT_MS, easing = LinearEasing))
        data.dismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = scheme.inverseSurface,
            contentColor = scheme.inverseOnSurface,
            shadowElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val p = appear.value
                    translationY = (1f - p) * with(density) { 40.dp.toPx() }
                    alpha = p.coerceIn(0f, 1f)
                },
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(scheme.errorContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = null,
                        tint = scheme.onErrorContainer,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = data.visuals.message,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                data.visuals.actionLabel?.let { label ->
                    TextButton(
                        onClick = {
                            haptics.confirm()
                            data.performAction()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = scheme.inversePrimary),
                    ) {
                        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.tap()
                            data.dismiss()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        progress = { countdown.value },
                        modifier = Modifier.size(28.dp),
                        color = scheme.inversePrimary,
                        trackColor = scheme.inverseOnSurface.copy(alpha = 0.16f),
                        strokeWidth = 2.5.dp,
                        strokeCap = StrokeCap.Round,
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "Закрыть",
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

private fun formatTime(timestampMs: Long): String {
    val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
    return formatter.format(Date(timestampMs))
}

private fun formatRemaining(createdAtMs: Long, nowMs: Long): String {
    val leftMs = (createdAtMs + RecordsStore.TTL_MS - nowMs).coerceAtLeast(0L)
    val totalMin = (leftMs / 60_000L).toInt()
    val hours = totalMin / 60
    val minutes = totalMin % 60
    return if (hours > 0) "ост. $hours ч $minutes мин" else "ост. $minutes мин"
}

/** Состояние заполняемости: процент в карточке расчёта, тоннаж и доступность 3D-окна. */
private data class PotashFillViewState(
    val percentLabel: String,
    val tonnesLabel: String,
    val hasCalculation: Boolean,
)
