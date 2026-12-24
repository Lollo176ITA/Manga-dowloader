package com.lorenzo.mangadownloader.ui.library

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.work.WorkInfo
import com.lorenzo.mangadownloader.DownloadWorker
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.data.library.DownloadedChapter
import com.lorenzo.mangadownloader.data.library.DownloadedSeries
import com.lorenzo.mangadownloader.data.sources.MangaSourceCatalog
import java.util.UUID

data class SeriesDownloadStatus(
    val sourceId: String,
    val seriesTitle: String?,
    val mangaUrl: String?,
    val coverUrl: String?,
    val message: String?,
    val doneChapters: Int,
    val totalChapters: Int,
    val state: WorkInfo.State,
    val requestCount: Int,
    /** Tutte le richieste della serie ancora attive: lo stop della card ferma queste. */
    val workIds: List<UUID> = emptyList(),
)

data class LibraryRowItem(
    val key: String,
    val title: String,
    val series: DownloadedSeries?,
    val downloadStatus: SeriesDownloadStatus?,
)

/**
 * Criterio di ordinamento della Libreria, persistito nelle impostazioni (come il sort dei
 * Preferiti). Prima la lista era solo alfabetica, hardcoded.
 */
enum class LibrarySort(@param:StringRes val labelRes: Int) {
    LAST_READ(R.string.enum_library_sort_last_read),
    TITLE_ASC(R.string.enum_library_sort_title_asc),
    UNREAD_FIRST(R.string.enum_library_sort_unread_first),
}

fun buildSeriesDownloadStatuses(workInfos: List<WorkInfo>): Map<String, SeriesDownloadStatus> {
    val sorted = workInfos.sortedBy { statePriority(it.displayState()) }
    val grouped = linkedMapOf<String, MutableList<WorkInfo>>()

    for (workInfo in sorted) {
        val sourceId = workInfo.progress.getString(DownloadWorker.PROGRESS_SOURCE_ID)
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?: workInfo.tagValue(DownloadWorker.TAG_SOURCE_ID_PREFIX)
                ?.trim()
                ?.takeIf(String::isNotBlank)
        val mangaUrl = workInfo.progress.getString(DownloadWorker.PROGRESS_MANGA_URL)
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?: workInfo.tagValue(DownloadWorker.TAG_MANGA_URL_PREFIX)
                ?.trim()
                ?.takeIf(String::isNotBlank)
        val title = workInfo.progress.getString(DownloadWorker.PROGRESS_SERIES_TITLE)
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?: workInfo.tagValue(DownloadWorker.TAG_SERIES_TITLE_PREFIX)
                ?.trim()
                ?.takeIf(String::isNotBlank)
        val key = downloadSeriesKey(sourceId = sourceId, mangaUrl = mangaUrl, title = title) ?: continue
        grouped.getOrPut(key) { mutableListOf() } += workInfo
    }

    return grouped.mapValues { (_, entries) ->
        val workInfo = entries.first()
        SeriesDownloadStatus(
            sourceId = workInfo.progress.getString(DownloadWorker.PROGRESS_SOURCE_ID)
                ?: workInfo.tagValue(DownloadWorker.TAG_SOURCE_ID_PREFIX)
                ?: MangaSourceCatalog.resolveSourceId(
                    null,
                    workInfo.progress.getString(DownloadWorker.PROGRESS_MANGA_URL)
                        ?: workInfo.tagValue(DownloadWorker.TAG_MANGA_URL_PREFIX),
                ),
            seriesTitle = workInfo.progress.getString(DownloadWorker.PROGRESS_SERIES_TITLE)
                ?: workInfo.tagValue(DownloadWorker.TAG_SERIES_TITLE_PREFIX),
            mangaUrl = workInfo.progress.getString(DownloadWorker.PROGRESS_MANGA_URL)
                ?: workInfo.tagValue(DownloadWorker.TAG_MANGA_URL_PREFIX),
            coverUrl = workInfo.tagValue(DownloadWorker.TAG_COVER_URL_PREFIX),
            message = workInfo.progress.getString(DownloadWorker.PROGRESS_MESSAGE),
            doneChapters = workInfo.progress.getInt(DownloadWorker.PROGRESS_DONE_CHAPTERS, -1),
            totalChapters = workInfo.progress.getInt(DownloadWorker.PROGRESS_TOTAL_CHAPTERS, -1),
            state = workInfo.displayState(),
            requestCount = entries.size,
            workIds = entries.map(WorkInfo::id),
        )
    }
}

fun buildLibraryRowItems(
    library: List<DownloadedSeries>,
    downloadStatuses: Map<String, SeriesDownloadStatus>,
    query: String,
    sort: LibrarySort = LibrarySort.TITLE_ASC,
): List<LibraryRowItem> {
    val rows = mutableListOf<LibraryRowItem>()
    val usedStatusKeys = linkedSetOf<String>()

    library.forEach { series ->
        val status = downloadStatusForSeries(downloadStatuses, series)
        downloadSeriesKey(series.sourceId, series.mangaUrl, series.title)
            ?.takeIf { status != null }
            ?.let(usedStatusKeys::add)
        if (query.isBlank() || series.title.contains(query, ignoreCase = true)) {
            rows += LibraryRowItem(
                key = "series:${series.directory.absolutePath}",
                title = series.title,
                series = series,
                downloadStatus = status,
            )
        }
    }

    downloadStatuses.forEach { (key, status) ->
        if (key in usedStatusKeys) {
            return@forEach
        }
        val title = status.seriesTitle?.takeIf(String::isNotBlank) ?: return@forEach
        if (query.isNotBlank() && !title.contains(query, ignoreCase = true)) {
            return@forEach
        }
        rows += LibraryRowItem(
            key = "pending:$key",
            title = title,
            series = null,
            downloadStatus = status,
        )
    }

    return when (sort) {
        LibrarySort.TITLE_ASC -> rows.sortedWith(
            compareBy { it.title.lowercase() },
        )
        // Serie mai aperte (nessun timestamp) in fondo, in ordine alfabetico tra loro.
        LibrarySort.LAST_READ -> rows.sortedWith(
            compareByDescending<LibraryRowItem> { it.lastReadAtMillis() }
                .thenBy { it.title.lowercase() },
        )
        // Le serie con capitoli ancora da leggere prima; i download in arrivo (senza serie)
        // contano come "da leggere".
        LibrarySort.UNREAD_FIRST -> rows.sortedWith(
            compareBy<LibraryRowItem> { it.series?.isFullyRead() ?: false }
                .thenBy { it.title.lowercase() },
        )
    }
}

private fun LibraryRowItem.lastReadAtMillis(): Long =
    series?.chapters?.maxOfOrNull { it.lastReadAtMillis ?: 0L } ?: 0L

private fun downloadStatusForSeries(
    downloadStatuses: Map<String, SeriesDownloadStatus>,
    series: DownloadedSeries,
): SeriesDownloadStatus? {
    val primaryKey = downloadSeriesKey(series.sourceId, series.mangaUrl, series.title)
    if (primaryKey != null) {
        downloadStatuses[primaryKey]?.let { return it }
    }
    return downloadSeriesKey(series.sourceId, null, series.title)?.let(downloadStatuses::get)
}

private fun downloadSeriesKey(
    sourceId: String?,
    mangaUrl: String?,
    title: String?,
): String? {
    return MangaSourceCatalog.identityKeyOrNull(sourceId, mangaUrl, title)
}

private fun statePriority(state: WorkInfo.State): Int {
    return when (state) {
        WorkInfo.State.RUNNING -> 0
        WorkInfo.State.ENQUEUED -> 1
        WorkInfo.State.BLOCKED -> 2
        else -> 3
    }
}

/**
 * Lo stato da mostrare. Un worker che aspetta il turno di un'altra serie è RUNNING per
 * WorkManager, ma per chi guarda la Libreria è in coda.
 */
private fun WorkInfo.displayState(): WorkInfo.State =
    if (state == WorkInfo.State.RUNNING && progress.getBoolean(DownloadWorker.PROGRESS_WAITING, false)) {
        WorkInfo.State.ENQUEUED
    } else {
        state
    }

private fun WorkInfo.tagValue(prefix: String): String? {
    return tags.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)
}

fun DownloadedSeries.isFullyRead(): Boolean {
    return totalChapterCount > 0 && readChapterCount() >= totalChapterCount
}

fun DownloadedSeries.resumeChapter(): DownloadedChapter? {
    return chapters.lastOrNull { it.hasReaderProgress() && !it.isReaderCompleted() }
        ?: chapters.firstOrNull { !it.isRead }
        ?: chapters.lastOrNull()
}

fun DownloadedSeries.readChapterCount(): Int {
    return readChapterIds.size.coerceAtMost(totalChapterCount.coerceAtLeast(0))
}

/** I capitoli **scaricati e già letti**: ciò che si può eliminare per liberare spazio. */
fun DownloadedSeries.readDownloadedChapters(): List<DownloadedChapter> =
    chapters.filter { it.isRead }

/** Byte occupati dai capitoli letti (somma le dimensioni dei file). IO leggero (pochi file). */
fun DownloadedSeries.readChaptersSizeBytes(): Long =
    readDownloadedChapters().sumOf { it.file.length() }

fun DownloadedSeries.readProgressPercent(): Int {
    if (totalChapterCount <= 0) return 0
    return ((readChapterCount() * 100f) / totalChapterCount.toFloat()).toInt()
}

fun DownloadedSeries.readProgressLabel(resources: Resources): String {
    val readCount = readChapterCount()
    return when {
        totalChapterCount <= 0 ->
            resources.getQuantityString(R.plurals.library_read_count, readCount, readCount)
        readCount >= totalChapterCount ->
            resources.getString(R.string.library_progress_completed, readCount, totalChapterCount)
        else -> resources.getString(
            R.string.library_progress_percent,
            readProgressPercent(),
            readCount,
            totalChapterCount,
        )
    }
}

fun DownloadedChapter.hasReaderProgress(): Boolean {
    return readerPageIndex != null
}

fun DownloadedChapter.readerProgressDescription(resources: Resources): String {
    val pageIndex = readerPageIndex
    val pageCount = readerPageCount
    return if (pageIndex != null && pageCount != null && pageCount > 0) {
        resources.getString(R.string.library_resume_from_page, pageIndex + 1, pageCount)
    } else {
        resources.getString(R.string.library_reading_in_progress)
    }
}

fun DownloadedChapter.isReaderCompleted(): Boolean {
    if (!isRead) return false
    val pageIndex = readerPageIndex ?: return true
    val pageCount = readerPageCount ?: return false
    return pageCount > 0 && pageIndex >= pageCount - 1
}
