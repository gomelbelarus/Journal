package my.journal

import my.journal.analytics.ArchiveFiltering
import my.journal.analytics.ArchiveFilters
import my.journal.analytics.ArchiveSort
import my.journal.data.JournalRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** Кнопки-фильтры и сортировка архива: смена, день/ночь, раздел журнала, порядок по дате. */
class ArchiveFilterTest {

    private fun at(year: Int, month: Int, day: Int, hour: Int): Long = Calendar.getInstance().apply {
        clear()
        set(year, month, day, hour, 0, 0)
    }.timeInMillis

    private fun record(
        id: Long,
        sectionKey: String = "export",
        shiftLabel: String = "Смена «В» (ночь)",
        createdAtMs: Long = at(2026, Calendar.DECEMBER, 20, 10),
    ) = JournalRecord(
        id = id,
        sectionKey = sectionKey,
        title = "Отгрузка",
        note = "",
        createdAtMs = createdAtMs,
        shiftLabel = shiftLabel,
    )

    @Test
    fun shiftLetterComesFromLabel() {
        assertEquals("А", ArchiveFiltering.shiftLetterOf(record(1, shiftLabel = "Смена «А» (день)")))
        assertEquals("Г", ArchiveFiltering.shiftLetterOf(record(2, shiftLabel = "Смена «Г» (ночь)")))
    }

    @Test
    fun dayAndNightComeFromLabel() {
        assertTrue(ArchiveFiltering.isDayShiftOf(record(1, shiftLabel = "Смена «Б» (день)")))
        assertFalse(ArchiveFiltering.isDayShiftOf(record(2, shiftLabel = "Смена «Б» (ночь)")))
    }

    @Test
    fun sectionFilterMatchesOnlyItsSection() {
        val export = record(1, sectionKey = "export")
        val tare = record(2, sectionKey = "tare")
        assertTrue(ArchiveFiltering.matches(export, ArchiveFilters(sectionKey = "export")))
        assertFalse(ArchiveFiltering.matches(export, ArchiveFilters(sectionKey = "tare")))
        assertTrue(ArchiveFiltering.matches(tare, ArchiveFilters()))
    }

    @Test
    fun repeatedTapClearsFilter() {
        val once = ArchiveFilters().withShift("В")
        assertEquals("В", once.shiftLetter)
        assertNull(once.withShift("В").shiftLetter)
        assertNull(ArchiveFilters().withDayShift(true).withDayShift(true).dayShift)
        assertNull(ArchiveFilters().withSection("export").withSection("export").sectionKey)
    }

    @Test
    fun sortByDateBothWays() {
        val old = record(1, createdAtMs = at(2026, Calendar.DECEMBER, 1, 10))
        val fresh = record(2, createdAtMs = at(2026, Calendar.DECEMBER, 20, 10))
        val items = listOf(fresh, old)
        assertEquals(
            listOf(2L, 1L),
            ArchiveFiltering.apply(items, ArchiveFilters(), ArchiveSort.NEWEST_FIRST).map { it.id },
        )
        assertEquals(
            listOf(1L, 2L),
            ArchiveFiltering.apply(items, ArchiveFilters(), ArchiveSort.OLDEST_FIRST).map { it.id },
        )
    }

    @Test
    fun filtersCombine() {
        val night = record(1, shiftLabel = "Смена «В» (ночь)")
        val day = record(2, shiftLabel = "Смена «В» (день)")
        val filters = ArchiveFilters(shiftLetter = "В", dayShift = true, sectionKey = "export")
        assertEquals(
            listOf(2L),
            ArchiveFiltering.apply(listOf(night, day), filters, ArchiveSort.NEWEST_FIRST).map { it.id },
        )
    }
}
