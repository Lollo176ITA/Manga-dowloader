package com.lorenzo.mangadownloader.app

import com.lorenzo.mangadownloader.data.library.DownloadedSeries
import com.lorenzo.mangadownloader.data.store.FavoriteUpdateEvent
import com.lorenzo.mangadownloader.domain.isRegisteredAdult
import com.lorenzo.mangadownloader.domain.reading.ReadChapterMemory

/*
 * Col filtro adulti attivo le serie del registro spariscono da preferiti, libreria, cronologia,
 * feed e widget. Si filtra solo ciò che arriva alle schermate: il ViewModel lavora sullo stato
 * completo e da lì riscrive i preferiti su disco, quindi filtrarlo li cancellerebbe. Pure.
 */

/** Il registro da applicare: vuoto (non nasconde nulla) se il filtro è spento. */
fun MangaUiState.activeAdultKeys(): Set<String> =
    if (settings.hidesAdultContent()) adultSeriesKeys else emptySet()

fun List<FavoriteManga>.withoutRegisteredAdult(keys: Set<String>): List<FavoriteManga> =
    if (keys.isEmpty()) this else filterNot { isRegisteredAdult(keys, it.title, it.sourceId, it.mangaUrl, it.seriesKey) }

@JvmName("libraryWithoutRegisteredAdult")
fun List<DownloadedSeries>.withoutRegisteredAdult(keys: Set<String>): List<DownloadedSeries> =
    if (keys.isEmpty()) this else filterNot { isRegisteredAdult(keys, it.title, it.sourceId, it.mangaUrl) }

fun Map<String, ReadChapterMemory>.withoutRegisteredAdult(keys: Set<String>): Map<String, ReadChapterMemory> =
    if (keys.isEmpty()) {
        this
    } else {
        // Un record per capitolo, ma la risposta è della serie: le chiavi (regex e normalizzazioni)
        // si calcolano una volta sola per serie.
        val adultBySeries = HashMap<Triple<String, String, String>, Boolean>()
        filterValues { record ->
            !adultBySeries.getOrPut(Triple(record.seriesTitle, record.sourceId, record.mangaUrl)) {
                isRegisteredAdult(
                    keys,
                    record.seriesTitle,
                    record.sourceId.ifBlank { null },
                    record.mangaUrl.ifBlank { null },
                )
            }
        }
    }

@JvmName("updatesWithoutRegisteredAdult")
fun List<FavoriteUpdateEvent>.withoutRegisteredAdult(keys: Set<String>): List<FavoriteUpdateEvent> =
    if (keys.isEmpty()) this else filterNot { isRegisteredAdult(keys, it.title, it.sourceId, it.mangaUrl, it.seriesKey) }
