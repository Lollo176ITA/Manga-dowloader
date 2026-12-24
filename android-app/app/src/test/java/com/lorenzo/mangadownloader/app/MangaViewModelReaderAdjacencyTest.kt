package com.lorenzo.mangadownloader.app

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.lorenzo.mangadownloader.data.library.DownloadStorage
import com.lorenzo.mangadownloader.data.update.AppUpdateRepository
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Regressione: aprire il reader dal "Riprendi" della libreria (nessuna serie selezionata)
 * deve comunque calcolare capitolo precedente/successivo cercando la serie nella libreria,
 * altrimenti la barra di navigazione capitoli non compare mai.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class MangaViewModelReaderAdjacencyTest {

    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        val root = DownloadStorage.libraryRoot(application)
        root.deleteRecursively()
        val seriesDir = File(root, "test_series").apply { mkdirs() }
        File(seriesDir, "chapter_001.cbz").writeText("c1")
        File(seriesDir, "chapter_002.cbz").writeText("c2")
        File(seriesDir, "chapter_003.cbz").writeText("c3")
    }

    @Test
    fun openReaderFromLibrary_withoutSelectedSeries_resolvesAdjacentChapters() {
        val viewModel = createViewModel()
        viewModel.refreshLibrary(forceRefresh = true)
        waitForLibrary(viewModel)

        val series = viewModel.state.value.library.single()
        assertNull(
            "Precondizione: nessuna serie selezionata (flusso Riprendi dalla libreria)",
            viewModel.state.value.selectedDownloadedSeries,
        )

        viewModel.openReader(series.chapters[1])

        val state = viewModel.state.value
        assertEquals(series.chapters[0].relativePath, state.readerPreviousChapter?.relativePath)
        assertEquals(series.chapters[2].relativePath, state.readerNextChapter?.relativePath)
    }

    @Test
    fun openReaderFromLibrary_firstChapter_hasOnlyNext() {
        val viewModel = createViewModel()
        viewModel.refreshLibrary(forceRefresh = true)
        waitForLibrary(viewModel)

        val series = viewModel.state.value.library.single()
        viewModel.openReader(series.chapters.first())

        val state = viewModel.state.value
        assertNull(state.readerPreviousChapter)
        assertEquals(series.chapters[1].relativePath, state.readerNextChapter?.relativePath)
    }

    /** Vicino alla fine il capitolo scaricato dopo è già estratto quando si preme "Successivo". */
    @Test
    fun nearTheEnd_extractsTheNextDownloadedChapter() {
        val next = File(DownloadStorage.libraryRoot(application), "test_series/chapter_002.cbz")
        ZipOutputStream(next.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("001.jpg"))
            zip.write(byteArrayOf(1, 2, 3))
            zip.closeEntry()
        }
        val viewModel = createViewModel()
        viewModel.refreshLibrary(forceRefresh = true)
        waitForLibrary(viewModel)
        val series = viewModel.state.value.library.single()
        val extracted = File(
            application.cacheDir,
            "reader-pages/" + DownloadStorage.readerCacheDirectoryName(series.chapters[1].relativePath),
        )
        extracted.deleteRecursively()
        viewModel.openReader(series.chapters[0])

        viewModel.saveReaderPagePosition(pageIndex = 3, pageCount = 20, allowCompletion = true)
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse("A inizio capitolo non si prepara niente", extracted.exists())

        viewModel.saveReaderPagePosition(pageIndex = 18, pageCount = 20, allowCompletion = true)
        waitUntil("Capitolo successivo non estratto") { extracted.isDirectory }
        assertEquals(listOf("001.jpg"), extracted.list()?.toList())
    }

    /** "Riprendi", widget e cronologia aprono il capitolo senza passare dalla schermata serie. */
    @Test
    fun smartCleanup_runsWithoutSelectedSeries() {
        val viewModel = createViewModel()
        viewModel.setSmartCleanupEnabled(true)
        viewModel.setSmartCleanupKeepPreviousChapters(1)
        viewModel.refreshLibrary(forceRefresh = true)
        waitForLibrary(viewModel)
        viewModel.markAllChaptersRead(viewModel.state.value.library.single())
        waitUntil("Capitoli non segnati come letti") {
            viewModel.state.value.library.single().chapters.all { it.isRead }
        }
        assertNull(viewModel.state.value.selectedDownloadedSeries)

        viewModel.openReader(viewModel.state.value.library.single().chapters[2])

        waitUntil("Pulizia non eseguita") { viewModel.state.value.library.single().chapters.size == 2 }
        assertEquals(
            listOf("chapter_002.cbz", "chapter_003.cbz"),
            viewModel.state.value.library.single().chapters.map { it.file.name },
        )
    }

    /**
     * Sfogliando, l'avanzamento aggiorna solo il capitolo del reader: la libreria non viene
     * ricostruita a ogni pagina. Chiudendo il reader l'avanzamento arriva anche lì.
     */
    @Test
    fun pageProgress_reachesLibraryOnlyWhenReaderCloses() {
        val viewModel = createViewModel()
        viewModel.refreshLibrary(forceRefresh = true)
        waitForLibrary(viewModel)
        val chapter = viewModel.state.value.library.single().chapters[1]
        viewModel.openReader(chapter)
        val libraryBefore = viewModel.state.value.library

        viewModel.saveReaderPagePosition(pageIndex = 3, pageCount = 10, allowCompletion = true)

        assertEquals(3, viewModel.state.value.readerChapter?.readerPageIndex)
        assertSame(libraryBefore, viewModel.state.value.library)

        viewModel.closeReader()

        val libraryChapter = viewModel.state.value.library.single().chapters
            .single { it.relativePath == chapter.relativePath }
        assertEquals(3, libraryChapter.readerPageIndex)
        assertEquals(10, libraryChapter.readerPageCount)
    }

    /**
     * Lo scan gira su Dispatchers.IO e riconsegna lo stato sul main looper (in pausa
     * sotto Robolectric): pompa la coda finché la libreria non è popolata.
     */
    private fun waitForLibrary(viewModel: MangaViewModel) =
        waitUntil("Libreria non caricata entro il timeout") { viewModel.state.value.library.isNotEmpty() }

    private fun waitUntil(message: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) {
                fail(message)
            }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    private fun createViewModel(): MangaViewModel =
        MangaViewModel(application, AppUpdateRepository(application))

    companion object {
        private const val PREFS_NAME = "manga_downloader_prefs"
    }
}
