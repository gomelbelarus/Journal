package my.journal

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import my.journal.data.AppPreferences
import my.journal.data.DocumentStore
import my.journal.data.BackupSchedule
import android.widget.Toast
import my.journal.data.RecordsStore
import my.journal.data.ThemeMode
import my.journal.model.AppScreen
import my.journal.model.ShiftSchedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.journal.model.sectionMetaFor
import my.journal.report.ShiftReportGenerator
import my.journal.ui.components.FillOverlayHost
import my.journal.ui.components.HighlightOverlay
import my.journal.ui.components.UpdateSheetHost
import my.journal.ui.components.rememberHaptics
import my.journal.ui.screens.AnalyticsScreen
import my.journal.ui.screens.ShiftCloseScreen
import my.journal.ui.screens.AuditScreen
import my.journal.ui.screens.ArchiveScreen
import my.journal.ui.screens.HomeScreen
import my.journal.ui.screens.SectionRecordsScreen
import my.journal.ui.screens.SettingsScreen
import my.journal.ui.theme.JournalTheme
import my.journal.update.UpdateController

class MainActivity : ComponentActivity() {

    private lateinit var preferences: AppPreferences
    private lateinit var recordsStore: RecordsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = AppPreferences(this)
        recordsStore = RecordsStore(this)

        enableEdgeToEdge()

        // Автоматическая проверка обновлений из GitHub через 2 секунды после запуска
        UpdateController.autoCheck(this)

        // Напоминание о резервной копии: раз в неделю, не чаще раза в сутки
        if (BackupSchedule.shouldRemind(this)) {
            BackupSchedule.markReminded(this)
            Toast.makeText(
                this,
                "Пора сделать резервную копию журналов: Настройки → Резервное копирование",
                Toast.LENGTH_LONG,
            ).show()
        }

        setContent {
            val haptics = rememberHaptics()
            var settings by remember { mutableStateOf(preferences.load()) }
            var showHighlight by remember { mutableStateOf(!preferences.hasSeenHighlight()) }
            var backStack by remember { mutableStateOf<List<AppScreen>>(listOf(AppScreen.Home)) }
            var isPopping by remember { mutableStateOf(false) }

            val currentScreen = backStack.last()

            fun navigateTo(destination: AppScreen) {
                if (backStack.last() == destination) return
                isPopping = false
                backStack = backStack + destination
            }

            fun navigateBack() {
                if (backStack.size > 1) {
                    isPopping = true
                    backStack = backStack.dropLast(1)
                }
            }

            val systemDark = isSystemInDarkTheme()
            val isDark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            // Чистка документов, на которые больше не ссылается ни одна запись журнала или архива
            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) {
                    val referenced = buildString {
                        recordsStore.records.forEach { append(it.payloadJson) }
                        recordsStore.archive.forEach { append(it.payloadJson) }
                    }
                    DocumentStore.pruneUnused(this@MainActivity, referenced)
                }
            }

            LaunchedEffect(isDark) {
                val style = if (isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    )
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            // Любой системный свайп «назад» возвращает в предыдущее окно, а не закрывает приложение
            BackHandler(enabled = !showHighlight && backStack.size > 1) {
                haptics.tap()
                navigateBack()
            }

            JournalTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
            ) {
            // Явный Box на всё окно: экраны, оверлеи и окно рендера лежат слоями друг над другом
            Box(modifier = Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = currentScreen,
                    transitionSpec = {
                        val enterAnim = tween<androidx.compose.ui.unit.IntOffset>(
                            durationMillis = 320,
                            easing = FastOutSlowInEasing,
                        )
                        val exitAnim = tween<androidx.compose.ui.unit.IntOffset>(
                            durationMillis = 280,
                            easing = FastOutSlowInEasing,
                        )
                        val fadeInSpec = tween<Float>(durationMillis = 260, easing = FastOutSlowInEasing)
                        val fadeOutSpec = tween<Float>(durationMillis = 210, easing = FastOutSlowInEasing)
                        val scaleInSpec = tween<Float>(durationMillis = 320, easing = FastOutSlowInEasing)
                        val scaleOutSpec = tween<Float>(durationMillis = 260, easing = FastOutSlowInEasing)

                        if (isPopping) {
                            (slideInHorizontally(enterAnim) { -it / 5 } +
                                fadeIn(fadeInSpec) +
                                scaleIn(scaleInSpec, initialScale = 0.96f)) togetherWith
                                (slideOutHorizontally(exitAnim) { it / 4 } +
                                    fadeOut(fadeOutSpec) +
                                    scaleOut(scaleOutSpec, targetScale = 0.97f))
                        } else {
                            (slideInHorizontally(enterAnim) { it / 4 } +
                                fadeIn(fadeInSpec) +
                                scaleIn(scaleInSpec, initialScale = 0.96f)) togetherWith
                                (slideOutHorizontally(exitAnim) { -it / 5 } +
                                    fadeOut(fadeOutSpec) +
                                    scaleOut(scaleOutSpec, targetScale = 0.97f))
                        }
                    },
                    label = "screen_transition",
                ) { screen ->
                    when (screen) {
                        AppScreen.Home -> HomeScreen(
                            store = recordsStore,
                            onNavigate = ::navigateTo,
                            onShare = { shareApp() },
                        )

                        AppScreen.Analytics -> AnalyticsScreen(
                            store = recordsStore,
                            onBack = ::navigateBack,
                            onOpenAudit = { navigateTo(AppScreen.Audit) },
                        )

                        AppScreen.Audit -> AuditScreen(
                            store = recordsStore,
                            onBack = ::navigateBack,
                        )

                        AppScreen.ShiftClose -> ShiftCloseScreen(
                            store = recordsStore,
                            onBack = ::navigateBack,
                            onOpenAudit = { navigateTo(AppScreen.Audit) },
                        )

                        AppScreen.Archive -> ArchiveScreen(
                            store = recordsStore,
                            onBack = ::navigateBack,
                        )

                        AppScreen.Settings -> SettingsScreen(
                            settings = settings,
                            store = recordsStore,
                            onSettingsChange = { updated ->
                                settings = updated
                                preferences.save(updated)
                            },
                            onBack = ::navigateBack,
                        )

                        else -> {
                            val meta = sectionMetaFor(screen)
                            if (meta != null) {
                                SectionRecordsScreen(
                                    meta = meta,
                                    store = recordsStore,
                                    onBack = ::navigateBack,
                                )
                            }
                        }
                    }
                }

                // Двухстраничный динамический Highlight при первом запуске (без текстовых описаний)
                androidx.compose.animation.AnimatedVisibility(
                    visible = showHighlight,
                    enter = fadeIn(tween(240)),
                    exit = fadeOut(tween(280, easing = FastOutSlowInEasing)) +
                        scaleOut(tween(280, easing = FastOutSlowInEasing), targetScale = 0.96f),
                ) {
                    HighlightOverlay(
                        onFinish = {
                            preferences.markHighlightSeen()
                            showHighlight = false
                        },
                    )
                }

                // Модальное окно обновления (как в A-Browser / Kucha / GomelBus)
                UpdateSheetHost()

                // Окно 3D-рендера склада: рисуется в корне, поэтому кнопка «Поделиться» всегда в кадре
                FillOverlayHost()
            }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Автоочистка записей старше 12 часов при каждом открытии/возврате в приложение
        recordsStore.pruneExpired()
        // При повторном открытии приложения (с паузой 20 с против перезапуска при повороте)
        UpdateController.autoCheck(this)
    }

    private fun shareApp() {
        recordsStore.pruneExpired()
        ShiftReportGenerator.shareCurrentShift(
            context = this,
            records = recordsStore.records,
            shiftInfo = ShiftSchedule.currentShift(),
        )
    }
}
