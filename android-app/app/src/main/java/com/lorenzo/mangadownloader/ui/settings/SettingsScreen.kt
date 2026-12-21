package com.lorenzo.mangadownloader.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.AppSettings
import com.lorenzo.mangadownloader.app.DEFAULT_READER_PAGE_SPACING_DP
import com.lorenzo.mangadownloader.app.SettingsCategory
import com.lorenzo.mangadownloader.data.model.ReadingMode
import com.lorenzo.mangadownloader.data.model.ThemeMode
import com.lorenzo.mangadownloader.data.sources.MangaSourceCatalog
import com.lorenzo.mangadownloader.data.sources.RemoteSourceConfig
import com.lorenzo.mangadownloader.data.sources.SourceReachability
import com.lorenzo.mangadownloader.data.sources.sourceUnreachableLabels
import com.lorenzo.mangadownloader.ui.components.CardDensity
import com.lorenzo.mangadownloader.ui.reader.SpreadPageMode
import com.lorenzo.mangadownloader.ui.theme.AnimationLevel

/**
 * Impostazioni. Con [category] `null` mostra la radice: ricerca + categorie col riepilogo dei
 * valori attuali (spesso non serve entrare). Toccandone una si apre la sua pagina, una card
 * sola con tutte le voci. Prima era un'unica pagina con 42 righe da scorrere.
 */
@Composable
fun SettingsScreen(
    category: SettingsCategory?,
    settings: AppSettings,
    /** Salute per-fonte: alimenta l'avviso sotto le fonti che non stanno rispondendo. */
    sourceHealth: Map<String, SourceReachability>,
    isBiometricAvailable: Boolean,
    notificationsPermissionGranted: Boolean,
    aniListViewerName: String?,
    isAniListConnecting: Boolean,
    downloadedSeriesCount: Int,
    /** Voce arrivata da un risultato della ricerca, da portare in vista ed evidenziare. */
    highlight: String?,
    onHighlightShown: () -> Unit,
    padding: PaddingValues,
    onOpenCategory: (SettingsCategory, highlight: String?) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onSelectCardDensity: (CardDensity) -> Unit,
    onSelectAnimationLevel: (AnimationLevel) -> Unit,
    onRestartTutorial: () -> Unit,
    onConnectAniList: () -> Unit,
    onDisconnectAniList: () -> Unit,
    onToggleAniListSync: (Boolean) -> Unit,
    onToggleAniListFavoritesSync: (Boolean) -> Unit,
    onToggleAutoDownload: (Boolean) -> Unit,
    onToggleDownloadOnlyOnWifi: (Boolean) -> Unit,
    onTriggerChange: (Int) -> Unit,
    onBatchChange: (Int) -> Unit,
    onToggleSmartCleanup: (Boolean) -> Unit,
    onSmartCleanupKeepChange: (Int) -> Unit,
    onSelectReadingMode: (ReadingMode) -> Unit,
    onSelectSpreadPageMode: (SpreadPageMode) -> Unit,
    onSelectReaderPageSpacing: (Int) -> Unit,
    onToggleDoubleTapZoom: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleReaderBrightness: (Boolean) -> Unit,
    onToggleShowHomeTab: (Boolean) -> Unit,
    onSetSourceEnabled: (String, Boolean) -> Unit,
    onToggleParentalControl: (Boolean) -> Unit,
    onRequestChangeParentalPin: () -> Unit,
    onToggleParentalBiometric: (Boolean) -> Unit,
    onToggleParentalFilteredSearch: (Boolean) -> Unit,
    onToggleHideAdultContent: (Boolean) -> Unit,
    onToggleLabs: (Boolean) -> Unit,
    onToggleDownloadDevUpdates: (Boolean) -> Unit,
    onToggleAllowLandscapeRotation: (Boolean) -> Unit,
    onToggleFavoriteNotifications: (Boolean) -> Unit,
    onOpenStorageManager: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenReportProblem: () -> Unit,
    appVersion: String,
    onOpenChangelog: () -> Unit,
) {
    // Fonti ferme (manutenzione da `sources.json`) o che non rispondono: servono sia al
    // riepilogo in radice sia all'avviso per riga. L'ora si legge una volta per composizione:
    // serve solo a dire "da quanto", non è un orologio.
    val resources = LocalResources.current
    val unreachable = remember(sourceHealth, resources) {
        sourceUnreachableLabels(sourceHealth, System.currentTimeMillis(), resources)
    }
    val maintenance = remember { RemoteSourceConfig.current.maintenance }
    val sourceWarning = { id: String ->
        maintenance[id]?.let { "In manutenzione: $it" } ?: unreachable[id]
    }

    val highlightTarget = remember(highlight) { highlight?.let { SettingsHighlight(it, onHighlightShown) } }
    CompositionLocalProvider(LocalSettingsHighlight provides highlightTarget) {
    SettingsPage(padding) {
        when (category) {
            null -> SettingsRoot(
                settings = settings,
                sourceIssues = MangaSourceCatalog.descriptors
                    .filter { it.id !in settings.disabledSourceIds && sourceWarning(it.id) != null }
                    .map { it.displayName to (it.id in maintenance) },
                aniListViewerName = aniListViewerName,
                isAniListConnecting = isAniListConnecting,
                downloadedSeriesCount = downloadedSeriesCount,
                appVersion = appVersion,
                onOpenCategory = onOpenCategory,
            )

            SettingsCategory.APPEARANCE -> SettingsCard {
                choiceItem(
                    title = "Tema",
                    options = listOf(ThemeMode.AUTO, ThemeMode.LIGHT, ThemeMode.DARK),
                    selected = settings.themeMode,
                    label = { stringResource(it.labelRes) },
                    icon = { mode ->
                        when (mode) {
                            ThemeMode.AUTO -> Icons.Default.BrightnessAuto
                            ThemeMode.LIGHT -> Icons.Default.LightMode
                            ThemeMode.DARK -> Icons.Default.DarkMode
                        }
                    },
                    onSelect = onSelectThemeMode,
                )
                // Il tema li usa solo da Android 12: prima l'interruttore non farebbe nulla.
                if (DynamicColorSupported) {
                    switchItem(
                        title = "Colori dinamici",
                        description = "Usa i colori dello sfondo del telefono",
                        checked = settings.useDynamicColor,
                        onCheckedChange = onToggleDynamicColor,
                    )
                }
                choiceItem(
                    title = "Dimensione delle card",
                    options = CardDensity.entries,
                    selected = settings.cardDensity,
                    label = { stringResource(it.labelRes) },
                    onSelect = onSelectCardDensity,
                )
                choiceItem(
                    title = "Animazioni",
                    options = AnimationLevel.entries,
                    selected = settings.animationLevel,
                    label = { stringResource(it.labelRes) },
                    onSelect = onSelectAnimationLevel,
                    footer = when (settings.animationLevel) {
                        AnimationLevel.FULL -> "Se su Android hai attivato \"Rimuovi animazioni\", vale quella."
                        AnimationLevel.REDUCED -> "Movimenti senza rimbalzo, capitoli e immagini senza scivolamenti né dissolvenze."
                        AnimationLevel.NONE -> "Tutto istantaneo: tab, capitoli e menu cambiano di colpo, i caricamenti restano fermi."
                    },
                )
                switchItem(
                    title = "Mostra la tab Home",
                    checked = settings.showHomeTab,
                    onCheckedChange = onToggleShowHomeTab,
                )
                readingWidgetItem()
            }

            SettingsCategory.READING -> SettingsCard {
                choiceItem(
                    title = "Modalità di lettura",
                    options = ReadingMode.entries,
                    selected = settings.readingMode,
                    label = { stringResource(it.shortLabelRes) },
                    onSelect = onSelectReadingMode,
                    footer = "Vale per i nuovi manga. Nel lettore la cambi per la singola serie.",
                )
                // Subito sotto la modalità perché è da quella che dipende l'ordine delle due
                // metà: nella modalità occidentale si legge prima la sinistra, altrove la destra.
                choiceItem(
                    title = "Pagine doppie",
                    options = SpreadPageMode.entries,
                    selected = settings.spreadPageMode,
                    label = { stringResource(it.shortLabelRes) },
                    onSelect = onSelectSpreadPageMode,
                    footer = when (settings.spreadPageMode) {
                        SpreadPageMode.FIT ->
                            "Le facciate affiancate restano in un'unica immagine, rimpicciolita per starci."
                        SpreadPageMode.SPLIT ->
                            "Le facciate affiancate diventano due pagine, nell'ordine di lettura giusto."
                        SpreadPageMode.ROTATE ->
                            "Le facciate affiancate vengono ruotate: si leggono girando il telefono, " +
                                "che resta bloccato in verticale."
                    },
                )
                choiceItem(
                    title = "Spazio tra le pagine",
                    options = PageSpacingLabels.keys.toList(),
                    selected = settings.readerPageSpacingDp,
                    label = { PageSpacingLabels.getValue(it) },
                    onSelect = onSelectReaderPageSpacing,
                )
                switchItem(
                    title = "Doppio tap per zoomare",
                    checked = settings.doubleTapZoomEnabled,
                    onCheckedChange = onToggleDoubleTapZoom,
                )
                switchItem(
                    title = "Luminosità lettore",
                    description = "Mostra nel lettore lo slider per scurire le pagine",
                    checked = settings.readerBrightnessEnabled,
                    onCheckedChange = onToggleReaderBrightness,
                )
                switchItem(
                    title = "Mantieni schermo acceso",
                    checked = settings.keepScreenOnEnabled,
                    onCheckedChange = onToggleKeepScreenOn,
                )
                switchItem(
                    title = "Rotazione schermo",
                    description = "Permetti la rotazione in orizzontale",
                    checked = settings.allowLandscapeRotation,
                    onCheckedChange = onToggleAllowLandscapeRotation,
                )
            }

            // Le righe dipendenti restano visibili (spente) invece di sparire: la pagina non
            // salta e si vede cosa si sblocca accendendo l'interruttore sopra.
            SettingsCategory.DOWNLOADS -> SettingsCard {
                switchItem(
                    title = "Scarica solo in Wi-Fi",
                    description = "Con i dati mobili i nuovi download restano in coda finché non trovi una rete Wi-Fi",
                    checked = settings.downloadOnlyOnWifi,
                    onCheckedChange = onToggleDownloadOnlyOnWifi,
                )
                switchItem(
                    title = "Auto-download",
                    description = "Scarica i nuovi capitoli quando ti avvicini alla fine",
                    checked = settings.autoDownloadEnabled,
                    onCheckedChange = onToggleAutoDownload,
                )
                stepperItem(
                    title = "Scarica quando ne mancano",
                    value = settings.autoDownloadTriggerChapters,
                    onValueChange = onTriggerChange,
                    min = 1,
                    enabled = settings.autoDownloadEnabled,
                )
                stepperItem(
                    title = "Capitoli per volta",
                    value = settings.autoDownloadBatchSize,
                    onValueChange = onBatchChange,
                    min = 1,
                    enabled = settings.autoDownloadEnabled,
                )
                switchItem(
                    title = "Pulizia intelligente",
                    description = "Elimina i capitoli letti, tenendone solo alcuni prima di quello in lettura",
                    checked = settings.smartCleanupEnabled,
                    onCheckedChange = onToggleSmartCleanup,
                )
                stepperItem(
                    title = "Capitoli letti da tenere",
                    value = settings.smartCleanupKeepPreviousChapters,
                    onValueChange = onSmartCleanupKeepChange,
                    min = 0,
                    enabled = settings.smartCleanupEnabled,
                )
                navItem(
                    title = "Gestisci memoria",
                    description = "${seriesCountLabel(downloadedSeriesCount)} · vedi e libera spazio",
                    onClick = onOpenStorageManager,
                )
            }

            // Una fonte che non risponde resta **accesa** e mostra un avviso: l'app la salta da
            // sola finché è giù e la riprende quando torna. Spegnerla al posto dell'utente
            // significherebbe lasciargliela spenta anche dopo, senza che nessuno glielo dica.
            SettingsCategory.SOURCES -> SettingsCard {
                MangaSourceCatalog.descriptors.forEach { descriptor ->
                    switchItem(
                        title = descriptor.displayName,
                        description = "Lingua: ${descriptor.language.displayName}",
                        warning = sourceWarning(descriptor.id),
                        checked = descriptor.id !in settings.disabledSourceIds,
                        onCheckedChange = { enabled -> onSetSourceEnabled(descriptor.id, enabled) },
                    )
                }
            }

            SettingsCategory.ACCOUNT -> SettingsCard {
                aniListAccountItem(
                    viewerName = aniListViewerName,
                    isConnecting = isAniListConnecting,
                    onConnect = onConnectAniList,
                    onDisconnect = onDisconnectAniList,
                )
                // Senza account le due righe non compaiono: valgono "sì" di default e, grigie
                // ma accese, sembrava che sincronizzassero qualcosa.
                if (aniListViewerName != null) {
                    switchItem(
                        title = "Sincronizza lettura",
                        description = "A fine capitolo aggiorna stato e progresso su AniList",
                        checked = settings.aniListSyncEnabled,
                        onCheckedChange = onToggleAniListSync,
                    )
                    switchItem(
                        title = "Sincronizza preferiti",
                        description = "Unisce i preferiti dell'app e di AniList, senza rimuovere nulla",
                        checked = settings.aniListFavoritesSyncEnabled,
                        onCheckedChange = onToggleAniListFavoritesSync,
                    )
                }
                switchItem(
                    title = "Notifiche preferiti",
                    description = "Avvisa quando esce un nuovo capitolo",
                    // Permesso revocato a posteriori dalle impostazioni di sistema: senza
                    // l'avviso il toggle ON sarebbe un fallimento silenzioso.
                    warning = if (settings.favoriteNewChapterNotificationsEnabled && !notificationsPermissionGranted) {
                        "Permesso notifiche disattivato: non riceverai avvisi. " +
                            "Riattivalo dalle impostazioni di sistema."
                    } else {
                        null
                    },
                    checked = settings.favoriteNewChapterNotificationsEnabled,
                    onCheckedChange = onToggleFavoriteNotifications,
                )
                navItem(
                    title = "Backup e ripristino",
                    description = "Esporta o importa preferiti e impostazioni in un file",
                    onClick = onOpenBackup,
                )
            }

            SettingsCategory.PRIVACY -> SettingsCard {
                val parental = settings.parentalControlEnabled
                // Col controllo genitori il filtro è imposto: la riga resta visibile (si
                // capisce che è attivo) ma non si tocca, si spegne solo col PIN.
                switchItem(
                    title = "Nascondi manga per adulti",
                    description = if (parental) {
                        "Sempre attivo con il controllo genitori"
                    } else {
                        "Nasconde i titoli per adulti ed ecchi, secondo le fonti e AniList"
                    },
                    checked = settings.hideAdultContent || parental,
                    onCheckedChange = onToggleHideAdultContent,
                    enabled = !parental,
                )
                switchItem(
                    title = "Controllo genitori",
                    description = "Blocca ricerca e contenuti per adulti con un PIN",
                    checked = parental,
                    onCheckedChange = onToggleParentalControl,
                )
                switchItem(
                    title = "Consenti la ricerca filtrata",
                    description = "Cerca si apre senza PIN, i titoli per adulti restano nascosti",
                    checked = parental && settings.parentalAllowFilteredSearch,
                    onCheckedChange = onToggleParentalFilteredSearch,
                    enabled = parental,
                )
                navItem(title = "Cambia PIN", onClick = onRequestChangeParentalPin, enabled = parental)
                if (isBiometricAvailable) {
                    // Il telefono accetta qualsiasi impronta registrata: su quello di un
                    // ragazzo c'è quasi sempre anche la sua.
                    switchItem(
                        title = "Sblocco biometrico",
                        description = "Usa l'impronta o il volto per sbloccare",
                        warning = "Attivalo solo se sul telefono ci sono unicamente le tue " +
                            "impronte e il tuo volto: il sistema accetta chiunque sia registrato.",
                        checked = settings.parentalBiometricEnabled,
                        onCheckedChange = onToggleParentalBiometric,
                        enabled = parental,
                    )
                }
            }

            SettingsCategory.LABS -> SettingsCard {
                val labs = settings.labsEnabled
                switchItem(
                    title = "Abilita funzioni sperimentali",
                    description = "Opzioni in fase di test, potrebbero non funzionare",
                    checked = labs,
                    onCheckedChange = onToggleLabs,
                )
                switchItem(
                    title = "Scarica aggiornamenti di sviluppo",
                    description = "Ricevi le versioni preview (dev) dell'app",
                    checked = settings.downloadDevUpdates,
                    onCheckedChange = onToggleDownloadDevUpdates,
                    enabled = labs,
                )
            }

            SettingsCategory.INFO -> SettingsCard {
                navItem(title = "Versione", description = "MangApp $appVersion", onClick = null)
                navItem(
                    title = "Novità",
                    description = "Scopri cosa è cambiato nelle ultime versioni",
                    onClick = onOpenChangelog,
                )
                navItem(
                    title = "Aiutaci a migliorare",
                    description = "Segnala un bug o proponi una funzionalità, con foto o vocale",
                    onClick = onOpenReportProblem,
                )
                navItem(title = "Rivedi il tutorial", onClick = onRestartTutorial)
            }
        }
    }
    }
}

/** Colonna scorrevole comune a radice e sotto-pagine. */
@Composable
private fun SettingsPage(padding: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

/**
 * Radice: ricerca in cima e le 8 categorie in tre gruppi (personalizzazione; contenuti e
 * account; il resto). Con una ricerca in corso le categorie lasciano il posto alle singole
 * voci che corrispondono, ognuna col nome della categoria che la contiene.
 */
@Composable
private fun SettingsRoot(
    settings: AppSettings,
    /** Fonti attive che non rispondono o sono in manutenzione: nome e "in manutenzione?". */
    sourceIssues: List<Pair<String, Boolean>>,
    aniListViewerName: String?,
    isAniListConnecting: Boolean,
    downloadedSeriesCount: Int,
    appVersion: String,
    onOpenCategory: (SettingsCategory, highlight: String?) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    SettingsSearchField(query = query, onQueryChange = { query = it })

    val trimmed = query.trim()
    if (trimmed.isNotEmpty()) {
        val results = settingsSearchIndex().filter { it.matches(trimmed) }
        if (results.isEmpty()) {
            Text(
                text = "Nessuna impostazione per \"$trimmed\"",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
            )
        } else {
            SettingsEntryGroup(
                results.map { result ->
                    SettingsEntry(
                        title = result.title,
                        summary = stringResource(result.category.titleRes),
                        icon = result.category.icon,
                        onClick = {
                            query = ""
                            onOpenCategory(result.category, result.target)
                        },
                    )
                },
            )
        }
        return
    }

    val resources = LocalResources.current
    val entry = { category: SettingsCategory, summary: String ->
        SettingsEntry(
            title = resources.getString(category.titleRes),
            summary = summary,
            icon = category.icon,
            onClick = { onOpenCategory(category, null) },
        )
    }
    val activeSources = MangaSourceCatalog.descriptors.count { it.id !in settings.disabledSourceIds }
    val totalSources = MangaSourceCatalog.descriptors.size

    SettingsEntryGroup(
        listOf(
            entry(
                SettingsCategory.APPEARANCE,
                "Tema ${settings.themeMode.summaryLabel} · card ${settings.cardDensity.summaryLabel}",
            ),
            entry(
                SettingsCategory.READING,
                "${stringResource(settings.readingMode.shortLabelRes)} · pagine doppie ${settings.spreadPageMode.summaryLabel}",
            ),
            entry(
                SettingsCategory.DOWNLOADS,
                "Auto-download ${onOff(settings.autoDownloadEnabled)} · " +
                    seriesCountLabel(downloadedSeriesCount, short = true),
            ),
        ),
    )
    SettingsEntryGroup(
        listOf(
            // Le notizie prima dei numeri: se una fonte è ferma, la riga dice quale.
            SettingsEntry(
                title = stringResource(SettingsCategory.SOURCES.titleRes),
                summary = when (sourceIssues.size) {
                    0 -> "$activeSources attive su $totalSources"
                    1 -> sourceIssues.single().let { (name, maintenance) ->
                        if (maintenance) "$name in manutenzione" else "$name non risponde"
                    }
                    else -> "${sourceIssues.size} fonti non disponibili"
                },
                icon = SettingsCategory.SOURCES.icon,
                isWarning = sourceIssues.isNotEmpty(),
                onClick = { onOpenCategory(SettingsCategory.SOURCES, null) },
            ),
            entry(
                SettingsCategory.ACCOUNT,
                when {
                    isAniListConnecting -> "Collegamento ad AniList…"
                    aniListViewerName != null -> "Connesso come $aniListViewerName"
                    else -> "AniList non collegato"
                },
            ),
            entry(
                SettingsCategory.PRIVACY,
                when {
                    settings.parentalControlEnabled -> "Controllo genitori attivo"
                    settings.hideAdultContent -> "Manga per adulti nascosti"
                    else -> "Controllo genitori spento"
                },
            ),
        ),
    )
    SettingsEntryGroup(
        listOf(
            entry(
                SettingsCategory.LABS,
                "Funzioni sperimentali ${onOffFem(settings.labsEnabled, plural = true)}",
            ),
            entry(SettingsCategory.INFO, "MangApp $appVersion"),
        ),
    )
}

private fun onOff(on: Boolean) = if (on) "attivo" else "spento"

private fun onOffFem(on: Boolean, plural: Boolean = false) = when {
    on && plural -> "attive"
    on -> "attiva"
    plural -> "spente"
    else -> "spenta"
}

private fun seriesCountLabel(count: Int, short: Boolean = false) = when {
    short -> "$count manga"
    count == 1 -> "1 manga scaricato"
    else -> "$count manga scaricati"
}

/** I colori dinamici esistono da Android 12: sotto, la voce non si mostra né si cerca. */
private val DynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

private val CardDensity.summaryLabel: String
    get() = when (this) {
        CardDensity.COMPACT -> "compatte"
        CardDensity.NORMAL -> "normali"
        CardDensity.LARGE -> "grandi"
    }

private val SpreadPageMode.summaryLabel: String
    get() = when (this) {
        SpreadPageMode.FIT -> "adattate"
        SpreadPageMode.SPLIT -> "divise"
        SpreadPageMode.ROTATE -> "ruotate"
    }

private val PageSpacingLabels = mapOf(
    0 to "Zero",
    4 to "Poco",
    DEFAULT_READER_PAGE_SPACING_DP to "Medio",
    16 to "Tanto",
)

private val ThemeMode.labelRes: Int
    get() = when (this) {
        ThemeMode.AUTO -> R.string.enum_theme_auto
        ThemeMode.LIGHT -> R.string.enum_theme_light
        ThemeMode.DARK -> R.string.enum_theme_dark
    }

private val ThemeMode.summaryLabel: String
    get() = when (this) {
        ThemeMode.AUTO -> "automatico"
        ThemeMode.LIGHT -> "chiaro"
        ThemeMode.DARK -> "scuro"
    }

private val SettingsCategory.icon
    get() = when (this) {
        SettingsCategory.APPEARANCE -> Icons.Default.Palette
        SettingsCategory.READING -> Icons.AutoMirrored.Filled.MenuBook
        SettingsCategory.DOWNLOADS -> Icons.Default.Download
        SettingsCategory.SOURCES -> Icons.Default.Language
        SettingsCategory.ACCOUNT -> Icons.Default.Sync
        SettingsCategory.PRIVACY -> Icons.Default.Lock
        SettingsCategory.LABS -> Icons.Default.Science
        SettingsCategory.INFO -> Icons.Default.Info
    }

/**
 * Una voce cercabile: titolo, parole in più che la descrivono, la categoria che la contiene e
 * la chiave della riga da evidenziare ([target], di norma il titolo stesso; `null` = nessuna).
 */
private class SearchItem(
    val title: String,
    val category: SettingsCategory,
    val keywords: String = "",
    val target: String? = title,
) {
    fun matches(query: String): Boolean =
        title.contains(query, ignoreCase = true) || keywords.contains(query, ignoreCase = true)
}

/**
 * Indice della ricerca: le voci di ogni sotto-pagina. Va tenuto allineato a mano quando si
 * aggiunge una voce (le pagine sono codice, non dati: non si possono enumerare).
 */
private fun settingsSearchIndex(): List<SearchItem> = buildList {
    add(SearchItem("Tema", SettingsCategory.APPEARANCE, "chiaro scuro dark"))
    if (DynamicColorSupported) add(SearchItem("Colori dinamici", SettingsCategory.APPEARANCE, "material you sfondo"))
    add(SearchItem("Dimensione delle card", SettingsCategory.APPEARANCE, "densità compatta grande"))
    add(SearchItem("Animazioni", SettingsCategory.APPEARANCE, "movimento rimbalzo"))
    add(SearchItem("Mostra la tab Home", SettingsCategory.APPEARANCE))
    add(SearchItem("Widget \"Continua a leggere\"", SettingsCategory.APPEARANCE, target = ReadingWidgetKey))
    add(SearchItem("Modalità di lettura", SettingsCategory.READING, "verticale pagine manga destra"))
    add(SearchItem("Pagine doppie", SettingsCategory.READING, "facciate dividi ruota"))
    add(SearchItem("Spazio tra le pagine", SettingsCategory.READING))
    add(SearchItem("Doppio tap per zoomare", SettingsCategory.READING, "zoom"))
    add(SearchItem("Luminosità lettore", SettingsCategory.READING, "scurisci oscura notte"))
    add(SearchItem("Mantieni schermo acceso", SettingsCategory.READING))
    add(SearchItem("Rotazione schermo", SettingsCategory.READING, "orizzontale landscape"))
    add(SearchItem("Scarica solo in Wi-Fi", SettingsCategory.DOWNLOADS, "dati mobili rete"))
    add(SearchItem("Auto-download", SettingsCategory.DOWNLOADS, "scarica automatico"))
    add(SearchItem("Pulizia intelligente", SettingsCategory.DOWNLOADS, "elimina capitoli letti"))
    add(SearchItem("Gestisci memoria", SettingsCategory.DOWNLOADS, "spazio storage"))
    add(SearchItem("Fonti", SettingsCategory.SOURCES, "siti", target = null))
    MangaSourceCatalog.descriptors.forEach { add(SearchItem(it.displayName, SettingsCategory.SOURCES, "fonte")) }
    add(SearchItem("Account AniList", SettingsCategory.ACCOUNT, "collega"))
    add(SearchItem("Sincronizza lettura", SettingsCategory.ACCOUNT, "anilist sync"))
    add(SearchItem("Sincronizza preferiti", SettingsCategory.ACCOUNT, "anilist sync"))
    add(SearchItem("Notifiche preferiti", SettingsCategory.ACCOUNT, "nuovi capitoli avvisi"))
    add(SearchItem("Backup e ripristino", SettingsCategory.ACCOUNT, "esporta importa"))
    add(SearchItem("Nascondi manga per adulti", SettingsCategory.PRIVACY, "ecchi"))
    add(SearchItem("Controllo genitori", SettingsCategory.PRIVACY, "parental pin"))
    add(SearchItem("Consenti la ricerca filtrata", SettingsCategory.PRIVACY, "cerca senza pin parental"))
    add(SearchItem("Cambia PIN", SettingsCategory.PRIVACY))
    add(SearchItem("Sblocco biometrico", SettingsCategory.PRIVACY, "impronta volto"))
    add(SearchItem("Funzioni sperimentali", SettingsCategory.LABS, "labs", target = "Abilita funzioni sperimentali"))
    add(SearchItem("Aggiornamenti di sviluppo", SettingsCategory.LABS, "preview dev", target = "Scarica aggiornamenti di sviluppo"))
    add(SearchItem("Versione", SettingsCategory.INFO))
    add(SearchItem("Novità", SettingsCategory.INFO, "changelog"))
    add(SearchItem("Aiutaci a migliorare", SettingsCategory.INFO, "segnala bug feedback"))
    add(SearchItem("Rivedi il tutorial", SettingsCategory.INFO))
}
