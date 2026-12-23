package my.journal.data

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject

/** Одна запись внутри раздела журнала. Автоматически удаляется через 12 часов. */
data class JournalRecord(
    val id: Long,
    val sectionKey: String,
    val title: String,
    val note: String = "",
    val createdAtMs: Long,
)

/**
 * Локальное хранилище записей по разделам с автоматической очисткой через 12 часов.
 */
class RecordsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _records = mutableStateListOf<JournalRecord>()
    val records: List<JournalRecord> get() = _records

    private var nextId: Long = prefs.getLong(KEY_NEXT_ID, 1L)

    init {
        load()
        pruneExpired()
    }

    fun recordsFor(sectionKey: String): List<JournalRecord> =
        _records.filter { it.sectionKey == sectionKey }

    fun add(sectionKey: String, title: String, note: String = ""): JournalRecord {
        pruneExpired()
        val record = JournalRecord(
            id = nextId++,
            sectionKey = sectionKey,
            title = title.trim(),
            note = note.trim(),
            createdAtMs = System.currentTimeMillis(),
        )
        _records.add(0, record)
        save()
        return record
    }

    /** Удаляет одну запись и возвращает её вместе с прежней позицией для возможности отмены. */
    fun delete(id: Long): Pair<Int, JournalRecord>? {
        val index = _records.indexOfFirst { it.id == id }
        if (index < 0) return null
        val removed = _records.removeAt(index)
        save()
        return index to removed
    }

    fun restore(index: Int, record: JournalRecord) {
        if (System.currentTimeMillis() - record.createdAtMs >= TTL_MS) return
        if (_records.any { it.id == record.id }) return
        _records.add(index.coerceIn(0, _records.size), record)
        save()
    }

    fun clearSection(sectionKey: String): Int {
        val before = _records.size
        _records.removeAll { it.sectionKey == sectionKey }
        val removed = before - _records.size
        if (removed > 0) save()
        return removed
    }

    /** Удаляет все записи старше 12 часов. */
    fun pruneExpired(nowMs: Long = System.currentTimeMillis()): Int {
        val before = _records.size
        _records.removeAll { nowMs - it.createdAtMs >= TTL_MS }
        val removed = before - _records.size
        if (removed > 0) save()
        return removed
    }

    private fun load() {
        _records.clear()
        val raw = prefs.getString(KEY_RECORDS, null) ?: return
        runCatching {
            val array = JSONArray(raw)
            var maxId = nextId - 1L
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.optLong("id", 0L)
                val sectionKey = obj.optString("sectionKey", "")
                val title = obj.optString("title", "")
                val note = obj.optString("note", "")
                val createdAtMs = obj.optLong("createdAtMs", 0L)
                if (id > 0L && sectionKey.isNotBlank() && title.isNotBlank() && createdAtMs > 0L) {
                    _records.add(
                        JournalRecord(
                            id = id,
                            sectionKey = sectionKey,
                            title = title,
                            note = note,
                            createdAtMs = createdAtMs,
                        ),
                    )
                    if (id > maxId) maxId = id
                }
            }
            if (maxId >= nextId) nextId = maxId + 1L
        }
    }

    private fun save() {
        val array = JSONArray()
        _records.forEach { rec ->
            array.put(
                JSONObject()
                    .put("id", rec.id)
                    .put("sectionKey", rec.sectionKey)
                    .put("title", rec.title)
                    .put("note", rec.note)
                    .put("createdAtMs", rec.createdAtMs),
            )
        }
        prefs.edit()
            .putString(KEY_RECORDS, array.toString())
            .putLong(KEY_NEXT_ID, nextId)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "journal_records"
        private const val KEY_RECORDS = "records_json"
        private const val KEY_NEXT_ID = "next_id"
        const val TTL_MS: Long = 12L * 60L * 60L * 1000L // 12 часов
    }
}
