package my.journal.analytics

import my.journal.data.JournalRecord
import my.journal.model.ExportPayload
import my.journal.model.Numbers
import my.journal.model.PotashFill
import my.journal.model.PotashOptions
import my.journal.ui.components.computePotashSummary
import my.journal.ui.components.isPotashCalcCard
import my.journal.ui.components.parseExportRecord
import my.journal.ui.components.parsePotashRecord

/** Важность найденной проблемы. */
enum class AuditSeverity { ERROR, WARNING, INFO }

/** Одна проблема журнала: что не так, где и в какой записи. */
data class AuditIssue(
    val severity: AuditSeverity,
    val title: String,
    val detail: String,
    val sectionKey: String,
    val recordId: Long? = null,
)

/**
 * Проверка журнала и архива «по правилам учёта».
 *
 * Ловит то, что иначе находят глазами через неделю:
 *  - переполнение чаши склада калия и отрицательные остатки;
 *  - дубли записей (одна и та же карточка дважды в одной смене);
 *  - отгрузку по РБ без прикреплённого документа;
 *  - количество 0 или нечисловое значение;
 *  - записи с датой из будущего;
 *  - пустые смены в архиве.
 */
object JournalAudit {

    private const val SECTION_RB = "local_rb"
    private const val SECTION_POTASH = "potash_warehouse"

    fun check(
        journal: List<JournalRecord>,
        archive: List<JournalRecord> = emptyList(),
        nowMs: Long = System.currentTimeMillis(),
    ): List<AuditIssue> {
        val issues = mutableListOf<AuditIssue>()

        issues += potashBalanceIssues(journal)
        issues += duplicateIssues(journal, "журнал")
        issues += documentIssues(journal.filter { it.sectionKey == SECTION_RB })
        issues += quantityIssues(journal)
        issues += futureDateIssues(journal, nowMs)
        issues += archiveShiftIssues(archive)

        // Сначала ошибки, потом предупреждения, потом информационные
        return issues.sortedBy { it.severity.ordinal }
    }

    /** Переполнение чаши и отрицательный остаток по наименованиям. */
    private fun potashBalanceIssues(journal: List<JournalRecord>): List<AuditIssue> {
        val potash = journal.filter { it.sectionKey == SECTION_POTASH }
        if (potash.isEmpty()) return emptyList()
        val summary = computePotashSummary(potash)
        val issues = mutableListOf<AuditIssue>()

        summary.rows.forEach { row ->
            if (row.closing < 0.0) {
                issues += AuditIssue(
                    severity = AuditSeverity.ERROR,
                    title = "Отрицательный остаток: ${row.name}",
                    detail = "конечный остаток ${Numbers.tonnes(row.closing)} — расход больше прихода",
                    sectionKey = SECTION_POTASH,
                )
            }
        }

        val total = summary.total.closing
        val percent = PotashFill.percentFor(total)
        if (percent > 100.0) {
            issues += AuditIssue(
                severity = AuditSeverity.ERROR,
                title = "Переполнение чаши склада",
                detail = "заполняемость ${PotashFill.percentLabel(total)} " +
                    "(${Numbers.tonnes(total)}) — больше объёма склада",
                sectionKey = SECTION_POTASH,
            )
        }
        if (total < 0.0) {
            issues += AuditIssue(
                severity = AuditSeverity.ERROR,
                title = "Отрицательный итог склада",
                detail = "по всем наименованиям ${Numbers.tonnes(total)}",
                sectionKey = SECTION_POTASH,
            )
        }
        return issues
    }

    /** Одинаковые карточки в одном разделе — почти всегда двойной ввод. */
    private fun duplicateIssues(records: List<JournalRecord>, where: String): List<AuditIssue> =
        records.groupBy { "${it.sectionKey}|${it.title.trim()}|${it.note.trim()}" }
            .filter { (key, list) -> key.isNotBlank() && list.size > 1 }
            .map { (_, list) ->
                val first = list.first()
                AuditIssue(
                    severity = AuditSeverity.WARNING,
                    title = "Дубль записи",
                    detail = "«${first.title}» встречается ${list.size} раза в $where",
                    sectionKey = first.sectionKey,
                    recordId = list.getOrNull(1)?.id,
                )
            }

    /** Отгрузка по РБ без документа. */
    private fun documentIssues(records: List<JournalRecord>): List<AuditIssue> =
        records.filter { ExportPayload.document(it.payloadJson) == null }
            .map { rec ->
                AuditIssue(
                    severity = AuditSeverity.WARNING,
                    title = "Нет документа",
                    detail = "«${rec.title}» — по отгрузке РБ документ не прикреплён",
                    sectionKey = rec.sectionKey,
                    recordId = rec.id,
                )
            }

    /**
     * Нулевое или нечисловое количество.
     *
     * Карточка «РАСЧЁТ СКЛАДА» / «ЗАМЕС» количества движения не содержит по своей природе —
     * в ней итоговые тонны (первичный остаток, приход, расход, конечный остаток), которые уже
     * проверяются в [potashBalanceIssues]. Поэтому такие карточки здесь пропускаем: иначе
     * приложение ругалось «количество пусто» на полностью заполненный склад.
     */
    private fun quantityIssues(records: List<JournalRecord>): List<AuditIssue> {
        val issues = mutableListOf<AuditIssue>()
        records.forEach { rec ->
            if (rec.sectionKey == SECTION_POTASH && isPotashCalcCard(rec)) return@forEach
            val raw = when (rec.sectionKey) {
                SECTION_POTASH -> parsePotashRecord(rec.title, rec.note).quantity
                "export", SECTION_RB -> parseExportRecord(rec.title, rec.note).quantity
                else -> return@forEach
            }
            val value = raw.replace(',', '.').toDoubleOrNull()
            if (value == null || value <= 0.0) {
                issues += AuditIssue(
                    severity = AuditSeverity.WARNING,
                    title = "Количество не заполнено",
                    detail = "«${rec.title}» — количество «${raw.ifBlank { "пусто" }}»",
                    sectionKey = rec.sectionKey,
                    recordId = rec.id,
                )
            }
        }
        return issues
    }

    /** Дата в будущем — обычно сбитые часы или опечатка. */
    private fun futureDateIssues(records: List<JournalRecord>, nowMs: Long): List<AuditIssue> =
        records.filter { it.createdAtMs > nowMs + 3_600_000L }
            .map { rec ->
                AuditIssue(
                    severity = AuditSeverity.WARNING,
                    title = "Дата из будущего",
                    detail = "«${rec.title}» — запись создана позже текущего времени",
                    sectionKey = rec.sectionKey,
                    recordId = rec.id,
                )
            }

    /** Смена в архиве без единой записи. */
    private fun archiveShiftIssues(archive: List<JournalRecord>): List<AuditIssue> =
        archive.filter { it.shiftLabel.isNotBlank() && it.title.isBlank() }
            .map { rec ->
                AuditIssue(
                    severity = AuditSeverity.INFO,
                    title = "Пустая смена в архиве",
                    detail = "${rec.shiftLabel} — записей за смену нет",
                    sectionKey = rec.sectionKey,
                    recordId = rec.id,
                )
            }

    /** Человеческая подпись важности. */
    fun severityLabel(severity: AuditSeverity): String = when (severity) {
        AuditSeverity.ERROR -> "ОШИБКА"
        AuditSeverity.WARNING -> "ВНИМАНИЕ"
        AuditSeverity.INFO -> "ЗАМЕТКА"
    }

    /** Количество проблем важности не ниже указанной. */
    fun count(issues: List<AuditIssue>, severity: AuditSeverity): Int =
        issues.count { it.severity == severity }

    /** Наименование раздела по его ключу — для подписи в списке проблем. */
    fun sectionTitle(key: String): String = when (key) {
        "export" -> "Отгрузка на экспорт"
        SECTION_RB -> "Отгрузка по РБ"
        "packing_sites" -> "Фасовка на площадки"
        SECTION_POTASH -> "Склад хлористого калия"
        "other_transfers" -> "Прочие перемещения"
        "tare" -> "Тара"
        else -> "Журнал"
    }

    /** Значения «приход/расход» для карточки склада — для подсказки в блоке проблем. */
    fun potashHint(journal: List<JournalRecord>): String? {
        val potash = journal.filter { it.sectionKey == SECTION_POTASH }
        if (potash.isEmpty()) return null
        val summary = computePotashSummary(potash)
        val total = summary.total.closing
        val names = summary.rows.count { it.name != PotashOptions.MIX }
        return "${names} наименований · в чаше ${Numbers.tonnes(total)} · ${PotashFill.percentLabel(total)}"
    }
}
