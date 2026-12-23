package my.journal.ui.screens

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import my.journal.BuildConfig
import my.journal.R
import my.journal.data.AppSettings
import my.journal.data.ThemeMode
import my.journal.tile.JournalTileService
import my.journal.ui.components.ChangelogSheet
import my.journal.ui.components.UpdateCheckNotice
import my.journal.ui.components.WavyProgressBar
import my.journal.update.UpdateController
import my.journal.update.UpdateState
import my.journal.update.Updater

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showTileInstructions by remember { mutableStateOf(false) }
    var showChangelog by remember { mutableStateOf(false) }
    val updateState by UpdateController.state.collectAsState()
    val changelogEntries by UpdateController.changelog.collectAsState()
    val changelogLoading by UpdateController.changelogLoading.collectAsState()
    val checking = updateState is UpdateState.Checking

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.btn_settings),
                        style = MaterialTheme.typography.titleMedium,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Оформление
                SettingsCard(title = "Оформление Material 3") {
                    Text(
                        text = "Тема приложения",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val modes = ThemeMode.entries
                        modes.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = {
                                    onSettingsChange(settings.copy(themeMode = mode))
                                },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = modes.size,
                                ),
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    SwitchRow(
                        title = "Цвета обоев (Material You)",
                        subtitle = "Динамическая палитра Android 12+",
                        checked = settings.dynamicColor,
                        onCheckedChange = {
                            onSettingsChange(settings.copy(dynamicColor = it))
                        },
                    )
                }

                // Эргономика и анимация
                SettingsCard(title = "Интерфейс и управление") {
                    SwitchRow(
                        title = "Режим для правши",
                        subtitle = "В landscape и на планшете кнопки справа",
                        checked = settings.rightHandedLandscape,
                        onCheckedChange = {
                            onSettingsChange(settings.copy(rightHandedLandscape = it))
                        },
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    SwitchRow(
                        title = "Анимация транспорта",
                        subtitle = "Полувагоны и грузовые машины (вид сверху)",
                        checked = settings.animationsEnabled,
                        onCheckedChange = {
                            onSettingsChange(settings.copy(animationsEnabled = it))
                        },
                    )
                }

                // Плитка быстрого запуска в шторке
                SettingsCard(title = "Шторка быстрого запуска") {
                    Text(
                        text = "Добавьте иконку «Журнал» в панель быстрых настроек Android для мгновенного открытия приложения.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    FilledTonalButton(
                        onClick = {
                            requestAddQuickSettingsTile(
                                context = context,
                                onFallbackNeeded = { showTileInstructions = true },
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_tile_add),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "ДОБАВИТЬ ПЛИТКУ В ШТОРКУ",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                // Обновления из GitHub Releases
                SettingsCard(title = "Обновления") {
                    InfoLine("Установлено", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    InfoLine("Источник", "GitHub · ${Updater.repo}")
                    Text(
                        text = "Автоматическая проверка выполняется через 2 секунды после запуска приложения.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (checking) {
                            WavyProgressBar(progress = null)
                        } else {
                            UpdateCheckNotice(
                                state = updateState,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = { UpdateController.check(context, manual = true) },
                        enabled = !checking,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_update),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.update_check_btn),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            UpdateController.loadChangelog()
                            showChangelog = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_changelog),
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.update_changelog_btn),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                // О приложении
                SettingsCard(title = "О приложении") {
                    InfoLine("Название", stringResource(R.string.app_name))
                    InfoLine("Пакет", BuildConfig.APPLICATION_ID)
                    InfoLine("Версия", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    InfoLine("Минимум", "Android 12 (API 31)")
                    InfoLine("Архитектура", "Чистый Kotlin / универсальный APK (вкл. ARMv8)")
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showChangelog) {
        ChangelogSheet(
            entries = changelogEntries.ifEmpty { UpdateController.builtInChangelog },
            loading = changelogLoading,
            onDismiss = { showChangelog = false },
        )
    }

    if (showTileInstructions) {
        AlertDialog(
            onDismissRequest = { showTileInstructions = false },
            title = { Text("Добавление в шторку") },
            text = {
                Text(
                    "Опустите шторку уведомлений дважды, нажмите кнопку редактирования (карандаш) и перетащите плитку «Журнал» в активную область.",
                )
            },
            confirmButton = {
                TextButton(onClick = { showTileInstructions = false }) {
                    Text("ПОНЯТНО")
                }
            },
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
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
