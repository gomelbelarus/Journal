@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package my.journal.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import my.journal.analytics.RecordDetail
import my.journal.analytics.ShiftBrief
import my.journal.analytics.SummaryMetric
import my.journal.data.RecordsStore
import my.journal.ui.components.AutoScaledText
import my.journal.ui.components.rememberHaptics
import my.journal.ui.theme.LocalUiScale

/** Задержка между появлением соседних карточек при открытии раздела. */
private const val REVEAL_STEP_MS = 60L
/** Сколько первых карточек выстраивается «лесенкой»; остальные видны сразу. */
private const val REVEAL_STAGGER_ITEMS = 4

/**
 * Аналитика за месяц или год.
 *
 * Сверху вниз идут карточки смен: дата, название смены и краткая сводка. Карточка
 * раскрывается по нажатию — внутри подробная статистика именно этой смены. Ниже —
 * статистика за весь период: сводка с полосами, направления, марки, транспорт,
 * места отгрузки, фасовка, тара и склад хлористого калия.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    store: RecordsStore,
    onBack: () -> Unit,
    onOpenAudit: () -> Unit = {},
) {
    val s = LocalUiScale.current
    val haptics = rememberHaptics()

    var period by remember { mutableStateOf(AnalyticsPeriod.MONTH) }
    // Выбранный год для «ЗА ГОД»: null — текущий год, иначе один из годов архива
    var year by remember { mutableStateOf<Int?>(null) }
    var filter by remember { mutableStateOf(AnalyticsFilter.ALL) }
    var sort by remember { mutableStateOf(AnalyticsSort.DATE_ASC) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var expandedShift by remember { mutableStateOf<String?>(null) }
    // Какие карточки уже показались: при прокрутке вверх-вниз они не анимируются заново
    val revealedKeys = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }

    val archive = store.archive
    // Годы, за которые есть записи (плюс текущий) — от нового к старому
    val years = remember(archive) { ShiftAnalytics.availableYears(archive) }
    // Если выбранный год пропал из архива (например, записи удалили) — возвращаемся к текущему
    val selectedYear = year?.takeIf { it in years } ?: years.first()
    val data = remember(archive, period, filter, sort, selectedYear) {
        ShiftAnalytics.build(
            archive = archive,
            period = period,
            filter = filter,
            sort = sort,
            year = if (period == AnalyticsPeriod.YEAR) selectedYear else null,
        )
    }

    // Смена периода, года и фильтра — карточки раскрываем заново, показ анимаций начинается с нуля
    LaunchedEffect(period, year, filter, sort) {
        expandedShift = null
        revealedKeys.clear()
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
                    IconButton(onClick = {
                        haptics.tap()
                        onOpenAudit()
                    }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = "Проверка журнала",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box {
                        IconButton(onClick = {
                            haptics.tap()
                            sortMenuOpen = true
                        }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = "Сортировка смен",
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
            var revealIndex = 0

            item(key = "period") {
                RevealCard(key = "period", index = revealIndex++, revealed = revealedKeys) {
                    PeriodSwitcher(
                        period = period,
                        onPeriodChange = {
                            haptics.toggle(true)
                            period = it
                        },
                    )
                }
            }
            // Годы: показываем, только если в архиве есть записи за прошлые годы
            if (period == AnalyticsPeriod.YEAR && years.size > 1) {
                item(key = "year") {
                    RevealCard(key = "year", index = revealIndex++, revealed = revealedKeys) {
                        YearSwitcher(
                            years = years,
                            selected = selectedYear,
                            onSelect = {
                                haptics.tap()
                                year = it
                            },
                        )
                    }
                }
            }
            item(key = "filters") {
                RevealCard(key = "filters", index = revealIndex++, revealed = revealedKeys) {
                    FilterChips(
                        selected = filter,
                        onSelect = {
                            haptics.tap()
                            filter = it
                        },
                    )
                }
            }

            // 1. Карточки смен: дата + название смены + краткая сводка, по нажатию раскрываются
            data.shifts.forEach { shift ->
                val index = revealIndex++
                item(key = "shift_${shift.key}") {
                    RevealCard(
                        key = "shift_${shift.key}",
                        index = index,
                        revealed = revealedKeys,
                    ) {
                        ShiftCard(
                            shift = shift,
                            expanded = expandedShift == shift.key,
                            onToggle = {
                                haptics.tap()
                                expandedShift = if (expandedShift == shift.key) null else shift.key
                            },
                        )
                    }
                }
            }

            if (data.shifts.isEmpty() && data.cards.isEmpty()) {
                item(key = "empty") {
                    RevealCard(key = "empty", index = 0, revealed = revealedKeys) { EmptyState() }
                }
            }

            // 2. Статистика за весь период — ниже карточек смен
            if (data.cards.isNotEmpty() || data.shifts.isNotEmpty()) {
                item(key = "period_header") {
                    RevealCard(key = "period_header", index = revealIndex++, revealed = revealedKeys) {
                        SectionHeader(
                            title = "Статистика за период",
                            subtitle = data.periodLabel.lowercase(),
                        )
                    }
                }
                item(key = "summary") {
                    RevealCard(key = "summary", index = revealIndex++, revealed = revealedKeys) {
                        SummaryCard(data = data, period = period)
                    }
                }
                data.cards.forEach { card ->
                    val index = revealIndex++
                    item(key = "card_${card.key}") {
                        RevealCard(
                            key = "card_${card.key}",
                            index = index,
                            revealed = revealedKeys,
                        ) {
                            AnalyticsCardView(card = card, animateOnAppear = true)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Появление карточки сверху вниз.
 *
 * «Лесенка» работает только для первых карточек раздела — дальше содержимое видно сразу,
 * без ожидания. Карточка, которая уже показывалась, при повторной прокрутке не анимируется.
 */
@Composable
private fun RevealCard(
    key: String,
    index: Int,
    revealed: MutableMap<String, Boolean>,
    content: @Composable () -> Unit,
) {
    val alreadyRevealed = revealed[key] == true
    var visible by remember(key) { mutableStateOf(alreadyRevealed) }

    LaunchedEffect(key) {
        if (alreadyRevealed) {
            visible = true
            return@LaunchedEffect
        }
        val stagger = if (index < REVEAL_STAGGER_ITEMS) index * REVEAL_STEP_MS else 0
        if (stagger > 0) delay(stagger.toLong())
        visible = true
        revealed[key] = true
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(260, easing = FastOutSlowInEasing)) +
            slideInVertically(tween(320, easing = FastOutSlowInEasing)) { -it / 6 },
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

/**
 * Полоса прогресса с анимацией заполнения: стартует, когда карточка появляется
 * на экране, и заново заполняется при смене значения (например, при смене периода).
 */
@Composable
private fun FillingBar(
    target: Float,
    accent: Color,
    trigger: Any? = null,
    delayMs: Int = 0,
    shine: Boolean = false,
    heightDp: Float = 4f,
) {
    val s = LocalUiScale.current
    val progress = remember { Animatable(0f) }
    LaunchedEffect(target, trigger) {
        progress.snapTo(0f)
        if (delayMs > 0) delay(delayMs.toLong())
        progress.animateTo(
            targetValue = target.coerceIn(0f, 1f),
            animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
        )
    }

    // Блик по полосе: медленно пробегает светлая волна (только у самой крупной строки)
    val shineTransition = rememberInfiniteTransition(label = "bar_shine")
    val sweep by shineTransition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "bar_shine_x",
    )
    val fillBrush = if (shine) {
        Brush.linearGradient(
            colors = listOf(accent.copy(alpha = 0.7f), accent, accent.copy(alpha = 0.7f)),
            start = Offset(sweep * 260f, 0f),
            end = Offset(sweep * 260f + 130f, 0f),
        )
    } else {
        Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.85f)))
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(s.dp(heightDp))
            .clip(RoundedCornerShape(s.dp(3f)))
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.value)
                .height(s.dp(heightDp))
                .clip(RoundedCornerShape(s.dp(3f)))
                .background(fillBrush),
        )
    }
}

/** Карточка смены: дата и название смены сверху, подробности раскрываются по нажатию. */
@Composable
private fun ShiftCard(
    shift: ShiftBrief,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val s = LocalUiScale.current
    val cs = MaterialTheme.colorScheme
    val chevron by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "shift_chevron",
    )

    Surface(
        shape = RoundedCornerShape(s.dp(18f)),
        color = if (expanded) cs.surfaceContainer else cs.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (expanded) cs.primary.copy(alpha = 0.35f) else cs.outlineVariant.copy(alpha = 0.55f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(s.dp(12f)),
            verticalArrangement = Arrangement.spacedBy(s.dp(6f)),
        ) {
            // Дата + тоннаж + «шеврон»
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = shift.dateLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                        )
                        Spacer(modifier = Modifier.width(s.dp(6f)))
                        Text(
                            text = shift.shiftTitle,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.primary,
                        )
                    }
                    Text(
                        text = "${shift.stampLabel} · записей: ${shift.records}" +
                            if (shift.documents > 0) " · документов: ${shift.documents}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                if (shift.tonnes > 0) {
                    // Тоннаж «набегает» до значения при появлении карточки
                    val tonnesAnim = remember { Animatable(0f) }
                    LaunchedEffect(shift.key, shift.tonnes) {
                        tonnesAnim.snapTo(0f)
                        tonnesAnim.animateTo(
                            targetValue = shift.tonnes.toFloat(),
                            animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
                        )
                    }
                    AutoScaledText(
                        text = "${ShiftAnalytics.formatTonnes(tonnesAnim.value.toDouble())} т",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        minFontSize = 9.sp,
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = if (expanded) "Свернуть" else "Раскрыть",
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = s.dp(4f))
                        .size(s.dp(16f))
                        .rotate(chevron),
                )
            }

            // Краткая строка «что происходило»
            Text(
                text = shift.summaryLine,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )

            if (shift.chips.isNotEmpty()) {
                // FlowRow вместо Row: на узком экране и при крупном системном шрифте
                // «таблетки» переносятся на следующую строку, а не уползают за край карточки
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(s.dp(5f)),
                    verticalArrangement = Arrangement.spacedBy(s.dp(4f)),
                ) {
                    shift.chips.forEach { chip -> MiniChip(text = chip) }
                }
            }

            // Подробности смены: полосы заполняются при раскрытии
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(300, easing = FastOutSlowInEasing)) +
                    fadeIn(tween(240)),
                exit = shrinkVertically(tween(240, easing = FastOutSlowInEasing)) + fadeOut(tween(140)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = s.dp(4f)),
                    verticalArrangement = Arrangement.spacedBy(s.dp(8f)),
                ) {
                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                    if (shift.cards.isEmpty()) {
                        Text(
                            text = "В этой смене нет записей за выбранный фильтр",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    } else {
                        shift.cards.forEach { card ->
                            AnalyticsCardView(card = card, animateOnAppear = true, compact = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniChip(text: String) {
    val s = LocalUiScale.current
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = s.dp(7f), vertical = s.dp(2f)),
        )
    }
}

@Composable
private fun EmptyState() {
    val s = LocalUiScale.current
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

/**
 * Выбор года для просмотра «ЗА ГОД»: текущий и все прошлые годы, за которые в архиве есть записи.
 * Полоса прокручивается вбок, поэтому годы не ломают вёрстку.
 */
@Composable
private fun YearSwitcher(
    years: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val s = LocalUiScale.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(s.dp(6f)),
    ) {
        years.forEach { option ->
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
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    },
                ),
                modifier = Modifier
                    .heightIn(min = s.dp(34f))
                    .clickable { onSelect(option) },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = s.dp(14f), vertical = s.dp(6f)),
                ) {
                    AutoScaledText(
                        text = option.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        textAlign = TextAlign.Center,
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

/** Сводка за месяц или год: показатели с полосами, которые заполняются на глазах. */
@Composable
private fun SummaryCard(data: AnalyticsData, period: AnalyticsPeriod) {
    val s = LocalUiScale.current
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(s.dp(20f)),
        color = cs.surfaceContainerLow,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.6f)),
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
                    tint = cs.primary,
                    modifier = Modifier.size(s.dp(18f)),
                )
                Spacer(modifier = Modifier.width(s.dp(8f)))
                Column(modifier = Modifier.weight(1f)) {
                    AutoScaledText(
                        text = data.periodLabel.uppercase(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = buildString {
                            append(if (period == AnalyticsPeriod.MONTH) "Месяц" else "Год")
                            append(" · смен: ${data.shiftCount}")
                            append(" · записей: ${data.recordCount}")
                            if (data.documentCount > 0) append(" · документов: ${data.documentCount}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
            data.metrics.forEachIndexed { index, metric ->
                SummaryMetricRow(
                    metric = metric,
                    trigger = "${period}_${data.periodLabel}_${metric.value}",
                    delayMs = index * 60,
                )
            }
        }
    }
}

/** Строка сводки: по нажатию раскрывает записи, из которых сложился показатель. */
@Composable
private fun SummaryMetricRow(metric: SummaryMetric, trigger: Any?, delayMs: Int) {
    val s = LocalUiScale.current
    val cs = MaterialTheme.colorScheme
    val accent = Color(metric.accent)
    val hasRecords = metric.records.isNotEmpty()
    var open by remember(metric.label) { mutableStateOf(false) }
    val chevron by animateFloatAsState(
        targetValue = if (open) 90f else 0f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "summary_row_chevron",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(s.dp(8f)))
            .clickable(enabled = hasRecords) { open = !open },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = metric.label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                fontWeight = FontWeight.Medium,
                color = cs.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = metric.value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface,
            )
            if (hasRecords) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = if (open) "Свернуть" else "Показать записи",
                    tint = cs.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .padding(start = s.dp(4f))
                        .size(s.dp(13f))
                        .rotate(chevron),
                )
            }
        }
        Spacer(modifier = Modifier.height(s.dp(3f)))
        FillingBar(
            target = metric.progress,
            accent = accent,
            trigger = trigger,
            delayMs = delayMs,
        )

        AnimatedVisibility(
            visible = open,
            enter = expandVertically(tween(260, easing = FastOutSlowInEasing)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(140)),
        ) {
            RecordDetailsList(records = metric.records, accent = accent)
        }
    }
}

/**
 * Карточка статистики: заголовок складывается/раскрывается, а каждая строка
 * (например «Грузия») раскрывается в список записей, из которых сложился показатель.
 */
@Composable
private fun AnalyticsCardView(
    card: AnalyticsCard,
    animateOnAppear: Boolean,
    compact: Boolean = false,
) {
    val s = LocalUiScale.current
    val cs = MaterialTheme.colorScheme
    // по умолчанию карточки закрыты: раскрываются нажатием и тогда показывают кликабельные строки
    var expanded by rememberSaveable(card.key) { mutableStateOf(false) }
    val chevron by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "card_chevron",
    )

    Surface(
        shape = RoundedCornerShape(s.dp(if (compact) 14f else 18f)),
        color = cs.surfaceContainerLow,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(s.dp(if (compact) 10f else 12f)),
            verticalArrangement = Arrangement.spacedBy(s.dp(7f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(s.dp(10f)))
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
                        color = cs.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = card.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = if (expanded) "Свернуть" else "Раскрыть",
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier
                        .size(s.dp(16f))
                        .rotate(chevron),
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(280, easing = FastOutSlowInEasing)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(220, easing = FastOutSlowInEasing)) + fadeOut(tween(140)),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(s.dp(7f)),
                ) {
                    if (card.spark.size >= 2) {
                        FillSparkline(
                            points = card.spark,
                            accent = Color(card.accent),
                            caption = card.sparkCaption,
                        )
                    }
                    card.rows.forEachIndexed { index, row ->
                        AnalyticsRowView(
                            row = row,
                            accent = Color(card.accent),
                            delayMs = if (animateOnAppear) index * 70 else 0,
                            shine = index == 0,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Мини-график заполняемости чаши по сменам периода: линия с заливкой под ней,
 * точки смен и подпись с общей динамикой в п.п. Масштаб по вертикали — 0…100 %.
 */
@Composable
private fun FillSparkline(
    points: List<Float>,
    accent: Color,
    caption: String,
) {
    val s = LocalUiScale.current
    val cs = MaterialTheme.colorScheme
    val reveal = remember(points) { Animatable(0f) }
    LaunchedEffect(points) {
        reveal.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    }
    val height = s.dp(if (s.isCompactHeight) 44f else 56f)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(s.dp(3f)),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(s.dp(10f)))
                .background(cs.surfaceContainerHighest.copy(alpha = 0.45f))
                .padding(horizontal = s.dp(6f), vertical = s.dp(5f)),
        ) {
            if (points.size < 2) return@Canvas
            val stepX = size.width / (points.size - 1).toFloat()
            val usableH = size.height
            fun pointAt(i: Int): Offset {
                val value = points[i].coerceIn(0f, 100f) / 100f
                return Offset(i * stepX, usableH - usableH * value * reveal.value)
            }

            // Сетка 50 % — чтобы высота читалась без подписей
            drawLine(
                color = cs.outlineVariant.copy(alpha = 0.35f),
                start = Offset(0f, usableH * 0.5f),
                end = Offset(size.width, usableH * 0.5f),
                strokeWidth = 1f,
            )

            val path = androidx.compose.ui.graphics.Path()
            val fillPath = androidx.compose.ui.graphics.Path()
            val first = pointAt(0)
            path.moveTo(first.x, first.y)
            fillPath.moveTo(first.x, usableH)
            fillPath.lineTo(first.x, first.y)
            for (i in 1 until points.size) {
                val p = pointAt(i)
                path.lineTo(p.x, p.y)
                fillPath.lineTo(p.x, p.y)
            }
            fillPath.lineTo(size.width, usableH)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(accent.copy(alpha = 0.38f), accent.copy(alpha = 0.02f)),
                    startY = 0f,
                    endY = usableH,
                ),
            )
            drawPath(
                path = path,
                color = accent,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f),
            )
            points.indices.forEach { i ->
                val p = pointAt(i)
                val last = i == points.lastIndex
                drawCircle(
                    color = if (last) accent else accent.copy(alpha = 0.55f),
                    radius = if (last) 3.6f else 2.2f,
                    center = p,
                )
            }
        }
        AutoScaledText(
            text = caption,
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            maxLines = 1,
            minFontSize = 7.sp,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Строка показателя: по нажатию раскрывает записи, из которых она сложилась. */
@Composable
private fun AnalyticsRowView(
    row: AnalyticsRow,
    accent: Color,
    delayMs: Int,
    shine: Boolean,
) {
    val s = LocalUiScale.current
    val cs = MaterialTheme.colorScheme
    val hasRecords = row.records.isNotEmpty()
    var open by remember(row.label) { mutableStateOf(false) }
    val chevron by animateFloatAsState(
        targetValue = if (open) 90f else 0f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "row_chevron",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(s.dp(8f)))
            .clickable(enabled = hasRecords) { open = !open },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = row.label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = cs.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = row.value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface,
            )
            if (hasRecords) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = if (open) "Свернуть" else "Показать записи",
                    tint = cs.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .padding(start = s.dp(4f))
                        .size(s.dp(13f))
                        .rotate(chevron),
                )
            }
        }
        if (row.detail.isNotEmpty()) {
            Text(
                text = row.detail,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = cs.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(s.dp(3f)))
        FillingBar(
            target = row.progress,
            accent = accent,
            delayMs = delayMs,
            shine = shine,
        )

        AnimatedVisibility(
            visible = open,
            enter = expandVertically(tween(260, easing = FastOutSlowInEasing)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(140)),
        ) {
            RecordDetailsList(records = row.records, accent = accent)
        }
    }
}

/** Список записей, из которых сложился показатель: появляются по очереди. */
@Composable
private fun RecordDetailsList(records: List<RecordDetail>, accent: Color) {
    val s = LocalUiScale.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = s.dp(4f)),
        verticalArrangement = Arrangement.spacedBy(s.dp(6f)),
    ) {
        records.forEachIndexed { index, record ->
            var visible by remember(record.stampMs, record.title) { mutableStateOf(false) }
            LaunchedEffect(record.stampMs, record.title) {
                delay((index * 45L).coerceAtMost(360L))
                visible = true
            }
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                    slideInVertically(tween(260, easing = FastOutSlowInEasing)) { -it / 4 },
            ) {
                RecordDetailCard(record = record, accent = accent)
            }
        }
    }
}

/** Полные подробности одной записи: дата, смена, направление, текст записи и примечание. */
@Composable
private fun RecordDetailCard(record: RecordDetail, accent: Color) {
    val s = LocalUiScale.current
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(s.dp(12f)),
        color = cs.surfaceContainerHigh,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = s.dp(10f), vertical = s.dp(8f)),
            verticalArrangement = Arrangement.spacedBy(s.dp(3f)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = record.badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.width(s.dp(6f)))
                Text(
                    text = buildString {
                        append(record.dateLabel)
                        if (record.shiftTitle.isNotBlank()) append(" · ${record.shiftTitle}")
                        if (record.direction != null) append(" · ${record.direction}")
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = record.title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface,
            )
            if (record.note.isNotBlank()) {
                Text(
                    text = record.note,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = cs.onSurfaceVariant,
                )
            }
        }
    }
}
