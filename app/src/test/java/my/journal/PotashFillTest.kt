package my.journal

import my.journal.model.PotashFill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Математика чаши склада хлористого калия.
 * Площадь 924 м² (24×36 + 10×6), стена 3,4 м, насыпная плотность 1,2 т/м³,
 * заполняемость без срезов: 100 % = полный геометрический объём.
 */
class PotashFillTest {

    @Test
    fun geometry() {
        assertEquals(924.0, PotashFill.areaM2, 1e-9)
        assertEquals(3141.6, PotashFill.volumeM3, 1e-9)
        assertEquals(3769.92, PotashFill.capacityTonnes, 1e-6)
    }

    @Test
    fun percentOfTonnes() {
        // 2270,4375 т при полном объёме 3141,6 м³ и плотности 1,2 т/м³ — это 60 %
        assertEquals(60.0, PotashFill.percentFor(2261.952), 0.05)
        assertEquals(100.0, PotashFill.cappedPercent(9999.0), 1e-9)
        assertEquals(0.0, PotashFill.cappedPercent(0.0), 1e-9)
    }

    @Test
    fun tonnesForPercent() {
        assertEquals(2261.952, PotashFill.tonnesFor(60.0), 1e-4)
    }

    @Test
    fun levelMeters() {
        assertEquals(2.04, PotashFill.levelMeters(2261.952), 1e-3)
    }

    @Test
    fun labels() {
        assertEquals("60%", PotashFill.percentLabel(2261.952))
        assertTrue(PotashFill.tonnesLabel(2261.952).endsWith("\u0442"))
    }
}
