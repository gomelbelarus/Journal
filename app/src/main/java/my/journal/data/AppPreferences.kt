package my.journal.data

import android.content.Context

enum class ThemeMode(val storageValue: String, val label: String) {
    SYSTEM("system", "СИСТЕМА"),
    LIGHT("light", "СВЕТЛАЯ"),
    DARK("dark", "ТЁМНАЯ"),
    ;

    companion object {
        fun fromStorage(value: String?): ThemeMode =
            entries.firstOrNull { it.storageValue == value } ?: SYSTEM
    }
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
)

class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): AppSettings = AppSettings(
        themeMode = ThemeMode.fromStorage(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.storageValue)),
        dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, true),
    )

    fun save(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_THEME_MODE, settings.themeMode.storageValue)
            .putBoolean(KEY_DYNAMIC_COLOR, settings.dynamicColor)
            .apply()
    }

    /**
     * Highlight (окна функций с кнопкой «ДАЛЕЕ») показывается только при первой установке.
     * Ключ намеренно не меняется между версиями: иначе после обновления окна появились бы снова.
     */
    fun hasSeenHighlight(): Boolean = prefs.getBoolean(KEY_HIGHLIGHT_V1_1_SHOWN, false)

    fun markHighlightSeen() {
        prefs.edit().putBoolean(KEY_HIGHLIGHT_V1_1_SHOWN, true).apply()
    }

    private companion object {
        const val PREFS_NAME = "journal_prefs"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_DYNAMIC_COLOR = "dynamic_color"
        const val KEY_HIGHLIGHT_V1_1_SHOWN = "highlight_v1_1_shown"
    }
}
