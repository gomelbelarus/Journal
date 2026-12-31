package my.journal.ui.components

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File

/**
 * Собирает MP4 из кадров рендера средствами самой системы (MediaCodec + MediaMuxer),
 * без сторонних библиотек и без новых разрешений.
 *
 * Кадры приходят как ARGB-пиксели (то, что нарисовал Compose), кодировщик получает их
 * в YUV420 и пишет H.264 в контейнер MP4 во временную папку приложения.
 */
internal class Mp4FrameEncoder(
    private val file: File,
    private val width: Int,
    private val height: Int,
    private val fps: Int = FRAMES_PER_SECOND,
    bitRate: Int = (width * height * fps * 0.15f).toInt().coerceIn(1_000_000, 6_000_000),
) {
    companion object {
        const val FRAMES_PER_SECOND = 15
        const val FRAME_COUNT = 165
        private const val MIME = MediaFormat.MIMETYPE_VIDEO_AVC
    }

    private val codec: MediaCodec = MediaCodec.createEncoderByType(MIME)
    private val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private val bufferInfo = MediaCodec.BufferInfo()
    private val i420 = ByteArray(width * height * 3 / 2)
    private var trackIndex = -1
    private var muxerStarted = false
    private var frameIndex = 0
    private var finished = false

    init {
        val format = MediaFormat.createVideoFormat(MIME, width, height).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible,
            )
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
    }

    /** Добавляет один кадр: пиксели построчно, длина width * height. */
    fun addFrame(argb: IntArray) {
        if (finished) return
        val ptsUs = frameIndex * 1_000_000L / fps
        frameIndex++

        var inputIndex = codec.dequeueInputBuffer(20_000L)
        var attempts = 0
        while (inputIndex < 0 && attempts < 3) {
            drain(endOfStream = false)
            inputIndex = codec.dequeueInputBuffer(20_000L)
            attempts++
        }
        if (inputIndex >= 0) {
            val image = runCatching { codec.getInputImage(inputIndex) }.getOrNull()
            if (image != null) {
                fillImage(image, argb)
            } else {
                val buffer = codec.getInputBuffer(inputIndex)
                if (buffer != null) {
                    FillVideoMath.toI420(argb, width, height, i420)
                    buffer.clear()
                    buffer.put(i420)
                }
            }
            codec.queueInputBuffer(inputIndex, 0, width * height * 3 / 2, ptsUs, 0)
        }
        drain(endOfStream = false)
    }

    /** Завершает поток и закрывает файл. */
    fun finish() {
        if (finished) return
        finished = true
        runCatching {
            val inputIndex = codec.dequeueInputBuffer(20_000L)
            if (inputIndex >= 0) {
                codec.queueInputBuffer(
                    inputIndex,
                    0,
                    0,
                    frameIndex * 1_000_000L / fps,
                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                )
            }
            drain(endOfStream = true)
        }
        runCatching { codec.stop() }
        runCatching { codec.release() }
        if (muxerStarted) runCatching { muxer.stop() }
        runCatching { muxer.release() }
    }

    private fun drain(endOfStream: Boolean) {
        while (true) {
            val outputIndex = codec.dequeueOutputBuffer(
                bufferInfo,
                if (endOfStream) 20_000L else 0L,
            )
            when {
                outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> return

                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                }

                outputIndex >= 0 -> {
                    val buffer = codec.getOutputBuffer(outputIndex)
                    val isConfig = bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (buffer != null && bufferInfo.size > 0 && !isConfig && muxerStarted) {
                        buffer.position(bufferInfo.offset)
                        buffer.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(trackIndex, buffer, bufferInfo)
                    }
                    codec.releaseOutputBuffer(outputIndex, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    /** Раскладывает кадр по плоскостям кодировщика с учётом их шага строк. */
    private fun fillImage(image: android.media.Image, argb: IntArray) {
        val planes = image.planes
        val yPlane = planes[0]
        val yBuffer = yPlane.buffer
        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride

        for (row in 0 until height) {
            val rowOffset = row * yRowStride
            val sourceRow = row * width
            for (col in 0 until width) {
                val color = argb[sourceRow + col]
                val r = (color shr 16) and 0xFF
                val g = (color shr 8) and 0xFF
                val b = color and 0xFF
                val y = ((77 * r + 150 * g + 29 * b) shr 8).toByte()
                yBuffer.put(rowOffset + col * yPixelStride, y)
            }
        }

        // U и V: в полупрозрачном (semi-planar) формате они чередуются в одной плоскости
        val interleaved = planes.size < 3
        val uPlane = planes[1]
        val vPlane = if (interleaved) planes[1] else planes[2]
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer
        val chromaWidth = width / 2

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
                        sumU += ((-43 * r - 85 * g + 128 * b) shr 8) + 128
                        sumV += ((128 * r - 107 * g - 21 * b) shr 8) + 128
                    }
                }
                val u = ((sumU + 2) / 4).toByte()
                val v = ((sumV + 2) / 4).toByte()
                val chromaRow = row / 2
                val chromaCol = col / 2
                val uOffset = chromaRow * uPlane.rowStride + chromaCol * uPlane.pixelStride
                uBuffer.put(uOffset, u)
                if (interleaved) {
                    vBuffer.put(uOffset + 1, v)
                } else {
                    val vOffset = chromaRow * vPlane.rowStride + chromaCol * vPlane.pixelStride
                    vBuffer.put(vOffset, v)
                }
            }
        }
    }
}
