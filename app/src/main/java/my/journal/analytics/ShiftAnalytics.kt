package my.journal.analytics

import my.journal.data.JournalRecord
import my.journal.model.ExportPayload
import my.journal.model.PotashOptions
import my.journal.model.RecordDisplay
import my.journal.model.TareFields
import my.journal.report.ShiftReportGenerator
import my.journal.model.Numbers
import my.journal.model.PotashFill
import my.journal.ui.components.computePotashSummary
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

/**
 * Одна запись, из которой сложился показатель: полный текст и контекст смены.
 * Показывается при раскрытии строки (например «Грузия» → все отгрузки по Грузии).
 */
data class RecordDetail(
    val title: String,
    val note: String,
    val badge: String,
    val dateLabel: String,
    val shiftTitle: String,
    val stampMs: Long,
    val direction: String? = null,
)

/** Строка статистики: название, значение, пояснение, доля полосы и исходные записи. */
data class AnalyticsRow(
    val label: String,
    val value: String,
    val detail: String = "",
    val progress: Float = 0f,
    val records: List<RecordDetail> = emptyList(),
)

/** Карточка статистики (группа показателей). */
data class AnalyticsCard(
    val key: String,
    val title: String,
    val subtitle: String,
    val rows: List<AnalyticsRow>,
    val accent: Long,
    /** Значения для мини-графика (0…100): заполняемость чаши по сменам периода. */
    val spark: List<Float> = emptyList(),
    /** Подпись под мини-графиком. */
    val sparkCaption: String = "",
)

/** Показатель сводки: подпись, значение, доля полосы и исходные записи для раскрытия. */
data class SummaryMetric(
    val label: String,
    val value: String,
    val progress: Float,
    val accent: Long,
    val records: List<RecordDetail> = emptyList(),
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
    /** Заполняемость чаши склада калия на конец смены, 0…100 (null — если калия не было). */
    val potashFillPercent: Double? = null,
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

    /**
     * Годы, за которые в архиве есть записи, плюс текущий год — от нового к старому.
     * Первым всегда идёт текущий год: аналитика открывается на нём.
     */
    fun availableYears(
        archive: List<JournalRecord>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<Int> {
        val years = mutableSetOf<Int>()
        archive.forEach { entry ->
            years.add(Calendar.getInstance().apply { timeInMillis = entry.createdAtMs }.get(Calendar.YEAR))
        }
        years.add(Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.YEAR))
        return years.sortedDescending()
    }

    /** Первое января выбранного года — чтобы границы периода считались по нему, а не по текущей дате. */
    private fun yearAnchor(year: Int, nowMs: Long): Long {
        val now = Calendar.getInstance().apply { timeInMillis = nowMs }
        if (year >= now.get(Calendar.YEAR)) return nowMs
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 31)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }


    /**
     * Кэш итогов: годовой период на большом архиве считается заметно долго,
     * а при переключении «месяц ⇄ год» и фильтров одни и те же данные считаются повторно.
     * Ключ — отпечаток архива + параметры, поэтому кэш не отдаёт устаревшие числа.
     */
    private const val CACHE_SIZE = 8
    private val cache = object : LinkedHashMap<String, AnalyticsData>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AnalyticsData>?): Boolean =
            size > CACHE_SIZE
    }

    /** Отпечаток архива: количество, границы по времени и последние идентификаторы. */
    private fun archiveFingerprint(archive: List<JournalRecord>): String {
        if (archive.isEmpty()) return "0"
        val ids = archive.takeLast(3).joinToString(",") { it.id.toString() }
        val maxStamp = archive.maxOf { it.createdAtMs }
        return "${archive.size}:$maxStamp:$ids"
    }

    fun build(
        archive: List<JournalRecord>,
        period: AnalyticsPeriod,
        filter: AnalyticsFilter,
        sort: AnalyticsSort,
        nowMs: Long = System.currentTimeMillis(),
        year: Int? = null,
    ): AnalyticsData {
        val cacheKey = "${archiveFingerprint(archive)}|$period|${year ?: "-"}|$filter|$sort|${nowMs / 60_000}"
        synchronized(cache) { cache[cacheKey] }?.let { return it }
        return buildUncached(archive, period, filter, sort, nowMs, year).also { data ->
            synchronized(cache) { cache[cacheKey] = data }
        }
    }

    private fun buildUncached(
        archive: List<JournalRecord>,
        period: AnalyticsPeriod,
        filter: AnalyticsFilter,
        sort: AnalyticsSort,
        nowMs: Long,
        year: Int? = null,
    ): AnalyticsData {
        // Выбранный год сдвигает период назад: считаем январь—декабрь именно этого года
        val anchorMs = if (period == AnalyticsPeriod.YEAR && year != null) yearAnchor(year, nowMs) else nowMs
        val (startMs, endMs) = periodBounds(period, anchorMs)
        val periodShifts = archive.filter { it.createdAtMs in startMs until endMs }

        // Смены: каждая со своей статистикой
        val shifts = periodShifts.map { entry ->
            val records = ShiftReportGenerator.archiveRawRecords(entry)
            val dateLabel = dayFormat.format(Date(entry.createdAtMs))
            val shiftTitle = entry.shiftLabel.ifBlank { "Смена" }
            val acc = Accumulator()
            records.forEach { acc.add(it, dateLabel, shiftTitle) }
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
                potashFillPercent = acc.potashFillPercent(),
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
            val dateLabel = dayFormat.format(Date(entry.createdAtMs))
            val shiftTitle = entry.shiftLabel.ifBlank { "Смена" }
            ShiftReportGenerator.archiveRawRecords(entry).forEach { total.add(it, dateLabel, shiftTitle) }
        }

        // История заполняемости: смены по возрастанию времени, только те, где был калий
        val fillHistory = shifts
            .sortedBy { it.timestampMs }
            .mapNotNull { it.potashFillPercent }
        val deltaPp = if (fillHistory.size >= 2) {
            fillHistory.last() - fillHistory[fillHistory.size - 2]
        } else {
            null
        }

        return AnalyticsData(
            periodLabel = periodLabel(period, anchorMs),
            shiftCount = periodShifts.size,
            recordCount = total.records,
            documentCount = total.documents,
            metrics = total.metrics(),
            cards = total.cards(filter, fillHistory, deltaPp),
            shifts = shifts,
        )
    }

    /** Тонны без округления — см. [my.journal.model.Numbers]. */
    internal fun formatTonnes(value: Double): String = Numbers.exact(value)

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

    /** Накопитель по одному названию (марка, страна, транспорт и т.д.) вместе с записями. */
    private class Bucket {
        var tonnes = 0.0
        var units = 0
        var count = 0
        var closing = 0
        var income = 0.0
        var outgoing = 0.0
        val records = mutableListOf<RecordDetail>()
    }

    /** Накопитель статистики: один и тот же для смены и для всего периода. */
    private class Accumulator {
        private val products = mutableMapOf<String, Bucket>()
        private val directions = mutableMapOf<String, Bucket>()
        private val transports = mutableMapOf<String, Bucket>()
        private val places = mutableMapOf<String, Bucket>()
        private val packing = mutableMapOf<String, Bucket>()
        private val tareByMarking = mutableMapOf<String, Bucket>()
        private val potashByName = mutableMapOf<String, Bucket>()

        /** Сырые записи склада калия — нужны для расчёта заполняемости чаши. */
        private val potashRecords = mutableListOf<JournalRecord>()
        /** Те же записи в виде карточек для раскрытия строки аналитики. */
        private val potashFillDetails = mutableListOf<RecordDetail>()

        // Записи для раскрытия строк сводки «ЭКСПОРТ / ПО РБ / ФАСОВКА / ТАРА / КАЛИЙ»
        private val exportRecords = mutableListOf<RecordDetail>()
        private val rbRecords = mutableListOf<RecordDetail>()
        private val packingRecords = mutableListOf<RecordDetail>()
        private val tareRecords = mutableListOf<RecordDetail>()
        private val potashIncomeRecords = mutableListOf<RecordDetail>()
        private val potashOutgoingRecords = mutableListOf<RecordDetail>()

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

        fun add(rec: JournalRecord, dateLabel: String, shiftTitle: String) {
            records++
            if (ExportPayload.document(rec.payloadJson) != null) documents++

            fun bucket(map: MutableMap<String, Bucket>, key: String): Bucket =
                map.getOrPut(key) { Bucket() }

            fun detail(badge: String, direction: String? = null) = RecordDetail(
                title = rec.title,
                note = rec.note,
                badge = badge,
                dateLabel = dateLabel,
                shiftTitle = shiftTitle,
                stampMs = rec.createdAtMs,
                direction = direction,
            )

            when (rec.sectionKey) {
                "export", "local_rb" -> {
                    val f = parseExportRecord(rec.title, rec.note)
                    val tonnes = f.quantity.replace(',', '.').toDoubleOrNull() ?: 0.0
                    val units = f.transportUnits.toIntOrNull() ?: 0
                    val isExport = rec.sectionKey == "export"
                    if (isExport) exportTonnes += tonnes else rbTonnes += tonnes

                    val directionShort = if (isExport) {
                        ExportPayload.direction(rec.payloadJson)?.short ?: "Без направления"
                    } else {
                        null
                    }
                    val badge = if (isExport) "ЭКСПОРТ" else "ПО РБ"
                    val sectionDetail = detail(badge = badge, direction = directionShort)
                    if (isExport) exportRecords += sectionDetail else rbRecords += sectionDetail

                    f.product?.let { raw ->
                        val marca = RecordDisplay.grades(raw)
                        val b = bucket(products, marca)
                        b.tonnes += tonnes
                        b.units += units
                        b.count += 1
                        b.records += detail(badge = marca, direction = directionShort)
                    }
                    if (directionShort != null) {
                        val b = bucket(directions, directionShort)
                        b.tonnes += tonnes
                        b.units += units
                        b.count += 1
                        b.records += detail(badge = badge, direction = directionShort)
                    }
                    f.transport?.let { transport ->
                        val b = bucket(transports, transport)
                        b.tonnes += tonnes
                        b.units += units
                        b.count += 1
                        b.records += detail(badge = badge, direction = directionShort)
                    }
                    f.place?.let { place ->
                        val b = bucket(places, place)
                        b.tonnes += tonnes
                        b.units += units
                        b.count += 1
                        b.records += detail(badge = badge, direction = directionShort)
                    }
                }

                "packing_sites" -> {
                    val f = parsePackingRecord(rec.title, rec.note)
                    val tonnes = f.quantity.replace(',', '.').toDoubleOrNull() ?: 0.0
                    packingTonnes += tonnes
                    val packingDetail = detail(badge = "ФАСОВКА")
                    packingRecords += packingDetail
                    val b = bucket(packing, f.storagePlace ?: "Без площадки")
                    b.tonnes += tonnes
                    b.count += 1
                    b.records += packingDetail
                }

                "tare" -> {
                    val f = TareFields.parse(rec.title, rec.note)
                    val marking = f.marking ?: f.volume ?: "Тара"
                    tareClosing += f.closingInt
                    val tareDetail = detail(badge = "ТАРА")
                    tareRecords += tareDetail
                    val b = bucket(tareByMarking, marking)
                    b.closing += f.closingInt
                    b.count += 1
                    b.records += tareDetail
                }

                "potash_warehouse" -> {
                    val f = parsePotashRecord(rec.title, rec.note)
                    val qty = f.quantity.replace(',', '.').toDoubleOrNull() ?: 0.0
                    val potashDetail = detail(badge = "КАЛИЙ")
                    potashRecords += rec
                    potashFillDetails += potashDetail
                    when (f.operation) {
                        PotashOptions.OP_INCOMING -> {
                            potashIncome += qty
                            potashIncomeRecords += potashDetail
                        }
                        PotashOptions.OP_OUTGOING -> {
                            potashOutgoing += qty
                            potashOutgoingRecords += potashDetail
                        }
                    }
                    val name = f.name ?: return
                    val b = bucket(potashByName, name)
                    when (f.operation) {
                        PotashOptions.OP_INCOMING -> b.income += qty
                        PotashOptions.OP_OUTGOING -> b.outgoing += qty
                    }
                    b.count += 1
                    b.records += detail(badge = "КАЛИЙ")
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
        /** Заполняемость чаши на конец смены по записям склада калия. */
        fun potashFillPercent(): Double? =
            if (potashRecords.isEmpty()) null
            else PotashFill.cappedPercent(computePotashSummary(potashRecords).total.closing)

        fun chips(): List<String> = buildList {
            if (exportTonnes > 0) add("ЭКСПОРТ")
            if (rbTonnes > 0) add("ПО РБ")
            if (packingTonnes > 0) add("ФАСОВКА")
            if (tareByMarking.isNotEmpty()) add("ТАРА")
            if (potashByName.isNotEmpty()) {
                add("КАЛИЙ")
                // Заполняемость чаши прямо в чипах смены
                potashFillPercent()?.let { add("ЧАША ${kotlin.math.round(it).toInt()}%") }
            }
        }

        /** Сводка периода: показатели с долями полос. */
        fun metrics(): List<SummaryMetric> {
            val maxTonnes = maxOf(exportTonnes, rbTonnes, packingTonnes, 1.0)
            val maxPotash = maxOf(potashIncome, potashOutgoing, 1.0)
            val maxTare = maxOf(tareByMarking.values.sumOf { it.closing }.toDouble(), 1.0)
            return listOf(
                SummaryMetric(
                    label = "ЭКСПОРТ",
                    value = "${formatTonnes(exportTonnes)} т",
                    progress = (exportTonnes / maxTonnes).toFloat().coerceIn(0f, 1f),
                    accent = ACCENT_PRODUCTS,
                    records = exportRecords.newestFirst(),
                ),
                SummaryMetric(
                    label = "ПО РБ",
                    value = "${formatTonnes(rbTonnes)} т",
                    progress = (rbTonnes / maxTonnes).toFloat().coerceIn(0f, 1f),
                    accent = ACCENT_DIRECTIONS,
                    records = rbRecords.newestFirst(),
                ),
                SummaryMetric(
                    label = "ФАСОВКА",
                    value = "${formatTonnes(packingTonnes)} т",
                    progress = (packingTonnes / maxTonnes).toFloat().coerceIn(0f, 1f),
                    accent = ACCENT_PACKING,
                    records = packingRecords.newestFirst(),
                ),
                SummaryMetric(
                    label = "ТАРА",
                    value = "$tareClosing шт",
                    progress = (tareClosing.toDouble() / maxTare).toFloat().coerceIn(0f, 1f),
                    accent = ACCENT_TARE,
                    records = tareRecords.newestFirst(),
                ),
                SummaryMetric(
                    label = "КАЛИЙ ПРИХОД",
                    value = "${formatTonnes(potashIncome)} т",
                    progress = (potashIncome / maxPotash).toFloat().coerceIn(0f, 1f),
                    accent = ACCENT_POTASH,
                    records = potashIncomeRecords.newestFirst(),
                ),
                SummaryMetric(
                    label = "КАЛИЙ РАСХОД",
                    value = "${formatTonnes(potashOutgoing)} т",
                    progress = (potashOutgoing / maxPotash).toFloat().coerceIn(0f, 1f),
                    accent = ACCENT_POTASH,
                    records = potashOutgoingRecords.newestFirst(),
                ),
            )
        }

        /** Карточки статистики с учётом выбранного фильтра. */
        fun cards(
            filter: AnalyticsFilter,
            fillHistory: List<Double> = emptyList(),
            deltaPp: Double? = null,
        ): List<AnalyticsCard> = buildList {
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
                    .sortedByDescending { it.value.closing }
                    .map { (label, b) ->
                        AnalyticsRow(
                            label = label,
                            value = "${b.closing} шт",
                            detail = "записей: ${b.count}",
                            progress = 0.6f,
                            records = b.records.newestFirst(),
                        )
                    }
                add(card("tare", "Тара", "итоговые остатки по маркировке, штуки", ACCENT_TARE, rows))
            }
            if (filter == AnalyticsFilter.ALL || filter == AnalyticsFilter.POTASH) {
                val rows = potashByName.entries
                    .sortedByDescending { it.value.outgoing }
                    .map { (label, b) ->
                        AnalyticsRow(
                            label = label,
                            value = "приход ${formatTonnes(b.income)} т",
                            detail = "расход ${formatTonnes(b.outgoing)} т · записей: ${b.count}",
                            progress = if (b.outgoing > 0) 0.75f else 0.4f,
                            records = b.records.newestFirst(),
                        )
                    }
                val fillRow = potashFillRow(deltaPp)
                val potashRows = if (fillRow != null) listOf(fillRow) + rows else rows
                add(
                    card(
                        "potash",
                        "Склад хлористого калия",
                        if (fillRow != null) "заполняемость чаши, приход и расход" else "приход и расход по наименованиям",
                        ACCENT_POTASH,
                        potashRows,
                    ).let { base ->
                        if (fillHistory.size >= 2) {
                            base.copy(
                                spark = fillHistory.map { it.toFloat() },
                                sparkCaption = sparkCaption(fillHistory, deltaPp),
                            )
                        } else {
                            base
                        }
                    }
                )
            }
        }.filter { it.rows.isNotEmpty() }

        /** «Заполняемость чаши» — первая строка карточки склада, с полосой 0…100 %. */
        private fun potashFillRow(deltaPp: Double?): AnalyticsRow? {
            if (potashRecords.isEmpty()) return null
            val closing = computePotashSummary(potashRecords).total.closing
            val percent = PotashFill.cappedPercent(closing)
            return AnalyticsRow(
                label = "Заполняемость чаши",
                value = PotashFill.percentLabel(closing),
                detail = buildString {
                    append("в чаше ${PotashFill.tonnesLabel(closing)}")
                    if (deltaPp != null) append(" · ${deltaLabel(deltaPp)}")
                    append(" · записей: ${potashRecords.size}")
                },
                progress = (percent / 100.0).toFloat().coerceIn(0f, 1f),
                records = potashFillDetails.newestFirst(),
            )
        }

        /** «+2,4 п.п. к прошлой смене» / «−1,8 п.п. …». */
        private fun deltaLabel(delta: Double): String = Numbers.deltaPp(delta) + " к прошлой смене"

        /** Подпись под мини-графиком: сколько смен и общая динамика. */
        private fun sparkCaption(history: List<Double>, delta: Double?): String {
            val head = if (history.size == 1) "1 смена" else "${history.size} смен"
            val tail = delta?.let { deltaLabel(it) } ?: "динамика"
            return "заполняемость по сменам · $head · $tail"
        }

        private fun card(
            key: String,
            title: String,
            subtitle: String,
            accent: Long,
            rows: List<AnalyticsRow>,
        ) = AnalyticsCard(key = key, title = title, subtitle = subtitle, rows = rows, accent = accent)

        private fun List<RecordDetail>.newestFirst(): List<RecordDetail> =
            sortedByDescending { it.stampMs }

        private fun productRows(source: Map<String, Bucket> = products): List<AnalyticsRow> {
            val max = source.values.maxOfOrNull { it.tonnes }?.takeIf { it > 0.0 } ?: 1.0
            return source.entries
                .sortedByDescending { it.value.tonnes }
                .map { (label, b) ->
                    val detail = buildString {
                        append("записей: ${b.count}")
                        if (b.units > 0) append(" · единиц: ${b.units}")
                    }
                    AnalyticsRow(
                        label = label,
                        value = "${formatTonnes(b.tonnes)} т",
                        detail = detail,
                        progress = (b.tonnes / max).toFloat().coerceIn(0.04f, 1f),
                        records = b.records.newestFirst(),
                    )
                }
        }

        private fun pairRows(source: Map<String, Bucket>): List<AnalyticsRow> {
            val max = source.values.maxOfOrNull { it.tonnes }?.takeIf { it > 0.0 } ?: 1.0
            return source.entries
                .sortedByDescending { it.value.tonnes }
                .map { (label, b) ->
                    AnalyticsRow(
                        label = label,
                        value = "${formatTonnes(b.tonnes)} т",
                        detail = "записей: ${b.count}",
                        progress = (b.tonnes / max).toFloat().coerceIn(0.04f, 1f),
                        records = b.records.newestFirst(),
                    )
                }
        }
    }
}
