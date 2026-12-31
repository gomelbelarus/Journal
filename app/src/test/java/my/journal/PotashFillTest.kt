package my.journal

import my.journal.model.PotashFill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Математика чаши склада хлористого калия.
 * Площадь 924 м² (24×36 + 10×6), стена 3,4 м, насыпная плотность 1,1 т/м³,
 * предельная заполняемость 90 % (проём под БелАЗ) — без подписи в интерфейсе.
 */
class PotashFillTest {

    @Test
    fun geometry() {
        assertEquals(924.0, PotashFill.areaM2, 1e-9)
        assertEquals(3141.6, PotashFill.volumeM3, 1e-9)
        assertEquals(3110.208, PotashFill.capacityTonnes, 1e-6)
    }

    @Test
    fun percentOfTonnes() {
        assertEquals(73.0, PotashFill.percentFor(2270.0), 0.05)
        assertEquals(100.0, PotashFill.cappedPercent(9999.0), 1e-9)
        assertEquals(0.0, PotashFill.cappedPercent(0.0), 1e-9)
    }

    @Test
    fun tonnesForPercent() {
        assertEquals(2270.45184, PotashFill.tonnesFor(73.0), 1e-4)
    }

    @Test
    fun levelMeters() {
        assertEquals(2.482, PotashFill.levelMeters(2270.45184), 1e-3)
    }

    @Test
    fun labels() {
        assertEquals("73%", PotashFill.percentLabel(2270.45184))
        assertTrue(PotashFill.tonnesLabel(2270.45184).endsWith("\u0442"))
    }
}
