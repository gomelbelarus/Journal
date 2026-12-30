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
        if (sectionKey != SECTION_KEY) return RecordDisplay.grades(title)
        if (isCalcCard(sectionKey, title)) return title
        if (!title.contains('(')) return title
        return TITLE_UNIT.replace(title) { ")" }
    }

    private val RU_LOCALE = Locale("ru", "RU")

    /** Подпись транспорта для отчёта: «белаз» → «БелАз», «хоппер» → «Хоппер». */
    fun transportLabel(raw: String): String = when (raw.trim().lowercase(RU_LOCALE)) {
        "белаз" -> "БелАз"
        "хоппер" -> "Хоппер"
        else -> raw.trim().replaceFirstChar { it.uppercase(RU_LOCALE) }
    }

    /**
     * Примечание карточки для показа: для склада хлористого калия без «т» / «тонн».
     * Единицу убираем только в первой части («ПРИХОД ТОНН · ХОППЕР · 5 ШТ» → «ПРИХОД · ХОППЕР · 5 ШТ»).
     */
    fun displayNote(sectionKey: String?, title: String, note: String): String {
        // Отгрузка и фасовка: тара приводится к единому списку («1 ТРАФ» → «1 т. траф.»)
        if (sectionKey != SECTION_KEY) return RecordDisplay.noteText(sectionKey, title, note)
        if (isCalcCard(sectionKey, title)) return RecordDisplay.grades(note)
        val parts = note.split(" · ")
        val head = NOTE_UNIT.replace(parts.first(), "")
        val cleanedHead = if (head.isBlank()) parts.first() else head
        val cleaned = (listOf(cleanedHead) + parts.drop(1)).joinToString(" · ")
        val result = if (cleaned.isBlank()) note else cleaned
        return RecordDisplay.grades(result)
    }
}
