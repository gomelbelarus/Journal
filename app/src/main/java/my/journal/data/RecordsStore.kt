package my.journal.data

import android.content.Context
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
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

    /**
     * Ручной порядок карточек раздела: список id, который пользователь выставил
     * перетаскиванием. Хранится по разделам, чтобы порядок в «Прочих перемещениях»
     * не влиял на остальные экраны.
     */
    fun savedOrder(sectionKey: String): List<Long> =
        prefs.getString(KEY_ORDER_PREFIX + sectionKey, null)
            ?.split(',')
            ?.mapNotNull { it.trim().toLongOrNull() }
            ?: emptyList()

    fun saveOrder(sectionKey: String, ids: List<Long>) {
        prefs.edit().putString(KEY_ORDER_PREFIX + sectionKey, ids.joinToString(",")).apply()
    }

    /** Раскладывает записи по сохранённому порядку; новые и чужие id уходят в конец. */
    fun applySavedOrder(sectionKey: String, records: List<JournalRecord>): List<JournalRecord> {
        val saved = savedOrder(sectionKey)
        if (saved.isEmpty()) return records
        val rank = saved.withIndex().associate { it.value to it.index }
        return records.sortedBy { rank[it.id] ?: (saved.size + records.indexOf(it)) }
    }

    fun add(
        sectionKey: String,
        title: String,
        note: String = "",
        payloadJson: String = "",
    ): JournalRecord {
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
            payloadJson = payloadJson,
        )
        _records.add(0, record)
        save()
        return record
    }

    /** Обновляет существующую запись на месте, сохраняя её позицию и время создания. */
    fun update(
        id: Long,
        title: String,
        note: String = "",
        payloadJson: String = "",
    ): Boolean {
        val index = _records.indexOfFirst { it.id == id }
        if (index < 0) return false
        val current = _records[index]
        _records[index] = current.copy(
            title = title.trim(),
            note = note.trim(),
            payloadJson = payloadJson,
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

    /** Очищает все активные записи указанного раздела (отдельные строки в архив журналов не попадают). */
    fun clearSection(sectionKey: String): Int {
        val removed = _records.count { it.sectionKey == sectionKey }
        if (removed == 0) return 0
        _records.removeAll { it.sectionKey == sectionKey }
        save()
        return removed
    }

    /** Удаляет активные записи старше 12 часов, сохраняя их в архиве строго целыми журналами смен. */
    fun pruneExpired(nowMs: Long = System.currentTimeMillis()): Int {
        val expired = _records.filter { nowMs - it.createdAtMs >= TTL_MS }
        if (expired.isEmpty()) return 0
        _records.removeAll { nowMs - it.createdAtMs >= TTL_MS }
        // Группируем истёкшие записи по сменам, чтобы в архив попадали только журналы (без отдельных строк)
        val byShift = expired.groupBy { rec ->
            val info = ShiftSchedule.shiftForTimestamp(rec.createdAtMs)
            val tag = "${info.shiftTitle} (${if (info.isDayShift) "день" else "ночь"})"
            Triple(shiftStartDayKey(rec.createdAtMs, info.isDayShift), tag, info.isDayShift)
        }
        for ((key, items) in byShift) {
            val (dayKey, shiftTag, isDay) = key
            val journalItems = filterForJournal(items)
            if (journalItems.isEmpty()) continue
            val ts = items.maxOf { it.createdAtMs }
            val existingIdx = _archive.indexOfFirst { ex ->
                ex.sectionKey == SHIFT_SNAPSHOT_KEY &&
                    ex.shiftLabel == shiftTag &&
                    shiftStartDayKey(ex.createdAtMs, isDay) == dayKey
            }
            // Если журнал этой смены уже сохранён вручную — не перезаписываем его неполным остатком
            if (existingIdx < 0) {
                upsertJournalSnapshot(journalItems, shiftTag, dayKey, isDay, ts)
            }
        }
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

    private fun isPotashCalcTitle(title: String): Boolean {
        val t = title.trim()
        return t.startsWith("РАСЧЁТ") || t.startsWith("ЗАМЕС ")
    }

    /** В журнал попадают все разделы, а по складу хлористого калия — только запись расчёта / замеса. */
    private fun filterForJournal(items: List<JournalRecord>): List<JournalRecord> =
        items.filter { rec ->
            rec.sectionKey != "potash_warehouse" || isPotashCalcTitle(rec.title)
        }

    private fun upsertJournalSnapshot(
        snapshotItems: List<JournalRecord>,
        shiftTag: String,
        shiftDayKey: String,
        isDayShift: Boolean,
        timestampMs: Long,
    ): Boolean {
        val dateShort = ShiftSchedule.formatShiftDateRange(timestampMs, isDayShift)
        val body = buildString {
            val grouped = snapshotItems.groupBy { it.sectionKey }
            val sectionNames = mapOf(
                "export" to "ОТГРУЗКА НА ЭКСПОРТ",
                "local_rb" to "ОТГРУЗКА ПО РБ",
                "packing_sites" to "ФАСОВКА НА ПЛОЩАДКИ",
                "potash_warehouse" to "СКЛАД ХЛОРИСТОГО КАЛИЯ",
                "other_transfers" to "ПРОЧИЕ ПЕРЕМЕЩЕНИЯ",
                "tare" to "ТАРА",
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
                shiftStartDayKey(existing.createdAtMs, isDayShift) == shiftDayKey
        }
        val snapshot = JournalRecord(
            id = nextId++,
            sectionKey = SHIFT_SNAPSHOT_KEY,
            title = "$dateShort · $shiftTag · записей: ${snapshotItems.size}",
            note = body,
            createdAtMs = timestampMs,
            shiftLabel = shiftTag,
            payloadJson = serializeList(snapshotItems),
        )
        _archive.add(0, snapshot)
        if (_archive.size > MAX_ARCHIVE_ITEMS) {
            _archive.subList(MAX_ARCHIVE_ITEMS, _archive.size).clear()
        }
        return replaced
    }

    /**
     * Сохраняет текущее состояние журнала в архив (не удаляя активные записи).
     * При повторном нажатии в течение той же смены (включая ночную через полночь)
     * существующая запись текущей смены ЗАМЕНЯЕТСЯ без создания дубликата.
     */
    fun archiveCurrentShift(shiftInfo: ShiftInfo): Pair<Int, Boolean> {
        pruneExpired()
        val snapshotItems = filterForJournal(_records)
        if (snapshotItems.isEmpty()) return 0 to false
        val shiftTag = "${shiftInfo.shiftTitle} (${if (shiftInfo.isDayShift) "день" else "ночь"})"
        val now = System.currentTimeMillis()
        val shiftDayKey = shiftStartDayKey(now, shiftInfo.isDayShift)
        val replaced = upsertJournalSnapshot(
            snapshotItems = snapshotItems,
            shiftTag = shiftTag,
            shiftDayKey = shiftDayKey,
            isDayShift = shiftInfo.isDayShift,
            timestampMs = now,
        )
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

    /** Экспортирует полную резервную копию (архив журналов + активные записи текущей смены) в JSON. */
    fun exportBackupJson(): String {
        val root = JSONObject()
            .put("app", "my.journal")
            .put("formatVersion", 1)
            .put("exportedAtMs", System.currentTimeMillis())
            .put("records", JSONArray(serializeList(_records)))
            .put("archive", JSONArray(serializeList(_archive)))
        return root.toString(2)
    }

    /** Имена фото документов, на которые ссылаются активные записи и архив. */
    private fun referencedDocumentNames(): List<String> {
        val payloadText = buildString {
            _records.forEach { append(it.payloadJson) }
            _archive.forEach { append(it.payloadJson) }
        }
        return DocumentStore.namesInPayload(payloadText)
    }

    /**
     * Собирает резервную копию в ZIP: `journal-backup.json` + папка `documents`
     * с фотографиями документов. Файл кладётся в кэш и оттуда отдаётся пользователю.
     */
    fun exportBackupZip(context: Context, stamp: String): File? = runCatching {
        val dir = File(context.cacheDir, "backups").apply { mkdirs() }
        val file = File(dir, "journal-backup-$stamp.zip")
        ZipOutputStream(BufferedOutputStream(FileOutputStream(file))).use { zip ->
            zip.putNextEntry(ZipEntry(BACKUP_JSON_ENTRY))
            zip.write(exportBackupJson().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            for (name in referencedDocumentNames()) {
                val source = DocumentStore.fileFor(context, name)
                if (!source.isFile) continue
                zip.putNextEntry(ZipEntry("documents/$name"))
                source.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        file
    }.getOrNull()

    /**
     * Восстанавливает журналы из ZIP-копии (JSON-копии старых версий тоже принимаются):
     * данные читаются из `journal-backup.json`, документы распаковываются в приватную папку.
     */
    fun importBackup(context: Context, bytes: ByteArray): Pair<Int, Int>? {
        val isZip = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (!isZip) {
            return importBackupJson(bytes.toString(Charsets.UTF_8))
        }
        return runCatching {
            var payload: String? = null
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val entryName = entry.name
                    when {
                        entryName.endsWith(BACKUP_JSON_ENTRY) ->
                            payload = zip.readBytes().toString(Charsets.UTF_8)
                        entryName.startsWith("documents/") && !entry.isDirectory -> {
                            val name = entryName.substringAfter("documents/")
                            if (name.isNotBlank()) DocumentStore.writeFrom(context, name, zip)
                        }
                    }
                    zip.closeEntry()
                }
            }
            val json = payload ?: return null
            importBackupJson(json) ?: return null
        }.getOrNull()
    }

    /**
     * Восстанавливает журналы и активные записи из JSON-файла резервной копии.
     * Возвращает пару (число журналов в архиве, число активных записей) или null при ошибке формата.
     */
    fun importBackupJson(raw: String): Pair<Int, Int>? {
        return runCatching {
            val root = JSONObject(raw)
            val appTag = root.optString("app", "")
            val hasArchive = root.has("archive")
            val hasRecords = root.has("records")
            if (appTag != "my.journal" && !hasArchive && !hasRecords) return null

            val restoredRecords = mutableListOf<JournalRecord>()
            val restoredArchive = mutableListOf<JournalRecord>()
            var maxId = 0L

            if (hasRecords) {
                val rArr = root.getJSONArray("records").toString()
                maxId = loadListInto(rArr, restoredRecords, maxId).first
            }
            if (hasArchive) {
                val aArr = root.getJSONArray("archive").toString()
                maxId = loadListInto(aArr, restoredArchive, maxId).first
            }

            // В архиве хранятся строго журналы смен; по калию оставляем только расчёт/замес
            restoredArchive.removeAll { it.sectionKey != SHIFT_SNAPSHOT_KEY }
            for (idx in restoredArchive.indices) {
                val snap = restoredArchive[idx]
                if (snap.payloadJson.isBlank()) continue
                val isDay = when {
                    snap.shiftLabel.contains("день", ignoreCase = true) -> true
                    snap.shiftLabel.contains("ночь", ignoreCase = true) -> false
                    else -> ShiftSchedule.shiftForTimestamp(snap.createdAtMs).isDayShift
                }
                val dateShort = ShiftSchedule.formatShiftDateRange(snap.createdAtMs, isDay)
                val decoded = mutableListOf<JournalRecord>()
                loadListInto(snap.payloadJson, decoded, 0L)
                val filtered = filterForJournal(decoded)
                val newTitle = "$dateShort · ${snap.shiftLabel} · записей: ${filtered.size}"
                if (filtered.size != decoded.size || snap.title != newTitle) {
                    restoredArchive[idx] = snap.copy(
                        title = newTitle,
                        payloadJson = serializeList(filtered),
                    )
                }
            }

            // Заменяем состояние и пересчитываем nextId без коллизий
            _records.clear()
            _records.addAll(restoredRecords)
            _archive.clear()
            _archive.addAll(restoredArchive.take(MAX_ARCHIVE_ITEMS))
            if (maxId >= nextId) nextId = maxId + 1L
            save()
            _archive.size to _records.size
        }.getOrNull()
    }

    private fun load() {
        _records.clear()
        _archive.clear()
        var maxId = nextId - 1L
        val rRes = loadListInto(prefs.getString(KEY_RECORDS, null), _records, maxId)
        maxId = rRes.first
        val aRes = loadListInto(prefs.getString(KEY_ARCHIVE, null), _archive, maxId)
        maxId = aRes.first
        // В архиве журналов хранятся строго журналы смен — удаляем старые отдельные строки (калий и др.)
        var sanitizedSnapshots = _archive.removeAll { it.sectionKey != SHIFT_SNAPSHOT_KEY }
        for (idx in _archive.indices) {
            val snap = _archive[idx]
            val isDay = when {
                snap.shiftLabel.contains("день", ignoreCase = true) -> true
                snap.shiftLabel.contains("ночь", ignoreCase = true) -> false
                else -> ShiftSchedule.shiftForTimestamp(snap.createdAtMs).isDayShift
            }
            val dateShort = ShiftSchedule.formatShiftDateRange(snap.createdAtMs, isDay)
            if (snap.payloadJson.isNotBlank()) {
                val decoded = mutableListOf<JournalRecord>()
                loadListInto(snap.payloadJson, decoded, 0L)
                val filtered = filterForJournal(decoded)
                val newTitle = "$dateShort · ${snap.shiftLabel} · записей: ${filtered.size}"
                if (filtered.size != decoded.size || snap.title != newTitle) {
                    _archive[idx] = snap.copy(
                        title = newTitle,
                        payloadJson = serializeList(filtered),
                    )
                    sanitizedSnapshots = true
                }
            }
        }
        if (maxId >= nextId) nextId = maxId + 1L
        if (rRes.second || aRes.second || sanitizedSnapshots) save()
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
        private const val BACKUP_JSON_ENTRY = "journal-backup.json"
        private const val PREFS_NAME = "journal_records"
        private const val KEY_RECORDS = "records_json"
        private const val KEY_ARCHIVE = "archive_json"
        private const val KEY_NEXT_ID = "next_id"
        private const val KEY_ORDER_PREFIX = "order_"
        const val SHIFT_SNAPSHOT_KEY = "shift_snapshot"
        private const val MAX_ARCHIVE_ITEMS = 500
        private val LEGACY_CALC_NOTE_REGEX = Regex(
            "^НАЧ:\\s*([^·]+)\\s*Т\\s*·\\s*ПРИХ:\\s*([^·]+)\\s*Т\\s*·\\s*РАСХ:\\s*([^·]+)\\s*Т\\s*·\\s*КОН:\\s*(.+?)\\s*Т$",
            RegexOption.IGNORE_CASE,
        )
        const val TTL_MS: Long = 12L * 60L * 60L * 1000L // 12 часов
    }
}
