package com.lorenzo.mangadownloader.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.MangaUiState
import com.lorenzo.mangadownloader.data.library.DownloadedChapter
import com.lorenzo.mangadownloader.data.library.DownloadedSeries
import com.lorenzo.mangadownloader.domain.reading.mostRecentInProgressChapter
import com.lorenzo.mangadownloader.ui.components.ConfirmationDialog
import com.lorenzo.mangadownloader.ui.components.EmptyState
import com.lorenzo.mangadownloader.ui.components.FittingLabels
import com.lorenzo.mangadownloader.ui.components.FullScreenLoading
import com.lorenzo.mangadownloader.ui.components.SearchField
import com.lorenzo.mangadownloader.ui.components.SegmentedIconSpace
import com.lorenzo.mangadownloader.ui.components.SegmentedLabelPadding
import com.lorenzo.mangadownloader.ui.components.icon
import com.lorenzo.mangadownloader.ui.home.ContinueReadingCard
import com.lorenzo.mangadownloader.ui.tutorial.LocalTutorialAnchor
import com.lorenzo.mangadownloader.ui.tutorial.TutorialAnchor

@Composable
fun LibraryScreen(
    state: MangaUiState,
    downloadStatuses: Map<String, SeriesDownloadStatus>,
    padding: PaddingValues,
    onOpenSeries: (DownloadedSeries) -> Unit,
    onDeleteSeries: (DownloadedSeries) -> Unit,
    onDeleteReadChapters: (DownloadedSeries) -> Unit,
    onQueryChange: (String) -> Unit,
    onBrowse: () -> Unit,
    onStopDownloads: () -> Unit,
    onStopSeriesDownload: (SeriesDownloadStatus) -> Unit,
    onResume: (DownloadedChapter) -> Unit,
    onSelectSort: (LibrarySort) -> Unit,
    onMarkAllRead: (DownloadedSeries) -> Unit,
) {
    val rows = remember(state.library, state.libraryQuery, downloadStatuses, state.settings.librarySort) {
        buildLibraryRowItems(
            library = state.library,
            downloadStatuses = downloadStatuses,
            query = state.libraryQuery.trim(),
            sort = state.settings.librarySort,
        )
    }
    val hasActiveDownloads = remember(downloadStatuses) {
        downloadStatuses.values.any(::isActiveDownload)
    }
    // Il FAB ferma TUTTI i download, lo stop della card solo quella serie. Entrambi con
    // conferma: il pulsante della card è piccolo e un tap cieco interromperebbe un download
    // magari lungo (i capitoli già salvati restano, ma la coda va rifatta a mano).
    var showStopConfirm by remember { mutableStateOf(false) }
    val requestStopDownloads = { showStopConfirm = true }
    var seriesToStop by remember { mutableStateOf<LibraryRowItem?>(null) }
    val activeSeriesCount = remember(downloadStatuses) {
        downloadStatuses.values.count(::isActiveDownload)
    }
    // "Continua a leggere": mostrata solo senza filtro di ricerca attivo.
    val continueItem = remember(state.library) { state.library.mostRecentInProgressChapter() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SearchField(
                value = state.libraryQuery,
                placeholder = stringResource(R.string.library_search_placeholder),
                onValueChange = onQueryChange,
            )

            // Ordinamento persistito (come Preferiti e Gestione memoria): prima la lista
            // era solo alfabetica. Visibile solo quando c'è qualcosa da ordinare.
            if (state.library.isNotEmpty()) {
                LibrarySortPicker(
                    selected = state.settings.librarySort,
                    onSelect = onSelectSort,
                )
            }

            when {
                state.isLoadingLibrary && rows.isEmpty() -> {
                    FullScreenLoading()
                }
                rows.isEmpty() && state.library.isEmpty() && downloadStatuses.isEmpty() -> {
                    EmptyState(
                        icon = Icons.AutoMirrored.Filled.LibraryBooks,
                        title = stringResource(R.string.library_empty_title),
                        description = stringResource(R.string.library_empty_description),
                        actionLabel = stringResource(R.string.library_empty_action),
                        onAction = onBrowse,
                    )
                }
                rows.isEmpty() -> {
                    EmptyState(
                        icon = Icons.Default.SearchOff,
                        title = stringResource(R.string.library_no_match_title),
                        actionLabel = stringResource(R.string.library_clear_search),
                        onAction = { onQueryChange("") },
                    )
                }
                else -> {
                    val anchorFor = LocalTutorialAnchor.current
                    val firstKey = rows.first().key
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 16.dp,
                            bottom = if (hasActiveDownloads) 96.dp else 16.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (continueItem != null && state.libraryQuery.isBlank()) {
                            item(key = "continue-reading") {
                                ContinueReadingCard(
                                    item = continueItem,
                                    onResume = onResume,
                                )
                            }
                        }
                        items(rows, key = { it.key }) { row ->
                            val rowModifier = if (row.key == firstKey) {
                                anchorFor(TutorialAnchor.LIBRARY_SERIES_FIRST)
                            } else {
                                Modifier
                            }
                            Box(modifier = rowModifier) {
                                LibrarySeriesCard(
                                    row = row,
                                    onClick = { row.series?.let(onOpenSeries) },
                                    onDelete = { row.series?.let(onDeleteSeries) },
                                    onDeleteReadChapters = { row.series?.let(onDeleteReadChapters) },
                                    onStopDownloads = { seriesToStop = row },
                                    onMarkAllRead = { row.series?.let(onMarkAllRead) },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (hasActiveDownloads) {
            ExtendedFloatingActionButton(
                onClick = requestStopDownloads,
                // Il testo di questo FAB per TalkBack non esiste (Material 3 lo esclude, perché
                // può richiudersi): il nome del pulsante è la descrizione dell'icona.
                icon = {
                    Icon(Icons.Default.Stop, contentDescription = stringResource(R.string.library_stop_downloads))
                },
                text = { Text(stringResource(R.string.library_stop_downloads)) },
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            )
        }
    }

    seriesToStop?.let { row ->
        val status = row.downloadStatus
        ConfirmationDialog(
            title = stringResource(R.string.library_stop_dialog_title),
            text = stringResource(R.string.library_stop_series_text, row.title),
            confirmLabel = stringResource(R.string.library_stop_confirm),
            onDismiss = { seriesToStop = null },
            onConfirm = {
                seriesToStop = null
                status?.let(onStopSeriesDownload)
            },
        )
    }

    if (showStopConfirm) {
        val text = if (activeSeriesCount > 1) {
            pluralStringResource(R.plurals.library_stop_all_text, activeSeriesCount, activeSeriesCount)
        } else {
            stringResource(R.string.library_stop_current_text)
        }
        ConfirmationDialog(
            title = stringResource(R.string.library_stop_dialog_title),
            text = text,
            confirmLabel = stringResource(R.string.library_stop_confirm),
            onDismiss = { showStopConfirm = false },
            onConfirm = {
                showStopConfirm = false
                onStopDownloads()
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibrarySortPicker(
    selected: LibrarySort,
    onSelect: (LibrarySort) -> Unit,
) {
    FittingLabels(
        labels = LibrarySort.entries.map { stringResource(it.labelRes) },
        style = MaterialTheme.typography.labelLarge,
        iconSpace = SegmentedIconSpace,
        modifier = Modifier.padding(horizontal = 16.dp),
    ) { showIcons, labelStyle ->
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            LibrarySort.entries.forEachIndexed { index, sort ->
                val active = selected == sort
                SegmentedButton(
                    selected = active,
                    onClick = { onSelect(sort) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = LibrarySort.entries.size,
                    ),
                    contentPadding = SegmentedLabelPadding,
                    icon = { if (showIcons) SegmentedButtonDefaults.Icon(active = active) },
                    label = {
                        Text(stringResource(sort.labelRes), style = labelStyle, maxLines = 1, softWrap = false)
                    },
                )
            }
        }
    }
}

private fun isActiveDownload(status: SeriesDownloadStatus): Boolean {
    return status.state == androidx.work.WorkInfo.State.RUNNING ||
        status.state == androidx.work.WorkInfo.State.ENQUEUED ||
        status.state == androidx.work.WorkInfo.State.BLOCKED
}
