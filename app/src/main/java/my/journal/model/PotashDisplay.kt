package my.journal.model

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

    /** Примечание карточки для показа: для склада хлористого калия без «т» / «тонн». */
    fun displayNote(sectionKey: String?, title: String, note: String): String {
        if (sectionKey != SECTION_KEY) return note
        if (isCalcCard(sectionKey, title)) return note
        val cleaned = NOTE_UNIT.replace(note, "")
        return if (cleaned.isBlank()) note else cleaned
    }
}
