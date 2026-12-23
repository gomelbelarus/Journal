package my.journal.ui.screens

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.widget.Toast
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
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import my.journal.R
import my.journal.data.AppSettings
import my.journal.data.ThemeMode
import my.journal.tile.JournalTileService
import my.journal.ui.components.UpdateCheckNotice
import my.journal.ui.components.WavyProgressBar
import my.journal.ui.components.rememberHaptics
import my.journal.update.UpdateController
import my.journal.update.UpdateState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    onOpenAbout: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var showTileInstructions by remember { mutableStateOf(false) }
    val updateState by UpdateController.state.collectAsState()
    val checking = updateState is UpdateState.Checking
    val showNotice = updateState is UpdateState.UpToDate || updateState is UpdateState.CheckError

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.btn_settings),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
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
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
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
                // Оформление: симметричная сетка тем 2×2 (Система, Светлая, Тёмная, AMOLED) в стиле Kucha
                SettingsCard(title = "Тема приложения") {
                    val modes = ThemeMode.entries
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ThemeChoiceTile(
                                mode = modes[0],
                                selected = settings.themeMode == modes[0],
                                onClick = {
                                    haptics.confirm()
                                    onSettingsChange(settings.copy(themeMode = modes[0]))
                                },
                                modifier = Modifier.weight(1f),
                            )
                            ThemeChoiceTile(
                                mode = modes[1],
                                selected = settings.themeMode == modes[1],
                                onClick = {
                                    haptics.confirm()
                                    onSettingsChange(settings.copy(themeMode = modes[1]))
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ThemeChoiceTile(
                                mode = modes[2],
                                selected = settings.themeMode == modes[2],
                                onClick = {
                                    haptics.confirm()
                                    onSettingsChange(settings.copy(themeMode = modes[2]))
                                },
                                modifier = Modifier.weight(1f),
                            )
                            ThemeChoiceTile(
                                mode = modes[3],
                                selected = settings.themeMode == modes[3],
                                onClick = {
                                    haptics.confirm()
                                    onSettingsChange(settings.copy(themeMode = modes[3]))
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 2.dp),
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

                // Анимация (режим для правши всегда активен и убран из настроек)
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
                            .heightIn(min = 52.dp),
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
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                // Обновления: без описания и без журнала обновлений — только кнопка проверки
                SettingsCard(title = "Обновления") {
                    AnimatedVisibility(visible = checking || showNotice) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 20.dp)
                                .padding(bottom = 8.dp),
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
                    }

                    FilledTonalButton(
                        onClick = {
                            haptics.tap()
                            UpdateController.check(context, manual = true)
                        },
                        enabled = !checking,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp),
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
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                // Кнопка «О приложении» (в стиле строк Kucha, ведёт на отдельный экран описания)
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(role = Role.Button) {
                                haptics.tap()
                                onOpenAbout()
                            }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_info),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = stringResource(R.string.about_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_right),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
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
                Text(
                    text = "Добавление в шторку",
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            text = {
                Text(
                    text = "Опустите шторку уведомлений дважды, нажмите кнопку редактирования (карандаш) и перетащите плитку «Журнал» в активную область.",
                    textAlign = TextAlign.Center,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.tap()
                        showTileInstructions = false
                    },
                ) {
                    Text("ПОНЯТНО")
                }
            },
        )
    }
}

@Composable
private fun ThemeChoiceTile(
    mode: ThemeMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val background = when (mode) {
        ThemeMode.SYSTEM -> scheme.surfaceContainerLowest
        ThemeMode.LIGHT -> Color.White
        ThemeMode.DARK -> Color(0xFF1B1B1F)
        ThemeMode.AMOLED -> Color.Black
    }
    val foreground = when (mode) {
        ThemeMode.SYSTEM -> scheme.onSurface
        ThemeMode.LIGHT -> Color(0xFF1B1B1F)
        else -> Color(0xFFE5E2E6)
    }
    val borderColor by animateColorAsState(
        targetValue = if (selected) scheme.primary else foreground.copy(alpha = 0.18f),
        label = "theme_border",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (selected) 2.5.dp else 1.dp,
        label = "theme_border_w",
    )
    val dotColor by animateColorAsState(
        targetValue = if (selected) scheme.primary else foreground.copy(alpha = 0.12f),
        label = "theme_dot",
    )

    Surface(
        color = background,
        contentColor = foreground,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(borderWidth, borderColor),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (mode == ThemeMode.SYSTEM) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ThemePreviewBox(Color.White, Color(0xFF1B1B1F), Modifier.weight(1f))
                    ThemePreviewBox(Color(0xFF1B1B1F), Color.White, Modifier.weight(1f))
                }
            } else {
                ThemePreviewBox(background, foreground, Modifier.fillMaxWidth())
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(18.dp)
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
                            modifier = Modifier.size(12.dp),
                        )
                    }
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
    Box(
        modifier = modifier
            .height(42.dp)
            .background(bg, RoundedCornerShape(10.dp))
            .border(1.dp, fg.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Aa",
            color = fg,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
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
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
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
