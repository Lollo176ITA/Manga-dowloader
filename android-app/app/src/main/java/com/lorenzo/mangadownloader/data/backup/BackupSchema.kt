package com.lorenzo.mangadownloader.data.backup

import com.lorenzo.mangadownloader.app.AppSettings
import com.lorenzo.mangadownloader.app.DEFAULT_READER_PAGE_SPACING_DP
import com.lorenzo.mangadownloader.app.FavoriteManga
import com.lorenzo.mangadownloader.app.MAX_READER_PAGE_SPACING_DP
import com.lorenzo.mangadownloader.data.model.ReadingMode
import com.lorenzo.mangadownloader.data.model.ThemeMode
import com.lorenzo.mangadownloader.data.model.canonicalKey
import com.lorenzo.mangadownloader.data.model.identityKey
import com.lorenzo.mangadownloader.data.model.matchKeys
import com.lorenzo.mangadownloader.data.sources.MangaSourceCatalog
import com.lorenzo.mangadownloader.data.sources.MangaSourceIds
import com.lorenzo.mangadownloader.data.sources.SearchScope
import com.lorenzo.mangadownloader.data.store.FavoriteSeenState
import com.lorenzo.mangadownloader.data.store.RecentSearchesStore
import com.lorenzo.mangadownloader.domain.home.HomeBlock
import com.lorenzo.mangadownloader.domain.home.reconcileHomeBlocks
import com.lorenzo.mangadownloader.domain.reading.ReadChapterMemory
import com.lorenzo.mangadownloader.domain.reading.ReadingDayStats
import com.lorenzo.mangadownloader.domain.reading.diaryDayOf
import com.lorenzo.mangadownloader.domain.reading.mergedWith
import com.lorenzo.mangadownloader.domain.reading.seriesKeyOf
import com.lorenzo.mangadownloader.domain.series.FavoriteReadingOverrides
import com.lorenzo.mangadownloader.domain.series.FavoriteShelves
import com.lorenzo.mangadownloader.domain.series.FavoriteSort
import com.lorenzo.mangadownloader.domain.series.SeriesIdentity
import com.lorenzo.mangadownloader.ui.components.CardDensity
import com.lorenzo.mangadownloader.ui.library.LibrarySort
import com.lorenzo.mangadownloader.ui.reader.SpreadPageMode
import com.lorenzo.mangadownloader.ui.theme.AnimationLevel
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Core **puro** (niente Android/rete/IO) del backup: schema versionato `@Serializable`,
 * codifica/decodifica tollerante e logica di merge/replace. Speculare alla parte pura di
 * [FavoriteUpdatesStore]. Tutto top-level così è testabile su JVM senza Robolectric.
 *
 * La **memoria di lettura** ([ReadChapterMemory]) entra nel backup come campo additivo con
 * default (le versioni precedenti la ignorano in lettura, schema invariato). Restano fuori le
 * **posizioni di pagina** per-file: legate ai `.cbz` scaricati, che nel backup non ci sono.
 * Volutamente esclusi anche i **segreti** del parental control (PIN hash/salt) e lo stato del
 * tutorial: il restore non li tocca mai.
 */
const val BACKUP_SCHEMA_VERSION = 1

@Serializable
data class MangaBackup(
    val schemaVersion: Int = BACKUP_SCHEMA_VERSION,
    val exportedAtMs: Long = 0L,
    val appVersionName: String = "",
    val favorites: List<FavoriteBackupEntry> = emptyList(),
    val favoriteUpdates: Map<String, FavoriteSeenState> = emptyMap(),
    val favoriteDescriptions: Map<String, String> = emptyMap(),
    val recentSearches: List<String> = emptyList(),
    val settings: SettingsBackup = SettingsBackup(),
    val readingMemory: Map<String, ReadingMemoryBackupEntry> = emptyMap(),
    val readingDiary: Map<String, ReadingDiaryBackupEntry> = emptyMap(),
    /** Campo additivo: i backup precedenti non l'hanno e restano validi. */
    val favoriteShelves: FavoriteShelves = FavoriteShelves(),
    /** Stati di lettura scelti a mano. Additivo come gli scaffali. */
    val favoriteReadingOverrides: FavoriteReadingOverrides = FavoriteReadingOverrides(),
    /** Registro delle serie per adulti (`AdultSeriesStore`). Additivo come gli scaffali. */
    val adultSeriesKeys: Set<String> = emptySet(),
)

/** Forma nel backup di un record della memoria di lettura; combacia con `ReadingMemoryStore`. */
@Serializable
data class ReadingMemoryBackupEntry(
    val seriesKey: String = "",
    val seriesTitle: String = "",
    val chapterLabel: String = "",
    val pagesRead: Int = 0,
    val pageCount: Int? = null,
    val isRead: Boolean = false,
    val lastReadAtMillis: Long = 0L,
    val sourceId: String = "",
    val mangaUrl: String = "",
    val chapterUrl: String = "",
    val coverUrl: String = "",
)

fun ReadChapterMemory.toBackupEntry(): ReadingMemoryBackupEntry = ReadingMemoryBackupEntry(
    seriesKey = seriesKey,
    seriesTitle = seriesTitle,
    chapterLabel = chapterLabel,
    pagesRead = pagesRead,
    pageCount = pageCount,
    isRead = isRead,
    lastReadAtMillis = lastReadAtMillis,
    sourceId = sourceId,
    mangaUrl = mangaUrl,
    chapterUrl = chapterUrl,
    coverUrl = coverUrl,
)

fun ReadingMemoryBackupEntry.toReadChapterMemory(relativePath: String): ReadChapterMemory =
    ReadChapterMemory(
        seriesKey = seriesKey.ifBlank { seriesKeyOf(relativePath) },
        seriesTitle = seriesTitle,
        chapterLabel = chapterLabel,
        pagesRead = pagesRead.coerceAtLeast(0),
        pageCount = pageCount?.takeIf { it > 0 },
        isRead = isRead,
        lastReadAtMillis = lastReadAtMillis.coerceAtLeast(0L),
        sourceId = sourceId,
        mangaUrl = mangaUrl,
        chapterUrl = chapterUrl,
        coverUrl = coverUrl,
    )

/** Forma nel backup di un giorno del diario di lettura; combacia con `ReadingDiaryStore`. */
@Serializable
data class ReadingDiaryBackupEntry(
    val chaptersRead: Int = 0,
    val pagesRead: Int = 0,
)

fun ReadingDayStats.toBackupEntry(): ReadingDiaryBackupEntry =
    ReadingDiaryBackupEntry(chaptersRead = chaptersRead, pagesRead = pagesRead)

fun ReadingDiaryBackupEntry.toReadingDayStats(): ReadingDayStats = ReadingDayStats(
    chaptersRead = chaptersRead.coerceAtLeast(0),
    pagesRead = pagesRead.coerceAtLeast(0),
)

/** MERGE del diario: per giorno tiene il massimo, così un backup vecchio non regredisce nulla. */
fun mergeReadingDiary(
    current: Map<String, ReadingDayStats>,
    incoming: Map<String, ReadingDiaryBackupEntry>,
): Map<String, ReadingDayStats> {
    if (incoming.isEmpty()) return current
    val merged = current.toMutableMap()
    for ((dayKey, entry) in incoming) {
        if (diaryDayOf(dayKey) == null) continue
        val stats = entry.toReadingDayStats()
        val existing = merged[dayKey]
        merged[dayKey] = if (existing == null) {
            stats
        } else {
            ReadingDayStats(
                chaptersRead = maxOf(existing.chaptersRead, stats.chaptersRead),
                pagesRead = maxOf(existing.pagesRead, stats.pagesRead),
            )
        }
    }
    return merged
}

/**
 * MERGE della memoria di lettura: per capitolo applica il merge monotono di
 * [ReadChapterMemory.mergedWith], così reimportare un backup vecchio non fa regredire i numeri.
 */
fun mergeReadingMemory(
    current: Map<String, ReadChapterMemory>,
    incoming: Map<String, ReadingMemoryBackupEntry>,
): Map<String, ReadChapterMemory> {
    if (incoming.isEmpty()) return current
    val merged = current.toMutableMap()
    for ((relativePath, entry) in incoming) {
        if (relativePath.isBlank()) continue
        val record = entry.toReadChapterMemory(relativePath)
        merged[relativePath] = merged[relativePath]?.mergedWith(record) ?: record
    }
    return merged
}

/** Forma su disco di un preferito nel backup; combacia con `FavoritesStore`. */
@Serializable
data class FavoriteBackupEntry(
    val sourceId: String? = null,
    val title: String = "",
    val mangaUrl: String = "",
    val coverUrl: String? = null,
    val addedAt: Long = 0L,
    val seriesKey: String? = null,
)

/**
 * DTO serializzabile delle impostazioni: [AppSettings] non è `@Serializable` (è il modello vivo
 * della UI e referenzia enum), quindi si mappa qui esplicitamente. Gli enum sono salvati come
 * nomi (String) con fallback tollerante in lettura. Esclude i campi segreti/locali del device.
 */
@Serializable
data class SettingsBackup(
    val searchScope: String = SearchScope.ITA.name,
    val searchSourceId: String = MangaSourceIds.DEFAULT,
    val autoDownloadEnabled: Boolean = false,
    val downloadOnlyOnWifi: Boolean = false,
    val autoDownloadTriggerChapters: Int = 3,
    val autoDownloadBatchSize: Int = 3,
    val smartCleanupEnabled: Boolean = false,
    val smartCleanupKeepPreviousChapters: Int = 3,
    val parentalControlEnabled: Boolean = false,
    val parentalBiometricEnabled: Boolean = false,
    val parentalAllowFilteredSearch: Boolean = false,
    val hideAdultContent: Boolean = false,
    val labsEnabled: Boolean = false,
    val downloadDevUpdates: Boolean = false,
    // null = payload/backup precedente all'interruttore: lo si ricava da readerBrightness, così
    // chi aveva già abbassato la luminosità continua a vedere slider e oscuramento.
    val readerBrightnessEnabled: Boolean? = null,
    val readerBrightness: Float = 1f,
    val readingMode: String = ReadingMode.VERTICAL.name,
    val spreadPageMode: String = SpreadPageMode.SPLIT.name,
    val readerPageSpacingDp: Int = DEFAULT_READER_PAGE_SPACING_DP,
    val doubleTapZoomEnabled: Boolean = false,
    val keepScreenOnEnabled: Boolean = true,
    val allowLandscapeRotation: Boolean = false,
    val themeMode: String = ThemeMode.AUTO.name,
    val useDynamicColor: Boolean = false,
    val favoriteNewChapterNotificationsEnabled: Boolean = false,
    val favoriteSort: String = FavoriteSort.DATE_ADDED.name,
    val librarySort: String = LibrarySort.TITLE_ASC.name,
    val homeBlockOrder: List<String> = emptyList(),
    val hiddenHomeBlocks: List<String> = emptyList(),
    val cardDensity: String = CardDensity.NORMAL.name,
    val animationLevel: String = AnimationLevel.FULL.name,
    val showHomeTab: Boolean = true,
    val disabledSourceIds: List<String> = emptyList(),
)

enum class BackupRestoreMode { MERGE, REPLACE }

private val backupJson = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
    encodeDefaults = true
}

fun encodeBackup(backup: MangaBackup): String = backupJson.encodeToString(backup)

/**
 * Codifica il solo payload portabile delle impostazioni. Lo stesso DTO è usato sia nel
 * backup v1 sia nella persistenza ordinaria, così mapping e valori di default non divergono.
 */
fun encodeSettingsBackup(settings: SettingsBackup): String = backupJson.encodeToString(settings)

/** Decodifica tollerante del payload impostazioni locale; JSON malformato → null. */
fun decodeSettingsBackup(raw: String): SettingsBackup? = try {
    backupJson.decodeFromString<SettingsBackup>(raw)
} catch (_: Exception) {
    null
}

/** Decodifica tollerante: JSON malformato o schema più recente del corrente → null. */
fun decodeBackup(raw: String): MangaBackup? {
    return try {
        val parsed = backupJson.decodeFromString<MangaBackup>(raw)
        if (parsed.schemaVersion > BACKUP_SCHEMA_VERSION) null else parsed
    } catch (_: Exception) {
        null
    }
}

fun AppSettings.toBackup(): SettingsBackup = SettingsBackup(
    searchScope = searchScope.name,
    searchSourceId = searchSourceId,
    autoDownloadEnabled = autoDownloadEnabled,
    downloadOnlyOnWifi = downloadOnlyOnWifi,
    autoDownloadTriggerChapters = autoDownloadTriggerChapters,
    autoDownloadBatchSize = autoDownloadBatchSize,
    smartCleanupEnabled = smartCleanupEnabled,
    smartCleanupKeepPreviousChapters = smartCleanupKeepPreviousChapters,
    parentalControlEnabled = parentalControlEnabled,
    parentalBiometricEnabled = parentalBiometricEnabled,
    parentalAllowFilteredSearch = parentalAllowFilteredSearch,
    hideAdultContent = hideAdultContent,
    labsEnabled = labsEnabled,
    downloadDevUpdates = downloadDevUpdates,
    readerBrightnessEnabled = readerBrightnessEnabled,
    readerBrightness = readerBrightness,
    readingMode = readingMode.name,
    spreadPageMode = spreadPageMode.name,
    readerPageSpacingDp = readerPageSpacingDp,
    doubleTapZoomEnabled = doubleTapZoomEnabled,
    keepScreenOnEnabled = keepScreenOnEnabled,
    allowLandscapeRotation = allowLandscapeRotation,
    themeMode = themeMode.name,
    useDynamicColor = useDynamicColor,
    favoriteNewChapterNotificationsEnabled = favoriteNewChapterNotificationsEnabled,
    favoriteSort = favoriteSort.name,
    librarySort = librarySort.name,
    homeBlockOrder = homeBlockOrder.map { it.name },
    hiddenHomeBlocks = hiddenHomeBlocks.map { it.name },
    cardDensity = cardDensity.name,
    animationLevel = animationLevel.name,
    showHomeTab = showHomeTab,
    disabledSourceIds = disabledSourceIds.toList(),
)

/**
 * Applica le impostazioni del backup su [current], riapplicando le coercizioni (così un file
 * manomesso non produce stato invalido) e tenendo i campi protetti dal device corrente:
 * PIN hash/salt, `parentalPinConfigured`, `tutorialCompleted` non vengono mai sovrascritti.
 * `parentalControlEnabled` viene riacceso solo se sul device c'è già un PIN configurato.
 *
 * Un ripristino non può **indebolire** un controllo parentale attivo: altrimenti bastava
 * ripristinare un backup vecchio (o modificato a mano) per spegnerlo, o per accendere lo sblocco
 * con l'impronta, senza conoscere il PIN. Quando è attivo, i suoi campi restano quelli attuali.
 */
fun SettingsBackup.applyTo(current: AppSettings): AppSettings = current.copy(
    // Le chip per fonte singola non esistono più: uno scope SOURCE in un backup di una
    // versione precedente torna alla lingua della fonte che era selezionata.
    searchScope = runCatching { SearchScope.valueOf(searchScope) }
        .getOrDefault(current.searchScope)
        .let { scope ->
            if (scope == SearchScope.SOURCE) {
                SearchScope.forLanguage(
                    MangaSourceCatalog.languageOf(MangaSourceCatalog.resolveSourceId(searchSourceId)),
                )
            } else {
                scope
            }
        },
    searchSourceId = MangaSourceCatalog.resolveSourceId(searchSourceId),
    autoDownloadEnabled = autoDownloadEnabled,
    downloadOnlyOnWifi = downloadOnlyOnWifi,
    autoDownloadTriggerChapters = autoDownloadTriggerChapters.coerceAtLeast(1),
    autoDownloadBatchSize = autoDownloadBatchSize.coerceAtLeast(1),
    smartCleanupEnabled = smartCleanupEnabled,
    smartCleanupKeepPreviousChapters = smartCleanupKeepPreviousChapters.coerceAtLeast(0),
    parentalControlEnabled = current.parentalControlEnabled ||
        (parentalControlEnabled && current.parentalPinConfigured),
    parentalBiometricEnabled = if (current.parentalControlEnabled) {
        current.parentalBiometricEnabled
    } else {
        parentalBiometricEnabled
    },
    parentalAllowFilteredSearch = if (current.parentalControlEnabled) {
        current.parentalAllowFilteredSearch
    } else {
        parentalAllowFilteredSearch
    },
    hideAdultContent = hideAdultContent,
    labsEnabled = labsEnabled,
    downloadDevUpdates = downloadDevUpdates,
    readerBrightnessEnabled = readerBrightnessEnabled ?: (readerBrightness < 1f),
    readerBrightness = readerBrightness.coerceIn(0f, 1f),
    readingMode = runCatching { ReadingMode.valueOf(readingMode) }.getOrDefault(current.readingMode),
    spreadPageMode = runCatching { SpreadPageMode.valueOf(spreadPageMode) }
        .getOrDefault(current.spreadPageMode),
    readerPageSpacingDp = readerPageSpacingDp.coerceIn(0, MAX_READER_PAGE_SPACING_DP),
    doubleTapZoomEnabled = doubleTapZoomEnabled,
    keepScreenOnEnabled = keepScreenOnEnabled,
    allowLandscapeRotation = allowLandscapeRotation,
    themeMode = runCatching { ThemeMode.valueOf(themeMode) }.getOrDefault(current.themeMode),
    useDynamicColor = useDynamicColor,
    favoriteNewChapterNotificationsEnabled = favoriteNewChapterNotificationsEnabled,
    favoriteSort = runCatching { FavoriteSort.valueOf(favoriteSort) }.getOrDefault(current.favoriteSort),
    librarySort = runCatching { LibrarySort.valueOf(librarySort) }.getOrDefault(current.librarySort),
    homeBlockOrder = reconcileHomeBlocks(
        homeBlockOrder.mapNotNull { runCatching { HomeBlock.valueOf(it) }.getOrNull() },
    ),
    hiddenHomeBlocks = hiddenHomeBlocks.mapNotNull { runCatching { HomeBlock.valueOf(it) }.getOrNull() }.toSet(),
    cardDensity = runCatching { CardDensity.valueOf(cardDensity) }.getOrDefault(current.cardDensity),
    animationLevel = runCatching { AnimationLevel.valueOf(animationLevel) }
        .getOrDefault(current.animationLevel),
    showHomeTab = showHomeTab,
    // Id non più in catalogo scartati; un backup che disabilitasse TUTTE le fonti viene
    // azzerato (deve sempre restare almeno una fonte attiva).
    disabledSourceIds = disabledSourceIds
        .filter { id -> MangaSourceCatalog.descriptors.any { it.id == id } }
        .toSet()
        .let { ids -> if (ids.size >= MangaSourceCatalog.descriptors.size) emptySet() else ids },
)

fun FavoriteManga.toBackupEntry(): FavoriteBackupEntry =
    FavoriteBackupEntry(
        sourceId = sourceId,
        title = title,
        mangaUrl = mangaUrl,
        coverUrl = coverUrl,
        addedAt = addedAt,
        seriesKey = canonicalKey(),
    )

/** Converte una entry di backup in [FavoriteManga], risolvendo la fonte come fa `FavoritesStore`. */
fun FavoriteBackupEntry.toFavoriteManga(): FavoriteManga? {
    val cleanTitle = title.trim()
    val cleanUrl = mangaUrl.trim()
    if (cleanTitle.isBlank() || cleanUrl.isBlank()) return null
    val resolvedSourceId = MangaSourceCatalog.resolveSourceId(sourceId, cleanUrl)
    return FavoriteManga(
        sourceId = resolvedSourceId,
        title = cleanTitle,
        mangaUrl = cleanUrl,
        coverUrl = coverUrl,
        addedAt = addedAt,
        // Backup scritti prima dello schema per-serie: chiave derivata dal titolo.
        seriesKey = seriesKey?.trim()?.takeIf(String::isNotBlank)
            ?: SeriesIdentity.keyForTitle(cleanTitle)
            ?: MangaSourceCatalog.identityKey(resolvedSourceId, cleanUrl),
    )
}

/**
 * MERGE dei preferiti: tiene i correnti in testa e aggiunge solo i nuovi. La dedup è **per
 * serie** (chiave canonica + alias titolo), non per fonte: un backup fatto quando leggevi
 * One Piece da un'altra fonte non deve ricreare una seconda voce della stessa serie.
 */
fun mergeFavorites(
    current: List<FavoriteManga>,
    incoming: List<FavoriteBackupEntry>,
): List<FavoriteManga> {
    val merged = current.toMutableList()
    val keys = current.flatMapTo(mutableSetOf()) { it.matchKeys() }
    for (entry in incoming) {
        val favorite = entry.toFavoriteManga() ?: continue
        if (favorite.matchKeys().none { it in keys }) {
            keys += favorite.matchKeys()
            merged += favorite
        }
    }
    return merged
}

/** MERGE delle ricerche recenti: correnti in testa, aggiunge le nuove (dedup case-insensitive, cap). */
fun mergeRecentSearches(current: List<String>, incoming: List<String>): List<String> {
    val seen = current.mapTo(mutableSetOf()) { it.lowercase() }
    val merged = current.toMutableList()
    for (query in incoming) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) continue
        if (seen.add(trimmed.lowercase())) {
            merged += trimmed
        }
    }
    return merged.take(RecentSearchesStore.MAX_RECENT_SEARCHES)
}

/**
 * MERGE della baseline "ultimo visto" delle notifiche: per chiave tiene il numero capitolo più
 * alto, così reimportare un backup vecchio non fa regredire la baseline (niente notifiche spurie).
 */
fun mergeFavoriteUpdates(
    current: Map<String, FavoriteSeenState>,
    incoming: Map<String, FavoriteSeenState>,
): Map<String, FavoriteSeenState> {
    val merged = current.toMutableMap()
    for ((key, incomingState) in incoming) {
        val currentState = merged[key]
        merged[key] = if (currentState == null) {
            incomingState
        } else {
            val currentNumber = currentState.latestChapterNumber.toBigDecimalOrNull()
            val incomingNumber = incomingState.latestChapterNumber.toBigDecimalOrNull()
            if (incomingNumber != null && (currentNumber == null || incomingNumber > currentNumber)) {
                incomingState
            } else {
                currentState
            }
        }
    }
    return merged
}
