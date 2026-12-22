package com.lorenzo.mangadownloader.domain.series

import com.lorenzo.mangadownloader.data.library.DownloadStorage
import com.lorenzo.mangadownloader.data.library.DownloadedChapter
import com.lorenzo.mangadownloader.data.library.DownloadedSeries
import com.lorenzo.mangadownloader.data.model.ChapterEntry
import com.lorenzo.mangadownloader.data.model.MangaDetails
import com.lorenzo.mangadownloader.data.sources.MangaSourceIds
import com.lorenzo.mangadownloader.domain.reading.ReadChapterMemory
import java.io.File
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailResumeTest {

    private fun entry(n: String, variant: String? = null) = ChapterEntry(
        numberText = n,
        numberValue = BigDecimal(n),
        url = "https://mangapill.com/chapters/1-$n${variant.orEmpty()}/test",
        slug = "test-$n",
        variantTag = variant,
    )

    private val chapters = listOf("1", "2", "3", "4").map { entry(it) }
    private val details = MangaDetails(MangaSourceIds.MANGAPILL, "Test", null, "https://mangapill.com/manga/1", chapters)

    private fun ids(vararg entries: ChapterEntry) = entries.map { DownloadStorage.stableChapterId(it) }.toSet()

    private fun memory(chapter: ChapterEntry, pagesRead: Int, at: Long, isRead: Boolean = false) =
        "streaming:${chapter.numberText}" to ReadChapterMemory(
            seriesKey = "st:test",
            seriesTitle = "Test",
            chapterLabel = chapter.displayLabel(),
            pagesRead = pagesRead,
            pageCount = 20,
            isRead = isRead,
            lastReadAtMillis = at,
            sourceId = MangaSourceIds.MANGAPILL,
            mangaUrl = details.mangaUrl,
            chapterUrl = chapter.url,
        )

    private fun downloaded(entry: ChapterEntry, page: Int? = null, at: Long? = null, id: String? = null) = DownloadedChapter(
        title = entry.displayLabel(),
        numberText = entry.numberText,
        numberValue = entry.numberValue,
        volumeText = null,
        labelPrefix = "Capitolo",
        file = File("chapter_${entry.numberText}.cbz"),
        relativePath = "test/chapter_${entry.numberText}.cbz",
        chapterId = id ?: DownloadStorage.stableChapterId(entry),
        isRead = false,
        readerPageIndex = page,
        readerPageCount = page?.let { 30 },
        lastReadAtMillis = at,
    )

    private fun series(vararg items: DownloadedChapter) = DownloadedSeries(
        sourceId = MangaSourceIds.MANGAPILL,
        title = "Test",
        mangaUrl = details.mangaUrl,
        coverFile = null,
        directory = File("test"),
        chapters = items.toList(),
        totalChapterCount = items.size,
        readChapterIds = emptySet(),
    )

    @Test
    fun nothingRead_startsFromTheFirstChapter() {
        val resume = detailResume(details, emptySet(), emptyMap(), null)!!
        assertEquals("1", resume.chapter.numberText)
        assertTrue(resume.isStart)
        assertNull(resume.pageIndex)
    }

    @Test
    fun someRead_goesToTheNextOne() {
        val resume = detailResume(details, ids(chapters[0], chapters[1]), emptyMap(), null)!!
        assertEquals("3", resume.chapter.numberText)
        assertFalse(resume.isStart)
    }

    @Test
    fun chapterLeftHalfway_resumesAtThatPage() {
        val resume = detailResume(details, ids(chapters[0]), mapOf(memory(chapters[1], pagesRead = 5, at = 10)), null)!!
        assertEquals("2", resume.chapter.numberText)
        assertEquals(4, resume.pageIndex)
        assertEquals(20, resume.pageCount)
    }

    @Test
    fun halfwayChapterBeforeTheFurthestRead_doesNotGoBack() {
        val resume = detailResume(details, ids(chapters[2]), mapOf(memory(chapters[0], pagesRead = 5, at = 99)), null)!!
        assertEquals("4", resume.chapter.numberText)
    }

    @Test
    fun downloadedProgress_countsAndTheMostRecentWins() {
        // Il file viene da un'altra fonte (id diverso): si abbina per numero.
        val onDisk = series(downloaded(chapters[2], page = 7, at = 50, id = "altra-fonte"))
        val resume = detailResume(details, ids(chapters[0]), mapOf(memory(chapters[1], pagesRead = 5, at = 10)), onDisk)!!
        assertEquals("3", resume.chapter.numberText)
        assertEquals(7, resume.pageIndex)
    }

    @Test
    fun caughtUp_hasNothingToResume() {
        assertNull(detailResume(details, ids(*chapters.toTypedArray()), emptyMap(), null))
        assertNull(detailResume(details.copy(chapters = emptyList()), emptySet(), emptyMap(), null))
    }

    @Test
    fun onlineChapterAfter_findsTheFollowingChapter() {
        assertEquals("3", onlineChapterAfter(downloaded(chapters[1]), chapters)?.numberText)
        assertEquals("3", onlineChapterAfter(downloaded(chapters[1], id = "altra-fonte"), chapters)?.numberText)
        assertNull(onlineChapterAfter(downloaded(chapters[3]), chapters))
    }

    @Test
    fun onlineChapterAfter_skipsOtherVersionsAndSurvivesMissingChapters() {
        val withVariant = listOf(entry("1"), entry("1", "Group 2"), entry("2"))
        assertEquals("2", onlineChapterAfter(downloaded(withVariant[0]), withVariant)?.numberText)
        // La fonte ha tolto il 2.5: vale il primo numero più alto.
        assertEquals("3", onlineChapterAfter(downloaded(entry("2.5")), chapters)?.numberText)
    }
}
