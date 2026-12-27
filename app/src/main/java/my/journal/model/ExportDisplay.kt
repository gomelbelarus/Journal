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

    /** Фрагменты вида «0 полувагонов», «0 полувагон ВИП», «(0 ед.)». */
    private val ZERO_UNIT_PART = Regex(
        """^(?:0\s*(?:шт\.?|ед\.?)|0\s+(?:полувагон(?:а|ов)?|крытых|крытый|хоппер(?:а|ов)?|автотранспорт(?:а)?|танк(?:а|ов)?)(?:\s+\S+)?|\(0\s*ед\.\))$""",
        RegexOption.IGNORE_CASE,
    )

    /** Название записи для карточки и PNG: без нулевого количества единиц транспорта. */
    fun displayTitle(sectionKey: String?, title: String): String {
        val base = PotashDisplay.displayTitle(sectionKey, title)
        if (sectionKey !in EXPORT_SECTIONS) return base
        return stripZeroUnits(base)
    }

    fun stripZeroUnits(title: String): String {
        if (!title.contains('0')) return title
        return title
            .split(", ")
            .filterNot { ZERO_UNIT_PART.matches(it.trim()) }
            .joinToString(", ")
    }
}
