package my.journal

import my.journal.ui.components.isNewYearWindow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Новогодний снег включается сам: с 31 декабря по 3 января включительно. */
class NewYearWindowTest {

    @Test
    fun decemberEndIsInsideWindow() {
        assertTrue(isNewYearWindow(LocalDate.of(2027, 12, 31)))
    }

    @Test
    fun januaryStartIsInsideWindow() {
        assertTrue(isNewYearWindow(LocalDate.of(2027, 1, 1)))
        assertTrue(isNewYearWindow(LocalDate.of(2027, 1, 2)))
        assertTrue(isNewYearWindow(LocalDate.of(2027, 1, 3)))
    }

    @Test
    fun restOfTheYearIsOutsideWindow() {
        assertFalse(isNewYearWindow(LocalDate.of(2027, 12, 30)))
        assertFalse(isNewYearWindow(LocalDate.of(2027, 1, 4)))
        assertFalse(isNewYearWindow(LocalDate.of(2027, 6, 15)))
        assertFalse(isNewYearWindow(LocalDate.of(2027, 11, 30)))
    }
}
