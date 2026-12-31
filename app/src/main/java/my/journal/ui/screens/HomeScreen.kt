package my.journal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.ui.geometry.Size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import my.journal.R
import my.journal.data.RecordsStore
import my.journal.model.AppScreen
import my.journal.model.MainSections
import my.journal.model.Numbers
import my.journal.model.PotashFill
import my.journal.model.ShiftInfo
import my.journal.model.ShiftSchedule
import my.journal.model.TareFields
import my.journal.ui.components.AutoScaledText
import my.journal.ui.components.PotashFillDialog
import my.journal.ui.components.UpdateCheckNotice
import my.journal.ui.components.computePotashSummary
import my.journal.ui.components.parseExportRecord
import my.journal.ui.components.parsePackingRecord
import my.journal.ui.components.rememberHaptics
import my.journal.ui.theme.LocalUiScale
import my.journal.update.UpdateController
import my.journal.update.UpdateState

/**
 * Главный экран «Пульт смены».
 *
 * Сверху — карточка смены: смена, время, отгруженные тонны, число записей и полоса
 * заполняемости чаши (тап открывает 3D-рендер). Ниже — плитки разделов со счётчиками
 * и суммами, кнопка «+ НОВАЯ ЗАПИСЬ» с выбором раздела и нижняя навигация.
 *
 * В альбомной ориентации и на раскрытых складных/планшетах включается двухпанельная
 * раскладка: слева смена, показатели и проверка журнала, справа плитки.
 */
@Composable
fun HomeScreen(
    store: RecordsStore,
    onNavigate: (AppScreen) -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalUiScale.current
    val haptics = rememberHaptics()

    // Живая смена: пересчитываем раз в 15 секунд, чтобы 07:30 / 19:30 не проскакивали
    var shiftInfo by remember { mutableStateOf(ShiftSchedule.currentShift()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            shiftInfo = ShiftSchedule.currentShift()
        }
    }

    val records = store.records
    val snapshot = remember(records) { homeSnapshot(records) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showFill by remember { mutableStateOf(false) }

    var updateState by remember { mutableStateOf<UpdateState>(UpdateController.state.value) }
    LaunchedEffect(Unit) {
        UpdateController.state.collect { updateState = it }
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
            val wide = maxWidth >= 600.dp
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f)) {
                    if (wide) {
                        WideLayout(
                            shiftInfo = shiftInfo,
                            snapshot = snapshot,
                            updateNotice = updateState,
                            onShare = onShare,
                            onNavigate = onNavigate,
                            onOpenFill = { showFill = true },
                            onAdd = { showAddSheet = true },
                        )
                    } else {
                        PhoneLayout(
                            shiftInfo = shiftInfo,
                            snapshot = snapshot,
                            updateNotice = updateState,
                            onShare = onShare,
                            onNavigate = onNavigate,
                            onOpenFill = { showFill = true },
                            onAdd = { showAddSheet = true },
                        )
                    }
                }
                HomeBottomBar(
                    onNavigate = onNavigate,
                )
            }
        }
    }

    if (showFill && snapshot.fillTonnes > 0.0) {
        PotashFillDialog(
            percentLabel = PotashFill.percentLabel(snapshot.fillTonnes),
            tonnesLabel = PotashFill.tonnesLabel(snapshot.fillTonnes),
            onDismiss = { showFill = false },
        )
    }

    if (showAddSheet) {
        AddRecordSheet(
            onDismiss = { showAddSheet = false },
            onPick = { screen ->
                haptics.tap()
                showAddSheet = false
                onNavigate(screen)
            },
        )
    }

}

/* ————————————————— данные экрана ————————————————— */

/** Показатели, которые видит пользователь на главном экране. */
private data class HomeSnapshot(
    val records: Int,
    val totalTonnes: Double,
    val exportCount: Int,
    val exportTonnes: Double,
    val rbCount: Int,
    val rbTonnes: Double,
    val packingCount: Int,
    val packingTonnes: Double,
    val potashCount: Int,
    val potashClosing: Double,
    val otherCount: Int,
    val tareCount: Int,
    val tareClosing: Int,
) {
    val fillTonnes: Double get() = if (potashClosing > 0.0) potashClosing else 0.0
}

private fun homeSnapshot(records: List<my.journal.data.JournalRecord>): HomeSnapshot {
    var exportCount = 0
    var exportTonnes = 0.0
    var rbCount = 0
    var rbTonnes = 0.0
    var packingCount = 0
    var packingTonnes = 0.0
    var otherCount = 0
    var tareCount = 0
    var tareClosing = 0

    records.forEach { rec ->
        when (rec.sectionKey) {
            "export" -> {
                exportCount++
                exportTonnes += parseExportRecord(rec.title, rec.note)
                    .quantity.replace(',', '.').toDoubleOrNull() ?: 0.0
            }
            "local_rb" -> {
                rbCount++
                rbTonnes += parseExportRecord(rec.title, rec.note)
                    .quantity.replace(',', '.').toDoubleOrNull() ?: 0.0
            }
            "packing_sites" -> {
                packingCount++
                packingTonnes += parsePackingRecord(rec.title, rec.note)
                    .quantity.replace(',', '.').toDoubleOrNull() ?: 0.0
            }
            "other_transfers" -> otherCount++
            "tare" -> {
                tareCount++
                tareClosing += TareFields.parse(rec.title, rec.note).closingInt
            }
        }
    }
    val potash = records.filter { it.sectionKey == "potash_warehouse" }
    val potashClosing = if (potash.isEmpty()) 0.0 else computePotashSummary(potash).total.closing

    return HomeSnapshot(
        records = records.size,
        totalTonnes = exportTonnes + rbTonnes + packingTonnes,
        exportCount = exportCount,
        exportTonnes = exportTonnes,
        rbCount = rbCount,
        rbTonnes = rbTonnes,
        packingCount = packingCount,
        packingTonnes = packingTonnes,
        potashCount = potash.size,
        potashClosing = potashClosing,
        otherCount = otherCount,
        tareCount = tareCount,
        tareClosing = tareClosing,
    )
}

/** Плитка раздела: иконка, название и живой счётчик. */
private data class HomeTile(
    val screen: AppScreen,
    val title: String,
    val value: String,
    val iconRes: Int,
    val accent: Color,
)

/* ————————————————— телефон ————————————————— */

@Composable
private fun PhoneLayout(
    shiftInfo: ShiftInfo,
    snapshot: HomeSnapshot,
    updateNotice: UpdateState,
    onShare: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
    onOpenFill: () -> Unit,
    onAdd: () -> Unit,
) {
    val s = LocalUiScale.current
    val haptics = rememberHaptics()
    val tiles = remember(snapshot) { buildTiles(snapshot) }
    val rows = remember(tiles) { tiles.chunked(2) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Обычный и высокий экран: плитки тянутся по высоте и заполняют экран целиком,
        // пустого места внизу нет. Низкий экран: компактные плитки и прокрутка,
        // чтобы ничего не обрезалось.
        val fills = maxHeight >= 640.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = s.dp(16f), vertical = s.dp(8f)),
            verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
        ) {
            if (fills) {
                HeaderRow(onShare = onShare)
                if (updateNotice is UpdateState.Available) {
                    UpdateCheckNotice(state = updateNotice)
                }
                ShiftHero(
                    shiftInfo = shiftInfo,
                    snapshot = snapshot,
                    onOpenFill = onOpenFill,
                )
                // Плитки распределяются по свободной высоте: карточки остаются
                // нормального размера, а пустое место уходит в промежутки между рядами
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    rows.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                        ) {
                            pair.forEach { tile ->
                                HomeTileCard(
                                    tile = tile,
                                    onClick = {
                                        haptics.tap()
                                        onNavigate(tile.screen)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
                PrimaryAction(text = "+ НОВАЯ ЗАПИСЬ", onClick = { haptics.confirm(); onAdd() })
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
                ) {
                    HeaderRow(onShare = onShare)
                    if (updateNotice is UpdateState.Available) {
                        UpdateCheckNotice(state = updateNotice)
                    }
                    ShiftHero(
                        shiftInfo = shiftInfo,
                        snapshot = snapshot,
                        onOpenFill = onOpenFill,
                    )
                    rows.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                        ) {
                            pair.forEach { tile ->
                                HomeTileCard(
                                    tile = tile,
                                    onClick = {
                                        haptics.tap()
                                        onNavigate(tile.screen)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(s.dp(88f)),
                                )
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                    PrimaryAction(text = "+ НОВАЯ ЗАПИСЬ", onClick = { haptics.confirm(); onAdd() })
                    Spacer(modifier = Modifier.height(s.dp(2f)))
                }
            }
        }
    }
}

/* ————————————————— планшет / альбомная ориентация ————————————————— */

@Composable
private fun WideLayout(
    shiftInfo: ShiftInfo,
    snapshot: HomeSnapshot,
    updateNotice: UpdateState,
    onShare: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
    onOpenFill: () -> Unit,
    onAdd: () -> Unit,
) {
    val s = LocalUiScale.current
    val haptics = rememberHaptics()
    val tiles = remember(snapshot) { buildTiles(snapshot) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = s.dp(18f), vertical = s.dp(10f)),
        horizontalArrangement = Arrangement.spacedBy(s.dp(14f)),
    ) {
        Column(
            modifier = Modifier
                .weight(0.38f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
        ) {
            HeaderRow(onShare = onShare)
            if (updateNotice is UpdateState.Available) {
                UpdateCheckNotice(state = updateNotice)
            }
            ShiftHero(shiftInfo = shiftInfo, snapshot = snapshot, onOpenFill = onOpenFill)
            KpiRow(snapshot = snapshot)
        }

        Column(
            modifier = Modifier
                .weight(0.62f)
                .fillMaxSize(),
        ) {
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
        // Промежуток между рядами ограничен: плитки не разъезжаются по экрану
        val paneGap = ((maxHeight - s.dp(256f)) / 3f).coerceIn(s.dp(10f), s.dp(34f))
        Column(
            modifier = Modifier
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(paneGap, Alignment.CenterVertically),
        ) {
            tiles.chunked(3).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                ) {
                    row.forEach { tile ->
                        HomeTileCard(
                            tile = tile,
                            onClick = {
                                haptics.tap()
                                onNavigate(tile.screen)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    PrimaryAction(text = "+ НОВАЯ ЗАПИСЬ", onClick = { haptics.confirm(); onAdd() })
                }
                Box(modifier = Modifier.weight(1f)) {
                    SecondaryAction(
                        text = "ЗАКРЫТЬ СМЕНУ",
                        onClick = {
                            haptics.tap()
                            onNavigate(AppScreen.ShiftClose)
                        },
                    )
                }
            }
        }
        }
        }
    }
}

/* ————————————————— блоки ————————————————— */

@Composable
private fun HeaderRow(onShare: () -> Unit) {
    val s = LocalUiScale.current
    val haptics = rememberHaptics()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            AutoScaledText(
                text = "ЖУРНАЛ СМЕНЫ",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = ShiftSchedule.currentShift().dateLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .size(s.dp(40f))
                .clip(CircleShape)
                .clickable { haptics.tap(); onShare() },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_share),
                    contentDescription = "ПОДЕЛИТЬСЯ",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(s.dp(19f)),
                )
            }
        }
    }
}

/** Карточка смены: смена, время, тонны и полоса заполняемости чаши. */
@Composable
private fun ShiftHero(
    shiftInfo: ShiftInfo,
    snapshot: HomeSnapshot,
    onOpenFill: () -> Unit,
) {
    val s = LocalUiScale.current
    val haptics = rememberHaptics()
    // Цвета Material 3: карточка смены — primaryContainer, без «чёрного» блока
    val heroBg = MaterialTheme.colorScheme.primaryContainer
    val heroText = MaterialTheme.colorScheme.onPrimaryContainer
    val fillPercent = PotashFill.cappedPercent(snapshot.fillTonnes)
    val hasFill = snapshot.fillTonnes > 0.0

    Surface(
        shape = RoundedCornerShape(s.dp(20f)),
        color = heroBg,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(s.dp(14f)),
            verticalArrangement = Arrangement.spacedBy(s.dp(4f)),
        ) {
            AutoScaledText(
                text = "${shiftInfo.shiftTitle.uppercase()} · ${if (shiftInfo.isDayShift) "ДЕНЬ" else "НОЧЬ"}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = heroText,
                maxLines = 1,
            )
            Text(
                text = "${shiftInfo.periodLabel} · смена идёт",
                style = MaterialTheme.typography.labelSmall,
                color = heroText.copy(alpha = 0.7f),
                maxLines = 1,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = s.dp(4f)),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Numbers.tonnes(snapshot.totalTonnes),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "отгружено · записей: ${snapshot.records}",
                        style = MaterialTheme.typography.labelSmall,
                        color = heroText.copy(alpha = 0.7f),
                    )
                }
                if (hasFill) {
                    Surface(
                        shape = RoundedCornerShape(s.dp(12f)),
                        color = heroText.copy(alpha = 0.12f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(s.dp(12f)))
                            .clickable { haptics.tap(); onOpenFill() },
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = s.dp(10f), vertical = s.dp(6f)),
                            horizontalAlignment = Alignment.End,
                        ) {
                            Text(
                                text = "чаша ${PotashFill.percentLabel(snapshot.fillTonnes)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = heroText,
                            )
                            Text(
                                text = "3D →",
                                style = MaterialTheme.typography.labelSmall,
                                color = heroText.copy(alpha = 0.7f),
                            )
                        }
                    }
                }
            }
            if (hasFill) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = s.dp(4f))
                        .height(s.dp(6f))
                        .clip(RoundedCornerShape(s.dp(3f)))
                        .background(heroText.copy(alpha = 0.18f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fillPercent.toFloat() / 100f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(s.dp(3f)))
                            .background(Color(0xFFC19A8B)),
                    )
                }
            }
        }
    }
}

@Composable
private fun KpiRow(snapshot: HomeSnapshot) {
    val s = LocalUiScale.current
    val items = listOf(
        snapshot.records.toString() to "записей",
        Numbers.tonnes(snapshot.totalTonnes) to "экспорт + РБ + фасовка",
        Numbers.tonnes(snapshot.potashClosing) to "в чаше",
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
    ) {
        items.forEach { (value, label) ->
            Surface(
                shape = RoundedCornerShape(s.dp(16f)),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.weight(1f),
            ) {
                Column(modifier = Modifier.padding(s.dp(10f))) {
                    AutoScaledText(
                        text = value,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        minFontSize = 8.sp,
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

/**
 * Плитка раздела на главном экране.
 *
 * Иконка крупная и по центру, ниже название и живая сводка — карточка выглядит
 * аккуратно при любой высоте и остаётся читаемой на телефоне и на планшете.
 */
@Composable
private fun HomeTileCard(
    tile: HomeTile,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalUiScale.current
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(s.dp(22f)),
        color = cs.surfaceContainerLow,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
            .clip(RoundedCornerShape(s.dp(22f)))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = s.dp(112f))
                .padding(horizontal = s.dp(12f), vertical = s.dp(14f)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = tile.accent.copy(alpha = 0.14f),
                modifier = Modifier.size(s.dp(56f)),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(tile.iconRes),
                        contentDescription = null,
                        tint = tile.accent,
                        modifier = Modifier.size(s.dp(30f)),
                    )
                }
            }
            Spacer(modifier = Modifier.height(s.dp(9f)))
            AutoScaledText(
                text = tile.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                minFontSize = 8.sp,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(s.dp(3f)))
            AutoScaledText(
                text = tile.value,
                style = MaterialTheme.typography.labelSmall,
                color = tile.accent,
                textAlign = TextAlign.Center,
                maxLines = 2,
                minFontSize = 7.5.sp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PrimaryAction(text: String, onClick: () -> Unit) {
    val s = LocalUiScale.current
    Surface(
        shape = RoundedCornerShape(s.dp(16f)),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(s.dp(16f)))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = s.dp(48f)),
            contentAlignment = Alignment.Center,
        ) {
            AutoScaledText(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary,
                maxLines = 1,
                minFontSize = 9.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = s.dp(10f)),
            )
        }
    }
}

@Composable
private fun SecondaryAction(text: String, onClick: () -> Unit) {
    val s = LocalUiScale.current
    Surface(
        shape = RoundedCornerShape(s.dp(16f)),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(s.dp(16f)))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = s.dp(48f)),
            contentAlignment = Alignment.Center,
        ) {
            AutoScaledText(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                minFontSize = 9.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = s.dp(10f)),
            )
        }
    }
}

/* ————————————————— нижняя навигация и лист разделов ————————————————— */

@Composable
private fun HomeBottomBar(onNavigate: (AppScreen) -> Unit) {
    val s = LocalUiScale.current
    val haptics = rememberHaptics()
    val items = listOf(
        Triple("ГЛАВНАЯ", R.drawable.ic_tile_journal, null),
        Triple("АРХИВ", R.drawable.ic_archive, AppScreen.Archive),
        Triple("АНАЛИТИКА", R.drawable.ic_analytics, AppScreen.Analytics),
        Triple("НАСТРОЙКИ", R.drawable.ic_settings, AppScreen.Settings),
    )
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(vertical = s.dp(6f)),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            items.forEach { (label, iconRes, screen) ->
                val active = screen == null
                val tint = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(s.dp(14f)))
                        .clickable(enabled = screen != null) {
                            if (screen != null) {
                                haptics.tap()
                                onNavigate(screen)
                            }
                        }
                        .padding(horizontal = s.dp(8f), vertical = s.dp(4f)),
                ) {
                    Surface(
                        shape = RoundedCornerShape(s.dp(16f)),
                        color = if (active) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier
                            .width(s.dp(56f))
                            .height(s.dp(32f)),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(iconRes),
                                contentDescription = label,
                                tint = tint,
                                modifier = Modifier.size(s.dp(23f)),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(s.dp(2f)))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = tint,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Нижний лист «+ НОВАЯ ЗАПИСЬ»: выбор раздела одним тапом. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddRecordSheet(
    onDismiss: () -> Unit,
    onPick: (AppScreen) -> Unit,
) {
    val s = LocalUiScale.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = s.dp(16f))
                .padding(bottom = s.dp(20f)),
            verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
        ) {
            AutoScaledText(
                text = "КУДА ДОБАВИТЬ ЗАПИСЬ",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = s.dp(420f)),
                contentPadding = PaddingValues(bottom = s.dp(8f)),
                verticalArrangement = Arrangement.spacedBy(s.dp(8f)),
            ) {
                items(MainSections.filter { it.screen != AppScreen.Archive }) { meta ->
                    Surface(
                        shape = RoundedCornerShape(s.dp(14f)),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(s.dp(14f)))
                            .clickable { onPick(meta.screen) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = s.dp(12f), vertical = s.dp(10f)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painter = painterResource(meta.iconRes),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(s.dp(20f)),
                            )
                            Spacer(modifier = Modifier.width(s.dp(10f)))
                            AutoScaledText(
                                text = stringResource(meta.titleRes).uppercase(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                minFontSize = 8.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "›",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/* ————————————————— плитки ————————————————— */

private fun buildTiles(snapshot: HomeSnapshot): List<HomeTile> = listOf(
    HomeTile(
        screen = AppScreen.Export,
        title = "ОТГРУЗКА ЭКСПОРТ",
        value = if (snapshot.exportCount == 0) {
            "нет записей"
        } else {
            "${snapshot.exportCount} записей · ${Numbers.tonnes(snapshot.exportTonnes)}"
        },
        iconRes = R.drawable.ic_export,
        accent = Color(0xFF1B4F8A),
    ),
    HomeTile(
        screen = AppScreen.LocalRb,
        title = "ОТГРУЗКА ПО РБ",
        value = if (snapshot.rbCount == 0) {
            "нет записей"
        } else {
            "${snapshot.rbCount} записей · ${Numbers.tonnes(snapshot.rbTonnes)}"
        },
        iconRes = R.drawable.ic_local_rb,
        accent = Color(0xFF1B4F8A),
    ),
    HomeTile(
        screen = AppScreen.PackingSites,
        title = "ФАСОВКА НА ПЛОЩАДКИ",
        value = if (snapshot.packingCount == 0) {
            "нет записей"
        } else {
            "${snapshot.packingCount} записей · ${Numbers.tonnes(snapshot.packingTonnes)}"
        },
        iconRes = R.drawable.ic_packing,
        accent = Color(0xFF1B4F8A),
    ),
    HomeTile(
        screen = AppScreen.Tare,
        title = "ТАРА",
        value = if (snapshot.tareCount == 0) {
            "нет записей"
        } else {
            "остаток ${snapshot.tareClosing} шт"
        },
        iconRes = R.drawable.ic_tare,
        accent = Color(0xFF5D6B7A),
    ),
    HomeTile(
        screen = AppScreen.PotashWarehouse,
        title = "СКЛАД КАЛИЯ",
        value = if (snapshot.potashCount == 0) {
            "нет записей"
        } else {
            "${PotashFill.percentLabel(snapshot.potashClosing)} · ${Numbers.tonnes(snapshot.potashClosing)}"
        },
        iconRes = R.drawable.ic_warehouse,
        accent = Color(0xFFC19A8B),
    ),
    HomeTile(
        screen = AppScreen.OtherTransfers,
        title = "ПРОЧИЕ ПЕРЕМЕЩЕНИЯ",
        value = if (snapshot.otherCount == 0) "нет записей" else "${snapshot.otherCount} записей",
        iconRes = R.drawable.ic_transfer,
        accent = Color(0xFF5D6B7A),
    ),
)
