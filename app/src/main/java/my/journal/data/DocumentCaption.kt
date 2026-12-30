package my.journal.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Подпись под фотографией документа при отправке из архива.
 *
 * Подпись «впекается» в копию снимка белой плашкой под фото, поэтому её видно
 * в любом мессенджере и она не теряется при пересылке. Первая строка — дата и смена,
 * дальше — те же строки, что в карточке записи (жирная строка карточки и её примечание).
 *
 * Оригинал документа не меняется: подписанный снимок — временный файл в `cache/share`.
 */
object DocumentCaption {

    /** Текст подписи: заголовок (дата · смена), жирная строка карточки и её примечание. */
    data class Text(
        val header: String? = null,
        val title: String? = null,
        val subtitle: String? = null,
    ) {
        val isBlank: Boolean
            get() = header.isNullOrBlank() && title.isNullOrBlank() && subtitle.isNullOrBlank()

        /** Тот же текст для поля сообщения (мессенджеры без поддержки «фото + текст» его отбросят). */
        fun asPlainText(): String = listOfNotNull(
            header?.takeIf { it.isNotBlank() },
            title?.takeIf { it.isNotBlank() },
            subtitle?.takeIf { it.isNotBlank() },
        ).joinToString("\n")
    }

    // Длинную сторону держим в пределах 2048 px: подпись не требует больше,
    // а память на телефоне не резиновая (3072 px × высокий снимок — это десятки МБ)
    private const val MAX_SIDE = 2048
    private const val JPEG_QUALITY = 92

    private val ACCENT = Color.parseColor("#1B4F8A")
    private val INK = Color.parseColor("#14181F")
    private val MUTED = Color.parseColor("#5A6472")
    private val BODY = Color.parseColor("#333B47")

    /** Копия фото с подписью под ним — готовая ссылка для «поделиться». */
    fun shareUri(context: Context, documentName: String, caption: Text): Uri? = runCatching {
        val file = buildFile(context, documentName, caption) ?: return null
        FileProvider.getUriForFile(context, "${context.packageName}.share", file)
    }.getOrNull()

    /** Собирает файл с подписью. null — если документа нет или подпись пустая. */
    fun buildFile(context: Context, documentName: String, caption: Text): File? = runCatching {
        if (caption.isBlank) return null
        val source = DocumentStore.fileFor(context, documentName)
        if (!source.isFile) return null
        val decoded = BitmapFactory.decodeFile(source.absolutePath) ?: return null

        val ratio = minOf(1f, MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height))
        val photo = if (ratio < 1f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * ratio).toInt().coerceAtLeast(1),
                (decoded.height * ratio).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            decoded
        }

        val width = photo.width
        val pad = (width * 0.035f).coerceAtLeast(12f)
        val titleSize = (width / 30f).coerceIn(20f, 96f)

        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = MUTED
            textSize = titleSize * 0.62f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK
            textSize = titleSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BODY
            textSize = titleSize * 0.84f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }

        val textW = (width - pad * 2f).toInt().coerceAtLeast(1)
        val layouts = buildList {
            caption.header?.takeIf { it.isNotBlank() }?.let { add(buildLayout(it, headerPaint, textW)) }
            caption.title?.takeIf { it.isNotBlank() }?.let { add(buildLayout(it, titlePaint, textW)) }
            caption.subtitle?.takeIf { it.isNotBlank() }?.let { add(buildLayout(it, bodyPaint, textW)) }
        }
        if (layouts.isEmpty()) return null

        val gap = (titleSize * 0.26f).toInt().coerceAtLeast(4)
        val accentH = (titleSize * 0.10f).toInt().coerceAtLeast(3)
        val padPx = pad.toInt()
        val stripH = accentH + padPx + layouts.sumOf { it.height } + gap * (layouts.size - 1) + padPx

        val out = Bitmap.createBitmap(width, photo.height + stripH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(photo, 0f, 0f, null)

        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT }
        canvas.drawRect(
            0f,
            photo.height.toFloat(),
            width.toFloat(),
            (photo.height + accentH).toFloat(),
            accentPaint,
        )

        var y = (photo.height + accentH + padPx).toFloat()
        layouts.forEachIndexed { index, layout ->
            if (index > 0) y += gap
            canvas.save()
            canvas.translate(pad, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height
        }

        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        // Старые подписанные копии не копим: они нужны только на время отправки
        dir.listFiles()?.forEach { runCatching { it.delete() } }
        val target = File(dir, "doc_with_caption_${System.currentTimeMillis()}.jpg")
        val written = runCatching {
            FileOutputStream(target).use { stream ->
                out.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)
            }
        }.getOrDefault(false)

        if (photo !== decoded) photo.recycle()
        decoded.recycle()
        out.recycle()

        if (!written || target.length() <= 0L) {
            runCatching { target.delete() }
            return null
        }
        target
    }.getOrNull()

    private fun buildLayout(text: String, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1f)
            .build()
}
