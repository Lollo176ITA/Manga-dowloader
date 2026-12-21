package com.lorenzo.mangadownloader.ui.library

import android.content.res.Resources
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.data.library.DownloadedSeries
import com.lorenzo.mangadownloader.domain.appLocale
import com.lorenzo.mangadownloader.ui.components.ConfirmationDialog
import com.lorenzo.mangadownloader.ui.components.CoverImage
import com.lorenzo.mangadownloader.ui.components.DeleteReadChaptersDialog
import com.lorenzo.mangadownloader.ui.components.SeriesActionsMenu
import com.lorenzo.mangadownloader.ui.components.SeriesDownloadSummary
import com.lorenzo.mangadownloader.ui.components.appCardColors
import com.lorenzo.mangadownloader.ui.theme.ReadGreen
import java.io.File

@Composable
fun LibrarySeriesCard(
    row: LibraryRowItem,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onDeleteReadChapters: () -> Unit,
    onStopDownloads: () -> Unit,
    onMarkAllRead: () -> Unit,
) {
    val series = row.series
    val downloadStatus = row.downloadStatus
    val isFullyRead = series?.isFullyRead() == true
    var menuExpanded by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showDeleteReadDialog by remember { mutableStateOf(false) }
    val resources = LocalResources.current
    // Capitoli letti eliminabili: se zero, la voce di menu non compare.
    val readChapters = remember(series) { series?.readDownloadedChapters().orEmpty() }

    Card(
        modifier = if (series != null) {
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
        } else {
            Modifier.fillMaxWidth()
        },
        shape = MaterialTheme.shapes.large,
        colors = appCardColors(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverImage(
                model = series?.coverFile ?: downloadStatus?.coverUrl,
                title = row.title,
                modifier = Modifier
                    .width(84.dp)
                    .height(118.dp)
                    .clip(MaterialTheme.shapes.large),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when {
                        series != null -> pluralStringResource(
                            R.plurals.library_downloaded_chapters,
                            series.chapters.size,
                            series.chapters.size,
                        )
                        downloadStatus?.totalChapters?.let { it > 0 } == true -> stringResource(R.string.library_download_started)
                        else -> stringResource(R.string.library_queued)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                series?.let {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = it.readProgressLabel(resources),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isFullyRead) ReadGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                downloadStatus?.let { status ->
                    Spacer(modifier = Modifier.height(6.dp))
                    SeriesDownloadSummary(
                        status = status,
                        onStopDownloads = onStopDownloads,
                    )
                }
            }
            Box(
                modifier = Modifier.width(48.dp),
                contentAlignment = Alignment.TopEnd,
            ) {
                if (series != null) {
                    SeriesActionsMenu(
                        expanded = menuExpanded,
                        onExpand = { menuExpanded = true },
                        onDismiss = { menuExpanded = false },
                        onShowInfo = {
                            menuExpanded = false
                            showInfoDialog = true
                        },
                        onDelete = {
                            menuExpanded = false
                            showDeleteDialog = true
                        },
                        onDeleteReadChapters = if (readChapters.isNotEmpty()) {
                            {
                                menuExpanded = false
                                showDeleteReadDialog = true
                            }
                        } else {
                            null
                        },
                        // Visibile solo se resta qualcosa da leggere.
                        onMarkAllRead = if (!isFullyRead) {
                            {
                                menuExpanded = false
                                onMarkAllRead()
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }

    if (showInfoDialog && series != null) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text(series.title) },
            text = { Text(buildSeriesInfoText(series, resources)) },
            shape = MaterialTheme.shapes.extraLarge,
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) {
                    Text(stringResource(R.string.common_close))
                }
            },
        )
    }

    if (showDeleteDialog && series != null) {
        ConfirmationDialog(
            title = stringResource(R.string.library_delete_manga_title),
            text = stringResource(R.string.library_delete_manga_text, series.title),
            confirmLabel = stringResource(R.string.common_delete),
            onDismiss = { showDeleteDialog = false },
            onConfirm = {
                showDeleteDialog = false
                onDelete()
            },
        )
    }

    if (showDeleteReadDialog && series != null) {
        val freedBytes = remember(series) { readChapters.sumOf { it.file.length() } }
        DeleteReadChaptersDialog(
            seriesTitle = series.title,
            readCount = readChapters.size,
            freedBytes = freedBytes,
            onDismiss = { showDeleteReadDialog = false },
            onConfirm = {
                showDeleteReadDialog = false
                onDeleteReadChapters()
            },
        )
    }
}

private fun buildSeriesInfoText(series: DownloadedSeries, resources: Resources): String {
    val totalSizeBytes = series.directory.walkTopDown()
        .filter(File::isFile)
        .sumOf(File::length)
    return buildString {
        appendLine(resources.getString(R.string.library_info_downloaded, series.chapters.size))
        appendLine(resources.getString(R.string.library_info_total, series.totalChapterCount))
        appendLine(resources.getString(R.string.library_info_progress, series.readProgressLabel(resources)))
        appendLine(resources.getString(R.string.library_info_size, formatBytes(totalSizeBytes, resources)))
        appendLine(resources.getString(R.string.library_info_path, series.directory.absolutePath))
        series.mangaUrl?.takeIf(String::isNotBlank)?.let { url ->
            appendLine(resources.getString(R.string.library_info_source, url))
        }
    }.trim()
}

internal fun formatBytes(bytes: Long, resources: Resources): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = -1
    while (value >= 1024 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex += 1
    }
    return String.format(resources.appLocale(), "%.1f %s", value, units[unitIndex])
}
