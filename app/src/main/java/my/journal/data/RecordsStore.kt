package my.journal.data

import android.content.Context
import my.journal.model.ShiftInfo
import my.journal.model.ShiftSchedule
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject

/** Одна запись внутри раздела журнала. Активные записи автоматически переносятся в архив через 12 часов. */
data class JournalRecord(
    val id: Long,
    val sectionKey: String,
    val title: String,
    val note: String = "",
    val createdAtMs: Long,
    val shiftLabel: String = "",
    val payloadJson: String = "",
)

/**
 * Локальное хранилище активных записей (TTL 12 часов) и архива журналов.
 * При очистке раздела или истечении 12 часов записи автоматически сохраняются в «АРХИВ ЖУРНАЛОВ».
 */
class RecordsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _records = mutableStateListOf<JournalRecord>()
    val records: List<JournalRecord> get() = _records

    private val _archive = mutableStateListOf<JournalRecord>()
    val archive: List<JournalRecord> get() = _archive

    private var nextId: Long = prefs.getLong(KEY_NEXT_ID, 1L)

    init {
        load()
        pruneExpired()
    }

    fun recordsFor(sectionKey: String): List<JournalRecord> =
        _records.filter { it.sectionKey == sectionKey }

    fun add(sectionKey: String, title: String, note: String = ""): JournalRecord {
        pruneExpired()
        val now = System.currentTimeMillis()
        val shift = ShiftSchedule.shiftForTimestamp(now)
        val record = JournalRecord(
            id = nextId++,
            sectionKey = sectionKey,
            title = title.trim(),
            note = note.trim(),
            createdAtMs = now,
            shiftLabel = "${shift.shiftTitle} (${if (shift.isDayShift) "день" else "ночь"})",
        )
        _records.add(0, record)
        save()
        return record
    }

    /** Обновляет существующую запись на месте, сохраняя её позицию и время создания. */
    fun update(id: Long, title: String, note: String = ""): Boolean {
        val index = _records.indexOfFirst { it.id == id }
        if (index < 0) return false
        val current = _records[index]
        _records[index] = current.copy(
            title = title.trim(),
            note = note.trim(),
        )
        save()
        return true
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

    /** Переносит все записи указанного раздела в архив и очищает активный список. */
    fun clearSection(sectionKey: String): Int {
        val toArchive = _records.filter { it.sectionKey == sectionKey }
        if (toArchive.isEmpty()) return 0
        _records.removeAll { it.sectionKey == sectionKey }
        prependToArchive(toArchive)
        save()
        return toArchive.size
    }

    /** Переносит все записи старше 12 часов в архив. */
    fun pruneExpired(nowMs: Long = System.currentTimeMillis()): Int {
        val expired = _records.filter { nowMs - it.createdAtMs >= TTL_MS }
        if (expired.isEmpty()) return 0
        _records.removeAll { nowMs - it.createdAtMs >= TTL_MS }
        prependToArchive(expired)
        save()
        return expired.size
    }

    private fun shiftStartDayKey(timestampMs: Long, isDayShift: Boolean): String {
        val zone = java.time.ZoneId.systemDefault()
        val dt = java.time.Instant.ofEpochMilli(timestampMs).atZone(zone)
        // Ночная смена (19:30–07:30) до полудня относится к дате своего начала (предыдущий день)
        val day = if (!isDayShift && dt.hour < 12) dt.toLocalDate().minusDays(1) else dt.toLocalDate()
        return String.format(java.util.Locale.US, "%02d.%02d.%04d", day.dayOfMonth, day.monthValue, day.year)
    }

    /**
     * Сохраняет текущее состояние журнала в архив (не удаляя активные записи).
     * При повторном нажатии в течение той же смены (включая ночную через полночь)
     * существующая запись текущей смены ЗАМЕНЯЕТСЯ без создания дубликата.
     */
    fun archiveCurrentShift(shiftInfo: ShiftInfo): Pair<Int, Boolean> {
        pruneExpired()
        if (_records.isEmpty()) return 0 to false
        val snapshotItems = _records.toList()
        val shiftTag = "${shiftInfo.shiftTitle} (${if (shiftInfo.isDayShift) "день" else "ночь"})"
        val now = System.currentTimeMillis()
        val shiftDayKey = shiftStartDayKey(now, shiftInfo.isDayShift)
        val dateFormat = java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale("ru", "BY"))
        val dateShort = dateFormat.format(java.util.Date(now))
        val body = buildString {
            val grouped = snapshotItems.groupBy { it.sectionKey }
            val sectionNames = mapOf(
                "export" to "ОТГРУЗКА НА ЭКСПОРТ",
                "local_rb" to "ОТГРУЗКА ПО РБ",
                "packing_sites" to "ФАСОВКА НА ПЛОЩАДКИ",
                "potash_warehouse" to "СКЛАД ХЛОРИСТОГО КАЛИЯ",
                "other_transfers" to "ПРОЧИЕ ПЕРЕМЕЩЕНИЯ",
            )
            grouped.entries.forEachIndexed { idx, (key, list) ->
                if (idx > 0) append("\n\n")
                append(sectionNames[key] ?: key.uppercase(java.util.Locale("ru", "RU")))
                append(" (${list.size}):")
                list.forEach { rec ->
                    append("\n• ${rec.title}")
                    if (rec.note.isNotBlank()) append("\n  ${rec.note}")
                }
            }
        }
        val replaced = _archive.removeAll { existing ->
            existing.sectionKey == SHIFT_SNAPSHOT_KEY &&
                existing.shiftLabel == shiftTag &&
                shiftStartDayKey(existing.createdAtMs, shiftInfo.isDayShift) == shiftDayKey
        }
        val snapshot = JournalRecord(
            id = nextId++,
            sectionKey = SHIFT_SNAPSHOT_KEY,
            title = "$dateShort · $shiftTag · записей: ${snapshotItems.size}",
            note = body,
            createdAtMs = now,
            shiftLabel = shiftTag,
            payloadJson = serializeList(snapshotItems),
        )
        _archive.add(0, snapshot)
        if (_archive.size > MAX_ARCHIVE_ITEMS) {
            _archive.subList(MAX_ARCHIVE_ITEMS, _archive.size).clear()
        }
        save()
        return snapshotItems.size to replaced
    }

    fun deleteArchive(id: Long): Pair<Int, JournalRecord>? {
        val index = _archive.indexOfFirst { it.id == id }
        if (index < 0) return null
        val removed = _archive.removeAt(index)
        save()
        return index to removed
    }

    fun restoreArchive(index: Int, record: JournalRecord) {
        if (_archive.any { it.id == record.id }) return
        _archive.add(index.coerceIn(0, _archive.size), record)
        save()
    }

    fun clearArchive(): Int {
        val count = _archive.size
        if (count > 0) {
            _archive.clear()
            save()
        }
        return count
    }

    private fun prependToArchive(items: List<JournalRecord>) {
        val existingIds = _archive.mapTo(HashSet()) { it.id }
        val fresh = items.filter { it.id !in existingIds }.sortedByDescending { it.createdAtMs }
        if (fresh.isNotEmpty()) {
            _archive.addAll(0, fresh)
            if (_archive.size > MAX_ARCHIVE_ITEMS) {
                _archive.subList(MAX_ARCHIVE_ITEMS, _archive.size).clear()
            }
        }
    }

    private fun load() {
        _records.clear()
        _archive.clear()
        var maxId = nextId - 1L
        val rRes = loadListInto(prefs.getString(KEY_RECORDS, null), _records, maxId)
        maxId = rRes.first
        val aRes = loadListInto(prefs.getString(KEY_ARCHIVE, null), _archive, maxId)
        maxId = aRes.first
        if (maxId >= nextId) nextId = maxId + 1L
        if (rRes.second || aRes.second) save()
    }

    private fun migratePotashCalcNote(title: String, note: String): String {
        val isCalc = title.startsWith("РАСЧЁТ") || title.startsWith("ЗАМЕС ")
        if (!isCalc) return note
        val ru = java.util.Locale("ru", "RU")
        val legacyMatch = LEGACY_CALC_NOTE_REGEX.matchEntire(note.trim())
        if (legacyMatch != null) {
            val (op, inc, out, cl) = legacyMatch.destructured
            return "ПЕРВИЧНЫЙ ОСТАТОК: $op Т, ПРИХОД: $inc Т, РАСХОД: $out Т, КОНЕЧНЫЙ ОСТАТОК: $cl Т"
        }
        return if (note.startsWith("первичный остаток:", ignoreCase = true)) {
            note.uppercase(ru)
        } else {
            note
        }
    }

    private fun loadListInto(
        raw: String?,
        target: MutableList<JournalRecord>,
        initialMaxId: Long,
    ): Pair<Long, Boolean> {
        if (raw.isNullOrBlank()) return initialMaxId to false
        var maxId = initialMaxId
        var migrated = false
        runCatching {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.optLong("id", 0L)
                val sectionKey = obj.optString("sectionKey", "")
                val title = obj.optString("title", "")
                val rawNote = obj.optString("note", "")
                val note = migratePotashCalcNote(title, rawNote)
                if (note != rawNote) migrated = true
                val createdAtMs = obj.optLong("createdAtMs", 0L)
                val shiftLabel = obj.optString("shiftLabel", "")
                val payloadJson = obj.optString("payloadJson", "")
                if (id > 0L && sectionKey.isNotBlank() && title.isNotBlank() && createdAtMs > 0L) {
                    target.add(
                        JournalRecord(
                            id = id,
                            sectionKey = sectionKey,
                            title = title,
                            note = note,
                            createdAtMs = createdAtMs,
                            shiftLabel = shiftLabel,
                            payloadJson = payloadJson,
                        ),
                    )
                    if (id > maxId) maxId = id
                }
            }
        }
        return maxId to migrated
    }

    private fun save() {
        prefs.edit()
            .putString(KEY_RECORDS, serializeList(_records))
            .putString(KEY_ARCHIVE, serializeList(_archive))
            .putLong(KEY_NEXT_ID, nextId)
            .apply()
    }

    private fun serializeList(list: List<JournalRecord>): String {
        val array = JSONArray()
        list.forEach { rec ->
            array.put(
                JSONObject()
                    .put("id", rec.id)
                    .put("sectionKey", rec.sectionKey)
                    .put("title", rec.title)
                    .put("note", rec.note)
                    .put("createdAtMs", rec.createdAtMs)
                    .put("shiftLabel", rec.shiftLabel)
                    .put("payloadJson", rec.payloadJson),
            )
        }
        return array.toString()
    }

    companion object {
        private const val PREFS_NAME = "journal_records"
        private const val KEY_RECORDS = "records_json"
        private const val KEY_ARCHIVE = "archive_json"
        private const val KEY_NEXT_ID = "next_id"
        const val SHIFT_SNAPSHOT_KEY = "shift_snapshot"
        private const val MAX_ARCHIVE_ITEMS = 500
        private val LEGACY_CALC_NOTE_REGEX = Regex(
            "^НАЧ:\\s*([^·]+)\\s*Т\\s*·\\s*ПРИХ:\\s*([^·]+)\\s*Т\\s*·\\s*РАСХ:\\s*([^·]+)\\s*Т\\s*·\\s*КОН:\\s*(.+?)\\s*Т$",
            RegexOption.IGNORE_CASE,
        )
        const val TTL_MS: Long = 12L * 60L * 60L * 1000L // 12 часов
    }
}
