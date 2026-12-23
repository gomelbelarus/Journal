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
    val rightHandedLandscape: Boolean = true,
    val animationsEnabled: Boolean = true,
)

class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): AppSettings = AppSettings(
        themeMode = ThemeMode.fromStorage(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.storageValue)),
        dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, true),
        rightHandedLandscape = prefs.getBoolean(KEY_RIGHT_HANDED, true),
        animationsEnabled = prefs.getBoolean(KEY_ANIMATIONS, true),
    )

    fun save(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_THEME_MODE, settings.themeMode.storageValue)
            .putBoolean(KEY_DYNAMIC_COLOR, settings.dynamicColor)
            .putBoolean(KEY_RIGHT_HANDED, settings.rightHandedLandscape)
            .putBoolean(KEY_ANIMATIONS, settings.animationsEnabled)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "journal_prefs"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_DYNAMIC_COLOR = "dynamic_color"
        const val KEY_RIGHT_HANDED = "right_handed_landscape"
        const val KEY_ANIMATIONS = "animations_enabled"
    }
}
