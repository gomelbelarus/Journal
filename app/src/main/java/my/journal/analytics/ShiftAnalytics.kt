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
import java.util.Date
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

/** Порядок карточек со сменами. */
enum class AnalyticsSort(val label: String) {
    DATE_ASC("ПО ДАТЕ ↑"),
    DATE_DESC("ПО ДАТЕ ↓"),
    TONNES_DESC("ПО ТОННАМ ↓"),
    NAME_ASC("ПО НАЗВАНИЮ"),
}

/** Строка статистики: название, значение, пояснение и доля для полосы. */
data class AnalyticsRow(
    val label: String,
    val value: String,
    val detail: String = "",
    val progress: Float = 0f,
)

/** Карточка статистики (группа показателей). */
data class AnalyticsCard(
    val key: String,
    val title: String,
    val subtitle: String,
    val rows: List<AnalyticsRow>,
    val accent: Long,
)

/** Показатель сводки: подпись, значение, доля полосы и текст значения. */
data class SummaryMetric(
    val label: String,
    val value: String,
    val progress: Float,
    val accent: Long,
)

/** Смена в периоде: краткая карточка с датой и раскрываемой статистикой. */
data class ShiftBrief(
    val key: String,
    val dateLabel: String,
    val shiftTitle: String,
    val stampLabel: String,
    val tonnes: Double,
    val records: Int,
    val documents: Int,
    val summaryLine: String,
    val chips: List<String>,
    val cards: List<AnalyticsCard>,
    val timestampMs: Long,
)

/** Итоги периода и список смен с подробностями. */
data class AnalyticsData(
    val periodLabel: String,
    val shiftCount: Int,
    val recordCount: Int,
    val documentCount: Int,
    val metrics: List<SummaryMetric>,
    val cards: List<AnalyticsCard>,
    val shifts: List<ShiftBrief>,
)

/**
 * Аналитика по архивным журналам смен за месяц или год.
 *
 * Считает два уровня:
 *  - по каждой смене отдельно — дата, название смены и краткая сводка, при раскрытии
 *    показывается подробная статистика этой смены;
 *  - по всему периоду — итоговые карточки: направления, марки, транспорт, места
 *    отгрузки, фасовка, тара и склад хлористого калия.
 */
object ShiftAnalytics {

    private val RU = Locale("ru", "RU")
    private val dayFormat = SimpleDateFormat("dd.MM.yyyy", RU)
    private val monthFormat = SimpleDateFormat("LLLL yyyy", RU)
    private val yearFormat = SimpleDateFormat("yyyy", RU)

    private val ACCENT_PRODUCTS = 0xFF8A8455
    private val ACCENT_DIRECTIONS = 0xFF6C8FA6
    private val ACCENT_TRANSPORT = 0xFF7C8A99
    private val ACCENT_PACKING = 0xFFB3AE6B
    private val ACCENT_TARE = 0xFF8B8F98
    private val ACCENT_POTASH = 0xFFAD8B79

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
        return format.format(Date(nowMs)).replaceFirstChar { it.uppercase(RU) }
    }

    fun build(
        archive: List<JournalRecord>,
        period: AnalyticsPeriod,
        filter: AnalyticsFilter,
        sort: AnalyticsSort,
        nowMs: Long = System.currentTimeMillis(),
    ): AnalyticsData {
        val (startMs, endMs) = periodBounds(period, nowMs)
        val periodShifts = archive.filter { it.createdAtMs in startMs until endMs }

        // Смены: каждая со своей статистикой
        val shifts = periodShifts.map { entry ->
            val records = ShiftReportGenerator.archiveRawRecords(entry)
            val acc = Accumulator()
            records.forEach(acc::add)
            val dateLabel = dayFormat.format(Date(entry.createdAtMs))
            val shiftTitle = entry.shiftLabel.ifBlank { "Смена" }
            val chips = acc.chips()
            ShiftBrief(
                key = "shift_${entry.id}_${entry.createdAtMs}",
                dateLabel = dateLabel,
                shiftTitle = shiftTitle,
                stampLabel = shiftStamp(entry.createdAtMs),
                tonnes = acc.totalTonnes(),
                records = records.size,
                documents = records.count { ExportPayload.document(it.payloadJson) != null },
                summaryLine = acc.summaryLine(),
                chips = chips,
                cards = acc.cards(filter),
                timestampMs = entry.createdAtMs,
            )
        }.let { list ->
            when (sort) {
                AnalyticsSort.DATE_DESC -> list.sortedByDescending { it.timestampMs }
                AnalyticsSort.DATE_ASC -> list.sortedBy { it.timestampMs }
                AnalyticsSort.TONNES_DESC -> list.sortedByDescending { it.tonnes }
                AnalyticsSort.NAME_ASC -> list.sortedBy { it.shiftTitle }
            }
        }

        // Итоги периода
        val total = Accumulator()
        periodShifts.forEach { entry ->
            ShiftReportGenerator.archiveRawRecords(entry).forEach(total::add)
        }

        return AnalyticsData(
            periodLabel = periodLabel(period, nowMs),
            shiftCount = periodShifts.size,
            recordCount = total.records,
            documentCount = total.documents,
            metrics = total.metrics(),
            cards = total.cards(filter),
            shifts = shifts,
        )
    }

    internal fun formatTonnes(value: Double): String {
        val rounded = kotlin.math.round(value * 100.0) / 100.0
        val plain = if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString()
        return plain.replace('.', ',')
    }

    /** «08:14» — время создания записи смены, чтобы различать смены одного дня. */
    private fun shiftStamp(timestampMs: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        return String.format(
            Locale.US,
            "%02d:%02d",
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
        )
    }

    /** Накопитель статистики: один и тот же для смены и для всего периода. */
    private class Accumulator {
        private val products = mutableMapOf<String, Triple<Double, Int, Int>>()
        private val directions = mutableMapOf<String, Pair<Double, Int>>()
        private val transports = mutableMapOf<String, Triple<Double, Int, Int>>()
        private val places = mutableMapOf<String, Pair<Double, Int>>()
        private val packing = mutableMapOf<String, Pair<Double, Int>>()
        private val tareByMarking = mutableMapOf<String, Pair<Int, Int>>()
        private val potashByName = mutableMapOf<String, Triple<Double, Double, Int>>()

        var exportTonnes = 0.0
            private set
        var rbTonnes = 0.0
            private set
        var packingTonnes = 0.0
            private set
        var tareClosing = 0
            private set
        var potashIncome = 0.0
            private set
        var potashOutgoing = 0.0
            private set
        var records = 0
            private set
        var documents = 0
            private set

        fun add(rec: JournalRecord) {
            records++
            if (ExportPayload.document(rec.payloadJson) != null) documents++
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
                        val dir = ExportPayload.direction(rec.payloadJson)?.short ?: "Без направления"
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

        /** Суммарный тоннаж смены: экспорт + РБ + фасовка. */
        fun totalTonnes(): Double = exportTonnes + rbTonnes + packingTonnes

        /** Короткая строка «что происходило» для свёрнутой карточки. */
        fun summaryLine(): String {
            val parts = buildList {
                if (exportTonnes > 0) add("экспорт ${formatTonnes(exportTonnes)} т")
                if (rbTonnes > 0) add("РБ ${formatTonnes(rbTonnes)} т")
                if (packingTonnes > 0) add("фасовка ${formatTonnes(packingTonnes)} т")
                if (tareClosing != 0) add("тара ${tareClosing} шт")
                if (potashIncome > 0 || potashOutgoing > 0) {
                    add("калий +${formatTonnes(potashIncome)} / −${formatTonnes(potashOutgoing)} т")
                }
            }
            return if (parts.isEmpty()) "записей нет" else parts.joinToString(" · ")
        }

        /** Метки разделов, которые были в смене: для мини-плашек в карточке. */
        fun chips(): List<String> = buildList {
            if (exportTonnes > 0) add("ЭКСПОРТ")
            if (rbTonnes > 0) add("ПО РБ")
            if (packingTonnes > 0) add("ФАСОВКА")
            if (tareByMarking.isNotEmpty()) add("ТАРА")
            if (potashByName.isNotEmpty()) add("КАЛИЙ")
        }

        /** Сводка периода: показатели с долями полос. */
        fun metrics(): List<SummaryMetric> {
            val maxTonnes = maxOf(exportTonnes, rbTonnes, packingTonnes, 1.0)
            val maxPotash = maxOf(potashIncome, potashOutgoing, 1.0)
            val maxTare = maxOf(tareByMarking.values.sumOf { it.first }.toDouble(), 1.0)
            return listOf(
                SummaryMetric(
                    label = "ЭКСПОРТ",
                    value = "${formatTonnes(exportTonnes)} т",
                    progress = (exportTonnes / maxTonnes).toFloat().coerceIn(0f, 1f),
                    accent = ACCENT_PRODUCTS,
                ),
                SummaryMetric(
                    label = "ПО РБ",
                    value = "${formatTonnes(rbTonnes)} т",
                    progress = (rbTonnes / maxTonnes).toFloat().coerceIn(0f, 1f),
                    accent = ACCENT_DIRECTIONS,
                ),
                SummaryMetric(
                    label = "ФАСОВКА",
                    value = "${formatTonnes(packingTonnes)} т",
                    progress = (packingTonnes / maxTonnes).toFloat().coerceIn(0f, 1f),
                    accent = ACCENT_PACKING,
                ),
                SummaryMetric(
                    label = "ТАРА",
                    value = "$tareClosing шт",
                    progress = (tareClosing.toDouble() / maxTare).toFloat().coerceIn(0f, 1f),
                    accent = ACCENT_TARE,
                ),
                SummaryMetric(
                    label = "КАЛИЙ ПРИХОД",
                    value = "${formatTonnes(potashIncome)} т",
                    progress = (potashIncome / maxPotash).toFloat().coerceIn(0f, 1f),
                    accent = ACCENT_POTASH,
                ),
                SummaryMetric(
                    label = "КАЛИЙ РАСХОД",
                    value = "${formatTonnes(potashOutgoing)} т",
                    progress = (potashOutgoing / maxPotash).toFloat().coerceIn(0f, 1f),
                    accent = ACCENT_POTASH,
                ),
            )
        }

        /** Карточки статистики с учётом выбранного фильтра. */
        fun cards(filter: AnalyticsFilter): List<AnalyticsCard> = buildList {
            if (filter == AnalyticsFilter.ALL || filter == AnalyticsFilter.EXPORT) {
                add(card("export_products", "Отгрузка на экспорт", "по маркам продукции", ACCENT_PRODUCTS, productRows()))
                add(card("export_directions", "Направления экспорта", "тонны по странам", ACCENT_DIRECTIONS, pairRows(directions)))
                add(card("export_transport", "Транспорт", "тонны и единицы по видам", ACCENT_TRANSPORT, productRows(transports)))
                add(card("export_places", "Места отгрузки", "тонны по местам", ACCENT_TRANSPORT, pairRows(places)))
            }
            if (filter == AnalyticsFilter.ALL || filter == AnalyticsFilter.PACKING) {
                add(card("packing", "Фасовка на площадки", "тонны по площадкам", ACCENT_PACKING, pairRows(packing)))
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
                add(card("tare", "Тара", "итоговые остатки по маркировке, штуки", ACCENT_TARE, rows))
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
                add(card("potash", "Склад хлористого калия", "приход и расход по наименованиям", ACCENT_POTASH, rows))
            }
        }.filter { it.rows.isNotEmpty() }

        private fun card(
            key: String,
            title: String,
            subtitle: String,
            accent: Long,
            rows: List<AnalyticsRow>,
        ) = AnalyticsCard(key = key, title = title, subtitle = subtitle, rows = rows, accent = accent)

        private fun productRows(
            source: Map<String, Triple<Double, Int, Int>> = products,
        ): List<AnalyticsRow> {
            val max = source.values.maxOfOrNull { it.first }?.takeIf { it > 0.0 } ?: 1.0
            return source.entries
                .sortedByDescending { it.value.first }
                .map { (label, value) ->
                    val detail = buildString {
                        append("записей: ${value.third}")
                        if (value.second > 0) append(" · единиц: ${value.second}")
                    }
                    AnalyticsRow(
                        label = label,
                        value = "${formatTonnes(value.first)} т",
                        detail = detail,
                        progress = (value.first / max).toFloat().coerceIn(0.04f, 1f),
                    )
                }
        }

        private fun pairRows(source: Map<String, Pair<Double, Int>>): List<AnalyticsRow> {
            val max = source.values.maxOfOrNull { it.first }?.takeIf { it > 0.0 } ?: 1.0
            return source.entries
                .sortedByDescending { it.value.first }
                .map { (label, value) ->
                    AnalyticsRow(
                        label = label,
                        value = "${formatTonnes(value.first)} т",
                        detail = "записей: ${value.second}",
                        progress = (value.first / max).toFloat().coerceIn(0.04f, 1f),
                    )
                }
        }
    }
}
