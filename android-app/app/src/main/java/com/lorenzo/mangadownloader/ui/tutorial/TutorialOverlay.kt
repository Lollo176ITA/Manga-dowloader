package com.lorenzo.mangadownloader.ui.tutorial

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SwipeVertical
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.AppTab
import com.lorenzo.mangadownloader.app.MangaUiState
import com.lorenzo.mangadownloader.app.TutorialPhase
import com.lorenzo.mangadownloader.data.model.containsAny
import com.lorenzo.mangadownloader.data.model.identityKey
import com.lorenzo.mangadownloader.data.sources.MangaSourceCatalog
import com.lorenzo.mangadownloader.domain.series.SeriesIdentity
import com.lorenzo.mangadownloader.ui.components.icon
import io.luminos.BackPressBehavior
import io.luminos.CoachmarkConfig
import io.luminos.CoachmarkHost
import io.luminos.CoachmarkTarget
import io.luminos.ConnectorEndStyle
import io.luminos.ConnectorStyle
import io.luminos.CutoutShape
import io.luminos.HighlightAnimation
import io.luminos.ScrimTapBehavior
import io.luminos.TargetTapBehavior
import io.luminos.TooltipPosition
import io.luminos.coachmarkTarget
import io.luminos.rememberCoachmarkController
import kotlinx.coroutines.delay

enum class TutorialAnchor {
    SEARCH_TAB,
    FAVORITES_TAB,
    LIBRARY_TAB,
    SETTINGS,
    SEARCH_BAR,
    SEARCH_RESULT_FIRST,
    DETAIL_FAVORITE,
    DETAIL_DOWNLOAD,
    LIBRARY_SERIES_FIRST,
    DOWNLOADED_CHAPTER_FIRST,
    READER_FULLSCREEN,
}

val LocalTutorialAnchor = compositionLocalOf<(TutorialAnchor) -> Modifier> { { Modifier } }

@Composable
fun TutorialOverlay(
    state: MangaUiState,
    onFallbackCompleted: () -> Unit,
    onAdvancePhase: (from: TutorialPhase, to: TutorialPhase) -> Unit,
    onTargetTap: (TutorialAnchor) -> Unit,
    onFinish: (keepSample: Boolean) -> Unit,
    content: @Composable () -> Unit,
) {
    val phase = state.tutorialState.phase
    val resources = LocalResources.current
    val activeTarget = remember(phase, resources) { activeInteractiveTarget(phase, resources) }
    val isCoachmarkActive = activeTarget != null && shouldShowSpotlight(phase, state)
    val controller = rememberCoachmarkController()

    var handledTargetActionKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(phase) {
        handledTargetActionKey = null
    }

    fun handleTargetAction(targetId: String) {
        val target = activeTarget ?: return
        if (!target.handlesTargetTap || target.anchor.coachmarkId != targetId) return

        val actionKey = "${phase.name}:$targetId"
        if (handledTargetActionKey == actionKey) return
        handledTargetActionKey = actionKey
        onTargetTap(target.anchor)
    }

    LaunchedEffect(phase, isCoachmarkActive) {
        if (!isCoachmarkActive) {
            controller.dismiss()
            return@LaunchedEffect
        }
        val target = requireNotNull(activeTarget)

        // Give Compose one frame to publish the target bounds registered by Modifier.coachmarkTarget.
        delay(120)
        controller.show(target.toCoachmarkTarget())
    }

    val anchorRecorder: (TutorialAnchor) -> Modifier = remember(controller) {
        { anchor -> Modifier.coachmarkTarget(controller, anchor.coachmarkId) }
    }

    CoachmarkHost(
        controller = controller,
        config = CoachmarkConfig(
            scrimTapBehavior = ScrimTapBehavior.NONE,
            backPressBehavior = BackPressBehavior.DISMISS,
            showProgressIndicator = false,
            showTooltipCard = true,
            showSkipButton = false,
            highlightAnimation = HighlightAnimation.PULSE,
            tooltipCornerRadius = 20.dp,
            ctaMinHeight = 44.dp,
        ),
        onStepCompleted = { _, targetId ->
            handleTargetAction(targetId)
            val next = activeTarget?.advanceOnCompleted
            if (next != null) {
                onAdvancePhase(phase, next)
            }
        },
        onTargetTap = { targetId ->
            handleTargetAction(targetId)
        },
    ) {
        CompositionLocalProvider(LocalTutorialAnchor provides anchorRecorder) {
            content()
        }
    }

    InteractivePhaseObservers(state = state, onAdvancePhase = onAdvancePhase)

    // La fase Welcome è ora gestita da una card discreta nella Home ([HomeOnboardingCard]),
    // non più da un popup: qui non si mostra nulla per Welcome.
    if (phase == TutorialPhase.Preloading) {
        PreloadingTutorialDialog()
    }
    if (phase == TutorialPhase.Closing) {
        ClosingTutorialDialog(
            onKeep = { onFinish(true) },
            onDelete = { onFinish(false) },
        )
    }
    if (phase == TutorialPhase.FallbackClosing) {
        FallbackClosingTutorialDialog(onDismiss = onFallbackCompleted)
    }
}

private data class TutorialTargetContent(
    val anchor: TutorialAnchor,
    val title: String,
    val description: String,
    val ctaText: String,
    val shape: CutoutShape,
    val targetTapBehavior: TargetTapBehavior,
    val handlesTargetTap: Boolean,
    val advanceOnCompleted: TutorialPhase? = null,
)

private fun activeInteractiveTarget(phase: TutorialPhase, resources: Resources): TutorialTargetContent? {
    return when (phase) {
        TutorialPhase.AwaitingSearchBar -> TutorialTargetContent(
            anchor = TutorialAnchor.SEARCH_BAR,
            title = resources.getString(R.string.tutorial_search_title),
            description = resources.getString(R.string.tutorial_search_description),
            ctaText = resources.getString(R.string.tutorial_search_cta),
            shape = CutoutShape.RoundedRect(cornerRadius = 16.dp, padding = 8.dp),
            targetTapBehavior = TargetTapBehavior.PASS_THROUGH,
            handlesTargetTap = false,
            advanceOnCompleted = TutorialPhase.AwaitingResultTap,
        )
        TutorialPhase.AwaitingResultTap -> TutorialTargetContent(
            anchor = TutorialAnchor.SEARCH_RESULT_FIRST,
            title = resources.getString(R.string.tutorial_result_title),
            description = resources.getString(R.string.tutorial_result_description),
            ctaText = resources.getString(R.string.tutorial_open),
            shape = CutoutShape.RoundedRect(cornerRadius = 16.dp, padding = 6.dp),
            targetTapBehavior = TargetTapBehavior.BOTH,
            handlesTargetTap = true,
        )
        TutorialPhase.AwaitingFavorite -> TutorialTargetContent(
            anchor = TutorialAnchor.DETAIL_FAVORITE,
            title = resources.getString(R.string.tutorial_favorite_title),
            description = resources.getString(R.string.tutorial_favorite_description),
            ctaText = resources.getString(R.string.tutorial_favorite_cta),
            shape = CutoutShape.Circle(radiusPadding = 10.dp),
            targetTapBehavior = TargetTapBehavior.BOTH,
            handlesTargetTap = true,
        )
        TutorialPhase.AwaitingDownload -> TutorialTargetContent(
            anchor = TutorialAnchor.DETAIL_DOWNLOAD,
            title = resources.getString(R.string.tutorial_download_title),
            description = resources.getString(R.string.tutorial_download_description),
            ctaText = resources.getString(R.string.tutorial_download_cta),
            shape = CutoutShape.Circle(radiusPadding = 12.dp),
            targetTapBehavior = TargetTapBehavior.PASS_THROUGH,
            handlesTargetTap = false,
            advanceOnCompleted = TutorialPhase.AwaitingFavoritesTab,
        )
        TutorialPhase.AwaitingFavoritesTab -> TutorialTargetContent(
            anchor = TutorialAnchor.FAVORITES_TAB,
            title = resources.getString(R.string.common_favorites),
            description = resources.getString(R.string.tutorial_favorites_tab_description),
            ctaText = resources.getString(R.string.tutorial_favorites_tab_cta),
            shape = CutoutShape.RoundedRect(cornerRadius = 18.dp, padding = 6.dp),
            targetTapBehavior = TargetTapBehavior.BOTH,
            handlesTargetTap = true,
        )
        TutorialPhase.AwaitingLibraryTab -> TutorialTargetContent(
            anchor = TutorialAnchor.LIBRARY_TAB,
            title = resources.getString(R.string.common_library),
            description = resources.getString(R.string.tutorial_library_tab_description),
            ctaText = resources.getString(R.string.tutorial_library_tab_cta),
            shape = CutoutShape.RoundedRect(cornerRadius = 18.dp, padding = 6.dp),
            targetTapBehavior = TargetTapBehavior.BOTH,
            handlesTargetTap = true,
        )
        TutorialPhase.AwaitingSeriesTap -> TutorialTargetContent(
            anchor = TutorialAnchor.LIBRARY_SERIES_FIRST,
            title = resources.getString(R.string.tutorial_series_title),
            description = resources.getString(R.string.tutorial_series_description),
            ctaText = resources.getString(R.string.tutorial_open),
            shape = CutoutShape.RoundedRect(cornerRadius = 16.dp, padding = 6.dp),
            targetTapBehavior = TargetTapBehavior.BOTH,
            handlesTargetTap = true,
        )
        TutorialPhase.AwaitingChapterTap -> TutorialTargetContent(
            anchor = TutorialAnchor.DOWNLOADED_CHAPTER_FIRST,
            title = resources.getString(R.string.tutorial_chapter_title),
            description = resources.getString(R.string.tutorial_chapter_description),
            ctaText = resources.getString(R.string.tutorial_chapter_cta),
            shape = CutoutShape.RoundedRect(cornerRadius = 12.dp, padding = 6.dp),
            targetTapBehavior = TargetTapBehavior.BOTH,
            handlesTargetTap = true,
        )
        TutorialPhase.InReader -> TutorialTargetContent(
            anchor = TutorialAnchor.READER_FULLSCREEN,
            title = resources.getString(R.string.tutorial_reader_title),
            description = resources.getString(R.string.tutorial_reader_description),
            ctaText = resources.getString(R.string.tutorial_reader_cta),
            shape = CutoutShape.Circle(radiusPadding = 10.dp),
            targetTapBehavior = TargetTapBehavior.BOTH,
            handlesTargetTap = true,
        )
        TutorialPhase.AwaitingOverflow -> TutorialTargetContent(
            anchor = TutorialAnchor.SETTINGS,
            title = resources.getString(R.string.common_settings),
            description = resources.getString(R.string.tutorial_settings_description),
            ctaText = resources.getString(R.string.tutorial_settings_cta),
            shape = CutoutShape.Circle(radiusPadding = 10.dp),
            targetTapBehavior = TargetTapBehavior.PASS_THROUGH,
            handlesTargetTap = false,
            advanceOnCompleted = TutorialPhase.Closing,
        )
        TutorialPhase.FallbackShowcase -> TutorialTargetContent(
            anchor = TutorialAnchor.SEARCH_TAB,
            title = resources.getString(R.string.tutorial_fallback_title),
            description = resources.getString(R.string.tutorial_fallback_description),
            ctaText = resources.getString(R.string.common_close),
            shape = CutoutShape.RoundedRect(cornerRadius = 18.dp, padding = 6.dp),
            targetTapBehavior = TargetTapBehavior.PASS_THROUGH,
            handlesTargetTap = false,
            advanceOnCompleted = TutorialPhase.FallbackClosing,
        )
        else -> null
    }
}

private fun TutorialTargetContent.toCoachmarkTarget(): CoachmarkTarget {
    return CoachmarkTarget(
        id = anchor.coachmarkId,
        title = title,
        description = description,
        shape = shape,
        tooltipPosition = TooltipPosition.AUTO,
        connectorStyle = ConnectorStyle.AUTO,
        connectorEndStyle = ConnectorEndStyle.DOT,
        ctaText = ctaText,
        showProgressIndicator = false,
        highlightAnimation = HighlightAnimation.PULSE,
        targetTapBehavior = targetTapBehavior,
    )
}

private val TutorialAnchor.coachmarkId: String
    get() = name.lowercase()

private fun shouldShowSpotlight(phase: TutorialPhase, state: MangaUiState): Boolean {
    val onMainPager = state.selected == null &&
        !state.showSettings &&
        state.readerChapter == null &&
        state.selectedDownloadedSeries == null
    return when (phase) {
        TutorialPhase.AwaitingSearchBar ->
            onMainPager && state.currentTab == AppTab.SEARCH
        TutorialPhase.AwaitingResultTap ->
            onMainPager && state.currentTab == AppTab.SEARCH && state.results.isNotEmpty()
        TutorialPhase.AwaitingFavorite -> state.selected != null
        TutorialPhase.AwaitingDownload -> state.selected?.chapters?.isNotEmpty() == true
        TutorialPhase.AwaitingFavoritesTab -> onMainPager
        TutorialPhase.AwaitingLibraryTab -> onMainPager
        TutorialPhase.AwaitingSeriesTap ->
            onMainPager && state.currentTab == AppTab.LIBRARY && state.library.isNotEmpty()
        TutorialPhase.AwaitingChapterTap -> state.selectedDownloadedSeries != null
        TutorialPhase.InReader -> state.readerChapter != null
        TutorialPhase.AwaitingOverflow -> onMainPager
        TutorialPhase.FallbackShowcase -> onMainPager
        else -> false
    }
}

@Composable
private fun InteractivePhaseObservers(
    state: MangaUiState,
    onAdvancePhase: (from: TutorialPhase, to: TutorialPhase) -> Unit,
) {
    val phase = state.tutorialState.phase
    val sample = state.tutorialState.sample

    LaunchedEffect(phase, state.selected) {
        if (phase == TutorialPhase.AwaitingResultTap && state.selected != null) {
            onAdvancePhase(TutorialPhase.AwaitingResultTap, TutorialPhase.AwaitingFavorite)
        }
    }
    LaunchedEffect(phase, state.favoriteSeriesKeys, sample) {
        if (phase != TutorialPhase.AwaitingFavorite || sample == null) return@LaunchedEffect
        // Il preferito è la serie: si riconosce dalla chiave-titolo del campione, non dalla
        // fonte con cui il tutorial l'ha proposto.
        val matched = state.favoriteSeriesKeys.containsAny(
            SeriesIdentity.keyForTitle(sample.title),
            MangaSourceCatalog.identityKey(sample.sourceId, sample.mangaUrl),
        )
        if (matched) {
            onAdvancePhase(TutorialPhase.AwaitingFavorite, TutorialPhase.AwaitingDownload)
        }
    }
    LaunchedEffect(phase, state.currentTab, state.selected) {
        if (phase == TutorialPhase.AwaitingFavoritesTab &&
            state.currentTab == AppTab.FAVORITES &&
            state.selected == null
        ) {
            onAdvancePhase(TutorialPhase.AwaitingFavoritesTab, TutorialPhase.AwaitingLibraryTab)
        }
    }
    LaunchedEffect(phase, state.currentTab, state.selected) {
        if (phase == TutorialPhase.AwaitingLibraryTab &&
            state.currentTab == AppTab.LIBRARY &&
            state.selected == null
        ) {
            onAdvancePhase(TutorialPhase.AwaitingLibraryTab, TutorialPhase.AwaitingSeriesTap)
        }
    }
    LaunchedEffect(phase, state.selectedDownloadedSeries) {
        if (phase == TutorialPhase.AwaitingSeriesTap && state.selectedDownloadedSeries != null) {
            onAdvancePhase(TutorialPhase.AwaitingSeriesTap, TutorialPhase.AwaitingChapterTap)
        }
    }
    LaunchedEffect(phase, state.readerChapter) {
        if (phase == TutorialPhase.AwaitingChapterTap && state.readerChapter != null) {
            onAdvancePhase(TutorialPhase.AwaitingChapterTap, TutorialPhase.InReader)
        }
    }
    LaunchedEffect(phase, state.readerChapter) {
        if (phase == TutorialPhase.InReader && state.readerChapter == null) {
            onAdvancePhase(TutorialPhase.InReader, TutorialPhase.AwaitingOverflow)
        }
    }
}

@Composable
private fun PreloadingTutorialDialog() {
    AlertDialog(
        onDismissRequest = { },
        shape = MaterialTheme.shapes.extraLarge,
        icon = {
            CircularProgressIndicator()
        },
        title = { Text(stringResource(R.string.tutorial_preloading_title)) },
        text = {
            Text(stringResource(R.string.tutorial_preloading_description))
        },
        confirmButton = { },
    )
}

@Composable
private fun ClosingTutorialDialog(onKeep: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        shape = MaterialTheme.shapes.extraLarge,
        icon = {
            Icon(
                imageVector = Icons.Default.School,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(stringResource(R.string.tutorial_done_title)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.tutorial_done_description),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onKeep) { Text(stringResource(R.string.tutorial_done_keep)) }
        },
        dismissButton = {
            TextButton(onClick = onDelete) { Text(stringResource(R.string.common_delete)) }
        },
    )
}

@Composable
private fun FallbackClosingTutorialDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        icon = {
            Icon(
                imageVector = Icons.Default.School,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(stringResource(R.string.tutorial_closed_title)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.tutorial_closed_description),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(12.dp))
                ReaderHintRow(
                    icon = Icons.Default.ZoomIn,
                    text = stringResource(R.string.tutorial_hint_zoom),
                )
                ReaderHintRow(
                    icon = Icons.Default.SwipeVertical,
                    text = stringResource(R.string.tutorial_hint_scroll),
                )
                ReaderHintRow(
                    icon = Icons.Default.Fullscreen,
                    text = stringResource(R.string.tutorial_hint_bars),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) }
        },
    )
}

@Composable
private fun ReaderHintRow(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
