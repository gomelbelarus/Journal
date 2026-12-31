package my.journal.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.journal.R
import my.journal.model.ShiftSchedule
import my.journal.ui.theme.LocalUiScale

/**
 * Окно 3D-рендера заполняемости склада хлористого калия.
 *
 * Рисуется не отдельным системным dialog-окном, а поверх содержимого приложения: так вёрстка
 * живёт в тех же insets, что и экраны, и кнопка «Поделиться» не может уехать под системную панель.
 */
object FillOverlayState {
    var visible by mutableStateOf(false)
        private set
    var percentLabel by mutableStateOf("")
        private set
    var tonnesLabel by mutableStateOf("")
        private set

    private var onDismissCallback: (() -> Unit)? = null

    fun show(percentLabel: String, tonnesLabel: String, onDismiss: () -> Unit) {
        this.percentLabel = percentLabel
        this.tonnesLabel = tonnesLabel
        onDismissCallback = onDismiss
        visible = true
    }

    fun requestClose() {
        val callback = onDismissCallback
        onDismissCallback = null
        visible = false
        callback?.invoke()
    }

    fun closeSilently() {
        onDismissCallback = null
        visible = false
    }
}

/**
 * Точка входа для экранов: пока composable в дереве — окно открыто.
 * Вызывается из главного экрана, архива и раздела записей.
 */
@Composable
fun PotashFillDialog(
    percentLabel: String,
    tonnesLabel: String,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(percentLabel, tonnesLabel) {
        FillOverlayState.show(percentLabel, tonnesLabel, onDismiss)
    }
    DisposableEffect(Unit) {
        onDispose { FillOverlayState.closeSilently() }
    }
}

/** Хост окна: рисуется в корне приложения, выше всех экранов. */
@Composable
fun FillOverlayHost() {
    val visible = FillOverlayState.visible
    BackHandler(enabled = visible) { FillOverlayState.requestClose() }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180, easing = FastOutSlowInEasing)),
    ) {
        FillOverlayContent(
            percentLabel = FillOverlayState.percentLabel,
            tonnesLabel = FillOverlayState.tonnesLabel,
            onClose = { FillOverlayState.requestClose() },
        )
    }
}

@Composable
private fun FillOverlayContent(
    percentLabel: String,
    tonnesLabel: String,
    onClose: () -> Unit,
) {
    val s = LocalUiScale.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var shareBusy by remember { mutableStateOf(false) }
    var shareError by remember { mutableStateOf<String?>(null) }
    // пока идёт запись видео, рендер рисуется по заданной фазе кадра
    var recordPhase by remember { mutableStateOf<Float?>(null) }
    var progress by remember { mutableStateOf(0f) }

    // Живой рендер рисуется по фактическим данным, поэтому числа в окне и в журнале совпадают
    val renderPercent = remember(percentLabel) {
        percentLabel.filter { it.isDigit() }.toFloatOrNull()?.div(100f) ?: 0f
    }
    val shiftLine = remember {
        val info = ShiftSchedule.currentShift()
        "${info.shiftTitle} · ${info.dateLabel}"
    }
    val renderLayer = rememberGraphicsLayer()

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(10f)
            // пока окно открыто, нажатия не проваливаются на экран под ним
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Main).changes.forEach { it.consume() }
                    }
                }
            },
        color = Color.Black,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(
                    horizontal = s.dp(if (s.isCompactHeight) 12f else 16f),
                    vertical = s.dp(if (s.isCompactHeight) 6f else 10f),
                ),
        ) {
            // ——— шапка: название, процент, закрыть
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ЗАПОЛНЯЕМОСТЬ СКЛАДА",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                    )
                    Text(
                        text = "хлористый калий · на конец смены",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF9DB2C6),
                        maxLines = 1,
                    )
                }
                if (percentLabel.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0E1B26),
                        border = BorderStroke(1.dp, Color(0xFF1C7896)),
                    ) {
                        Box(
                            modifier = Modifier.padding(
                                horizontal = s.dp(12f),
                                vertical = s.dp(6f),
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = percentLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF3CE2FF),
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(s.dp(6f)))
                }
                IconButton(onClick = onClose) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "ЗАКРЫТЬ",
                        tint = Color.White,
                    )
                }
            }

            // ——— сам рендер: занимает всё свободное место, чаша масштабируется сама
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = s.dp(4f))
                    .clip(RoundedCornerShape(s.dp(14f)))
                    .background(Color.Black)
                    .drawWithContent {
                        // Кадр рендера снимаем в слой — из него «Поделиться» делает PNG
                        renderLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(renderLayer)
                    },
            ) {
                WarehouseFillRender(
                    percent = renderPercent,
                    tonnesLabel = tonnesLabel,
                    shiftLine = shiftLine,
                    modifier = Modifier.fillMaxSize(),
                    phaseOverride = recordPhase,
                )
            }

            // ——— «Поделиться»: отдельная строка в общем потоке, всегда в кадре
            shareError?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFFB4AB),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = s.dp(4f)),
                )
            }
            FilledTonalButton(
                onClick = {
                    if (shareBusy) return@FilledTonalButton
                    shareBusy = true
                    shareError = null
                    progress = 0f
                    scope.launch {
                        val recorded = runCatching {
                            recordRenderVideo(
                                renderLayer = renderLayer,
                                context = context,
                                setPhase = { phase -> recordPhase = phase },
                                onProgress = { value -> progress = value },
                            )
                        }
                        recordPhase = null
                        progress = 0f
                        if (recorded.isSuccess) {
                            shareFillVideo(context, recorded.getOrThrow())
                        } else {
                            // кодировщик недоступен на устройстве — не оставляем без файла
                            val fallback = runCatching {
                                val bitmap = renderLayer.toImageBitmap().asAndroidBitmap()
                                val file = withContext(Dispatchers.IO) { writePng(context, bitmap) }
                                shareFillImage(context, file)
                            }
                            fallback.exceptionOrNull()?.let { error ->
                                val reason = error.message ?: "ошибка"
                                shareError = "Не удалось поделиться: " + reason
                            }
                        }
                        shareBusy = false
                    }
                },
                enabled = !shareBusy,
                shape = RoundedCornerShape(s.dp(16f)),
                contentPadding = PaddingValues(horizontal = s.dp(12f), vertical = s.dp(6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = s.dp(2f), bottom = s.dp(2f))
                    .heightIn(min = s.dp(48f)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_share),
                    contentDescription = null,
                    modifier = Modifier.size(s.dp(18f)),
                )
                Spacer(modifier = Modifier.width(s.dp(8f)))
                AutoScaledText(
                    text = if (shareBusy) "ГОТОВИМ ВИДЕО " + (progress * 100).toInt() + "%" else "ПОДЕЛИТЬСЯ",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Записывает видео рендера: кадр за кадром просит Compose нарисовать нужную фазу
 * и отдаёт пиксели кодировщику. В итоге получается MP4 со всей анимацией:
 * наклон камеры, набор уровня, счётчик процентов, подпись и блик.
 */
private suspend fun recordRenderVideo(
    renderLayer: GraphicsLayer,
    context: Context,
    setPhase: (Float?) -> Unit,
    onProgress: (Float) -> Unit,
): File {
    val layerWidth = renderLayer.size.width
    val layerHeight = renderLayer.size.height
    require(layerWidth >= 32 && layerHeight >= 32) { "рендер ещё не отрисован" }

    // видео не тяжелее 560 px по ширине: текст остаётся читаемым, файл — лёгким
    val scale = minOf(1f, 560f / layerWidth.toFloat())
    val width = ((layerWidth * scale).toInt() / 2 * 2).coerceAtLeast(32)
    val height = ((layerHeight * scale).toInt() / 2 * 2).coerceAtLeast(32)
    val frames = Mp4FrameEncoder.FRAME_COUNT

    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    val file = File(dir, "zapolnyaemost.mp4")

    val encoder = withContext(Dispatchers.Default) { Mp4FrameEncoder(file, width, height) }
    try {
        val pixels = IntArray(width * height)
        setPhase(0f)
        withFrameNanos { }
        withFrameNanos { }
        for (index in 0 until frames) {
            setPhase(FillVideoMath.phaseAt(index, frames))
            // два кадра ожидания: Compose успевает перерисовать кадр до снятия копии
            withFrameNanos { }
            withFrameNanos { }
            val captured = renderLayer.toImageBitmap().asAndroidBitmap()
            val readable = if (captured.config == Bitmap.Config.HARDWARE) {
                captured.copy(Bitmap.Config.ARGB_8888, false) ?: captured
            } else {
                captured
            }
            val scaled = if (readable.width == width && readable.height == height) {
                readable
            } else {
                Bitmap.createScaledBitmap(readable, width, height, true)
            }
            scaled.getPixels(pixels, 0, width, 0, 0, width, height)
            withContext(Dispatchers.Default) { encoder.addFrame(pixels) }
            onProgress((index + 1) / frames.toFloat())
        }
        withContext(Dispatchers.Default) { encoder.finish() }
    } catch (error: Throwable) {
        withContext(Dispatchers.Default) { runCatching { encoder.finish() } }
        throw error
    }
    return file
}

/** Открывает системное «Поделиться» с готовым видео рендера (MP4). */
private fun shareFillVideo(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "Заполняемость склада хлористого калия")
        putExtra(Intent.EXTRA_TEXT, "3D-рендер заполняемости склада хлористого калия на конец смены")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(intent, "Поделиться рендером").apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}

private fun writePng(context: Context, bitmap: Bitmap): File {
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    val file = File(dir, "zapolnyaemost.png")
    file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
    return file
}

/** Открывает системное «Поделиться» с готовой картинкой рендера. */
private fun shareFillImage(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "Заполняемость склада хлористого калия")
        putExtra(Intent.EXTRA_TEXT, "3D-рендер заполняемости склада хлористого калия на конец смены")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(intent, "Поделиться рендером").apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}
