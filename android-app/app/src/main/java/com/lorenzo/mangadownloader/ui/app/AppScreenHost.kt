package com.lorenzo.mangadownloader.ui.app

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.AppTip
import com.lorenzo.mangadownloader.app.MangaUiState
import com.lorenzo.mangadownloader.app.MangaViewModel
import com.lorenzo.mangadownloader.app.Screen
import com.lorenzo.mangadownloader.app.currentScreen
import com.lorenzo.mangadownloader.app.hidesAdultContent
import com.lorenzo.mangadownloader.app.withoutAdultContent
import com.lorenzo.mangadownloader.data.model.ChapterEntry
import com.lorenzo.mangadownloader.data.model.MangaDetails
import com.lorenzo.mangadownloader.data.model.ReaderChapter
import com.lorenzo.mangadownloader.data.report.FeedbackReporter
import com.lorenzo.mangadownloader.domain.series.FavoriteReadingState
import com.lorenzo.mangadownloader.domain.series.LibraryMatching
import com.lorenzo.mangadownloader.domain.series.detailResume
import com.lorenzo.mangadownloader.ui.detail.DetailScreen
import com.lorenzo.mangadownloader.ui.history.HistoryScreen
import com.lorenzo.mangadownloader.ui.history.StatsScreen
import com.lorenzo.mangadownloader.ui.home.DiscoverGenreScreen
import com.lorenzo.mangadownloader.ui.info.ChangelogScreen
import com.lorenzo.mangadownloader.ui.info.GuideScreen
import com.lorenzo.mangadownloader.ui.info.ReportProblemScreen
import com.lorenzo.mangadownloader.ui.library.DownloadedSeriesScreen
import com.lorenzo.mangadownloader.ui.library.SeriesDownloadStatus
import com.lorenzo.mangadownloader.ui.reader.ReaderScreen
import com.lorenzo.mangadownloader.ui.reader.SpreadPageMode
import com.lorenzo.mangadownloader.ui.settings.BackupScreen
import com.lorenzo.mangadownloader.ui.settings.StorageScreen
import com.lorenzo.mangadownloader.ui.tutorial.TipCard
import com.lorenzo.mangadownloader.ui.updates.UpdatesScreen
import kotlinx.coroutines.launch

/**
 * La schermata corrente (vedi [currentScreen]) coi suoi collegamenti al ViewModel. Le tre più
 * cablate stanno in file propri: [AppTabsPager], [SettingsRoute] e, qui sotto, [DetailRoute].
 */
@Composable
internal fun AppScreenHost(
    state: MangaUiState,
    viewModel: MangaViewModel,
    padding: PaddingValues,
    snackbarHostState: SnackbarHostState,
    pagerState: PagerState,
    showPager: Boolean,
    readerFullscreen: Boolean,
    onToggleReaderFullscreen: () -> Unit,
    homeEditMode: Boolean,
    favoriteReadingStates: Map<String, FavoriteReadingState>,
    favoriteAutoReadingStates: Map<String, FavoriteReadingState>,
    downloadStatuses: Map<String, SeriesDownloadStatus>,
    notifications: NotificationPermissions,
    backupActions: BackupActions,
    onStartDownload: (MangaDetails, ChapterEntry, ChapterEntry) -> Unit,
    goToSearchTab: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val selectedManga = state.selected
    val selectedSeries = state.selectedDownloadedSeries

    val enableFavoriteNotifications = {
        if (notifications.granted) {
            viewModel.setFavoriteNotificationsEnabled(true)
        } else {
            notifications.requestForFavorites()
        }
    }

    when (state.currentScreen()) {
        Screen.Reader -> {
            // Il capitolo cambia a ogni pagina solo per l'avanzamento, che al reader non
            // serve: `remember` confronta per uguaglianza e restituisce la stessa istanza
            // finché il capitolo resta quello, così ReaderScreen salta la ricomposizione
            // mentre si sfoglia.
            val chapterWithoutProgress = state.readerChapter?.withoutReaderProgress()
            val readerChapter = remember(chapterWithoutProgress) { chapterWithoutProgress }
            // Da "Riprendi" o dal widget non c'è né un dettaglio né una serie selezionata:
            // il titolo si ricava dalla serie in libreria che contiene il capitolo.
            val downloadedSeriesDir = state.readerChapter
                ?.takeIf { it.streamingChapter == null }
                ?.relativePath
                ?.substringBefore('/')
            val librarySeriesTitle = remember(downloadedSeriesDir, state.library) {
                downloadedSeriesDir?.let { dir ->
                    state.library.firstOrNull { it.directory.name == dir }?.title
                }
            }
            val seriesTitle = state.readerChapter?.streamingChapter?.mangaTitle
                ?: librarySeriesTitle
                ?: state.selected?.title
                ?: state.selectedDownloadedSeries?.title
            // Leggendo in streaming si può tenere il capitolo: le pagine sono già state
            // scaricate per mostrarlo, quindi salvarlo è a un tocco invece che a un giro
            // completo (esci → dettaglio → selettore intervallo).
            val saveStreamingChapter = state.readerChapter?.streamingChapter?.let { streaming ->
                {
                    onStartDownload(
                        MangaDetails(
                            sourceId = streaming.sourceId,
                            title = streaming.mangaTitle,
                            // La copertina correda la serie salvata: si prende dal dettaglio da cui
                            // siamo entrati, e solo se è la stessa serie.
                            coverUrl = state.selected
                                ?.takeIf { it.mangaUrl == streaming.mangaUrl }
                                ?.coverUrl,
                            mangaUrl = streaming.mangaUrl,
                            chapters = streaming.chapters,
                        ),
                        streaming.chapter,
                        streaming.chapter,
                    )
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            resources.getString(R.string.app_chapter_added_to_downloads),
                        )
                    }
                    Unit
                }
            }
            ReaderScreen(
                seriesTitle = seriesTitle,
                chapter = readerChapter,
                previousChapter = state.readerPreviousChapter,
                nextChapter = state.readerNextChapter,
                pages = state.readerPages,
                isLoading = state.isLoadingReader,
                readingMode = state.readerReadingMode,
                spreadPageMode = state.readerSpreadPageMode,
                readerBrightnessEnabled = state.settings.readerBrightnessEnabled,
                readerBrightness = state.settings.readerBrightness,
                readerPageSpacingDp = state.settings.readerPageSpacingDp,
                doubleTapZoomEnabled = state.settings.doubleTapZoomEnabled,
                keepScreenOnEnabled = state.settings.keepScreenOnEnabled,
                allowLandscapeRotation = state.settings.allowLandscapeRotation,
                fullscreen = readerFullscreen,
                initialPageIndex = state.readerInitialPageIndex,
                onBack = viewModel::handleBack,
                onSaveStreamingChapter = saveStreamingChapter,
                onOpenPrevious = viewModel::openPreviousReaderChapter,
                onOpenNext = viewModel::openNextReaderChapter,
                onPageVisible = viewModel::saveReaderPagePosition,
                onToggleFullscreen = onToggleReaderFullscreen,
                onRetry = viewModel::retryReaderLoad,
                onSelectReadingMode = viewModel::setReaderReadingMode,
                onSelectSpreadPageMode = viewModel::setReaderSpreadPageMode,
                onReaderBrightnessChange = viewModel::previewReaderBrightness,
                onReaderBrightnessChangeFinished = viewModel::commitReaderBrightness,
                onSelectReaderPageSpacing = viewModel::setReaderPageSpacing,
                onToggleDoubleTapZoom = viewModel::setDoubleTapZoomEnabled,
                onToggleKeepScreenOn = viewModel::setKeepScreenOnEnabled,
                onToggleAllowLandscapeRotation = viewModel::setAllowLandscapeRotation,
                tip = if (AppTip.READER in state.settings.seenTips) {
                    null
                } else {
                    {
                        TipCard(
                            text = stringResource(R.string.tip_reader),
                            onDismiss = { viewModel.tutorial.dismissTip(AppTip.READER) },
                        )
                    }
                },
            )
        }
        Screen.StorageManager -> {
            StorageScreen(
                library = state.library,
                padding = padding,
                onOpenSeries = viewModel::selectDownloadedSeries,
                onDeleteSeries = viewModel::deleteDownloadedSeries,
                onDeleteReadChapters = viewModel::deleteReadChapters,
                onDeleteAllReadChapters = viewModel::deleteAllReadChapters,
            )
        }
        Screen.Updates -> {
            UpdatesScreen(
                events = state.favoriteUpdates,
                checkEnabled = state.settings.favoriteNewChapterNotificationsEnabled,
                padding = padding,
                onSelect = viewModel::openMangaFromUpdate,
                onEnableCheck = enableFavoriteNotifications,
                onOpenFavorites = viewModel::openFavoritesFromUpdates,
            )
        }
        Screen.History -> {
            HistoryScreen(
                memory = state.readingMemory,
                library = state.library,
                padding = padding,
                onOpenChapter = viewModel::openReader,
                onResumeStreamingChapter = viewModel::resumeStreamingChapter,
            )
        }
        Screen.Stats -> {
            StatsScreen(
                state = state,
                padding = padding,
                onOpenSeries = viewModel::selectDownloadedSeries,
            )
        }
        Screen.DiscoverGenre -> {
            DiscoverGenreScreen(
                discovery = if (state.settings.hidesAdultContent()) {
                    state.discovery.withoutAdultContent()
                } else {
                    state.discovery
                },
                padding = padding,
                onPick = viewModel::onPickAniListManga,
                onShowInfo = viewModel::showDiscoveryInfo,
                onDismissInfo = viewModel::dismissDiscoveryInfo,
                onRetry = {
                    state.discovery.selectedGenre?.let(viewModel::loadDiscoverGenre)
                },
            )
        }
        Screen.Backup -> {
            BackupScreen(
                padding = padding,
                onExport = backupActions.onExport,
                onImportMerge = backupActions.onImportMerge,
                onImportReplace = backupActions.onImportReplace,
            )
        }
        Screen.Feedback -> {
            ReportProblemScreen(
                padding = padding,
                onResult = { ok ->
                    scope.launch {
                        if (ok) {
                            viewModel.closeFeedback()
                            snackbarHostState.showSnackbar(resources.getString(R.string.report_sent))
                        } else {
                            snackbarHostState.showSnackbar(
                                if (!FeedbackReporter.isConfigured()) {
                                    resources.getString(R.string.report_not_configured_short)
                                } else {
                                    resources.getString(R.string.report_send_failed)
                                },
                            )
                        }
                    }
                },
            )
        }
        Screen.Settings, Screen.SettingsCategory -> {
            SettingsRoute(
                state = state,
                viewModel = viewModel,
                padding = padding,
                snackbarHostState = snackbarHostState,
                notifications = notifications,
            )
        }
        Screen.Changelog -> {
            ChangelogScreen(padding = padding)
        }
        Screen.Guide -> {
            GuideScreen(padding = padding)
        }
        Screen.Detail -> if (selectedManga != null) {
            DetailRoute(
                state = state,
                details = selectedManga,
                viewModel = viewModel,
                padding = padding,
                onStartDownload = onStartDownload,
            )
        }
        Screen.DownloadedSeries -> if (selectedSeries != null) {
            DownloadedSeriesScreen(
                series = selectedSeries,
                padding = padding,
                onOpenChapter = viewModel::openReader,
                onDeleteChapter = viewModel::deleteDownloadedChapter,
                onSetChapterRead = viewModel::setChapterRead,
                onMarkReadUpTo = viewModel::markChaptersReadUpTo,
            )
        }
        Screen.Tabs -> {
            AppTabsPager(
                state = state,
                viewModel = viewModel,
                padding = padding,
                snackbarHostState = snackbarHostState,
                pagerState = pagerState,
                userScrollEnabled = showPager,
                homeEditMode = homeEditMode,
                favoriteReadingStates = favoriteReadingStates,
                favoriteAutoReadingStates = favoriteAutoReadingStates,
                downloadStatuses = downloadStatuses,
                goToSearchTab = goToSearchTab,
                onEnableFavoriteNotifications = enableFavoriteNotifications,
            )
        }
    }
}

@Composable
private fun DetailRoute(
    state: MangaUiState,
    details: MangaDetails,
    viewModel: MangaViewModel,
    padding: PaddingValues,
    onStartDownload: (MangaDetails, ChapterEntry, ChapterEntry) -> Unit,
) {
    val linkBindings = state.selectedSeriesLink?.sources.orEmpty()
    val downloadedChapterKeys = remember(details, state.library, linkBindings) {
        LibraryMatching.downloadedChapterKeys(details, state.library, linkBindings)
    }
    val readChapterIds = remember(details, state.library, state.selectedMangaReadChapterIds, linkBindings) {
        state.selectedMangaReadChapterIds +
            LibraryMatching.downloadedReadChapterIds(details, state.library, linkBindings)
    }
    val resume = remember(details, readChapterIds, state.readingMemory, state.library, linkBindings) {
        detailResume(
            details = details,
            readChapterIds = readChapterIds,
            memory = state.readingMemory,
            downloaded = LibraryMatching.matchingDownloadedSeries(details, state.library, linkBindings),
        )
    }
    val aniListTracking = remember(details, state.aniList.trackings, state.selectedSeriesKey) {
        state.selectedSeriesKey?.let { state.aniList.trackings[it] }
    }
    DetailScreen(
        details = details,
        isLoading = state.isLoadingDetails,
        padding = padding,
        downloadedChapterKeys = downloadedChapterKeys,
        readChapterIds = readChapterIds,
        autoDownloadEnabled = state.settings.autoDownloadEnabled,
        showSourceSelector = state.selectedSeriesLink != null,
        sourceOptions = state.sourceOptions,
        onOpenSourceMenu = viewModel::loadSourceOptions,
        onSwitchSource = viewModel::switchSource,
        showAniListTracking = state.aniList.viewer != null,
        aniListTracking = aniListTracking,
        onLinkAniList = viewModel::openAniListMatch,
        onOpenAniListTracker = viewModel::openAniListTracker,
        onStart = onStartDownload,
        onReadChapter = viewModel::openChapterFromDetail,
        resume = resume,
        onSetChaptersRead = viewModel::setDetailChaptersRead,
        onEnableAutoDownload = { viewModel.setAutoDownloadEnabled(true) },
        tip = if (AppTip.DETAIL in state.settings.seenTips) {
            null
        } else {
            {
                TipCard(
                    text = stringResource(R.string.tip_detail),
                    onDismiss = { viewModel.tutorial.dismissTip(AppTip.DETAIL) },
                )
            }
        },
    )
}

/** Il capitolo senza l'avanzamento di lettura (pagina, totale, ultimo accesso). */
private fun ReaderChapter.withoutReaderProgress(): ReaderChapter = copy(
    readerPageIndex = null,
    readerPageCount = null,
    downloadedChapter = downloadedChapter?.copy(
        readerPageIndex = null,
        readerPageCount = null,
        lastReadAtMillis = null,
    ),
)
