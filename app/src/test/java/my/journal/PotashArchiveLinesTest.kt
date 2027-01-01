package my.journal

import my.journal.ui.screens.potashClosingFromLines
import org.junit.Assert.assertEquals
import org.junit.Test

/** Из строк архива конечный остаток должен читаться, даже если разряды через NBSP. */
class PotashArchiveLinesTest {

    @Test
    fun readsClosingWithNonBreakingSpaces() {
        val lines = listOf(
            "хлористый калий: приход 12\u00a0000\u00a0т · расход 9\u00a0729,5625\u00a0т",
            "конечный остаток: 2\u00a0270,4375\u00a0т",
        )
        assertEquals(2270.4375, potashClosingFromLines(lines), 1e-6)
    }

    @Test
    fun sumsSeveralNames() {
        val lines = listOf(
            "конечный остаток: 1\u00a0000\u00a0т",
            "конечный остаток: 270,5\u00a0т",
        )
        assertEquals(1270.5, potashClosingFromLines(lines), 1e-6)
    }

    @Test
    fun ignoresLinesWithoutClosing() {
        assertEquals(0.0, potashClosingFromLines(listOf("приход: 12 т", "")), 1e-9)
    }
}
