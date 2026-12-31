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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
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
    animationsEnabled: Boolean,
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
                            animationsEnabled = animationsEnabled,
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
                            animationsEnabled = animationsEnabled,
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
    animationsEnabled: Boolean,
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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    // Свободное место по высоте отдаём полосе «движение смены»: контент прокручивается
    // сверху, полоса занимает остаток — пустоты внизу больше нет.
    val laneHeight = (maxHeight * 0.17f).coerceIn(56.dp, 150.dp)
    val showLane = maxHeight > 470.dp
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = s.dp(16f), vertical = s.dp(8f)),
        verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
    ) {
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

        // плитки 2 в ряд
        tiles.chunked(2).forEach { pair ->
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

        PrimaryAction(text = "+ НОВАЯ ЗАПИСЬ", onClick = { haptics.confirm(); onAdd() })
        Spacer(modifier = Modifier.height(s.dp(2f)))
    }
        if (showLane) {
            TransportLane(
                animationsEnabled = animationsEnabled,
                snapshot = snapshot,
                modifier = Modifier.height(laneHeight),
            )
        }
    }
    }
}

/* ————————————————— планшет / альбомная ориентация ————————————————— */

@Composable
private fun WideLayout(
    animationsEnabled: Boolean,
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
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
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
            TransportLane(
                animationsEnabled = animationsEnabled,
                snapshot = snapshot,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(s.dp(96f))
                    .padding(top = s.dp(10f)),
            )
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

@Composable
private fun HomeTileCard(
    tile: HomeTile,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalUiScale.current
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(s.dp(18f)),
        color = cs.surfaceContainerLow,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier
            .clip(RoundedCornerShape(s.dp(18f)))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = s.dp(92f))
                .padding(s.dp(12f)),
            verticalArrangement = Arrangement.spacedBy(s.dp(4f)),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(s.dp(9f)),
                    color = tile.accent.copy(alpha = 0.16f),
                    modifier = Modifier.size(s.dp(26f)),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(tile.iconRes),
                            contentDescription = null,
                            tint = tile.accent,
                            modifier = Modifier.size(s.dp(15f)),
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "›",
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurfaceVariant,
                )
            }
            AutoScaledText(
                text = tile.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface,
                maxLines = 1,
                minFontSize = 8.sp,
            )
            AutoScaledText(
                text = tile.value,
                style = MaterialTheme.typography.labelSmall,
                color = tile.accent,
                maxLines = 1,
                minFontSize = 7.5.sp,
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
        Triple("АНАЛИТИКА", R.drawable.ic_analytics, AppScreen.Analytics),
        Triple("АРХИВ", R.drawable.ic_archive, AppScreen.Archive),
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
                        .clip(RoundedCornerShape(s.dp(12f)))
                        .clickable(enabled = screen != null) {
                            if (screen != null) {
                                haptics.tap()
                                onNavigate(screen)
                            }
                        }
                        .padding(horizontal = s.dp(10f), vertical = s.dp(4f)),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (active) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier.size(s.dp(28f)),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(iconRes),
                                contentDescription = label,
                                tint = tint,
                                modifier = Modifier.size(s.dp(17f)),
                            )
                        }
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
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
                items(MainSections) { meta ->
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
        title = "ЭКСПОРТ",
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
        title = "ПО РБ",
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
        title = "ФАСОВКА",
        value = if (snapshot.packingCount == 0) {
            "нет записей"
        } else {
            "${snapshot.packingCount} записей · ${Numbers.tonnes(snapshot.packingTonnes)}"
        },
        iconRes = R.drawable.ic_packing,
        accent = Color(0xFF1B4F8A),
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
        title = "ПРОЧИЕ",
        value = if (snapshot.otherCount == 0) "нет записей" else "${snapshot.otherCount} записей",
        iconRes = R.drawable.ic_transfer,
        accent = Color(0xFF5D6B7A),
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
)

/* ————————————————— полоса «движение смены» ————————————————— */

/**
 * Полоса движения транспорта смены.
 *
 * Занимает свободное место под плитками и оживляет экран: полувагоны и машины едут
 * по линии, число единиц равно числу рейсов смены. Настройка «Анимация транспорта»
 * выключает движение — полоса остаётся статичной. Полоса живёт внутри Canvas,
 * поэтому анимация никогда не сдвигает раскладку.
 */
@Composable
private fun TransportLane(
    animationsEnabled: Boolean,
    snapshot: HomeSnapshot,
    modifier: Modifier = Modifier,
) {
    val s = LocalUiScale.current
    val units = (snapshot.exportCount + snapshot.rbCount + snapshot.packingCount).coerceIn(0, 5)
    val moving = animationsEnabled && units > 0

    val animatedPhase = if (moving) {
        val transition = rememberInfiniteTransition(label = "transport")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 11_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "transport_phase",
        )
        value
    } else {
        0f
    }

    val steel = MaterialTheme.colorScheme.primary
    val ice = MaterialTheme.colorScheme.primaryContainer
    val roadColor = MaterialTheme.colorScheme.outlineVariant
    val label = when {
        units == 0 -> "нет рейсов"
        units % 10 == 1 && units % 100 != 11 -> "$units рейс"
        units % 10 in 2..4 && units % 100 !in 12..14 -> "$units рейса"
        else -> "$units рейсов"
    }

    Surface(
        shape = RoundedCornerShape(s.dp(16f)),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = s.dp(12f), vertical = s.dp(8f)),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AutoScaledText(
                    text = "ДВИЖЕНИЕ СМЕНЫ",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    minFontSize = 7.sp,
                    modifier = Modifier.weight(1f),
                )
                AutoScaledText(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    minFontSize = 7.sp,
                    textAlign = TextAlign.End,
                )
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds(),
            ) {
                val w = size.width
                val h = size.height
                val roadY = h * 0.76f
                drawLine(
                    color = roadColor.copy(alpha = 0.75f),
                    start = Offset(0f, roadY),
                    end = Offset(w, roadY),
                    strokeWidth = 2f,
                )
                if (units == 0) return@Canvas
                val carW = (w * 0.17f).coerceAtLeast(28f)
                val carH = (h * 0.46f).coerceIn(8f, 40f)
                val gap = carW * 0.30f
                repeat(units) { index ->
                    val slot = if (moving) {
                        ((animatedPhase + index.toFloat() / units) % 1f)
                    } else {
                        (index + 0.5f) / units
                    }
                    val x = slot * (w + carW + gap) - carW - gap
                    val y = roadY - carH - 2f
                    drawRoundRect(
                        color = steel,
                        topLeft = Offset(x, y),
                        size = Size(carW, carH),
                        cornerRadius = CornerRadius(carH * 0.34f),
                    )
                    drawRoundRect(
                        color = ice,
                        topLeft = Offset(x + carW * 0.14f, y + carH * 0.26f),
                        size = Size(carW * 0.46f, carH * 0.2f),
                        cornerRadius = CornerRadius(carH * 0.1f),
                    )
                }
            }
        }
    }
}
