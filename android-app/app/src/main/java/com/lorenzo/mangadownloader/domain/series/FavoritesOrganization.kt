package com.lorenzo.mangadownloader.domain.series

import androidx.annotation.StringRes
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.FavoriteManga
import com.lorenzo.mangadownloader.data.library.DownloadStorage
import com.lorenzo.mangadownloader.data.library.DownloadedSeries
import com.lorenzo.mangadownloader.data.model.ChapterEntry
import com.lorenzo.mangadownloader.data.model.MangaPublicationStatus
import com.lorenzo.mangadownloader.data.model.canonicalKey
import com.lorenzo.mangadownloader.data.model.identityKey
import com.lorenzo.mangadownloader.data.sources.MangaSourceCatalog
import com.lorenzo.mangadownloader.data.store.FavoriteSeenState
import com.lorenzo.mangadownloader.domain.reading.ReadChapterMemory
import com.lorenzo.mangadownloader.ui.library.hasReaderProgress
import com.lorenzo.mangadownloader.ui.library.isFullyRead
import com.lorenzo.mangadownloader.ui.library.readChapterCount
import java.math.BigDecimal

/**
 * Logica **pura** (niente Android/rete) per organizzare i preferiti: ordinamento e filtro
 * per stato di lettura. Speculare alla parte pura di [FavoriteUpdatesStore]. Le funzioni sono
 * top-level così sono testabili su JVM e riusabili sia dalla UI sia dal ViewModel.
 */
enum class FavoriteSort(@param:StringRes val labelRes: Int) {
    DATE_ADDED(R.string.enum_favorite_sort_date_added),
    TITLE_ASC(R.string.enum_favorite_sort_title_asc),
    PUBLICATION_STATUS(R.string.enum_favorite_sort_publication_status),
    LAST_UPDATE(R.string.enum_favorite_sort_last_update),
}

/**
 * Stato di lettura di un preferito: gli stati di AniList (senza "In rilettura"), nell'ordine
 * delle chip dei Preferiti. In automatico ([favoriteReadingInfoByKey]) escono solo
 * [IN_PROGRESS], [TO_READ] e [COMPLETED]; [PAUSED] e [DROPPED] li sceglie l'utente
 * ([FavoriteReadingOverrides]). [shortLabelRes] è la variante compatta delle chip.
 */
enum class FavoriteReadingState(@param:StringRes val labelRes: Int, @param:StringRes val shortLabelRes: Int) {
    IN_PROGRESS(R.string.enum_favorite_state_in_progress, R.string.enum_favorite_state_in_progress_short),
    TO_READ(R.string.enum_favorite_state_to_read, R.string.enum_favorite_state_to_read_short),
    PAUSED(R.string.enum_favorite_state_paused, R.string.enum_favorite_state_paused_short),
    COMPLETED(R.string.enum_favorite_state_completed, R.string.enum_favorite_state_completed_short),
    DROPPED(R.string.enum_favorite_state_dropped, R.string.enum_favorite_state_dropped_short),
}

/** Stato automatico di un preferito e la sua ultima lettura nota (0 = mai letto). */
data class FavoriteReadingInfo(
    val state: FavoriteReadingState,
    val lastReadAtMillis: Long,
)

/** Letto per id stabile o per numero: il secondo vale anche se è stato letto da un'altra fonte. */
fun ChapterEntry.isRead(readChapterIds: Set<String>): Boolean =
    DownloadStorage.stableChapterId(this) in readChapterIds ||
        DownloadStorage.chapterNumberKey(displayNumber(), variantTag) in readChapterIds

/**
 * Il capitolo da cui riprendere: quello dopo il **più avanzato** letto, così un capitolo
 * saltato non riporta indietro. Il primo se non si è letto niente, `null` se si è in pari. Pura.
 */
fun nextChapterToRead(chapters: List<ChapterEntry>, readChapterIds: Set<String>): ChapterEntry? {
    val sorted = chapters.sortedBy { it.numberValue }
    val furthest = sorted.lastOrNull { it.isRead(readChapterIds) } ?: return sorted.firstOrNull()
    return sorted.firstOrNull { it.numberValue > furthest.numberValue }
}

/** Stato di lettura per una serie scaricata (o null = non in libreria → "Da leggere"). Pura. */
fun favoriteReadingState(series: DownloadedSeries?): FavoriteReadingState {
    if (series == null) return FavoriteReadingState.TO_READ
    if (series.isFullyRead()) return FavoriteReadingState.COMPLETED
    val started = series.readChapterCount() > 0 || series.chapters.any { it.hasReaderProgress() }
    return if (started) FavoriteReadingState.IN_PROGRESS else FavoriteReadingState.TO_READ
}

/**
 * Mappa `seriesKey -> stato automatico` per i preferiti, da libreria scaricata **e** memoria
 * di lettura: così contano anche i capitoli letti in streaming e quelli scaricati e poi
 * cancellati. "Completato" resta solo per una serie in libreria letta tutta: dalla memoria
 * non si sa quanti capitoli ha la serie.
 *
 * L'abbinamento prova prima la fonte corrente del preferito e poi il titolo normalizzato:
 * senza il ripiego sul titolo, un preferito passato a un altro mirror perderebbe lo stato di
 * lettura di capitoli letti dalla fonte precedente. Pura.
 */
fun favoriteReadingInfoByKey(
    favorites: List<FavoriteManga>,
    library: List<DownloadedSeries>,
    memory: Map<String, ReadChapterMemory>,
): Map<String, FavoriteReadingInfo> {
    val seriesByBinding = library
        .mapNotNull { series ->
            series.mangaUrl?.let { url -> MangaSourceCatalog.identityKey(series.sourceId, url) to series }
        }
        .toMap()
    val seriesByTitle = library
        .mapNotNull { series -> SeriesIdentity.keyForTitle(series.title)?.let { it to series } }
        .toMap()
    // Solo i record con un progresso vero: "segna come non letto" lascia un record vuoto.
    // Niente seed dalla libreria: si ricalcola a ogni pagina letta, e i capitoli scaricati
    // contano già dalla serie abbinata qui sotto.
    val started = memory.values.filter { it.isRead || it.pagesRead > 0 }
    // Si ricalcola a ogni pagina letta e i record sono uno per capitolo: le chiavi (regex e
    // normalizzazioni) si calcolano una volta per serie, non una per capitolo.
    val lastReadByBinding = mutableMapOf<String, Long>()
    val lastReadByTitle = mutableMapOf<String, Long>()
    val titleKeys = HashMap<String, String?>()
    val bindingKeys = HashMap<Pair<String, String>, String>()
    started.forEach { record ->
        if (record.mangaUrl.isNotBlank()) {
            val key = bindingKeys.getOrPut(record.sourceId to record.mangaUrl) {
                MangaSourceCatalog.identityKey(record.sourceId, record.mangaUrl)
            }
            lastReadByBinding[key] = maxOf(lastReadByBinding[key] ?: 0L, record.lastReadAtMillis)
        }
        titleKeys.getOrPut(record.seriesTitle) { SeriesIdentity.keyForTitle(record.seriesTitle) }?.let { key ->
            lastReadByTitle[key] = maxOf(lastReadByTitle[key] ?: 0L, record.lastReadAtMillis)
        }
    }
    return favorites.associate { favorite ->
        val titleKey = SeriesIdentity.keyForTitle(favorite.title)
        val downloaded = seriesByBinding[favorite.identityKey()] ?: titleKey?.let { seriesByTitle[it] }
        val fromBinding = lastReadByBinding[favorite.identityKey()]
        val fromTitle = titleKey?.let { lastReadByTitle[it] }
        val libraryState = favoriteReadingState(downloaded)
        val state = when {
            libraryState != FavoriteReadingState.TO_READ -> libraryState
            fromBinding != null || fromTitle != null -> FavoriteReadingState.IN_PROGRESS
            else -> FavoriteReadingState.TO_READ
        }
        val fromLibrary = downloaded?.chapters?.maxOfOrNull { it.lastReadAtMillis ?: 0L } ?: 0L
        val lastRead = maxOf(fromBinding ?: 0L, fromTitle ?: 0L, fromLibrary)
        favorite.canonicalKey() to FavoriteReadingInfo(state, lastRead)
    }
}

private fun favoriteKey(favorite: FavoriteManga): String = favorite.canonicalKey()

private fun MangaPublicationStatus.sortRank(): Int = when (this) {
    MangaPublicationStatus.ONGOING -> 0
    MangaPublicationStatus.UNKNOWN -> 1
    MangaPublicationStatus.COMPLETED -> 2
    MangaPublicationStatus.DROPPED -> 3
}

/** Ordina i preferiti secondo [sort]. Tie-break per titolo così l'ordine è deterministico. */
fun sortFavorites(
    favorites: List<FavoriteManga>,
    sort: FavoriteSort,
    statusByKey: Map<String, MangaPublicationStatus>,
    seenByKey: Map<String, FavoriteSeenState>,
): List<FavoriteManga> = when (sort) {
    FavoriteSort.DATE_ADDED ->
        // addedAt desc; i legacy (0) finiscono in fondo mantenendo l'ordine d'inserimento (sort stabile).
        favorites.sortedByDescending { it.addedAt }
    FavoriteSort.TITLE_ASC ->
        favorites.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    FavoriteSort.PUBLICATION_STATUS ->
        favorites.sortedWith(
            compareBy<FavoriteManga> {
                (statusByKey[favoriteKey(it)] ?: MangaPublicationStatus.UNKNOWN).sortRank()
            }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
        )
    FavoriteSort.LAST_UPDATE ->
        favorites.sortedWith(
            compareByDescending<FavoriteManga> {
                seenByKey[favoriteKey(it)]?.latestChapterNumber?.toBigDecimalOrNull()
                    ?: BigDecimal(Long.MIN_VALUE)
            }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
        )
}

/**
 * Filtra i preferiti per testo e stato di lettura. [readingState] null = tutti gli stati;
 * un preferito assente da [readingStateByKey] conta come [FavoriteReadingState.TO_READ]
 * (stessa convenzione di [favoriteReadingState]).
 */
fun filterFavorites(
    favorites: List<FavoriteManga>,
    query: String,
    readingState: FavoriteReadingState? = null,
    readingStateByKey: Map<String, FavoriteReadingState> = emptyMap(),
): List<FavoriteManga> {
    val trimmed = query.trim()
    return favorites.filter { favorite ->
        val matchesText = trimmed.isBlank() || favorite.title.contains(trimmed, ignoreCase = true)
        val matchesReading = readingState == null ||
            (readingStateByKey[favoriteKey(favorite)] ?: FavoriteReadingState.TO_READ) == readingState
        matchesText && matchesReading
    }
}
