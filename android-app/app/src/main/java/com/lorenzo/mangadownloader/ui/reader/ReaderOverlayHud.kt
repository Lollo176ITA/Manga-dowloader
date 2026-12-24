package com.lorenzo.mangadownloader.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.DEFAULT_READER_PAGE_SPACING_DP
import com.lorenzo.mangadownloader.data.model.ReaderChapter
import com.lorenzo.mangadownloader.data.model.ReadingMode
import com.lorenzo.mangadownloader.ui.components.FittingLabelPadding
import com.lorenzo.mangadownloader.ui.components.FittingLabels
import com.lorenzo.mangadownloader.ui.theme.AnimationLevel
import com.lorenzo.mangadownloader.ui.theme.LocalAnimationLevel
import kotlin.math.roundToInt

private val ReaderSpacingOptions = listOf(
    0 to R.string.reader_spacing_zero,
    4 to R.string.reader_spacing_small,
    DEFAULT_READER_PAGE_SPACING_DP to R.string.reader_spacing_medium,
    16 to R.string.reader_spacing_large,
)

/** Icona dei pulsanti del pannello più il distacco dal testo. */
private val PanelIconSpace = 21.dp
private val PanelPillGap = 8.dp
private val PanelTogglePadding = PaddingValues(horizontal = FittingLabelPadding, vertical = 10.dp)

private data class ReadingModeOption(
    val mode: ReadingMode,
    val icon: ImageVector,
)

@Composable
internal fun ReaderTopFloatingBar(
    visible: Boolean,
    seriesTitle: String?,
    chapterTitle: String,
    onBack: () -> Unit,
    onSaveStreamingChapter: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val fullMotion = LocalAnimationLevel.current == AnimationLevel.FULL
    AnimatedVisibility(
        visible = visible,
        enter = if (fullMotion) {
            fadeIn(tween(180)) + slideInVertically { -it / 2 }
        } else {
            fadeIn(tween(150))
        },
        exit = if (fullMotion) {
            fadeOut(tween(160)) + slideOutVertically { -it / 2 }
        } else {
            fadeOut(tween(150))
        },
        modifier = modifier,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(128.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.5f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalIconButton(
                    onClick = onBack,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.common_back),
                    )
                }

                val subtitle = seriesTitle?.takeIf { it.isNotBlank() && it != chapterTitle }
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 2.dp,
                    shadowElevation = 4.dp,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        if (subtitle != null) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = chapterTitle.ifBlank { stringResource(R.string.reader_title_fallback) },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (onSaveStreamingChapter != null) {
                    FilledTonalIconButton(
                        onClick = onSaveStreamingChapter,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = stringResource(R.string.reader_save_chapter),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReaderBottomHud(
    controlsVisible: Boolean,
    settingsExpanded: Boolean,
    currentPageIndex: Int,
    pageCount: Int,
    previousChapter: ReaderChapter?,
    nextChapter: ReaderChapter?,
    readingMode: ReadingMode,
    spreadPageMode: SpreadPageMode,
    readerBrightnessEnabled: Boolean,
    readerBrightness: Float,
    readerPageSpacingDp: Int,
    doubleTapZoomEnabled: Boolean,
    keepScreenOnEnabled: Boolean,
    allowLandscapeRotation: Boolean,
    settingsToggleModifier: Modifier,
    onOpenPrevious: () -> Unit,
    onOpenNext: () -> Unit,
    onScrubPage: (Int) -> Unit,
    onToggleSettings: () -> Unit,
    onSelectReadingMode: (ReadingMode) -> Unit,
    onSelectSpreadPageMode: (SpreadPageMode) -> Unit,
    onReaderBrightnessChange: (Float) -> Unit,
    onReaderBrightnessChangeFinished: () -> Unit,
    onSelectReaderPageSpacing: (Int) -> Unit,
    onToggleDoubleTapZoom: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleAllowLandscapeRotation: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fullMotion = LocalAnimationLevel.current == AnimationLevel.FULL
    AnimatedVisibility(
        visible = controlsVisible,
        enter = if (fullMotion) {
            fadeIn(tween(180)) + slideInVertically { it / 2 }
        } else {
            fadeIn(tween(150))
        },
        exit = if (fullMotion) {
            fadeOut(tween(160)) + slideOutVertically { it / 2 }
        } else {
            fadeOut(tween(150))
        },
        modifier = modifier,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (settingsExpanded) 460.dp else 180.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = if (settingsExpanded) 0.65f else 0.48f),
                            ),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnimatedVisibility(
                    visible = settingsExpanded,
                    enter = if (fullMotion) {
                        fadeIn(tween(180)) + expandVertically(expandFrom = Alignment.Bottom)
                    } else {
                        fadeIn(tween(120))
                    },
                    exit = if (fullMotion) {
                        fadeOut(tween(140)) + shrinkVertically(shrinkTowards = Alignment.Bottom)
                    } else {
                        fadeOut(tween(120))
                    },
                ) {
                    IntegratedReaderSettingsPanel(
                        readingMode = readingMode,
                        spreadPageMode = spreadPageMode,
                        readerBrightnessEnabled = readerBrightnessEnabled,
                        readerBrightness = readerBrightness,
                        readerPageSpacingDp = readerPageSpacingDp,
                        doubleTapZoomEnabled = doubleTapZoomEnabled,
                        keepScreenOnEnabled = keepScreenOnEnabled,
                        allowLandscapeRotation = allowLandscapeRotation,
                        onSelectReadingMode = onSelectReadingMode,
                        onSelectSpreadPageMode = onSelectSpreadPageMode,
                        onReaderBrightnessChange = onReaderBrightnessChange,
                        onReaderBrightnessChangeFinished = onReaderBrightnessChangeFinished,
                        onSelectReaderPageSpacing = onSelectReaderPageSpacing,
                        onToggleDoubleTapZoom = onToggleDoubleTapZoom,
                        onToggleKeepScreenOn = onToggleKeepScreenOn,
                        onToggleAllowLandscapeRotation = onToggleAllowLandscapeRotation,
                    )
                }

                ReaderExpressiveBottomDock(
                    currentPageIndex = currentPageIndex,
                    pageCount = pageCount,
                    previousChapter = previousChapter,
                    nextChapter = nextChapter,
                    readingMode = readingMode,
                    settingsExpanded = settingsExpanded,
                    settingsToggleModifier = settingsToggleModifier,
                    onOpenPrevious = onOpenPrevious,
                    onOpenNext = onOpenNext,
                    onScrubPage = onScrubPage,
                    onToggleSettings = onToggleSettings,
                )
            }
        }
    }
}

@Composable
private fun ReaderExpressiveBottomDock(
    currentPageIndex: Int,
    pageCount: Int,
    previousChapter: ReaderChapter?,
    nextChapter: ReaderChapter?,
    readingMode: ReadingMode,
    settingsExpanded: Boolean,
    settingsToggleModifier: Modifier,
    onOpenPrevious: () -> Unit,
    onOpenNext: () -> Unit,
    onScrubPage: (Int) -> Unit,
    onToggleSettings: () -> Unit,
) {
    // Mentre l'utente trascina lo slider teniamo il flag locale: la lista/pager
    // salta al rilascio, evitando scatti continui frame per frame.
    val clampedCurrent = currentPageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    val maxSliderValue = (pageCount - 1).coerceAtLeast(1).toFloat()
    val scrubberState = remember(pageCount) {
        SliderState(
            value = clampedCurrent.toFloat(),
            trackRange = 0f..maxSliderValue,
        )
    }
    var isDraggingScrubber by remember(pageCount) { mutableStateOf(false) }
    LaunchedEffect(clampedCurrent, isDraggingScrubber) {
        if (!isDraggingScrubber) {
            scrubberState.value = clampedCurrent.toFloat()
        }
    }
    val displayPageIndex = if (isDraggingScrubber) {
        scrubberState.value.roundToInt().coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    } else {
        clampedCurrent
    }

    // Consuma i tap sull'area vuota del dock così non chiudono accidentalmente i controlli.
    val noopInteraction = remember { MutableInteractionSource() }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 4.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource = noopInteraction, indication = null) {},
    ) {
        // Una sola riga: capitolo precedente · pagina · scorrimento · successivo · impostazioni.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            FilledTonalIconButton(
                onClick = onOpenPrevious,
                enabled = previousChapter != null,
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.reader_previous_chapter),
                    modifier = Modifier.size(20.dp),
                )
            }

            if (pageCount > 0) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "${displayPageIndex + 1}/$pageCount",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            if (pageCount > 1) {
                val scrubberDirection = if (readingMode.isRightToLeft) {
                    LayoutDirection.Rtl
                } else {
                    LayoutDirection.Ltr
                }
                val scrubberDescription = stringResource(R.string.reader_page_scrubber)
                CompositionLocalProvider(LocalLayoutDirection provides scrubberDirection) {
                    Slider(
                        state = scrubberState,
                        onValueChange = { value ->
                            isDraggingScrubber = true
                            scrubberState.value = value
                        },
                        onValueChangeFinished = {
                            val target = scrubberState.value.roundToInt().coerceIn(0, pageCount - 1)
                            isDraggingScrubber = false
                            if (target != clampedCurrent) {
                                onScrubPage(target)
                            }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .semantics {
                                contentDescription = scrubberDescription
                            },
                    )
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            FilledTonalIconButton(
                onClick = onOpenNext,
                enabled = nextChapter != null,
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = stringResource(R.string.reader_next_chapter),
                    modifier = Modifier.size(20.dp),
                )
            }

            FilledIconToggleButton(
                checked = settingsExpanded,
                onCheckedChange = { onToggleSettings() },
                shape = if (settingsExpanded) RoundedCornerShape(14.dp) else CircleShape,
                colors = IconButtonDefaults.filledIconToggleButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = settingsToggleModifier,
            ) {
                Icon(
                    imageVector = if (settingsExpanded) Icons.Rounded.Close else Icons.Rounded.Tune,
                    contentDescription = if (settingsExpanded) {
                        stringResource(R.string.reader_close_settings)
                    } else {
                        stringResource(R.string.reader_settings)
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun IntegratedReaderSettingsPanel(
    readingMode: ReadingMode,
    spreadPageMode: SpreadPageMode,
    readerBrightnessEnabled: Boolean,
    readerBrightness: Float,
    readerPageSpacingDp: Int,
    doubleTapZoomEnabled: Boolean,
    keepScreenOnEnabled: Boolean,
    allowLandscapeRotation: Boolean,
    onSelectReadingMode: (ReadingMode) -> Unit,
    onSelectSpreadPageMode: (SpreadPageMode) -> Unit,
    onReaderBrightnessChange: (Float) -> Unit,
    onReaderBrightnessChangeFinished: () -> Unit,
    onSelectReaderPageSpacing: (Int) -> Unit,
    onToggleDoubleTapZoom: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleAllowLandscapeRotation: (Boolean) -> Unit,
) {
    val noopInteraction = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 6.dp,
        shadowElevation = 16.dp,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource = noopInteraction, indication = null) {},
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.reader_settings),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PanelSectionTitle(stringResource(R.string.reader_reading_mode), seriesOnly = true)
                val modeOptions = listOf(
                    ReadingModeOption(ReadingMode.VERTICAL, Icons.Rounded.SwapVert),
                    ReadingModeOption(ReadingMode.PAGED, Icons.Rounded.ViewAgenda),
                    ReadingModeOption(ReadingMode.PAGED_RTL, Icons.Rounded.ViewCarousel),
                )
                FittingLabels(
                    labels = modeOptions.map { stringResource(it.mode.shortLabelRes) },
                    style = MaterialTheme.typography.labelMedium,
                    iconSpace = PanelIconSpace,
                    gap = ButtonGroupDefaults.ConnectedSpaceBetween,
                ) { showIcons, labelStyle ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        modeOptions.forEachIndexed { index, option ->
                            val isSelected = option.mode == readingMode
                            ToggleButton(
                                checked = isSelected,
                                onCheckedChange = { if (!isSelected) onSelectReadingMode(option.mode) },
                                shapes = when (index) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    modeOptions.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                },
                                colors = panelToggleColors(),
                                contentPadding = PanelTogglePadding,
                                modifier = Modifier.weight(1f),
                            ) {
                                if (showIcons) {
                                    Icon(
                                        imageVector = option.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                }
                                Text(
                                    text = stringResource(option.mode.shortLabelRes),
                                    style = labelStyle,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PanelSectionTitle(stringResource(R.string.reader_double_pages), seriesOnly = true)
                FittingLabels(
                    labels = SpreadPageMode.entries.map { stringResource(it.shortLabelRes) },
                    style = MaterialTheme.typography.labelMedium,
                    iconSpace = PanelIconSpace,
                    gap = ButtonGroupDefaults.ConnectedSpaceBetween,
                ) { showIcons, labelStyle ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        SpreadPageMode.entries.forEachIndexed { index, mode ->
                            val isSelected = mode == spreadPageMode
                            ToggleButton(
                                checked = isSelected,
                                onCheckedChange = { if (!isSelected) onSelectSpreadPageMode(mode) },
                                shapes = when (index) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    SpreadPageMode.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                },
                                colors = panelToggleColors(),
                                contentPadding = PanelTogglePadding,
                                modifier = Modifier.weight(1f),
                            ) {
                                if (isSelected && showIcons) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = stringResource(mode.shortLabelRes),
                                    style = labelStyle,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            // Lo slider c'è solo se attivato in Impostazioni › Lettura: chi non scurisce le
            // pagine non se lo ritrova nel pannello.
            if (readerBrightnessEnabled) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val brightnessPercent = (readerBrightness.coerceIn(0f, 1f) * 100).roundToInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Brightness6,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        PanelSectionTitle(stringResource(R.string.reader_brightness))
                    }
                    Text(
                        text = if (brightnessPercent == 100) stringResource(R.string.reader_brightness_off) else "$brightnessPercent%",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                val brightnessState = remember {
                    SliderState(value = readerBrightness.coerceIn(0f, 1f))
                }
                LaunchedEffect(readerBrightness) {
                    val clamped = readerBrightness.coerceIn(0f, 1f)
                    if (kotlin.math.abs(brightnessState.value - clamped) > 0.005f) {
                        brightnessState.value = clamped
                    }
                }
                Slider(
                    state = brightnessState,
                    onValueChange = { value ->
                        brightnessState.value = value
                        onReaderBrightnessChange(value)
                    },
                    onValueChangeFinished = onReaderBrightnessChangeFinished,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PanelSectionTitle(stringResource(R.string.reader_page_spacing))
                FittingLabels(
                    labels = ReaderSpacingOptions.map { (_, labelRes) -> stringResource(labelRes) },
                    style = MaterialTheme.typography.labelMedium,
                    iconSpace = 0.dp,
                    gap = ButtonGroupDefaults.ConnectedSpaceBetween,
                ) { _, labelStyle ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        ReaderSpacingOptions.forEachIndexed { index, (dpValue, labelRes) ->
                            val isSelected = dpValue == readerPageSpacingDp
                            ToggleButton(
                                checked = isSelected,
                                onCheckedChange = { if (!isSelected) onSelectReaderPageSpacing(dpValue) },
                                shapes = when (index) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    ReaderSpacingOptions.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                },
                                colors = panelToggleColors(),
                                contentPadding = PanelTogglePadding,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = stringResource(labelRes),
                                    style = labelStyle,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            FittingLabels(
                labels = listOf(
                    stringResource(R.string.reader_double_tap),
                    stringResource(R.string.reader_screen_on),
                    stringResource(R.string.reader_rotation),
                ),
                style = MaterialTheme.typography.labelMedium,
                iconSpace = PanelIconSpace,
                gap = PanelPillGap,
            ) { showIcons, labelStyle ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PanelPillGap),
                ) {
                    QuickSettingPill(
                        label = stringResource(R.string.reader_double_tap),
                        labelStyle = labelStyle,
                        icon = Icons.Rounded.ZoomIn.takeIf { showIcons },
                        isSelected = doubleTapZoomEnabled,
                        onClick = { onToggleDoubleTapZoom(!doubleTapZoomEnabled) },
                        modifier = Modifier.weight(1f),
                    )
                    QuickSettingPill(
                        label = stringResource(R.string.reader_screen_on),
                        labelStyle = labelStyle,
                        icon = Icons.Rounded.ScreenLockPortrait.takeIf { showIcons },
                        isSelected = keepScreenOnEnabled,
                        onClick = { onToggleKeepScreenOn(!keepScreenOnEnabled) },
                        modifier = Modifier.weight(1f),
                    )
                    QuickSettingPill(
                        label = stringResource(R.string.reader_rotation),
                        labelStyle = labelStyle,
                        icon = Icons.Rounded.ScreenRotation.takeIf { showIcons },
                        isSelected = allowLandscapeRotation,
                        onClick = { onToggleAllowLandscapeRotation(!allowLandscapeRotation) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * Titolo di sezione del pannello. [seriesOnly] segnala le impostazioni ricordate per la
 * serie aperta (modalità e pagine doppie): le altre valgono per tutte le serie.
 */
@Composable
private fun PanelSectionTitle(text: String, seriesOnly: Boolean = false) {
    // Coi caratteri grandi l'etichetta va a capo intera, invece di spezzarsi accanto al titolo.
    FlowRow(
        itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (seriesOnly) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = stringResource(R.string.reader_series_only),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

/** Un solo colore di selezione per tutti i gruppi di scelta del pannello. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun panelToggleColors() = ToggleButtonDefaults.colors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
)

@Composable
private fun QuickSettingPill(
    label: String,
    labelStyle: TextStyle,
    icon: ImageVector?,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        checked = isSelected,
        onCheckedChange = { onClick() },
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = if (isSelected) {
            null
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        },
        modifier = modifier.semantics { role = Role.Switch },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = FittingLabelPadding, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = labelStyle,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Pillola espressiva "Torna a pagina X": compare sia con i controlli aperti (sopra al dock)
 * sia in fullscreen (in versione discreta semi-trasparente) quando l'utente risale di almeno
 * [ReaderResumeMinPagesBehind] pagine rispetto al punto più avanzato raggiunto.
 */
@Composable
internal fun ReaderResumePill(
    visible: Boolean,
    targetPageNumber: Int,
    icon: ImageVector,
    inFullscreen: Boolean,
    bottomPadding: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    mirrorIcon: Boolean = false,
) {
    val fullMotion = LocalAnimationLevel.current == AnimationLevel.FULL
    AnimatedVisibility(
        visible = visible,
        enter = if (fullMotion) {
            fadeIn(tween(180)) + slideInVertically { it / 2 }
        } else {
            fadeIn(tween(140))
        },
        exit = if (fullMotion) {
            fadeOut(tween(150)) + slideOutVertically { it / 2 }
        } else {
            fadeOut(tween(140))
        },
        modifier = modifier,
    ) {
        val containerColor = if (inFullscreen) {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.84f)
        } else {
            MaterialTheme.colorScheme.primaryContainer
        }
        val contentColor = if (inFullscreen) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        }
        val description = stringResource(R.string.reader_back_to_page, targetPageNumber)
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(20.dp),
            color = containerColor,
            contentColor = contentColor,
            tonalElevation = if (inFullscreen) 2.dp else 4.dp,
            shadowElevation = if (inFullscreen) 4.dp else 8.dp,
            border = if (inFullscreen) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            } else {
                null
            },
            modifier = Modifier
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = bottomPadding)
                .semantics {
                    contentDescription = description
                },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { scaleX = if (mirrorIcon) -1f else 1f },
                )
                Text(
                    text = stringResource(R.string.reader_page_short, targetPageNumber),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}
