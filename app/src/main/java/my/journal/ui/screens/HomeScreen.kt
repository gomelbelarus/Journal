package my.journal.ui.screens

import android.content.res.Configuration
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import my.journal.R
import my.journal.model.AppScreen
import my.journal.model.MainSections
import my.journal.ui.components.OpposingTrafficAnimation
import my.journal.ui.components.UpdateCheckNotice
import my.journal.ui.components.WavyProgressBar
import my.journal.update.UpdateController
import my.journal.update.UpdateState

@Composable
fun HomeScreen(
    animationsEnabled: Boolean,
    rightHandedLandscape: Boolean,
    onNavigate: (AppScreen) -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
        ) {
            val useTwoPane = isLandscape || maxWidth >= 600.dp
            val isCompactHeight = maxHeight < 460.dp
            val isExpandedTablet = maxWidth >= 840.dp

            if (useTwoPane) {
                LandscapeOrTabletLayout(
                    animationsEnabled = animationsEnabled,
                    rightHanded = rightHandedLandscape,
                    isCompactHeight = isCompactHeight,
                    isExpandedTablet = isExpandedTablet,
                    onNavigate = onNavigate,
                    onShare = onShare,
                )
            } else {
                PortraitPhoneLayout(
                    animationsEnabled = animationsEnabled,
                    onNavigate = onNavigate,
                    onShare = onShare,
                )
            }
        }
    }
}

@Composable
private fun PortraitPhoneLayout(
    animationsEnabled: Boolean,
    onNavigate: (AppScreen) -> Unit,
    onShare: () -> Unit,
) {
    val scrollState = rememberScrollState()
    val updateState by UpdateController.state.collectAsState()
    val checking = updateState is UpdateState.Checking

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Компактный заголовок приложения + «червяк» автопроверки обновлений (через 2 сек после запуска)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Start,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 16.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = checking,
                    modifier = Modifier.fillMaxWidth(),
                    enter = expandHorizontally(
                        spring(dampingRatio = 0.8f, stiffness = 300f),
                        expandFrom = Alignment.End,
                    ) + fadeIn(),
                    exit = shrinkHorizontally(shrinkTowards = Alignment.End) + fadeOut(),
                ) {
                    WavyProgressBar(progress = null)
                }
                UpdateCheckNotice(state = updateState)
            }
        }
        Text(
            text = stringResource(R.string.app_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 18.dp),
            textAlign = TextAlign.Start,
        )

        // Верхняя анимация: полувагоны и грузовые машины во встречных полосах (вид сверху)
        AnimationHeroCard(
            animationsEnabled = animationsEnabled,
            height = 176.dp,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Основной блок кнопок
        ButtonsStack(
            buttonMinHeight = 60.dp,
            spacing = 12.dp,
            onNavigate = onNavigate,
            onShare = onShare,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun LandscapeOrTabletLayout(
    animationsEnabled: Boolean,
    rightHanded: Boolean,
    isCompactHeight: Boolean,
    isExpandedTablet: Boolean,
    onNavigate: (AppScreen) -> Unit,
    onShare: () -> Unit,
) {
    val horizontalPad = if (isExpandedTablet) 32.dp else 20.dp
    val verticalPad = if (isCompactHeight) 10.dp else 20.dp
    val paneGap = if (isExpandedTablet) 36.dp else 20.dp
    val buttonHeight = if (isCompactHeight) 46.dp else 58.dp
    val buttonSpacing = if (isCompactHeight) 8.dp else 12.dp
    val animationHeight = if (isCompactHeight) 150.dp else 230.dp

    val brandPane: @Composable (Modifier) -> Unit = { paneMod ->
        val updateState by UpdateController.state.collectAsState()
        val checking = updateState is UpdateState.Checking

        Column(
            modifier = paneMod
                .fillMaxHeight()
                .padding(vertical = if (isCompactHeight) 4.dp else 12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimationHeroCard(
                animationsEnabled = animationsEnabled,
                height = animationHeight,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
            )
            Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 20.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.app_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 260.dp)
                    .heightIn(min = 20.dp)
                    .padding(top = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.animation.AnimatedVisibility(visible = checking, enter = fadeIn(), exit = fadeOut()) {
                    WavyProgressBar(progress = null)
                }
                UpdateCheckNotice(state = updateState, textAlign = TextAlign.Center)
            }
        }
    }

    val controlsPane: @Composable (Modifier) -> Unit = { paneMod ->
        Box(
            modifier = paneMod.fillMaxHeight(),
            contentAlignment = if (rightHanded) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = if (isExpandedTablet) 460.dp else 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
            ) {
                ButtonsStack(
                    buttonMinHeight = buttonHeight,
                    spacing = buttonSpacing,
                    onNavigate = onNavigate,
                    onShare = onShare,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = horizontalPad, vertical = verticalPad),
        horizontalArrangement = Arrangement.spacedBy(paneGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Для правши основные кнопки располагаются справа — в зоне удобного хвата
        if (rightHanded) {
            brandPane(Modifier.weight(0.46f))
            controlsPane(Modifier.weight(0.54f))
        } else {
            controlsPane(Modifier.weight(0.54f))
            brandPane(Modifier.weight(0.46f))
        }
    }
}

@Composable
private fun AnimationHeroCard(
    animationsEnabled: Boolean,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.height(height),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
    ) {
        OpposingTrafficAnimation(
            enabled = animationsEnabled,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun ButtonsStack(
    buttonMinHeight: Dp,
    spacing: Dp,
    onNavigate: (AppScreen) -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        MainSections.forEach { section ->
            SectionActionButton(
                label = stringResource(section.titleRes),
                iconRes = section.iconRes,
                minHeight = buttonMinHeight,
                onClick = { onNavigate(section.screen) },
            )
        }

        // Нижняя строка: 2 кнопки — слева «НАСТРОЙКИ», справа «ПОДЕЛИТЬСЯ»
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            UtilityActionButton(
                label = stringResource(R.string.btn_settings),
                iconRes = R.drawable.ic_settings,
                minHeight = (buttonMinHeight - 4.dp).coerceAtLeast(46.dp),
                onClick = { onNavigate(AppScreen.Settings) },
                modifier = Modifier.weight(1f),
            )
            UtilityActionButton(
                label = stringResource(R.string.btn_share),
                iconRes = R.drawable.ic_share,
                minHeight = (buttonMinHeight - 4.dp).coerceAtLeast(46.dp),
                onClick = onShare,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SectionActionButton(
    label: String,
    @DrawableRes iconRes: Int,
    minHeight: Dp,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight),
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun UtilityActionButton(
    label: String,
    @DrawableRes iconRes: Int,
    minHeight: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = minHeight),
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(19.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
