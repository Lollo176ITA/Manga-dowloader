package com.lorenzo.mangadownloader.domain.series

import com.lorenzo.mangadownloader.app.FavoriteManga
import com.lorenzo.mangadownloader.data.library.DownloadStorage
import com.lorenzo.mangadownloader.data.library.DownloadedChapter
import com.lorenzo.mangadownloader.data.library.DownloadedSeries
import com.lorenzo.mangadownloader.data.model.ChapterEntry
import com.lorenzo.mangadownloader.data.model.MangaPublicationStatus
import com.lorenzo.mangadownloader.data.model.canonicalKey
import com.lorenzo.mangadownloader.data.store.FavoriteSeenState
import com.lorenzo.mangadownloader.domain.reading.ReadChapterMemory
import java.io.File
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Logica pura di ordinamento/filtro dei preferiti. JVM, niente Android. */
class FavoritesOrganizationTest {

    private fun fav(title: String, n: Int, addedAt: Long = 0L) =
        FavoriteManga("mangapill", title, "https://mangapill.com/manga/$n", null, addedAt)

    // Le mappe di supporto dei preferiti sono indicizzate per SERIE, non per fonte.
    private fun key(f: FavoriteManga) = f.canonicalKey()

    @Test
    fun sortByDateAdded_descWithLegacyZerosLast() {
        val r = fav("R", 1, addedAt = 0L)
        val s = fav("S", 2, addedAt = 0L)
        val p = fav("P", 3, addedAt = 300L)
        val q = fav("Q", 4, addedAt = 100L)
        val sorted = sortFavorites(listOf(r, s, p, q), FavoriteSort.DATE_ADDED, emptyMap(), emptyMap())
        assertEquals(listOf("P", "Q", "R", "S"), sorted.map { it.title })
    }

    @Test
    fun sortByTitle_caseInsensitive() {
        val sorted = sortFavorites(
            listOf(fav("banana", 1), fav("Apple", 2), fav("cherry", 3)),
            FavoriteSort.TITLE_ASC,
            emptyMap(),
            emptyMap(),
        )
        assertEquals(listOf("Apple", "banana", "cherry"), sorted.map { it.title })
    }

    @Test
    fun sortByPublicationStatus_ongoingUnknownCompletedDropped() {
        val a = fav("A", 1)
        val b = fav("B", 2)
        val c = fav("C", 3)
        val d = fav("D", 4)
        val statusByKey = mapOf(
            key(a) to MangaPublicationStatus.ONGOING,
            key(b) to MangaPublicationStatus.COMPLETED,
            key(d) to MangaPublicationStatus.DROPPED,
            // c: assente → UNKNOWN
        )
        val sorted = sortFavorites(listOf(b, d, c, a), FavoriteSort.PUBLICATION_STATUS, statusByKey, emptyMap())
        assertEquals(listOf("A", "C", "B", "D"), sorted.map { it.title })
    }

    @Test
    fun sortByLastUpdate_higherChapterFirstMissingLast() {
        val x = fav("X", 1)
        val y = fav("Y", 2)
        val z = fav("Z", 3)
        val seen = mapOf(
            key(x) to FavoriteSeenState("5"),
            key(y) to FavoriteSeenState("12"),
            // z: nessuno → in fondo
        )
        val sorted = sortFavorites(listOf(x, y, z), FavoriteSort.LAST_UPDATE, emptyMap(), seen)
        assertEquals(listOf("Y", "X", "Z"), sorted.map { it.title })
    }

    @Test
    fun filterByText_isCaseInsensitive() {
        val list = listOf(fav("Berserk", 1), fav("Naruto", 2))
        assertEquals(listOf("Berserk"), filterFavorites(list, "ber").map { it.title })
    }

    @Test
    fun filterByReadingState_nullIsAll_missingKeyCountsAsToStart() {
        val a = fav("A", 1)
        val b = fav("B", 2)
        val list = listOf(a, b)
        val states = mapOf(key(a) to FavoriteReadingState.IN_PROGRESS)

        assertEquals(2, filterFavorites(list, "", null, states).size)
        assertEquals(
            listOf("A"),
            filterFavorites(list, "", FavoriteReadingState.IN_PROGRESS, states).map { it.title },
        )
        // B non è nella mappa → conta come "Da iniziare".
        assertEquals(
            listOf("B"),
            filterFavorites(list, "", FavoriteReadingState.TO_READ, states).map { it.title },
        )
    }

    // --- Etichette di lettura automatiche ---

    private fun dlChapter(number: String, readerPageIndex: Int? = null) = DownloadedChapter(
        title = "Cap $number",
        numberText = number,
        numberValue = number.toBigDecimalOrNull(),
        volumeText = null,
        labelPrefix = "Capitolo",
        file = File("$number.cbz"),
        relativePath = "s/$number.cbz",
        chapterId = "id-$number",
        isRead = false,
        readerPageIndex = readerPageIndex,
        readerPageCount = if (readerPageIndex != null) 10 else null,
    )

    private fun dlSeries(n: Int, chapters: List<DownloadedChapter>, total: Int, readIds: Set<String>) =
        DownloadedSeries(
            sourceId = "mangapill",
            title = "T$n",
            mangaUrl = "https://mangapill.com/manga/$n",
            coverFile = null,
            directory = File("T$n"),
            chapters = chapters,
            totalChapterCount = total,
            readChapterIds = readIds,
        )

    @Test
    fun readingState_nullSeriesIsToRead() {
        assertEquals(FavoriteReadingState.TO_READ, favoriteReadingState(null))
    }

    @Test
    fun readingState_fullyReadIsCompleted() {
        val series = dlSeries(1, listOf(dlChapter("1"), dlChapter("2")), total = 2, readIds = setOf("id-1", "id-2"))
        assertEquals(FavoriteReadingState.COMPLETED, favoriteReadingState(series))
    }

    @Test
    fun readingState_someReadIsInProgress() {
        val series = dlSeries(1, listOf(dlChapter("1"), dlChapter("2"), dlChapter("3")), total = 3, readIds = setOf("id-1"))
        assertEquals(FavoriteReadingState.IN_PROGRESS, favoriteReadingState(series))
    }

    @Test
    fun readingState_downloadedButUnreadIsToRead() {
        val series = dlSeries(1, listOf(dlChapter("1"), dlChapter("2")), total = 2, readIds = emptySet())
        assertEquals(FavoriteReadingState.TO_READ, favoriteReadingState(series))
    }

    @Test
    fun readingState_readerProgressCountsAsInProgress() {
        val series = dlSeries(1, listOf(dlChapter("1", readerPageIndex = 3), dlChapter("2")), total = 2, readIds = emptySet())
        assertEquals(FavoriteReadingState.IN_PROGRESS, favoriteReadingState(series))
    }

    @Test
    fun readingInfo_matchesFavoritesToLibrary() {
        val a = fav("A", 1)
        val b = fav("B", 2)
        val library = listOf(dlSeries(1, listOf(dlChapter("1"), dlChapter("2")), total = 2, readIds = setOf("id-1", "id-2")))
        val infos = favoriteReadingInfoByKey(listOf(a, b), library, emptyMap())
        assertEquals(FavoriteReadingState.COMPLETED, infos[key(a)]?.state)
        assertEquals(FavoriteReadingState.TO_READ, infos[key(b)]?.state)
    }

    // --- Stato dalla memoria di lettura (streaming, capitoli cancellati) ---

    private fun memory(
        title: String,
        isRead: Boolean = true,
        pagesRead: Int = 10,
        lastReadAt: Long = 1_000L,
        sourceId: String = "mangapill",
        mangaUrl: String = "",
    ) = ReadChapterMemory(
        seriesKey = if (mangaUrl.isNotBlank()) "streaming:x" else title,
        seriesTitle = title,
        chapterLabel = "Capitolo 1",
        pagesRead = pagesRead,
        pageCount = 10,
        isRead = isRead,
        lastReadAtMillis = lastReadAt,
        sourceId = sourceId,
        mangaUrl = mangaUrl,
    )

    @Test
    fun readingInfo_streamingMemoryIsInProgress() {
        val a = fav("One Piece", 1)
        val mem = mapOf(
            "streaming:abc/1" to memory("Titolo diverso", mangaUrl = "https://mangapill.com/manga/1"),
        )
        val infos = favoriteReadingInfoByKey(listOf(a), emptyList(), mem)
        assertEquals(FavoriteReadingState.IN_PROGRESS, infos[key(a)]?.state)
    }

    @Test
    fun readingInfo_deletedChaptersStayInProgress() {
        val a = fav("Berserk", 1)
        // Capitoli scaricati, letti e poi cancellati: in libreria non c'è più nulla.
        val mem = mapOf("Berserk/chapter_001.cbz" to memory("Berserk"))
        val infos = favoriteReadingInfoByKey(listOf(a), emptyList(), mem)
        assertEquals(FavoriteReadingState.IN_PROGRESS, infos[key(a)]?.state)
    }

    @Test
    fun readingInfo_memoryMatchedByTitleAfterMirrorSwitch() {
        val a = fav("Dandadan", 1)
        // Letto in streaming da un'altra fonte, prima del cambio di mirror.
        val mem = mapOf(
            "streaming:zzz/1" to memory("Dandadan", sourceId = "mangaworld", mangaUrl = "https://mangaworld.cx/manga/9"),
        )
        val infos = favoriteReadingInfoByKey(listOf(a), emptyList(), mem)
        assertEquals(FavoriteReadingState.IN_PROGRESS, infos[key(a)]?.state)
    }

    @Test
    fun readingInfo_unmarkedRecordDoesNotCount() {
        val a = fav("Berserk", 1)
        // "Segna come non letto": il record resta ma senza progresso.
        val mem = mapOf("Berserk/chapter_001.cbz" to memory("Berserk", isRead = false, pagesRead = 0, lastReadAt = 0L))
        val infos = favoriteReadingInfoByKey(listOf(a), emptyList(), mem)
        assertEquals(FavoriteReadingState.TO_READ, infos[key(a)]?.state)
        assertEquals(0L, infos[key(a)]?.lastReadAtMillis)
    }

    @Test
    fun readingInfo_lastReadIncludesDownloadedChaptersMatchedByUrl() {
        // Preferito "A" abbinato per URL alla serie scaricata "T1" (titolo diverso).
        val a = fav("A", 1)
        val chapter = dlChapter("1", readerPageIndex = 3).copy(lastReadAtMillis = 700L)
        val library = listOf(dlSeries(1, listOf(chapter, dlChapter("2")), total = 2, readIds = emptySet()))
        val infos = favoriteReadingInfoByKey(listOf(a), library, emptyMap())
        assertEquals(FavoriteReadingState.IN_PROGRESS, infos[key(a)]?.state)
        assertEquals(700L, infos[key(a)]?.lastReadAtMillis)
    }

    @Test
    fun readingInfo_lastReadIsMaxOfMatchedRecords() {
        val a = fav("Berserk", 1)
        val mem = mapOf(
            "Berserk/chapter_001.cbz" to memory("Berserk", lastReadAt = 500L),
            "Berserk/chapter_002.cbz" to memory("Berserk", lastReadAt = 900L),
            "Altro/chapter_001.cbz" to memory("Altro", lastReadAt = 5_000L),
        )
        val infos = favoriteReadingInfoByKey(listOf(a), emptyList(), mem)
        assertEquals(900L, infos[key(a)]?.lastReadAtMillis)
    }

    // --- Shortcut "Leggi": da dove riprendere ---

    private fun chEntry(n: String) =
        ChapterEntry(numberText = n, numberValue = BigDecimal(n), url = "https://x/$n", slug = n)

    private fun readId(n: String) = DownloadStorage.stableChapterId(chEntry(n))

    @Test
    fun nextChapterToRead_startsFromTheFirstWhenNothingIsRead() {
        val newestFirst = listOf("3", "2", "1").map(::chEntry)
        assertEquals("1", nextChapterToRead(newestFirst, emptySet())?.numberText)
        assertNull(nextChapterToRead(emptyList(), emptySet()))
    }

    @Test
    fun nextChapterToRead_followsTheFurthestReadChapterIgnoringSkippedOnes() {
        val chapters = listOf("1", "2", "3", "49", "50", "51").map(::chEntry)
        // Il 2 e il 3 sono stati saltati: chi è al 50 vuole il 51, non tornare al 2.
        assertEquals("51", nextChapterToRead(chapters, setOf(readId("1"), readId("50")))?.numberText)
    }

    @Test
    fun nextChapterToRead_recognizesChaptersReadOnAnotherSource() {
        val chapters = listOf("1", "2", "3").map(::chEntry)
        val readElsewhere = setOf(DownloadStorage.chapterNumberKey("2", null))
        assertEquals("3", nextChapterToRead(chapters, readElsewhere)?.numberText)
    }

    @Test
    fun nextChapterToRead_isNullWhenUpToDate() {
        val chapters = listOf("1", "2").map(::chEntry)
        assertNull(nextChapterToRead(chapters, setOf(readId("2"))))
    }
}
