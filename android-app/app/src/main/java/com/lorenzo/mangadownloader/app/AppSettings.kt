package com.lorenzo.mangadownloader.app

import com.lorenzo.mangadownloader.data.model.ReadingMode
import com.lorenzo.mangadownloader.data.model.ThemeMode
import com.lorenzo.mangadownloader.data.sources.MangaSourceIds
import com.lorenzo.mangadownloader.data.sources.SearchScope
import com.lorenzo.mangadownloader.domain.home.DEFAULT_HOME_BLOCK_ORDER
import com.lorenzo.mangadownloader.domain.home.HomeBlock
import com.lorenzo.mangadownloader.domain.series.FavoriteSort
import com.lorenzo.mangadownloader.ui.components.CardDensity
import com.lorenzo.mangadownloader.ui.library.LibrarySort
import com.lorenzo.mangadownloader.ui.reader.SpreadPageMode
import com.lorenzo.mangadownloader.ui.theme.AnimationLevel

// Impostazioni dell'app: il modello vivo usato dalla UI (persistito da SettingsStore via SettingsBackup).

/**
 * Il filtro dei contenuti per adulti è attivo? Scelta dell'utente, oppure imposto dal controllo
 * parentale: lì non si può spegnere senza PIN, perché si spegne solo spegnendo il parentale.
 */
fun AppSettings.hidesAdultContent(): Boolean = hideAdultContent || parentalControlEnabled

/** Cerca chiede il PIN: controllo genitori attivo e ricerca filtrata non consentita. */
fun AppSettings.searchRequiresParentalUnlock(): Boolean =
    parentalControlEnabled && !parentalAllowFilteredSearch

/** Interspazio (dp) tra le pagine del reader: 8 è il valore storico dell'app. */
const val DEFAULT_READER_PAGE_SPACING_DP = 8
const val MAX_READER_PAGE_SPACING_DP = 24

data class AppSettings(
    // Ambito della ricerca: per lingua (ITA per un'app in italiano) o su tutte le fonti.
    // Lo scope SOURCE (fonte singola) non è più raggiungibile dalla UI: un valore
    // persistito da versioni precedenti viene riportato alla lingua della fonte in lettura.
    val searchScope: SearchScope = SearchScope.ITA,
    val searchSourceId: String = MangaSourceIds.DEFAULT,
    val autoDownloadEnabled: Boolean = false,
    /** I nuovi download aspettano una rete non a consumo (Wi-Fi). Vale anche per l'auto-download. */
    val downloadOnlyOnWifi: Boolean = false,
    val autoDownloadTriggerChapters: Int = 3,
    val autoDownloadBatchSize: Int = 3,
    val smartCleanupEnabled: Boolean = false,
    val smartCleanupKeepPreviousChapters: Int = 3,
    val parentalControlEnabled: Boolean = false,
    val parentalPinConfigured: Boolean = false,
    val parentalBiometricEnabled: Boolean = false,
    /** Col controllo genitori, lascia usare Cerca senza PIN (i titoli per adulti restano nascosti). */
    val parentalAllowFilteredSearch: Boolean = false,
    val parentalPinSalt: String? = null,
    val parentalPinHash: String? = null,
    /** Nasconde i manga per adulti da ricerca e vetrine. Sempre attivo col controllo parentale. */
    val hideAdultContent: Boolean = false,
    val labsEnabled: Boolean = false,
    val downloadDevUpdates: Boolean = false,
    /** Slider luminosità nel pannello del lettore. Spento: niente slider e niente oscuramento. */
    val readerBrightnessEnabled: Boolean = false,
    val readerBrightness: Float = 1f,
    val readingMode: ReadingMode = ReadingMode.VERTICAL,
    // Come trattare le pagine doppie (le facciate affiancate distribuite come
    // un'immagine sola): dividerle è il default, perché intere — su un telefono
    // tenuto in verticale — lasciano a ogni facciata metà larghezza.
    val spreadPageMode: SpreadPageMode = SpreadPageMode.SPLIT,
    val readerPageSpacingDp: Int = DEFAULT_READER_PAGE_SPACING_DP,
    val doubleTapZoomEnabled: Boolean = false,
    val keepScreenOnEnabled: Boolean = true,
    val allowLandscapeRotation: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val useDynamicColor: Boolean = false,
    val tutorialCompleted: Boolean = false,
    /** Suggerimenti già chiusi: solo su questo telefono, fuori dal backup. */
    val seenTips: Set<AppTip> = emptySet(),
    /** Invio automatico dei crash: `null` finché l'utente non ha risposto, e allora non parte nulla. */
    val crashReportsEnabled: Boolean? = null,
    val favoriteNewChapterNotificationsEnabled: Boolean = false,
    val favoriteSort: FavoriteSort = FavoriteSort.DATE_ADDED,
    val librarySort: LibrarySort = LibrarySort.TITLE_ASC,
    // Push automatico del progresso su AniList a fine capitolo (ha effetto solo con
    // l'account collegato). Default attivo: collegare l'account esprime già l'intento.
    val aniListSyncEnabled: Boolean = true,
    // Riconciliazione dei preferiti con i favourites AniList, in unione e senza rimozioni
    // (vedi [planAniListFavoritesSync]). Attiva di default per la stessa ragione del sync
    // di lettura: chi collega l'account vuole che le due parti si parlino.
    val aniListFavoritesSyncEnabled: Boolean = true,
    // Personalizzazione della Home: ordine dei blocchi e insieme di quelli nascosti.
    val homeBlockOrder: List<HomeBlock> = DEFAULT_HOME_BLOCK_ORDER,
    val hiddenHomeBlocks: Set<HomeBlock> = emptySet(),
    // Densità globale delle card (come il tema): guida dimensioni e varianti compatte.
    val cardDensity: CardDensity = CardDensity.NORMAL,
    // Quanto si muove l'interfaccia (Complete/Ridotte/Nessuna), anch'essa stile tema.
    val animationLevel: AnimationLevel = AnimationLevel.FULL,
    // Tab Home visibile nella bottom bar. Disattivata, l'app si apre sulla Ricerca.
    val showHomeTab: Boolean = true,
    // Fonti escluse da ricerca aggregata e selettore fonte. Vuoto = tutte attive.
    val disabledSourceIds: Set<String> = emptySet(),
)
