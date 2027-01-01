package my.journal.report

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.Spannable
import android.text.SpannableString
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StyleSpan
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import my.journal.BuildConfig
import my.journal.R
import my.journal.data.JournalRecord
import my.journal.data.RecordsStore
import my.journal.model.ExportDirection
import my.journal.model.ExportDisplay
import my.journal.model.ExportDirections
import my.journal.model.PotashDisplay
import my.journal.model.PotashFill
import my.journal.model.PotashOptions
import my.journal.model.RecordDisplay
import my.journal.model.TareFields
import my.journal.model.ShiftInfo
import my.journal.model.ShiftSchedule
import my.journal.ui.components.computePotashSummary
import my.journal.ui.components.formatTonnes
import my.journal.ui.components.isPotashCalcCard
import my.journal.ui.components.isStructuredOtherTransfer
import my.journal.ui.components.parsePotashCalcCard
import my.journal.ui.components.parsePotashRecord
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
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
 *  4. Склад хлористого калия (по строке на каждое наименование)
 *  5. Прочие перемещения (структурированные записи)
 *  6. Примечание (свободные текстовые записи)
 */
object ShiftReportGenerator {

    private const val A4_WIDTH = 1240
    private const val A4_MIN_HEIGHT = 1754
    private const val MARGIN_X = 68f
    private const val HEADER_TOP = 64f
    private const val FOOTER_HEIGHT = 156f
    private const val QR_SIZE = 112
    // Блок направления в карточке экспорта: флаг + подпись страны под ним (справа)
    // Отступ карточки «часть отгрузки» под скобку
    private const val PART_INDENT = 26f
    private const val DIR_BLOCK_W = 176f
    private const val DIR_FLAG_W = 94f
    private const val DIR_FLAG_H = 63f
    // Ссылка, зашитая в QR-код на PNG-отчёте: страница приложения на GitHub
    internal const val APP_URL = "https://github.com/gomelbelarus/Journal"

    internal val REPORT_SECTIONS = listOf(
        "export" to "ОТГРУЗКА НА ЭКСПОРТ",
        "local_rb" to "ОТГРУЗКА ПО РБ",
        "packing_sites" to "ФАСОВКА НА ПЛОЩАДКИ",
        "tare" to "ТАРА",
        "potash_warehouse" to "СКЛАД ХЛОРИСТОГО КАЛИЯ",
        "other_transfers" to "ПРОЧИЕ ПЕРЕМЕЩЕНИЯ",
        "note" to "ПРИМЕЧАНИЕ",
    )

    private val RU_LOCALE = Locale("ru", "BY")

    /**
     * Строки карточки «СКЛАД ХЛОРИСТОГО КАЛИЯ» для PNG: по одной строке на каждое наименование,
     * у которого есть значения. Остатки считаются отдельно по наименованию:
     * первичный остаток + приход − расход = конечный остаток; после прихода в скобках — транспорт и штуки.
     */
    /** Заполняемость чаши склада на конец смены: «73 %» (или null, если записей нет). */
    internal fun potashFillPercent(records: List<JournalRecord>): String? {
        if (records.isEmpty()) return null
        val mixFields = records.lastOrNull { it.title.trim().startsWith("ЗАМЕС ") }
            ?.let { parsePotashCalcCard(it) }
        val mixWhite = mixFields?.whiteMixRaw?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
        val summary = computePotashSummary(
            records = records,
            whiteMix = if (mixWhite > 0.0) mixWhite else 0.0,
            ratio = if (mixWhite > 0.0) mixFields?.ratio else null,
        )
        return PotashFill.percentLabel(summary.total.closing)
    }

    internal fun potashNameLines(records: List<JournalRecord>): List<String> {
        if (records.isEmpty()) return emptyList()

        // Если в смене сохранена карточка замеса — учитываем её в остатках по наименованиям
        val mixFields = records.lastOrNull { it.title.trim().startsWith("ЗАМЕС ") }
            ?.let { parsePotashCalcCard(it) }
        val mixWhite = mixFields?.whiteMixRaw?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
        val summary = computePotashSummary(
            records = records,
            whiteMix = if (mixWhite > 0.0) mixWhite else 0.0,
            ratio = if (mixWhite > 0.0) mixFields?.ratio else null,
        )

        // Штуки по транспорту — отдельно для каждого наименования
        val pieces = mutableMapOf<String, LinkedHashMap<String, Int>>()
        for (rec in records) {
            if (isPotashCalcCard(rec)) continue
            val parsed = parsePotashRecord(rec.title, rec.note)
            val name = parsed.name ?: continue
            if (parsed.operation != PotashOptions.OP_INCOMING) continue
            val transport = parsed.incomingTransport ?: continue
            val units = parsed.incomingUnits.trim().toIntOrNull() ?: continue
            if (units <= 0) continue
            val byTransport = pieces.getOrPut(name) { linkedMapOf() }
            byTransport[transport] = (byTransport[transport] ?: 0) + units
        }

        val lines = summary.rows.map { row ->
            val parts = mutableListOf<String>()
            if (row.opening != 0.0) parts += "первичный остаток: ${formatTonnes(row.opening)} т"
            if (row.incoming != 0.0) {
                val unitsText = pieces[row.name]?.entries
                    ?.joinToString(", ") { (transport, units) ->
                        "${PotashDisplay.transportLabel(transport)} - $units шт."
                    }
                parts += "приход: ${formatTonnes(row.incoming)} т" +
                    if (unitsText.isNullOrBlank()) "" else " ($unitsText)"
            }
            if (row.outgoing != 0.0) parts += "расход: ${formatTonnes(row.outgoing)} т"
            parts += "конечный остаток: ${formatTonnes(row.closing)} т"
            "${row.name} - " + parts.joinToString(", ")
        }
        if (lines.isNotEmpty()) return lines

        // Детальных записей нет, но сохранена карточка расчёта — выводим её итоги мелким текстом
        val calc = records.lastOrNull { isPotashCalcCard(it) }
        if (calc != null && calc.note.isNotBlank()) {
            return listOf(calc.note.trim().lowercase(Locale("ru", "BY")))
        }
        return emptyList()
    }

    /** Раздел отчёта: ключ (для стиля), заголовок и записи. */
    private data class SectionBlock(
        val key: String,
        val title: String,
        val records: List<JournalRecord>,
        val lines: List<String> = emptyList(),
        val percent: String? = null,
    )

    /** Оформление шапки раздела: цвет фона, цвет текста/иконки и иконка как в приложении. */
    private data class SectionStyle(
        val bg: Int,
        val fg: Int,
        val iconRes: Int,
    )

    // Цвета шапок разделов — приглушённая палитра одной lightness/saturation:
    // экспорт — мягкий хаки, РБ — пыльно-голубой, фасовка — лимонный, склад калия — глиняный
    private val KHAKI_BG = Color.parseColor("#CCC899")
    private val DEEP_SKY_BG = Color.parseColor("#8FB6D6")
    private val LEMON_BG = Color.parseColor("#FFFACD")
    private val CLAY_BG = Color.parseColor("#CDAA98")
    private val GRAY_BG = Color.parseColor("#E3E7EC")
    private val GRAY_FG = Color.parseColor("#1F2937")
    private val BLACK_FG = Color.parseColor("#000000")

    private val SECTION_STYLES = mapOf(
        "export" to SectionStyle(KHAKI_BG, BLACK_FG, R.drawable.ic_export),
        "local_rb" to SectionStyle(DEEP_SKY_BG, BLACK_FG, R.drawable.ic_local_rb),
        "packing_sites" to SectionStyle(LEMON_BG, BLACK_FG, R.drawable.ic_packing),
        "potash_warehouse" to SectionStyle(CLAY_BG, BLACK_FG, R.drawable.ic_warehouse),
        "other_transfers" to SectionStyle(GRAY_BG, GRAY_FG, R.drawable.ic_transfer),
        "tare" to SectionStyle(GRAY_BG, GRAY_FG, R.drawable.ic_tare),
        "note" to SectionStyle(GRAY_BG, GRAY_FG, R.drawable.ic_text),
    )

    /** Направление отгрузки на экспорт (только для раздела «ОТГРУЗКА НА ЭКСПОРТ»). */
    private fun exportDirectionOf(record: JournalRecord): ExportDirection? =
        if (record.sectionKey == "export") ExportDirections.fromPayload(record.payloadJson) else null

    private fun sectionStyleFor(key: String): SectionStyle =
        SECTION_STYLES[key] ?: SectionStyle(GRAY_BG, GRAY_FG, R.drawable.ic_archive)

    /** Кэш QR-кода (генерируется один раз за запуск). */
    private val qrCache = mutableMapOf<String, Bitmap>()

    /**
     * Текст карточки для отчёта: у отгрузки (экспорт и РБ) — две строки,
     * у тары — остатки и конечный остаток, у остальных разделов — как раньше.
     */
    private fun displayTextsOf(rec: JournalRecord): Pair<String, String> = when (rec.sectionKey) {
        "tare" -> TareFields.displayTexts(rec.title, rec.note)
        "export", "local_rb" -> RecordDisplay.exportLines(rec.title, rec.note)
        else -> ExportDisplay.displayTitle(rec.sectionKey, rec.title) to
            PotashDisplay.displayNote(rec.sectionKey, rec.title, rec.note)
    }

    /** «КОНЕЧНЫЙ ОСТАТОК: 57 ШТ» в записи тары — жирным шрифтом. */
    private fun boldTareClosing(note: String): CharSequence {
        val key = "КОНЕЧНЫЙ ОСТАТОК"
        val index = note.lastIndexOf(key)
        if (index < 0) return note
        return SpannableString(note).apply {
            setSpan(StyleSpan(Typeface.BOLD), index, note.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /**
     * «конечный остаток: 1403,07 т» в строке склада хлористого калия — жирным шрифтом.
     */
    private fun boldClosingBalance(line: String): CharSequence {
        val key = "конечный остаток"
        val index = line.lastIndexOf(key)
        if (index < 0) return line
        return SpannableString(line).apply {
            setSpan(StyleSpan(Typeface.BOLD), index, line.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun qrBitmap(content: String, sizePx: Int): Bitmap? {
        qrCache[content]?.let { return it }
        val bmp = runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 0,
                EncodeHintType.CHARACTER_SET to "UTF-8",
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(sizePx * sizePx)
            for (yy in 0 until sizePx) {
                for (xx in 0 until sizePx) {
                    pixels[yy * sizePx + xx] = if (matrix.get(xx, yy)) Color.BLACK else Color.WHITE
                }
            }
            out.setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            out
        }.getOrNull() ?: return null
        qrCache[content] = bmp
        return bmp
    }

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
    /** Раздел снимка для предпросмотра: записи либо готовые строки (склад калия). */
    data class ArchiveSection(
        val title: String,
        val records: List<JournalRecord> = emptyList(),
        val lines: List<String> = emptyList(),
    )

    internal fun decodeArchiveSections(entry: JournalRecord): List<ArchiveSection> {
        val rawRecords: List<JournalRecord> = when {
            entry.sectionKey == RecordsStore.SHIFT_SNAPSHOT_KEY && entry.payloadJson.isNotBlank() -> {
                decodePayload(entry.payloadJson)
            }
            entry.sectionKey == RecordsStore.SHIFT_SNAPSHOT_KEY -> {
                return listOf(ArchiveSection(title = "АРХИВ СМЕНЫ", records = listOf(entry)))
            }
            else -> listOf(entry)
        }
        val grouped = rawRecords.groupBy { it.sectionKey }
        val potashLines = potashNameLines(grouped["potash_warehouse"].orEmpty())
        return REPORT_SECTIONS.mapNotNull { (key, title) ->
            when (key) {
                "potash_warehouse" ->
                    if (potashLines.isEmpty()) null else ArchiveSection(title = title, lines = potashLines)
                "other_transfers" -> {
                    val list = grouped[key].orEmpty().filter { isStructuredOtherTransfer(it.title, it.note) }
                    if (list.isEmpty()) null else ArchiveSection(title = title, records = list)
                }
                "note" -> {
                    val list = grouped["other_transfers"].orEmpty()
                        .filter { !isStructuredOtherTransfer(it.title, it.note) }
                    if (list.isEmpty()) null else ArchiveSection(title = title, records = list)
                }
                else -> {
                    val list = grouped[key].orEmpty()
                    if (list.isEmpty()) null else ArchiveSection(title = title, records = list)
                }
            }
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

    /**
     * Все исходные записи архивного снимка, включая склад хлористого калия —
     * используется разделом «АНАЛИТИКА» для подсчёта статистики.
     */
    internal fun archiveRawRecords(entry: JournalRecord): List<JournalRecord> = when {
        entry.sectionKey == RecordsStore.SHIFT_SNAPSHOT_KEY && entry.payloadJson.isNotBlank() ->
            decodePayload(entry.payloadJson)
        else -> listOf(entry)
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
                        payloadJson = obj.optString("payloadJson", ""),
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

        val sectionBlocks: List<SectionBlock> = if (isLegacySnapshot) {
            listOf(SectionBlock("snapshot_raw", "АРХИВ СМЕНЫ", grouped["snapshot_raw"].orEmpty()))
        } else {
            val potashLines = potashNameLines(grouped["potash_warehouse"].orEmpty())
            REPORT_SECTIONS.mapNotNull { (key, title) ->
                when (key) {
                    // Склад калия: по строке на каждое наименование, карточки расчёта в отчёт не попадают
                    "potash_warehouse" -> {
                        if (includeEmptySections || potashLines.isNotEmpty()) {
                            SectionBlock(key, title, emptyList(), potashLines)
                        } else {
                            null
                        }
                    }
                    // Текстовая запись — отдельный раздел «ПРИМЕЧАНИЕ»
                    "other_transfers" -> {
                        val list = grouped[key].orEmpty()
                            .filter { isStructuredOtherTransfer(it.title, it.note) }
                        if (includeEmptySections || list.isNotEmpty()) SectionBlock(key, title, list) else null
                    }
                    "note" -> {
                        val list = grouped["other_transfers"].orEmpty()
                            .filter { !isStructuredOtherTransfer(it.title, it.note) }
                        if (includeEmptySections || list.isNotEmpty()) SectionBlock(key, title, list) else null
                    }
                    // Экспорт и РБ: записи без единиц транспорта — всегда ниже карточек с вагонами
                    "export", "local_rb" -> {
                        val list = ExportDisplay.sortForDisplay(key, grouped[key].orEmpty())
                        if (includeEmptySections || list.isNotEmpty()) SectionBlock(key, title, list) else null
                    }
                    else -> {
                        val list = grouped[key].orEmpty()
                        if (includeEmptySections || list.isNotEmpty()) SectionBlock(key, title, list) else null
                    }
                }
            }
        }

        val contentWidth = (A4_WIDTH - MARGIN_X * 2f).toInt()
        val inkDark = Color.parseColor("#141920")
        val inkMuted = Color.parseColor("#546070")
        val accent = Color.parseColor("#1B4F8A")
        val cardBg = Color.parseColor("#F7F9FC")
        val borderColor = Color.parseColor("#D5DCE4")
        val lineRuleColor = Color.parseColor("#C5CFD9")

        // Отчёт набирается тем же встроенным шрифтом, что и интерфейс
        val reportTypeface = runCatching {
            androidx.core.content.res.ResourcesCompat.getFont(context, R.font.san_francisco)
        }.getOrNull() ?: Typeface.DEFAULT

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 54f
            typeface = Typeface.create(reportTypeface, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 23f
        }
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 24f
            typeface = Typeface.create(reportTypeface, Typeface.BOLD)
        }
        val sectionTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 24f
            typeface = Typeface.create(reportTypeface, Typeface.BOLD)
        }
        val rowTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 23f
            typeface = Typeface.create(reportTypeface, Typeface.BOLD)
        }
        val rowNotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 19f
        }
        // Карточка склада хлористого калия: крупный текст, который подгоняется по ширине
        // карточки (makeFittedLayout), поэтому остатки заполняют строку и не переносятся
        val potashNotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 23f
            typeface = Typeface.create(reportTypeface, Typeface.NORMAL)
        }
        // Заполняемость чаши склада калия — крупно и жирным справа в карточке
        val potashPercentPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 30f
            typeface = Typeface.create(reportTypeface, Typeface.BOLD)
        }
        // Подпись страны под флагом в блоке направления
        val dirCaptionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 17f
            typeface = Typeface.create(reportTypeface, Typeface.NORMAL)
        }
        val emptyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8A95A5")
            textSize = 20f
            typeface = Typeface.create(reportTypeface, Typeface.ITALIC)
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#758294")
            textSize = 18f
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        // Предварительный расчёт высоты, чтобы ни одна строка не обрезалась при большом числе записей
        fun makeTextLayout(text: CharSequence, paint: TextPaint, width: Int): StaticLayout =
            StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(100))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(4f, 1.0f)
                .build()

        fun makeLayout(text: String, paint: TextPaint, width: Int): StaticLayout =
            makeTextLayout(text, paint, width)

        /** «Примечание»: первая строка обычная, вторая — жирная. */
        /**
         * «Примечание»: первая строка обычная, вторая — жирная. Признак берём по ключу
         * РАЗДЕЛА (блока), а не по sectionKey записи: текстовые записи хранятся с ключом
         * "other_transfers" и попадают в блок "note" только при сборке отчёта.
         */
        fun isNoteSection(key: String?) = key == "note"

        // Подгоняем размер шрифта так, чтобы строка гарантированно уложилась в одну
        fun makeFittedLayout(text: CharSequence, paint: TextPaint, width: Int, minSize: Float = 11f): StaticLayout {
            val p = TextPaint(paint)
            var size = paint.textSize
            p.textSize = size
            // 3.5% запаса: жирные вставки (StyleSpan) чуть шире, чем измеряет Paint
            while (size > minSize && p.measureText(text, 0, text.length) > width.toFloat() * 0.965f) {
                size -= 0.5f
                p.textSize = size
            }
            return StaticLayout.Builder.obtain(text, 0, text.length, p, width.coerceAtLeast(100))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1f)
                .build()
        }

        fun dirCaptionLayout(full: String): StaticLayout {
            val p = TextPaint(dirCaptionPaint)
            var size = dirCaptionPaint.textSize
            p.textSize = size
            while (size > 12f && p.measureText(full) > DIR_BLOCK_W) {
                size -= 0.5f
                p.textSize = size
            }
            return StaticLayout.Builder.obtain(full, 0, full.length, p, DIR_BLOCK_W.toInt())
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(2f, 1f)
                .build()
        }

        val innerPadX = 24f
        val innerPadY = 16f
        val textW = (contentWidth - innerPadX * 2f).toInt()

        var neededHeight = HEADER_TOP + 152f
        for (block in sectionBlocks) {
            val list = block.records
            val noteBlock = isNoteSection(block.key)
            neededHeight += 54f
            if (block.lines.isNotEmpty()) {
                var boxH = innerPadY * 2f
                val pctSpace = block.percent?.let { potashPercentPaint.measureText(it) + 20f } ?: 0f
                val linesW = (textW - pctSpace).toInt().coerceAtLeast(200)
                block.lines.forEachIndexed { index, line ->
                    if (index > 0) boxH += 6f
                    boxH += makeFittedLayout(boldClosingBalance(line), potashNotePaint, linesW).height
                }
                neededHeight += boxH + 12f
            } else if (list.isEmpty()) {
                neededHeight += 52f
            } else {
                for (rec in list) {
                    val hideCalcTitle = rec.sectionKey == "potash_warehouse" &&
                        rec.title.trim().startsWith("РАСЧЁТ") &&
                        rec.note.isNotBlank()
                    val (shownTitle, shownNote) = displayTextsOf(rec)
                    val direction = exportDirectionOf(rec)
                    val isPart = ExportDisplay.isPartOfTransport(rec.sectionKey, rec.title)
                    val rowTextW = (
                        textW - (if (isPart) PART_INDENT else 0f) -
                            (if (direction != null) DIR_BLOCK_W + 14f else 0f)
                        ).toInt()
                    var textH = 0f
                    if (hideCalcTitle) {
                        textH += makeTextLayout(boldTareClosing(shownNote), rowTitlePaint, rowTextW).height
                    } else {
                        val titlePaint = if (noteBlock) rowNotePaint else rowTitlePaint
                        val notePaint = if (noteBlock) rowTitlePaint else rowNotePaint
                        textH += makeTextLayout(shownTitle, titlePaint, rowTextW).height
                        if (shownNote.isNotBlank()) {
                            textH += 6f + makeTextLayout(boldTareClosing(shownNote), notePaint, rowTextW).height
                        }
                    }
                    val dirH = direction?.let { DIR_FLAG_H + 6f + dirCaptionLayout(it.full).height } ?: 0f
                    neededHeight += innerPadY * 2f + maxOf(textH, dirH) + 12f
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

        // Шапка документа. Бейдж с датой и сменой сначала «примеривается»:
        // он не должен наезжать ни на название документа, ни на подзаголовок,
        // поэтому при длинной подписи смены уменьшается его шрифт, а подзаголовок
        // подгоняется под свободное место слева от бейджа.
        var y = HEADER_TOP
        val titleW = titlePaint.measureText("ЖУРНАЛ")
        val headerGap = 24f
        val minBadgeLeft = MARGIN_X + titleW + headerGap
        val maxBadgeW = (A4_WIDTH - MARGIN_X - minBadgeLeft).coerceAtLeast(220f)

        val badgePaintFitted = TextPaint(badgePaint)
        var badgeSize = badgePaint.textSize
        while (badgeSize > 13f && badgePaintFitted.measureText(subtitleDateShift) + 40f > maxBadgeW) {
            badgeSize -= 0.5f
            badgePaintFitted.textSize = badgeSize
        }
        val badgeW = (badgePaintFitted.measureText(subtitleDateShift) + 40f).coerceAtMost(maxBadgeW)
        val badgeLeft = (A4_WIDTH - MARGIN_X - badgeW).coerceAtLeast(minBadgeLeft)

        // Подзаголовок не заходит под бейдж: при нехватке места шрифт уменьшается
        val subtitlePaintFitted = TextPaint(subtitlePaint)
        val subtitleText = "учета сырья и отгрузки готовой продукции"
        val subtitleAvailW = (badgeLeft - MARGIN_X - headerGap).coerceAtLeast(220f)
        var subtitleSize = subtitlePaint.textSize
        while (subtitleSize > 14f && subtitlePaintFitted.measureText(subtitleText) > subtitleAvailW) {
            subtitleSize -= 0.5f
            subtitlePaintFitted.textSize = subtitleSize
        }

        canvas.drawText("ЖУРНАЛ", MARGIN_X, y + 48f, titlePaint)
        canvas.drawText(subtitleText, MARGIN_X, y + 82f, subtitlePaintFitted)

        val badgeRect = RectF(badgeLeft, y + 10f, A4_WIDTH - MARGIN_X, y + 66f)
        // По требованию — без заливки: только контур
        strokePaint.color = accent
        strokePaint.strokeWidth = 1.6f
        canvas.drawRoundRect(badgeRect, 14f, 14f, strokePaint)
        val badgeTextW = badgePaintFitted.measureText(subtitleDateShift)
        canvas.drawText(
            subtitleDateShift,
            badgeRect.centerX() - badgeTextW / 2f,
            badgeRect.centerY() + 8f,
            badgePaintFitted,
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
        val sectionIconSize = 26
        for (block in sectionBlocks) {
            val list = block.records
            val noteBlock = isNoteSection(block.key)
            val style = sectionStyleFor(block.key)
            val headerRect = RectF(MARGIN_X, y, A4_WIDTH - MARGIN_X, y + 44f)
            fillPaint.color = style.bg
            canvas.drawRoundRect(headerRect, 10f, 10f, fillPaint)

            var headerTextX = MARGIN_X + 18f
            val icon = runCatching { context.getDrawable(style.iconRes) }.getOrNull()
            if (icon != null) {
                icon.setBounds(0, 0, sectionIconSize, sectionIconSize)
                runCatching { icon.setTint(style.fg) }
                canvas.save()
                canvas.translate(MARGIN_X + 16f, y + (44f - sectionIconSize) / 2f)
                icon.draw(canvas)
                canvas.restore()
                headerTextX = MARGIN_X + 16f + sectionIconSize + 12f
            }
            sectionTitlePaint.color = style.fg
            canvas.drawText(block.title, headerTextX, y + 30f, sectionTitlePaint)
            // Счётчик записей в шапке раздела не выводим (по требованию — только название раздела)
            y += 56f

            if (block.lines.isNotEmpty()) {
                var boxH = innerPadY * 2f
                val pctSpace = block.percent?.let { potashPercentPaint.measureText(it) + 20f } ?: 0f
                val linesW = (textW - pctSpace).toInt().coerceAtLeast(200)
                val layouts = block.lines.mapIndexed { index, line ->
                    if (index > 0) boxH += 6f
                    val layout = makeFittedLayout(boldClosingBalance(line), potashNotePaint, linesW)
                    boxH += layout.height
                    layout
                }
                val rect = RectF(MARGIN_X, y, A4_WIDTH - MARGIN_X, y + boxH)
                fillPaint.color = cardBg
                canvas.drawRoundRect(rect, 12f, 12f, fillPaint)
                strokePaint.color = borderColor
                strokePaint.strokeWidth = 1.5f
                canvas.drawRoundRect(rect, 12f, 12f, strokePaint)

                canvas.save()
                canvas.translate(MARGIN_X + innerPadX, y + innerPadY)
                layouts.forEachIndexed { index, layout ->
                    if (index > 0) canvas.translate(0f, 6f)
                    layout.draw(canvas)
                    canvas.translate(0f, layout.height.toFloat())
                }
                canvas.restore()
                // Заполняемость чаши — справа, жирным, по центру карточки
                block.percent?.let { pct ->
                    val w = potashPercentPaint.measureText(pct)
                    val baseline = y + boxH / 2f + potashPercentPaint.textSize * 0.36f
                    canvas.drawText(pct, A4_WIDTH - MARGIN_X - innerPadX - w, baseline, potashPercentPaint)
                }
                y += boxH + 12f
            } else if (list.isEmpty()) {
                canvas.drawText("— записей нет —", MARGIN_X + 18f, y + 26f, emptyPaint)
                y += 48f
            } else {
                for (rec in list) {
                    val hideCalcTitle = rec.sectionKey == "potash_warehouse" &&
                        rec.title.trim().startsWith("РАСЧЁТ") &&
                        rec.note.isNotBlank()
                    val (shownTitle, shownNote) = displayTextsOf(rec)
                    val direction = exportDirectionOf(rec)
                    val isPart = ExportDisplay.isPartOfTransport(rec.sectionKey, rec.title)
                    val cardLeft = MARGIN_X + if (isPart) PART_INDENT else 0f
                    val rowTextW = (
                        textW - (if (isPart) PART_INDENT else 0f) -
                            (if (direction != null) DIR_BLOCK_W + 14f else 0f)
                        ).toInt()
                    val tl = if (hideCalcTitle) {
                        null
                    } else {
                        makeTextLayout(
                            shownTitle,
                            if (noteBlock) rowNotePaint else rowTitlePaint,
                            rowTextW,
                        )
                    }
                    val nl = if (shownNote.isNotBlank()) {
                        makeTextLayout(
                            boldTareClosing(shownNote),
                            if (hideCalcTitle || noteBlock) rowTitlePaint else rowNotePaint,
                            rowTextW,
                        )
                    } else null
                    val textH = ((tl?.height ?: 0) +
                        (if (tl != null && nl != null) 6f else 0f) +
                        (nl?.height ?: 0)).toFloat()
                    val dirCaption = direction?.let { dirCaptionLayout(it.full) }
                    val dirH = if (dirCaption != null) DIR_FLAG_H + 6f + dirCaption.height else 0f
                    val contentH = maxOf(textH, dirH)
                    val boxH = innerPadY * 2f + contentH
                    val rect = RectF(cardLeft, y, A4_WIDTH - MARGIN_X, y + boxH)

                    // Скобка слева: запись относится к транспорту из карточки выше
                    if (isPart) {
                        val bracketX = MARGIN_X + 11f
                        val bracketMidY = y + boxH / 2f
                        val cornerR = 8f
                        val bracketPath = Path().apply {
                            moveTo(bracketX, y - 12f)
                            lineTo(bracketX, bracketMidY - cornerR)
                            quadTo(bracketX, bracketMidY, bracketX + cornerR, bracketMidY)
                            lineTo(cardLeft, bracketMidY)
                        }
                        strokePaint.color = accent
                        strokePaint.alpha = 165
                        strokePaint.strokeWidth = 2.6f
                        strokePaint.strokeCap = Paint.Cap.ROUND
                        canvas.drawPath(bracketPath, strokePaint)
                        strokePaint.alpha = 255
                        strokePaint.strokeCap = Paint.Cap.BUTT
                    }

                    fillPaint.color = cardBg
                    canvas.drawRoundRect(rect, 12f, 12f, fillPaint)
                    strokePaint.color = borderColor
                    strokePaint.strokeWidth = 1.5f
                    canvas.drawRoundRect(rect, 12f, 12f, strokePaint)

                    canvas.save()
                    canvas.translate(cardLeft + innerPadX, y + innerPadY + (contentH - textH) / 2f)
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

                    // Направление: справа флаг страны, под флагом — название государства
                    if (direction != null && dirCaption != null) {
                        val blockRight = MARGIN_X + contentWidth - innerPadX
                        val blockLeft = blockRight - DIR_BLOCK_W
                        val dirTop = y + innerPadY + (contentH - dirH) / 2f
                        val flagLeft = blockLeft + (DIR_BLOCK_W - DIR_FLAG_W) / 2f
                        val flagRect = RectF(flagLeft, dirTop, flagLeft + DIR_FLAG_W, dirTop + DIR_FLAG_H)
                        runCatching { context.getDrawable(direction.flagRes) }.getOrNull()?.let { flag ->
                            flag.setBounds(
                                flagRect.left.toInt(),
                                flagRect.top.toInt(),
                                flagRect.right.toInt(),
                                flagRect.bottom.toInt(),
                            )
                            flag.draw(canvas)
                        }
                        // Тонкая рамка, чтобы белые полосы флага не сливались с листом
                        strokePaint.color = borderColor
                        strokePaint.strokeWidth = 1.2f
                        canvas.drawRect(flagRect, strokePaint)
                        canvas.save()
                        canvas.translate(blockLeft, dirTop + DIR_FLAG_H + 6f)
                        dirCaption.draw(canvas)
                        canvas.restore()
                    }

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
        footerLines().forEachIndexed { index, line ->
            canvas.drawText(line, MARGIN_X, footerY + 34f + index * 26f, footerPaint)
        }

        // QR-код на страницу приложения в GitHub — открыть, прочитать и скачать
        qrBitmap(APP_URL, QR_SIZE)?.let { qr ->
            canvas.drawBitmap(qr, A4_WIDTH - MARGIN_X - QR_SIZE, footerY + 14f, null)
        }

        // Отчёт пишется только во внутреннюю папку кэша приложения:
        // в память телефона, MediaStore и DCIM приложение ничего не сохраняет
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        // .nomedia — чтобы галерея и системный сканер медиа не индексировали служебную папку
        runCatching { File(reportsDir, ".nomedia").createNewFile() }
        // Чистим кэш: файлы старше 10 минут удаляем, свежих держим не больше трёх
        val reportCutoff = System.currentTimeMillis() - 10L * 60L * 1000L
        reportsDir.listFiles()
            ?.filter { it.name.endsWith(".png") }
            ?.forEach { if (it.lastModified() < reportCutoff) it.delete() }
        reportsDir.listFiles()
            ?.filter { it.name.endsWith(".png") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(3)
            ?.forEach { it.delete() }

        val outFile = File(reportsDir, "journal-report-${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bitmap.recycle()
        return outFile
    }

    /**
     * Текст подвала PNG — три строки:
     *  «Сформировано в приложении «Журнал»»,
     *  «Версия приложения: 1.2» (берётся из сборки автоматически),
     *  «Время формирования: 02 часа 19 минут» (время без даты).
     */
    fun footerLines(timestampMs: Long = System.currentTimeMillis()): List<String> {
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val hours = cal.get(Calendar.HOUR_OF_DAY)
        val minutes = cal.get(Calendar.MINUTE)
        val hoursText = String.format(Locale.US, "%02d", hours)
        val minutesText = String.format(Locale.US, "%02d", minutes)
        return listOf(
            "Сформировано в приложении «Журнал»",
            "Версия приложения: ${BuildConfig.VERSION_NAME}",
            "Время формирования: $hoursText ${pluralRu(hours, "час", "часа", "часов")} " +
                "$minutesText ${pluralRu(minutes, "минута", "минуты", "минут")}",
        )
    }

    /** Склонение числительных: 1 час, 2 часа, 5 часов. */
    private fun pluralRu(value: Int, one: String, few: String, many: String): String {
        val mod100 = value % 100
        val mod10 = value % 10
        return when {
            mod10 == 1 && mod100 != 11 -> one
            mod10 in 2..4 && mod100 !in 12..14 -> few
            else -> many
        }
    }

    private fun sharePngFile(context: Context, file: File, subject: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            // Подпись к картинке: SUBJECT читает Telegram, TEXT понимают WhatsApp и другие клиенты.
            // Viber при отправке изображения текст игнорирует — это его особенность, не наша ошибка.
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(subject, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Поделиться отчётом (A4 PNG)"))
    }
}
