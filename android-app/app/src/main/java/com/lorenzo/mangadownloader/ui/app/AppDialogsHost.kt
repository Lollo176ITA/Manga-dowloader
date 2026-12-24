package com.lorenzo.mangadownloader.ui.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.core.net.toUri
import com.lorenzo.mangadownloader.BuildConfig
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.MangaUiState
import com.lorenzo.mangadownloader.app.MangaViewModel
import com.lorenzo.mangadownloader.data.anilist.AniListScoreFormat
import com.lorenzo.mangadownloader.data.report.CrashReporter
import com.lorenzo.mangadownloader.data.report.FeedbackReporter
import com.lorenzo.mangadownloader.ui.anilist.AniListMatchDialog
import com.lorenzo.mangadownloader.ui.anilist.AniListTrackerDialog
import com.lorenzo.mangadownloader.ui.components.AvailableUpdateDialog
import com.lorenzo.mangadownloader.ui.components.CrashReportConsentDialog
import com.lorenzo.mangadownloader.ui.components.ParentalPinEntryDialog
import com.lorenzo.mangadownloader.ui.components.ParentalPinSetupDialog
import kotlinx.coroutines.launch

/** I dialog comandati dallo stato del ViewModel: PIN, aggiornamento dell'app, AniList. */
@Composable
internal fun AppDialogsHost(
    state: MangaUiState,
    viewModel: MangaViewModel,
    snackbarHostState: SnackbarHostState,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current

    state.parentalPinSetupState?.let { setupState ->
        ParentalPinSetupDialog(
            state = setupState,
            onPinChange = { viewModel.parental.onPinSetupChange(pin = it) },
            onConfirmPinChange = { viewModel.parental.onPinSetupChange(confirmPin = it) },
            onDismiss = viewModel.parental::dismissPinSetup,
            onConfirm = viewModel.parental::confirmPinSetup,
        )
    }

    state.parentalPinEntryState?.let { pinEntryState ->
        ParentalPinEntryDialog(
            state = pinEntryState,
            onPinChange = viewModel.parental::onPinEntryChange,
            onDismiss = viewModel.parental::dismissPinEntry,
            onConfirm = viewModel.parental::confirmPinEntry,
        )
    }

    state.availableUpdate?.let { update ->
        AvailableUpdateDialog(
            update = update,
            isInstalling = state.isInstallingUpdate,
            onDismiss = viewModel::dismissAvailableUpdate,
            onConfirm = viewModel::installAvailableUpdate,
        )
    }

    state.aniList.match?.let { match ->
        AniListMatchDialog(
            match = match,
            onQueryChange = viewModel::onAniListMatchQueryChange,
            onSearch = viewModel::submitAniListMatchSearch,
            onSelect = viewModel::confirmAniListMatch,
            onDismiss = viewModel::dismissAniListMatch,
        )
    }

    state.aniList.trackerKey
        ?.let { key -> state.aniList.trackings[key] }
        ?.let { tracking ->
            AniListTrackerDialog(
                tracking = tracking,
                scoreFormat = state.aniList.viewer?.scoreFormat ?: AniListScoreFormat.POINT_10,
                isSaving = state.aniList.isSavingEntry,
                onSave = viewModel::saveAniListEntry,
                onUnlink = viewModel::unlinkAniListTracking,
                onOpenOnSite = {
                    try {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, tracking.siteUrl().toUri()),
                        )
                    } catch (_: ActivityNotFoundException) {
                        scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.app_no_browser)) }
                    }
                },
                onDismiss = viewModel::dismissAniListTracker,
            )
        }
}

/**
 * Crash del run precedente. Parte solo col consenso dell'utente: finché [reportsEnabled] è `null`
 * si chiede una volta sola, e la risposta vale anche per i crash successivi. Chiudere il dialog
 * senza rispondere rimanda la domanda al prossimo avvio. Se l'invio fallisce il report resta su
 * disco e si ritenta al prossimo avvio.
 */
@Composable
internal fun PendingCrashReportEffect(
    appContext: Context,
    reportsEnabled: Boolean?,
    onAnswer: (Boolean) -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    isConfigured: Boolean = FeedbackReporter.isConfigured(),
    send: suspend (String) -> Boolean = { FeedbackReporter.sendCrashReport(appContext, it) },
) {
    var pendingReport by remember { mutableStateOf(CrashReporter.readLastCrash(appContext)) }
    val report = pendingReport ?: return

    if (isConfigured && reportsEnabled == null) {
        CrashReportConsentDialog(
            onAccept = { onAnswer(true) },
            onDecline = { onAnswer(false) },
            onDismiss = { pendingReport = null },
            onOpenPrivacyPolicy = onOpenPrivacyPolicy,
        )
        return
    }
    LaunchedEffect(report, reportsEnabled) {
        val canSend = isConfigured && reportsEnabled == true
        if (!canSend || send(report)) CrashReporter.clearLastCrash(appContext)
        pendingReport = null
    }
}

/** Apre l'informativa privacy del repository, nella sezione della lingua dell'app. */
@Composable
internal fun rememberPrivacyPolicyOpener(snackbarHostState: SnackbarHostState): () -> Unit {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    return remember(context, resources, scope, snackbarHostState) {
        {
            val url = "https://github.com/${BuildConfig.UPDATE_REPO_OWNER}/${BuildConfig.UPDATE_REPO_NAME}" +
                "/blob/main/PRIVACY.md#${resources.getString(R.string.app_privacy_policy_anchor)}"
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
            } catch (_: ActivityNotFoundException) {
                scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.app_no_browser)) }
            }
        }
    }
}
