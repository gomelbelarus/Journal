package my.journal.ui.components

/**
 * Перевод кадра рендера в YUV420 (I420) для кодировщика H.264.
 *
 * Чистая математика без Android-API: гоняется юнит-тестом в CI, поэтому видео
 * собирается из тех же пикселей, что видит пользователь.
 */
object FillVideoMath {

    /** Фаза кадра для записи: 0…1 за [frames] кадров, чтобы видео прошло весь цикл рендера. */
    fun phaseAt(index: Int, frames: Int): Float {
        if (frames <= 1) return 1f
        return (index.toFloat() / (frames - 1).toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Раскладывает ARGB-пиксели в I420: сначала яркость Y на весь кадр,
     * затем U и V в половинном разрешении (по 2×2 блока).
     *
     * @param argb пиксели построчно, длина не меньше width * height
     * @param out буфер размером width * height * 3 / 2
     */
    fun toI420(argb: IntArray, width: Int, height: Int, out: ByteArray) {
        require(width > 0 && height > 0) { "нулевой кадр" }
        require(width % 2 == 0 && height % 2 == 0) { "стороны кадра должны быть чётными" }
        require(argb.size >= width * height) { "мало пикселей во входном кадре" }
        require(out.size >= width * height * 3 / 2) { "мал буфер YUV" }

        val ySize = width * height
        val chromaWidth = width / 2
        var uIndex = ySize
        var vIndex = ySize + ySize / 4

        for (row in 0 until height step 2) {
            for (col in 0 until width step 2) {
                var sumU = 0
                var sumV = 0
                for (dy in 0..1) {
                    val base = (row + dy) * width + col
                    for (dx in 0..1) {
                        val color = argb[base + dx]
                        val r = (color shr 16) and 0xFF
                        val g = (color shr 8) and 0xFF
                        val b = color and 0xFF
                        val y = (77 * r + 150 * g + 29 * b + 128) shr 8
                        out[(row + dy) * width + col + dx] = y.toByte()
                        sumU += ((-43 * r - 85 * g + 128 * b) shr 8) + 128
                        sumV += ((128 * r - 107 * g - 21 * b) shr 8) + 128
                    }
                }
                val chromaIndex = (row / 2) * chromaWidth + col / 2
                out[uIndex + chromaIndex] = ((sumU + 2) / 4).toByte()
                out[vIndex + chromaIndex] = ((sumV + 2) / 4).toByte()
            }
        }
    }
}
