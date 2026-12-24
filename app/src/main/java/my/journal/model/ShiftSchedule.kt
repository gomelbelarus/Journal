package my.journal.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ShiftInfo(
    val dateLabel: String,
    val shiftTitle: String,
    val periodLabel: String,
    val isDayShift: Boolean,
)

/**
 * Алгоритм непрерывного 4-бригадного цикла по 12 часов (07:30–19:30 и 19:30–07:30):
 * - 23.12.2026 07:30–19:30: Смена «Г» (день)
 * - 23.12.2026 19:30–07:30: Смена «В» (ночь)
 * - 24.12.2026 07:30–19:30: Смена «А» (день)
 * - 24.12.2026 19:30–07:30: Смена «Г» (ночь)
 * - 25.12.2026 07:30–19:30: Смена «Б» (день)
 * - 25.12.2026 19:30–07:30: Смена «А» (ночь)
 * - 26.12.2026 07:30–19:30: Смена «В» (день)
 * - 26.12.2026 19:30–07:30: Смена «Б» (ночь)
 * Далее цикл из 8 смен (4 суток) повторяется бесконечно.
 */
object ShiftSchedule {
    private val ANCHOR: LocalDateTime = LocalDateTime.of(2026, 12, 23, 7, 30)
    private const val SHIFT_SECONDS = 12L * 60L * 60L
    private val CYCLE = arrayOf("Г", "В", "А", "Г", "Б", "А", "В", "Б")
    private val RU_LOCALE = Locale("ru", "BY")
    private val DATE_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", RU_LOCALE)

    fun currentShift(now: LocalDateTime = LocalDateTime.now()): ShiftInfo {
        val elapsedSeconds = Duration.between(ANCHOR, now).seconds
        val slot = Math.floorDiv(elapsedSeconds, SHIFT_SECONDS)
        val idx = Math.floorMod(slot, CYCLE.size.toLong()).toInt()
        val isDay = idx % 2 == 0
        val letter = CYCLE[idx]
        val dateText = now.format(DATE_FORMATTER)
        val period = if (isDay) "Дневная · 07:30–19:30" else "Ночная · 19:30–07:30"

        return ShiftInfo(
            dateLabel = dateText,
            shiftTitle = "Смена «$letter»",
            periodLabel = period,
            isDayShift = isDay,
        )
    }

    fun shiftForTimestamp(timestampMs: Long): ShiftInfo {
        val dt = Instant.ofEpochMilli(timestampMs)
            .atZone(ZoneId.systemDefault())
            .toLocalDateTime()
        return currentShift(dt)
    }

    /**
     * Форматирует дату смены:
     *  - дневная (07:30–19:30): `24.12.2026`
     *  - ночная  (19:30–07:30): `24/25.12.2026` (или `30.11/01.12.2026`, `31.12.2026/01.01.2027` на границе месяца/года).
     */
    fun formatShiftDateRange(timestampMs: Long, isDayShift: Boolean): String {
        val dt = Instant.ofEpochMilli(timestampMs)
            .atZone(ZoneId.systemDefault())
            .toLocalDateTime()
        if (isDayShift) {
            return String.format(java.util.Locale.US, "%02d.%02d.%04d", dt.dayOfMonth, dt.monthValue, dt.year)
        }
        val start = if (dt.hour < 12) dt.toLocalDate().minusDays(1) else dt.toLocalDate()
        val end = start.plusDays(1)
        return when {
            start.year == end.year && start.monthValue == end.monthValue -> String.format(
                java.util.Locale.US,
                "%02d/%02d.%02d.%04d",
                start.dayOfMonth,
                end.dayOfMonth,
                start.monthValue,
                start.year,
            )
            start.year == end.year -> String.format(
                java.util.Locale.US,
                "%02d.%02d/%02d.%02d.%04d",
                start.dayOfMonth,
                start.monthValue,
                end.dayOfMonth,
                end.monthValue,
                start.year,
            )
            else -> String.format(
                java.util.Locale.US,
                "%02d.%02d.%04d/%02d.%02d.%04d",
                start.dayOfMonth,
                start.monthValue,
                start.year,
                end.dayOfMonth,
                end.monthValue,
                end.year,
            )
        }
    }
}
