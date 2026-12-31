package my.journal.data

import android.content.Context
import org.json.JSONObject

/**
 * Черновики незаконченных карточек.
 *
 * Если приложение свернули, систему «прибила» вкладку или просто не хватило времени
 * дописать отгрузку, введённые значения не пропадают: они лежат в SharedPreferences
 * и подставляются при следующем открытии того же окна. После сохранения записи
 * (или явной отмены) черновик стирается.
 */
object DraftStore {

    private const val PREFS = "journal_drafts"
    private const val PREFIX = "draft_"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Сохраняет набор полей карточки. Пустые значения не пишутся. */
    fun save(context: Context, key: String, fields: Map<String, String>) {
        val meaningful = fields.filterValues { it.isNotBlank() }
        val editor = prefs(context).edit()
        if (meaningful.isEmpty()) {
            editor.remove(PREFIX + key)
        } else {
            val json = JSONObject()
            meaningful.forEach { (name, value) -> json.put(name, value) }
            editor.putString(PREFIX + key, json.toString())
        }
        editor.apply()
    }

    /** Читает черновик; пустая карта, если его нет или он повреждён. */
    fun load(context: Context, key: String): Map<String, String> {
        val raw = prefs(context).getString(PREFIX + key, null) ?: return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            buildMap {
                json.keys().forEach { name -> put(name, json.optString(name)) }
            }
        }.getOrDefault(emptyMap())
    }

    /** Стирает черновик — после сохранения записи или отказа от ввода. */
    fun clear(context: Context, key: String) {
        prefs(context).edit().remove(PREFIX + key).apply()
    }

    /** Есть ли что восстанавливать. */
    fun has(context: Context, key: String): Boolean = load(context, key).isNotEmpty()
}
