package com.lorenzo.mangadownloader.ui.app

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalResources
import com.lorenzo.mangadownloader.DownloadWorker
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.userFacingErrorMessage
import com.lorenzo.mangadownloader.data.model.ChapterEntry
import com.lorenzo.mangadownloader.data.model.MangaDetails
import com.lorenzo.mangadownloader.domain.reading.localizedLabel
import com.lorenzo.mangadownloader.showAutoDismissSnackbar
import kotlinx.coroutines.launch

/**
 * Azione "scarica da [ChapterEntry] a [ChapterEntry]": mette in coda il download, chiede il
 * permesso notifiche se manca e offre il salto in Libreria, dove vivono progresso, coda e stop.
 */
@Composable
internal fun rememberStartDownload(
    appContext: Context,
    snackbarHostState: SnackbarHostState,
    notifications: NotificationPermissions,
    onQueued: (MangaDetails) -> Unit,
    onOpenLibrary: () -> Unit,
): (MangaDetails, ChapterEntry, ChapterEntry) -> Unit {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    return { details, startChapter, endChapter ->
        val firstUrl = startChapter.url.trim()
        val lastUrl = endChapter.url.trim()
        if (firstUrl.isBlank()) {
            scope.launch {
                snackbarHostState.showSnackbar(resources.getString(R.string.app_invalid_url))
            }
        } else {
            try {
                notifications.requestForDownloadIfMissing()
                DownloadWorker.enqueue(
                    context = appContext,
                    firstUrl = firstUrl,
                    lastUrl = lastUrl,
                    sourceId = details.sourceId,
                    seriesTitle = details.title,
                    mangaUrl = details.mangaUrl,
                    coverUrl = details.coverUrl,
                )
                onQueued(details)
                scope.launch {
                    val result = snackbarHostState.showAutoDismissSnackbar(
                        message = if (startChapter.url == endChapter.url) {
                            resources.getString(
                                R.string.app_download_queued,
                                startChapter.localizedLabel(resources),
                            )
                        } else {
                            resources.getString(
                                R.string.app_download_queued_range,
                                startChapter.localizedLabel(resources),
                                endChapter.localizedLabel(resources),
                            )
                        },
                        actionLabel = resources.getString(R.string.common_library),
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        onOpenLibrary()
                    }
                }
            } catch (exc: Exception) {
                scope.launch {
                    snackbarHostState.showSnackbar(
                        userFacingErrorMessage(
                            resources,
                            exc,
                            resources.getString(R.string.app_download_start_failed),
                        ),
                    )
                }
            }
        }
    }
}
