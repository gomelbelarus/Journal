package my.journal.ui.screens

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import my.journal.BuildConfig
import my.journal.R
import my.journal.data.AppSettings
import my.journal.data.BackupSchedule
import my.journal.data.RecordsStore
import my.journal.data.ThemeMode
import my.journal.tile.JournalTileService
import my.journal.ui.components.AutoScaledText
import my.journal.ui.components.GrafikAboutDialog
import my.journal.ui.components.rememberHaptics
import my.journal.ui.theme.LocalUiScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Отметка времени для имени файла резервной копии. */
private fun backupStamp(): String =
    SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    store: RecordsStore,
    onSettingsChange: (AppSettings) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val s = LocalUiScale.current
    var showTileInstructions by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        // В архив попадают и журналы, и фотографии документов
        val ok = runCatching {
            val zip = store.exportBackupZip(context, backupStamp()) ?: error("Zip is null")
            context.contentResolver.openOutputStream(uri)?.use { out ->
                zip.inputStream().use { inp -> inp.copyTo(out) }
                out.flush()
            } ?: error("OutputStream is null")
        }.isSuccess
        if (ok) BackupSchedule.markBackupCreated(context)
        Toast.makeText(
            context,
            if (ok) "Резервная копия сохранена (журналы и документы)" else "Не удалось сохранить резервную копию",
            Toast.LENGTH_SHORT,
        ).show()
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val result = runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { inp ->
                inp.readBytes()
            } ?: return@runCatching null
            store.importBackup(context, bytes)
        }.getOrNull()
        val msg = if (result != null) {
            "Восстановлено: журналов ${result.first}, записей ${result.second}"
        } else {
            "Неверный файл резервной копии"
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        topBar = {
            TopAppBar(
                expandedHeight = s.dp(52f),
                title = {
                    AutoScaledText(
                        text = "Настройки",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Start,
                        maxLines = 1,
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
        // Компактная вёрстка: все 5 блоков помещаются на обычном телефоне без прокрутки
        // (verticalScroll сохранён как резерв для маленьких экранов и крупного системного шрифта).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = s.dp(16f), vertical = s.dp(6f)),
                verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
            ) {
                // Состояние: версия, резервная копия и напоминание — как в варианте S2
                SettingsStateStrip(store = store)

                SettingsGroupHeader("ВИД")

                // Тема оформления: 3 темы (Системная, Светлая, Тёмная — без AMOLED) + динамические цвета
                SettingsCard(title = "Тема оформления") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            ThemeChoiceTile(
                                mode = mode,
                                selected = settings.themeMode == mode,
                                onClick = {
                                    haptics.confirm()
                                    onSettingsChange(settings.copy(themeMode = mode))
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = s.dp(1f)),
                    )

                    SwitchRow(
                        title = "Цвета обоев (Material You)",
                        subtitle = "Динамическая палитра Android 12+",
                        checked = settings.dynamicColor,
                        onCheckedChange = {
                            haptics.toggle(it)
                            onSettingsChange(settings.copy(dynamicColor = it))
                        },
                    )
                }

                // Интерфейс (режим для правши включён постоянно и убран из настроек)
                SettingsCard(title = "Интерфейс") {
                    SwitchRow(
                        title = "Анимация транспорта",
                        subtitle = "Полувагоны и грузовые машины (вид сверху)",
                        checked = settings.animationsEnabled,
                        onCheckedChange = {
                            haptics.toggle(it)
                            onSettingsChange(settings.copy(animationsEnabled = it))
                        },
                    )
                }

                // Ознакомление: пошаговые подсказки по каждому разделу
                SettingsActionRow(
                    iconRes = R.drawable.ic_guide,
                    title = "Ознакомление",
                    subtitle = "Как считать и что нажимать — по шагам",
                    onClick = {
                        haptics.tap()
                        showGuide = true
                    },
                )

                // Плитка быстрого запуска в шторке
                SettingsCard(title = "Шторка быстрого запуска") {
                    FilledTonalButton(
                        onClick = {
                            haptics.tap()
                            requestAddQuickSettingsTile(
                                context = context,
                                onFallbackNeeded = { showTileInstructions = true },
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = s.dp(44f)),
                        contentPadding = PaddingValues(horizontal = s.dp(14f), vertical = s.dp(8f)),
                        shape = RoundedCornerShape(s.dp(14f)),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_tile_add),
                            contentDescription = null,
                            modifier = Modifier.size(s.dp(18f)),
                        )
                        Spacer(modifier = Modifier.width(s.dp(8f)))
                        AutoScaledText(
                            text = "ДОБАВИТЬ ПЛИТКУ В ШТОРКУ",
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }

                SettingsGroupHeader("ДАННЫЕ")

                // Резервное копирование журналов (проверка обновлений выполняется только автоматически)
                SettingsCard(title = "Резервное копирование журналов и документов") {
                    Text(
                        text = "Автобэкап: раз в ${BackupSchedule.INTERVAL_DAYS} дней · " +
                            BackupSchedule.statusText(context),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                    ) {
                        FilledTonalButton(
                            onClick = {
                                haptics.tap()
                                createBackupLauncher.launch("journal-backup-${backupStamp()}.zip")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = s.dp(44f)),
                            contentPadding = PaddingValues(horizontal = s.dp(12f), vertical = s.dp(8f)),
                            shape = RoundedCornerShape(s.dp(14f)),
                        ) {
                            AutoScaledText(
                                text = "СОЗДАТЬ",
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                haptics.tap()
                                restoreBackupLauncher.launch(
                                    arrayOf("application/zip", "application/json", "application/octet-stream", "*/*"),
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = s.dp(44f)),
                            contentPadding = PaddingValues(horizontal = s.dp(12f), vertical = s.dp(8f)),
                            shape = RoundedCornerShape(s.dp(14f)),
                        ) {
                            AutoScaledText(
                                text = "ВОССТАНОВИТЬ",
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    // Копия — ZIP: журналы в JSON плюс фотографии документов
                    Text(
                        text = "Файл .zip: журналы и фотографии документов. Храните копию в защищённом месте.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = s.dp(2f), vertical = s.dp(2f)),
                    )
                }

                SettingsGroupHeader("ПРОЧЕЕ")

                // Разработчик: сведения о приложении и авторе
                SettingsActionRow(
                    iconRes = R.drawable.ic_developer,
                    title = stringResource(R.string.about_title),
                    subtitle = "О приложении, версии и обновлениях",
                    onClick = {
                        haptics.tap()
                        showAboutDialog = true
                    },
                )

                Spacer(modifier = Modifier.height(s.dp(4f)))
            }
        }
    }

    if (showTileInstructions) {
        AlertDialog(
            onDismissRequest = {
                haptics.tap()
                showTileInstructions = false
            },
            title = {
                AutoScaledText(text = "Добавление в шторку", style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Text(
                    text = "Опустите шторку уведомлений дважды, нажмите кнопку редактирования (карандаш) и перетащите плитку «Журнал» в активную область.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.tap()
                        showTileInstructions = false
                    },
                ) {
                    AutoScaledText("ПОНЯТНО", style = MaterialTheme.typography.labelLarge)
                }
            },
        )
    }

    if (showAboutDialog) {
        GrafikAboutDialog(onDismiss = { showAboutDialog = false })
    }

    if (showGuide) {
        GuideOverlay(onDismiss = { showGuide = false })
    }
}

/** Кликабельная строка-действие в стиле карточек настроек: иконка, заголовок, пояснение, шеврон. */
@Composable
private fun SettingsActionRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val s = LocalUiScale.current
    Surface(
        shape = RoundedCornerShape(s.dp(20f)),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = s.dp(56f))
                .clip(RoundedCornerShape(s.dp(20f)))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = s.dp(16f), vertical = s.dp(10f)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(s.dp(20f)),
            )
            Column(modifier = Modifier.weight(1f)) {
                AutoScaledText(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                )
                AutoScaledText(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(s.dp(20f)),
            )
        }
    }
}

@Composable
private fun ThemeChoiceTile(
    mode: ThemeMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalUiScale.current
    val scheme = MaterialTheme.colorScheme
    val background = when (mode) {
        ThemeMode.SYSTEM -> scheme.surfaceContainerLowest
        ThemeMode.LIGHT -> Color.White
        ThemeMode.DARK -> Color(0xFF1B1B1F)
    }
    val foreground = when (mode) {
        ThemeMode.SYSTEM -> scheme.onSurface
        ThemeMode.LIGHT -> Color(0xFF1B1B1F)
        ThemeMode.DARK -> Color(0xFFE5E2E6)
    }
    val borderColor by animateColorAsState(
        targetValue = if (selected) scheme.primary else foreground.copy(alpha = 0.18f),
        label = "theme_border",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (selected) 2.2.dp else 1.dp,
        label = "theme_border_w",
    )
    val dotColor by animateColorAsState(
        targetValue = if (selected) scheme.primary else foreground.copy(alpha = 0.12f),
        label = "theme_dot",
    )

    Surface(
        color = background,
        contentColor = foreground,
        shape = RoundedCornerShape(s.dp(15f)),
        border = BorderStroke(borderWidth, borderColor),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = s.dp(6f), vertical = s.dp(8f)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(s.dp(5f)),
        ) {
            if (mode == ThemeMode.SYSTEM) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(s.dp(3f)),
                ) {
                    ThemePreviewBox(Color.White, Color(0xFF1B1B1F), Modifier.weight(1f))
                    ThemePreviewBox(Color(0xFF1B1B1F), Color(0xFFE5E2E6), Modifier.weight(1f))
                }
            } else {
                ThemePreviewBox(background, foreground, Modifier.fillMaxWidth())
            }

            AutoScaledText(
                text = mode.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = foreground,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )

            Box(
                modifier = Modifier
                    .size(s.dp(15f))
                    .background(dotColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = selected,
                    enter = scaleIn(spring(dampingRatio = 0.55f)) + fadeIn(),
                    exit = scaleOut() + fadeOut(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(s.dp(10f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemePreviewBox(
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
) {
    val s = LocalUiScale.current
    Box(
        modifier = modifier
            .height(s.dp(30f))
            .background(bg, RoundedCornerShape(s.dp(8f)))
            .border(1.dp, fg.copy(alpha = 0.16f), RoundedCornerShape(s.dp(8f))),
        contentAlignment = Alignment.Center,
    ) {
        AutoScaledText(
            text = "Aa",
            color = fg,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val s = LocalUiScale.current
    Surface(
        shape = RoundedCornerShape(s.dp(20f)),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = s.dp(16f), vertical = s.dp(12f)),
            verticalArrangement = Arrangement.spacedBy(s.dp(8f)),
            horizontalAlignment = Alignment.Start,
        ) {
            AutoScaledText(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Start,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
            )
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val s = LocalUiScale.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = s.dp(10f)),
            verticalArrangement = Arrangement.spacedBy(1.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            AutoScaledText(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Start,
                maxLines = 1,
            )
            AutoScaledText(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start,
                maxLines = 2,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.scale((0.88f * s.layout).coerceIn(0.80f, 1.04f)),
        )
    }
}

private fun requestAddQuickSettingsTile(
    context: Context,
    onFallbackNeeded: () -> Unit,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val statusBarManager = context.getSystemService(StatusBarManager::class.java)
        if (statusBarManager != null) {
            val component = ComponentName(context, JournalTileService::class.java)
            statusBarManager.requestAddTileService(
                component,
                context.getString(R.string.tile_label),
                android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_tile_journal),
                context.mainExecutor,
            ) { resultCode ->
                val message = when (resultCode) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                        "Плитка «Журнал» добавлена в шторку"
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                        "Плитка «Журнал» уже есть в шторке"
                    else -> null
                }
                if (message != null) {
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
            return
        }
    }
    onFallbackNeeded()
}

/** Заголовок смысловой группы настроек. */
@Composable
private fun SettingsGroupHeader(text: String) {
    val s = LocalUiScale.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = s.dp(6f), top = s.dp(2f)),
    )
}

/**
 * Строка состояния: версия приложения, когда делали резервную копию и сколько
 * осталось до напоминания. Даёт ответ на «всё ли в порядке» без захода в разделы.
 */
@Composable
private fun SettingsStateStrip(store: RecordsStore) {
    val s = LocalUiScale.current
    val context = LocalContext.current
    val daysSince = BackupSchedule.daysSinceLastBackup(context)
    val progress = when {
        daysSince < 0 -> 0f
        else -> (daysSince.toFloat() / BackupSchedule.INTERVAL_DAYS).coerceIn(0f, 1f)
    }
    val left = (BackupSchedule.INTERVAL_DAYS - daysSince).coerceAtLeast(0)

    Surface(
        shape = RoundedCornerShape(s.dp(18f)),
        color = MaterialTheme.colorScheme.inverseSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(s.dp(14f)),
            verticalArrangement = Arrangement.spacedBy(s.dp(4f)),
        ) {
            AutoScaledText(
                text = "ВЕРСИЯ ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                maxLines = 1,
            )
            Text(
                text = BackupSchedule.statusText(context),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.72f),
            )
            Text(
                text = "архив: ${store.archive.size} смен · журнал: ${store.records.size} записей",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.72f),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = s.dp(4f))
                    .height(s.dp(5f))
                    .clip(RoundedCornerShape(s.dp(3f)))
                    .background(MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.18f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceAtLeast(0.02f))
                        .fillMaxSize()
                        .clip(RoundedCornerShape(s.dp(3f)))
                        .background(MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.65f)),
                )
            }
            Text(
                text = if (daysSince < 0) {
                    "копию ещё не делали"
                } else {
                    "до напоминания $left дн."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.72f),
            )
        }
    }
}
