package my.journal.model

import my.journal.R
import org.json.JSONObject

/**
 * Направление отгрузки на экспорт.
 *
 *  - [short] — как направление называется в выпадающем меню («РФ», «Китай»);
 *  - [full]  — подпись под флагом в PNG-отчёте («Российская Федерация»);
 *  - [flagRes] — векторный флаг страны для PNG и карточки записи.
 */
data class ExportDirection(
    val short: String,
    val full: String,
    val flagRes: Int,
)

/**
 * Справочник направлений отгрузки на экспорт: РФ, Грузия, Мексика, Китай,
 * Литва, Латвия, Польша, Румыния.
 *
 * Выбранное направление хранится не в заголовке записи, а в её служебном
 * поле payloadJson (`{"direction":"РФ"}`), поэтому старые записи читаются как раньше.
 */
object ExportDirections {

    const val PAYLOAD_KEY = "direction"

    val all: List<ExportDirection> = listOf(
        ExportDirection("РФ", "Российская Федерация", R.drawable.flag_ru),
        ExportDirection("Грузия", "Грузия", R.drawable.flag_ge),
        ExportDirection("Мексика", "Мексика", R.drawable.flag_mx),
        ExportDirection("Китай", "Китай", R.drawable.flag_cn),
        ExportDirection("Литва", "Литва", R.drawable.flag_lt),
        ExportDirection("Латвия", "Латвия", R.drawable.flag_lv),
        ExportDirection("Польша", "Польша", R.drawable.flag_pl),
        ExportDirection("Румыния", "Румыния", R.drawable.flag_ro),
    )

    /** Короткие названия для выпадающего меню. */
    val shorts: List<String> = all.map { it.short }

    fun find(short: String?): ExportDirection? {
        val value = short?.trim().orEmpty()
        if (value.isEmpty()) return null
        return all.firstOrNull { it.short.equals(value, ignoreCase = true) }
    }

    /** Дополнительное поле записи с направлением (пустая строка — направление не задано). */
    fun payloadJson(short: String?): String {
        val value = find(short)?.short ?: return ""
        return runCatching { JSONObject().put(PAYLOAD_KEY, value).toString() }.getOrDefault("")
    }

    /** Достаёт направление из служебного поля записи. */
    fun fromPayload(payloadJson: String?): ExportDirection? {
        if (payloadJson.isNullOrBlank()) return null
        val short = runCatching {
            JSONObject(payloadJson).optString(PAYLOAD_KEY, "")
        }.getOrDefault("")
        return find(short)
    }
}
