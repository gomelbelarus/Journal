package my.journal.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import my.journal.R
import my.journal.analytics.AuditSeverity
import my.journal.analytics.JournalAudit
import my.journal.data.RecordsStore
import my.journal.model.ShiftSchedule
import my.journal.report.ShiftReportGenerator
import my.journal.ui.components.AutoScaledText
import my.journal.ui.components.rememberHaptics
import my.journal.ui.theme.LocalUiScale

/**
 * «ЗАКРЫТИЕ СМЕНЫ» — мастер из трёх шагов вместо разрозненных действий:
 *  1. проверка журнала смены (те же правила, что в «ПРОВЕРКЕ ЖУРНАЛА»);
 *  2. отчёт PNG — формируется и сразу уходит в «Поделиться»;
 *  3. сохранение смены в архив.
 * Шаги можно проходить в любом порядке, статус каждого виден на экране.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ShiftCloseScreen(
    store: RecordsStore,
    onBack: () -> Unit,
    onOpenAudit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalUiScale.current
    val haptics = rememberHaptics()
    val context = LocalContext.current

    val shiftInfo = remember { ShiftSchedule.currentShift() }
    val records = store.records
    val issues = remember(records) { JournalAudit.check(records) }
    val errors = JournalAudit.count(issues, AuditSeverity.ERROR)
    val warnings = JournalAudit.count(issues, AuditSeverity.WARNING)

    var reportShared by remember { mutableStateOf(false) }
    var archived by remember { mutableStateOf(false) }
    var archivedCount by remember { mutableStateOf(0) }
    var statusText by remember { mutableStateOf("") }
    var savedShiftKey by remember { mutableStateOf<String?>(null) }

    // Запись смены в архив — один раз на экран, повторно не дублируем
    LaunchedEffect(archived) {
        if (archived) {
            delay(120)
            statusText = "Смена сохранена в архив · записей: $archivedCount"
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
                        text = "ЗАКРЫТИЕ СМЕНЫ",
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
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = s.dp(16f), vertical = s.dp(8f)),
                verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
            ) {
                // —— Карточка смены
                Surface(
                    shape = RoundedCornerShape(s.dp(20f)),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(s.dp(14f)),
                        verticalArrangement = Arrangement.spacedBy(s.dp(4f)),
                    ) {
                        AutoScaledText(
                            text = "${shiftInfo.shiftTitle} · ${shiftInfo.dateLabel}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = shiftInfo.periodLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Записей в смене: ${records.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // —— Шаг 1: проверка
                StepCard(
                    number = 1,
                    title = "ПРОВЕРКА",
                    done = errors == 0 && warnings == 0,
                    doneText = "Проблем нет",
                    actionText = "ОТКРЫТЬ ПРОВЕРКУ",
                    action = { haptics.tap(); onOpenAudit() },
                    secondaryText = if (issues.isEmpty()) {
                        "Журнал чист: остатки не отрицательные, дублей и отгрузок без документа нет"
                    } else {
                        "Ошибок: $errors · предупреждений: $warnings — просмотрите перед закрытием"
                    },
                    accent = if (errors > 0) Color(0xFFB3261E) else Color(0xFF1B4F8A),
                )

                // —— Шаг 2: отчёт PNG
                StepCard(
                    number = 2,
                    title = "ОТЧЁТ PNG",
                    done = reportShared,
                    doneText = "Отчёт сформирован",
                    actionText = "СФОРМИРОВАТЬ И ОТПРАВИТЬ",
                    action = {
                        if (records.isEmpty()) {
                            haptics.reject()
                            statusText = "В смене нет записей — отчёт будет пустым"
                        } else {
                            haptics.confirm()
                            ShiftReportGenerator.shareCurrentShift(context, records, shiftInfo)
                            reportShared = true
                            statusText = "Отчёт сформирован и передан в «Поделиться»"
                        }
                    },
                    secondaryText = "A4-PNG со всеми разделами смены, склад калия — с процентом заполняемости",
                    accent = Color(0xFF1B4F8A),
                )

                // —— Шаг 3: архив
                StepCard(
                    number = 3,
                    title = "АРХИВ",
                    done = archived,
                    doneText = if (archived) "Сохранено записей: $archivedCount" else "",
                    actionText = if (archived) "СОХРАНИТЬ ЕЩЁ РАЗ" else "СОХРАНИТЬ СМЕНУ В АРХИВ",
                    action = {
                        haptics.confirm()
                        val (count, replaced) = store.archiveCurrentShift(shiftInfo)
                        archived = count > 0
                        archivedCount = count
                        savedShiftKey = shiftInfo.shiftTitle
                        statusText = when {
                            count <= 0 -> "Нет активных записей за текущую смену"
                            replaced -> "Запись в архиве обновлена (${shiftInfo.shiftTitle}, записей: $count)"
                            else -> "${shiftInfo.shiftTitle} сохранена в архив (записей: $count)"
                        }
                    },
                    secondaryText = "Смена попадает в архив и в аналитику; повторное сохранение обновляет запись",
                    accent = Color(0xFF2E7D5B),
                )

                if (statusText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(s.dp(14f)),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(s.dp(12f)),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                ) {
                    OutlinedButton(
                        onClick = { haptics.tap(); onBack() },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = s.dp(46f)),
                        shape = RoundedCornerShape(s.dp(16f)),
                    ) {
                        AutoScaledText(
                            text = "ГОТОВО",
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(s.dp(8f)))
            }
        }
    }
}

/** Карточка шага мастера: номер, название, статус и одна кнопка действия. */
@Composable
private fun StepCard(
    number: Int,
    title: String,
    done: Boolean,
    doneText: String,
    actionText: String,
    action: () -> Unit,
    secondaryText: String,
    accent: Color,
) {
    val s = LocalUiScale.current
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(s.dp(18f)),
        color = cs.surfaceContainerLow,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(s.dp(12f)),
            verticalArrangement = Arrangement.spacedBy(s.dp(8f)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = if (done) accent else cs.surfaceContainerHighest,
                    modifier = Modifier.size(s.dp(26f)),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (done) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(s.dp(15f)),
                            )
                        } else {
                            Text(
                                text = number.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(s.dp(8f)))
                AutoScaledText(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (done && doneText.isNotBlank()) {
                    AutoScaledText(
                        text = doneText,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        maxLines = 1,
                        minFontSize = 6.5.sp,
                        textAlign = TextAlign.End,
                        modifier = Modifier.widthIn(max = s.dp(130f)),
                    )
                }
            }
            Text(
                text = secondaryText,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
            Button(
                onClick = action,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = s.dp(46f)),
                shape = RoundedCornerShape(s.dp(14f)),
                contentPadding = PaddingValues(horizontal = s.dp(12f), vertical = s.dp(6f)),
            ) {
                AutoScaledText(
                    text = actionText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    minFontSize = 8.sp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
