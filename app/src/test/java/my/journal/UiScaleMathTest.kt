package my.journal

import my.journal.ui.theme.uiScaleFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Контракт адаптивности на согласованных конфигурациях:
 *  - Z Fold 8 сложен 344×882;
 *  - компактный телефон 360×740;
 *  - обычный телефон 412×860;
 *  - Z Fold 8 раскрыт, альбомная 884×420;
 *  - Z Fold 8 раскрыт, планшет 1104×884.
 * Если кто-то поменяет коэффициенты, тест покажет, что изменилось поведение.
 */
class UiScaleMathTest {

    @Test
    fun foldCoverScreen() {
        val s = uiScaleFor(344, 882)
        assertEquals(0.93f, s.layout, 0.02f)
        assertFalse(s.isCompactHeight)
        assertFalse(s.isTablet)
    }

    @Test
    fun compactPhone() {
        val s = uiScaleFor(360, 740)
        assertEquals(0.87f, s.layout, 0.02f)
    }

    @Test
    fun regularPhone() {
        val s = uiScaleFor(412, 860)
        assertEquals(1.0f, s.layout, 0.02f)
    }

    @Test
    fun foldUnfoldedLandscapeIsCompactHeight() {
        val s = uiScaleFor(884, 420)
        assertTrue(s.isCompactHeight)
        assertFalse(s.isTablet)
        assertEquals(0.94f, s.layout, 0.02f)
    }

    @Test
    fun foldedUnfoldedIsTablet() {
        val s = uiScaleFor(1104, 884)
        assertTrue(s.isTablet)
        assertEquals(1.2f, s.layout, 0.02f)
        assertEquals(1.16f, s.font, 0.02f)
    }

    @Test
    fun scaleStaysWithinBoundsForExtremeSizes() {
        listOf(320 to 320, 2000 to 2000, 320 to 2400).forEach { (w, h) ->
            val s = uiScaleFor(w, h)
            assertTrue(s.layout in 0.80f..1.20f)
            assertTrue(s.font in 0.86f..1.16f)
        }
    }
}
