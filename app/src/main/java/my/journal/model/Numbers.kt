package my.journal.model

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Форматирование чисел учёта.
 *
 * Главное правило учёта калия: **никаких округлений остатков**. Раньше конечный остаток
 * обрезался до двух знаков (2 270,4375 → 2 270,44), из-за чего суммы смен не сходились
 * с итогом по наименованиям. Здесь значение печатается полностью: 15 значащих цифр —
 * это заведомо больше, чем даёт любой ввод, но зато убирает «хвосты» двоичной дроби
 * (0,1 + 0,2 превращается в 0,3, а не в 0,30000000000000004).
 *
 * Разряды разделяются неразрывным пробелом, десятичный разделитель — запятая.
 */
object Numbers {

    private const val NBSP = "\u00a0"

    /** Точное число без округления: 2270.4375 -> «2 270,4375», 50.0 -> «50». */
    fun exact(value: Double): String {
        if (!value.isFinite()) return "0"
        val decimal = BigDecimal(value)
            .round(MathContext(15, RoundingMode.HALF_UP))
            .stripTrailingZeros()
        var plain = decimal.toPlainString()
        if (plain == "-0") plain = "0"
        val negative = plain.startsWith("-")
        if (negative) plain = plain.substring(1)
        val integer = plain.substringBefore('.')
        val fraction = plain.substringAfter('.', "")
        val grouped = integer.reversed().chunked(3).joinToString(NBSP).reversed()
        val body = if (fraction.isEmpty()) grouped else "$grouped,$fraction"
        return if (negative) "-$body" else body
    }

    /** «2 270,4375 т». */
    fun tonnes(value: Double): String = exact(value) + NBSP + "т"

    /** Знаковое изменение в процентных пунктах: «+2,4 п.п.» / «−1,8 п.п.». */
    fun deltaPp(value: Double): String {
        val sign = if (value >= 0.0) "+" else "\u2212"
        val magnitude = BigDecimal(value).abs()
            .round(MathContext(15, RoundingMode.HALF_UP))
            .stripTrailingZeros()
            .toPlainString()
        return sign + magnitude.replace('.', ',') + NBSP + "п.п."
    }
}
