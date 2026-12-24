package com.lorenzo.mangadownloader.domain.series

import com.lorenzo.mangadownloader.data.library.DownloadStorage
import com.lorenzo.mangadownloader.data.library.DownloadedChapter
import com.lorenzo.mangadownloader.data.library.DownloadedSeries
import com.lorenzo.mangadownloader.data.model.ChapterEntry
import com.lorenzo.mangadownloader.data.model.MangaDetails
import com.lorenzo.mangadownloader.domain.reading.ReadChapterMemory
import com.lorenzo.mangadownloader.ui.library.hasReaderProgress

/** Da dove si riprende una serie aprendone la scheda. */
data class DetailResume(
    val chapter: ChapterEntry,
    /** Pagina a cui si era arrivati; `null` se il capitolo non è ancora iniziato. */
    val pageIndex: Int? = null,
    val pageCount: Int? = null,
    /** Vero se della serie non si è ancora letto niente. */
    val isStart: Boolean = false,
)

private data class ChapterProgress(val pageIndex: Int, val pageCount: Int?, val lastReadAtMillis: Long)

/**
 * Il capitolo del pulsante "Continua a leggere": quello lasciato a metà più di recente, se sta
 * oltre l'ultimo letto; altrimenti il successivo, con la stessa regola di [nextChapterToRead]. Un
 * capitolo a metà **prima** dell'ultimo letto non riporta indietro. `null` se si è in pari.
 *
 * Il segno arriva dalla memoria di lettura per lo streaming e da [downloaded] per i file. Pura.
 */
fun detailResume(
    details: MangaDetails,
    readChapterIds: Set<String>,
    memory: Map<String, ReadChapterMemory>,
    downloaded: DownloadedSeries?,
): DetailResume? {
    // Un solo giro dal fondo: riconoscere un capitolo letto costa un hash, e le serie lunghe ne
    // hanno più di mille.
    val sorted = details.chapters.sortedBy { it.numberValue }
    val furthestRead = sorted.lastOrNull { it.isRead(readChapterIds) }?.numberValue
    val toRead = if (furthestRead == null) sorted else sorted.filter { it.numberValue > furthestRead }
    val next = toRead.firstOrNull() ?: return null

    val streamed = memory.values
        .filter {
            it.sourceId == details.sourceId && it.chapterUrl.isNotBlank() &&
                !it.isRead && it.pagesRead > 0 && it.lastReadAtMillis > 0L
        }
        .associate { it.chapterUrl to ChapterProgress(it.pagesRead - 1, it.pageCount, it.lastReadAtMillis) }
    val onDisk = buildMap {
        downloaded?.chapters.orEmpty().filter { it.hasReaderProgress() && !it.isRead }.forEach { chapter ->
            val progress = ChapterProgress(
                pageIndex = chapter.readerPageIndex ?: 0,
                pageCount = chapter.readerPageCount,
                lastReadAtMillis = chapter.lastReadAtMillis ?: 0L,
            )
            put(chapter.chapterId, progress)
            put(DownloadStorage.chapterNumberKey(chapter.numberText, chapter.variantTag), progress)
        }
    }

    val inProgress = if (streamed.isEmpty() && onDisk.isEmpty()) {
        null
    } else {
        toRead
            .mapNotNull { chapter ->
                val fromDisk = if (onDisk.isEmpty()) {
                    null
                } else {
                    onDisk[DownloadStorage.stableChapterId(chapter)]
                        ?: onDisk[DownloadStorage.chapterNumberKey(chapter.displayNumber(), chapter.variantTag)]
                }
                val progress = listOfNotNull(streamed[chapter.url], fromDisk).maxByOrNull { it.lastReadAtMillis }
                progress?.let { chapter to it }
            }
            .maxByOrNull { (_, progress) -> progress.lastReadAtMillis }
    }

    return inProgress
        ?.let { (chapter, progress) -> DetailResume(chapter, progress.pageIndex, progress.pageCount) }
        ?: DetailResume(next, isStart = furthestRead == null)
}

/**
 * Il capitolo che viene dopo [current] nell'elenco online della serie, per continuare a leggere
 * quando i file scaricati sono finiti. Salta le altre versioni dello stesso numero (gruppi di
 * traduzione diversi). Se la fonte non ha più [current] vale il primo numero più alto. Pura.
 */
fun onlineChapterAfter(current: DownloadedChapter, chapters: List<ChapterEntry>): ChapterEntry? {
    val numberKey = DownloadStorage.chapterNumberKey(current.numberText, current.variantTag)
    val index = chapters.indexOfFirst { DownloadStorage.stableChapterId(it) == current.chapterId }
        .takeIf { it >= 0 }
        ?: chapters.indexOfFirst { DownloadStorage.chapterNumberKey(it.displayNumber(), it.variantTag) == numberKey }
    if (index >= 0) {
        val number = chapters[index].numberValue
        return chapters.drop(index + 1).firstOrNull { it.numberValue.compareTo(number) != 0 }
    }
    val number = current.numberValue ?: return null
    return chapters.filter { it.numberValue > number }.minByOrNull { it.numberValue }
}
