package my.journal.model

import java.util.Locale

/**
 * Справочники раздела «ТАРА»: объём тары и маркировка.
 */
object TareOptions {
    val volumes: List<String> = listOf(
        "1 тонна",
        "0.5 тонн",
        "50 кг",
        "25 кг",
    )

    val markings: List<String> = listOf(
        "чистая тара",
        "8-15-30",
        "8-24-24",
        "8-19-29",
        "10-20-20",
        "5-17-36",
        "5-16-35",
        "16-16-16",
        "15-15-15",
        "7-16-32",
    )
}

/**
 * Запись раздела «ТАРА» (биг-бэги и мешки).
 *
 * Алгоритм: конечный остаток = первичный остаток + приход − расход − брак.
 * Хранение: title = «1 тонна · 8-15-30», note = «ОСТ 100 · ПРИХОД 20 · РАСХОД 5 · БРАК 2 · ИТОГ 113».
 * В PNG-отчёте «брак» отдельно не выводится — он прибавляется к расходу (тоже расход, в штуках).
 */
data class TareFields(
    val volume: String? = null,
    val marking: String? = null,
    val opening: String = "",
    val incoming: String = "",
    val outgoing: String = "",
    val defect: String = "",
) {
    val openingInt: Int get() = opening.toIntOrNull() ?: 0
    val incomingInt: Int get() = incoming.toIntOrNull() ?: 0
    val outgoingInt: Int get() = outgoing.toIntOrNull() ?: 0
    val defectInt: Int get() = defect.toIntOrNull() ?: 0

    /** Первичный остаток + приход − расход − брак. */
    val closingInt: Int get() = openingInt + incomingInt - outgoingInt - defectInt

    fun storedTitle(): String = listOfNotNull(volume, marking).joinToString(" · ")

    fun storedNote(): String =
        "ОСТ $openingInt · ПРИХОД $incomingInt · РАСХОД $outgoingInt · БРАК $defectInt · ИТОГ $closingInt"

    /** Строка для PNG-отчёта: без «брак» — он уже включён в расход. */
    fun reportNote(): String =
        "ОСТ: $openingInt ШТ · ПРИХОД: $incomingInt ШТ · РАСХОД: ${outgoingInt + defectInt} ШТ · ИТОГ: $closingInt ШТ"

    fun reportTitle(): String = storedTitle()

    companion object {
        private val RU = Locale("ru", "RU")
        private val STORED_PART = Regex("""^(ОСТ|ПРИХОД|РАСХОД|БРАК|ИТОГ)[\s:]+(-?\d+)""", RegexOption.IGNORE_CASE)

        /** Разбирает сохранённую запись (для редактирования). */
        fun parse(title: String, note: String): TareFields {
            val titleParts = title.split(" · ").map { it.trim() }
            val volume = titleParts.firstNotNullOfOrNull { p ->
                TareOptions.volumes.firstOrNull { it.equals(p, ignoreCase = true) }
            }
            val marking = titleParts.firstNotNullOfOrNull { p ->
                TareOptions.markings.firstOrNull { it.equals(p, ignoreCase = true) }
            }
            val values = mutableMapOf<String, String>()
            note.split(" · ").forEach { part ->
                STORED_PART.find(part.trim())?.let { m ->
                    values[m.groupValues[1].uppercase(RU)] = m.groupValues[2]
                }
            }
            return TareFields(
                volume = volume,
                marking = marking,
                opening = values["ОСТ"].orEmpty(),
                incoming = values["ПРИХОД"].orEmpty(),
                outgoing = values["РАСХОД"].orEmpty(),
                defect = values["БРАК"].orEmpty(),
            )
        }

        /** Текст записи для показа (карточка, архив, PNG). */
        fun displayTexts(recordTitle: String, recordNote: String): Pair<String, String> {
            val f = parse(recordTitle, recordNote)
            val hasParsed = f.volume != null || f.marking != null
            return if (hasParsed) f.reportTitle() to f.reportNote() else recordTitle to recordNote
        }
    }
}
