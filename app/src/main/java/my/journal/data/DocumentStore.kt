package my.journal.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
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
 * При сохранении фото сжимается до 2048 px по длинной стороне (JPEG, качество 88):
 * размер падает в разы, а текст на накладной остаётся читаемым.
 */
object DocumentStore {

    private const val DIR_NAME = "documents"
    private const val MAX_SIDE = 2048
    private const val JPEG_QUALITY = 88

    fun directory(context: Context): File = File(context.filesDir, DIR_NAME).apply { mkdirs() }

    fun fileFor(context: Context, name: String): File = File(directory(context), name)

    fun exists(context: Context, name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        return fileFor(context, name).isFile
    }

    /** Сохраняет выбранное изображение и возвращает имя файла (null — если не получилось). */
    fun saveFromUri(context: Context, uri: Uri): String? = runCatching {
        val resolver = context.contentResolver

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2

        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)
            ?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: return null

        val scaled = scaleToMaxSide(decoded, MAX_SIDE)
        val oriented = applyExifRotation(context, uri, scaled)

        val name = "doc_${System.currentTimeMillis()}_${(1000..9999).random()}.jpg"
        val target = fileFor(context, name)
        FileOutputStream(target).use { out ->
            oriented.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        }
        name
    }.getOrNull()

    /** content:// ссылка для «Поделиться» (файл при этом остаётся приватным). */
    fun shareUri(context: Context, name: String): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.share", fileFor(context, name))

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

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
