package com.lorenzo.mangadownloader.ui.reader

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.KeyboardDoubleArrowDown
import androidx.compose.material.icons.filled.KeyboardDoubleArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import coil3.imageLoader
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.transformations
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.data.model.ReaderChapter
import com.lorenzo.mangadownloader.data.model.ReaderPage
import com.lorenzo.mangadownloader.data.model.ReadingMode
import com.lorenzo.mangadownloader.data.model.persistedTallPageGroupKey
import com.lorenzo.mangadownloader.domain.reading.localizedChapterLabel
import com.lorenzo.mangadownloader.ui.components.AppLoadingIndicator
import com.lorenzo.mangadownloader.ui.components.EmptyState
import com.lorenzo.mangadownloader.ui.components.ReaderChapterNavigationRow
import com.lorenzo.mangadownloader.ui.theme.AnimationLevel
import com.lorenzo.mangadownloader.ui.theme.LocalAnimationLevel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun ReaderScreen(
    seriesTitle: String?,
    chapter: ReaderChapter?,
    previousChapter: ReaderChapter?,
    nextChapter: ReaderChapter?,
    pages: List<ReaderPage>,
    isLoading: Boolean,
    readingMode: ReadingMode,
    spreadPageMode: SpreadPageMode,
    readerBrightnessEnabled: Boolean,
    readerBrightness: Float,
    readerPageSpacingDp: Int,
    doubleTapZoomEnabled: Boolean,
    keepScreenOnEnabled: Boolean,
    allowLandscapeRotation: Boolean,
    fullscreen: Boolean,
    initialPageIndex: Int,
    onBack: () -> Unit,
    onSaveStreamingChapter: (() -> Unit)?,
    onOpenPrevious: () -> Unit,
    onOpenNext: () -> Unit,
    onPageVisible: (pageIndex: Int, pageCount: Int, allowCompletion: Boolean) -> Unit,
    onToggleFullscreen: () -> Unit,
    onRetry: () -> Unit,
    onSelectReadingMode: (ReadingMode) -> Unit,
    onSelectSpreadPageMode: (SpreadPageMode) -> Unit,
    onReaderBrightnessChange: (Float) -> Unit,
    onReaderBrightnessChangeFinished: () -> Unit,
    onSelectReaderPageSpacing: (Int) -> Unit,
    onToggleDoubleTapZoom: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleAllowLandscapeRotation: (Boolean) -> Unit,
    /** Suggerimento al primo uso, sopra i controlli in basso; `null` se già chiuso. */
    tip: (@Composable () -> Unit)? = null,
) {
    // In modalità a pagine il salto di capitolo vive nel dock in basso, nascosto in
    // fullscreen: quando il pager si assesta sull'ultima pagina i controlli riappaiono da soli,
    // così il passaggio al capitolo successivo non richiede tap + tap.
    var pagedAtLastPage by remember(chapter?.relativePath) { mutableStateOf(false) }
    var settingsExpanded by remember(chapter?.relativePath) { mutableStateOf(false) }
    var currentPageIndex by remember(chapter?.relativePath, pages.size) {
        mutableIntStateOf(initialPageIndex.coerceIn(0, pages.lastIndex.coerceAtLeast(0)))
    }
    var jumpToken by remember { mutableIntStateOf(0) }
    var scrubJumpRequest by remember(chapter?.relativePath) {
        mutableStateOf<Pair<Int, Int>?>(null)
    }

    val latestChapterPath by rememberUpdatedState(chapter?.relativePath)
    // Segue la pagina in vista: passata come funzione non ricompone il lettore a ogni pagina.
    val latestInitialPageIndex by rememberUpdatedState(initialPageIndex)

    LaunchedEffect(fullscreen) {
        if (fullscreen) {
            settingsExpanded = false
        }
    }

    val animationLevel = LocalAnimationLevel.current
    val spreadRotation = spreadPageMode
        .takeIf { it == SpreadPageMode.ROTATE }
        ?.let { readingMode.spreadRotation }
    val resources = LocalResources.current
    // Il titolo salvato è in italiano: si traduce solo per mostrarlo.
    val shownChapterTitle = remember(chapter?.title, resources) {
        localizedChapterLabel(chapter?.title.orEmpty(), resources)
    }
    val controlsVisible = !fullscreen || (readingMode.isPaged && pagedAtLastPage)
    // A schermo intero il caricamento non riporta la barra: tra un capitolo e l'altro dura
    // pochi fotogrammi e la faceva lampeggiare. Torna con un tocco, o se il capitolo non si apre.
    val topBarVisible = controlsVisible || (!isLoading && (chapter == null || pages.isEmpty()))
    val bottomHudVisible = controlsVisible && chapter != null && !isLoading && pages.isNotEmpty()
    val handlePageTap: () -> Unit = {
        if (settingsExpanded) {
            settingsExpanded = false
        } else {
            onToggleFullscreen()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = chapter?.relativePath,
            transitionSpec = {
                // Con le animazioni ridotte il capitolo cambia in dissolvenza, senza scivolare.
                if (animationLevel != AnimationLevel.FULL) {
                    return@AnimatedContent fadeIn(animationSpec = tween(220))
                        .togetherWith(fadeOut(animationSpec = tween(180)))
                }
                val slideSpec = spring<IntOffset>(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                )
                (slideInHorizontally(animationSpec = slideSpec) { full -> full } +
                    fadeIn(animationSpec = tween(220)))
                    .togetherWith(
                        slideOutHorizontally(animationSpec = slideSpec) { full -> -full } +
                            fadeOut(animationSpec = tween(180)),
                    )
            },
            label = "readerChapterTransition",
        ) { targetChapterPath ->
            // Il capitolo che esce scivola via con le sue pagine e non conta più: con quelle del
            // nuovo, dalla sua ultima pagina, segnava letto il capitolo appena aperto.
            val isCurrent = targetChapterPath == chapter?.relativePath
            val ifCurrent: (() -> Unit) -> Unit = { action ->
                if (targetChapterPath == latestChapterPath) action()
            }
            ReaderContent(
                chapterKey = targetChapterPath,
                chapter = rememberWhileCurrent(isCurrent, chapter),
                previousChapter = previousChapter,
                nextChapter = nextChapter,
                pages = rememberWhileCurrent(isCurrent, pages),
                isLoading = rememberWhileCurrent(isCurrent, isLoading),
                readingMode = readingMode,
                doubleTapZoomEnabled = doubleTapZoomEnabled,
                spreadRotation = spreadRotation,
                pageSpacing = readerPageSpacingDp.dp,
                initialPageIndex = { latestInitialPageIndex },
                topBarVisible = topBarVisible,
                bottomHudVisible = bottomHudVisible,
                settingsExpanded = settingsExpanded,
                scrubJumpRequest = scrubJumpRequest.takeIf { isCurrent },
                // Un salto vale una volta sola, o lo rifarebbe il lettore dell'altra modalità.
                onScrubJumpDone = { done -> if (scrubJumpRequest == done) scrubJumpRequest = null },
                onOpenPrevious = { ifCurrent(onOpenPrevious) },
                onOpenNext = { ifCurrent(onOpenNext) },
                onPageVisible = { pageIndex, pageCount, allowCompletion ->
                    ifCurrent { onPageVisible(pageIndex, pageCount, allowCompletion) }
                },
                onCurrentPageChange = { ifCurrent { currentPageIndex = it } },
                onToggleFullscreen = handlePageTap,
                onRetry = onRetry,
                onAtLastPageChange = { ifCurrent { pagedAtLastPage = it } },
            )
        }

        ReaderTopFloatingBar(
            visible = topBarVisible,
            seriesTitle = seriesTitle,
            chapterTitle = shownChapterTitle,
            onBack = onBack,
            onSaveStreamingChapter = onSaveStreamingChapter,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        ReaderBottomHud(
            controlsVisible = bottomHudVisible,
            settingsExpanded = settingsExpanded,
            currentPageIndex = currentPageIndex,
            pageCount = pages.size,
            previousChapter = previousChapter,
            nextChapter = nextChapter,
            readingMode = readingMode,
            spreadPageMode = spreadPageMode,
            readerBrightnessEnabled = readerBrightnessEnabled,
            readerBrightness = readerBrightness,
            readerPageSpacingDp = readerPageSpacingDp,
            doubleTapZoomEnabled = doubleTapZoomEnabled,
            keepScreenOnEnabled = keepScreenOnEnabled,
            allowLandscapeRotation = allowLandscapeRotation,
            onOpenPrevious = onOpenPrevious,
            onOpenNext = onOpenNext,
            onScrubPage = { targetPage ->
                jumpToken += 1
                scrubJumpRequest = targetPage to jumpToken
            },
            onToggleSettings = { settingsExpanded = !settingsExpanded },
            onSelectReadingMode = onSelectReadingMode,
            onSelectSpreadPageMode = onSelectSpreadPageMode,
            onReaderBrightnessChange = onReaderBrightnessChange,
            onReaderBrightnessChangeFinished = onReaderBrightnessChangeFinished,
            onSelectReaderPageSpacing = onSelectReaderPageSpacing,
            onToggleDoubleTapZoom = onToggleDoubleTapZoom,
            onToggleKeepScreenOn = onToggleKeepScreenOn,
            onToggleAllowLandscapeRotation = onToggleAllowLandscapeRotation,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        if (tip != null && bottomHudVisible && !settingsExpanded) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = ReaderBottomDockReservedHeight)
                    .widthIn(max = 480.dp),
            ) { tip() }
        }
    }
}

/** [value] finché [isCurrent]; dopo resta l'ultimo valore di allora. */
@Composable
private fun <T> rememberWhileCurrent(isCurrent: Boolean, value: T): T {
    val latest = remember { mutableStateOf(value) }
    if (isCurrent) latest.value = value
    return latest.value
}

/**
 * Segno di lettura che sopravvive alla ricreazione dell'Activity (rotazione, cambio di tema).
 * [topItemIndex] e [topItemFraction] dicono quale elemento della lista verticale era in cima e
 * quanta parte ne era già passata: in pixel non basterebbe, girando il telefono le altezze cambiano.
 */
private class ReaderPosition(
    visiblePageIndex: Int,
    furthestPageIndex: Int = visiblePageIndex,
    val topItemIndex: Int = -1,
    val topItemFraction: Float = 0f,
) {
    var visiblePageIndex by mutableIntStateOf(visiblePageIndex)
    var furthestPageIndex by mutableIntStateOf(furthestPageIndex)

    /** Vero finché la lista non è tornata al punto salvato. */
    var isRestoring = topItemIndex >= 0
}

/**
 * Il segno salvato vale solo se capitolo e pagina in vista sono ancora quelli: altrimenti (capitolo
 * segnato non letto e riaperto, altra modalità) si riparte da [initialPageIndex].
 */
@Composable
private fun rememberReaderPosition(
    chapterKey: String?,
    initialPageIndex: () -> Int,
    listState: LazyListState? = null,
): ReaderPosition = rememberSaveable(
    chapterKey,
    saver = listSaver<ReaderPosition, Any>(
        save = { position ->
            val topItem = listState?.layoutInfo?.visibleItemsInfo
                ?.firstOrNull { it.index == listState.firstVisibleItemIndex }
                ?.takeUnless { position.isRestoring || it.size == 0 }
            listOf(
                chapterKey.orEmpty(),
                position.visiblePageIndex,
                position.furthestPageIndex,
                topItem?.index ?: position.topItemIndex,
                topItem?.let { listState.firstVisibleItemScrollOffset.toFloat() / it.size }
                    ?: position.topItemFraction,
            )
        },
        restore = { saved ->
            ReaderPosition(
                visiblePageIndex = saved[1] as Int,
                furthestPageIndex = saved[2] as Int,
                topItemIndex = saved[3] as Int,
                topItemFraction = saved[4] as Float,
            ).takeIf { saved[0] == chapterKey.orEmpty() && it.visiblePageIndex == initialPageIndex() }
        },
    ),
) { ReaderPosition(initialPageIndex()) }

@Composable
private fun ReaderContent(
    chapterKey: String?,
    chapter: ReaderChapter?,
    previousChapter: ReaderChapter?,
    nextChapter: ReaderChapter?,
    pages: List<ReaderPage>,
    isLoading: Boolean,
    readingMode: ReadingMode,
    doubleTapZoomEnabled: Boolean,
    spreadRotation: SpreadRotation?,
    pageSpacing: Dp,
    initialPageIndex: () -> Int,
    topBarVisible: Boolean,
    bottomHudVisible: Boolean,
    settingsExpanded: Boolean,
    scrubJumpRequest: Pair<Int, Int>?,
    onScrubJumpDone: (Pair<Int, Int>) -> Unit,
    onOpenPrevious: () -> Unit,
    onOpenNext: () -> Unit,
    onPageVisible: (pageIndex: Int, pageCount: Int, allowCompletion: Boolean) -> Unit,
    onCurrentPageChange: (Int) -> Unit,
    onToggleFullscreen: () -> Unit,
    onRetry: () -> Unit,
    onAtLastPageChange: (Boolean) -> Unit,
) {
    // La pillola "riprendi" galleggia sopra al dock quando i controlli sono aperti,
    // oppure in basso a destra in versione discreta quando si legge in fullscreen.
    val resumeButtonBottomPadding by animateDpAsState(
        targetValue = if (bottomHudVisible) ReaderBottomDockReservedHeight else 18.dp,
        label = "readerResumeBottomPadding",
    )

    when {
        isLoading -> {
            val latestOnTap by rememberUpdatedState(onToggleFullscreen)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures { latestOnTap() } }
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentAlignment = Alignment.Center,
            ) {
                AppLoadingIndicator()
            }
        }
        chapter == null || pages.isEmpty() -> {
            EmptyState(
                icon = Icons.Default.BrokenImage,
                title = stringResource(R.string.reader_empty_title),
                description = stringResource(R.string.reader_empty_description),
                actionLabel = if (chapter != null) stringResource(R.string.common_retry) else null,
                onAction = if (chapter != null) onRetry else null,
                modifier = Modifier
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            )
        }
        readingMode.isPaged -> {
            PagedReader(
                chapterKey = chapterKey,
                chapter = chapter,
                pages = pages,
                doubleTapZoomEnabled = doubleTapZoomEnabled,
                spreadRotation = spreadRotation,
                pageSpacing = pageSpacing,
                rightToLeft = readingMode.isRightToLeft,
                initialPageIndex = initialPageIndex,
                controlsVisible = bottomHudVisible,
                resumePillVisible = !settingsExpanded,
                resumeButtonBottomPadding = resumeButtonBottomPadding,
                scrubJumpRequest = scrubJumpRequest,
                onScrubJumpDone = onScrubJumpDone,
                onPageVisible = onPageVisible,
                onCurrentPageChange = onCurrentPageChange,
                onToggleFullscreen = onToggleFullscreen,
                onAtLastPageChange = onAtLastPageChange,
            )
        }
        else -> {
            VerticalReader(
                chapterKey = chapterKey,
                chapter = chapter,
                previousChapter = previousChapter,
                nextChapter = nextChapter,
                pages = pages,
                doubleTapZoomEnabled = doubleTapZoomEnabled,
                spreadRotation = spreadRotation,
                pageSpacing = pageSpacing,
                initialPageIndex = initialPageIndex,
                bottomHudVisible = bottomHudVisible,
                resumePillVisible = !settingsExpanded,
                resumeButtonBottomPadding = resumeButtonBottomPadding,
                scrubJumpRequest = scrubJumpRequest,
                onScrubJumpDone = onScrubJumpDone,
                onOpenPrevious = onOpenPrevious,
                onOpenNext = onOpenNext,
                onPageVisible = onPageVisible,
                onCurrentPageChange = onCurrentPageChange,
                onToggleFullscreen = onToggleFullscreen,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerticalReader(
    chapterKey: String?,
    chapter: ReaderChapter,
    previousChapter: ReaderChapter?,
    nextChapter: ReaderChapter?,
    pages: List<ReaderPage>,
    doubleTapZoomEnabled: Boolean,
    spreadRotation: SpreadRotation?,
    pageSpacing: Dp,
    initialPageIndex: () -> Int,
    bottomHudVisible: Boolean,
    resumePillVisible: Boolean,
    resumeButtonBottomPadding: Dp,
    scrubJumpRequest: Pair<Int, Int>?,
    onScrubJumpDone: (Pair<Int, Int>) -> Unit,
    onOpenPrevious: () -> Unit,
    onOpenNext: () -> Unit,
    onPageVisible: (pageIndex: Int, pageCount: Int, allowCompletion: Boolean) -> Unit,
    onCurrentPageChange: (Int) -> Unit,
    onToggleFullscreen: () -> Unit,
) {
    val resources = LocalResources.current
    val pageDescription = remember(chapter.title, resources) {
        localizedChapterLabel(chapter.title, resources)
    }
    val minScale = 1f
    val maxScale = 4f
    var readerScale by remember(chapterKey) { mutableFloatStateOf(minScale) }
    var readerOffsetX by remember(chapterKey) { mutableFloatStateOf(0f) }
    var readerOffsetY by remember(chapterKey) { mutableFloatStateOf(0f) }
    var viewportSize by remember(chapterKey) { mutableStateOf(IntSize.Zero) }
    var restoreComplete by remember(chapterKey) { mutableStateOf(false) }
    var hasReaderMovedAfterRestore by remember(chapterKey) { mutableStateOf(false) }
    val listState = rememberLazyListState()
    // Ultima pagina la cui immagine è a schermo con la sua altezza vera (vedi onShown più sotto).
    var shownPageIndex by remember(chapterKey) { mutableIntStateOf(-1) }
    // A capitolo salvato in cache le stesse pagine diventano locali: vanno anticipate quelle.
    val latestPages by rememberUpdatedState(pages)
    // Pagina attualmente in vista e pagina più avanzata raggiunta nel capitolo: la
    // differenza tra le due pilota il pulsante "riprendi" (torna dove ero arrivato).
    val position = rememberReaderPosition(
        chapterKey = chapterKey,
        initialPageIndex = { initialPageIndex().coerceIn(0, pages.lastIndex) },
        listState = listState,
    )
    val zoomFlingDecay = remember { exponentialDecay<Float>() }
    val readerScope = rememberCoroutineScope()
    var zoomFlingJob by remember(chapterKey) { mutableStateOf<Job?>(null) }
    val context = LocalContext.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Margine in alto fisso (status bar anche quando è nascosta + barra flottante): se
    // seguisse la visibilità dei controlli la lista si sposterebbe a ogni tap. A metà
    // capitolo le pagine scorrono comunque sotto la barra; in cima la riga
    // Precedente/Successivo resta libera sotto di essa.
    val listTopPadding = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues()
        .calculateTopPadding() + ReaderTopBarReservedHeight
    val listBottomPadding by animateDpAsState(
        targetValue = if (bottomHudVisible) navBottom + ReaderBottomDockReservedHeight else 16.dp,
        label = "readerListBottomPadding",
    )

    LaunchedEffect(scrubJumpRequest) {
        val (targetPage, _) = scrubJumpRequest ?: return@LaunchedEffect
        if (pages.isEmpty()) return@LaunchedEffect
        val clamped = targetPage.coerceIn(0, pages.lastIndex)
        hasReaderMovedAfterRestore = true
        try {
            listState.scrollToItem(clamped + ReaderPageItemOffset)
        } finally {
            onScrubJumpDone(scrubJumpRequest)
        }
    }

    DisposableEffect(chapterKey) {
        onDispose { zoomFlingJob?.cancel() }
    }

    LaunchedEffect(chapterKey, pages.size) {
        if (pages.isEmpty()) return@LaunchedEffect

        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (restoreComplete && scrolling) {
                    hasReaderMovedAfterRestore = true
                }
            }
    }

    // initialPageIndex segue la pagina in vista: è solo il punto di partenza, non una chiave.
    LaunchedEffect(chapterKey, pages.size) {
        if (pages.isEmpty()) return@LaunchedEffect

        val restoredPageIndex = initialPageIndex().coerceIn(0, pages.lastIndex)
        if (position.isRestoring) {
            listState.scrollToItem(position.topItemIndex)
            launch {
                // Finché l'immagine non c'è l'altezza è provvisoria: la quota si riapplica quando arriva.
                snapshotFlow {
                    val size = listState.layoutInfo.visibleItemsInfo
                        .firstOrNull { it.index == position.topItemIndex }?.size ?: 0
                    val topPage = position.topItemIndex - ReaderPageItemOffset
                    size to (topPage !in pages.indices || shownPageIndex == topPage)
                }.first { (size, isFinal) ->
                    if (!hasReaderMovedAfterRestore && size > 0) {
                        listState.scrollToItem(
                            position.topItemIndex,
                            (position.topItemFraction * size).roundToInt().coerceAtMost(size - 1),
                        )
                    }
                    isFinal || hasReaderMovedAfterRestore
                }
                position.isRestoring = false
            }
        } else {
            // Dalla prima pagina si parte dall'intestazione: col capitolo agganciato alla
            // pagina 1 la riga Precedente/Successivo finirebbe nel margine, dietro la barra.
            listState.scrollToItem(if (restoredPageIndex == 0) 0 else restoredPageIndex + ReaderPageItemOffset)
        }
        restoreComplete = true
        position.visiblePageIndex = restoredPageIndex
        position.furthestPageIndex = maxOf(position.furthestPageIndex, restoredPageIndex)

        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val visiblePages = layoutInfo.visibleItemsInfo.mapNotNull { item ->
                val pageIndex = item.index - ReaderPageItemOffset
                if (pageIndex !in pages.indices) {
                    null
                } else {
                    val visiblePixels = (
                        minOf(item.offset + item.size, layoutInfo.viewportEndOffset) -
                            maxOf(item.offset, layoutInfo.viewportStartOffset)
                        ).coerceAtLeast(0)
                    if (visiblePixels > 0) {
                        Triple(pageIndex, visiblePixels, item.size)
                    } else {
                        null
                    }
                }
            }
            val furthestMostlyVisiblePage = visiblePages
                .filter { (_, visiblePixels, itemSize) -> itemSize > 0 && visiblePixels * 2 >= itemSize }
                .maxOfOrNull { (pageIndex, _, _) -> pageIndex }
            val dominantVisiblePage = visiblePages
                .maxByOrNull { (_, visiblePixels) -> visiblePixels }
                ?.first
            val reachedPageIndex = furthestMostlyVisiblePage
                ?: dominantVisiblePage
                ?: restoredPageIndex
            // Una pagina sola può non scorrere mai: finisce quando è caricata e se ne vede il fondo.
            val allowCompletion = if (pages.size == 1) {
                shownPageIndex == 0 && !listState.canScrollForward
            } else {
                hasReaderMovedAfterRestore
            }
            reachedPageIndex to allowCompletion
        }
            .distinctUntilChanged()
            .collect { (reachedPageIndex, allowCompletion) ->
                position.visiblePageIndex = reachedPageIndex
                if (reachedPageIndex > position.furthestPageIndex) {
                    position.furthestPageIndex = reachedPageIndex
                }
                onCurrentPageChange(reachedPageIndex)
                onPageVisible(reachedPageIndex, pages.size, allowCompletion)
                prefetchReaderPages(
                    context = context,
                    pages = latestPages,
                    fromIndex = reachedPageIndex,
                    spreadRotation = spreadRotation,
                    splitTallPages = true,
                )
            }
    }

    fun applyZoomedOffset(scale: Float, offset: Offset) {
        val clamped = clampZoomOffset(offset, scale, viewportSize)
        readerOffsetX = clamped.x
        readerOffsetY = clamped.y
    }

    fun applyZoomPanDelta(scale: Float, panChange: Offset) {
        if (panChange == Offset.Zero) return
        hasReaderMovedAfterRestore = true
        val previousOffsetY = readerOffsetY
        applyZoomedOffset(scale, Offset(readerOffsetX, readerOffsetY) + panChange)

        if (panChange.y != 0f) {
            val consumedByViewportPan = readerOffsetY - previousOffsetY
            val remainingPanY = panChange.y - consumedByViewportPan
            if (remainingPanY != 0f) {
                listState.dispatchRawDelta(-remainingPanY / scale)
            }
        }
    }

    fun settleToMinScale(offsetY: Float) {
        if (offsetY != 0f) {
            listState.dispatchRawDelta(-offsetY)
            hasReaderMovedAfterRestore = true
        }
        readerScale = minScale
        readerOffsetX = 0f
        readerOffsetY = 0f
    }

    fun startZoomFling(scale: Float, velocity: Offset) {
        zoomFlingJob?.cancel()
        val velocityMagnitude = hypot(velocity.x, velocity.y)
        if (scale <= minScale || velocityMagnitude < MinZoomFlingVelocityPxPerSecond) {
            return
        }

        zoomFlingJob = readerScope.launch {
            val direction = velocity / velocityMagnitude
            var previousDistance = 0f
            AnimationState(
                initialValue = 0f,
                initialVelocity = velocityMagnitude,
            ).animateDecay(zoomFlingDecay) {
                if (readerScale <= minScale) {
                    cancelAnimation()
                    return@animateDecay
                }
                val distanceDelta = value - previousDistance
                previousDistance = value
                applyZoomPanDelta(
                    scale = readerScale,
                    panChange = direction * distanceDelta,
                )
                val movingHorizontally = abs(velocity.x) >= MinZoomFlingVelocityPxPerSecond &&
                    readerOffsetX != 0f
                val movingVertically = abs(velocity.y) >= MinZoomFlingVelocityPxPerSecond ||
                    readerOffsetY != 0f
                if (!movingHorizontally && !movingVertically) {
                    cancelAnimation()
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (readerScale > minScale) Color.Black else Color.Transparent)
            .clipToBounds()
            .pointerInput(chapterKey) {
                awaitEachGesture {
                    val firstDown = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial,
                    )
                    zoomFlingJob?.cancel()
                    // Da ingranditi il pan a un dito parte solo oltre il touch slop: il tremolio
                    // di un tap non va consumato, altrimenti il tap (fullscreen) e i pulsanti
                    // Precedente/Successivo dentro la lista vengono annullati.
                    val touchSlop = viewConfiguration.touchSlop
                    var panStarted = false
                    var slopDistance = Offset.Zero
                    var velocityTracker: VelocityTracker? = if (readerScale > minScale) {
                        VelocityTracker().apply {
                            addPosition(firstDown.uptimeMillis, firstDown.position)
                        }
                    } else {
                        null
                    }
                    do {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val pressedChanges = event.changes.filter { it.pressed }
                        if (pressedChanges.size >= 2) {
                            velocityTracker = null
                            panStarted = true
                            zoomFlingJob?.cancel()
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                val nextScale = (readerScale * zoomChange)
                                    .coerceIn(minScale, maxScale)
                                val target = zoomedOffset(
                                    offset = Offset(readerOffsetX, readerOffsetY),
                                    zoomChange = nextScale / readerScale,
                                    focus = viewportSize.focusOf(event.calculateCentroid()),
                                    pan = panChange,
                                )
                                if (nextScale <= minScale) {
                                    settleToMinScale(target.y)
                                } else {
                                    readerScale = nextScale
                                    applyZoomedOffset(nextScale, target)
                                }
                                event.changes.forEach { it.consume() }
                            }
                        } else if (readerScale > minScale && pressedChanges.size == 1) {
                            val change = pressedChanges.first()
                            val panChange = change.positionChange()
                            val tracker = velocityTracker ?: VelocityTracker().also {
                                velocityTracker = it
                            }
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!panStarted) {
                                slopDistance += panChange
                                panStarted = slopDistance.getDistance() > touchSlop
                            }
                            if (panStarted && panChange != Offset.Zero) {
                                applyZoomPanDelta(readerScale, panChange)
                                change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    velocityTracker
                        ?.takeIf { panStarted }
                        ?.calculateVelocity()
                        ?.let { velocity ->
                            startZoomFling(
                                scale = readerScale,
                                velocity = Offset(velocity.x, velocity.y),
                            )
                        }
                }
            }
            // Il doppio tap è tra le chiavi: i gesti già avviati terrebbero il valore vecchio.
            .pointerInput(chapterKey, doubleTapZoomEnabled) {
                detectTapGestures(
                    onTap = { onToggleFullscreen() },
                    // Quando il doppio-tap è disattivato passiamo null: così onTap non
                    // attende l'eventuale secondo tap e la barra risponde subito.
                    onDoubleTap = if (!doubleTapZoomEnabled) {
                        null
                    } else {
                        { tapOffset ->
                            if (readerScale > minScale) {
                                // Come il pizzico: la lista compensa, o la lettura si sposta.
                                val target = zoomedOffset(
                                    offset = Offset(readerOffsetX, readerOffsetY),
                                    zoomChange = minScale / readerScale,
                                    focus = viewportSize.focusOf(tapOffset),
                                )
                                settleToMinScale(target.y)
                            } else {
                                val nextScale = 2f
                                val target = zoomedOffset(
                                    offset = Offset(readerOffsetX, readerOffsetY),
                                    zoomChange = nextScale / readerScale,
                                    focus = viewportSize.focusOf(tapOffset),
                                )
                                readerScale = nextScale
                                applyZoomedOffset(nextScale, target)
                            }
                        }
                    },
                )
            }
            .onSizeChanged { size ->
                viewportSize = size
                applyZoomedOffset(readerScale, Offset(readerOffsetX, readerOffsetY))
            },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = readerScale
                    scaleY = readerScale
                    translationX = readerOffsetX
                    translationY = readerOffsetY
                },
            contentPadding = PaddingValues(top = listTopPadding, bottom = listBottomPadding),
            verticalArrangement = Arrangement.Top,
        ) {
            item("reader-nav-top") {
                Box(modifier = Modifier.padding(bottom = pageSpacing)) {
                    ReaderChapterNavigationRow(
                        previousChapter = previousChapter,
                        nextChapter = nextChapter,
                        onOpenPrevious = onOpenPrevious,
                        onOpenNext = onOpenNext,
                    )
                }
            }
            itemsIndexed(pages, key = { _, page -> page.stableKey }) { index, page ->
                val previousGroup = pages.getOrNull(index - 1)?.persistedTallPageGroupKey()
                val currentGroup = page.persistedTallPageGroupKey()
                val continuesTallPage = currentGroup != null && currentGroup == previousGroup
                ReaderPageImage(
                    page = page,
                    contentDescription = pageDescription,
                    contentScale = ContentScale.FillWidth,
                    spreadRotation = spreadRotation,
                    splitTallPages = true,
                    // Serve solo a chi aspetta quella pagina, non a ogni pagina che scorre.
                    onShown = if (pages.size == 1 || index + ReaderPageItemOffset == position.topItemIndex) {
                        { shownPageIndex = index }
                    } else {
                        null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (index > 0 && !continuesTallPage) pageSpacing else 0.dp),
                )
            }
            item("reader-nav-bottom") {
                Box(modifier = Modifier.padding(top = pageSpacing)) {
                    ReaderChapterNavigationRow(
                        previousChapter = previousChapter,
                        nextChapter = nextChapter,
                        onOpenPrevious = onOpenPrevious,
                        onOpenNext = onOpenNext,
                    )
                }
            }
        }

        // Pillola "riprendi": compare sia con i controlli aperti sia in fullscreen quando
        // si risale di almeno ReaderResumeMinPagesBehind pagine rispetto al punto più avanzato.
        ReaderResumePill(
            visible = resumePillVisible &&
                position.furthestPageIndex - position.visiblePageIndex >= ReaderResumeMinPagesBehind,
            targetPageNumber = position.furthestPageIndex + 1,
            icon = Icons.Default.KeyboardDoubleArrowDown,
            inFullscreen = !bottomHudVisible,
            bottomPadding = resumeButtonBottomPadding,
            onClick = {
                readerScope.launch {
                    listState.animateScrollToItem(position.furthestPageIndex + ReaderPageItemOffset)
                }
            },
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PagedReader(
    chapterKey: String?,
    chapter: ReaderChapter,
    pages: List<ReaderPage>,
    doubleTapZoomEnabled: Boolean,
    spreadRotation: SpreadRotation?,
    pageSpacing: Dp,
    rightToLeft: Boolean,
    initialPageIndex: () -> Int,
    controlsVisible: Boolean,
    resumePillVisible: Boolean,
    resumeButtonBottomPadding: Dp,
    scrubJumpRequest: Pair<Int, Int>?,
    onScrubJumpDone: (Pair<Int, Int>) -> Unit,
    onPageVisible: (pageIndex: Int, pageCount: Int, allowCompletion: Boolean) -> Unit,
    onCurrentPageChange: (Int) -> Unit,
    onToggleFullscreen: () -> Unit,
    onAtLastPageChange: (Boolean) -> Unit,
) {
    val resources = LocalResources.current
    val pageDescription = remember(chapter.title, resources) {
        localizedChapterLabel(chapter.title, resources)
    }
    val latestPages by rememberUpdatedState(pages)
    // Senza stato salvato: riaprendo il capitolo tornerebbe alla pagina di allora, ignorando
    // initialPageIndex (che alla ricreazione dell'Activity è già la pagina in vista).
    val pagerState = remember(chapterKey) {
        PagerState(currentPage = initialPageIndex().coerceIn(0, pages.lastIndex)) { latestPages.size }
    }
    var hasMoved by remember(chapterKey) { mutableStateOf(false) }
    // Immagine a schermo: serve solo ai capitoli di una pagina, che non si sfogliano mai.
    var singlePageShown by remember(chapterKey) { mutableStateOf(false) }
    val latestOnCurrentPageChange by rememberUpdatedState(onCurrentPageChange)
    val latestOnAtLastPageChange by rememberUpdatedState(onAtLastPageChange)
    val context = LocalContext.current
    // Pagina più avanzata raggiunta nel capitolo: pilota la pillola "riprendi"
    // quando si torna indietro di qualche pagina.
    val position = rememberReaderPosition(chapterKey, { initialPageIndex().coerceIn(0, pages.lastIndex) })
    val resumeScope = rememberCoroutineScope()

    LaunchedEffect(scrubJumpRequest) {
        val (targetPage, _) = scrubJumpRequest ?: return@LaunchedEffect
        if (pages.isEmpty()) return@LaunchedEffect
        val clamped = targetPage.coerceIn(0, pages.lastIndex)
        hasMoved = true
        try {
            pagerState.scrollToPage(clamped)
        } finally {
            onScrubJumpDone(scrubJumpRequest)
        }
    }

    LaunchedEffect(chapterKey) {
        latestOnCurrentPageChange(pagerState.currentPage.coerceIn(0, latestPages.lastIndex))
        snapshotFlow { pagerState.currentPage }
            .drop(1)
            .collect { current ->
                hasMoved = true
                latestOnCurrentPageChange(current.coerceIn(0, latestPages.lastIndex))
            }
    }

    LaunchedEffect(chapterKey, pages.size) {
        snapshotFlow { pagerState.settledPage to (pages.size == 1 && singlePageShown) }
            .distinctUntilChanged()
            .collect { (settled, singlePageDone) ->
                val pageIndex = settled.coerceIn(0, pages.lastIndex)
                position.visiblePageIndex = pageIndex
                if (pageIndex > position.furthestPageIndex) {
                    position.furthestPageIndex = pageIndex
                }
                latestOnCurrentPageChange(pageIndex)
                onPageVisible(pageIndex, pages.size, hasMoved || singlePageDone)
                latestOnAtLastPageChange(pageIndex == pages.lastIndex)
                prefetchReaderPages(
                    context = context,
                    pages = latestPages,
                    fromIndex = pageIndex,
                    spreadRotation = spreadRotation,
                    splitTallPages = false,
                )
            }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // In modalità manga forziamo il layout RTL solo sul pager: così pagina 1 sta a
        // destra e lo swipe procede da destra verso sinistra. Le immagini e l'indicatore
        // "x/y" (fuori da questo provider) restano in layout normale, quindi non si
        // specchiano.
        val pagerLayoutDirection = if (rightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr
        CompositionLocalProvider(LocalLayoutDirection provides pagerLayoutDirection) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                // Visibile solo durante lo swipe: separa otticamente le pagine come in un volume.
                pageSpacing = pageSpacing,
                key = { index -> pages[index].stableKey },
                // La pagina successiva è già composta (e la sua immagine in caricamento)
                // prima dello swipe: in streaming evita la pagina nera a ogni cambio.
                beyondViewportPageCount = 1,
            ) { index ->
                ZoomablePage(
                    page = pages[index],
                    contentDescription = pageDescription,
                    doubleTapZoomEnabled = doubleTapZoomEnabled,
                    spreadRotation = spreadRotation,
                    onShown = if (pages.size == 1) {
                        { singlePageShown = true }
                    } else {
                        null
                    },
                    onToggleFullscreen = onToggleFullscreen,
                )
            }
        }

        // In fullscreen (dove il dock è nascosto), mostra brevemente l'indicatore "x / y"
        // al cambio pagina; coi controlli aperti il numero è già fisso nel dock.
        if (!controlsVisible) {
            ReaderPageIndicator(
                currentPageIndex = pagerState.currentPage,
                pageCount = pages.size,
                isScrolling = pagerState.isScrollInProgress,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding(),
            )
        }

        // Pillola "riprendi": compare sia con i controlli aperti sia in fullscreen quando
        // si sfoglia indietro di almeno ReaderResumeMinPagesBehind pagine.
        ReaderResumePill(
            visible = resumePillVisible &&
                position.furthestPageIndex - pagerState.currentPage >= ReaderResumeMinPagesBehind,
            targetPageNumber = position.furthestPageIndex + 1,
            icon = Icons.Default.KeyboardDoubleArrowRight,
            mirrorIcon = rightToLeft,
            inFullscreen = !controlsVisible,
            bottomPadding = resumeButtonBottomPadding,
            onClick = {
                resumeScope.launch { pagerState.animateScrollToPage(position.furthestPageIndex) }
            },
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
}

@Composable
private fun BoxScope.ReaderPageIndicator(
    currentPageIndex: Int,
    pageCount: Int,
    isScrolling: Boolean,
    modifier: Modifier = Modifier,
) {
    val visiblePage = currentPageIndex in 0 until pageCount
    var visible by remember { mutableStateOf(true) }

    // Mostra l'indicatore quando cambi pagina o stai scorrendo, poi nascondilo dopo
    // una breve pausa di inattività.
    LaunchedEffect(currentPageIndex, isScrolling) {
        if (!visiblePage) return@LaunchedEffect
        visible = true
        if (!isScrolling) {
            delay(1400)
            visible = false
        }
    }

    AnimatedVisibility(
        visible = visible && visiblePage,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.padding(top = 16.dp),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f),
            contentColor = Color.White,
            shape = MaterialTheme.shapes.large,
        ) {
            Text(
                text = "${currentPageIndex + 1} / $pageCount",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun ZoomablePage(
    page: ReaderPage,
    contentDescription: String,
    doubleTapZoomEnabled: Boolean,
    spreadRotation: SpreadRotation?,
    onShown: (() -> Unit)?,
    onToggleFullscreen: () -> Unit,
) {
    val minScale = 1f
    val maxScale = 4f
    var scale by remember(page.stableKey) { mutableFloatStateOf(minScale) }
    var offset by remember(page.stableKey) { mutableStateOf(Offset.Zero) }
    var viewportSize by remember(page.stableKey) { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { viewportSize = it }
            .pointerInput(page.stableKey) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // Pan a un dito solo oltre il touch slop: un tap che trema non va consumato,
                    // altrimenti da ingranditi non si riesce più a entrare/uscire dal fullscreen.
                    val touchSlop = viewConfiguration.touchSlop
                    var panStarted = false
                    var slopDistance = Offset.Zero
                    do {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val pressedChanges = event.changes.filter { it.pressed }
                        if (pressedChanges.size >= 2) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            panStarted = true
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                val nextScale = (scale * zoomChange).coerceIn(minScale, maxScale)
                                offset = if (nextScale <= minScale) {
                                    Offset.Zero
                                } else {
                                    val target = zoomedOffset(
                                        offset = offset,
                                        zoomChange = nextScale / scale,
                                        focus = viewportSize.focusOf(event.calculateCentroid()),
                                        pan = panChange,
                                    )
                                    clampZoomOffset(target, nextScale, viewportSize)
                                }
                                scale = nextScale
                                event.changes.forEach { it.consume() }
                            }
                        } else if (scale > minScale && pressedChanges.size == 1) {
                            // Pan dentro la pagina ingrandita: consuma così il pager non sfoglia.
                            val change = pressedChanges.first()
                            val panChange = change.positionChange()
                            if (!panStarted) {
                                slopDistance += panChange
                                panStarted = slopDistance.getDistance() > touchSlop
                            }
                            if (panStarted && panChange != Offset.Zero) {
                                offset = clampZoomOffset(offset + panChange, scale, viewportSize)
                                change.consume()
                            }
                        }
                        // Un dito a scala 1: non consumiamo → lo swipe orizzontale va al pager.
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(page.stableKey, doubleTapZoomEnabled) {
                detectTapGestures(
                    onTap = { onToggleFullscreen() },
                    // Con doppio-tap disattivato passiamo null così il tap singolo
                    // (toggle barra) non resta in attesa del secondo tap.
                    onDoubleTap = if (!doubleTapZoomEnabled) {
                        null
                    } else {
                        { tapOffset ->
                            if (scale > minScale) {
                                scale = minScale
                                offset = Offset.Zero
                            } else {
                                val nextScale = 2f
                                val target = zoomedOffset(
                                    offset = offset,
                                    zoomChange = nextScale / scale,
                                    focus = viewportSize.focusOf(tapOffset),
                                )
                                offset = clampZoomOffset(target, nextScale, viewportSize)
                                scale = nextScale
                            }
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        ReaderPageImage(
            page = page,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            spreadRotation = spreadRotation,
            splitTallPages = false,
            onShown = onShown,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}

/**
 * Pagina del reader con feedback di stato: spinner finché l'immagine carica e, in caso
 * di fallimento, una card "Tocca per riprovare" — così una pagina remota fallita non
 * collassa ad altezza zero sparendo dal flusso verticale, né resta schermata nera muta
 * in modalità a pagine. Il retry incrementa un contatore che entra nella richiesta Coil
 * come parametro: la chiave nuova forza un vero nuovo tentativo di rete. Per le pagine
 * locali con origine remota nota, il retry riscarica la pagina invece di rileggere il
 * file rotto (vedi [readerImageRequest]).
 *
 * Prima di mostrare la card, un fallimento passa dal recupero "striscia webtoon"
 * ([decodeTallReaderPageChunks]): le pagine più alte del limite texture della GPU
 * non sono decodificabili intere, ma spezzate a blocchi si mostrano senza problemi.
 * Con [splitTallPages] ci passano anche quelle che Coil mostrerebbe rimpicciolite
 * (vedi [splitTallReaderPages]).
 *
 * [onShown] arriva quando l'immagine (non spinner o errore) è disposta con la sua altezza vera.
 */
@Composable
private fun ReaderPageImage(
    page: ReaderPage,
    contentDescription: String,
    contentScale: ContentScale,
    spreadRotation: SpreadRotation?,
    splitTallPages: Boolean,
    onShown: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var retryAttempt by remember(page.stableKey) { mutableIntStateOf(0) }
    var tallPageChunks by remember(page.stableKey) { mutableStateOf<List<ImageBitmap>?>(null) }
    // Blocchi non decodificabili (memoria finita): meglio la pagina ridotta da Coil che nessuna.
    var tallSplitFailed by remember(page.stableKey) { mutableStateOf(false) }
    // Sopravvive all'uscita dallo schermo: tornando indietro la striscia, che va ridecodificata,
    // occupa subito la sua altezza vera e non fa saltare lo scorrimento.
    var tallPageAspectRatio by rememberSaveable(page.stableKey) { mutableFloatStateOf(0f) }
    val context = LocalContext.current
    val shownModifier = if (onShown != null) Modifier.onPlaced { onShown() } else Modifier

    val chunks = tallPageChunks
    if (chunks != null) {
        DisposableEffect(chunks) {
            onDispose {
                chunks.forEach { chunk ->
                    val bitmap = chunk.asAndroidBitmap()
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
        }
        TallReaderPageStrip(
            chunks = chunks,
            contentDescription = contentDescription,
            modifier = modifier.then(shownModifier),
        )
        return
    }

    // Una pagina già a schermo non si ricarica quando il capitolo finisce in cache (la chiave
    // non cambia); una che dalla rete era fallita invece sì, dal file appena salvato.
    var remoteFailed by remember(page.stableKey) { mutableStateOf(false) }
    val recoveredFromDisk = remoteFailed && page is ReaderPage.Local
    val splitIfTall = splitTallPages && !tallSplitFailed
    val model = remember(
        page.stableKey,
        retryAttempt,
        spreadRotation,
        recoveredFromDisk,
        splitIfTall,
    ) {
        readerImageRequest(context, page, retryAttempt, spreadRotation, splitIfTall)
    }
    val placeholderModifier = if (tallPageAspectRatio > 0f) {
        Modifier.fillMaxWidth().aspectRatio(tallPageAspectRatio)
    } else {
        Modifier.fillMaxWidth().heightIn(min = ReaderPagePlaceholderMinHeight)
    }
    SubcomposeAsyncImage(
        model = model,
        onError = { state ->
            if (page is ReaderPage.Remote && state.result.throwable !is TallReaderPageException) {
                remoteFailed = true
            }
        },
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        success = { SubcomposeAsyncImageContent(modifier = shownModifier) },
        loading = {
            Box(
                modifier = placeholderModifier,
                contentAlignment = Alignment.Center,
            ) {
                AppLoadingIndicator()
            }
        },
        error = { state ->
            // Tentativo di recupero a blocchi (una volta per caricamento fallito):
            // finché è in corso mostra lo spinner, la card compare solo se anche
            // questo non produce nulla.
            var tallAttemptDone by remember(page.stableKey, retryAttempt) { mutableStateOf(false) }
            LaunchedEffect(page.stableKey, retryAttempt) {
                if (!tallAttemptDone) {
                    val decoded = decodeTallReaderPageChunks(context, page)
                    if (decoded != null) {
                        tallPageAspectRatio = decoded.first().width.toFloat() /
                            decoded.sumOf(ImageBitmap::height)
                        tallPageChunks = decoded
                    } else if (state.result.throwable is TallReaderPageException) {
                        tallSplitFailed = true
                    }
                    tallAttemptDone = true
                }
            }
            Box(
                modifier = placeholderModifier,
                contentAlignment = Alignment.Center,
            ) {
                if (!tallAttemptDone) {
                    AppLoadingIndicator()
                } else {
                    Surface(
                        onClick = { retryAttempt++ },
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Default.BrokenImage,
                                contentDescription = null,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.reader_page_failed),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = stringResource(R.string.reader_tap_to_retry),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        },
    )
}

/**
 * Richiesta immagine per Coil. Le pagine locali sono semplici file; quelle remote
 * (streaming) portano il Referer della loro fonte, così l'hotlink protection dei
 * vari siti non blocca le immagini (prima ricevevano un Referer mangapill fisso).
 * [retryAttempt] > 0 entra nella cache key per distinguere il retry dalla richiesta fallita.
 *
 * Recupero pagine locali: una pagina locale col file sparito/vuoto, o che ha già fallito
 * un caricamento (retry richiesto), viene richiesta dal suo URL d'origine quando lo
 * conosciamo — rileggere lo stesso file rotto non la farebbe mai ricomparire.
 */
private fun readerImageRequest(
    context: Context,
    page: ReaderPage,
    retryAttempt: Int = 0,
    spreadRotation: SpreadRotation? = null,
    splitTallPages: Boolean = false,
): ImageRequest {
    val builder = ImageRequest.Builder(context)
    if (splitTallPages) builder.splitTallReaderPages()
    when (page) {
        is ReaderPage.Local -> {
            val remote = page.remote
            if (
                remote != null &&
                page.remoteSegmentIndex == null &&
                (retryAttempt > 0 || page.isFileBroken)
            ) {
                builder
                    .data(remote.url)
                    .httpHeaders(NetworkHeaders.Builder().set("Referer", remote.referer).build())
            } else {
                builder.data(page.file)
            }
        }
        is ReaderPage.Remote -> builder
            .data(page.url)
            .httpHeaders(NetworkHeaders.Builder().set("Referer", page.referer).build())
    }
    // Pagine doppie: o si mostra una metà per volta (deciso a monte, sull'elenco pagine)
    // oppure si ruota tutto il capitolo. Le due cose si escludono a vicenda.
    val half = (page as? ReaderPage.Local)?.half
    when {
        half != null -> builder.transformations(SpreadHalfTransformation(half))
        spreadRotation != null -> builder.transformations(SpreadRotateTransformation(spreadRotation))
    }
    if (retryAttempt > 0) {
        builder.memoryCacheKeyExtra("retry", retryAttempt.toString())
    }
    return builder.build()
}

/**
 * Scalda la cache Coil (memoria + disco) delle pagine remote successive a [fromIndex]:
 * allo swipe/scroll l'immagine è già pronta invece di una pagina nera che scarica.
 * Best-effort: le pagine locali non ne hanno bisogno, le richieste duplicate le
 * deduplica Coil tramite cache.
 */
private fun prefetchReaderPages(
    context: Context,
    pages: List<ReaderPage>,
    fromIndex: Int,
    spreadRotation: SpreadRotation?,
    splitTallPages: Boolean,
) {
    val first = fromIndex + 1
    val last = (fromIndex + ReaderPrefetchPagesAhead).coerceAtMost(pages.lastIndex)
    for (index in first..last) {
        val page = pages.getOrNull(index) as? ReaderPage.Remote ?: continue
        context.imageLoader.enqueue(
            // Stessa richiesta che farà la pagina quando toccherà a lei, rotazione compresa:
            // con parametri diversi la cache non verrebbe riusata e il prefetch sarebbe sprecato.
            readerImageRequest(
                context = context,
                page = page,
                spreadRotation = spreadRotation,
                splitTallPages = splitTallPages,
            ),
        )
    }
}

private const val ReaderPageItemOffset = 1
private const val MinZoomFlingVelocityPxPerSecond = 120f
private const val ReaderPrefetchPagesAhead = 3

// Ingombro delle barre flottanti nel reader (usato dal padding di LazyColumn e dalla pillola "riprendi").
private val ReaderTopBarReservedHeight = 76.dp
private val ReaderBottomDockReservedHeight = 112.dp

// Ingombro delle pagine non ancora caricate (spinner/errore): evita item ad altezza
// zero in verticale e dà un bersaglio visibile al "tocca per riprovare".
private val ReaderPagePlaceholderMinHeight = 360.dp

// Di quante pagine bisogna tornare indietro rispetto al punto più avanzato
// raggiunto prima che compaia la pillola "riprendi".
private const val ReaderResumeMinPagesBehind = 2
