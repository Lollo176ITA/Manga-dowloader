package com.lorenzo.mangadownloader.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.data.library.DownloadedSeries
import com.lorenzo.mangadownloader.domain.reading.chapterCountLabel
import com.lorenzo.mangadownloader.ui.components.ConfirmationDialog
import com.lorenzo.mangadownloader.ui.components.CoverImage
import com.lorenzo.mangadownloader.ui.components.DeleteReadChaptersDialog
import com.lorenzo.mangadownloader.ui.components.EmptyState
import com.lorenzo.mangadownloader.ui.components.FullScreenLoading
import com.lorenzo.mangadownloader.ui.components.appCardColors
import com.lorenzo.mangadownloader.ui.library.formatBytes
import com.lorenzo.mangadownloader.ui.library.readChaptersSizeBytes
import com.lorenzo.mangadownloader.ui.library.readDownloadedChapters
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class StorageSortOrder { SIZE_DESC, SIZE_ASC, NAME }

data class SeriesStorageInfo(
    val series: DownloadedSeries,
    val sizeBytes: Long,
    /** Byte dei capitoli scaricati e già letti: ciò che "Libera" eliminerebbe. */
    val readBytes: Long,
    val color: Color,
)

@Composable
fun StorageScreen(
    library: List<DownloadedSeries>,
    padding: PaddingValues,
    onOpenSeries: (DownloadedSeries) -> Unit,
    onDeleteSeries: (DownloadedSeries) -> Unit,
    onDeleteReadChapters: (DownloadedSeries) -> Unit,
    onDeleteAllReadChapters: () -> Unit,
) {
    // Le dimensioni si leggono dal filesystem: fuori dal main thread per non
    // bloccare la UI. Si ricalcola quando la libreria cambia (es. dopo un'eliminazione).
    val storageItems by produceState<List<SeriesStorageInfo>?>(initialValue = null, library) {
        value = withContext(Dispatchers.IO) {
            library.map { series ->
                SeriesStorageInfo(
                    series = series,
                    sizeBytes = series.storageSizeBytes(),
                    readBytes = series.readChaptersSizeBytes(),
                    color = seriesColor(series.colorKey()),
                )
            }
        }
    }

    var sortOrder by remember { mutableStateOf(StorageSortOrder.SIZE_DESC) }
    var pendingDeletion by remember { mutableStateOf<DownloadedSeries?>(null) }
    var pendingReadDeletion by remember { mutableStateOf<DownloadedSeries?>(null) }
    var pendingFreeAll by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
    ) {
        when {
            storageItems == null -> {
                FullScreenLoading()
            }
            storageItems.isNullOrEmpty() -> {
                EmptyState(
                    icon = Icons.Default.Storage,
                    title = stringResource(R.string.settings_storage_empty_title),
                    description = stringResource(R.string.settings_storage_empty_desc),
                )
            }
            else -> {
                val items = storageItems.orEmpty()
                val totalBytes = remember(items) { items.sumOf { it.sizeBytes } }
                val barSegments = remember(items) { items.sortedByDescending { it.sizeBytes } }
                val sortedItems = remember(items, sortOrder) { items.sortedByOrder(sortOrder) }
                val freeable = remember(items) { ReadChaptersSummary.of(items) }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                ) {
                    item(key = "header") {
                        StorageHeader(
                            totalBytes = totalBytes,
                            seriesCount = items.size,
                            segments = barSegments,
                            freeable = freeable,
                            onFreeAll = { pendingFreeAll = true },
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }
                    item(key = "sort") {
                        StorageSortChips(
                            selected = sortOrder,
                            onSelect = { sortOrder = it },
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                    itemsIndexed(sortedItems, key = { _, info -> info.series.directory.absolutePath }) { index, info ->
                        StorageSeriesRow(
                            info = info,
                            index = index,
                            count = sortedItems.size,
                            onOpen = { onOpenSeries(info.series) },
                            onDelete = { pendingDeletion = info.series },
                            onDeleteReadChapters = { pendingReadDeletion = info.series },
                        )
                    }
                }

                if (pendingFreeAll) {
                    ConfirmationDialog(
                        title = stringResource(R.string.settings_storage_free_title, formatBytes(freeable.bytes, LocalResources.current)),
                        text = stringResource(
                            R.string.settings_storage_free_text,
                            pluralStringResource(
                                R.plurals.settings_storage_read_chapters,
                                freeable.chapters,
                                freeable.chapters,
                            ),
                            stringResource(R.string.settings_manga_count, freeable.series),
                        ),
                        confirmLabel = stringResource(R.string.common_delete),
                        onDismiss = { pendingFreeAll = false },
                        onConfirm = {
                            pendingFreeAll = false
                            onDeleteAllReadChapters()
                        },
                    )
                }
            }
        }
    }

    pendingDeletion?.let { series ->
        ConfirmationDialog(
            title = stringResource(R.string.settings_storage_delete_manga),
            text = stringResource(R.string.settings_storage_delete_manga_text, series.title),
            confirmLabel = stringResource(R.string.common_delete),
            onDismiss = { pendingDeletion = null },
            onConfirm = {
                pendingDeletion = null
                onDeleteSeries(series)
            },
        )
    }

    pendingReadDeletion?.let { series ->
        val readChapters = remember(series) { series.readDownloadedChapters() }
        val freedBytes = remember(series) { series.readChaptersSizeBytes() }
        DeleteReadChaptersDialog(
            seriesTitle = series.title,
            readCount = readChapters.size,
            freedBytes = freedBytes,
            onDismiss = { pendingReadDeletion = null },
            onConfirm = {
                pendingReadDeletion = null
                onDeleteReadChapters(series)
            },
        )
    }
}

/** Quanto libererebbe "Libera": capitoli letti scaricati, sommati su tutti i manga. */
private data class ReadChaptersSummary(val bytes: Long, val chapters: Int, val series: Int) {
    companion object {
        fun of(items: List<SeriesStorageInfo>): ReadChaptersSummary {
            val withRead = items.filter { info -> info.series.chapters.any { it.isRead } }
            return ReadChaptersSummary(
                bytes = withRead.sumOf { it.readBytes },
                chapters = withRead.sumOf { info -> info.series.chapters.count { it.isRead } },
                series = withRead.size,
            )
        }
    }
}

@Composable
private fun StorageHeader(
    totalBytes: Long,
    seriesCount: Int,
    segments: List<SeriesStorageInfo>,
    freeable: ReadChaptersSummary,
    onFreeAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = appCardColors(),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.settings_storage_used),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formatBytes(totalBytes, LocalResources.current),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.settings_manga_count, seriesCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
            StorageBar(segments = segments, totalBytes = totalBytes)
            HorizontalDivider(
                modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    if (freeable.chapters > 0) {
                        Text(
                            text = stringResource(R.string.settings_storage_freeable, formatBytes(freeable.bytes, LocalResources.current)),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(
                                R.string.settings_storage_freeable_detail,
                                chapterCountLabel(freeable.chapters, LocalResources.current),
                                stringResource(R.string.settings_manga_count, freeable.series),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.settings_storage_nothing_to_free),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                FilledTonalButton(onClick = onFreeAll, enabled = freeable.chapters > 0) {
                    Text(stringResource(R.string.settings_storage_free))
                }
            }
        }
    }
}

@Composable
private fun StorageBar(
    segments: List<SeriesStorageInfo>,
    totalBytes: Long,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(18.dp)
            .clip(MaterialTheme.shapes.large),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        segments.forEach { segment ->
            // Le serie minuscole restano comunque visibili con una quota minima.
            val fraction = if (totalBytes > 0) {
                (segment.sizeBytes.toFloat() / totalBytes).coerceAtLeast(0.015f)
            } else {
                1f / segments.size
            }
            Box(
                modifier = Modifier
                    .weight(fraction)
                    .fillMaxHeight()
                    .background(segment.color),
            )
        }
    }
}

/** Ordinamento a chip: più basso dei segmenti a tutta larghezza, così la lista sale. */
@Composable
private fun StorageSortChips(
    selected: StorageSortOrder,
    onSelect: (StorageSortOrder) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = listOf(
        StorageSortOrder.SIZE_DESC to stringResource(R.string.settings_storage_sort_largest),
        StorageSortOrder.SIZE_ASC to stringResource(R.string.settings_storage_sort_smallest),
        StorageSortOrder.NAME to stringResource(R.string.settings_storage_sort_name),
    )
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (order, label) ->
            val active = selected == order
            FilterChip(
                selected = active,
                onClick = { onSelect(order) },
                label = { Text(label) },
                leadingIcon = if (active) {
                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                } else {
                    null
                },
                shapes = FilterChipDefaults.shapes(),
            )
        }
    }
}

/**
 * Riga di un manga: neutra come le altre liste dell'app. Il colore della serie resta solo
 * come pallino sulla copertina, che la collega al suo pezzo nella barra in alto (prima tutta
 * la card era tinta, e con tante serie la lista diventava un arcobaleno).
 */
@Composable
private fun StorageSeriesRow(
    info: SeriesStorageInfo,
    index: Int,
    count: Int,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onDeleteReadChapters: () -> Unit,
) {
    val series = info.series
    val readDownloaded = series.chapters.count { it.isRead }
    SegmentedListItem(
        // Tap sulla riga: apre la serie per ispezionarla prima di decidere cosa eliminare.
        onClick = onOpen,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        verticalAlignment = Alignment.CenterVertically,
        leadingContent = {
            Box {
                CoverImage(
                    model = series.coverFile,
                    title = series.title,
                    modifier = Modifier
                        .width(40.dp)
                        .height(56.dp)
                        .clip(MaterialTheme.shapes.small),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 4.dp, y = 4.dp)
                        .size(14.dp)
                        .border(2.dp, MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                        .padding(2.dp)
                        .background(info.color, CircleShape),
                )
            }
        },
        supportingContent = { Text(stringResource(R.string.settings_storage_read_progress, readDownloaded, series.chapters.size)) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatBytes(info.sizeBytes, LocalResources.current),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                StorageRowActionsMenu(
                    seriesTitle = series.title,
                    hasReadChapters = readDownloaded > 0,
                    onDelete = onDelete,
                    onDeleteReadChapters = onDeleteReadChapters,
                )
            }
        },
    ) {
        Text(series.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun StorageRowActionsMenu(
    seriesTitle: String,
    hasReadChapters: Boolean,
    onDelete: () -> Unit,
    onDeleteReadChapters: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.settings_storage_actions, seriesTitle),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            if (hasReadChapters) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.settings_storage_delete_read)) },
                    leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onDeleteReadChapters()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.settings_storage_delete_manga)) },
                leadingIcon = {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
                onClick = {
                    expanded = false
                    onDelete()
                },
            )
        }
    }
}

private fun List<SeriesStorageInfo>.sortedByOrder(order: StorageSortOrder): List<SeriesStorageInfo> {
    return when (order) {
        StorageSortOrder.SIZE_DESC -> sortedByDescending { it.sizeBytes }
        StorageSortOrder.SIZE_ASC -> sortedBy { it.sizeBytes }
        StorageSortOrder.NAME -> sortedBy { it.series.title.lowercase(Locale.US) }
    }
}

internal fun DownloadedSeries.storageSizeBytes(): Long {
    return directory.walkTopDown()
        .filter(File::isFile)
        .sumOf(File::length)
}

private fun DownloadedSeries.colorKey(): String = directory.name

/**
 * Colore categorico stabile per manga: la stessa serie ottiene sempre lo stesso
 * colore, così il segmento nella barra e il pallino sulla copertina si corrispondono. I
 * token M3 non offrono N tinte distinte, quindi qui generiamo un colore HSL
 * deterministico calibrato per restare leggibile in light e dark.
 */
internal fun seriesColor(key: String): Color {
    val hue = ((key.hashCode().toLong() and 0xFFFFFFFFL) % 360L).toFloat()
    return Color.hsl(hue = hue, saturation = 0.55f, lightness = 0.55f)
}
