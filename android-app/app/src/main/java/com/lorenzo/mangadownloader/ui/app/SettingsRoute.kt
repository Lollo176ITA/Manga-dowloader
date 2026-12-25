package com.lorenzo.mangadownloader.ui.app

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.core.net.toUri
import com.lorenzo.mangadownloader.BuildConfig
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.MangaUiState
import com.lorenzo.mangadownloader.app.MangaViewModel
import com.lorenzo.mangadownloader.data.anilist.AniListAuth
import com.lorenzo.mangadownloader.ui.settings.SettingsScreen
import kotlinx.coroutines.launch

/** La schermata Impostazioni collegata al ViewModel. */
@Composable
internal fun SettingsRoute(
    state: MangaUiState,
    viewModel: MangaViewModel,
    padding: PaddingValues,
    snackbarHostState: SnackbarHostState,
    notifications: NotificationPermissions,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    SettingsScreen(
        category = state.settingsCategory,
        settings = state.settings,
        sourceHealth = state.sourceHealth,
        isBiometricAvailable = state.isBiometricAvailable,
        notificationsPermissionGranted = notifications.granted,
        aniListViewerName = state.aniList.viewer?.name,
        isAniListConnecting = state.aniList.isConnecting,
        downloadedSeriesCount = state.library.size,
        highlight = state.settingsHighlight,
        onHighlightShown = viewModel::clearSettingsHighlight,
        padding = padding,
        onOpenCategory = viewModel::openSettingsCategory,
        onSelectThemeMode = viewModel::setThemeMode,
        onSelectCardDensity = viewModel::setCardDensity,
        onSelectAnimationLevel = viewModel::setAnimationLevel,
        onToggleDynamicColor = viewModel::setUseDynamicColor,
        onRestartTutorial = viewModel.tutorial::restart,
        onConnectAniList = {
            scope.launch {
                if (!AniListAuth.isConfigured()) {
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.settings_anilist_not_configured),
                    )
                    return@launch
                }
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, viewModel.beginAniListLogin().toUri()),
                    )
                } catch (_: ActivityNotFoundException) {
                    snackbarHostState.showSnackbar(resources.getString(R.string.settings_no_browser))
                }
            }
        },
        onDisconnectAniList = viewModel::disconnectAniList,
        onToggleAniListSync = viewModel::setAniListSyncEnabled,
        onToggleAniListFavoritesSync = viewModel::setAniListFavoritesSyncEnabled,
        onToggleAutoDownload = viewModel::setAutoDownloadEnabled,
        onToggleDownloadOnlyOnWifi = viewModel::setDownloadOnlyOnWifi,
        onTriggerChange = viewModel::setAutoDownloadTriggerChapters,
        onBatchChange = viewModel::setAutoDownloadBatchSize,
        onToggleSmartCleanup = viewModel::setSmartCleanupEnabled,
        onSmartCleanupKeepChange = viewModel::setSmartCleanupKeepPreviousChapters,
        onSelectReadingMode = viewModel::setReadingMode,
        onSelectSpreadPageMode = viewModel::setSpreadPageMode,
        onSelectReaderPageSpacing = viewModel::setReaderPageSpacing,
        onToggleDoubleTapZoom = viewModel::setDoubleTapZoomEnabled,
        onToggleKeepScreenOn = viewModel::setKeepScreenOnEnabled,
        onToggleReaderBrightness = viewModel::setReaderBrightnessEnabled,
        onSetSourceEnabled = viewModel::setSourceEnabled,
        onToggleShowHomeTab = viewModel::setShowHomeTab,
        onToggleParentalControl = viewModel.parental::setEnabled,
        onRequestChangeParentalPin = viewModel.parental::requestChangePin,
        onToggleParentalBiometric = viewModel.parental::setBiometricEnabled,
        onToggleParentalFilteredSearch = viewModel.parental::setAllowFilteredSearch,
        onToggleHideAdultContent = viewModel::setHideAdultContent,
        onToggleCrashReports = viewModel::setCrashReportsEnabled,
        onOpenPrivacyPolicy = rememberPrivacyPolicyOpener(snackbarHostState),
        onToggleLabs = viewModel::setLabsEnabled,
        onToggleDownloadDevUpdates = viewModel::setDownloadDevUpdates,
        onToggleAllowLandscapeRotation = viewModel::setAllowLandscapeRotation,
        onToggleFavoriteNotifications = { enabled ->
            if (enabled && !notifications.granted) {
                // L'attivazione vera avviene nel callback del launcher,
                // solo a permesso concesso: niente switch ON "a vuoto".
                notifications.requestForFavorites()
            } else {
                viewModel.setFavoriteNotificationsEnabled(enabled)
            }
        },
        onOpenStorageManager = viewModel::openStorageManager,
        onOpenBackup = viewModel::openBackup,
        onOpenReportProblem = viewModel::openFeedback,
        appVersion = BuildConfig.VERSION_NAME,
        onOpenChangelog = viewModel::openChangelog,
        onOpenGuide = viewModel::openGuide,
    )
}
