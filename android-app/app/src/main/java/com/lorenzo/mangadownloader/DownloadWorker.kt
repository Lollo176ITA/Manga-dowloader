package com.lorenzo.mangadownloader

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Resources
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.lorenzo.mangadownloader.app.userFacingErrorMessage
import com.lorenzo.mangadownloader.data.model.ChapterEntry
import com.lorenzo.mangadownloader.data.model.DownloadResult
import com.lorenzo.mangadownloader.data.network.HttpStatusException
import com.lorenzo.mangadownloader.data.network.isWorthRetrying
import com.lorenzo.mangadownloader.data.sources.InsufficientStorageException
import com.lorenzo.mangadownloader.data.sources.MangaSourceCatalog
import com.lorenzo.mangadownloader.data.store.SettingsStore
import com.lorenzo.mangadownloader.domain.reading.localizedChapterLabel
import com.lorenzo.mangadownloader.domain.reading.readingUnitCountLabel
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

class DownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    private val sourceRegistry = sharedSourceRegistry(appContext)
    private val workTags = workerParams.tags
    private val resources: Resources
        get() = applicationContext.resources

    override suspend fun doWork(): Result {
        val firstUrl = inputData.getString(KEY_FIRST_URL)?.trim().orEmpty()
        val lastUrl = inputData.getString(KEY_LAST_URL)?.trim().orEmpty().ifBlank { null }
        val inputSourceId = inputData.getString(KEY_SOURCE_ID)?.trim().orEmpty().ifBlank { null }
        val taggedSeriesTitle = workTags.tagValue(TAG_SERIES_TITLE_PREFIX)
        val taggedMangaUrl = workTags.tagValue(TAG_MANGA_URL_PREFIX)
        val taggedSourceId = workTags.tagValue(TAG_SOURCE_ID_PREFIX)
        if (firstUrl.isEmpty()) {
            return Result.failure(workDataOf(PROGRESS_MESSAGE to resources.getString(R.string.download_error_missing_url)))
        }

        // Una serie alla volta, come quando la coda era unica: il carico sulle fonti e la
        // notifica restano quelli di prima. Chi aspetta resta RUNNING per WorkManager, quindi
        // si promuove comunque a foreground: senza, JobScheduler lo fermerebbe dopo dieci
        // minuti di attesa e lo rimetterebbe in coda con il backoff.
        if (!seriesSlot.tryAcquire()) {
            setProgress(
                workDataOf(
                    PROGRESS_WAITING to true,
                    PROGRESS_SOURCE_ID to (inputSourceId ?: taggedSourceId),
                    PROGRESS_SERIES_TITLE to taggedSeriesTitle,
                    PROGRESS_MANGA_URL to taggedMangaUrl,
                    PROGRESS_MESSAGE to resources.getString(R.string.download_queued),
                ),
            )
            safeSetForeground(lastForegroundMessage ?: resources.getString(R.string.download_queued_notification))
            seriesSlot.acquire()
        }
        return try {
            downloadSeries(firstUrl, lastUrl, inputSourceId, taggedSourceId, taggedSeriesTitle, taggedMangaUrl)
        } finally {
            seriesSlot.release()
        }
    }

    private suspend fun downloadSeries(
        firstUrl: String,
        lastUrl: String?,
        inputSourceId: String?,
        taggedSourceId: String?,
        taggedSeriesTitle: String?,
        taggedMangaUrl: String?,
    ): Result {
        return try {
            safeSetForeground(taggedSeriesTitle ?: resources.getString(R.string.download_preparing))
            val source = sourceRegistry.resolve(inputSourceId ?: taggedSourceId, firstUrl)
            val plan = source.buildDownloadPlan(firstUrl, lastUrl)
            source.prepareSeriesStorage(plan)
            updateStatus(
                sourceId = plan.sourceId,
                seriesTitle = plan.seriesTitle,
                mangaUrl = plan.mangaUrl,
                message = if (plan.startChapterLabel == plan.endChapterLabel) {
                    resources.getString(
                        R.string.download_found_single,
                        readingUnitCountLabel(plan.chapters, 1, resources),
                        localizedChapterLabel(plan.startChapterLabel, resources),
                    )
                } else {
                    resources.getString(
                        R.string.download_found_range,
                        readingUnitCountLabel(plan.chapters, plan.chapters.size, resources),
                        localizedChapterLabel(plan.startChapterLabel, resources),
                        localizedChapterLabel(plan.endChapterLabel, resources),
                    )
                },
                doneChapters = 0,
                totalChapters = plan.chapters.size,
            )

            val totalChapters = plan.chapters.size
            val completedChapters = AtomicInteger(0)
            val statusMutex = Mutex()
            val lastPageEmitMs = AtomicLong(0L)

            // Ultimo tentativo: un capitolo che continua a non scaricarsi non deve più tenere
            // fermi gli altri. Prima, con la rete caduta conviene fermarsi subito e ritentare
            // la serie invece di aspettare il timeout su ogni capitolo.
            val isLastAttempt = runAttemptCount >= MAX_DOWNLOAD_ATTEMPTS - 1
            val failures = downloadChaptersCollectingFailures(
                chapters = plan.chapters,
                concurrency = CHAPTER_CONCURRENCY,
                abortOn = { !isLastAttempt && it is IOException && !it.hasHttpStatus() },
            ) { chapter ->
                ensureActiveDownload()
                val chapterLabel = localizedChapterLabel(chapter.displayLabel(), resources)
                emitStatus(
                    mutex = statusMutex,
                    sourceId = plan.sourceId,
                    seriesTitle = plan.seriesTitle,
                    mangaUrl = plan.mangaUrl,
                    message = resources.getString(R.string.download_chapter_downloading, chapterLabel),
                    doneChapters = completedChapters.get(),
                    totalChapters = totalChapters,
                )

                val result = source.downloadChapterAsCbz(
                    chapter = chapter,
                    outputDir = plan.outputDir,
                    pageConcurrency = PAGE_CONCURRENCY,
                    onProcessingProgress = processing@ { processed, pageTotal ->
                        val isBoundary = processed == 0 ||
                            processed >= pageTotal ||
                            processed % PAGE_PROGRESS_STRIDE == 0
                        if (!isBoundary) return@processing
                        emitStatus(
                            mutex = statusMutex,
                            sourceId = plan.sourceId,
                            seriesTitle = plan.seriesTitle,
                            mangaUrl = plan.mangaUrl,
                            message = resources.getString(
                                R.string.download_chapter_images,
                                chapterLabel,
                                processed,
                                pageTotal,
                            ),
                            doneChapters = completedChapters.get(),
                            totalChapters = totalChapters,
                        )
                    },
                ) download@ { pageDone, pageTotal ->
                    // Skip per-page emits except the final one or boundaries:
                    // a chapter of 50 pages would otherwise produce 50 setProgress
                    // round-trips, each waking the UI observer.
                    val isFinalPage = pageDone >= pageTotal
                    val isBatchBoundary = pageDone % PAGE_PROGRESS_STRIDE == 0
                    val now = System.currentTimeMillis()
                    val previousEmitMs = lastPageEmitMs.get()
                    val timedOut = now - previousEmitMs >= PAGE_PROGRESS_MIN_INTERVAL_MS
                    if (
                        !isFinalPage &&
                        !isBatchBoundary &&
                        !timedOut
                    ) {
                        return@download
                    }
                    lastPageEmitMs.set(now)
                    emitStatus(
                        mutex = statusMutex,
                        sourceId = plan.sourceId,
                        seriesTitle = plan.seriesTitle,
                        mangaUrl = plan.mangaUrl,
                        message = resources.getString(
                            R.string.download_chapter_page,
                            chapterLabel,
                            pageDone,
                            pageTotal,
                        ),
                        doneChapters = completedChapters.get(),
                        totalChapters = totalChapters,
                    )
                }

                val done = completedChapters.incrementAndGet()
                val message = when (result) {
                    DownloadResult.DOWNLOADED ->
                        resources.getString(R.string.download_chapter_done, chapterLabel)
                    DownloadResult.SKIPPED_EXISTING ->
                        resources.getString(R.string.download_chapter_skipped, chapterLabel)
                }
                emitStatus(
                    mutex = statusMutex,
                    sourceId = plan.sourceId,
                    seriesTitle = plan.seriesTitle,
                    mangaUrl = plan.mangaUrl,
                    message = message,
                    doneChapters = done,
                    totalChapters = totalChapters,
                )
            }

            if (failures.isNotEmpty()) {
                // Un 5xx o un 429 passano da soli: si ritenta la serie, i capitoli già salvati
                // vengono saltati. Un 404 o una pagina che non si legge più no.
                val worthRetrying = failures.any { it.error is IOException && isWorthRetrying(it.error) }
                if (worthRetrying && !isLastAttempt) {
                    return Result.retry()
                }
                return failedResult(
                    chapterFailuresMessage(
                        failures,
                        plan.chapters,
                        resources,
                        MangaSourceCatalog.displayName(plan.sourceId),
                    ),
                    firstUrl,
                    lastUrl,
                    plan.sourceId,
                    plan.seriesTitle,
                    plan.mangaUrl,
                )
            }

            val downloadedLabel = readingUnitCountLabel(plan.chapters, totalChapters, resources)
            updateStatus(
                sourceId = plan.sourceId,
                seriesTitle = plan.seriesTitle,
                mangaUrl = plan.mangaUrl,
                message = resources.getString(R.string.download_complete, downloadedLabel),
                doneChapters = totalChapters,
                totalChapters = totalChapters,
            )
            // Notifica finale NON-ongoing (id separato): la notifica di progresso è ongoing e
            // viene rimossa dal sistema appena il worker termina, quindi chi ha lo schermo
            // spento non vedrebbe mai un segnale di fine. Tocco = apre l'app sulla Libreria.
            postResultNotification(
                key = notificationKey(plan.sourceId, plan.mangaUrl, plan.seriesTitle),
                title = plan.seriesTitle,
                text = resources.getString(R.string.download_complete_tap, downloadedLabel),
            )
            Result.success(
                workDataOf(
                    PROGRESS_MESSAGE to resources.getString(R.string.download_done),
                    PROGRESS_DONE_CHAPTERS to totalChapters,
                    PROGRESS_TOTAL_CHAPTERS to totalChapters,
                    PROGRESS_SOURCE_ID to plan.sourceId,
                    PROGRESS_SERIES_TITLE to plan.seriesTitle,
                    PROGRESS_MANGA_URL to plan.mangaUrl,
                ),
            )
        } catch (ioe: IOException) {
            // Ritenta solo questa serie: con una catena per serie le altre non aspettano. Con
            // un limite: una fonte morta terrebbe ferma per sempre la catena di questa serie.
            // Un 404 o un 403 non si ritentano affatto: non passeranno al giro dopo.
            if (isWorthRetrying(ioe) && runAttemptCount < MAX_DOWNLOAD_ATTEMPTS - 1) {
                Result.retry()
            } else {
                failedResult(errorReason(ioe, inputSourceId ?: taggedSourceId), firstUrl, lastUrl, inputSourceId ?: taggedSourceId, taggedSeriesTitle, taggedMangaUrl)
            }
        } catch (cancelled: DownloadStoppedException) {
            Result.success(
                workDataOf(
                    PROGRESS_MESSAGE to resources.getString(R.string.download_stopped),
                    PROGRESS_SOURCE_ID to (inputSourceId ?: taggedSourceId),
                    PROGRESS_SERIES_TITLE to taggedSeriesTitle,
                    PROGRESS_MANGA_URL to taggedMangaUrl,
                ),
            )
        } catch (cancelled: CancellationException) {
            // Stop mentre si aspetta la rete: non è un errore, niente notifica "non riuscito".
            throw cancelled
        } catch (exc: Exception) {
            failedResult(errorReason(exc, inputSourceId ?: taggedSourceId), firstUrl, lastUrl, inputSourceId ?: taggedSourceId, taggedSeriesTitle, taggedMangaUrl)
        }
    }

    /**
     * Notifica "non riuscito" e risultato di failure. first/last URL nell'output così la UI
     * può proporre "Riprova" ri-accodando lo stesso intervallo.
     */
    private fun failedResult(
        reason: String,
        firstUrl: String,
        lastUrl: String?,
        sourceId: String?,
        seriesTitle: String?,
        mangaUrl: String?,
    ): Result {
        postResultNotification(
            key = notificationKey(sourceId, mangaUrl, seriesTitle),
            title = seriesTitle,
            text = resources.getString(R.string.download_failed_reason, reason),
        )
        return Result.failure(
            workDataOf(
                PROGRESS_MESSAGE to reason,
                PROGRESS_SOURCE_ID to sourceId,
                PROGRESS_SERIES_TITLE to seriesTitle,
                PROGRESS_MANGA_URL to mangaUrl,
                PROGRESS_FIRST_URL to firstUrl,
                PROGRESS_LAST_URL to lastUrl,
            ),
        )
    }

    private fun errorReason(exc: Exception, sourceId: String?): String =
        downloadErrorMessage(resources, exc, sourceId?.let(MangaSourceCatalog::displayName))

    private suspend fun emitStatus(
        mutex: Mutex,
        sourceId: String,
        seriesTitle: String,
        mangaUrl: String,
        message: String,
        doneChapters: Int,
        totalChapters: Int,
    ) {
        mutex.withLock {
            updateStatus(sourceId, seriesTitle, mangaUrl, message, doneChapters, totalChapters)
        }
    }

    private fun ensureActiveDownload() {
        if (isStopped) {
            throw DownloadStoppedException()
        }
    }

    private suspend fun updateStatus(
        sourceId: String?,
        seriesTitle: String?,
        mangaUrl: String?,
        message: String,
        doneChapters: Int,
        totalChapters: Int,
    ) {
        setProgress(
            workDataOf(
                PROGRESS_SOURCE_ID to sourceId,
                PROGRESS_SERIES_TITLE to seriesTitle,
                PROGRESS_MANGA_URL to mangaUrl,
                PROGRESS_MESSAGE to message,
                PROGRESS_DONE_CHAPTERS to doneChapters,
                PROGRESS_TOTAL_CHAPTERS to totalChapters,
            ),
        )
        safeSetForeground(message)
    }

    private suspend fun safeSetForeground(message: String) {
        if (!canShowForegroundNotification()) {
            return
        }
        lastForegroundMessage = message

        try {
            setForeground(makeForegroundInfo(message))
        } catch (_: Exception) {
            // Some devices still reject the foreground promotion even after the permission check.
            // Let the worker continue in background instead of killing the app process.
        }
    }

    private fun canShowForegroundNotification(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true
        }
        return ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun makeForegroundInfo(message: String): ForegroundInfo {
        ensureNotificationChannel()
        val notification = NotificationCompat.Builder(applicationContext, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_manga)
            .setContentTitle("Manga Downloader")
            .setContentText(message)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            // Tocco sulla notifica = apre l'app (prima era un passo morto).
            .setContentIntent(appContentIntent(NOTIFICATION_ID))
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    /** Notifica finale (non-ongoing) di esito download, su un id stabile per-serie. */
    private fun postResultNotification(key: Int, title: String?, text: String) {
        if (!canShowForegroundNotification()) {
            return
        }
        ensureNotificationChannel()
        val notificationId = COMPLETION_ID_BASE + (key and 0xFFFF)
        val notification = NotificationCompat.Builder(applicationContext, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_manga)
            .setContentTitle(title?.takeIf(String::isNotBlank) ?: "Manga Downloader")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setOngoing(false)
            .setContentIntent(appContentIntent(notificationId))
            .build()
        try {
            NotificationManagerCompat.from(applicationContext).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permesso revocato tra il check e la notify: ignora.
        }
    }

    /** PendingIntent che apre l'app sulla tab Libreria (dove vivono progresso e coda). */
    private fun appContentIntent(requestCode: Int): PendingIntent? {
        val launchIntent = applicationContext.packageManager
            .getLaunchIntentForPackage(applicationContext.packageName)
            ?: return null
        launchIntent.putExtra(EXTRA_OPEN_TAB, OPEN_TAB_LIBRARY)
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            applicationContext,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun notificationKey(sourceId: String?, mangaUrl: String?, title: String?): Int {
        val raw = mangaUrl?.takeIf(String::isNotBlank)
            ?: title?.takeIf(String::isNotBlank)
            ?: sourceId.orEmpty()
        return raw.hashCode()
    }

    private fun ensureNotificationChannel() {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Ricreato ogni volta: su un canale esistente aggiorna solo il nome (cambio lingua).
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            resources.getString(R.string.download_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        )
        manager.createNotificationChannel(channel)
    }

    companion object {
        /**
         * Tag che WorkManager mette da solo su ogni richiesta: il nome completo della classe.
         * Raggruppa tutti i download, compresi quelli accodati dalle versioni che usavano
         * un'unica catena `manga-download-work` (ancora in coda su chi aggiorna l'app).
         */
        val ALL_DOWNLOADS_TAG: String = DownloadWorker::class.java.name
        private const val SERIES_WORK_PREFIX = "manga-download:"
        /** `true` mentre il worker aspetta che finisca il download di un'altra serie. */
        const val PROGRESS_WAITING = "progress_waiting"
        const val PROGRESS_MESSAGE = "progress_message"
        const val PROGRESS_DONE_CHAPTERS = "progress_done_chapters"
        const val PROGRESS_TOTAL_CHAPTERS = "progress_total_chapters"
        const val PROGRESS_SOURCE_ID = "progress_source_id"
        const val PROGRESS_SERIES_TITLE = "progress_series_title"
        const val PROGRESS_MANGA_URL = "progress_manga_url"
        const val PROGRESS_FIRST_URL = "progress_first_url"
        const val PROGRESS_LAST_URL = "progress_last_url"
        const val EXTRA_OPEN_TAB = "open_tab"
        const val OPEN_TAB_LIBRARY = "library"
        const val TAG_SOURCE_ID_PREFIX = "source_id:"
        const val TAG_SERIES_TITLE_PREFIX = "series_title:"
        const val TAG_MANGA_URL_PREFIX = "manga_url:"
        const val TAG_COVER_URL_PREFIX = "cover_url:"

        private const val KEY_FIRST_URL = "first_url"
        private const val KEY_LAST_URL = "last_url"
        private const val KEY_SOURCE_ID = "source_id"
        private const val NOTIFICATION_CHANNEL_ID = "manga_downloads"
        private const val NOTIFICATION_ID = 1001
        // Le notifiche finali (per-serie) vivono in un range separato dall'id ongoing (1001).
        private const val COMPLETION_ID_BASE = 2000
        /** Tentativi per errore di rete (backoff 30s che raddoppia: circa 15 minuti in tutto). */
        private const val MAX_DOWNLOAD_ATTEMPTS = 5
        private const val CHAPTER_CONCURRENCY = 2
        private const val PAGE_CONCURRENCY = 4
        private const val PAGE_PROGRESS_STRIDE = 5
        private const val PAGE_PROGRESS_MIN_INTERVAL_MS = 1_500L

        /** Serie scaricate insieme (FIFO: kotlinx `Semaphore` serve le attese in ordine). */
        private val seriesSlot = Semaphore(1)

        /**
         * Ultimo testo mostrato nella notifica di download: chi aspetta il suo turno si
         * promuove a foreground con lo stesso id, e con un testo suo coprirebbe quello
         * della serie che sta scaricando.
         */
        @Volatile
        private var lastForegroundMessage: String? = null

        /**
         * Nome della catena WorkManager di una serie. Stessa chiave con cui la Libreria
         * raggruppa i download ([MangaSourceCatalog.identityKeyOrNull]); senza serie
         * riconoscibile ogni richiesta sta per conto suo.
         */
        fun seriesWorkName(
            sourceId: String?,
            mangaUrl: String?,
            seriesTitle: String?,
            firstUrl: String,
        ): String {
            val key = MangaSourceCatalog.identityKeyOrNull(
                sourceId?.trim()?.takeIf(String::isNotBlank),
                mangaUrl?.trim()?.takeIf(String::isNotBlank),
                seriesTitle?.trim()?.takeIf(String::isNotBlank),
            ) ?: "url:${firstUrl.trim()}"
            return SERIES_WORK_PREFIX + key
        }

        /** Tutti i download, di ogni serie e di ogni stato. */
        fun observeAll(workManager: WorkManager): Flow<List<WorkInfo>> =
            workManager.getWorkInfosByTagFlow(ALL_DOWNLOADS_TAG)

        /** Ferma ogni download, compresi quelli rimasti nella vecchia coda unica. */
        fun stopAll(context: Context) {
            WorkManager.getInstance(context).cancelAllWorkByTag(ALL_DOWNLOADS_TAG)
        }

        /**
         * Ferma solo le richieste indicate (quelle di una serie, vedi `SeriesDownloadStatus`).
         * Per id e non per nome di catena: così vale anche per i download accodati prima
         * delle catene per serie.
         */
        fun stopWork(context: Context, workIds: Collection<UUID>) {
            val workManager = WorkManager.getInstance(context)
            workIds.forEach(workManager::cancelWorkById)
        }

        /**
         * Letta qui e non passata dai chiamanti: i download partono da sei punti diversi
         * (scheda, reader, auto-download, tutorial, riprova) e così nessuno la dimentica.
         * Vale per le richieste nuove: quelle già in coda tengono il vincolo con cui sono nate.
         */
        private fun requiredNetworkType(context: Context): NetworkType {
            val prefs = context.getSharedPreferences(SettingsStore.PREFS_NAME, Context.MODE_PRIVATE)
            return if (SettingsStore(prefs).read().downloadOnlyOnWifi) {
                NetworkType.UNMETERED
            } else {
                NetworkType.CONNECTED
            }
        }

        fun enqueue(
            context: Context,
            firstUrl: String,
            lastUrl: String? = null,
            sourceId: String? = null,
            seriesTitle: String? = null,
            mangaUrl: String? = null,
            coverUrl: String? = null,
        ) {
            val input = Data.Builder()
                .putString(KEY_FIRST_URL, firstUrl.trim())
                .putString(KEY_LAST_URL, lastUrl?.trim())
                .putString(KEY_SOURCE_ID, sourceId?.trim())
                .build()

            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(input)
                .apply {
                    sourceId?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { addTag("$TAG_SOURCE_ID_PREFIX$it") }
                    seriesTitle?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { addTag("$TAG_SERIES_TITLE_PREFIX$it") }
                    mangaUrl?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { addTag("$TAG_MANGA_URL_PREFIX$it") }
                    coverUrl?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { addTag("$TAG_COVER_URL_PREFIX$it") }
                }
                .setConstraints(
                    androidx.work.Constraints.Builder()
                        .setRequiredNetworkType(requiredNetworkType(context))
                        .build(),
                )
                .setBackoffCriteria(
                    androidx.work.BackoffPolicy.EXPONENTIAL,
                    30,
                    java.util.concurrent.TimeUnit.SECONDS,
                )
                .build()

            // Una catena per serie: due intervalli della stessa serie si scaricano uno dopo
            // l'altro (stessa cartella), ma il fallimento o il retry di una serie non tocca
            // le altre. Con l'unica catena di prima, una serie fallita faceva fallire tutte
            // quelle accodate dopo.
            WorkManager.getInstance(context).enqueueUniqueWork(
                seriesWorkName(sourceId, mangaUrl, seriesTitle, firstUrl),
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request,
            )
        }
    }
}

private class DownloadStoppedException : RuntimeException()

internal class ChapterFailure(val chapter: ChapterEntry, val error: Exception)

/**
 * Scarica [chapters] (al più [concurrency] insieme) e restituisce quelli non riusciti, invece
 * di fermarsi al primo: un capitolo rimosso dal sito (404) non deve impedire di scaricare i
 * successivi. Fermano tutto solo lo stop dell'utente, il disco pieno e gli errori per cui
 * [abortOn] dice di non proseguire.
 */
internal suspend fun downloadChaptersCollectingFailures(
    chapters: List<ChapterEntry>,
    concurrency: Int,
    abortOn: (Exception) -> Boolean = { false },
    downloadChapter: suspend (ChapterEntry) -> Unit,
): List<ChapterFailure> = coroutineScope {
    val semaphore = Semaphore(concurrency)
    chapters.map { chapter ->
        async(Dispatchers.IO) {
            semaphore.withPermit {
                try {
                    downloadChapter(chapter)
                    null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (stopped: DownloadStoppedException) {
                    throw stopped
                } catch (storage: InsufficientStorageException) {
                    throw storage
                } catch (error: Exception) {
                    if (abortOn(error)) throw error
                    ChapterFailure(chapter, error)
                }
            }
        }
    }.awaitAll().filterNotNull()
}

/**
 * Testo per notifica e snackbar. Se non si è scaricato niente la causa è quasi sempre una
 * sola (fonte giù, accesso negato): vale più l'errore originale di un conteggio.
 */
internal fun chapterFailuresMessage(
    failures: List<ChapterFailure>,
    chapters: List<ChapterEntry>,
    resources: Resources,
    sourceName: String? = null,
): String {
    if (failures.size >= chapters.size) {
        return downloadErrorMessage(resources, failures.first().error, sourceName)
    }
    val named = failures.take(MAX_NAMED_FAILURES).joinToString(", ") { it.chapter.displayNumber() }
    val more = if (failures.size > MAX_NAMED_FAILURES) "…" else ""
    return resources.getQuantityString(
        R.plurals.download_partial_failure,
        failures.size,
        readingUnitCountLabel(chapters, failures.size, resources),
        chapters.size,
        "$named$more",
    )
}

/** Il disco pieno non è un errore del sito: ha il suo testo. */
private fun downloadErrorMessage(resources: Resources, exc: Exception, sourceName: String?): String =
    if (exc is InsufficientStorageException) {
        resources.getString(R.string.download_error_storage_full)
    } else {
        userFacingErrorMessage(resources, exc, resources.getString(R.string.error_unknown), sourceName)
    }

private const val MAX_NAMED_FAILURES = 3

private fun Throwable.hasHttpStatus(): Boolean =
    generateSequence(this) { it.cause }.any { it is HttpStatusException }

private fun Set<String>.tagValue(prefix: String): String? {
    return firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)
}
