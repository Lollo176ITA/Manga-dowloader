package com.lorenzo.mangadownloader.app

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.lorenzo.mangadownloader.data.library.DownloadStorage
import com.lorenzo.mangadownloader.data.library.SeriesMetadata
import com.lorenzo.mangadownloader.data.library.SeriesMetadataChapter
import com.lorenzo.mangadownloader.data.library.SeriesMetadataJson
import com.lorenzo.mangadownloader.data.model.ChapterEntry
import com.lorenzo.mangadownloader.data.model.MangaDetails
import com.lorenzo.mangadownloader.data.model.MangaSearchResult
import com.lorenzo.mangadownloader.data.model.ReadingMode
import com.lorenzo.mangadownloader.data.sources.MangaSourceIds
import com.lorenzo.mangadownloader.data.update.AppUpdateRepository
import com.lorenzo.mangadownloader.domain.series.isRead
import java.io.File
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Scheda e lettore insieme: letti senza scaricare, e seguito online dopo l'ultimo file. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class MangaViewModelDetailReadingTest {

    private lateinit var application: Application

    private val chapters = (1..4).map { n ->
        ChapterEntry(n.toString(), BigDecimal(n), "$URL/chapter-$n", "test-$n")
    }
    private val details = MangaDetails(MangaSourceIds.MANGAPILL, "Test Series", null, URL, chapters)

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        listOf("manga_downloader_prefs", "manga_library_prefs").forEach {
            application.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit()
        }
        val root = DownloadStorage.libraryRoot(application)
        root.deleteRecursively()
        val dir = File(root, "test_series").apply { mkdirs() }
        listOf("1", "2").forEach { File(dir, "chapter_00$it.cbz").writeText("c$it") }
        SeriesMetadataJson.write(
            File(dir, DownloadStorage.SERIES_METADATA_FILE_NAME),
            SeriesMetadata(
                sourceId = MangaSourceIds.MANGAPILL,
                title = "Test Series",
                mangaUrl = URL,
                chapters = (1..2).map { n ->
                    SeriesMetadataChapter(
                        numberText = "$n",
                        fileName = "chapter_00$n.cbz",
                        id = DownloadStorage.stableChapterId(chapters[n - 1]),
                    )
                },
            ),
        )
    }

    @Test
    fun markingFromTheDetail_worksWithoutDownloadsAndSurvivesRestart() {
        val viewModel = viewModelWithLibrary()
        openDetailStub(viewModel)

        viewModel.setDetailChaptersRead(details, chapters.take(3), read = true)

        val ids = viewModel.state.value.selectedMangaReadChapterIds
        assertEquals(listOf(true, true, true, false), chapters.map { it.isRead(ids) })
        waitUntil("Copie scaricate non segnate") {
            viewModel.state.value.library.single().chapters.all { it.isRead }
        }
        // Un solo record in streaming, non uno per capitolo: le statistiche non si gonfiano.
        assertEquals(1, viewModel.state.value.readingMemory.keys.count { it.startsWith("streaming:") })

        val reopened = viewModelWithLibrary()
        openDetailStub(reopened)
        assertTrue(chapters[2].isRead(reopened.state.value.selectedMangaReadChapterIds))
    }

    @Test
    fun markingUnread_clearsStreamingAndDownloadedState() {
        val viewModel = viewModelWithLibrary()
        openDetailStub(viewModel)
        viewModel.setDetailChaptersRead(details, chapters.take(3), read = true)
        waitUntil("Non letti") { viewModel.state.value.library.single().chapters.all { it.isRead } }

        viewModel.setDetailChaptersRead(details, listOf(chapters[1]), read = false)
        waitUntil("Il capitolo 2 resta letto") { !viewModel.state.value.library.single().chapters[1].isRead }

        val state = viewModel.state.value
        assertFalse(chapters[1].isRead(state.selectedMangaReadChapterIds + state.library.single().readChapterIds))
        assertTrue(chapters[0].isRead(state.selectedMangaReadChapterIds))
    }

    @Test
    fun lastDownloadedChapter_continuesOnlineAndBackToTheFile() {
        val viewModel = viewModelWithLibrary()

        viewModel.openChapterFromDetail(details, chapters[1])
        assertEquals("test_series/chapter_002.cbz", viewModel.state.value.readerChapter?.relativePath)
        assertEquals(chapters[2].url, viewModel.state.value.readerNextChapter?.streamingChapter?.chapter?.url)

        // L'aggiornamento della libreria non deve far sparire il seguito.
        viewModel.refreshLibrary(forceRefresh = true)
        idleFor(300)
        assertEquals(chapters[2].url, viewModel.state.value.readerNextChapter?.streamingChapter?.chapter?.url)

        viewModel.openNextReaderChapter()
        assertEquals(chapters[2].url, viewModel.state.value.readerChapter?.streamingChapter?.chapter?.url)
        assertEquals(chapters[3].url, viewModel.state.value.readerNextChapter?.streamingChapter?.chapter?.url)

        // Tornando indietro si riapre il file, non la versione online.
        viewModel.openPreviousReaderChapter()
        assertEquals("test_series/chapter_002.cbz", viewModel.state.value.readerChapter?.relativePath)
    }

    @Test
    fun libraryRefreshWhileStreaming_keepsPreviousAndNext() {
        val viewModel = viewModelWithLibrary()
        viewModel.openStreamingReader(details, chapters[2])

        viewModel.refreshLibrary(forceRefresh = true)
        idleFor(300)

        assertEquals(chapters[3].url, viewModel.state.value.readerNextChapter?.streamingChapter?.chapter?.url)
        assertEquals(chapters[1].url, viewModel.state.value.readerPreviousChapter?.streamingChapter?.chapter?.url)
    }

    @Test
    fun lastChapterOfTheSeries_hasNoNext() {
        val viewModel = viewModelWithLibrary()
        viewModel.openChapterFromDetail(details.copy(chapters = chapters.take(2)), chapters[1])
        assertNull(viewModel.state.value.readerNextChapter)
    }

    @Test
    fun readingModeChosenForTheSeries_followsFromFileToStreaming() {
        val viewModel = viewModelWithLibrary()
        viewModel.openChapterFromDetail(details, chapters[1])
        viewModel.setReaderReadingMode(ReadingMode.PAGED_RTL)

        viewModel.openNextReaderChapter()
        assertEquals(ReadingMode.PAGED_RTL, viewModel.state.value.readerReadingMode)

        viewModel.setReaderReadingMode(ReadingMode.PAGED)
        viewModel.openPreviousReaderChapter()
        assertEquals(ReadingMode.PAGED, viewModel.state.value.readerReadingMode)
    }

    /** Apre la scheda senza far partire la rete: il caricamento resta in coda sul looper. */
    private fun openDetailStub(viewModel: MangaViewModel) =
        viewModel.selectManga(MangaSearchResult(MangaSourceIds.MANGAPILL, "Test Series", URL, null))

    private fun viewModelWithLibrary() = MangaViewModel(application, AppUpdateRepository(application)).also { vm ->
        vm.refreshLibrary(forceRefresh = true)
        waitUntil("Libreria non caricata") { vm.state.value.library.isNotEmpty() }
    }

    private fun idleFor(millis: Long) {
        val end = System.currentTimeMillis() + millis
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    private fun waitUntil(message: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) fail(message)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    private companion object {
        /** La fonte lo rifiuta prima di toccare la rete. */
        const val URL = "https://example.invalid/test-series"
    }
}
