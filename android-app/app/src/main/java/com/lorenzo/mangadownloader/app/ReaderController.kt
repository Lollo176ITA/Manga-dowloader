package com.lorenzo.mangadownloader.app

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import coil3.annotation.ExperimentalCoilApi
import coil3.imageLoader
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.lorenzo.mangadownloader.DownloadWorker
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.data.library.DownloadStorage
import com.lorenzo.mangadownloader.data.library.DownloadedChapter
import com.lorenzo.mangadownloader.data.library.DownloadedSeries
import com.lorenzo.mangadownloader.data.library.LibraryRepository
import com.lorenzo.mangadownloader.data.library.ReaderPagePosition
import com.lorenzo.mangadownloader.data.library.StreamingReaderCacheKey
import com.lorenzo.mangadownloader.data.library.StreamingReaderCacheRepository
import com.lorenzo.mangadownloader.data.model.ChapterEntry
import com.lorenzo.mangadownloader.data.model.MangaDetails
import com.lorenzo.mangadownloader.data.model.ReaderChapter
import com.lorenzo.mangadownloader.data.model.ReaderPage
import com.lorenzo.mangadownloader.data.model.ReadingMode
import com.lorenzo.mangadownloader.data.model.StreamingReaderChapter
import com.lorenzo.mangadownloader.data.model.identityKey
import com.lorenzo.mangadownloader.data.model.readerPath
import com.lorenzo.mangadownloader.data.model.toReaderChapter
import com.lorenzo.mangadownloader.data.model.toReaderPages
import com.lorenzo.mangadownloader.data.sources.MangaSourceCatalog
import com.lorenzo.mangadownloader.data.sources.MangaSourceRegistry
import com.lorenzo.mangadownloader.data.store.ReadingDiaryStore
import com.lorenzo.mangadownloader.data.store.ReadingMemoryStore
import com.lorenzo.mangadownloader.domain.reading.ReadChapterMemory
import com.lorenzo.mangadownloader.domain.reading.ReadingDayStats
import com.lorenzo.mangadownloader.domain.reading.diaryDayKey
import com.lorenzo.mangadownloader.domain.reading.displayLabel
import com.lorenzo.mangadownloader.domain.reading.mergedWith
import com.lorenzo.mangadownloader.domain.reading.pruneReadingDiary
import com.lorenzo.mangadownloader.domain.reading.seedReadingMemory
import com.lorenzo.mangadownloader.domain.reading.seriesKeyOf
import com.lorenzo.mangadownloader.domain.reading.withReaderProgressApplied
import com.lorenzo.mangadownloader.domain.reading.withReadingActivity
import com.lorenzo.mangadownloader.domain.reading.withReadingMemoryApplied
import com.lorenzo.mangadownloader.domain.series.LibraryMatching
import com.lorenzo.mangadownloader.domain.series.onlineChapterAfter
import com.lorenzo.mangadownloader.ui.reader.PageBounds
import com.lorenzo.mangadownloader.ui.reader.ReaderPageExpansion
import com.lorenzo.mangadownloader.ui.reader.SpreadPageMode
import com.lorenzo.mangadownloader.ui.reader.expandSpreadPages
import com.lorenzo.mangadownloader.ui.reader.readPageBounds
import com.lorenzo.mangadownloader.ui.reader.sourcePageIndexes
import com.lorenzo.mangadownloader.ui.reader.splitTallReaderPages
import com.lorenzo.mangadownloader.ui.reader.unexpandedReaderPages
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Reader e memoria di lettura estratti da [MangaViewModel]: apertura dei capitoli (scaricati
 * o in streaming, con cache e anticipo del successivo), posizione e stato "letto", modalità
 * di lettura e pagine doppie per serie, memoria/diario di lettura e le scritture sulla
 * libreria che il reader deve vedere (letto a mano, eliminazioni, refresh). Condivide il
 * [MutableStateFlow] del ViewModel.
 */
class ReaderController(
    private val state: MutableStateFlow<MangaUiState>,
    private val scope: CoroutineScope,
    private val context: Context,
    private val prefs: SharedPreferences,
    private val sourceRegistry: MangaSourceRegistry,
    private val libraryRepository: LibraryRepository,
    private val streamingCacheRepository: StreamingReaderCacheRepository,
    private val readingMemoryStore: ReadingMemoryStore,
    private val readingDiaryStore: ReadingDiaryStore,
    initialReadingMemory: Map<String, ReadChapterMemory>,
    initialReadingDiary: Map<String, ReadingDayStats>,
    private val updateSettings: ((AppSettings) -> AppSettings) -> Unit,
    /** SeriesKey di (sourceId, mangaUrl, titolo), tenendo conto del link della scheda aperta. */
    private val seriesKeyFor: (sourceId: String, mangaUrl: String, title: String) -> String,
    /** Capitolo appena finito di leggere (sync AniList). */
    private val onChapterRead: (ReaderChapter) -> Unit,
    /** Libreria appena riletta da disco (registro adulti). */
    private val onLibraryRefreshed: () -> Unit,
) {
    private var libraryJob: Job? = null
    private var readerJob: Job? = null
    private var streamingCacheJob: Job? = null
    private var streamingPrefetchJob: Job? = null
    private var onlineNextJob: Job? = null
    private var autoDownloadJob: Job? = null
    private var smartCleanupJob: Job? = null
    private val readStateMutex = Mutex()

    /** Avanzamento (pagina, totale) non ancora riportato sulla libreria: vedi saveReaderPagePosition. */
    private val pendingLibraryProgress = mutableMapOf<String, Pair<Int, Int>>()

    /**
     * Pagine del prossimo capitolo risolte in anticipo (vedi [maybePrefetchNextStreamingChapter]).
     * Vale per un capitolo solo: si consuma aprendolo, o decade appena il "prossimo" cambia.
     */
    private var prefetchedStreamingChapter: PrefetchedStreamingChapter? = null

    /** Ultimo capitolo scaricato già estratto in anticipo (vedi [maybeExtractNextChapter]). */
    private var preparedChapterPath: String? = null

    /**
     * Scheda online dell'ultima serie scaricata aperta, per cartella della serie: da qui vengono i
     * capitoli vicini che non sono scaricati (vedi [resolveOnlineNeighbours]).
     */
    private var onlineSeries: Pair<String, MangaDetails>? = null

    /**
     * Pagina visibile da cui ripartire riaprendo il capitolo (vedi [reopenCurrentChapter]), per
     * percorso del capitolo: serve se lo si riapre di nuovo prima che le pagine siano pronte.
     */
    private var reopenPosition: Pair<String, ReaderPagePosition>? = null

    // Scritture di memoria e diario di lettura: fuori dal main thread ma in fila (FIFO), così
    // l'ultima versione accodata è anche l'ultima scritta. Scope non legato a quello del
    // ViewModel: una scrittura accodata mentre l'app si chiude deve arrivare comunque su disco.
    private val readingMemoryDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val readingMemoryWriter = CoroutineScope(SupervisorJob() + readingMemoryDispatcher)

    // Ultimi memoria/diario di lettura scritti su disco: persistono solo sui cambi reali
    // (il seed restituisce la stessa istanza quando non c'è nulla di nuovo).
    private var lastPersistedReadingMemory = initialReadingMemory
    private var lastPersistedReadingDiary = initialReadingDiary

    private inline fun updateState(transform: MangaUiState.() -> MangaUiState) {
        state.update(transform)
    }

    /**
     * Ferma il reader e lo toglie dallo stato, applicando [andThen] nella stessa emissione
     * (es. aprire un'altra schermata). [cancelCleanup] ferma anche la pulizia automatica.
     */
    fun dismiss(cancelCleanup: Boolean = false, andThen: MangaUiState.() -> MangaUiState = { this }) {
        readerJob?.cancel()
        streamingCacheJob?.cancel()
        streamingPrefetchJob?.cancel()
        onlineNextJob?.cancel()
        if (cancelCleanup) smartCleanupJob?.cancel()
        updateState { clearedReaderState().andThen() }
        pendingLibraryProgress.clear()
    }

    /**
     * Esegue [block] sulla stessa coda delle scritture di memoria e diario: il backup deve
     * vederle tutte, e un ripristino non deve essere sovrascritto da una scrittura vecchia.
     */
    suspend fun <T> onMemoryQueue(block: () -> T): T = withContext(readingMemoryDispatcher) { block() }

    /** Memoria e diario appena ripristinati da un backup, già su disco: non vanno riscritti. */
    fun onReadingMemoryRestored(memory: Map<String, ReadChapterMemory>, diary: Map<String, ReadingDayStats>) {
        lastPersistedReadingMemory = memory
        lastPersistedReadingDiary = diary
    }

    /** Rilegge la libreria da disco (o tiene quella in memoria se la scansione fallisce). */
    suspend fun reloadLibrarySnapshot() {
        val snapshot = try {
            scanLibrarySnapshot()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            state.value.library
        }
        updateState { withLibrarySnapshot(snapshot) }
    }

    fun setSpreadPageMode(mode: SpreadPageMode) {
        // Default globale, applicato alle serie senza una preferenza esplicita.
        if (mode == state.value.settings.spreadPageMode) return
        updateSettings { it.copy(spreadPageMode = mode) }
        val current = state.value
        val seriesKey = current.readerSeriesKey
        if (seriesKey != null && storedForSeries(KEY_SPREAD_PAGE_MODE_SERIES_PREFIX, seriesKey) != null) {
            return
        }
        updateState { copy(readerSpreadPageMode = mode) }
        // Il capitolo aperto è già stato espanso (o no) secondo la modalità precedente:
        // ricaricarlo è l'unico modo perché il cambio si veda subito invece che al prossimo.
        reopenCurrentChapter()
    }

    /**
     * Override ricordato per la serie attualmente in lettura: le pagine doppie di un volume
     * non si trattano come quelle di un webtoon, e la scelta giusta cambia da manga a manga.
     */
    fun setReaderSpreadPageMode(mode: SpreadPageMode) {
        val current = state.value
        val seriesKey = current.readerSeriesKey ?: return
        storeForSeries(KEY_SPREAD_PAGE_MODE_SERIES_PREFIX, seriesKey, mode.name)
        if (mode == current.readerSpreadPageMode) return
        updateState { copy(readerSpreadPageMode = mode) }
        // Riaprire il capitolo lo ri-espande con la nuova modalità; pagina visibile e segno di
        // lettura li ritraduce restoredIndex.
        reopenCurrentChapter()
    }

    private fun resolveSpreadPageMode(seriesKey: String): SpreadPageMode {
        val stored = storedForSeries(KEY_SPREAD_PAGE_MODE_SERIES_PREFIX, seriesKey)
        return stored?.let { runCatching { SpreadPageMode.valueOf(it) }.getOrNull() }
            ?: state.value.settings.spreadPageMode
    }

    /**
     * L'elenco pagine da consegnare al reader, con le pagine doppie già divise se
     * l'impostazione lo chiede. Le proporzioni si leggono dall'intestazione dei file su un
     * dispatcher I/O: costa una manciata di microsecondi a pagina, e solo per le pagine locali
     * (di una pagina ancora solo remota non si conoscono le dimensioni senza scaricarla).
     */
    private suspend fun expandedReaderPages(
        pages: List<ReaderPage>,
        seriesKey: String,
    ): ReaderPageExpansion {
        if (resolveSpreadPageMode(seriesKey) != SpreadPageMode.SPLIT) {
            return unexpandedReaderPages(pages)
        }
        val rightFirst = resolveReadingMode(seriesKey).splitsSpreadRightFirst
        return withContext(Dispatchers.IO) {
            val bounds = mutableMapOf<String, PageBounds?>()
            expandSpreadPages(pages = pages, rightFirst = rightFirst) { local ->
                bounds.getOrPut(local.file.absolutePath) { readPageBounds(local.file) }
            }
        }
    }


    fun setReadingMode(mode: ReadingMode) {
        // Default globale, applicato alle serie senza una preferenza esplicita.
        updateSettings { it.copy(readingMode = mode) }
        val current = state.value
        val seriesKey = current.readerSeriesKey
        if (current.readerChapter != null &&
            seriesKey != null &&
            storedForSeries(KEY_READING_MODE_SERIES_PREFIX, seriesKey) == null
        ) {
            updateState { copy(readerReadingMode = mode) }
            reopenIfSpreadsAreSplit(seriesKey)
        }
    }

    fun setReaderReadingMode(mode: ReadingMode) {
        // Override ricordato per la serie attualmente in lettura.
        val current = state.value
        val seriesKey = current.readerSeriesKey ?: return
        storeForSeries(KEY_READING_MODE_SERIES_PREFIX, seriesKey, mode.name)
        // Si riparte da readerInitialPageIndex, che segue già la pagina visibile.
        updateState { copy(readerReadingMode = mode) }
        reopenIfSpreadsAreSplit(seriesKey)
    }

    /**
     * Il senso di lettura decide anche in che ordine stanno le due metà di una pagina doppia
     * divisa: cambiandolo a capitolo aperto, l'elenco pagine già espanso va rifatto o le
     * facciate restano invertite fino alla riapertura. Solo con [SpreadPageMode.SPLIT]: le
     * altre due modalità non toccano l'elenco pagine e si aggiornano da sole ridisegnando.
     */
    private fun reopenIfSpreadsAreSplit(seriesKey: String) {
        if (resolveSpreadPageMode(seriesKey) != SpreadPageMode.SPLIT) return
        reopenCurrentChapter()
    }

    /**
     * Riapre il capitolo del lettore dalla pagina visibile, non dalla più avanzata: chi era
     * tornato indietro e cambia modalità non deve ritrovarsi altrove.
     */
    private fun reopenCurrentChapter() {
        val current = state.value
        val chapter = current.readerChapter ?: return
        val visible = if (current.readerPages.isNotEmpty()) {
            positionIn(current.readerPages, current.readerInitialPageIndex)
        } else {
            reopenPosition?.takeIf { (path, _) -> path == chapter.relativePath }?.second
        }
        openReaderChapter(chapter, resumeAt = visible)
    }

    private fun positionIn(pages: List<ReaderPage>, pageIndex: Int) = ReaderPagePosition(
        pageIndex = pageIndex,
        pageCount = pages.size,
        sourcePageIndex = sourcePageIndexes(pages).getOrNull(pageIndex),
    )

    private fun ReaderPageExpansion.indexOf(position: ReaderPagePosition?): Int =
        position?.let { restoredIndex(it.pageIndex, it.pageCount, it.sourcePageIndex) } ?: 0

    private fun persistPosition(relativePath: String, pages: List<ReaderPage>, pageIndex: Int) {
        val position = positionIn(pages, pageIndex)
        libraryRepository.saveReaderPagePosition(
            relativePath = relativePath,
            pageIndex = position.pageIndex,
            pageCount = position.pageCount,
            sourcePageIndex = position.sourcePageIndex,
        )
    }

    /**
     * Preferenza di lettura della serie. Scaricati e streaming hanno chiavi diverse, ma sono lo
     * stesso manga: si legge la propria e poi l'altra, e si scrivono entrambe. Senza, continuando
     * online dopo l'ultimo capitolo scaricato la modalità di lettura cambierebbe da sola.
     */
    private fun storedForSeries(prefix: String, seriesKey: String): String? =
        prefs.getString(prefix + seriesKey, null)
            ?: twinSeriesKey(seriesKey)?.let { prefs.getString(prefix + it, null) }

    private fun storeForSeries(prefix: String, seriesKey: String, value: String) {
        val twin = twinSeriesKey(seriesKey)
        prefs.edit {
            putString(prefix + seriesKey, value)
            twin?.let { putString(prefix + it, value) }
        }
    }

    /** La chiave streaming di una serie scaricata, o viceversa; `null` se l'altra metà non c'è. */
    private fun twinSeriesKey(seriesKey: String): String? {
        val library = state.value.library.asSequence()
        fun DownloadedSeries.streamingKey() = mangaUrl?.let { seriesKeyForStreaming(sourceId, it) }
        return if (seriesKey.startsWith(DOWNLOADED_KEY_PREFIX)) {
            library.firstOrNull { DOWNLOADED_KEY_PREFIX + it.directory.name == seriesKey }?.streamingKey()
        } else {
            library.firstOrNull { it.streamingKey() == seriesKey }?.let { DOWNLOADED_KEY_PREFIX + it.directory.name }
        }
    }

    private fun seriesKeyForDownloaded(relativePath: String): String =
        DOWNLOADED_KEY_PREFIX + relativePath.substringBefore('/')

    private fun seriesKeyForStreaming(sourceId: String, mangaUrl: String): String =
        "st:" + MangaSourceCatalog.identityKey(sourceId, mangaUrl)

    private fun resolveReadingMode(seriesKey: String): ReadingMode {
        val stored = storedForSeries(KEY_READING_MODE_SERIES_PREFIX, seriesKey)
        return stored?.let { runCatching { ReadingMode.valueOf(it) }.getOrNull() }
            ?: state.value.settings.readingMode
    }

    /** [knownDetails]: la scheda della serie, se chi apre ce l'ha già (vedi [resolveOnlineNeighbours]). */
    fun openReader(chapter: DownloadedChapter, knownDetails: MangaDetails? = null) =
        openReader(chapter, knownDetails, resumeAt = null)

    /** [resumeAt]: pagina da mostrare, se diversa dal progresso salvato (vedi [reopenCurrentChapter]). */
    private fun openReader(chapter: DownloadedChapter, knownDetails: MangaDetails?, resumeAt: ReaderPagePosition?) {
        readerJob?.cancel()
        streamingCacheJob?.cancel()
        streamingPrefetchJob?.cancel()
        preparedChapterPath = null
        reopenPosition = resumeAt?.let { chapter.relativePath to it }
        val savedPosition = libraryRepository.readerPagePosition(chapter.relativePath)
            ?: chapter.readerPageIndex?.let { ReaderPagePosition(it, chapter.readerPageCount) }
            ?: streamingPositionOf(chapter)
        val savedPageIndex = savedPosition?.pageIndex ?: 0
        val initialReaderChapter = chapter.copy(readerPageIndex = savedPageIndex).toReaderChapter()
        val seriesKey = seriesKeyForDownloaded(chapter.relativePath)
        val series = state.value.downloadedSeriesOf(chapter.relativePath)
        val readerSourceId = series?.sourceId
        val online = (knownDetails ?: series?.let(::openDetailOf))?.takeIf { it.chapters.isNotEmpty() }
        if (online != null) onlineSeries = seriesKeyOf(chapter.relativePath) to online

        updateState {
            copy(
                readerChapter = initialReaderChapter,
                readerPreviousChapter = null,
                readerNextChapter = null,
                readerPages = emptyList(),
                readerInitialPageIndex = resumeAt?.pageIndex ?: savedPageIndex,
                readerSeriesKey = seriesKey,
                readerReadingMode = resolveReadingMode(seriesKey),
                readerSpreadPageMode = resolveSpreadPageMode(seriesKey),
                isLoadingReader = true,
                errorMessage = null,
            )
                .withReaderProgress(chapter.relativePath, pageIndex = savedPageIndex, pageCount = savedPosition?.pageCount)
                .withReaderAdjacency(chapter.relativePath)
        }

        readerJob = scope.launch {
            try {
                val pages = libraryRepository.extractReaderPages(chapter)
                val expansion = expandedReaderPages(
                    pages = pages.map { ReaderPage.Local(file = it, sourceId = readerSourceId) },
                    seriesKey = seriesKey,
                )
                val restoredPageIndex = expansion.indexOf(savedPosition)
                persistPosition(chapter.relativePath, expansion.pages, restoredPageIndex)
                updateState {
                    copy(
                        readerPages = expansion.pages,
                        readerInitialPageIndex = resumeAt?.let { expansion.indexOf(it) } ?: restoredPageIndex,
                        isLoadingReader = false,
                    )
                        .withReaderProgress(
                            chapter.relativePath,
                            pageIndex = restoredPageIndex,
                            pageCount = expansion.pages.size,
                        )
                        .withReaderAdjacency(chapter.relativePath)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (exc: Exception) {
                ensureActive()
                showOpenError(
                    relativePath = chapter.relativePath,
                    message = userFacingErrorMessage(
                        resources = context.resources,
                        exc = exc,
                        fallback = context.resources.getString(R.string.reader_error_open),
                    ),
                )
            }
        }

        if (online != null) onlineNextJob?.cancel() else resolveOnlineNeighbours(chapter)
        maybeTriggerAutoDownload(chapter)
        maybePerformSmartCleanup(chapter)
    }

    /**
     * Errore di apertura, solo se il capitolo è ancora quello nel lettore: una richiesta annullata
     * può fallire più tardi, quando si sta già leggendo altro.
     */
    private fun showOpenError(relativePath: String, message: String) = updateState {
        if (readerChapter?.relativePath != relativePath) {
            this
        } else {
            copy(isLoadingReader = false, errorMessage = message)
        }
    }

    /** Dove si era arrivati leggendo online il capitolo poi scaricato, dalla stessa fonte. */
    private fun streamingPositionOf(chapter: DownloadedChapter): ReaderPagePosition? {
        val series = state.value.downloadedSeriesOf(chapter.relativePath) ?: return null
        val mangaUrl = series.mangaUrl ?: return null
        val chapterUrl = chapter.chapterId.removePrefix("url:").takeIf { it != chapter.chapterId } ?: return null
        val key = StreamingReaderCacheKey(series.sourceId, mangaUrl, chapterUrl)
        return libraryRepository.readerPagePosition(key.readerPath())
    }

    /** La scheda aperta sotto il lettore, se è quella di [series]. */
    private fun openDetailOf(series: DownloadedSeries): MangaDetails? = state.value.selected?.takeIf {
        LibraryMatching.matchingDownloadedSeries(it, listOf(series), linkedSourcesOf(it)) != null
    }

    /**
     * "Precedente" e "Successivo" proseguono online dove i file scaricati finiscono o hanno un
     * buco. Se la scheda della serie non è già nota la si scarica in silenzio; senza rete restano
     * i vicini scaricati.
     */
    private fun resolveOnlineNeighbours(chapter: DownloadedChapter) {
        onlineNextJob?.cancel()
        val current = state.value
        val series = current.downloadedSeriesOf(chapter.relativePath) ?: return
        val mangaUrl = series.mangaUrl ?: return
        val seriesKey = seriesKeyOf(chapter.relativePath)
        // Senza un successivo si chiede comunque: la fonte può averne pubblicato uno nuovo.
        val known = onlineSeries?.first == seriesKey || !series.hasGapAround(chapter)
        if (current.readerNextChapter != null && known) return
        onlineNextJob = scope.launch {
            val details = try {
                withContext(Dispatchers.IO) {
                    sourceRegistry.resolve(series.sourceId, mangaUrl).fetchMangaDetails(mangaUrl)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch
            }
            if (details.chapters.isEmpty()) return@launch
            onlineSeries = seriesKey to details
            updateState {
                if (readerChapter?.relativePath == chapter.relativePath) {
                    withReaderAdjacency(chapter.relativePath)
                } else {
                    this
                }
            }
        }
    }

    /** Se accanto a [chapter] sembrano mancare capitoli: numeri saltati, o il primo che non è l'1. */
    private fun DownloadedSeries.hasGapAround(chapter: DownloadedChapter): Boolean {
        val number = chapter.numberValue ?: return false
        val index = chapters.indexOfFirst { it.relativePath == chapter.relativePath }
        val previous = chapters.getOrNull(index - 1)?.numberValue ?: BigDecimal.ZERO
        val next = chapters.getOrNull(index + 1)?.numberValue ?: number
        return number - previous > BigDecimal.ONE || next - number > BigDecimal.ONE
    }

    /**
     * Apre un capitolo dalla lista del dettaglio scegliendo la strada giusta: se la copia
     * scaricata esiste si legge quella (niente rete, e la posizione salvata è la stessa del
     * reader offline), altrimenti si va in streaming. Prima questa scelta era un
     * interruttore globale nelle impostazioni, che per giunta rimandava allo streaming
     * anche i capitoli già in libreria.
     */
    fun openChapterFromDetail(details: MangaDetails, chapter: ChapterEntry) {
        val downloaded = LibraryMatching.downloadedChapterFor(
            details = details,
            chapter = chapter,
            library = state.value.library,
            extraBindings = linkedSourcesOf(details),
        )
        if (downloaded != null) {
            openReader(downloaded, knownDetails = details)
        } else {
            openStreamingReader(details, chapter)
        }
    }

    /** I mirror collegati alla serie di [details], solo se è quella della scheda aperta. */
    private fun linkedSourcesOf(details: MangaDetails) = state.value
        .takeIf { it.isSelected(details.mangaUrl) }
        ?.selectedSeriesLink?.sources.orEmpty()

    /**
     * Falso solo se sotto il reader c'è la scheda di un'**altra** serie (widget, "Riprendi"): i
     * suoi letti e i suoi mirror non vanno mescolati con quelli del capitolo aperto.
     */
    private fun MangaUiState.isSelected(mangaUrl: String): Boolean =
        selected == null || selected.mangaUrl == mangaUrl

    fun openStreamingReader(details: MangaDetails, chapter: ChapterEntry) {
        openStreamingReader(
            StreamingReaderChapter(
                sourceId = details.sourceId,
                mangaTitle = details.title,
                mangaUrl = details.mangaUrl,
                chapter = chapter,
                chapters = details.chapters,
            ),
        )
    }

    private fun openStreamingReader(streamingChapter: StreamingReaderChapter, resumeAt: ReaderPagePosition? = null) {
        readerJob?.cancel()
        streamingCacheJob?.cancel()
        streamingPrefetchJob?.cancel()
        onlineNextJob?.cancel()

        val streamingReadChapterIds = readChapterIdsOf(streamingChapter)
        val chapterId = DownloadStorage.stableChapterId(streamingChapter.chapter)
        val readerChapter = streamingChapter.toReaderChapter(isRead = chapterId in streamingReadChapterIds)
        val cacheKey = StreamingReaderCacheKey(
            sourceId = streamingChapter.sourceId,
            mangaUrl = streamingChapter.mangaUrl,
            chapterUrl = streamingChapter.chapter.url,
        )
        reopenPosition = resumeAt?.let { readerChapter.relativePath to it }
        val savedPosition = libraryRepository.readerPagePosition(readerChapter.relativePath)
        val savedPageIndex = savedPosition?.pageIndex ?: 0
        val seriesKey = seriesKeyForStreaming(streamingChapter.sourceId, streamingChapter.mangaUrl)
        updateState {
            copy(
                readerChapter = readerChapter.copy(readerPageIndex = savedPageIndex),
                readerPreviousChapter = null,
                readerNextChapter = null,
                readerPages = emptyList(),
                readerInitialPageIndex = resumeAt?.pageIndex ?: savedPageIndex,
                readerSeriesKey = seriesKey,
                readerReadingMode = resolveReadingMode(seriesKey),
                readerSpreadPageMode = resolveSpreadPageMode(seriesKey),
                isLoadingReader = true,
                errorMessage = null,
                selectedMangaReadChapterIds = if (isSelected(streamingChapter.mangaUrl)) {
                    streamingReadChapterIds
                } else {
                    selectedMangaReadChapterIds
                },
            ).withStreamingReaderAdjacency(streamingChapter)
        }

        readerJob = scope.launch {
            try {
                val cached = withContext(Dispatchers.IO) {
                    streamingCacheRepository.getCachedChapter(cacheKey)
                }
                if (cached != null) {
                    val expansion = expandedReaderPages(cached.toReaderPages(), seriesKey)
                    val restored = expansion.indexOf(savedPosition)
                    persistPosition(readerChapter.relativePath, expansion.pages, restored)
                    updateState {
                        withStreamingReaderPayload(
                            expectedRelativePath = readerChapter.relativePath,
                            streamingChapter = streamingChapter,
                            pages = expansion.pages,
                            restoredPageIndex = restored,
                            visiblePageIndex = resumeAt?.let { expansion.indexOf(it) },
                        )
                    }
                    return@launch
                }

                // Se il prefetch del capitolo successivo ha fatto in tempo a finire mentre
                // si leggevano le ultime pagine, qui la rete non si tocca affatto.
                val pageUrls = consumePrefetchedStreamingPages(streamingChapter)
                    ?: withContext(Dispatchers.IO) {
                        sourceRegistry
                            .requireById(streamingChapter.sourceId)
                            .fetchChapterPageImageUrls(streamingChapter.chapter.url)
                    }
                if (pageUrls.isEmpty()) {
                    throw IllegalStateException("Nessuna pagina trovata per il capitolo")
                }

                val remote = unexpandedReaderPages(
                    pageUrls.map { url ->
                        ReaderPage.Remote(
                            url = url,
                            referer = streamingChapter.chapter.url,
                            sourceId = streamingChapter.sourceId,
                        )
                    },
                )
                val restored = remote.indexOf(savedPosition)
                val visible = resumeAt?.let { remote.indexOf(it) } ?: restored
                persistPosition(readerChapter.relativePath, remote.pages, restored)
                updateState {
                    withStreamingReaderPayload(
                        expectedRelativePath = readerChapter.relativePath,
                        streamingChapter = streamingChapter,
                        pages = remote.pages,
                        restoredPageIndex = restored,
                        visiblePageIndex = visible,
                    )
                }

                streamingCacheJob = scope.launch {
                    try {
                        awaitFirstPagesLoaded(
                            pageUrls.drop(visible).take(STREAMING_CACHE_AWAITED_PAGES),
                        )
                        val completed = withContext(Dispatchers.IO) {
                            streamingCacheRepository.cacheCompleteChapter(
                                key = cacheKey,
                                title = streamingChapter.chapter.displayLabel(),
                                pageUrls = pageUrls,
                                referer = streamingChapter.chapter.url,
                            )
                        }
                        val expansion = expandedReaderPages(completed.toReaderPages(), seriesKey)
                        val current = state.value
                        val furthestPage = current.readerChapter
                            ?.takeIf { it.relativePath == readerChapter.relativePath }
                            ?.let { maxOf(it.readerPageIndex ?: 0, current.readerInitialPageIndex) }
                        // Se la lettura si sposterebbe (strisce spezzate, doppie già passate)
                        // restano le pagine remote: la copia su disco serve alla riapertura.
                        if (furthestPage != null && expansion.canReplaceWhileReading(
                                currentCount = pageUrls.size,
                                furthestPage = furthestPage,
                                paged = current.readerReadingMode.isPaged,
                            )
                        ) {
                            persistPosition(
                                readerChapter.relativePath,
                                expansion.pages,
                                current.readerChapter.readerPageIndex ?: 0,
                            )
                            updateState {
                                withStreamingReaderPayload(
                                    expectedRelativePath = readerChapter.relativePath,
                                    streamingChapter = streamingChapter,
                                    pages = expansion.pages,
                                )
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Streaming already has remote pages. Cache refresh is best-effort.
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (exc: Exception) {
                ensureActive()
                showOpenError(
                    relativePath = readerChapter.relativePath,
                    message = userFacingErrorMessage(
                        resources = context.resources,
                        exc = exc,
                        fallback = context.resources.getString(R.string.reader_error_open_online),
                        sourceName = MangaSourceCatalog.displayName(streamingChapter.sourceId),
                    ),
                )
            }
        }
    }

    /**
     * Aspetta che Coil abbia scaricato le pagine [urls] che sta per mostrare: salvare il capitolo
     * insieme alla lettura le farebbe viaggiare due volte, dopo si copiano dalla sua cache.
     * Con un limite: una pagina che non arriva non deve impedire il salvataggio.
     */
    @OptIn(ExperimentalCoilApi::class)
    private suspend fun awaitFirstPagesLoaded(urls: List<String>) {
        delay(STREAMING_CACHE_START_DELAY_MS)
        val diskCache = context.imageLoader.diskCache ?: return
        withTimeoutOrNull(STREAMING_CACHE_MAX_WAIT_MS) {
            while (
                !withContext(Dispatchers.IO) {
                    urls.all { url -> diskCache.openSnapshot(url)?.use { true } ?: false }
                }
            ) {
                delay(STREAMING_CACHE_POLL_MS)
            }
        }
    }

    /**
     * Consuma il prefetch se riguarda proprio [streamingChapter]. Il risultato vale una volta
     * sola: dopo l'apertura il "prossimo capitolo" è un altro, e tenerlo in giro significherebbe
     * rischiare di servire pagine vecchie a un capitolo omonimo di un'altra serie.
     */
    private fun consumePrefetchedStreamingPages(streamingChapter: StreamingReaderChapter): List<String>? {
        val prefetched = prefetchedStreamingChapter ?: return null
        prefetchedStreamingChapter = null
        return prefetched.pagesFor(
            sourceId = streamingChapter.sourceId,
            chapterUrl = streamingChapter.chapter.url,
        )
    }

    /** Vicino alla fine del capitolo prepara il successivo, dal file se è scaricato o dalla rete. */
    private fun maybePrepareNextChapter(pageIndex: Int, pageCount: Int) {
        val next = state.value.readerNextChapter ?: return
        if (!isNearChapterEnd(pageIndex, pageCount, STREAMING_PREFETCH_TRIGGER_PAGES)) return
        if (streamingPrefetchJob?.isActive == true) return
        val streaming = next.streamingChapter
        val downloaded = next.downloadedChapter ?: streaming?.let(::downloadedCopyOf)
        when {
            downloaded != null -> maybeExtractNextChapter(downloaded)
            streaming != null -> maybePrefetchNextStreamingChapter(streaming)
        }
    }

    /**
     * Estrae in anticipo le pagine di [next]: farlo all'apertura lascia il lettore vuoto finché
     * l'intero .cbz non è su disco. Aprendolo a metà estrazione si aspetta solo quel che manca.
     */
    private fun maybeExtractNextChapter(next: DownloadedChapter) {
        if (preparedChapterPath == next.relativePath) return
        preparedChapterPath = next.relativePath
        streamingPrefetchJob = scope.launch {
            try {
                libraryRepository.extractReaderPages(next)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Se il file è rovinato lo dirà l'apertura del capitolo.
            }
        }
    }

    /**
     * Vicino alla fine di un capitolo letto in streaming, risolve in anticipo le pagine del
     * successivo e scalda la cache di Coil con le prime.
     *
     * È il momento di attesa che un lettore online incontra a ogni capitolo: premuto "avanti",
     * l'app deve scaricare la pagina HTML del capitolo, estrarne gli URL e solo allora chiedere
     * la prima immagine — tre viaggi in fila, tutti a schermo vuoto. Anticipandoli mentre si
     * leggono le ultime pagine, il salto diventa quasi immediato.
     *
     * Costa una richiesta HTML e poche immagini, non l'intero capitolo: chi si ferma a fine
     * capitolo non si porta a casa megabyte che non ha chiesto.
     */
    private fun maybePrefetchNextStreamingChapter(next: StreamingReaderChapter) {
        if (prefetchedStreamingChapter?.chapterUrl == next.chapter.url) return

        streamingPrefetchJob = scope.launch {
            try {
                val cacheKey = StreamingReaderCacheKey(
                    sourceId = next.sourceId,
                    mangaUrl = next.mangaUrl,
                    chapterUrl = next.chapter.url,
                )
                val pageUrls = withContext(Dispatchers.IO) {
                    // Già in cache su disco: si aprirà da lì, non c'è niente da anticipare.
                    if (streamingCacheRepository.getCachedChapter(cacheKey) != null) return@withContext null
                    sourceRegistry
                        .requireById(next.sourceId)
                        .fetchChapterPageImageUrls(next.chapter.url)
                        .takeIf { it.isNotEmpty() }
                } ?: return@launch

                prefetchedStreamingChapter = PrefetchedStreamingChapter(
                    sourceId = next.sourceId,
                    chapterUrl = next.chapter.url,
                    pageUrls = pageUrls,
                )
                warmImageCache(
                    urls = pageUrls.take(STREAMING_PREFETCH_WARM_PAGES),
                    referer = next.chapter.url,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Anticipare è un di più: se fallisce, l'apertura del capitolo rifà la strada
                // normale e l'utente non vede alcuna differenza se non l'attesa di prima.
            }
        }
    }

    /**
     * Mette in coda a Coil le immagini indicate, così quando toccherà mostrarle saranno già
     * scaricate. La chiave di memoria può differire da quella che userà il reader (le pagine
     * doppie applicano trasformazioni), ma la cache su disco è per URL: il viaggio in rete si
     * risparmia comunque, che è la parte lenta.
     */
    private fun warmImageCache(urls: List<String>, referer: String) {
        val context = context
        val headers = NetworkHeaders.Builder().set("Referer", referer).build()
        // Come le chiederà il lettore, altrimenti la copia in memoria non verrebbe riusata.
        val splitTallPages = !state.value.readerReadingMode.isPaged
        urls.forEach { url ->
            context.imageLoader.enqueue(
                ImageRequest.Builder(context)
                    .data(url)
                    .httpHeaders(headers)
                    .apply { if (splitTallPages) splitTallReaderPages() }
                    .build(),
            )
        }
    }

    /**
     * [pageIndex] è la pagina visibile: da lì riparte il lettore se viene ricreato o cambia
     * modalità. Il progresso salvato e il "letto" restano invece sulla pagina più avanzata.
     */
    fun saveReaderPagePosition(pageIndex: Int, pageCount: Int, allowCompletion: Boolean) {
        val pages = state.value.readerPages
        val chapter = state.value.readerChapter ?: return
        // Una chiamata in ritardo, su un elenco che non è più quello aperto: l'indice non vale.
        if (pages.isNotEmpty() && pages.size != pageCount) return
        val safePageCount = pageCount.coerceAtLeast(1)
        val safePageIndex = pageIndex.coerceIn(0, safePageCount - 1)
        val currentPageIndex = chapter.readerPageIndex ?: -1
        val nextPageIndex = if (allowCompletion) {
            maxOf(currentPageIndex, safePageIndex)
        } else {
            currentPageIndex.coerceAtLeast(0).coerceIn(0, safePageCount - 1)
        }
        // Prima dell'uscita anticipata: un capitolo di una pagina è già all'ultima appena aperto.
        val newlyRead = allowCompletion && nextPageIndex >= safePageCount - 1 && !chapter.isRead
        if (!newlyRead && chapter.readerPageIndex == nextPageIndex && chapter.readerPageCount == safePageCount) {
            if (state.value.readerInitialPageIndex != safePageIndex) {
                updateState { copy(readerInitialPageIndex = safePageIndex) }
            }
            return
        }

        // Unico punto di persistenza: stessa chiave (relativePath) per scaricati e streaming.
        // Scrittura immediata (prefs.apply è già asincrono): la posizione deve essere durevole
        // anche se l'app viene chiusa subito dopo, senza attendere alcun boundary.
        // Il timestamp di lettura si scrive SOLO qui (avanzamento reale di pagina), non nei
        // restore di apertura, così "Continua a leggere" ordina per lettura, non per apertura.
        libraryRepository.saveReaderPagePosition(
            relativePath = chapter.relativePath,
            pageIndex = nextPageIndex,
            pageCount = safePageCount,
            lastReadAtMillis = System.currentTimeMillis(),
            sourcePageIndex = sourcePageIndexes(pages).getOrNull(nextPageIndex),
        )

        // A fine capitolo marca "letto" nello store giusto (metadata per gli scaricati,
        // prefs streaming per l'online).
        var streamingReadId: String? = null
        if (newlyRead) {
            val downloaded = chapter.downloadedChapter
            val streaming = chapter.streamingChapter
            if (downloaded != null) {
                writeReadState { libraryRepository.markChapterRead(downloaded) }
            } else if (streaming != null) {
                streamingReadId = libraryRepository.markStreamingChapterRead(
                    seriesKey = seriesKeyFor(
                        streaming.sourceId,
                        streaming.mangaUrl,
                        streaming.mangaTitle,
                    ),
                    sourceId = streaming.sourceId,
                    mangaUrl = streaming.mangaUrl,
                    chapter = streaming.chapter,
                )
            }
        }

        val memoryUpdate = readerMemoryUpdate(
            chapter = chapter,
            pagesSeen = nextPageIndex + 1,
            pageCount = safePageCount,
            newlyRead = newlyRead,
        )
        // Libreria e serie aperta non si vedono col reader aperto: ricostruirle a ogni pagina
        // (e con loro le etichette dei preferiti in MainActivity) costava più dell'avanzamento
        // stesso. Si allineano alla chiusura del reader, o subito se il capitolo è finito.
        if (newlyRead) {
            pendingLibraryProgress.remove(chapter.relativePath)
        } else {
            pendingLibraryProgress[chapter.relativePath] = nextPageIndex to safePageCount
        }

        // Una sola emissione per pagina: avanzamento, eventuale "letto" streaming e memoria.
        updateState {
            withReaderProgress(
                relativePath = chapter.relativePath,
                pageIndex = nextPageIndex,
                pageCount = safePageCount,
                markRead = newlyRead,
                applyToLibrary = newlyRead,
            ).let { current ->
                if (streamingReadId != null && current.isSelected(chapter.streamingChapter?.mangaUrl.orEmpty())) {
                    current.copy(selectedMangaReadChapterIds = current.selectedMangaReadChapterIds + streamingReadId)
                } else {
                    current
                }
            }.withReaderMemoryUpdate(memoryUpdate).copy(readerInitialPageIndex = safePageIndex)
        }
        if (memoryUpdate?.persistNow == true) {
            persistReadingMemory()
        }

        if (newlyRead) {
            onChapterRead(chapter)
        }

        maybePrepareNextChapter(pageIndex = nextPageIndex, pageCount = safePageCount)
    }

    private fun maybeTriggerAutoDownload(chapter: DownloadedChapter) {
        val settings = state.value.settings
        if (!settings.autoDownloadEnabled) return
        val series = state.value.downloadedSeriesOf(chapter.relativePath) ?: return
        val mangaUrl = series.mangaUrl?.takeIf { it.isNotBlank() } ?: return

        val chapters = series.chapters
        val currentIndex = chapters.indexOfFirst { it.relativePath == chapter.relativePath }
        if (currentIndex < 0) return
        val chaptersAfter = chapters.size - 1 - currentIndex
        if (chaptersAfter > settings.autoDownloadTriggerChapters) return

        if (autoDownloadJob?.isActive == true) return

        val downloadedNumbers = chapters.mapNotNull { it.numberValue }.toSet()
        val highestDownloaded = downloadedNumbers.maxOrNull() ?: return
        val batchSize = settings.autoDownloadBatchSize

        autoDownloadJob = scope.launch {
            try {
                val details = withContext(Dispatchers.IO) {
                    sourceRegistry.resolve(series.sourceId, mangaUrl).fetchMangaDetails(mangaUrl)
                }
                val missing = details.chapters
                    .asSequence()
                    .filter { remote ->
                        remote.numberValue > highestDownloaded &&
                            remote.numberValue !in downloadedNumbers
                    }
                    .sortedBy { it.numberValue }
                    .take(batchSize)
                    .toList()
                if (missing.isEmpty()) return@launch
                withContext(Dispatchers.IO) {
                    DownloadWorker.enqueue(
                        context,
                        missing.first().url,
                        missing.last().url,
                        sourceId = series.sourceId,
                        series.title,
                        mangaUrl,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Silent: auto-download is best-effort
            }
        }
    }

    private fun maybePerformSmartCleanup(chapter: DownloadedChapter) {
        val settings = state.value.settings
        if (!settings.smartCleanupEnabled) return
        if (smartCleanupJob?.isActive == true) return

        val series = state.value.downloadedSeriesOf(chapter.relativePath) ?: return
        val currentIndex = series.chapters.indexOfFirst { it.relativePath == chapter.relativePath }
        if (currentIndex <= 0) return

        val keepPrevious = settings.smartCleanupKeepPreviousChapters.coerceAtLeast(0)
        val deleteUntilIndex = (currentIndex - keepPrevious).coerceAtLeast(0)
        if (deleteUntilIndex <= 0) return

        val chaptersToDelete = series.chapters
            .take(deleteUntilIndex)
            .filter { it.isRead }

        if (chaptersToDelete.isEmpty()) return

        smartCleanupJob = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    libraryRepository.deleteChapters(series, chaptersToDelete)
                }
                val snapshot = scanLibrarySnapshot()
                updateState { withLibrarySnapshot(snapshot) }
                persistReadingMemory()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Silent: automatic cleanup is best-effort
            }
        }
    }

    fun closeReader() {
        readerJob?.cancel()
        streamingCacheJob?.cancel()
        streamingPrefetchJob?.cancel()
        onlineNextJob?.cancel()
        // Consolida su disco le pagine avanzate durante la sessione di lettura (la scrittura
        // per-swipe è deliberatamente rimandata, vedi readerMemoryUpdate).
        persistReadingMemory()
        updateState { clearedReaderState() }
        pendingLibraryProgress.clear()
    }


    /**
     * Long-press su un capitolo scaricato: letto/non letto a mano, senza doverlo aprire
     * (es. già letto altrove in streaming, o da rileggere). Prima lo stato cambiava solo
     * arrivando in fondo al capitolo nel reader.
     */
    fun setChapterRead(chapter: DownloadedChapter, read: Boolean) {
        // Prima del refresh: il seed dello snapshot deve vedere la memoria già aggiornata.
        recordChaptersMarkedInMemory(listOf(chapter), read)
        writeReadState(refreshLibrary = true) {
            if (read) {
                libraryRepository.markChapterRead(chapter)
            } else {
                libraryRepository.markChapterUnread(chapter)
            }
        }
    }

    /** "Segna come letti fino a qui": tutti i capitoli della serie fino a [chapter] incluso. */
    fun markChaptersReadUpTo(chapter: DownloadedChapter) {
        val series = state.value.selectedDownloadedSeries ?: return
        val index = series.chapters.indexOfFirst { it.relativePath == chapter.relativePath }
        if (index < 0) {
            return
        }
        val toMark = series.chapters.take(index + 1).filterNot { it.isRead }
        recordChaptersMarkedInMemory(toMark, read = true)
        writeReadState(refreshLibrary = true) { libraryRepository.markChaptersRead(toMark) }
    }

    /**
     * Letto/non letto dalla scheda, anche per capitoli mai scaricati: chi arriva da un'altra app
     * può segnare a che punto è. Vale per lo streaming e per le eventuali copie scaricate.
     */
    fun setDetailChaptersRead(details: MangaDetails, chapters: List<ChapterEntry>, read: Boolean) {
        if (chapters.isEmpty()) return
        val seriesKey = seriesKeyFor(details.sourceId, details.mangaUrl, details.title)
        libraryRepository.setStreamingChaptersRead(seriesKey, details.sourceId, details.mangaUrl, chapters, read)
        recordStreamingMarkedInMemory(details, chapters, read)
        updateState {
            if (!isSelected(details.mangaUrl)) return@updateState this
            copy(
                selectedMangaReadChapterIds = libraryRepository
                    .streamingReadChapterIds(seriesKey, details.sourceId, details.mangaUrl),
            )
        }

        val series = LibraryMatching
            .matchingDownloadedSeries(details, state.value.library, linkedSourcesOf(details)) ?: return
        val copies = LibraryMatching.downloadedChaptersFor(series, chapters).filter { it.isRead != read }
        recordChaptersMarkedInMemory(copies, read)
        writeReadState(refreshLibrary = true) {
            if (read) {
                libraryRepository.markChaptersRead(copies)
            } else {
                copies.forEach { libraryRepository.markChapterUnread(it) }
                libraryRepository.forgetReadChapterIds(
                    series,
                    chapters.mapTo(HashSet()) { DownloadStorage.stableChapterId(it) },
                )
            }
        }
    }

    /**
     * Allinea la memoria di lettura ai capitoli segnati dalla scheda. I record già presenti si
     * correggono; di nuovi se ne crea **uno solo**, per l'ultimo capitolo: basta perché il
     * preferito risulti "In lettura", mentre uno per capitolo gonfierebbe statistiche e dati
     * salvati con centinaia di letture mai avvenute nell'app.
     */
    private fun recordStreamingMarkedInMemory(details: MangaDetails, chapters: List<ChapterEntry>, read: Boolean) {
        val memory = state.value.readingMemory
        val updates = mutableMapOf<String, ReadChapterMemory>()
        chapters.forEachIndexed { index, chapter ->
            val path = StreamingReaderChapter(details.sourceId, details.title, details.mangaUrl, chapter, emptyList())
                .toReaderChapter().relativePath
            val existing = memory[path]
            when {
                !read -> {
                    libraryRepository.clearReaderPagePosition(path)
                    existing?.let { updates[path] = it.copy(isRead = false, pagesRead = 0, lastReadAtMillis = 0L) }
                }
                existing != null -> updates[path] =
                    existing.copy(isRead = true, pagesRead = maxOf(existing.pagesRead, existing.pageCount ?: 0))
                index == chapters.lastIndex -> updates[path] = ReadChapterMemory(
                    seriesKey = seriesKeyForStreaming(details.sourceId, details.mangaUrl),
                    seriesTitle = details.title,
                    chapterLabel = chapter.displayLabel(),
                    pagesRead = 0,
                    pageCount = null,
                    isRead = true,
                    lastReadAtMillis = 0L,
                    sourceId = details.sourceId,
                    mangaUrl = details.mangaUrl,
                    chapterUrl = chapter.url,
                    coverUrl = details.coverUrl.orEmpty(),
                )
            }
        }
        if (updates.isEmpty()) return
        updateState { copy(readingMemory = readingMemory + updates) }
        persistReadingMemory()
    }

    /** Voce del menu serie in libreria: tutti i capitoli scaricati segnati come letti. */
    fun markAllChaptersRead(series: DownloadedSeries) {
        val toMark = series.chapters.filterNot { it.isRead }
        recordChaptersMarkedInMemory(toMark, read = true)
        writeReadState(refreshLibrary = true) { libraryRepository.markChaptersRead(toMark) }
    }

    /**
     * Scrive su disco un cambio di stato "letto" fuori dal main thread. Le scritture passano
     * in fila da [readStateMutex] (FIFO: due tap rapidi arrivano su disco nell'ordine giusto)
     * e girano in un job proprio, non in [libraryJob]: il refresh successivo cancella il
     * refresh precedente, e con esso sparirebbe anche una scrittura non ancora partita.
     */
    private fun writeReadState(refreshLibrary: Boolean = false, write: suspend () -> Unit) {
        scope.launch {
            try {
                readStateMutex.withLock { write() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Best-effort: lo stato in memoria è già aggiornato, il refresh riallinea la UI.
            }
            if (refreshLibrary) refreshLibraryAfterReadChange()
        }
    }

    /** Riallinea libreria/serie aperta dopo un cambio manuale dello stato di lettura. */
    private fun refreshLibraryAfterReadChange() {
        libraryJob?.cancel()
        libraryJob = scope.launch {
            try {
                val snapshot = scanLibrarySnapshot()
                updateState { withLibrarySnapshot(snapshot) }
                persistReadingMemory()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Best-effort: lo stato su disco è già scritto, la UI si riallinea al prossimo refresh.
            }
        }
    }

    fun deleteDownloadedChapter(chapter: DownloadedChapter) {
        val series = state.value.selectedDownloadedSeries ?: return
        mutateLibrary(fallbackErrorMessage = context.resources.getString(R.string.reader_error_delete_chapter)) {
            libraryRepository.deleteChapters(series, listOf(chapter))
        }
    }

    /**
     * Elimina i soli capitoli già **letti** di [series] (tiene quello in corso e i non letti),
     * liberando spazio senza smontare la serie. Riusa lo stesso percorso di [deleteDownloadedChapter]
     * ma su una lista, e funziona per qualunque serie della libreria (non solo quella selezionata),
     * così è invocabile sia dalla Libreria sia dalla Gestione memoria. La baseline "letto" resta nei
     * metadati (vedi [LibraryRepository.deleteChapters]): i capitoli si possono riscaricare restando
     * segnati come letti. Se tutti i capitoli sono letti, la cartella viene rimossa del tutto.
     */
    fun deleteReadChapters(series: DownloadedSeries) {
        val readChapters = series.chapters.filter { it.isRead }
        if (readChapters.isEmpty()) return

        mutateLibrary(fallbackErrorMessage = context.resources.getString(R.string.reader_error_delete_read)) {
            libraryRepository.deleteChapters(series, readChapters)
        }
    }

    /**
     * Come [deleteReadChapters] ma su tutta la libreria. Una sola mutazione: chiamare
     * [deleteReadChapters] in ciclo non funziona, perché ogni chiamata annulla la precedente.
     */
    fun deleteAllReadChapters(library: List<DownloadedSeries>) {
        val targets = library.mapNotNull { series ->
            series.chapters.filter { it.isRead }.takeIf { it.isNotEmpty() }?.let { series to it }
        }
        if (targets.isEmpty()) return

        mutateLibrary(fallbackErrorMessage = context.resources.getString(R.string.reader_error_delete_read)) {
            targets.forEach { (series, chapters) -> libraryRepository.deleteChapters(series, chapters) }
        }
    }

    fun deleteDownloadedSeries(series: DownloadedSeries? = state.value.selectedDownloadedSeries) {
        val targetSeries = series ?: return

        mutateLibrary(
            fallbackErrorMessage = context.resources.getString(R.string.reader_error_delete_manga),
            clearReader = true,
        ) {
            libraryRepository.deleteSeries(targetSeries)
        }
    }

    private fun mutateLibrary(
        fallbackErrorMessage: String,
        clearReader: Boolean = false,
        mutation: suspend () -> Unit,
    ) {
        libraryJob?.cancel()
        if (clearReader) readerJob?.cancel()
        streamingCacheJob?.cancel()
        streamingPrefetchJob?.cancel()
        smartCleanupJob?.cancel()
        updateState { copy(isLoadingLibrary = true, errorMessage = null) }
        libraryJob = scope.launch {
            try {
                withContext(Dispatchers.IO) { mutation() }
                val snapshot = scanLibrarySnapshot()
                updateState {
                    val baseState = if (clearReader) clearedReaderState() else this
                    baseState.withLibrarySnapshot(snapshot).copy(isLoadingLibrary = false)
                }
                if (clearReader) pendingLibraryProgress.clear()
                persistReadingMemory()
            } catch (e: CancellationException) {
                throw e
            } catch (exc: Exception) {
                updateState {
                    copy(
                        isLoadingLibrary = false,
                        errorMessage = localErrorMessage(context.resources, exc, fallbackErrorMessage),
                    )
                }
            }
        }
    }

    fun openPreviousReaderChapter() {
        state.value.readerPreviousChapter?.let(::openAdjacentChapter)
    }

    fun openNextReaderChapter() {
        state.value.readerNextChapter?.let(::openAdjacentChapter)
    }

    /** Riapre il capitolo corrente del reader: CTA "Riprova" quando il fetch delle pagine fallisce. */
    fun retryReaderLoad() {
        reopenCurrentChapter()
    }

    /** Passando a un altro capitolo vale la copia scaricata, se c'è, anche arrivando dallo streaming. */
    private fun openAdjacentChapter(chapter: ReaderChapter) {
        val streaming = chapter.streamingChapter ?: return openReaderChapter(chapter)
        openChapterFromDetail(streaming.toDetails(), streaming.chapter)
    }

    private fun downloadedCopyOf(streaming: StreamingReaderChapter): DownloadedChapter? {
        val details = streaming.toDetails()
        return LibraryMatching.downloadedChapterFor(
            details = details,
            chapter = streaming.chapter,
            library = state.value.library,
            extraBindings = linkedSourcesOf(details),
        )
    }

    private fun StreamingReaderChapter.toDetails() = MangaDetails(
        sourceId = sourceId,
        title = mangaTitle,
        coverUrl = null,
        mangaUrl = mangaUrl,
        chapters = chapters,
    )

    private fun readChapterIdsOf(streaming: StreamingReaderChapter): Set<String> =
        libraryRepository.streamingReadChapterIds(
            seriesKeyFor(streaming.sourceId, streaming.mangaUrl, streaming.mangaTitle),
            streaming.sourceId,
            streaming.mangaUrl,
        )

    private fun openReaderChapter(chapter: ReaderChapter, resumeAt: ReaderPagePosition? = null) {
        chapter.downloadedChapter?.let {
            openReader(it, knownDetails = null, resumeAt = resumeAt)
            return
        }
        chapter.streamingChapter?.let { openStreamingReader(it, resumeAt) }
    }


    private fun MangaUiState.withLibrarySnapshot(snapshot: List<DownloadedSeries>): MangaUiState {
        // Memoria di lettura: assorbe i progressi dello snapshot (seed monotono, che è anche
        // la migrazione per chi aveva già letture) e reidrata il "letto" sulle serie
        // eliminate e riscaricate. La scrittura su disco la fa il chiamante
        // (persistReadingMemory) fuori dalla lambda di updateState.
        val seededMemory = seedReadingMemory(readingMemory, snapshot)
        val rehydrated = snapshot.map { it.withReadingMemoryApplied(seededMemory) }

        val selectedDirectory = selectedDownloadedSeries?.directory?.absolutePath
        val updatedSelected = rehydrated.firstOrNull { it.directory.absolutePath == selectedDirectory }
        val readerPath = readerChapter?.downloadedChapter?.relativePath
        val updatedReader = readerPath?.let { path ->
            updatedSelected?.chapters?.firstOrNull { it.relativePath == path }
                ?: rehydrated.asSequence()
                    .flatMap { it.chapters.asSequence() }
                    .firstOrNull { it.relativePath == path }
        }

        return copy(
            library = rehydrated,
            readingMemory = seededMemory,
            selectedDownloadedSeries = updatedSelected,
            // La pagina resta quella del lettore: la scansione può essere più vecchia, e un
            // indice più basso farebbe arretrare il progresso al prossimo salvataggio.
            readerChapter = updatedReader?.toReaderChapter()?.copy(
                readerPageIndex = readerChapter.readerPageIndex,
                readerPageCount = readerChapter.readerPageCount,
            ) ?: readerChapter,
        ).let { updated ->
            // In streaming i vicini vengono dall'elenco online: la libreria non li conosce, e
            // ricalcolarli da lì toglieva "Precedente" e "Successivo" a fine download.
            if (readerPath == null) updated else updated.withReaderAdjacency(updatedReader?.relativePath ?: readerPath)
        }
    }

    /**
     * Scrive memoria e diario di lettura su disco solo se diversi dagli ultimi persistiti.
     * La serializzazione (una voce per ogni capitolo mai letto) gira su [readingMemoryDispatcher],
     * non sul main thread. Ritorna la scrittura accodata, o `null` se non c'era niente da fare.
     */
    fun persistReadingMemory(): Job? {
        val memory = state.value.readingMemory
        val diary = state.value.readingDiary
        val memoryChanged = memory !== lastPersistedReadingMemory && memory != lastPersistedReadingMemory
        val diaryChanged = diary !== lastPersistedReadingDiary && diary != lastPersistedReadingDiary
        if (!memoryChanged && !diaryChanged) return null
        if (memoryChanged) lastPersistedReadingMemory = memory
        if (diaryChanged) lastPersistedReadingDiary = diary
        return readingMemoryWriter.launch {
            if (memoryChanged) readingMemoryStore.persist(memory)
            if (diaryChanged) readingDiaryStore.persist(diary)
        }
    }

    /** La serie che possiede [seriesKey] (nome cartella), se ancora in libreria. */
    private fun seriesForKey(seriesKey: String): DownloadedSeries? {
        val current = state.value
        return current.selectedDownloadedSeries?.takeIf { it.directory.name == seriesKey }
            ?: current.library.firstOrNull { it.directory.name == seriesKey }
    }

    /**
     * Calcola il record della memoria di lettura per l'avanzamento del reader (merge monotono:
     * i numeri non regrediscono), da applicare con [withReaderMemoryUpdate] nella stessa
     * emissione di stato dell'avanzamento di pagina; `null` se non cambia niente. Vale per scaricati e streaming: le statistiche contano anche
     * le letture online e sopravvivono all'eliminazione dei download.
     */
    private fun readerMemoryUpdate(
        chapter: ReaderChapter,
        pagesSeen: Int,
        pageCount: Int,
        newlyRead: Boolean,
    ): ReaderMemoryUpdate? {
        val streaming = chapter.streamingChapter
        val seriesKey: String
        val seriesTitle: String
        val sourceId: String
        if (streaming != null) {
            seriesKey = seriesKeyForStreaming(streaming.sourceId, streaming.mangaUrl)
            seriesTitle = streaming.mangaTitle
            sourceId = streaming.sourceId
        } else {
            seriesKey = seriesKeyOf(chapter.relativePath)
            val series = seriesForKey(seriesKey)
            seriesTitle = series?.title ?: seriesKey
            sourceId = series?.sourceId.orEmpty()
        }
        val now = System.currentTimeMillis()
        val record = ReadChapterMemory(
            seriesKey = seriesKey,
            seriesTitle = seriesTitle,
            chapterLabel = chapter.title.ifBlank {
                chapter.downloadedChapter?.displayLabel().orEmpty()
            },
            pagesRead = pagesSeen,
            pageCount = pageCount,
            isRead = chapter.isRead || newlyRead,
            lastReadAtMillis = now,
            sourceId = sourceId,
            // Solo per lo streaming: la chiave del record è un hash, quindi senza queste
            // due coordinate il capitolo sparirebbe dalla cronologia come destinazione.
            mangaUrl = streaming?.mangaUrl.orEmpty(),
            chapterUrl = streaming?.chapter?.url.orEmpty(),
            // La copertina si prende dalla scheda aperta, e solo se è davvero questa serie.
            coverUrl = streaming
                ?.let { s -> state.value.selected?.takeIf { it.mangaUrl == s.mangaUrl }?.coverUrl }
                .orEmpty(),
        )
        val current = state.value.readingMemory[chapter.relativePath]
        val next = current?.mergedWith(record) ?: record
        if (next == current) return null

        // Diario giornaliero: registra i delta reali di questa sessione (pagine avanzate,
        // capitolo appena finito), mai i valori assoluti — le riletture non gonfiano i numeri.
        return ReaderMemoryUpdate(
            relativePath = chapter.relativePath,
            record = next,
            dayKey = diaryDayKey(now),
            chaptersDelta = if (next.isRead && current?.isRead != true && newlyRead) 1 else 0,
            pagesDelta = (next.pagesRead - (current?.pagesRead ?: 0)).coerceAtLeast(0),
            // Su disco solo ai passaggi significativi (nuovo record, capitolo completato): la
            // posizione per-pagina è già durevole nelle prefs del reader e riserializzare
            // l'intera mappa a ogni swipe crescerebbe col totale dei capitoli mai letti.
            // Il resto viene scritto alla chiusura del reader e a ogni snapshot libreria.
            persistNow = current == null || next.isRead != current.isRead,
        )
    }

    private fun MangaUiState.withReaderMemoryUpdate(update: ReaderMemoryUpdate?): MangaUiState {
        if (update == null) return this
        return copy(
            readingMemory = readingMemory + (update.relativePath to update.record),
            readingDiary = pruneReadingDiary(
                readingDiary.withReadingActivity(update.dayKey, update.chaptersDelta, update.pagesDelta),
                today = LocalDate.now(),
            ),
        )
    }

    /**
     * Allinea la memoria di lettura a un letto/non letto deciso a mano (long-press, "fino a
     * qui", "tutti letti"). Override esplicito, non merge: "non letto" deve poter regredire.
     * Nessun timestamp nuovo: il letto a mano non entra nella cronologia "Letti di recente";
     * il "non letto" azzera anche pagine e timestamp, come il reset del progresso su disco.
     */
    private fun recordChaptersMarkedInMemory(chapters: List<DownloadedChapter>, read: Boolean) {
        val first = chapters.firstOrNull() ?: return
        val current = state.value
        // Tutti i capitoli di una chiamata appartengono alla stessa serie: risolve una volta.
        val seriesKey = seriesKeyOf(first.relativePath)
        val series = seriesForKey(seriesKey)
        val updates = mutableMapOf<String, ReadChapterMemory>()
        for (chapter in chapters) {
            val existing = current.readingMemory[chapter.relativePath]
            val base = existing ?: ReadChapterMemory(
                seriesKey = seriesKeyOf(chapter.relativePath),
                seriesTitle = series?.title ?: seriesKeyOf(chapter.relativePath),
                chapterLabel = chapter.displayLabel(),
                pagesRead = 0,
                pageCount = chapter.readerPageCount,
                isRead = false,
                lastReadAtMillis = chapter.lastReadAtMillis ?: 0L,
                sourceId = series?.sourceId.orEmpty(),
            )
            val next = if (read) {
                base.copy(
                    isRead = true,
                    pagesRead = maxOf(base.pagesRead, base.pageCount ?: chapter.readerPageCount ?: 0),
                )
            } else {
                base.copy(isRead = false, pagesRead = 0, lastReadAtMillis = 0L)
            }
            if (next != existing) {
                updates[chapter.relativePath] = next
            }
        }
        if (updates.isEmpty()) return
        updateState { copy(readingMemory = readingMemory + updates) }
        persistReadingMemory()
    }

    /**
     * Unico aggiornatore dello stato di lettura di un capitolo (posizione pagina e/o
     * "letto"), applicato in modo coerente ovunque viva: libreria, serie selezionata e
     * capitolo aperto nel reader. Vale sia per i capitoli scaricati sia per lo streaming
     * (per lo streaming aggiorna solo il readerChapter, non essendo presente in libreria).
     * La persistenza su disco la fa il chiamante via LibraryRepository.
     */
    private fun MangaUiState.withReaderProgress(
        relativePath: String,
        pageIndex: Int? = null,
        pageCount: Int? = null,
        markRead: Boolean = false,
        applyToLibrary: Boolean = true,
    ): MangaUiState {
        val readChapterId = if (markRead) {
            (selectedDownloadedSeries?.chapters.orEmpty() + library.flatMap { it.chapters })
                .firstOrNull { it.relativePath == relativePath }
                ?.chapterId
        } else {
            null
        }

        val updatedReader = readerChapter?.let { reader ->
            if (reader.relativePath != relativePath) {
                reader
            } else {
                reader.copy(
                    readerPageIndex = pageIndex ?: reader.readerPageIndex,
                    readerPageCount = pageCount ?: reader.readerPageCount,
                    isRead = reader.isRead || markRead,
                    downloadedChapter = reader.downloadedChapter
                        ?.withReaderProgressApplied(relativePath, pageIndex, pageCount, markRead),
                )
            }
        }

        if (!applyToLibrary) return copy(readerChapter = updatedReader)
        return copy(
            library = library.map {
                it.withReaderProgressApplied(relativePath, pageIndex, pageCount, markRead, readChapterId)
            },
            selectedDownloadedSeries = selectedDownloadedSeries
                ?.withReaderProgressApplied(relativePath, pageIndex, pageCount, markRead, readChapterId),
            readerChapter = updatedReader,
        )
    }

    /**
     * La serie scaricata che contiene il capitolo. Il reader si apre anche senza passare dalla
     * schermata serie ("Riprendi", widget, cronologia, scheda): lì selectedDownloadedSeries è
     * null, o è un'altra serie, e quella giusta va cercata in libreria.
     */
    private fun MangaUiState.downloadedSeriesOf(relativePath: String): DownloadedSeries? =
        (listOfNotNull(selectedDownloadedSeries) + library)
            .firstOrNull { series -> series.chapters.any { it.relativePath == relativePath } }

    private fun MangaUiState.withReaderAdjacency(relativePath: String?): MangaUiState {
        val series = relativePath?.let { downloadedSeriesOf(it) }
        val chapter = series?.chapters?.firstOrNull { it.relativePath == relativePath }
            ?: return copy(readerPreviousChapter = null, readerNextChapter = null)
        return copy(
            readerPreviousChapter = series.neighbourOf(chapter, forward = false),
            readerNextChapter = series.neighbourOf(chapter, forward = true),
        )
    }

    /**
     * Il capitolo accanto a [current]: quello dell'elenco online se è noto, nella copia scaricata
     * se c'è. Un capitolo scaricato che la fonte non elenca più non viene saltato.
     */
    private fun DownloadedSeries.neighbourOf(current: DownloadedChapter, forward: Boolean): ReaderChapter? {
        val index = chapters.indexOf(current)
        val ahead = if (forward) chapters.drop(index + 1) else chapters.take(index).asReversed()
        val online = onlineSeries?.takeIf { (key, _) -> key == seriesKeyOf(current.relativePath) }?.second
        val entry = online?.let {
            if (forward) onlineChapterAfter(current, it.chapters) else onlineChapterBefore(current, it.chapters)
        } ?: return ahead.firstOrNull()?.toReaderChapter()

        val unlisted = ahead.firstOrNull { candidate ->
            val number = candidate.numberValue
            val from = current.numberValue
            number != null && from != null &&
                if (forward) number > from && number < entry.numberValue else number < from && number > entry.numberValue
        }
        val versions = online.chapters.filter { it.numberValue.compareTo(entry.numberValue) == 0 }
        val downloaded = unlisted
            ?: LibraryMatching.downloadedChaptersFor(this, listOf(entry)).firstOrNull()
            ?: LibraryMatching.downloadedChaptersFor(this, versions).firstOrNull()
        return downloaded?.toReaderChapter() ?: StreamingReaderChapter(
            sourceId = online.sourceId,
            mangaTitle = online.title,
            mangaUrl = online.mangaUrl,
            chapter = entry,
            chapters = online.chapters,
        ).toReaderChapter()
    }

    private fun MangaUiState.withStreamingReaderAdjacency(
        streamingChapter: StreamingReaderChapter,
    ): MangaUiState {
        val currentIndex = streamingChapter.chapters.indexOfFirst {
            it.url == streamingChapter.chapter.url
        }
        if (currentIndex < 0) {
            return copy(
                readerPreviousChapter = null,
                readerNextChapter = null,
            )
        }

        fun ChapterEntry.toStreamingReaderChapter(): ReaderChapter {
            val readChapterIds = selectedMangaReadChapterIds
                .takeIf { it.isNotEmpty() && isSelected(streamingChapter.mangaUrl) }
                ?: readChapterIdsOf(streamingChapter)
            return streamingChapter.copy(chapter = this)
                .toReaderChapter(isRead = DownloadStorage.stableChapterId(this) in readChapterIds)
        }

        return copy(
            readerPreviousChapter = streamingChapter.chapters
                .getOrNull(currentIndex - 1)
                ?.toStreamingReaderChapter(),
            readerNextChapter = streamingChapter.chapters
                .getOrNull(currentIndex + 1)
                ?.toStreamingReaderChapter(),
        )
    }

    /**
     * Applica pagine cache/remoto solo se il reader richiesto è ancora quello visibile. Senza
     * indici la posizione non si tocca: le pagine cambiano sotto a chi sta già leggendo.
     */
    private fun MangaUiState.withStreamingReaderPayload(
        expectedRelativePath: String,
        streamingChapter: StreamingReaderChapter,
        pages: List<ReaderPage>,
        restoredPageIndex: Int? = null,
        visiblePageIndex: Int? = null,
    ): MangaUiState {
        val currentChapter = readerChapter
            ?.takeIf { it.relativePath == expectedRelativePath }
            ?: return this
        return copy(
            readerChapter = currentChapter.copy(
                readerPageIndex = restoredPageIndex ?: currentChapter.readerPageIndex,
                readerPageCount = pages.size,
            ),
            readerPages = pages,
            readerInitialPageIndex = visiblePageIndex ?: restoredPageIndex ?: readerInitialPageIndex,
            isLoadingReader = false,
        ).withStreamingReaderAdjacency(streamingChapter)
    }


    fun refreshLibrary(forceRefresh: Boolean = false) {
        libraryJob?.cancel()
        updateState { copy(isLoadingLibrary = true) }
        libraryJob = scope.launch {
            try {
                val snapshot = scanLibrarySnapshot(forceRefresh)
                updateState { withLibrarySnapshot(snapshot).copy(isLoadingLibrary = false) }
                persistReadingMemory()
                onLibraryRefreshed()
            } catch (e: CancellationException) {
                throw e
            } catch (exc: Exception) {
                updateState {
                    copy(
                        isLoadingLibrary = false,
                        errorMessage = localErrorMessage(
                            resources = context.resources,
                            exc = exc,
                            fallback = context.resources.getString(R.string.reader_error_load_library),
                        ),
                    )
                }
            }
        }
    }


    private suspend fun scanLibrarySnapshot(forceRefresh: Boolean = false): List<DownloadedSeries> {
        return withContext(Dispatchers.IO) { libraryRepository.scanLibrary(forceRefresh) }
    }

    /**
     * Chiude il reader. Riporta anche su libreria e serie aperta l'avanzamento tenuto da parte
     * durante la lettura (vedi saveReaderPagePosition): il chiamante svuota poi
     * [pendingLibraryProgress], fuori da `updateState` perché la lambda può essere rieseguita.
     */
    private fun MangaUiState.clearedReaderState(): MangaUiState {
        val withProgress = pendingLibraryProgress.entries.fold(this) { current, (relativePath, progress) ->
            current.withReaderProgress(relativePath, pageIndex = progress.first, pageCount = progress.second)
        }
        return withProgress.copy(
            readerChapter = null,
            readerPreviousChapter = null,
            readerNextChapter = null,
            readerPages = emptyList(),
            readerInitialPageIndex = 0,
            isLoadingReader = false,
        )
    }

    private companion object {
        const val DOWNLOADED_KEY_PREFIX = "dl:"
        const val KEY_READING_MODE_SERIES_PREFIX = "reading_mode_series::"
        const val KEY_SPREAD_PAGE_MODE_SERIES_PREFIX = "spread_page_mode_series::"

        /** Pagine dalla fine entro cui si inizia ad anticipare il capitolo successivo. */
        const val STREAMING_PREFETCH_TRIGGER_PAGES = 3

        /** Quante pagine del capitolo successivo si scaldano in cache immagini. */
        const val STREAMING_PREFETCH_WARM_PAGES = 3

        /** Attesa prima di salvare in cache un capitolo appena aperto in streaming. */
        const val STREAMING_CACHE_START_DELAY_MS = 3_000L
        const val STREAMING_CACHE_MAX_WAIT_MS = 15_000L
        const val STREAMING_CACHE_POLL_MS = 500L

        /** La pagina aperta e le tre che il lettore scarica in anticipo. */
        const val STREAMING_CACHE_AWAITED_PAGES = 4
    }
}

/** Aggiornamento di memoria e diario di lettura per una pagina avanzata nel reader. */
private class ReaderMemoryUpdate(
    val relativePath: String,
    val record: ReadChapterMemory,
    val dayKey: String,
    val chaptersDelta: Int,
    val pagesDelta: Int,
    val persistNow: Boolean,
)

/** Pagine di un capitolo streaming risolte prima che l'utente lo apra. */
internal data class PrefetchedStreamingChapter(
    val sourceId: String,
    val chapterUrl: String,
    val pageUrls: List<String>,
)

/**
 * Le pagine anticipate valgono **solo** per il capitolo esatto per cui erano state chieste:
 * fonte e URL devono coincidere entrambi. Senza questo controllo, un capitolo omonimo di
 * un'altra serie (o della stessa serie su un'altra fonte) si aprirebbe con le pagine sbagliate.
 */
internal fun PrefetchedStreamingChapter?.pagesFor(sourceId: String, chapterUrl: String): List<String>? {
    val prefetched = this ?: return null
    return prefetched.pageUrls.takeIf {
        prefetched.sourceId == sourceId && prefetched.chapterUrl == chapterUrl
    }
}

/**
 * Il capitolo prima di [current] nell'elenco online: il gemello di [onlineChapterAfter], con le
 * stesse regole su versioni dello stesso numero e capitoli che la fonte non ha più. Pura.
 */
internal fun onlineChapterBefore(current: DownloadedChapter, chapters: List<ChapterEntry>): ChapterEntry? {
    val numberKey = DownloadStorage.chapterNumberKey(current.numberText, current.variantTag)
    val index = chapters.indexOfFirst { DownloadStorage.stableChapterId(it) == current.chapterId }
        .takeIf { it >= 0 }
        ?: chapters.indexOfFirst { DownloadStorage.chapterNumberKey(it.displayNumber(), it.variantTag) == numberKey }
    val before = if (index >= 0) {
        val number = chapters[index].numberValue
        chapters.take(index).dropLastWhile { it.numberValue.compareTo(number) == 0 }
    } else {
        val number = current.numberValue ?: return null
        chapters.filter { it.numberValue < number }.sortedBy { it.numberValue }
    }
    // Delle versioni dello stesso numero vale la prima, come andando avanti.
    val number = before.lastOrNull()?.numberValue ?: return null
    return before.takeLastWhile { it.numberValue.compareTo(number) == 0 }.first()
}

/**
 * Se il lettore è abbastanza vicino alla fine da valere la pena di anticipare il capitolo
 * successivo. [triggerPages] è la distanza dall'ultima pagina entro cui scatta.
 */
internal fun isNearChapterEnd(pageIndex: Int, pageCount: Int, triggerPages: Int): Boolean =
    pageCount - 1 - pageIndex <= triggerPages
