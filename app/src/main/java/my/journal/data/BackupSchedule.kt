package my.journal.data

import android.content.Context

/**
 * Расписание резервных копий.
 *
 * Отдельный сервис-воркер не нужен: приложение и так открывают почти каждый день,
 * поэтому достаточно запомнить дату последней копии и напомнить при запуске, когда
 * прошла неделя. Так напоминание работает без разрешений и без фоновых процессов,
 * а значит не расходует батарею.
 */
object BackupSchedule {

    private const val PREFS = "journal_backup"
    private const val KEY_LAST = "last_backup_ms"
    private const val KEY_REMINDED = "last_reminder_ms"

    /** Раз в сколько дней напоминать. */
    const val INTERVAL_DAYS = 7

    /** Напоминание не чаще одного раза в сутки. */
    private const val REMINDER_COOLDOWN_MS = 24L * 60 * 60 * 1000

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Когда делали копию последний раз (0 — никогда). */
    fun lastBackupMs(context: Context): Long =
        prefs(context).getLong(KEY_LAST, 0L)

    /** Сколько дней прошло с последней копии (-1 — копий ещё не было). */
    fun daysSinceLastBackup(context: Context, nowMs: Long = System.currentTimeMillis()): Int {
        val last = lastBackupMs(context)
        if (last <= 0L) return -1
        return ((nowMs - last) / (24L * 60 * 60 * 1000)).toInt().coerceAtLeast(0)
    }

    /** Пора ли напоминать: копии не было никогда или прошло больше недели. */
    fun isDue(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val last = lastBackupMs(context)
        if (last <= 0L) return true
        return nowMs - last >= INTERVAL_DAYS * 24L * 60 * 60 * 1000
    }

    /** Отмечает, что копия создана — вызывается после успешного экспорта ZIP. */
    fun markBackupCreated(context: Context, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST, nowMs).apply()
    }

    /**
     * Стоит ли показать напоминание сейчас: копия просрочена и с прошлого
     * напоминания прошли сутки (чтобы не всплывало при каждом запуске).
     */
    fun shouldRemind(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!isDue(context, nowMs)) return false
        val reminded = prefs(context).getLong(KEY_REMINDED, 0L)
        return nowMs - reminded >= REMINDER_COOLDOWN_MS
    }

    /** Фиксирует показ напоминания. */
    fun markReminded(context: Context, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_REMINDED, nowMs).apply()
    }

    /** Человеческая подпись состояния для настроек. */
    fun statusText(context: Context): String {
        val days = daysSinceLastBackup(context)
        return when {
            days < 0 -> "копий ещё не было"
            days == 0 -> "последняя копия сегодня"
            days == 1 -> "последняя копия вчера"
            days < 5 -> "последняя копия $days дня назад"
            else -> "последняя копия $days дней назад"
        }
    }
}
