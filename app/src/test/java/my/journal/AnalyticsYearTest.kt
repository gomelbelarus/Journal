package my.journal

import my.journal.analytics.AnalyticsFilter
import my.journal.analytics.AnalyticsPeriod
import my.journal.analytics.AnalyticsSort
import my.journal.analytics.ShiftAnalytics
import my.journal.data.JournalRecord
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

/** Аналитика «ЗА ГОД» должна уметь показывать прошлые годы, за которые есть записи. */
class AnalyticsYearTest {

    private fun at(year: Int, month: Int, day: Int): Long = Calendar.getInstance().apply {
        clear()
        set(year, month, day, 10, 0, 0)
    }.timeInMillis

    private fun record(id: Long, ms: Long) = JournalRecord(
        id = id,
        sectionKey = "export",
        title = "Отгрузка",
        note = "",
        createdAtMs = ms,
        shiftLabel = "Смена «А»",
    )

    private val now = at(2026, Calendar.JANUARY, 15)

    @Test
    fun listsYearsFromArchiveNewestFirst() {
        val archive = listOf(
            record(1, at(2024, Calendar.MAY, 4)),
            record(2, at(2026, Calendar.MARCH, 1)),
            record(3, at(2025, Calendar.AUGUST, 9)),
        )
        assertEquals(listOf(2026, 2025, 2024), ShiftAnalytics.availableYears(archive, now))
    }

    @Test
    fun currentYearIsAlwaysAvailable() {
        assertEquals(listOf(2026), ShiftAnalytics.availableYears(emptyList(), now))
    }

    @Test
    fun selectedYearScopesShifts() {
        val archive = listOf(
            record(1, at(2025, Calendar.JUNE, 3)),
            record(2, at(2026, Calendar.JANUARY, 10)),
        )
        val current = ShiftAnalytics.build(
            archive = archive,
            period = AnalyticsPeriod.YEAR,
            filter = AnalyticsFilter.ALL,
            sort = AnalyticsSort.DATE_ASC,
            nowMs = now,
        )
        val previous = ShiftAnalytics.build(
            archive = archive,
            period = AnalyticsPeriod.YEAR,
            filter = AnalyticsFilter.ALL,
            sort = AnalyticsSort.DATE_ASC,
            nowMs = now,
            year = 2025,
        )

        assertEquals("2026", current.periodLabel)
        assertEquals(1, current.shiftCount)

        assertEquals("2025", previous.periodLabel)
        assertEquals(1, previous.shiftCount)
        assertEquals(at(2025, Calendar.JUNE, 3), previous.shifts.first().timestampMs)
    }
}
