package my.journal.model

import java.util.Locale

/**
 * Единый вид записей в приложении и в PNG-отчёте.
 *
 * 1. Марки продукта пишутся через двоеточие: «16-16-16» → «16:16:16».
 *    Старые записи в базе не переписываются — двоеточие подставляется при показе,
 *    а разбор по-прежнему понимает и дефис, и двоеточие.
 * 2. Карточка отгрузки (экспорт и РБ) собирается в две строки:
 *    жирная «16:16:16 (3 тонны), из Максим» и обычная
 *    «(красный), тара - 50 кг [автотранспорт - 1 единица]».
 */
object RecordDisplay {

    private val RU = Locale("ru", "RU")

    /** Три числа через дефис — это марка продукта: «7-16-32» → «7:16:32». */
    private val GRADE_DASHED = Regex("""\b(\d{1,2})-(\d{1,2})-(\d{1,2})\b""")

    /** Заменяет дефисы в марке на двоеточия, остальной текст не трогает. */
    fun grades(text: String): String {
        if (!text.contains('-')) return text
        return GRADE_DASHED.replace(text) { m ->
            "${m.groupValues[1]}:${m.groupValues[2]}:${m.groupValues[3]}"
        }
    }

    /** Сравнение названий справочников без учёта регистра и разделителя марки. */
    fun sameOption(value: String, option: String): Boolean =
        value.equals(option, ignoreCase = true) ||
            grades(value).equals(grades(option), ignoreCase = true)

    /** «3 тонны», «21 тонна», «186 тонн», «62,35 тонны». */
    fun tonnesLabel(quantity: String): String {
        val qty = quantity.trim()
        if (qty.isEmpty()) return ""
        val word = if (qty.contains(',') || qty.contains('.')) {
            "тонны"
        } else {
            val value = qty.toIntOrNull() ?: return "тонн"
            val tail10 = value % 10
            val tail100 = value % 100
            when {
                tail10 == 1 && tail100 != 11 -> "тонна"
                tail10 in 2..4 && tail100 !in 12..14 -> "тонны"
                else -> "тонн"
            }
        }
        return "$qty $word"
    }

    /** «1 единица», «3 единицы», «5 единиц». */
    fun unitsLabel(units: Int): String {
        val tail10 = units % 10
        val tail100 = units % 100
        val word = when {
            tail10 == 1 && tail100 != 11 -> "единица"
            tail10 in 2..4 && tail100 !in 12..14 -> "единицы"
            else -> "единиц"
        }
        return "$units $word"
    }

    /**
     * Две строки карточки отгрузки для PNG-отчёта.
     * Возвращает [жирная строка] и [обычная строка] (вторая может быть пустой).
     */
    fun exportLines(title: String, note: String): Pair<String, String> {
        val parts = title.split(", ").map { it.trim() }.filter { it.isNotEmpty() }
        val noteParts = note.split(", ").map { it.trim() }.filter { it.isNotEmpty() }

        val product = parts.firstOrNull { part -> ExportOptions.products.any { sameOption(part, it) } }
        val place = parts.firstOrNull { part -> ExportOptions.places.any { sameOption(part, it) } }
        val transportPart = parts.firstOrNull { part ->
            ExportOptions.transports.any { sameOption(part, it) }
        } ?: parts.firstOrNull { part -> TRANSPORT_HINTS.any { hint -> part.lowercase(RU).contains(hint) } }
        val transport = transportPart?.let { transportLabel(it) }
        val units = parts.firstNotNullOfOrNull { part ->
            TRANSPORT_UNITS.matchEntire(part)?.groupValues?.get(1)
        }?.toIntOrNull() ?: 0
        val quantity = parts.firstNotNullOfOrNull { part ->
            QUANTITY_TONNES.matchEntire(part)?.groupValues?.get(1)
        }

        val color = noteParts.firstOrNull { part -> ExportOptions.colors.any { sameOption(part, it) } }
            ?: noteParts.firstOrNull { part ->
                part.lowercase(RU) in setOf("красный", "белый", "розовый", "крашенный")
            }
        val packaging = noteParts.firstOrNull { part ->
            ExportOptions.packaging.any { sameOption(part, it) }
        } ?: noteParts.firstOrNull { part -> part != color }

        // Жирная строка: марка (тонны), из место отгрузки
        val head = buildString {
            append(grades(product ?: parts.firstOrNull().orEmpty()))
            quantity?.let { qty ->
                val label = tonnesLabel(qty)
                if (label.isNotEmpty()) append(" ($label)")
            }
            place?.let { append(", из $it") }
        }.trim()

        // Обычная строка: (цвет), тара - упаковка [транспорт - N единиц]
        val tail = buildString {
            color?.let { append("(${it.lowercase(RU)})") }
            packaging?.let { pack ->
                if (isNotEmpty()) append(", ")
                append("тара - ${pack.lowercase(RU)}")
            }
            if (transport != null) {
                if (isNotEmpty()) append(' ')
                append("[$transport")
                if (units > 0) append(" - ${unitsLabel(units)}")
                append(']')
            }
        }

        val fallbackHead = grades(title)
        val fallbackTail = grades(note)
        return when {
            head.isBlank() && tail.isBlank() -> fallbackHead to fallbackTail
            head.isBlank() -> fallbackHead to tail
            else -> head to tail
        }
    }

    /**
     * «1 автотранспорт» → «автотранспорт», «3 полувагона СОБ» → «полувагон СОБ»,
     * «2 крытых» → «крытый»: подпись транспорта без количества единиц.
     */
    private fun transportLabel(part: String): String {
        val lower = part.lowercase(RU).replace(LEADING_COUNT, "").trim()
        ExportOptions.transports.firstOrNull { option ->
            val optionLower = option.lowercase(RU)
            if (optionLower.startsWith(GONDOLA)) {
                val marker = optionLower.removePrefix(GONDOLA).trim()
                marker.isNotEmpty() && lower.contains(marker)
            } else {
                lower.startsWith(optionLower.take(4)) || optionLower.startsWith(lower.take(4))
            }
        }?.let { return it }
        return when {
            lower.startsWith("полувагон") -> ExportOptions.transports.first()
            lower.startsWith("крыт") -> "крытый"
            lower.startsWith("хоппер") -> "хоппер"
            lower.startsWith("автотранспорт") -> "автотранспорт"
            lower.startsWith("танк") -> "танк"
            else -> lower.ifEmpty { part }
        }
    }

    private const val GONDOLA = "полувагон"
    private val LEADING_COUNT = Regex("""^\d+\s+""")
    private val TRANSPORT_HINTS = listOf("полувагон", "крыт", "хоппер", "автотранспорт", "танк")

    /** «1 автотранспорт», «3 полувагона СОБ» — количество единиц в начале фрагмента. */
    private val TRANSPORT_UNITS = Regex("""^(\d+)\s+\S+""")

    /** «(3 тонны)», «(62,35 тонны)». */
    private val QUANTITY_TONNES = Regex("""^\((\d+(?:[.,]\d+)?)\s*(?:тонн\S*|т)\)$""", RegexOption.IGNORE_CASE)
}
