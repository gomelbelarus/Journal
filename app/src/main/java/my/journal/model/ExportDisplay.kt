package my.journal.model

/**
 * Отображение записей разделов «ОТГРУЗКА НА ЭКСПОРТ» и «ОТГРУЗКА ПО РБ».
 *
 * Запись можно добавить без единиц транспорта (ноль). Тогда в карточке и в PNG-отчёте
 * ноль единиц не печатается: остаётся только вид транспорта.
 * Старые и отредактированные записи вида «7-16-32, 0 полувагонов, (150 тонн), процесс»
 * показываются как «7-16-32, (150 тонн), процесс».
 */
object ExportDisplay {

    private val EXPORT_SECTIONS = setOf("export", "local_rb")

    /** Слова, по которым узнаётся часть записи с транспортом. */
    private val TRANSPORT_WORDS = listOf(
        "полувагон", "крыт", "хоппер", "автотранспорт", "танк",
    )

    /** «1 крытый», «3 полувагона СОБ» — количество единиц транспорта в начале фрагмента. */
    private val LEADING_UNITS = Regex("""^(\d+)\s+\S+""")

    /** Фрагменты вида «0 полувагонов», «0 полувагон ВИП», «(0 ед.)». */
    private val ZERO_UNIT_PART = Regex(
        """^(?:0\s*(?:шт\.?|ед\.?)|0\s+(?:полувагон(?:а|ов)?|крытых|крытый|хоппер(?:а|ов)?|автотранспорт(?:а)?|танк(?:а|ов)?)(?:\s+\S+)?|\(0\s*ед\.\))$""",
        RegexOption.IGNORE_CASE,
    )

    /** Название записи для карточки и PNG: без нулевого количества единиц транспорта. */
    fun displayTitle(sectionKey: String?, title: String): String {
        val base = PotashDisplay.displayTitle(sectionKey, title)
        if (sectionKey !in EXPORT_SECTIONS) return base
        // «максим» → «Максим», «процесс» → «Процесс»
        return RecordDisplay.capitalizePlacesInTitle(stripZeroUnits(base))
    }

    /**
     * Количество единиц транспорта из названия записи (0 — если их нет).
     * «8-24-24, 1 крытый, (62,35 тонны), Максим» → 1; «8-24-24, крытый, (0,65 тонны), 18 путь» → 0.
     */
    fun unitsOf(title: String): Int {
        title.split(", ").forEach { rawPart ->
            val part = rawPart.trim()
            val lower = part.lowercase()
            if (TRANSPORT_WORDS.none { lower.contains(it) }) return@forEach
            LEADING_UNITS.matchEntire(part)?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
            return 0
        }
        return 0
    }

    /**
     * Запись — «часть отгрузки»: продукт без своих единиц транспорта,
     * который уехал в том же транспорте, что и карточка с вагонами.
     */
    fun isPartOfTransport(sectionKey: String?, title: String): Boolean {
        if (sectionKey !in EXPORT_SECTIONS) return false
        return unitsOf(title) == 0
    }

    /** Записи без единиц транспорта всегда идут ниже записей с транспортом. */
    fun sortForDisplay(
        sectionKey: String?,
        records: List<my.journal.data.JournalRecord>,
    ): List<my.journal.data.JournalRecord> {
        if (sectionKey !in EXPORT_SECTIONS) return records
        val (withUnits, parts) = records.partition { !isPartOfTransport(sectionKey, it.title) }
        return withUnits + parts
    }

    fun stripZeroUnits(title: String): String {
        if (!title.contains('0')) return title
        return title
            .split(", ")
            .filterNot { ZERO_UNIT_PART.matches(it.trim()) }
            .joinToString(", ")
    }
}
