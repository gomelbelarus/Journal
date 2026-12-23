package my.journal.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import my.journal.BuildConfig
import my.journal.R
import my.journal.ui.theme.LocalUiScale

/**
 * Окно «О ПРИЛОЖЕНИИ» (по оформлению Grafik, без кнопки «ПОДДЕРЖАТЬ ПРОЕКТ»):
 * - заголовок «О ПРИЛОЖЕНИИ»
 * - анимированная аватарка (dev_avatar_body.webp + вращающееся кольцо dev_avatar_ring.webp)
 * - «Alexey L», «РАЗРАБОТЧИК»
 * - «Журнал · <версия>»
 * - кнопка «ЗАКРЫТЬ»
 */
@Composable
fun GrafikAboutDialog(
    onDismiss: () -> Unit,
) {
    val haptics = rememberHaptics()
    val s = LocalUiScale.current

    val infiniteTransition = rememberInfiniteTransition(label = "about_anim")
    val ringRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "avatar_ring_rotation",
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(s.dp(28f)),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = s.dp(22f), vertical = s.dp(22f)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AutoScaledText(
                    text = "О ПРИЛОЖЕНИИ",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )

                Spacer(modifier = Modifier.height(s.dp(20f)))

                // Анимированная аватарка разработчика (из Grafik)
                Box(
                    modifier = Modifier.size(s.dp(128f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.dev_avatar_ring),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .size(s.dp(128f))
                            .graphicsLayer { rotationZ = ringRotation },
                    )
                    Image(
                        painter = painterResource(R.drawable.dev_avatar_body),
                        contentDescription = "Alexey L",
                        modifier = Modifier.size(s.dp(108f)),
                    )
                }

                Spacer(modifier = Modifier.height(s.dp(16f)))

                AutoScaledText(
                    text = "Alexey L",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )

                Spacer(modifier = Modifier.height(s.dp(4f)))

                AutoScaledText(
                    text = "РАЗРАБОТЧИК",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )

                Spacer(modifier = Modifier.height(s.dp(8f)))

                AutoScaledText(
                    text = "${stringResource(R.string.app_name)} · ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )

                Spacer(modifier = Modifier.height(s.dp(18f)))

                TextButton(
                    onClick = {
                        haptics.tap()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = s.dp(46f)),
                ) {
                    AutoScaledText(
                        text = "ЗАКРЫТЬ",
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
