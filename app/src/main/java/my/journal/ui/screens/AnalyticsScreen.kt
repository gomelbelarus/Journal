package my.journal.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import my.journal.R
import my.journal.analytics.AnalyticsCard
import my.journal.analytics.AnalyticsData
import my.journal.analytics.AnalyticsFilter
import my.journal.analytics.AnalyticsPeriod
import my.journal.analytics.AnalyticsRow
import my.journal.analytics.AnalyticsSort
import my.journal.analytics.ShiftAnalytics
import my.journal.analytics.ShiftAnalyticsRow
import my.journal.data.RecordsStore
import my.journal.ui.components.AutoScaledText
import my.journal.ui.components.rememberHaptics
import my.journal.ui.theme.LocalUiScale

/**
 * Аналитика за месяц или год по архивным журналам смен: отгрузка (марки, направления,
 * транспорт, места), фасовка, тара, склад хлористого калия и разбивка по сменам.
 * Карточки появляются одна за другой сверху вниз.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    store: RecordsStore,
    onBack: () -> Unit,
) {
    val s = LocalUiScale.current
    val haptics = rememberHaptics()

    var period by remember { mutableStateOf(AnalyticsPeriod.MONTH) }
    var filter by remember { mutableStateOf(AnalyticsFilter.ALL) }
    var sort by remember { mutableStateOf(AnalyticsSort.DATE_DESC) }
    var sortMenuOpen by remember { mutableStateOf(false) }

    val archive = store.archive
    val data = remember(archive, period, filter, sort) {
        ShiftAnalytics.build(
            archive = archive,
            period = period,
            filter = filter,
            sort = sort,
        )
    }

    androidx.compose.material3.Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    AutoScaledText(
                        text = "АНАЛИТИКА",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        haptics.tap()
                        onBack()
                    }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "Назад",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = {
                            haptics.tap()
                            sortMenuOpen = true
                        }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = "Сортировка",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(
                            expanded = sortMenuOpen,
                            onDismissRequest = { sortMenuOpen = false },
                        ) {
                            AnalyticsSort.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (option == sort) FontWeight.Bold else FontWeight.Normal,
                                            color = if (option == sort) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                    },
                                    onClick = {
                                        haptics.confirm()
                                        sort = option
                                        sortMenuOpen = false
                                    },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(
                start = s.dp(16f),
                end = s.dp(16f),
                top = s.dp(4f),
                bottom = s.dp(24f),
            ),
            verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
        ) {
            item(key = "period") {
                PeriodSwitcher(
                    period = period,
                    onPeriodChange = {
                        haptics.toggle(true)
                        period = it
                    },
                )
            }
            item(key = "filters") {
                FilterChips(
                    selected = filter,
                    onSelect = {
                        haptics.tap()
                        filter = it
                    },
                )
            }
            item(key = "summary") {
                SummaryCard(data = data, period = period)
            }
            itemsIndexedCards(data.cards)

            if (data.shifts.isNotEmpty()) {
                item(key = "shifts_header") {
                    RevealCard(index = data.cards.size) {
                        SectionHeader(
                            title = "По сменам",
                            subtitle = "${data.shifts.size} смен в периоде",
                        )
                    }
                }
                itemsIndexedShifts(data.shifts, startIndex = data.cards.size + 1)
            }

            if (data.cards.isEmpty() && data.shifts.isEmpty()) {
                item(key = "empty") {
                    RevealCard(index = 0) {
                        Surface(
                            shape = RoundedCornerShape(s.dp(18f)),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(s.dp(18f)),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "За этот период в архиве ещё нет журналов смен",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(s.dp(6f)))
                                Text(
                                    text = "Сохраните смену кнопкой «ДОБАВИТЬ В АРХИВ» — и здесь появится статистика",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Поочерёдное появление карточек сверху вниз. */
@Composable
private fun RevealCard(
    index: Int,
    content: @Composable () -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay((index * 70L).coerceAtMost(700L))
        visible = true
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(320, easing = FastOutSlowInEasing)) +
            slideInVertically(tween(380, easing = FastOutSlowInEasing)) { -it / 6 },
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun PeriodSwitcher(
    period: AnalyticsPeriod,
    onPeriodChange: (AnalyticsPeriod) -> Unit,
) {
    val s = LocalUiScale.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(s.dp(16f)))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(s.dp(4f)),
        horizontalArrangement = Arrangement.spacedBy(s.dp(4f)),
    ) {
        AnalyticsPeriod.entries.forEach { option ->
            val selected = option == period
            Surface(
                shape = RoundedCornerShape(s.dp(13f)),
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = s.dp(40f))
                    .clickable { onPeriodChange(option) },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AutoScaledText(
                        text = if (option == AnalyticsPeriod.MONTH) "ЗА МЕСЯЦ" else "ЗА ГОД",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.padding(vertical = s.dp(8f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterChips(
    selected: AnalyticsFilter,
    onSelect: (AnalyticsFilter) -> Unit,
) {
    val s = LocalUiScale.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(s.dp(6f)),
    ) {
        AnalyticsFilter.entries.forEach { option ->
            val isSelected = option == selected
            Surface(
                shape = CircleShape,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    1.dp,
                    if (isSelected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = s.dp(32f))
                    .clickable { onSelect(option) },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AutoScaledText(
                        text = option.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        minFontSize = 6.5.sp,
                        maxSteps = 8,
                        modifier = Modifier.padding(horizontal = s.dp(2f), vertical = s.dp(6f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(data: AnalyticsData, period: AnalyticsPeriod) {
    val s = LocalUiScale.current
    Surface(
        shape = RoundedCornerShape(s.dp(20f)),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(s.dp(14f)),
            verticalArrangement = Arrangement.spacedBy(s.dp(8f)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_analytics),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(s.dp(18f)),
                )
                Spacer(modifier = Modifier.width(s.dp(8f)))
                Column(modifier = Modifier.weight(1f)) {
                    AutoScaledText(
                        text = data.periodLabel.uppercase(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = "${if (period == AnalyticsPeriod.MONTH) "Месяц" else "Год"} · смен: ${data.shiftCount} · записей: ${data.recordCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            SummaryGrid(data)
        }
    }
}

@Composable
private fun SummaryGrid(data: AnalyticsData) {
    val s = LocalUiScale.current
    val items = listOf(
        "ЭКСПОРТ" to "${ShiftAnalytics.formatTonnes(data.exportTonnes)} т",
        "ПО РБ" to "${ShiftAnalytics.formatTonnes(data.rbTonnes)} т",
        "ФАСОВКА" to "${ShiftAnalytics.formatTonnes(data.packingTonnes)} т",
        "ТАРА" to "${data.tareClosing} шт",
        "КАЛИЙ ПРИХОД" to "${ShiftAnalytics.formatTonnes(data.potashIncome)} т",
        "КАЛИЙ РАСХОД" to "${ShiftAnalytics.formatTonnes(data.potashOutgoing)} т",
    )
    Column(verticalArrangement = Arrangement.spacedBy(s.dp(6f))) {
        items.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(s.dp(6f))) {
                row.forEach { (label, value) ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AutoScaledText(
                            text = value,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            minFontSize = 8.sp,
                            maxSteps = 9,
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    val s = LocalUiScale.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = s.dp(4f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.width(s.dp(8f)))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.itemsIndexedCards(cards: List<AnalyticsCard>) {
    cards.forEachIndexed { index, card ->
        item(key = "card_${card.key}") {
            RevealCard(index = index + 1) {
                AnalyticsCardView(card)
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.itemsIndexedShifts(
    shifts: List<ShiftAnalyticsRow>,
    startIndex: Int,
) {
    shifts.forEachIndexed { index, shift ->
        item(key = "shift_${shift.timestampMs}_$index") {
            RevealCard(index = startIndex + index) {
                ShiftRowView(shift)
            }
        }
    }
}

@Composable
private fun AnalyticsCardView(card: AnalyticsCard) {
    val s = LocalUiScale.current
    Surface(
        shape = RoundedCornerShape(s.dp(18f)),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(s.dp(12f)),
            verticalArrangement = Arrangement.spacedBy(s.dp(7f)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(s.dp(10f))
                        .clip(CircleShape)
                        .background(Color(card.accent)),
                )
                Spacer(modifier = Modifier.width(s.dp(8f)))
                Column(modifier = Modifier.weight(1f)) {
                    AutoScaledText(
                        text = card.title.uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = card.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            card.rows.forEach { row -> AnalyticsRowView(row, Color(card.accent)) }
        }
    }
}

@Composable
private fun AnalyticsRowView(row: AnalyticsRow, accent: Color) {
    val s = LocalUiScale.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = row.label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = row.value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (row.detail.isNotEmpty()) {
            Text(
                text = row.detail,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(s.dp(3f)))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(s.dp(3f))
                .clip(RoundedCornerShape(s.dp(2f)))
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(row.progress)
                    .height(s.dp(3f))
                    .clip(RoundedCornerShape(s.dp(2f)))
                    .background(accent.copy(alpha = 0.85f)),
            )
        }
    }
}

@Composable
private fun ShiftRowView(shift: ShiftAnalyticsRow) {
    val s = LocalUiScale.current
    Surface(
        shape = RoundedCornerShape(s.dp(14f)),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = s.dp(12f), vertical = s.dp(9f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AutoScaledText(
                    text = shift.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = "${shift.dateLabel} · записей: ${shift.records}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "${ShiftAnalytics.formatTonnes(shift.tonnes)} т",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
