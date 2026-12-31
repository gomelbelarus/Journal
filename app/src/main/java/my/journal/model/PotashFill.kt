package my.journal.model

/**
 * Геометрия чаши склада хлористого калия и её заполняемость.
 *
 * Размеры (по чертежу склада ОПС/ОГП ЦГА):
 *  - основной отсек 24 × 36 м;
 *  - нижняя площадка 10 × 6 м (из-за неё левая стена 42 м, правая — 36 м);
 *  - высота стены 3,4 м; насыпная плотность хлористого калия 1,1 т/м³.
 *
 * Малая чаша (240 м³ в вырезе правого нижнего угла) в расчёт не входит никогда.
 *
 * В стене есть проём для въезда БелАЗа, поэтому предельная заполняемость
 * ниже геометрической: считаем её равной 90 % объёма. В интерфейсе это
 * ограничение никак не подписано — просто 100 % соответствуют [capacityTonnes].
 */
object PotashFill {

    const val WIDTH = 24.0
    const val MAIN_LENGTH = 36.0
    const val SHELF_WIDTH = 10.0
    const val SHELF_LENGTH = 6.0
    const val WALL_HEIGHT = 3.4
    const val DENSITY = 1.1

    /** Предельная заполняемость относительно геометрии (проём под БелАЗ). */
    const val LIMIT = 0.9

    /** Площадь пола чаши без малой чаши: 24×36 + 10×6 = 924 м². */
    val areaM2: Double = WIDTH * MAIN_LENGTH + SHELF_WIDTH * SHELF_LENGTH

    /** Объём до уровня стены: 3141,6 м³. */
    val volumeM3: Double = areaM2 * WALL_HEIGHT

    /** 100 % заполнения в тоннах: 3141,6 × 1,1 × 0,9 = 3110,2 т. */
    val capacityTonnes: Double = volumeM3 * DENSITY * LIMIT

    /** Заполняемость в процентах без ограничения сверху (может быть > 100 при переполнении). */
    fun percentFor(tonnes: Double): Double =
        if (tonnes <= 0.0 || capacityTonnes <= 0.0) 0.0 else tonnes / capacityTonnes * 100.0

    /** Заполняемость для показа и рендера: 0…100 %. */
    fun cappedPercent(tonnes: Double): Double = percentFor(tonnes).coerceIn(0.0, 100.0)

    /** Уровень материала в метрах от пола: 100 % — это 3,4 м. */
    fun levelMeters(tonnes: Double): Double = cappedPercent(tonnes) / 100.0 * WALL_HEIGHT

    /** Тонны, соответствующие проценту заполнения. */
    fun tonnesFor(percent: Double): Double =
        capacityTonnes * percent.coerceIn(0.0, 100.0) / 100.0

    /** Подпись процента без дробной части: «73%» — как в 3D-рендере. */
    fun percentLabel(tonnes: Double): String =
        "${cappedPercent(tonnes).let { kotlin.math.round(it) }.toInt()}%"

    /** Подпись тоннажа с одним знаком и пробелом разрядов: «2 270,4 т». */
    fun tonnesLabel(tonnes: Double): String {
        val value = if (tonnes > 0.0) tonnes else 0.0
        return String.format(java.util.Locale.US, "%,.1f", value)
            .replace(",", "\u00a0")
            .replace(".", ",") + " т"
    }
}
