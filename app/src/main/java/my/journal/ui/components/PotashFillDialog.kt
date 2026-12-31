package my.journal.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.journal.R
import my.journal.ui.theme.LocalUiScale
import java.io.File

/**
 * Окно «ЗАПОЛНЯЕМОСТЬ»: 3D-рендер чаши склада хлористого калия.
 *
 * Внутри проигрывается готовый рендер (`assets/potash_fill.mp4`, 820×630, 30 fps):
 * разворот камеры → заполнение чаши снизу вверх с набором процента → набор подписи →
 * 4-секундная пауза с пробегающим блеском. Видео зациклено и без звука.
 *
 * Раскладка адаптивная: кадр вписывается в свободное место (letterbox по чёрному),
 * в альбомной ориентации шапка и нижняя панель сжимаются, кнопка «ПОДЕЛИТЬСЯ»
 * остаётся в пределах экрана на любом разрешении и на складных телефонах.
 */
@Composable
fun PotashFillDialog(
    percentLabel: String,
    tonnesLabel: String,
    onDismiss: () -> Unit,
) {
    val s = LocalUiScale.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var shareBusy by remember { mutableStateOf(false) }
    var shareError by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = s.dp(if (s.isCompactHeight) 12f else 16f),
                        vertical = s.dp(if (s.isCompactHeight) 8f else 14f),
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
                    IconButton(onClick = onDismiss) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = "ЗАКРЫТЬ",
                            tint = Color.White,
                        )
                    }
                }

                // ——— сам рендер: вписываем кадр 820×630 в свободное место
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    val ratio = 820f / 630f
                    val wByHeight = maxHeight * ratio
                    val frameWidth = if (wByHeight < maxWidth) wByHeight else maxWidth
                    Box(
                        modifier = Modifier
                            .width(frameWidth)
                            .aspectRatio(ratio)
                            .clip(RoundedCornerShape(s.dp(14f)))
                            .background(Color.Black),
                    ) {
                        FillVideoPlayer(
                            modifier = Modifier.fillMaxSize(),
                            assetName = "potash_fill.mp4",
                        )
                    }
                }

                // ——— нижняя панель
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = s.dp(if (s.isCompactHeight) 6f else 12f)),
                    verticalArrangement = Arrangement.spacedBy(s.dp(6f)),
                ) {
                    if (tonnesLabel.isNotBlank()) {
                        Text(
                            text = "в чаше: $tonnesLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9DB2C6),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 1,
                        )
                    }
                    shareError?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFB4AB),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            if (shareBusy) return@FilledTonalButton
                            shareBusy = true
                            shareError = null
                            scope.launch {
                                val error = withContext(Dispatchers.IO) {
                                    runCatching { shareFillRender(context) }.exceptionOrNull()
                                }
                                shareBusy = false
                                if (error != null) {
                                    shareError = "Не удалось поделиться: ${error.message ?: "ошибка"}"
                                }
                            }
                        },
                        enabled = !shareBusy,
                        shape = RoundedCornerShape(s.dp(16f)),
                        contentPadding = PaddingValues(horizontal = s.dp(12f), vertical = s.dp(6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = s.dp(46f)),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_share),
                            contentDescription = null,
                            modifier = Modifier.size(s.dp(18f)),
                        )
                        Spacer(modifier = Modifier.width(s.dp(8f)))
                        AutoScaledText(
                            text = if (shareBusy) "ГОТОВИМ ФАЙЛЫ…" else "ПОДЕЛИТЬСЯ",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/** Проигрыватель рендера: mp4 из assets, зациклен, без звука. */
@Composable
private fun FillVideoPlayer(
    assetName: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var videoView by remember { mutableStateOf<VideoView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                videoView?.stopPlayback()
            }
            videoView = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            VideoView(ctx).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                // Uri на assets VideoView не понимает — один раз копируем в кеш
                runCatching {
                    val cached = assetToCache(ctx, assetName)
                    setVideoPath(cached.absolutePath)
                    setOnPreparedListener { mp ->
                        mp.isLooping = true
                        mp.setVolume(0f, 0f)
                        start()
                    }
                }
                videoView = this
            }
        },
        update = { view -> videoView = view },
    )
}

/** Копирует рендер из assets в кеш приложения (для проигрывания и шаринга). */
private fun assetToCache(context: Context, assetName: String): File {
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    val file = File(dir, assetName)
    val fresh = !file.exists() || file.length() == 0L
    if (fresh) {
        context.assets.open(assetName).use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
    }
    return file
}

/**
 * Делится рендером: mp4 + gif. Оба файла кладутся в кеш и отдаются через FileProvider,
 * поэтому приложению не нужны разрешения на медиа и хранилище.
 */
private fun shareFillRender(context: Context) {
    val files = listOf("potash_fill.mp4", "potash_fill.gif").map { assetToCache(context, it) }
    val uris: List<Uri> = files.map {
        FileProvider.getUriForFile(context, "${context.packageName}.share", it)
    }
    val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "*/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        putExtra(Intent.EXTRA_SUBJECT, "Заполняемость склада хлористого калия")
        putExtra(Intent.EXTRA_TEXT, "3D-рендер заполняемости склада хлористого калия на конец смены")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(intent, "Поделиться рендером").apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}
