package my.journal.analytics

import my.journal.data.JournalRecord
import my.journal.model.ShiftSchedule
import my.journal.report.ShiftReportGenerator

/** Порядок журналов в архиве по дате записи. */
enum class ArchiveSort(val label: String) {
    NEWEST_FIRST("СНАЧАЛА НОВЫЕ"),
    OLDEST_FIRST("СНАЧАЛА СТАРЫЕ"),
}

/**
 * Фильтры архива: смена (А/Б/В/Г), день/ночь и раздел журнала.
 * `null` в поле — фильтр выключен, показываем всё.
 */
data class ArchiveFilters(
    val shiftLetter: String? = null,
    val dayShift: Boolean? = null,
    val sectionKey: String? = null,
) {
    val isActive: Boolean get() = shiftLetter != null || dayShift != null || sectionKey != null

    /** Повторное нажатие на ту же кнопку снимает фильтр. */
    fun withShift(letter: String): ArchiveFilters =
        copy(shiftLetter = if (shiftLetter == letter) null else letter)

    fun withDayShift(day: Boolean): ArchiveFilters =
        copy(dayShift = if (dayShift == day) null else day)

    fun withSection(key: String): ArchiveFilters =
        copy(sectionKey = if (sectionKey == key) null else key)
}

/**
 * Отбор журналов архива по смене, дню/ночи и разделу.
 *
 * Смена и день/ночь берутся из подписи записи («Смена «В» (ночь)»), а если подписи нет —
 * из расписания смен по времени записи. Раздел определяется по самой записи; для снимка
 * смены («ЖУРНАЛ СМЕНЫ») — по всем разделам внутри снимка, поэтому журнал находится
 * по любой из кнопок фильтра, которые в нём есть.
 */
object ArchiveFiltering {

    /** Буквы смен по непрерывному 4-бригадному циклу. */
    val SHIFT_LETTERS = listOf("А", "Б", "В", "Г")

    /** Разделы журнала — те же, что плитки на главном экране. */
    val SECTIONS = listOf(
        "export" to "ОТГРУЗКА НА ЭКСПОРТ",
        "local_rb" to "ОТГРУЗКА ПО РБ",
        "packing_sites" to "ФАСОВКА НА ПЛОЩАДКИ",
        "potash_warehouse" to "СКЛАД КАЛИЯ",
        "tare" to "ТАРА",
    )

    /** Буква смены записи: «А», «Б», «В» или «Г» (пустая строка — если определить не удалось). */
    fun shiftLetterOf(record: JournalRecord): String {
        val fromLabel = SHIFT_LETTERS.firstOrNull { letter ->
            record.shiftLabel.contains("«$letter»") || record.shiftLabel.contains("\"$letter\"")
        }
        if (fromLabel != null) return fromLabel
        val fromSchedule = ShiftSchedule.shiftForTimestamp(record.createdAtMs).shiftTitle
        return SHIFT_LETTERS.firstOrNull { letter -> fromSchedule.contains("«$letter»") }.orEmpty()
    }

    /** Дневная смена (07:30–19:30) или ночная. */
    fun isDayShiftOf(record: JournalRecord): Boolean = when {
        record.shiftLabel.contains("ночь", ignoreCase = true) -> false
        record.shiftLabel.contains("день", ignoreCase = true) -> true
        else -> ShiftSchedule.shiftForTimestamp(record.createdAtMs).isDayShift
    }

    /** Разделы, записи которых есть в журнале (у снимка смены их несколько). */
    fun sectionKeysOf(record: JournalRecord): Set<String> =
        ShiftReportGenerator.archiveRawRecords(record)
            .mapNotNullTo(mutableSetOf()) { it.sectionKey.ifBlank { null } }

    fun matches(record: JournalRecord, filters: ArchiveFilters): Boolean {
        if (filters.shiftLetter != null && shiftLetterOf(record) != filters.shiftLetter) return false
        if (filters.dayShift != null && isDayShiftOf(record) != filters.dayShift) return false
        if (filters.sectionKey != null && filters.sectionKey !in sectionKeysOf(record)) return false
        return true
    }

    /** Отфильтрованный и отсортированный список журналов. */
    fun apply(
        items: List<JournalRecord>,
        filters: ArchiveFilters,
        sort: ArchiveSort,
    ): List<JournalRecord> {
        val filtered = if (filters.isActive) items.filter { matches(it, filters) } else items
        return when (sort) {
            ArchiveSort.NEWEST_FIRST -> filtered.sortedByDescending { it.createdAtMs }
            ArchiveSort.OLDEST_FIRST -> filtered.sortedBy { it.createdAtMs }
        }
    }
}
