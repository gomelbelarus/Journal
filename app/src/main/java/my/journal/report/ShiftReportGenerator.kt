package my.journal.report

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import my.journal.data.JournalRecord
import my.journal.data.RecordsStore
import my.journal.model.PotashDisplay
import my.journal.model.ShiftInfo
import my.journal.model.ShiftSchedule
import my.journal.ui.components.isPotashCalcCard
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Генератор портретного PNG-отчёта формата A4 (1240×1754 px, ~150 dpi)
 * с передачей через системное меню «Поделиться».
 *
 * Включает разделы:
 *  1. Отгрузка на экспорт
 *  2. Отгрузка по РБ
 *  3. Фасовка на площадки
 *  4. Склад хлористого калия (только карточка расчёта / замеса)
 *  5. Прочие перемещения
 */
object ShiftReportGenerator {

    private const val A4_WIDTH = 1240
    private const val A4_MIN_HEIGHT = 1754
    private const val MARGIN_X = 68f
    private const val HEADER_TOP = 64f
    private const val FOOTER_HEIGHT = 76f

    internal val REPORT_SECTIONS = listOf(
        "export" to "ОТГРУЗКА НА ЭКСПОРТ",
        "local_rb" to "ОТГРУЗКА ПО РБ",
        "packing_sites" to "ФАСОВКА НА ПЛОЩАДКИ",
        "potash_warehouse" to "СКЛАД ХЛОРИСТОГО КАЛИЯ",
        "other_transfers" to "ПРОЧИЕ ПЕРЕМЕЩЕНИЯ",
    )

    private val RU_LOCALE = Locale("ru", "BY")

    fun shareCurrentShift(context: Context, records: List<JournalRecord>, shiftInfo: ShiftInfo) {
        val dateShort = ShiftSchedule.formatShiftDateRange(System.currentTimeMillis(), shiftInfo.isDayShift)
        val periodShort = if (shiftInfo.isDayShift) "день · 07:30–19:30" else "ночь · 19:30–07:30"
        val file = renderA4Report(
            context = context,
            records = records,
            subtitleDateShift = "$dateShort · ${shiftInfo.shiftTitle} ($periodShort)",
            includeEmptySections = false,
        )
        sharePngFile(context, file, "Журнал · $dateShort · ${shiftInfo.shiftTitle}")
    }

    internal fun archiveDateShiftLabel(entry: JournalRecord): String {
        val info = ShiftSchedule.shiftForTimestamp(entry.createdAtMs)
        val isDay = when {
            entry.shiftLabel.contains("день", ignoreCase = true) -> true
            entry.shiftLabel.contains("ночь", ignoreCase = true) -> false
            else -> info.isDayShift
        }
        val datePart = ShiftSchedule.formatShiftDateRange(entry.createdAtMs, isDay)
        val timePart = SimpleDateFormat("HH:mm", RU_LOCALE).format(Date(entry.createdAtMs))
        val shiftText = entry.shiftLabel.ifBlank {
            "${info.shiftTitle} (${if (isDay) "день" else "ночь"})"
        }
        return "$datePart · $timePart · $shiftText"
    }

    /** Возвращает 5 упорядоченных разделов журнала (по калию — строго только расчёт/замес). */
    internal fun decodeArchiveSections(entry: JournalRecord): List<Pair<String, List<JournalRecord>>> {
        val rawRecords: List<JournalRecord> = when {
            entry.sectionKey == RecordsStore.SHIFT_SNAPSHOT_KEY && entry.payloadJson.isNotBlank() -> {
                decodePayload(entry.payloadJson)
            }
            entry.sectionKey == RecordsStore.SHIFT_SNAPSHOT_KEY -> {
                return listOf("АРХИВ СМЕНЫ" to listOf(entry))
            }
            else -> listOf(entry)
        }
        val grouped = rawRecords.groupBy { it.sectionKey }
        return REPORT_SECTIONS.mapNotNull { (key, title) ->
            val raw = grouped[key].orEmpty()
            val filtered = if (key == "potash_warehouse") raw.filter { isPotashCalcCard(it) } else raw
            if (filtered.isNotEmpty()) title to filtered else null
        }
    }

    fun shareArchiveEntry(context: Context, entry: JournalRecord) {
        val dateShift = archiveDateShiftLabel(entry)
        val recordsForReport: List<JournalRecord> = when {
            entry.sectionKey == RecordsStore.SHIFT_SNAPSHOT_KEY && entry.payloadJson.isNotBlank() -> {
                decodePayload(entry.payloadJson)
            }
            entry.sectionKey == RecordsStore.SHIFT_SNAPSHOT_KEY -> {
                listOf(
                    JournalRecord(
                        id = entry.id,
                        sectionKey = "snapshot_raw",
                        title = entry.title,
                        note = entry.note,
                        createdAtMs = entry.createdAtMs,
                        shiftLabel = entry.shiftLabel,
                    ),
                )
            }
            else -> listOf(entry)
        }

        val file = renderA4Report(
            context = context,
            records = recordsForReport,
            subtitleDateShift = dateShift,
            includeEmptySections = false,
        )
        sharePngFile(context, file, "Архив журнала · $dateShift")
    }

    private fun decodePayload(rawJson: String): List<JournalRecord> {
        val out = mutableListOf<JournalRecord>()
        runCatching {
            val arr = JSONArray(rawJson)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                out.add(
                    JournalRecord(
                        id = obj.optLong("id", i.toLong() + 1L),
                        sectionKey = obj.optString("sectionKey", ""),
                        title = obj.optString("title", ""),
                        note = obj.optString("note", ""),
                        createdAtMs = obj.optLong("createdAtMs", 0L),
                        shiftLabel = obj.optString("shiftLabel", ""),
                    ),
                )
            }
        }
        return out
    }

    private fun renderA4Report(
        context: Context,
        records: List<JournalRecord>,
        subtitleDateShift: String,
        includeEmptySections: Boolean = true,
    ): File {
        val grouped = records.groupBy { it.sectionKey }
        val isLegacySnapshot = grouped.containsKey("snapshot_raw")

        val sectionBlocks: List<Pair<String, List<JournalRecord>>> = if (isLegacySnapshot) {
            listOf("АРХИВ СМЕНЫ" to grouped["snapshot_raw"].orEmpty())
        } else {
            REPORT_SECTIONS.mapNotNull { (key, title) ->
                val raw = grouped[key].orEmpty()
                val filtered = if (key == "potash_warehouse") {
                    raw.filter { isPotashCalcCard(it) }
                } else {
                    raw
                }
                if (includeEmptySections || filtered.isNotEmpty()) title to filtered else null
            }
        }

        val contentWidth = (A4_WIDTH - MARGIN_X * 2f).toInt()
        val inkDark = Color.parseColor("#141920")
        val inkMuted = Color.parseColor("#546070")
        val accent = Color.parseColor("#1B4F8A")
        val accentBg = Color.parseColor("#EDF3FA")
        val cardBg = Color.parseColor("#F7F9FC")
        val borderColor = Color.parseColor("#D5DCE4")
        val lineRuleColor = Color.parseColor("#C5CFD9")

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 23f
        }
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sectionTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rowTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 23f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rowNotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 19f
        }
        val emptyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8A95A5")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#758294")
            textSize = 18f
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        // Предварительный расчёт высоты, чтобы ни одна строка не обрезалась при большом числе записей
        fun makeLayout(text: String, paint: TextPaint, width: Int): StaticLayout =
            StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(100))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(4f, 1.0f)
                .build()

        val innerPadX = 24f
        val innerPadY = 16f
        val textW = (contentWidth - innerPadX * 2f).toInt()

        var neededHeight = HEADER_TOP + 152f
        for ((_, list) in sectionBlocks) {
            neededHeight += 54f
            if (list.isEmpty()) {
                neededHeight += 52f
            } else {
                for (rec in list) {
                    val hideCalcTitle = rec.sectionKey == "potash_warehouse" &&
                        rec.title.trim().startsWith("РАСЧЁТ") &&
                        rec.note.isNotBlank()
                    val shownTitle = PotashDisplay.displayTitle(rec.sectionKey, rec.title)
                    val shownNote = PotashDisplay.displayNote(rec.sectionKey, rec.title, rec.note)
                    var boxH = innerPadY * 2f
                    if (hideCalcTitle) {
                        val nl = makeLayout(shownNote, rowTitlePaint, textW)
                        boxH += nl.height
                    } else {
                        val tl = makeLayout(shownTitle, rowTitlePaint, textW)
                        boxH += tl.height
                        if (shownNote.isNotBlank()) {
                            val nl = makeLayout(shownNote, rowNotePaint, textW)
                            boxH += 6f + nl.height
                        }
                    }
                    neededHeight += boxH + 12f
                }
            }
            neededHeight += 24f
        }
        neededHeight += FOOTER_HEIGHT + 36f

        val finalHeight = neededHeight.toInt().coerceAtLeast(A4_MIN_HEIGHT)
        val bitmap = Bitmap.createBitmap(A4_WIDTH, finalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        // Верхняя цветная полоса оформления листа
        fillPaint.color = accent
        canvas.drawRect(0f, 0f, A4_WIDTH.toFloat(), 14f, fillPaint)

        // Шапка документа
        var y = HEADER_TOP
        canvas.drawText("ЖУРНАЛ", MARGIN_X, y + 48f, titlePaint)
        canvas.drawText("учета сырья и отгрузки готовой продукции", MARGIN_X, y + 82f, subtitlePaint)

        // Правый бейдж с датой и сменой
        val badgeW = badgePaint.measureText(subtitleDateShift) + 40f
        val badgeLeft = (A4_WIDTH - MARGIN_X - badgeW).coerceAtLeast(MARGIN_X + 260f)
        val badgeRect = RectF(badgeLeft, y + 10f, A4_WIDTH - MARGIN_X, y + 66f)
        fillPaint.color = accentBg
        canvas.drawRoundRect(badgeRect, 14f, 14f, fillPaint)
        strokePaint.color = Color.parseColor("#C2D4EA")
        strokePaint.strokeWidth = 1.5f
        canvas.drawRoundRect(badgeRect, 14f, 14f, strokePaint)
        val badgeTextW = badgePaint.measureText(subtitleDateShift)
        canvas.drawText(
            subtitleDateShift,
            badgeRect.centerX() - badgeTextW / 2f,
            badgeRect.centerY() + 8f,
            badgePaint,
        )

        y += 108f
        strokePaint.color = accent
        strokePaint.strokeWidth = 3f
        canvas.drawLine(MARGIN_X, y, A4_WIDTH - MARGIN_X, y, strokePaint)
        y += 34f

        // Разделы (пустые разделы полностью скрыты)
        if (sectionBlocks.isEmpty()) {
            canvas.drawText("— записей нет —", MARGIN_X + 18f, y + 30f, emptyPaint)
            y += 52f
        }
        for ((sectionTitle, list) in sectionBlocks) {
            val headerRect = RectF(MARGIN_X, y, A4_WIDTH - MARGIN_X, y + 44f)
            fillPaint.color = accentBg
            canvas.drawRoundRect(headerRect, 10f, 10f, fillPaint)
            canvas.drawText(sectionTitle, MARGIN_X + 18f, y + 30f, sectionTitlePaint)
            // Счётчик записей в шапке раздела не выводим (по требованию — только название раздела)
            y += 56f

            if (list.isEmpty()) {
                canvas.drawText("— записей нет —", MARGIN_X + 18f, y + 26f, emptyPaint)
                y += 48f
            } else {
                for (rec in list) {
                    val hideCalcTitle = rec.sectionKey == "potash_warehouse" &&
                        rec.title.trim().startsWith("РАСЧЁТ") &&
                        rec.note.isNotBlank()
                    val shownTitle = PotashDisplay.displayTitle(rec.sectionKey, rec.title)
                    val shownNote = PotashDisplay.displayNote(rec.sectionKey, rec.title, rec.note)
                    val tl = if (hideCalcTitle) null else makeLayout(shownTitle, rowTitlePaint, textW)
                    val nl = if (shownNote.isNotBlank()) {
                        makeLayout(shownNote, if (hideCalcTitle) rowTitlePaint else rowNotePaint, textW)
                    } else null
                    val contentH = (tl?.height ?: 0) +
                        (if (tl != null && nl != null) 6f else 0f) +
                        (nl?.height ?: 0)
                    val boxH = innerPadY * 2f + contentH
                    val rect = RectF(MARGIN_X, y, A4_WIDTH - MARGIN_X, y + boxH)

                    fillPaint.color = cardBg
                    canvas.drawRoundRect(rect, 12f, 12f, fillPaint)
                    strokePaint.color = borderColor
                    strokePaint.strokeWidth = 1.5f
                    canvas.drawRoundRect(rect, 12f, 12f, strokePaint)

                    canvas.save()
                    canvas.translate(MARGIN_X + innerPadX, y + innerPadY)
                    if (tl != null) {
                        tl.draw(canvas)
                        if (nl != null) {
                            canvas.translate(0f, tl.height + 6f)
                            nl.draw(canvas)
                        }
                    } else if (nl != null) {
                        nl.draw(canvas)
                    }
                    canvas.restore()

                    y += boxH + 12f
                }
            }
            y += 22f
        }

        // Подвал страницы
        val footerY = finalHeight - FOOTER_HEIGHT
        strokePaint.color = lineRuleColor
        strokePaint.strokeWidth = 1.5f
        canvas.drawLine(MARGIN_X, footerY, A4_WIDTH - MARGIN_X, footerY, strokePaint)
        val genTime = SimpleDateFormat("dd.MM.yyyy HH:mm", RU_LOCALE).format(Date())
        canvas.drawText("Сформировано в приложении «Журнал» · $genTime", MARGIN_X, footerY + 38f, footerPaint)

        // Сохранение в cacheDir/reports/
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        // Очищаем старые временные файлы, оставляя последние 5
        reportsDir.listFiles()
            ?.sortedByDescending { it.lastModified() }
            ?.drop(5)
            ?.forEach { it.delete() }

        val outFile = File(reportsDir, "journal-report-${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bitmap.recycle()
        return outFile
    }

    private fun sharePngFile(context: Context, file: File, subject: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(subject, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Поделиться отчётом (A4 PNG)"))
    }
}
