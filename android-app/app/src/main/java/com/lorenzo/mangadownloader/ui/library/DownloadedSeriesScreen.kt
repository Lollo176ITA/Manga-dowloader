package com.lorenzo.mangadownloader.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.data.library.DownloadedChapter
import com.lorenzo.mangadownloader.data.library.DownloadedSeries
import com.lorenzo.mangadownloader.domain.reading.localizedChapterLabel
import com.lorenzo.mangadownloader.ui.components.DeleteChapterDialog
import com.lorenzo.mangadownloader.ui.components.DownloadedChapterRow
import com.lorenzo.mangadownloader.ui.components.DownloadedSeriesActionBar
import com.lorenzo.mangadownloader.ui.components.SeriesHeader
import com.lorenzo.mangadownloader.ui.theme.ReadGreen
import com.lorenzo.mangadownloader.ui.tutorial.LocalTutorialAnchor
import com.lorenzo.mangadownloader.ui.tutorial.TutorialAnchor

@Composable
fun DownloadedSeriesScreen(
    series: DownloadedSeries,
    padding: PaddingValues,
    onOpenChapter: (DownloadedChapter) -> Unit,
    onDeleteChapter: (DownloadedChapter) -> Unit,
    onSetChapterRead: (DownloadedChapter, Boolean) -> Unit,
    onMarkReadUpTo: (DownloadedChapter) -> Unit,
) {
    val isFullyRead = series.isFullyRead()
    var chapterPendingDelete by remember { mutableStateOf<DownloadedChapter?>(null) }
    val firstChapter = remember(series) { series.chapters.firstOrNull() }
    val resumeChapter = remember(series) { series.resumeChapter() }

    // All'apertura della serie atterra sul punto di lettura, non sempre sul capitolo 1: con
    // centinaia di capitoli il segnalibro può essere molto più in basso. Una riga di contesto
    // sopra. Keyed sulla cartella (identità serie) così non riscrolla a ogni refresh/eliminazione.
    val listState = rememberLazyListState()
    LaunchedEffect(series.directory.absolutePath) {
        val resume = series.resumeChapter() ?: return@LaunchedEffect
        val index = series.chapters.indexOf(resume)
        if (index > 0) {
            listState.scrollToItem((index - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
    ) {
        SeriesHeader(
            coverModel = series.coverFile,
            title = series.title,
            subtitle = pluralStringResource(
                R.plurals.library_downloaded_chapters,
                series.chapters.size,
                series.chapters.size,
            ),
            status = if (isFullyRead) stringResource(R.string.common_progress_completed) else null,
            statusColor = ReadGreen,
        )

        val anchorFor = LocalTutorialAnchor.current
        val firstChapterPath = series.chapters.firstOrNull()?.relativePath
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(series.chapters, key = { it.relativePath }) { chapter ->
                val chapterModifier = if (chapter.relativePath == firstChapterPath) {
                    anchorFor(TutorialAnchor.DOWNLOADED_CHAPTER_FIRST)
                } else {
                    Modifier
                }
                Box(modifier = chapterModifier) {
                    DownloadedChapterRow(
                        chapter = chapter,
                        onOpen = { onOpenChapter(chapter) },
                        onDelete = { chapterPendingDelete = chapter },
                        onSetRead = { read -> onSetChapterRead(chapter, read) },
                        onMarkReadUpTo = { onMarkReadUpTo(chapter) },
                    )
                }
            }
        }

        val downloadedCount = series.chapters.size
        DownloadedSeriesActionBar(
            readCount = series.readChapterCount().coerceAtMost(downloadedCount),
            totalCount = downloadedCount,
            firstChapter = firstChapter,
            resumeChapter = resumeChapter,
            onOpenChapter = onOpenChapter,
        )
    }

    chapterPendingDelete?.let { chapter ->
        DeleteChapterDialog(
            chapterTitle = localizedChapterLabel(chapter.title, LocalResources.current),
            onDismiss = { chapterPendingDelete = null },
            onConfirm = {
                chapterPendingDelete = null
                onDeleteChapter(chapter)
            },
        )
    }
}
