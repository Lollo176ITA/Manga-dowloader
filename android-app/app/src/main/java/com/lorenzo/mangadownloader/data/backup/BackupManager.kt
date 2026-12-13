package com.lorenzo.mangadownloader.data.backup

import com.lorenzo.mangadownloader.app.AppSettings
import com.lorenzo.mangadownloader.app.FavoriteManga
import com.lorenzo.mangadownloader.data.store.AdultSeriesStore
import com.lorenzo.mangadownloader.data.store.FavoriteDescriptionsStore
import com.lorenzo.mangadownloader.data.store.FavoriteSeenState
import com.lorenzo.mangadownloader.data.store.FavoriteReadingOverridesStore
import com.lorenzo.mangadownloader.data.store.FavoriteShelvesStore
import com.lorenzo.mangadownloader.data.store.FavoriteUpdatesStore
import com.lorenzo.mangadownloader.data.store.FavoritesStore
import com.lorenzo.mangadownloader.data.store.ReadingDiaryStore
import com.lorenzo.mangadownloader.data.store.ReadingMemoryStore
import com.lorenzo.mangadownloader.data.store.RecentSearchesStore
import com.lorenzo.mangadownloader.data.store.SettingsStore
import com.lorenzo.mangadownloader.domain.reading.ReadChapterMemory
import com.lorenzo.mangadownloader.domain.reading.ReadingDayStats
import com.lorenzo.mangadownloader.domain.series.FavoriteReadingOverrides
import com.lorenzo.mangadownloader.domain.series.FavoriteShelves
import com.lorenzo.mangadownloader.domain.series.mergeFavoriteReadingOverrides
import com.lorenzo.mangadownloader.domain.series.mergeFavoriteShelves
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * Coordinatore Android-facing del backup (l'unico pezzo non puro). Costruito nel ViewModel dagli
 * store esistenti. Raccoglie i dati in un [MangaBackup] e, in ripristino, ri-persiste via gli
 * stessi store. L'IO sul file lo possiede il chiamante (MainActivity apre/chiude lo stream SAF):
 * qui si riceve uno stream già aperto e non lo si chiude.
 */
class BackupManager(
    private val favoritesStore: FavoritesStore,
    private val favoriteShelvesStore: FavoriteShelvesStore,
    private val favoriteReadingOverridesStore: FavoriteReadingOverridesStore,
    private val favoriteUpdatesStore: FavoriteUpdatesStore,
    private val favoriteDescriptionsStore: FavoriteDescriptionsStore,
    private val recentSearchesStore: RecentSearchesStore,
    private val settingsStore: SettingsStore,
    private val readingMemoryStore: ReadingMemoryStore,
    private val readingDiaryStore: ReadingDiaryStore,
    private val adultSeriesStore: AdultSeriesStore,
    private val appVersionName: String,
) {

    fun buildBackup(nowMs: Long): MangaBackup = MangaBackup(
        schemaVersion = BACKUP_SCHEMA_VERSION,
        exportedAtMs = nowMs,
        appVersionName = appVersionName,
        favorites = favoritesStore.read().map { it.toBackupEntry() },
        favoriteUpdates = favoriteUpdatesStore.read(),
        favoriteDescriptions = favoriteDescriptionsStore.read(),
        recentSearches = recentSearchesStore.read(),
        settings = settingsStore.read().toBackup(),
        readingMemory = readingMemoryStore.read().mapValues { (_, record) -> record.toBackupEntry() },
        readingDiary = readingDiaryStore.read().mapValues { (_, stats) -> stats.toBackupEntry() },
        favoriteShelves = favoriteShelvesStore.read(),
        favoriteReadingOverrides = favoriteReadingOverridesStore.read(),
        adultSeriesKeys = adultSeriesStore.read(),
    )

    /** Scrive il backup come JSON UTF-8 sullo stream fornito (aperto/chiuso dal chiamante). */
    fun export(output: OutputStream, nowMs: Long) {
        output.write(encodeBackup(buildBackup(nowMs)).toByteArray(Charsets.UTF_8))
    }

    /**
     * Legge e applica un backup dallo stream. Persiste su tutti gli store e restituisce i valori
     * per aggiornare lo stato della UI; `null` se il file non è un backup valido o supera
     * [MAX_BACKUP_BYTES] (gli store
     * restano intatti).
     */
    fun restore(input: InputStream, mode: BackupRestoreMode): BackupRestoreResult? {
        val raw = readAtMost(input, MAX_BACKUP_BYTES)?.toString(Charsets.UTF_8) ?: return null
        val backup = decodeBackup(raw) ?: return null

        val currentFavorites = favoritesStore.read()
        val favorites: List<FavoriteManga>
        val recentSearches: List<String>
        val favoriteUpdates: Map<String, FavoriteSeenState>
        val favoriteDescriptions: Map<String, String>
        val favoriteShelves: FavoriteShelves
        val favoriteReadingOverrides: FavoriteReadingOverrides
        when (mode) {
            BackupRestoreMode.REPLACE -> {
                favorites = backup.favorites.mapNotNull { it.toFavoriteManga() }
                recentSearches = backup.recentSearches
                    .mapNotNull { it.trim().takeIf(String::isNotBlank) }
                    .take(RecentSearchesStore.MAX_RECENT_SEARCHES)
                favoriteUpdates = backup.favoriteUpdates
                favoriteDescriptions = backup.favoriteDescriptions
                favoriteShelves = backup.favoriteShelves
                favoriteReadingOverrides = backup.favoriteReadingOverrides
            }
            BackupRestoreMode.MERGE -> {
                favorites = mergeFavorites(currentFavorites, backup.favorites)
                recentSearches = mergeRecentSearches(recentSearchesStore.read(), backup.recentSearches)
                favoriteUpdates = mergeFavoriteUpdates(favoriteUpdatesStore.read(), backup.favoriteUpdates)
                favoriteDescriptions = favoriteDescriptionsStore.read() + backup.favoriteDescriptions
                favoriteShelves = mergeFavoriteShelves(favoriteShelvesStore.read(), backup.favoriteShelves)
                favoriteReadingOverrides = mergeFavoriteReadingOverrides(
                    favoriteReadingOverridesStore.read(),
                    backup.favoriteReadingOverrides,
                )
            }
        }
        // Memoria e diario di lettura si UNISCONO sempre, anche in REPLACE: azzerarli
        // perderebbe letture che il backup (magari di una versione vecchia, senza i campi)
        // non ha, e il seed dal prossimo scan della libreria li ripopolerebbe comunque in parte.
        val readingMemory = mergeReadingMemory(readingMemoryStore.read(), backup.readingMemory)
        val readingDiary = mergeReadingDiary(readingDiaryStore.read(), backup.readingDiary)
        val settings = backup.settings.applyTo(settingsStore.read())

        favoritesStore.persist(favorites)
        recentSearchesStore.persist(recentSearches)
        favoriteUpdatesStore.write(favoriteUpdates)
        favoriteDescriptionsStore.write(favoriteDescriptions)
        favoriteShelvesStore.write(favoriteShelves)
        favoriteReadingOverridesStore.write(favoriteReadingOverrides)
        settingsStore.persist(settings)
        readingMemoryStore.persist(readingMemory)
        readingDiaryStore.persist(readingDiary)
        // Si unisce sempre, anche in REPLACE: togliere serie dal registro le renderebbe di
        // nuovo visibili col filtro attivo.
        val adultSeriesKeys = adultSeriesStore.add(backup.adultSeriesKeys)

        return BackupRestoreResult(
            favorites = favorites,
            settings = settings,
            recentSearches = recentSearches,
            favoriteDescriptions = favoriteDescriptions,
            favoriteShelves = favoriteShelves,
            favoriteReadingOverrides = favoriteReadingOverrides,
            readingMemory = readingMemory,
            readingDiary = readingDiary,
            adultSeriesKeys = adultSeriesKeys,
            favoritesTotal = favorites.size,
            favoritesAdded = (favorites.size - currentFavorites.size).coerceAtLeast(0),
            mode = mode,
        )
    }
}

/** Esito di un ripristino: i valori già persistiti, da riflettere nello stato della UI. */
data class BackupRestoreResult(
    val favorites: List<FavoriteManga>,
    val settings: AppSettings,
    val recentSearches: List<String>,
    val favoriteDescriptions: Map<String, String>,
    val favoriteShelves: FavoriteShelves,
    val favoriteReadingOverrides: FavoriteReadingOverrides,
    val readingMemory: Map<String, ReadChapterMemory>,
    val readingDiary: Map<String, ReadingDayStats>,
    val adultSeriesKeys: Set<String>,
    val favoritesTotal: Int,
    val favoritesAdded: Int,
    val mode: BackupRestoreMode,
)

/**
 * Tetto del file di backup: anche con migliaia di preferiti e capitoli letti resta sotto i 2 MB,
 * quindi oltre i 20 è un file sbagliato, e leggerlo intero in memoria non ha senso.
 */
internal const val MAX_BACKUP_BYTES = 20 * 1024 * 1024

/** I byte di [input], o `null` se superano [limit] (smette di leggere appena li supera). */
private fun readAtMost(input: InputStream, limit: Int): ByteArray? {
    val output = ByteArrayOutputStream()
    val chunk = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val read = input.read(chunk)
        if (read < 0) return output.toByteArray()
        if (output.size() + read > limit) return null
        output.write(chunk, 0, read)
    }
}
