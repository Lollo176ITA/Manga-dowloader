package com.lorenzo.mangadownloader.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.lorenzo.mangadownloader.data.library.DownloadStorage
import com.lorenzo.mangadownloader.data.library.LibraryRepository
import com.lorenzo.mangadownloader.data.library.SeriesMetadata
import com.lorenzo.mangadownloader.data.library.SeriesMetadataChapter
import com.lorenzo.mangadownloader.data.library.SeriesMetadataJson
import com.lorenzo.mangadownloader.data.library.StreamingReaderCacheKey
import com.lorenzo.mangadownloader.data.library.StreamingReaderCacheRepository
import com.lorenzo.mangadownloader.data.model.ChapterEntry
import com.lorenzo.mangadownloader.data.model.DownloadPlan
import com.lorenzo.mangadownloader.data.model.DownloadResult
import com.lorenzo.mangadownloader.data.model.MangaDetails
import com.lorenzo.mangadownloader.data.model.MangaSearchResult
import com.lorenzo.mangadownloader.data.model.ReaderChapter
import com.lorenzo.mangadownloader.data.model.ReaderPage
import com.lorenzo.mangadownloader.data.model.ReadingMode
import com.lorenzo.mangadownloader.data.sources.MangaSource
import com.lorenzo.mangadownloader.data.sources.MangaSourceCatalog
import com.lorenzo.mangadownloader.data.sources.MangaSourceDescriptor
import com.lorenzo.mangadownloader.data.sources.MangaSourceIds
import com.lorenzo.mangadownloader.data.sources.MangaSourceRegistry
import com.lorenzo.mangadownloader.data.store.ReadingDiaryStore
import com.lorenzo.mangadownloader.data.store.ReadingMemoryStore
import com.lorenzo.mangadownloader.ui.reader.SpreadPageMode
import com.lorenzo.mangadownloader.ui.reader.readPageBounds
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.math.BigDecimal
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Posizione di lettura e vicini del capitolo aperto, con una fonte finta e pagine vere su disco:
 * online, in cache (con strisce spezzate e doppie divise) e scaricate hanno elenchi pagine di
 * lunghezza diversa, e il segno deve restare sulla stessa pagina passando dall'uno all'altro.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ReaderControllerTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var application: Application
    private lateinit var library: LibraryRepository
    private lateinit var cache: StreamingReaderCacheRepository
    private lateinit var cacheRoot: File
    private lateinit var scope: CoroutineScope
    private lateinit var controller: ReaderController
    private val state = MutableStateFlow(MangaUiState())
    private val source = FakeSource()
    private val readEvents = mutableListOf<String>()

    private val chapters = (1..12).map { n -> ChapterEntry("$n", BigDecimal(n), "$URL/chapter-$n", "test-$n") }
    private val details = MangaDetails(MangaSourceIds.MANGAPILL, "Test Series", null, URL, chapters)

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        listOf("manga_downloader_prefs", "manga_library_prefs").forEach {
            application.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit()
        }
        File(application.cacheDir, "reader-pages").deleteRecursively()
        DownloadStorage.libraryRoot(application).deleteRecursively()
        library = LibraryRepository(application)
        cacheRoot = temporaryFolder.newFolder("streaming")
        cache = StreamingReaderCacheRepository(
            cacheRoot = cacheRoot,
            fetchPageToFile = { url, _, target -> target.writeBytes(imageFor(url)) },
            normalizePage = { page, directory, name ->
                if (readPageBounds(page)!!.height < TALL_HEIGHT) {
                    listOf(page)
                } else {
                    (0 until TALL_PARTS).map { part ->
                        File(directory, "${name}__part_000$part.png").apply { writeBytes(png(40, 20)) }
                    }
                }
            },
        )
        val registry = MangaSourceRegistry(application, library)
        MangaSourceRegistry::class.java.getDeclaredField("sources").let { field ->
            field.isAccessible = true
            field.set(registry, mapOf(MangaSourceIds.MANGAPILL to source))
        }
        source.details = details
        val prefs = application.getSharedPreferences("manga_downloader_prefs", Context.MODE_PRIVATE)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        controller = ReaderController(
            state = state,
            scope = scope,
            context = application,
            prefs = prefs,
            sourceRegistry = registry,
            libraryRepository = library,
            streamingCacheRepository = cache,
            readingMemoryStore = ReadingMemoryStore(prefs),
            readingDiaryStore = ReadingDiaryStore(prefs),
            initialReadingMemory = emptyMap(),
            initialReadingDiary = emptyMap(),
            updateSettings = { change -> state.value = state.value.copy(settings = change(state.value.settings)) },
            seriesKeyFor = { sourceId, mangaUrl, _ -> MangaSourceCatalog.identityKey(sourceId, mangaUrl) },
            onChapterRead = { readEvents += it.relativePath },
            onLibraryRefreshed = {},
        )
    }

    @After
    fun tearDown() {
        source.gates.values.forEach { it.countDown() }
        scope.cancel()
    }

    // --- Salvataggio in cache a capitolo aperto ---------------------------------------------

    @Test
    fun cacheWithTallPages_keepsTheOpenListAndServesTheNextOpening() {
        source.pages = listOf("1.png", "2-tall.png", "3.png")
        openOnline()
        show(2)

        waitForCache()

        assertEquals("L'elenco aperto non deve cambiare", 3, pages().size)
        assertEquals(2, state.value.readerInitialPageIndex)

        reopenOnline()
        assertEquals(2 + TALL_PARTS, pages().size)
        assertEquals("Stessa pagina, dopo i frammenti", 1 + TALL_PARTS, state.value.readerInitialPageIndex)
    }

    @Test
    fun cacheWithTheSamePages_switchesToLocalFilesWithoutMoving() {
        source.pages = listOf("1.png", "2.png", "3.png")
        openOnline()
        show(2)
        show(1)

        waitUntil("Pagine locali mai arrivate") { pages().all { it is ReaderPage.Local } }

        assertEquals(1, state.value.readerInitialPageIndex)
        assertEquals(2, state.value.readerChapter?.readerPageIndex)
    }

    @Test
    fun cacheWithSpreadsAhead_splitsThemInPagedMode() {
        state.value = state.value.copy(settings = state.value.settings.copy(readingMode = ReadingMode.PAGED_RTL))
        source.pages = listOf("1.png", "2.png", "3.png", "4.png", "5-spread.png", "6.png")
        openOnline()
        show(1)

        waitUntil("Doppia mai divisa") { pages().size == 7 }

        assertEquals(1, state.value.readerInitialPageIndex)
        assertEquals(1, state.value.readerChapter?.readerPageIndex)
        reopenOnline()
        assertEquals(1, state.value.readerInitialPageIndex)
    }

    @Test
    fun cacheWithSpreadsAlreadyPassed_orInVerticalMode_keepsTheOpenList() {
        source.pages = listOf("1.png", "2.png", "3.png", "4.png", "5-spread.png", "6.png")
        openOnline()
        waitForCache()
        assertEquals("In verticale la lista scorrerebbe", 6, pages().size)

        controller.closeReader()
        cacheRoot.deleteRecursively()
        state.value = state.value.copy(settings = state.value.settings.copy(readingMode = ReadingMode.PAGED_RTL))
        openOnline()
        show(5)
        show(1)
        waitForCache()
        assertEquals("La doppia è già stata superata", 6, pages().size)
    }

    // --- Riapertura -------------------------------------------------------------------------

    @Test
    fun splitSpreads_reopeningDoesNotAdvance() {
        cacheChapter("1.png", "2-spread.png", "3.png", "4.png", "5-spread.png", "6.png")
        openOnline()
        assertEquals(8, pages().size)
        show(4)

        repeat(3) {
            reopenOnline()
            assertEquals(4, state.value.readerInitialPageIndex)
        }
    }

    @Test
    fun splitSpreads_restoreEveryKindOfSavedCount() {
        // La terza pagina: 5 della fonte, 9 file in cache (la striscia vale 5), 10 nel lettore.
        cacheChapter("1-spread.png", "2-tall.png", "3.png", "4.png", "5.png")

        listOf(2 to 5, 6 to 9, 7 to 10).forEach { (index, count) ->
            // Senza pagina originale, come nei dati salvati finora.
            library.saveReaderPagePosition(path(), index, count)
            openOnline()
            assertEquals("Salvata come $index di $count", 7, state.value.readerInitialPageIndex)
            controller.closeReader()
        }
    }

    @Test
    fun evictedCache_reopensOnTheSameOriginalPage() {
        cacheChapter("1.png", "2-tall.png", "3-tall.png", "4.png", "5.png", "6.png")
        openOnline()
        show(8) // terzo frammento della pagina originale 3
        controller.closeReader()
        cacheRoot.deleteRecursively()

        openOnline()

        assertTrue(pages().all { it is ReaderPage.Remote })
        assertEquals(2, state.value.readerInitialPageIndex)
        assertEquals(2, library.readerPagePosition(path())?.pageIndex)
    }

    @Test
    fun evictedCache_convertsOldPositionsInProportion() {
        source.pages = (1..6).map { "$it.png" }
        library.saveReaderPagePosition(path(), pageIndex = 12, pageCount = 40)

        openOnline()

        assertEquals(1, state.value.readerInitialPageIndex)
    }

    // --- Pagina visibile e cambio di modalità -----------------------------------------------

    @Test
    fun visiblePage_isTrackedWithoutLoweringTheProgress() {
        cacheChapter(*(1..12).map { "$it.png" }.toTypedArray())
        openOnline()
        show(10)
        show(4)
        assertEquals(4, state.value.readerInitialPageIndex)
        assertEquals(10, library.readerPagePosition(path())?.pageIndex)

        // Chiamata di un elenco che non è più quello aperto.
        controller.saveReaderPagePosition(pageIndex = 30, pageCount = 31, allowCompletion = true)
        assertEquals(4, state.value.readerInitialPageIndex)
        assertEquals(10, state.value.readerChapter?.readerPageIndex)
        assertEquals(12, state.value.readerChapter?.readerPageCount)
        assertTrue(readEvents.isEmpty())

        controller.setReaderReadingMode(ReadingMode.PAGED)
        waitForPages()
        assertEquals(4, state.value.readerInitialPageIndex)
        assertEquals(10, state.value.readerChapter?.readerPageIndex)

        controller.setReadingMode(ReadingMode.VERTICAL)
        controller.setReaderSpreadPageMode(SpreadPageMode.ROTATE)
        waitForPages()
        assertEquals(4, state.value.readerInitialPageIndex)
        assertEquals(10, library.readerPagePosition(path())?.pageIndex)
    }

    /** La scansione della libreria può essere più vecchia della pagina a cui si è arrivati. */
    @Test
    fun libraryRefreshWhileReading_doesNotLowerTheProgress() {
        download(1, "1.png", "2.png", "3.png", "4.png")
        openDownloaded(1)
        show(2)

        controller.refreshLibrary()
        pump()
        show(0)

        assertEquals(0, state.value.readerInitialPageIndex)
        assertEquals(2, state.value.readerChapter?.readerPageIndex)
        assertEquals(2, library.readerPagePosition(downloadedPath(1))?.pageIndex)
    }

    @Test
    fun spreadMode_translatesTheVisiblePageBothWays() {
        cacheChapter("1.png", "2-spread.png", "3.png", "4-spread.png", "5.png")
        openOnline()
        show(6)
        show(3) // pagina originale 3

        controller.setReaderSpreadPageMode(SpreadPageMode.FIT)
        // Un secondo tocco prima che le pagine siano pronte non deve perdere il segno.
        controller.setReaderSpreadPageMode(SpreadPageMode.ROTATE)
        waitForPages()
        assertEquals(5, pages().size)
        assertEquals(2, state.value.readerInitialPageIndex)
        assertEquals("Progresso sulla pagina originale 5", 4, state.value.readerChapter?.readerPageIndex)

        controller.setReaderSpreadPageMode(SpreadPageMode.SPLIT)
        waitForPages()
        assertEquals(7, pages().size)
        assertEquals(3, state.value.readerInitialPageIndex)
        assertEquals(6, state.value.readerChapter?.readerPageIndex)
    }

    @Test
    fun spreadMode_translatesTheVisiblePageOfDownloadedChapters() {
        download(1, "1.png", "2-spread.png", "3.png", "4-spread.png", "5.png")
        openDownloaded(1)
        show(6)
        show(3)

        controller.setReaderSpreadPageMode(SpreadPageMode.FIT)
        waitForPages()
        assertEquals(2, state.value.readerInitialPageIndex)
        assertEquals(4, state.value.readerChapter?.readerPageIndex)

        controller.setReaderSpreadPageMode(SpreadPageMode.SPLIT)
        waitForPages()
        assertEquals(3, state.value.readerInitialPageIndex)
        assertEquals(6, state.value.readerChapter?.readerPageIndex)
    }

    // --- Letto ed errori --------------------------------------------------------------------

    @Test
    fun singlePageChapter_isMarkedReadOnce() {
        cacheChapter("1.png")
        openOnline()
        show(0, allowCompletion = false)
        assertFalse(state.value.readerChapter!!.isRead)

        repeat(3) { show(0) }

        assertTrue(state.value.readerChapter!!.isRead)
        assertEquals(1, readEvents.size)
    }

    @Test
    fun errorOfAnAbandonedChapter_isNotShownOnTheNextOne() {
        source.gates[chapters[0].url] = CountDownLatch(1)
        source.gates[chapters[1].url] = CountDownLatch(1)
        controller.openStreamingReader(details, chapters[0])
        waitUntil("Prima richiesta mai partita") { chapters[0].url in source.requested }
        controller.openStreamingReader(details, chapters[1])
        waitUntil("Seconda richiesta mai partita") { chapters[1].url in source.requested }

        source.gates.getValue(chapters[0].url).countDown()
        pump()

        assertNull(state.value.errorMessage)
        assertTrue("Il nuovo capitolo sta ancora caricando", state.value.isLoadingReader)

        controller.closeReader()
        source.gates.getValue(chapters[1].url).countDown()
        pump()
        assertNull(state.value.errorMessage)
    }

    @Test
    fun errorOfTheOpenChapter_isStillShown() {
        source.gates[chapters[0].url] = CountDownLatch(0)
        controller.openStreamingReader(details, chapters[0])
        waitUntil("Errore mai mostrato") { state.value.errorMessage != null }
        assertFalse(state.value.isLoadingReader)
    }

    // --- Dallo streaming allo scaricato -----------------------------------------------------

    @Test
    fun downloadedChapter_resumesFromTheOnlinePosition() {
        source.pages = listOf("1.png", "2-spread.png", "3.png", "4.png")
        openOnline()
        show(2)
        controller.closeReader()
        download(1, "1.png", "2-spread.png", "3.png", "4.png")

        openDownloaded(1)
        assertEquals("Terza pagina, dopo la doppia divisa", 3, state.value.readerInitialPageIndex)

        // La posizione dello scaricato, una volta scritta, vale più di quella online.
        controller.closeReader()
        library.saveReaderPagePosition(path(), pageIndex = 0, pageCount = 4)
        openDownloaded(1)
        assertEquals(3, state.value.readerInitialPageIndex)
    }

    // --- Vicini -----------------------------------------------------------------------------

    @Test
    fun firstDownloadedChapter_goesBackToTheOnlineOne() {
        download(10, "1.png")
        controller.openStreamingReader(details, chapters[8])
        controller.openNextReaderChapter()
        assertEquals(downloadedPath(10), state.value.readerChapter?.relativePath)
        assertEquals(chapters[8].url, state.value.readerPreviousChapter.onlineUrl())
        assertEquals(chapters[10].url, state.value.readerNextChapter.onlineUrl())

        // Riletta la libreria, i vicini restano.
        controller.refreshLibrary(forceRefresh = true)
        pump()
        assertEquals(chapters[8].url, state.value.readerPreviousChapter.onlineUrl())
    }

    @Test
    fun gapsBetweenDownloads_areFilledOnceTheListIsKnown() {
        listOf(1, 2, 5).forEach { download(it, "1.png") }
        val requestsBefore = source.detailsRequests

        // Dalla libreria: l'elenco online non è noto e si va a prendere.
        openDownloaded(2)
        waitUntil("Il 3 non è diventato il successivo") {
            state.value.readerNextChapter.onlineUrl() == chapters[2].url
        }
        assertEquals("La copia scaricata ha la precedenza", downloadedPath(1), previousPath())
        assertEquals(requestsBefore + 1, source.detailsRequests)

        openDownloaded(5)
        assertEquals(chapters[3].url, state.value.readerPreviousChapter.onlineUrl())
        assertEquals(chapters[5].url, state.value.readerNextChapter.onlineUrl())
        pump()
        assertEquals("L'elenco noto non si richiede", requestsBefore + 1, source.detailsRequests)
    }

    @Test
    fun withoutNetwork_neighboursStayTheDownloadedOnes() {
        listOf(1, 2, 5).forEach { download(it, "1.png") }
        source.details = null

        openDownloaded(2)
        waitUntil("Nessun tentativo") { source.detailsRequests > 0 }
        pump()

        assertEquals(downloadedPath(1), previousPath())
        assertEquals(downloadedPath(5), state.value.readerNextChapter?.relativePath)
        assertNull(state.value.errorMessage)
    }

    @Test
    fun downloadMissingFromTheOnlineList_isNotSkipped() {
        listOf(1, 2, 3).forEach { download(it, "1.png") }
        controller.openChapterFromDetail(details.copy(chapters = chapters.filterNot { it.numberText == "2" }), chapters[0])
        assertEquals(downloadedPath(2), state.value.readerNextChapter?.relativePath)
    }

    @Test
    fun onlineChapterBefore_mirrorsTheNextOne() {
        download(3, "1.png")
        val third = state.value.library.single().chapters.single()
        assertEquals("2", onlineChapterBefore(third, chapters)?.numberText)
        assertEquals("Capitolo tolto dalla fonte", "2", onlineChapterBefore(third, chapters.filterNot { it.numberText == "3" })?.numberText)
        assertNull(onlineChapterBefore(third, chapters.drop(2)))

        // Due versioni del 2: vale la prima, come andando avanti.
        val otherVersion = chapters[1].copy(url = "$URL/chapter-2b", variantTag = "group_2")
        val withVersions = chapters.take(2) + otherVersion + chapters.drop(2)
        assertEquals(chapters[1].url, onlineChapterBefore(third, withVersions)?.url)
    }

    // --- Attrezzi ---------------------------------------------------------------------------

    private fun pages() = state.value.readerPages

    private fun show(pageIndex: Int, allowCompletion: Boolean = true) =
        controller.saveReaderPagePosition(pageIndex, pages().size, allowCompletion)

    private fun key() = StreamingReaderCacheKey(MangaSourceIds.MANGAPILL, URL, chapters[0].url)

    private fun path() = "streaming:${key().directoryName()}"

    private fun openOnline() {
        controller.openStreamingReader(details, chapters[0])
        waitForPages()
    }

    private fun reopenOnline() {
        controller.closeReader()
        openOnline()
    }

    private fun cacheChapter(vararg names: String) {
        source.pages = names.toList()
        runBlocking { cache.cacheCompleteChapter(key(), "Capitolo 1", names.toList(), chapters[0].url) }
    }

    private fun downloadedPath(number: Int) = "test_series/chapter_${number.toString().padStart(3, '0')}.cbz"

    private fun previousPath() = state.value.readerPreviousChapter?.relativePath

    private fun ReaderChapter?.onlineUrl() = this?.streamingChapter?.chapter?.url

    private fun download(number: Int, vararg names: String) {
        val file = File(DownloadStorage.libraryRoot(application), downloadedPath(number))
        file.parentFile!!.mkdirs()
        ZipOutputStream(file.outputStream()).use { zip ->
            names.forEachIndexed { index, name ->
                zip.putNextEntry(ZipEntry("00${index + 1}.png"))
                zip.write(imageFor(name))
                zip.closeEntry()
            }
        }
        val metadataFile = File(file.parentFile, DownloadStorage.SERIES_METADATA_FILE_NAME)
        val previous = SeriesMetadataJson.read(metadataFile)?.chapters.orEmpty()
        SeriesMetadataJson.write(
            metadataFile,
            SeriesMetadata(
                sourceId = MangaSourceIds.MANGAPILL,
                title = "Test Series",
                mangaUrl = URL,
                chapters = previous + SeriesMetadataChapter(
                    numberText = "$number",
                    fileName = file.name,
                    id = DownloadStorage.stableChapterId(chapters[number - 1]),
                ),
            ),
        )
        controller.refreshLibrary(forceRefresh = true)
        waitUntil("Capitolo non in libreria") {
            state.value.library.any { series -> series.chapters.any { it.relativePath == downloadedPath(number) } }
        }
    }

    private fun openDownloaded(number: Int) {
        controller.openReader(
            state.value.library.single().chapters.single { it.relativePath == downloadedPath(number) },
        )
        waitForPages()
    }

    private fun waitForPages() = waitUntil("Pagine non caricate") { pages().isNotEmpty() }

    private fun waitForCache() {
        waitUntil("Capitolo mai salvato in cache") { cache.getCachedChapter(key()) != null }
        pump()
    }

    /** Lascia arrivare quello che è in volo sui dispatcher di I/O. */
    private fun pump() {
        val end = System.currentTimeMillis() + 400
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    private fun waitUntil(message: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) fail(message)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
            Thread.sleep(10)
        }
    }

    private fun imageFor(name: String): ByteArray = when {
        "spread" in name -> png(40, 20)
        "tall" in name -> png(10, TALL_HEIGHT)
        else -> png(20, 30)
    }

    private fun png(width: Int, height: Int): ByteArray = ByteArrayOutputStream().also { output ->
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, output)
    }.toByteArray()

    /** Un capitolo con un cancello fallisce appena il cancello si apre, gli altri danno [pages]. */
    private class FakeSource : MangaSource {
        @Volatile var pages: List<String> = emptyList()
        @Volatile var details: MangaDetails? = null
        @Volatile var detailsRequests = 0
        val gates = java.util.concurrent.ConcurrentHashMap<String, CountDownLatch>()
        val requested: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

        override val descriptor: MangaSourceDescriptor =
            MangaSourceCatalog.descriptors.first { it.id == MangaSourceIds.MANGAPILL }

        override fun canHandleUrl(url: String) = true
        override fun searchManga(query: String): List<MangaSearchResult> = emptyList()
        override fun fetchMangaDetails(mangaUrl: String): MangaDetails {
            detailsRequests++
            return details ?: throw IOException("Senza rete")
        }

        override fun fetchChapterPageImageUrls(chapterUrl: String): List<String> {
            requested += chapterUrl
            gates[chapterUrl]?.let { gate ->
                // L'attesa ignora l'interruzione, come una richiesta di rete già partita.
                while (gate.count > 0) Thread.sleep(5)
                throw IOException("Fonte irraggiungibile")
            }
            return pages
        }

        override fun buildDownloadPlan(firstChapterUrl: String, lastChapterUrl: String?): DownloadPlan = error("Non usato")
        override fun prepareSeriesStorage(plan: DownloadPlan) = Unit
        override suspend fun downloadChapterAsCbz(
            chapter: ChapterEntry,
            outputDir: File,
            pageConcurrency: Int,
            onProcessingProgress: suspend (completedPages: Int, pageTotal: Int) -> Unit,
            onPageProgress: suspend (completedPages: Int, pageTotal: Int) -> Unit,
        ): DownloadResult = error("Non usato")
    }

    private companion object {
        const val URL = "https://example.invalid/test-series"
        const val TALL_HEIGHT = 200
        const val TALL_PARTS = 5
    }
}
