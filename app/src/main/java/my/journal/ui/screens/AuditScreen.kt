package my.journal.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import my.journal.R
import my.journal.analytics.AuditIssue
import my.journal.analytics.AuditSeverity
import my.journal.analytics.JournalAudit
import my.journal.data.RecordsStore
import my.journal.ui.components.AutoScaledText
import my.journal.ui.components.rememberHaptics
import my.journal.ui.theme.LocalUiScale

/**
 * «ПРОВЕРКА ЖУРНАЛА»: один экран, на котором видно всё, что может испортить учёт —
 * переполнение чаши, отрицательные остатки, дубли, отгрузки без документа,
 * нулевые количества и даты из будущего. Каждая строка раскрывается в подробность.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AuditScreen(
    store: RecordsStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalUiScale.current
    val haptics = rememberHaptics()
    var expandedKey by remember { mutableStateOf<String?>(null) }

    val journal = store.records
    val archive = store.archive
    val issues: List<AuditIssue> = remember(journal, archive) {
        JournalAudit.check(journal, archive)
    }
    val errors = JournalAudit.count(issues, AuditSeverity.ERROR)
    val warnings = JournalAudit.count(issues, AuditSeverity.WARNING)
    val notices = JournalAudit.count(issues, AuditSeverity.INFO)
    val potashHint = remember(journal) { JournalAudit.potashHint(journal) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        topBar = {
            TopAppBar(
                expandedHeight = s.dp(54f),
                title = {
                    AutoScaledText(
                        text = "ПРОВЕРКА ЖУРНАЛА",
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = s.dp(16f),
                end = s.dp(16f),
                top = s.dp(6f),
                bottom = s.dp(16f),
            ),
            verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(s.dp(20f)),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(s.dp(14f)),
                        verticalArrangement = Arrangement.spacedBy(s.dp(8f)),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                        ) {
                            SeverityChip("ОШИБКИ", errors, Color(0xFFB3261E))
                            SeverityChip("ВНИМАНИЕ", warnings, Color(0xFFB26A00))
                            SeverityChip("ЗАМЕТКИ", notices, Color(0xFF5D6B7A))
                        }
                        if (potashHint != null) {
                            Text(
                                text = "Склад калия: $potashHint",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = "Проверено записей: ${journal.size} · смен в архиве: ${archive.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (issues.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(s.dp(20f)),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(s.dp(20f)),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(s.dp(8f)),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(s.dp(30f)),
                            )
                            AutoScaledText(
                                text = "ПРОБЛЕМ НЕ НАЙДЕНО",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = "Остатки не отрицательные, чаша не переполнена, " +
                                    "дублей и отгрузок без документа нет.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }

            items(issues) { issue ->
                val key = "${issue.severity}|${issue.title}|${issue.recordId ?: 0}|${issue.detail}"
                IssueCard(
                    issue = issue,
                    expanded = expandedKey == key,
                    onToggle = {
                        haptics.tap()
                        expandedKey = if (expandedKey == key) null else key
                    },
                )
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.SeverityChip(
    label: String,
    count: Int,
    color: Color,
) {
    val s = LocalUiScale.current
    Surface(
        shape = RoundedCornerShape(s.dp(12f)),
        color = color.copy(alpha = if (count > 0) 0.14f else 0.06f),
        border = BorderStroke(1.dp, color.copy(alpha = if (count > 0) 0.55f else 0.2f)),
        modifier = Modifier.weight(1f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = s.dp(8f), horizontal = s.dp(6f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = color,
            )
            AutoScaledText(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                minFontSize = 6.5.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun IssueCard(
    issue: AuditIssue,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val s = LocalUiScale.current
    val cs = MaterialTheme.colorScheme
    val accent = when (issue.severity) {
        AuditSeverity.ERROR -> Color(0xFFB3261E)
        AuditSeverity.WARNING -> Color(0xFFB26A00)
        AuditSeverity.INFO -> Color(0xFF5D6B7A)
    }

    Surface(
        shape = RoundedCornerShape(s.dp(16f)),
        color = cs.surfaceContainerLow,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(s.dp(16f)))
            .clickable(onClick = onToggle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(s.dp(12f)),
            verticalArrangement = Arrangement.spacedBy(s.dp(6f)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(s.dp(9f))
                        .clip(CircleShape)
                        .background(accent),
                )
                Spacer(modifier = Modifier.width(s.dp(8f)))
                AutoScaledText(
                    text = JournalAudit.severityLabel(issue.severity),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.weight(1f))
                AutoScaledText(
                    text = JournalAudit.sectionTitle(issue.sectionKey),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    minFontSize = 7.sp,
                    modifier = Modifier.widthIn(max = s.dp(150f)),
                    textAlign = TextAlign.End,
                )
            }
            Text(
                text = issue.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface,
            )
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(160)),
                exit = shrinkVertically(tween(180, easing = FastOutSlowInEasing)),
            ) {
                Text(
                    text = issue.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
            if (!expanded) {
                Text(
                    text = "нажмите, чтобы раскрыть",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.primary.copy(alpha = 0.7f),
                )
            }
        }
    }
}
