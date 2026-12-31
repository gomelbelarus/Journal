package my.journal

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import my.journal.report.ShiftReportGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * QR-код на PNG-отчёте должен вести на страницу приложения в GitHub.
 *
 * Тест кодирует ту же самую ссылку тем же QRCodeWriter с теми же подсказками,
 * что и отчёт, и декодирует картинку обратно — как это сделает телефон при сканировании.
 */
class QrLinkTest {

    @Test
    fun qrOnReportPointsToGithubPage() {
        val url = ShiftReportGenerator.APP_URL
        assertTrue("ссылка должна вести на github: $url", url.startsWith("https://github.com/"))
        assertTrue("ссылка на репозиторий приложения", url.contains("gomelbelarus/Journal"))

        val size = 112
        val matrix = QRCodeWriter().encode(
            url,
            BarcodeFormat.QR_CODE,
            size,
            size,
            mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.CHARACTER_SET to "UTF-8"),
        )
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                pixels[y * size + x] = if (matrix.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(size, size, pixels)))
        val decoded = MultiFormatReader().decode(bitmap).text

        assertEquals("в QR должен быть адрес GitHub", url, decoded)
        assertEquals("https://github.com/gomelbelarus/Journal", decoded)
    }
}
