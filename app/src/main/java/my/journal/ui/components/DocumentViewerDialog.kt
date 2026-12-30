package my.journal.ui.components

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import my.journal.R
import my.journal.data.DocumentCaption
import my.journal.data.DocumentStore
import my.journal.ui.theme.LocalUiScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Просмотр фотографии документа из записи: картинка на весь экран,
 * кнопка «поделиться» (иконка без текста) и закрытие.
 * В PNG-отчёт документ не попадает — он живёт только внутри приложения.
 */
@Composable
fun DocumentViewerDialog(
    documentName: String,
    onDismiss: () -> Unit,
    caption: DocumentCaption.Text? = null,
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val s = LocalUiScale.current
    val config = LocalConfiguration.current
    // Область снимка подстраивается под высоту экрана: в альбомной ориентации
    // и на низких экранах не выходит за пределы окна, а в портрете занимает место
    // пропорционально экрану, оставляя заголовок и подпись на виду.
    val screenH = config.screenHeightDp.coerceAtLeast(240)
    val imageMinH = (screenH * 0.28f).dp.coerceIn(120.dp, 220.dp)
    val imageMaxH = (screenH * 0.56f).dp.coerceIn(imageMinH, 620.dp)

    val bitmap = remember(documentName) {
        runCatching {
            BitmapFactory.decodeFile(DocumentStore.fileFor(context, documentName).absolutePath)
        }.getOrNull()
    }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    // Снимок появляется плавно: проявляется и чуть «наплывает» из меньшего размера
    val appear = remember { Animatable(0f) }
    LaunchedEffect(bitmap) {
        if (bitmap != null) {
            appear.snapTo(0f)
            appear.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = Spring.StiffnessLow,
                ),
            )
        }
    }

    AnimatedDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) { dismiss ->
        Surface(
            shape = RoundedCornerShape(s.dp(22f)),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = s.dp(8f))
                .padding(vertical = s.dp(6f))
                .widthIn(max = 900.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = s.dp(14f), end = s.dp(6f), top = s.dp(8f), bottom = s.dp(4f)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "ДОКУМЕНТ",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    // «Поделиться» — только иконка, без текста
                    IconButton(
                        onClick = {
                            haptics.tap()
                            val shareCaption = caption?.takeIf { !it.isBlank }
                            scope.launch {
                                // Подпись рисуется в фоне: снимок бывает крупным
                                val captioned = withContext(Dispatchers.IO) {
                                    if (shareCaption == null) {
                                        null
                                    } else {
                                        DocumentCaption.shareUri(context, documentName, shareCaption)
                                    }
                                }
                                runCatching {
                                    val uri = captioned ?: DocumentStore.shareUri(context, documentName)
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = if (captioned != null) "image/jpeg" else DocumentStore.mimeOf(documentName)
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        // Некоторые мессенджеры берут текст отдельно от картинки
                                        if (shareCaption != null) putExtra(Intent.EXTRA_TEXT, shareCaption.asPlainText())
                                        clipData = android.content.ClipData.newRawUri("Документ", uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(intent, "Поделиться документом"),
                                    )
                                }
                            }
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_share),
                            contentDescription = "Поделиться документом",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(s.dp(22f)),
                        )
                    }
                    IconButton(
                        onClick = {
                            haptics.tap()
                            dismiss()
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = "Закрыть",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(s.dp(20f)),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = imageMinH, max = imageMaxH)
                        .background(Color.Black.copy(alpha = 0.92f))
                        .clip(RoundedCornerShape(s.dp(14f)))
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                offset = if (scale <= 1f) Offset.Zero else offset + pan
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Фото документа",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    // Жест масштабирования + плавное появление снимка
                                    scaleX = scale * (0.94f + 0.06f * appear.value)
                                    scaleY = scale * (0.94f + 0.06f * appear.value)
                                    translationX = offset.x
                                    translationY = offset.y
                                    alpha = appear.value
                                },
                        )
                    } else {
                        Text(
                            text = "Документ не найден",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.8f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(s.dp(6f)))

                // Подпись, которая уйдёт под фото при отправке — видно заранее
                val shownCaption = caption?.takeIf { !it.isBlank }
                if (shownCaption != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = s.dp(14f), vertical = s.dp(2f)),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        shownCaption.header?.takeIf { it.isNotBlank() }?.let { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                        shownCaption.title?.takeIf { it.isNotBlank() }?.let { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                            )
                        }
                        shownCaption.subtitle?.takeIf { it.isNotBlank() }?.let { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                            )
                        }
                    }
                }

                Text(
                    text = if (shownCaption != null) {
                        "Подпись добавляется под фото при отправке — в PNG-отчёт не попадает"
                    } else {
                        "Только для просмотра в приложении — в PNG-отчёт не попадает"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = s.dp(10f)),
                )
            }
        }
    }
}

/**
 * Кнопка «ДОБАВИТЬ ДОКУМЕНТ» в шапке окна записи: иконка камеры/фото с плюсом.
 */
@Composable
fun DocumentButton(
    hasDocument: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalUiScale.current
    val haptics = rememberHaptics()
    Surface(
        shape = CircleShape,
        color = if (hasDocument) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        border = BorderStroke(
            1.dp,
            if (hasDocument) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = modifier.size(s.dp(40f)),
    ) {
        IconButton(
            onClick = {
                haptics.tap()
                onClick()
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            Icon(
                painter = painterResource(
                    if (hasDocument) R.drawable.ic_document else R.drawable.ic_document_add,
                ),
                contentDescription = if (hasDocument) {
                    "Документ прикреплён — открыть"
                } else {
                    "Добавить документ"
                },
                tint = if (hasDocument) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(s.dp(20f)),
            )
        }
    }
}
