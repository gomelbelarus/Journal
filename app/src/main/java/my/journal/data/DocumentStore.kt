package my.journal.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.os.Build
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Фотографии документов (например ТТН) к записям журнала.
 *
 * Файлы лежат во внутренней памяти приложения — `filesDir/documents`, поэтому:
 *  - они не видны в галерее (нет ни MediaStore, ни общей папки);
 *  - не удаляются при чистке кэша и переживают перенос записи в архив;
 *  - не попадают в PNG-отчёт — документ открывается только внутри приложения.
 *
 * При сохранении фото сжимается до 3072 px по длинной стороне и кодируется в WebP
 * (сжатие с потерями, качество 90). 3072 px — это ~10 px на миллиметр листа A4, поэтому
 * при увеличении в просмотрщике читаются даже мелкие цифры накладной. Файл при этом
 * втрое легче исходного JPEG. Старые файлы .jpg тоже читаются.
 */
object DocumentStore {

    private const val DIR_NAME = "documents"
    private const val MAX_SIDE = 3072
    private const val WEBP_QUALITY = 90
    private const val EXTENSION = "webp"
    private val DOC_NAME_REGEX = Regex("\"doc\"\\s*:\\s*\"([^\"]+)\"")

    fun directory(context: Context): File = File(context.filesDir, DIR_NAME).apply { mkdirs() }

    fun fileFor(context: Context, name: String): File = File(directory(context), name)

    fun exists(context: Context, name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        return fileFor(context, name).isFile
    }

    /**
     * Сохраняет выбранное изображение и возвращает имя файла (null — если не получилось).
     *
     * Источник может быть любым, что даёт системный выбор фото: HEIC/HEIF (iPhone),
     * PNG, JPEG, WebP, GIF, BMP. На выходе всегда один и тот же формат — WebP
     * с потерями, длинная сторона не больше 2048 px.
     *
     * Порядок декодирования: сначала ImageDecoder (сам разворачивает снимок по EXIF/HEIF
     * и надёжно читает HEIC, в том числе 10-битный HDR), затем BitmapFactory с ручным
     * поворотом по EXIF — на случай форматов, которые ImageDecoder не принял.
     */
    fun saveFromUri(context: Context, uri: Uri): String? = runCatching {
        val bitmap = decodeBitmap(context, uri, MAX_SIDE) ?: return null
        val scaled = scaleToMaxSide(bitmap, MAX_SIDE)

        val name = "doc_${System.currentTimeMillis()}_${(1000..9999).random()}.$EXTENSION"
        val target = fileFor(context, name)
        val written = runCatching {
            FileOutputStream(target).use { out ->
                scaled.compress(Bitmap.CompressFormat.WEBP_LOSSY, WEBP_QUALITY, out)
            }
        }.getOrDefault(false)
        if (scaled !== bitmap) scaled.recycle()

        if (!written || target.length() <= 0L) {
            runCatching { target.delete() }
            return null
        }
        name
    }.getOrNull()

    /** Декодирует выбранное изображение в ARGB-битмап, уменьшая его по дороге. */
    private fun decodeBitmap(context: Context, uri: Uri, maxSide: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val modern = runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    // Программный битмап нужен для сжатия в WebP (аппаратный не сжимается)
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    decoder.memorySizePolicy = ImageDecoder.MEMORY_POLICY_LOW_RAM
                    val longest = maxOf(info.size.width, info.size.height)
                    if (longest > maxSide) {
                        val ratio = maxSide.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * ratio).toInt().coerceAtLeast(1),
                            (info.size.height * ratio).toInt().coerceAtLeast(1),
                        )
                    }
                }
            }.getOrNull()
            if (modern != null) return modern
        }

        // Запасной путь: BitmapFactory + поворот по EXIF
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2

        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)
            ?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: return null
        return applyExifRotation(context, uri, decoded)
    }

    /** content:// ссылка для «Поделиться» (файл при этом остаётся приватным). */
    fun shareUri(context: Context, name: String): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.share", fileFor(context, name))

    /** MIME-тип документа — по расширению файла (новые фото в WebP, старые в JPEG). */
    fun mimeOf(name: String): String =
        when (name.substringAfterLast('.', "").lowercase()) {
            "webp" -> "image/webp"
            "png" -> "image/png"
            else -> "image/jpeg"
        }

    /** Имена документов, на которые ссылается текст payload'ов (записи и архивные журналы). */
    fun namesInPayload(text: String): List<String> =
        DOC_NAME_REGEX.findAll(text).map { it.groupValues[1] }.distinct().toList()

    /** Копирует документ из внешнего потока (импорт резервной копии). */
    fun writeFrom(context: Context, name: String, input: java.io.InputStream): Boolean = runCatching {
        val target = fileFor(context, name.substringAfterLast('/'))
        FileOutputStream(target).use { out -> input.copyTo(out) }
        true
    }.getOrDefault(false)

    fun delete(context: Context, name: String?) {
        if (name.isNullOrBlank()) return
        runCatching { fileFor(context, name).delete() }
    }

    /**
     * Удаляет документы, на которые больше не ссылается ни одна запись (журнал или архив).
     * [referencedText] — склеенные payloadJson всех записей и архивных журналов.
     * Свежие файлы (моложе минуты) не трогаем: запись могла ещё не сохраниться.
     */
    fun pruneUnused(context: Context, referencedText: String, nowMs: Long = System.currentTimeMillis()) {
        val files = directory(context).listFiles() ?: return
        for (file in files) {
            if (!file.isFile) continue
            if (referencedText.contains(file.name)) continue
            if (nowMs - file.lastModified() < 60_000L) continue
            runCatching { file.delete() }
        }
    }

    private fun scaleToMaxSide(bitmap: Bitmap, maxSide: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxSide) return bitmap
        val ratio = maxSide.toFloat() / longest.toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }

    private fun applyExifRotation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
