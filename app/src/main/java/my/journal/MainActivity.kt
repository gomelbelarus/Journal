package my.journal

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import my.journal.data.AppPreferences
import my.journal.data.ThemeMode
import my.journal.model.AppScreen
import my.journal.model.sectionMetaFor
import my.journal.ui.components.UpdateSheetHost
import my.journal.ui.screens.HomeScreen
import my.journal.ui.screens.SectionPlaceholderScreen
import my.journal.ui.screens.SettingsScreen
import my.journal.ui.theme.JournalTheme
import my.journal.update.UpdateController

class MainActivity : ComponentActivity() {

    private lateinit var preferences: AppPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = AppPreferences(this)

        enableEdgeToEdge()

        // Автоматическая проверка обновлений из GitHub через 2 секунды после запуска
        UpdateController.autoCheck(this)

        setContent {
            var settings by remember { mutableStateOf(preferences.load()) }
            var currentScreen by remember { mutableStateOf<AppScreen>(AppScreen.Home) }

            val systemDark = isSystemInDarkTheme()
            val isDark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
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

            BackHandler(enabled = currentScreen != AppScreen.Home) {
                currentScreen = AppScreen.Home
            }

            JournalTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
            ) {
                AnimatedContent(
                    targetState = currentScreen,
                    transitionSpec = {
                        if (targetState == AppScreen.Home) {
                            (slideInHorizontally { -it / 5 } + fadeIn()) togetherWith
                                (slideOutHorizontally { it / 5 } + fadeOut())
                        } else {
                            (slideInHorizontally { it / 5 } + fadeIn()) togetherWith
                                (slideOutHorizontally { -it / 5 } + fadeOut())
                        }
                    },
                    label = "screen_transition",
                ) { screen ->
                    when (screen) {
                        AppScreen.Home -> HomeScreen(
                            animationsEnabled = settings.animationsEnabled,
                            rightHandedLandscape = settings.rightHandedLandscape,
                            onNavigate = { destination -> currentScreen = destination },
                            onShare = { shareApp() },
                        )

                        AppScreen.Settings -> SettingsScreen(
                            settings = settings,
                            onSettingsChange = { updated ->
                                settings = updated
                                preferences.save(updated)
                            },
                            onBack = { currentScreen = AppScreen.Home },
                        )

                        else -> {
                            val meta = sectionMetaFor(screen)
                            if (meta != null) {
                                SectionPlaceholderScreen(
                                    meta = meta,
                                    onBack = { currentScreen = AppScreen.Home },
                                )
                            }
                        }
                    }
                }

                // Модальное окно обновления (как в A-Browser / Kucha / GomelBus)
                UpdateSheetHost()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // При повторном открытии приложения (с паузой 20 с против перезапуска при повороте)
        UpdateController.autoCheck(this)
    }

    private fun shareApp() {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.app_name))
            putExtra(Intent.EXTRA_TEXT, getString(R.string.share_text))
        }
        val chooser = Intent.createChooser(sendIntent, getString(R.string.share_chooser_title))
        startActivity(chooser)
    }
}
