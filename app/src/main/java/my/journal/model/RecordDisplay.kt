package my.journal.model

import java.util.Locale

/**
 * Единый вид записей в приложении и в PNG-отчёте.
 *
 * 1. Марки продукта пишутся через двоеточие: «16-16-16» → «16:16:16».
 *    Старые записи в базе не переписываются — двоеточие подставляется при показе,
 *    а разбор по-прежнему понимает и дефис, и двоеточие.
 * 2. Карточка отгрузки (и экспорт, и РБ) собирается в две строки:
 *    жирная «8:19:29 (14 тонн), из - ПВК» и обычная
 *    «(красный цвет), тара - 1 т. траф. [автотранспорт]».
 * 3. Места отгрузки пишутся с заглавной буквы, в отчёте — в родительном падеже
 *    («из - Компрессорной», «из - 18 пути», «из - ПВК»).
 * 4. Цвет: «красный/белый/розовый» + слово «цвет», «крашенный» — без него.
 * 5. Тара печатается по единому списку («навал», «1 т. траф.», «50 кг чист.» и т.д.),
 *    старые записи («1 ТРАФ», «50 КГ») приводятся к нему при показе.
 * 6. Автотранспорт — без количества единиц; остальной транспорт — «хоппер - 8 штук».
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

    fun capitalize(text: String): String =
        text.trim().replaceFirstChar { it.uppercase(RU) }

    // ---------------------------------------------------------------- места отгрузки

    /** Родительный падеж для фразы «из - …». */
    private val PLACE_GENITIVE = mapOf(
        "процесс" to "Процесса",
        "рампа склада" to "Рампы склада",
        "18 путь" to "18 пути",
        "компрессорная" to "Компрессорной",
        "сушка" to "Сушки",
        "пвк" to "ПВК",
        "тсу" to "ТСУ",
        "кислородка" to "Кислородки",
        "скц-1" to "СКЦ-1",
        "максим" to "Максим",
        "рмц" to "РМЦ",
        "бетонка" to "Бетонки",
        "дорога на дэпо" to "Дороги на ДЭПО",
        "дорога кирпичного" to "Дороги Кирпичного",
        "автовесовая" to "Автовесовой",
        "ул. складская" to "Ул. Складской",
        "улица складская" to "Ул. Складской",
        "дорога на зачистку" to "Дороги на зачистку",
    )

    /** «ПВК» в отчёте: «из - ПВК»; «Компрессорная» → «из - Компрессорной». */
    fun placeGenitive(place: String): String {
        val key = place.trim().lowercase(RU)
        PLACE_GENITIVE[key]?.let { return it }
        return capitalize(place)
    }

    /** Название места для приложения: с заглавной буквы. */
    fun placeTitle(place: String): String = capitalize(place)

    /** Приводит места отгрузки в названии записи к виду с заглавной буквы. */
    fun capitalizePlacesInTitle(title: String): String {
        if (title.isBlank()) return title
        return title.split(", ").joinToString(", ") { part ->
            val trimmed = part.trim()
            val known = ExportOptions.places.firstOrNull { sameOption(trimmed, it) }
            when {
                known != null -> known
                else -> part
            }
        }
    }

    // ---------------------------------------------------------------- тара и цвет

    /**
     * Ключ тары без оформления: «1 ТРАФ», «1 т. траф.», «0.5 чист», «50 КГ» →
     * («1», «траф»), («0.5», «чист»), («50кг», "").
     */
    private val PACKAGING = Regex(
        """^(?<volume>навал|\d+(?:[.,]\d+)?)\s*(?<unit>кг|т)?\.?\s*(?<kind>траф|чист)?\.?$""",
        RegexOption.IGNORE_CASE,
    )

    private fun packagingParts(raw: String): Pair<String, String>? {
        val text = raw.trim().lowercase(RU).replace("  ", " ")
        if (text.startsWith("навал")) return "навал" to ""
        val m = PACKAGING.find(text) ?: return null
        val volume = m.groups["volume"]?.value?.replace(',', '.') ?: return null
        val unit = m.groups["unit"]?.value.orEmpty()
        val kind = m.groups["kind"]?.value.orEmpty()
        val volumeKey = when {
            volume == "навал" -> "навал"
            unit == "кг" -> volume + "кг" // 50 кг / 25 кг
            else -> volume // 1 / 0.5 (тонны)
        }
        return volumeKey to kind
    }

    /** «навал», «1 т. траф.», «0.5 т. чист.», «50 кг траф.», «25 кг чист.». */
    fun packagingLabel(raw: String): String {
        val (volume, kind) = packagingParts(raw) ?: return raw.trim()
        val base = when (volume) {
            "навал" -> return "навал"
            "1" -> "1 т."
            "0.5" -> "0.5 т."
            "50кг" -> "50 кг"
            "25кг" -> "25 кг"
            else -> volume + " т."
        }
        return if (kind.isEmpty()) base else "$base $kind."
    }

    /** Одинаковы ли две подписи тары (по ключу, без учёта оформления). */
    fun samePackaging(a: String, b: String): Boolean {
        val ka = packagingParts(a) ?: return a.equals(b, ignoreCase = true)
        val kb = packagingParts(b) ?: return a.equals(b, ignoreCase = true)
        return ka == kb
    }

    /** Цвет в скобках: «(красный цвет)», «(крашенный)». */
    fun colorLabel(raw: String): String {
        val lower = raw.trim().lowercase(RU)
        return if (lower in COLORS_WITH_WORD) "$lower цвет" else lower
    }

    private val COLORS_WITH_WORD = setOf("красный", "белый", "розовый")

    /**
     * Примечание записи для показа в приложении: тара приводится к единому списку,
     * остальные части остаются как были.
     */
    fun noteText(sectionKey: String?, title: String, note: String): String {
        if (sectionKey !in EXPORT_SECTIONS) return grades(note)
        if (note.isBlank()) return note
        return note.split(", ").joinToString(", ") { part ->
            val trimmed = part.trim()
            if (packagingParts(trimmed) != null) {
                packagingLabel(trimmed)
            } else {
                grades(trimmed)
            }
        }
    }

    private val EXPORT_SECTIONS = setOf("export", "local_rb", "packing_sites")

    // ---------------------------------------------------------------- строка карточки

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

    /** «1 штука», «3 штуки», «8 штук». */
    fun piecesLabel(units: Int): String {
        val tail10 = units % 10
        val tail100 = units % 100
        val word = when {
            tail10 == 1 && tail100 != 11 -> "штука"
            tail10 in 2..4 && tail100 !in 12..14 -> "штуки"
            else -> "штук"
        }
        return "$units $word"
    }

    /**
     * Две строки карточки отгрузки для PNG-отчёта: [жирная], [обычная].
     * «8:19:29 (14 тонн), из - ПВК» / «(красный цвет), тара - 1 т. траф. [автотранспорт]»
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
        val packaging = noteParts.firstOrNull { part ->
            ExportOptions.packaging.any { samePackaging(part, it) }
        } ?: noteParts.firstOrNull { part ->
            part != color && packagingParts(part) != null
        }

        // Жирная строка: марка (тонны), из - место отгрузки
        val head = buildString {
            append(grades(product ?: parts.firstOrNull().orEmpty()))
            quantity?.let { qty ->
                val label = tonnesLabel(qty)
                if (label.isNotEmpty()) append(" ($label)")
            }
            place?.let { append(", из - ${placeGenitive(it)}") }
        }.trim()

        // Обычная строка: (цвет), тара - …, [транспорт - N штук]
        val tail = buildString {
            color?.let { append("(${colorLabel(it)})") }
            packaging?.let { pack ->
                if (isNotEmpty()) append(", ")
                append("тара - ${packagingLabel(pack)}")
            }
            if (transport != null) {
                if (isNotEmpty()) append(' ')
                // Автотранспорт печатается без количества единиц — в любом написании
                val isAuto = transport.lowercase(RU).contains(AUTO) ||
                    transportPart.orEmpty().lowercase(RU).contains(AUTO)
                append("[${if (isAuto) AUTO else transport}")
                if (!isAuto && units > 0) {
                    append(" - ${piecesLabel(units)}")
                }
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
        val lower = part
            .replace(TRAILING_UNITS, "")
            .lowercase(RU)
            .replace(LEADING_COUNT, "")
            .trim()
        // «Автотранспорт», «автотранспорта», «1 автотранспорт (1 ед.)» → просто «автотранспорт»:
        // количество единиц у автотранспорта не печатается
        if (lower.contains(AUTO)) return AUTO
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
    private const val AUTO = "автотранспорт"

    /** «(1 ед.)», «(2 шт.)» в записях старых версий — количество единиц внутри названия. */
    private val TRAILING_UNITS = Regex("""\s*\(\s*\d+\s*(?:ед\.?|шт\.?)\s*\)""", RegexOption.IGNORE_CASE)

    private val LEADING_COUNT = Regex("""^\d+\s+""")
    private val TRANSPORT_HINTS = listOf("полувагон", "крыт", "хоппер", "автотранспорт", "танк")

    /** «1 автотранспорт», «3 полувагона СОБ» — количество единиц в начале фрагмента. */
    private val TRANSPORT_UNITS = Regex("""^(\d+)\s+\S+""")

    /** «(3 тонны)», «(62,35 тонны)». */
    private val QUANTITY_TONNES = Regex(
        """^\((\d+(?:[.,]\d+)?)\s*(?:тонн\S*|т)\)$""",
        RegexOption.IGNORE_CASE,
    )
}
