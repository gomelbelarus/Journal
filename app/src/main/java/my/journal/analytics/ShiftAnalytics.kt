package my.journal.analytics

import my.journal.data.JournalRecord
import my.journal.model.ExportPayload
import my.journal.model.PotashOptions
import my.journal.model.TareFields
import my.journal.report.ShiftReportGenerator
import my.journal.ui.components.parseExportRecord
import my.journal.ui.components.parsePackingRecord
import my.journal.ui.components.parsePotashRecord
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Период аналитики: месяц или год. */
enum class AnalyticsPeriod { MONTH, YEAR }

/** Что показывать: всё или один раздел. */
enum class AnalyticsFilter(val label: String) {
    ALL("ВСЁ"),
    EXPORT("ЭКСПОРТ"),
    LOCAL_RB("ПО РБ"),
    PACKING("ФАСОВКА"),
    TARE("ТАРА"),
    POTASH("КАЛИЙ"),
}

/** Сортировка карточек аналитики. */
enum class AnalyticsSort(val label: String) {
    DATE_DESC("ПО ДАТЕ ↓"),
    DATE_ASC("ПО ДАТЕ ↑"),
    TONNES_DESC("ПО ТОННАМ ↓"),
    NAME_ASC("ПО НАЗВАНИЮ"),
}

/** Строка статистики: название, число, дополнительная подпись. */
data class AnalyticsRow(
    val label: String,
    val value: String,
    val detail: String = "",
    val progress: Float = 0f,
)

/** Карточка аналитики (одна группа показателей). */
data class AnalyticsCard(
    val key: String,
    val title: String,
    val subtitle: String,
    val rows: List<AnalyticsRow>,
    val accent: Long,
)

/** Смена в периоде: дата, смена, тонны и число записей. */
data class ShiftAnalyticsRow(
    val label: String,
    val dateLabel: String,
    val tonnes: Double,
    val records: Int,
    val timestampMs: Long,
)

data class AnalyticsData(
    val periodLabel: String,
    val shiftCount: Int,
    val recordCount: Int,
    val exportTonnes: Double,
    val rbTonnes: Double,
    val packingTonnes: Double,
    val tareClosing: Int,
    val potashIncome: Double,
    val potashOutgoing: Double,
    val cards: List<AnalyticsCard>,
    val shifts: List<ShiftAnalyticsRow>,
)

/**
 * Аналитика по архивным журналам смен за месяц или год.
 *
 * Считает по всем разделам сразу: отгрузка на экспорт и по РБ (марки, направления,
 * транспорт, места), фасовка, тара, склад хлористого калия, а также разбивку по сменам.
 */
object ShiftAnalytics {

    private val RU = Locale("ru", "RU")
    private val dayFormat = SimpleDateFormat("dd.MM.yyyy", RU)
    private val monthFormat = SimpleDateFormat("LLLL yyyy", RU)
    private val yearFormat = SimpleDateFormat("yyyy", RU)

    /** Границы периода: текущий месяц или текущий год. */
    fun periodBounds(period: AnalyticsPeriod, nowMs: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (period == AnalyticsPeriod.MONTH) {
                set(Calendar.DAY_OF_MONTH, 1)
            } else {
                set(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val start = cal.timeInMillis
        if (period == AnalyticsPeriod.MONTH) cal.add(Calendar.MONTH, 1) else cal.add(Calendar.YEAR, 1)
        return start to cal.timeInMillis
    }

    fun periodLabel(period: AnalyticsPeriod, nowMs: Long = System.currentTimeMillis()): String {
        val format = if (period == AnalyticsPeriod.MONTH) monthFormat else yearFormat
        return format.format(java.util.Date(nowMs)).replaceFirstChar { it.uppercase(RU) }
    }

    fun build(
        archive: List<JournalRecord>,
        period: AnalyticsPeriod,
        filter: AnalyticsFilter,
        sort: AnalyticsSort,
        nowMs: Long = System.currentTimeMillis(),
    ): AnalyticsData {
        val (startMs, endMs) = periodBounds(period, nowMs)

        // Все снимки смен внутри периода, разложенные по записям
        val periodShifts = archive.filter { it.createdAtMs in startMs until endMs }
        val records = periodShifts.flatMap { ShiftReportGenerator.archiveRawRecords(it) }

        val products = mutableMapOf<String, Triple<Double, Int, Int>>()   // марка: тонны, единицы, записи
        val directions = mutableMapOf<String, Pair<Double, Int>>()        // направление: тонны, записи
        val transports = mutableMapOf<String, Triple<Double, Int, Int>>() // транспорт: тонны, единицы, записи
        val places = mutableMapOf<String, Pair<Double, Int>>()            // место: тонны, записи
        val packing = mutableMapOf<String, Pair<Double, Int>>()           // площадка: тонны, записи
        val tareByMarking = mutableMapOf<String, Pair<Int, Int>>()        // маркировка: итог шт, записи
        val potashByName = mutableMapOf<String, Triple<Double, Double, Int>>() // наименование: приход, расход, записи

        var exportTonnes = 0.0
        var rbTonnes = 0.0
        var packingTonnes = 0.0
        var tareClosing = 0
        var potashIncome = 0.0
        var potashOutgoing = 0.0

        for (rec in records) {
            when (rec.sectionKey) {
                "export", "local_rb" -> {
                    val f = parseExportRecord(rec.title, rec.note)
                    val tonnes = f.quantity.replace(',', '.').toDoubleOrNull() ?: 0.0
                    val units = f.transportUnits.toIntOrNull() ?: 0
                    if (rec.sectionKey == "export") exportTonnes += tonnes else rbTonnes += tonnes
                    f.product?.let { marca ->
                        val cur = products[marca] ?: Triple(0.0, 0, 0)
                        products[marca] = Triple(cur.first + tonnes, cur.second + units, cur.third + 1)
                    }
                    if (rec.sectionKey == "export") {
                        val dir = ExportPayload.direction(rec.payloadJson)?.short
                            ?: "Без направления"
                        val cur = directions[dir] ?: (0.0 to 0)
                        directions[dir] = (cur.first + tonnes) to (cur.second + 1)
                    }
                    f.transport?.let { transport ->
                        val cur = transports[transport] ?: Triple(0.0, 0, 0)
                        transports[transport] = Triple(cur.first + tonnes, cur.second + units, cur.third + 1)
                    }
                    f.place?.let { place ->
                        val cur = places[place] ?: (0.0 to 0)
                        places[place] = (cur.first + tonnes) to (cur.second + 1)
                    }
                }

                "packing_sites" -> {
                    val f = parsePackingRecord(rec.title, rec.note)
                    val tonnes = f.quantity.replace(',', '.').toDoubleOrNull() ?: 0.0
                    packingTonnes += tonnes
                    val place = f.storagePlace ?: "Без площадки"
                    val cur = packing[place] ?: (0.0 to 0)
                    packing[place] = (cur.first + tonnes) to (cur.second + 1)
                }

                "tare" -> {
                    val f = TareFields.parse(rec.title, rec.note)
                    val marking = f.marking ?: f.volume ?: "Тара"
                    tareClosing += f.closingInt
                    val cur = tareByMarking[marking] ?: (0 to 0)
                    tareByMarking[marking] = (cur.first + f.closingInt) to (cur.second + 1)
                }

                "potash_warehouse" -> {
                    val f = parsePotashRecord(rec.title, rec.note)
                    val name = f.name
                    val qty = f.quantity.replace(',', '.').toDoubleOrNull() ?: 0.0
                    when (f.operation) {
                        PotashOptions.OP_INCOMING -> potashIncome += qty
                        PotashOptions.OP_OUTGOING -> potashOutgoing += qty
                    }
                    if (name != null) {
                        val cur = potashByName[name] ?: Triple(0.0, 0.0, 0)
                        potashByName[name] = when (f.operation) {
                            PotashOptions.OP_INCOMING -> Triple(cur.first + qty, cur.second, cur.third + 1)
                            PotashOptions.OP_OUTGOING -> Triple(cur.first, cur.second + qty, cur.third + 1)
                            else -> Triple(cur.first, cur.second, cur.third + 1)
                        }
                    }
                }
            }
        }

        val shifts = periodShifts.map { entry ->
            val shiftRecords = ShiftReportGenerator.archiveRawRecords(entry)
            val tonnes = shiftRecords.sumOf { rec ->
                when (rec.sectionKey) {
                    "export", "local_rb" ->
                        parseExportRecord(rec.title, rec.note).quantity.replace(',', '.').toDoubleOrNull() ?: 0.0
                    "packing_sites" ->
                        parsePackingRecord(rec.title, rec.note).quantity.replace(',', '.').toDoubleOrNull() ?: 0.0
                    else -> 0.0
                }
            }
            ShiftAnalyticsRow(
                label = entry.shiftLabel.ifBlank { "Смена" },
                dateLabel = dayFormat.format(java.util.Date(entry.createdAtMs)),
                tonnes = tonnes,
                records = shiftRecords.size,
                timestampMs = entry.createdAtMs,
            )
        }.let { list ->
            when (sort) {
                AnalyticsSort.DATE_DESC -> list.sortedByDescending { it.timestampMs }
                AnalyticsSort.DATE_ASC -> list.sortedBy { it.timestampMs }
                AnalyticsSort.TONNES_DESC -> list.sortedByDescending { it.tonnes }
                AnalyticsSort.NAME_ASC -> list.sortedBy { it.label }
            }
        }

        fun rowsFrom(
            source: Map<String, Triple<Double, Int, Int>>,
            unit: String,
            showUnits: Boolean,
        ): List<AnalyticsRow> {
            val max = source.values.maxOfOrNull { it.first }?.takeIf { it > 0.0 } ?: 1.0
            return source.entries
                .sortedByDescending { it.value.first }
                .map { (label, value) ->
                    val detail = buildString {
                        append("записей: ${value.third}")
                        if (showUnits && value.second > 0) append(" · единиц: ${value.second}")
                    }
                    AnalyticsRow(
                        label = label,
                        value = "${formatTonnes(value.first)} $unit",
                        detail = detail,
                        progress = (value.first / max).toFloat().coerceIn(0.04f, 1f),
                    )
                }
        }

        fun rowsFromPairs(source: Map<String, Pair<Double, Int>>, unit: String): List<AnalyticsRow> {
            val max = source.values.maxOfOrNull { it.first }?.takeIf { it > 0.0 } ?: 1.0
            return source.entries
                .sortedByDescending { it.value.first }
                .map { (label, value) ->
                    AnalyticsRow(
                        label = label,
                        value = "${formatTonnes(value.first)} $unit",
                        detail = "записей: ${value.second}",
                        progress = (value.first / max).toFloat().coerceIn(0.04f, 1f),
                    )
                }
        }

        val cards = buildList {
            if (filter == AnalyticsFilter.ALL || filter == AnalyticsFilter.EXPORT) {
                add(
                    AnalyticsCard(
                        key = "export_products",
                        title = "Отгрузка на экспорт",
                        subtitle = "по маркам продукции",
                        rows = rowsFrom(products, "т", showUnits = true),
                        accent = 0xFF8A8455,
                    ),
                )
                add(
                    AnalyticsCard(
                        key = "export_directions",
                        title = "Направления экспорта",
                        subtitle = "тонны по странам",
                        rows = rowsFromPairs(directions, "т"),
                        accent = 0xFF6C8FA6,
                    ),
                )
                add(
                    AnalyticsCard(
                        key = "export_transport",
                        title = "Транспорт",
                        subtitle = "тонны и единицы по видам",
                        rows = rowsFrom(transports.toMutableMap(), "т", showUnits = true),
                        accent = 0xFF7C8A99,
                    ),
                )
                add(
                    AnalyticsCard(
                        key = "export_places",
                        title = "Места отгрузки",
                        subtitle = "тонны по местам",
                        rows = rowsFromPairs(places, "т"),
                        accent = 0xFF7C8A99,
                    ),
                )
            }
            if (filter == AnalyticsFilter.ALL || filter == AnalyticsFilter.PACKING) {
                add(
                    AnalyticsCard(
                        key = "packing",
                        title = "Фасовка на площадки",
                        subtitle = "тонны по площадкам",
                        rows = rowsFromPairs(packing, "т"),
                        accent = 0xFFB3AE6B,
                    ),
                )
            }
            if (filter == AnalyticsFilter.ALL || filter == AnalyticsFilter.TARE) {
                val rows = tareByMarking.entries
                    .sortedByDescending { it.value.first }
                    .map { (label, value) ->
                        AnalyticsRow(
                            label = label,
                            value = "${value.first} шт",
                            detail = "записей: ${value.second}",
                            progress = 0.6f,
                        )
                    }
                add(
                    AnalyticsCard(
                        key = "tare",
                        title = "Тара",
                        subtitle = "итоговые остатки по маркировке, штуки",
                        rows = rows,
                        accent = 0xFF8B8F98,
                    ),
                )
            }
            if (filter == AnalyticsFilter.ALL || filter == AnalyticsFilter.POTASH) {
                val rows = potashByName.entries
                    .sortedByDescending { it.value.second }
                    .map { (label, value) ->
                        AnalyticsRow(
                            label = label,
                            value = "приход ${formatTonnes(value.first)} т",
                            detail = "расход ${formatTonnes(value.second)} т · записей: ${value.third}",
                            progress = if (value.second > 0) 0.75f else 0.4f,
                        )
                    }
                add(
                    AnalyticsCard(
                        key = "potash",
                        title = "Склад хлористого калия",
                        subtitle = "приход и расход по наименованиям",
                        rows = rows,
                        accent = 0xFFAD8B79,
                    ),
                )
            }
        }

        return AnalyticsData(
            periodLabel = periodLabel(period, nowMs),
            shiftCount = periodShifts.size,
            recordCount = records.size,
            exportTonnes = exportTonnes,
            rbTonnes = rbTonnes,
            packingTonnes = packingTonnes,
            tareClosing = tareClosing,
            potashIncome = potashIncome,
            potashOutgoing = potashOutgoing,
            cards = cards.filter { it.rows.isNotEmpty() },
            shifts = shifts,
        )
    }

    internal fun formatTonnes(value: Double): String {
        val rounded = kotlin.math.round(value * 100.0) / 100.0
        val plain = if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString()
        return plain.replace('.', ',')
    }
}
