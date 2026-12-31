package my.journal

import my.journal.model.Numbers
import org.junit.Assert.assertEquals
import org.junit.Test

/** Точные подписи: остатки не округляются, двоичные «хвосты» не протекают в интерфейс. */
class NumbersTest {

    private val nbsp = "\u00a0"

    @Test
    fun exactKeepsAllSignificantDigits() {
        assertEquals("2${nbsp}270,4", Numbers.exact(2270.4))
        assertEquals("2${nbsp}270,4375", Numbers.exact(2270.4375))
        assertEquals("12,5678", Numbers.exact(12.5678))
        assertEquals("0,125", Numbers.exact(0.125))
    }

    @Test
    fun exactDropsBinaryNoise() {
        assertEquals("0,3", Numbers.exact(0.1 + 0.2))
        assertEquals("1,1", Numbers.exact(3.3 - 2.2))
    }

    @Test
    fun exactGroupsThousands() {
        assertEquals("1${nbsp}234${nbsp}567,5", Numbers.exact(1234567.5))
    }

    @Test
    fun exactHandlesZeroAndNegative() {
        assertEquals("0", Numbers.exact(0.0))
        assertEquals("0", Numbers.exact(-0.0))
        assertEquals("-12,5", Numbers.exact(-12.5))
    }

    @Test
    fun tonnesAppendsUnit() {
        assertEquals("2${nbsp}270,4375${nbsp}\u0442", Numbers.tonnes(2270.4375))
    }

    @Test
    fun deltaUsesSignAndPoints() {
        assertEquals("+2,4${nbsp}\u043f.\u043f.", Numbers.deltaPp(2.4))
        assertEquals("\u22121,75${nbsp}\u043f.\u043f.", Numbers.deltaPp(-1.75))
    }
}
