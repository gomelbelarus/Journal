package my.journal

import my.journal.ui.components.FillVideoMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Проверка кадров видео: фаза и перевод ARGB → YUV420 (I420). */
class FillVideoMathTest {

    @Test
    fun phaseCoversWholeCycle() {
        assertEquals(0f, FillVideoMath.phaseAt(0, 165), 0.0001f)
        assertEquals(1f, FillVideoMath.phaseAt(164, 165), 0.0001f)
        assertEquals(0.5f, FillVideoMath.phaseAt(50, 101), 0.0001f)
        // вырожденный случай не должен делить на ноль
        assertEquals(1f, FillVideoMath.phaseAt(0, 1), 0.0001f)
    }

    @Test
    fun blackFrameHasBlackLumaAndNeutralChroma() {
        val width = 4
        val height = 2
        val argb = IntArray(width * height) { 0xFF000000.toInt() }
        val out = ByteArray(width * height * 3 / 2)
        FillVideoMath.toI420(argb, width, height, out)
        for (i in 0 until width * height) assertEquals(0, out[i].toInt())
        for (i in width * height until out.size) assertEquals(128, out[i].toInt() and 0xFF)
    }

    @Test
    fun whiteFrameHasFullLuma() {
        val width = 2
        val height = 2
        val argb = IntArray(width * height) { 0xFFFFFFFF.toInt() }
        val out = ByteArray(width * height * 3 / 2)
        FillVideoMath.toI420(argb, width, height, out)
        // 77 + 150 + 29 = 256 → Y ≈ 255
        for (i in 0 until width * height) assertTrue(out[i].toInt() and 0xFF >= 250)
    }

    @Test
    fun blueChannelRaisesChromaU() {
        val width = 2
        val height = 2
        val argb = IntArray(width * height) { 0xFF0000FF.toInt() }
        val out = ByteArray(width * height * 3 / 2)
        FillVideoMath.toI420(argb, width, height, out)
        val ySize = width * height
        val u = out[ySize].toInt() and 0xFF
        val v = out[ySize + ySize / 4].toInt() and 0xFF
        assertTrue("U должен вырасти: $u", u > 180)
        assertTrue("V должен упасть: $v", v < 110)
    }

    @Test
    fun greenFrameHasMiddleLuma() {
        val width = 2
        val height = 2
        val argb = IntArray(width * height) { 0xFF00FF00.toInt() }
        val out = ByteArray(width * height * 3 / 2)
        FillVideoMath.toI420(argb, width, height, out)
        val y = out[0].toInt() and 0xFF
        assertTrue("Y зелёного ≈ 150: $y", y in 145..155)
    }
}
