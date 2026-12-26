package my.journal.model

import java.util.Locale

/**
 * Отображение записей раздела «СКЛАД ХЛОРИСТОГО КАЛИЯ» без единиц измерения:
 *  - «KCL смесь, (150 тонн)» → «KCL смесь, (150)»;
 *  - «РАСХОД ТОНН» → «РАСХОД», «ПЕРВИЧНЫЙ ОСТАТОК Т» → «ПЕРВИЧНЫЙ ОСТАТОК».
 *
 * Сами сохранённые записи не меняются — единицы остаются в данных,
 * поэтому редактирование и разбор карточек работают как раньше.
 */
object PotashDisplay {
    private const val SECTION_KEY = "potash_warehouse"
    private const val CALC_PREFIX = "РАСЧЁТ"
    private const val MIX_PREFIX = "ЗАМЕС "

    /** Единица измерения в конце названия перед закрывающей скобкой: «(150 тонн)» → «(150)». */
    private val TITLE_UNIT = Regex("""\s*(?:тонн(?:а|ы)?|т)\s*\)""", RegexOption.IGNORE_CASE)

    /** Единица измерения в конце примечания: «РАСХОД ТОНН» → «РАСХОД». */
    private val NOTE_UNIT = Regex("""\s+(?:тонн(?:а|ы)?|т)$""", RegexOption.IGNORE_CASE)

    /** Карточка расчёта / замеса — в ней единицы нужны, её не трогаем. */
    fun isCalcCard(sectionKey: String?, title: String): Boolean {
        if (sectionKey != SECTION_KEY) return false
        val trimmed = title.trim()
        return trimmed.startsWith(CALC_PREFIX) || trimmed.startsWith(MIX_PREFIX)
    }

    /** Название карточки для показа: для склада хлористого калия без «т» / «тонн». */
    fun displayTitle(sectionKey: String?, title: String): String {
        if (sectionKey != SECTION_KEY) return title
        if (isCalcCard(sectionKey, title)) return title
        if (!title.contains('(')) return title
        return TITLE_UNIT.replace(title) { ")" }
    }

    private val RU_LOCALE = Locale("ru", "RU")
    private val UNITS_IN_NOTE = Regex("""(\d+)\s*шт\.?""", RegexOption.IGNORE_CASE)

    /** Подпись транспорта для отчёта: «белаз» → «БелАз», «хоппер» → «Хоппер». */
    private fun transportLabel(raw: String): String = when (raw.trim().lowercase(RU_LOCALE)) {
        "белаз" -> "БелАз"
        "хоппер" -> "Хоппер"
        else -> raw.trim().replaceFirstChar { it.uppercase(RU_LOCALE) }
    }

    /**
     * Две строки карточки склада хлористого калия для PNG-отчёта:
     *  1) наименование калия + остатки маленькими буквами (например «KCL белый · первичный остаток: 1343,07 т, …»);
     *  2) транспорт и количество штук (например «БелАз - 10 шт.»), если они были указаны в приходе.
     *
     * @param others записи раздела «склад хлористого калия» без карточек расчёта (title to note)
     */
    fun calcReportLines(
        calcTitle: String,
        calcNote: String,
        others: List<Pair<String, String>>,
    ): Pair<String, String?> {
        val names = others.mapNotNull { (title, _) ->
            PotashOptions.names.firstOrNull { name ->
                title.trim().startsWith(name, ignoreCase = true)
            }
        }.distinct()

        val balances = calcNote.trim().lowercase(RU_LOCALE)
        val mixPart = calcTitle.trim()
            .takeIf { it.startsWith("ЗАМЕС", ignoreCase = true) }
            ?.split(" · ")
            ?.firstOrNull()

        val first = buildList {
            if (names.isNotEmpty()) add(names.joinToString(", "))
            mixPart?.let { add(it) }
            if (balances.isNotBlank()) add(balances)
        }.joinToString(" · ")

        val pieces = linkedMapOf<String, Int>()
        others.forEach { (title, note) ->
            val op = note.split(" · ").firstOrNull()?.trim()?.lowercase(RU_LOCALE).orEmpty()
            if (!op.startsWith("приход")) return@forEach
            val transport = PotashOptions.incomingTransports.firstOrNull { tr ->
                note.contains(tr, ignoreCase = true)
            } ?: return@forEach
            val units = UNITS_IN_NOTE.find(note)?.groupValues?.get(1)?.toIntOrNull() ?: return@forEach
            if (units <= 0) return@forEach
            pieces[transport] = (pieces[transport] ?: 0) + units
        }
        val second = pieces.entries
            .joinToString(", ") { (transport, units) -> "${transportLabel(transport)} - $units шт." }
            .ifBlank { null }

        return first to second
    }

    /**
     * Примечание карточки для показа: для склада хлористого калия без «т» / «тонн».
     * Единицу убираем только в первой части («ПРИХОД ТОНН · ХОППЕР · 5 ШТ» → «ПРИХОД · ХОППЕР · 5 ШТ»).
     */
    fun displayNote(sectionKey: String?, title: String, note: String): String {
        if (sectionKey != SECTION_KEY) return note
        if (isCalcCard(sectionKey, title)) return note
        val parts = note.split(" · ")
        val head = NOTE_UNIT.replace(parts.first(), "")
        val cleanedHead = if (head.isBlank()) parts.first() else head
        val cleaned = (listOf(cleanedHead) + parts.drop(1)).joinToString(" · ")
        return if (cleaned.isBlank()) note else cleaned
    }
}
