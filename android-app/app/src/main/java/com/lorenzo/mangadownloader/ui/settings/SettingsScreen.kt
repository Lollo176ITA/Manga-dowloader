package com.lorenzo.mangadownloader.ui.settings

import android.content.res.Resources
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.AppLanguage
import com.lorenzo.mangadownloader.app.AppSettings
import com.lorenzo.mangadownloader.app.DEFAULT_READER_PAGE_SPACING_DP
import com.lorenzo.mangadownloader.app.SettingsCategory
import com.lorenzo.mangadownloader.app.canChooseAppLanguage
import com.lorenzo.mangadownloader.app.currentAppLanguage
import com.lorenzo.mangadownloader.app.readableRemoteMessage
import com.lorenzo.mangadownloader.app.setAppLanguage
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
    onToggleCrashReports: (Boolean) -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onToggleLabs: (Boolean) -> Unit,
    onToggleDownloadDevUpdates: (Boolean) -> Unit,
    onToggleAllowLandscapeRotation: (Boolean) -> Unit,
    onToggleFavoriteNotifications: (Boolean) -> Unit,
    onOpenStorageManager: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenReportProblem: () -> Unit,
    appVersion: String,
    onOpenChangelog: () -> Unit,
    onOpenGuide: () -> Unit,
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
        maintenance[id]?.let { message ->
            readableRemoteMessage(message, resources)
                ?.let { resources.getString(R.string.settings_source_maintenance_warning, it) }
                ?: resources.getString(R.string.error_maintenance)
        } ?: unreachable[id]
    }

    // La lingua salvata vive nel sistema (Android 13+): la copia locale tiene il segmento
    // aggiornato anche quando il cambio non ricrea l'activity.
    val context = LocalContext.current
    var appLanguage by remember(context) {
        mutableStateOf(if (canChooseAppLanguage()) currentAppLanguage(context) else AppLanguage.SYSTEM)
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
                    title = resources.getString(R.string.settings_theme),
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
                if (canChooseAppLanguage()) {
                    choiceItem(
                        title = resources.getString(R.string.settings_language),
                        options = AppLanguage.entries,
                        selected = appLanguage,
                        label = { stringResource(it.optionRes) },
                        onSelect = { language ->
                            appLanguage = language
                            setAppLanguage(context, language)
                        },
                    )
                }
                // Il tema li usa solo da Android 12: prima l'interruttore non farebbe nulla.
                if (DynamicColorSupported) {
                    switchItem(
                        title = resources.getString(R.string.settings_dynamic_color),
                        description = resources.getString(R.string.settings_dynamic_color_desc),
                        checked = settings.useDynamicColor,
                        onCheckedChange = onToggleDynamicColor,
                    )
                }
                choiceItem(
                    title = resources.getString(R.string.settings_card_density),
                    options = CardDensity.entries,
                    selected = settings.cardDensity,
                    label = { stringResource(it.labelRes) },
                    onSelect = onSelectCardDensity,
                )
                choiceItem(
                    title = resources.getString(R.string.settings_animations),
                    options = AnimationLevel.entries,
                    selected = settings.animationLevel,
                    label = { stringResource(it.labelRes) },
                    onSelect = onSelectAnimationLevel,
                    footer = when (settings.animationLevel) {
                        AnimationLevel.FULL -> resources.getString(R.string.settings_animations_full_footer)
                        AnimationLevel.REDUCED -> resources.getString(R.string.settings_animations_reduced_footer)
                        AnimationLevel.NONE -> resources.getString(R.string.settings_animations_none_footer)
                    },
                )
                switchItem(
                    title = resources.getString(R.string.settings_show_home_tab),
                    checked = settings.showHomeTab,
                    onCheckedChange = onToggleShowHomeTab,
                )
                readingWidgetItem()
            }

            SettingsCategory.READING -> SettingsCard {
                choiceItem(
                    title = resources.getString(R.string.settings_reading_mode),
                    options = ReadingMode.entries,
                    selected = settings.readingMode,
                    label = { stringResource(it.shortLabelRes) },
                    onSelect = onSelectReadingMode,
                    footer = resources.getString(R.string.settings_reading_mode_footer),
                )
                // Subito sotto la modalità perché è da quella che dipende l'ordine delle due
                // metà: nella modalità occidentale si legge prima la sinistra, altrove la destra.
                choiceItem(
                    title = resources.getString(R.string.settings_double_pages),
                    options = SpreadPageMode.entries,
                    selected = settings.spreadPageMode,
                    label = { stringResource(it.shortLabelRes) },
                    onSelect = onSelectSpreadPageMode,
                    footer = when (settings.spreadPageMode) {
                        SpreadPageMode.FIT -> resources.getString(R.string.settings_spread_fit_footer)
                        SpreadPageMode.SPLIT -> resources.getString(R.string.settings_spread_split_footer)
                        SpreadPageMode.ROTATE -> resources.getString(R.string.settings_spread_rotate_footer)
                    },
                )
                choiceItem(
                    title = resources.getString(R.string.settings_page_spacing),
                    options = PageSpacingLabels.keys.toList(),
                    selected = settings.readerPageSpacingDp,
                    label = { stringResource(PageSpacingLabels.getValue(it)) },
                    onSelect = onSelectReaderPageSpacing,
                )
                switchItem(
                    title = resources.getString(R.string.settings_double_tap_zoom),
                    checked = settings.doubleTapZoomEnabled,
                    onCheckedChange = onToggleDoubleTapZoom,
                )
                switchItem(
                    title = resources.getString(R.string.settings_reader_brightness),
                    description = resources.getString(R.string.settings_reader_brightness_desc),
                    checked = settings.readerBrightnessEnabled,
                    onCheckedChange = onToggleReaderBrightness,
                )
                switchItem(
                    title = resources.getString(R.string.settings_keep_screen_on),
                    checked = settings.keepScreenOnEnabled,
                    onCheckedChange = onToggleKeepScreenOn,
                )
                switchItem(
                    title = resources.getString(R.string.settings_screen_rotation),
                    description = resources.getString(R.string.settings_screen_rotation_desc),
                    checked = settings.allowLandscapeRotation,
                    onCheckedChange = onToggleAllowLandscapeRotation,
                )
            }

            // Le righe dipendenti restano visibili (spente) invece di sparire: la pagina non
            // salta e si vede cosa si sblocca accendendo l'interruttore sopra.
            SettingsCategory.DOWNLOADS -> SettingsCard {
                switchItem(
                    title = resources.getString(R.string.settings_wifi_only),
                    description = resources.getString(R.string.settings_wifi_only_desc),
                    checked = settings.downloadOnlyOnWifi,
                    onCheckedChange = onToggleDownloadOnlyOnWifi,
                )
                switchItem(
                    title = resources.getString(R.string.settings_auto_download),
                    description = resources.getString(R.string.settings_auto_download_desc),
                    checked = settings.autoDownloadEnabled,
                    onCheckedChange = onToggleAutoDownload,
                )
                stepperItem(
                    title = resources.getString(R.string.settings_auto_download_trigger),
                    value = settings.autoDownloadTriggerChapters,
                    onValueChange = onTriggerChange,
                    min = 1,
                    enabled = settings.autoDownloadEnabled,
                )
                stepperItem(
                    title = resources.getString(R.string.settings_auto_download_batch),
                    value = settings.autoDownloadBatchSize,
                    onValueChange = onBatchChange,
                    min = 1,
                    enabled = settings.autoDownloadEnabled,
                )
                switchItem(
                    title = resources.getString(R.string.settings_smart_cleanup),
                    description = resources.getString(R.string.settings_smart_cleanup_desc),
                    checked = settings.smartCleanupEnabled,
                    onCheckedChange = onToggleSmartCleanup,
                )
                stepperItem(
                    title = resources.getString(R.string.settings_smart_cleanup_keep),
                    value = settings.smartCleanupKeepPreviousChapters,
                    onValueChange = onSmartCleanupKeepChange,
                    min = 0,
                    enabled = settings.smartCleanupEnabled,
                )
                navItem(
                    title = resources.getString(R.string.settings_manage_storage),
                    description = resources.getString(
                        R.string.settings_manage_storage_desc,
                        resources.getQuantityString(
                            R.plurals.settings_downloaded_manga,
                            downloadedSeriesCount,
                            downloadedSeriesCount,
                        ),
                    ),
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
                        description = resources.getString(R.string.settings_source_language, descriptor.language.displayName),
                        warning = sourceWarning(descriptor.id),
                        checked = descriptor.id !in settings.disabledSourceIds,
                        onCheckedChange = { enabled -> onSetSourceEnabled(descriptor.id, enabled) },
                    )
                }
            }

            SettingsCategory.ACCOUNT -> SettingsCard {
                aniListAccountItem(
                    title = resources.getString(R.string.settings_anilist_account),
                    viewerName = aniListViewerName,
                    isConnecting = isAniListConnecting,
                    onConnect = onConnectAniList,
                    onDisconnect = onDisconnectAniList,
                )
                // Senza account le due righe non compaiono: valgono "sì" di default e, grigie
                // ma accese, sembrava che sincronizzassero qualcosa.
                if (aniListViewerName != null) {
                    switchItem(
                        title = resources.getString(R.string.settings_anilist_sync_reading),
                        description = resources.getString(R.string.settings_anilist_sync_reading_desc),
                        checked = settings.aniListSyncEnabled,
                        onCheckedChange = onToggleAniListSync,
                    )
                    switchItem(
                        title = resources.getString(R.string.settings_anilist_sync_favorites),
                        description = resources.getString(R.string.settings_anilist_sync_favorites_desc),
                        checked = settings.aniListFavoritesSyncEnabled,
                        onCheckedChange = onToggleAniListFavoritesSync,
                    )
                }
                switchItem(
                    title = resources.getString(R.string.settings_favorite_notifications),
                    description = resources.getString(R.string.settings_favorite_notifications_desc),
                    // Permesso revocato a posteriori dalle impostazioni di sistema: senza
                    // l'avviso il toggle ON sarebbe un fallimento silenzioso.
                    warning = if (settings.favoriteNewChapterNotificationsEnabled && !notificationsPermissionGranted) {
                        resources.getString(R.string.settings_favorite_notifications_warning)
                    } else {
                        null
                    },
                    checked = settings.favoriteNewChapterNotificationsEnabled,
                    onCheckedChange = onToggleFavoriteNotifications,
                )
                navItem(
                    title = resources.getString(R.string.settings_backup_restore),
                    description = resources.getString(R.string.settings_backup_restore_desc),
                    onClick = onOpenBackup,
                )
            }

            SettingsCategory.PRIVACY -> SettingsCard {
                val parental = settings.parentalControlEnabled
                // Col controllo genitori il filtro è imposto: la riga resta visibile (si
                // capisce che è attivo) ma non si tocca, si spegne solo col PIN.
                switchItem(
                    title = resources.getString(R.string.settings_hide_adult),
                    description = if (parental) {
                        resources.getString(R.string.settings_hide_adult_forced_desc)
                    } else {
                        resources.getString(R.string.settings_hide_adult_desc)
                    },
                    checked = settings.hideAdultContent || parental,
                    onCheckedChange = onToggleHideAdultContent,
                    enabled = !parental,
                )
                switchItem(
                    title = resources.getString(R.string.settings_parental_control),
                    description = resources.getString(R.string.settings_parental_control_desc),
                    checked = parental,
                    onCheckedChange = onToggleParentalControl,
                )
                switchItem(
                    title = resources.getString(R.string.settings_filtered_search),
                    description = resources.getString(R.string.settings_filtered_search_desc),
                    checked = parental && settings.parentalAllowFilteredSearch,
                    onCheckedChange = onToggleParentalFilteredSearch,
                    enabled = parental,
                )
                navItem(title = resources.getString(R.string.settings_change_pin), onClick = onRequestChangeParentalPin, enabled = parental)
                if (isBiometricAvailable) {
                    // Il telefono accetta qualsiasi impronta registrata: su quello di un
                    // ragazzo c'è quasi sempre anche la sua.
                    switchItem(
                        title = resources.getString(R.string.settings_biometric),
                        description = resources.getString(R.string.settings_biometric_desc),
                        warning = resources.getString(R.string.settings_biometric_warning),
                        checked = settings.parentalBiometricEnabled,
                        onCheckedChange = onToggleParentalBiometric,
                        enabled = parental,
                    )
                }
                switchItem(
                    title = resources.getString(R.string.settings_crash_reports),
                    description = resources.getString(R.string.settings_crash_reports_desc),
                    checked = settings.crashReportsEnabled == true,
                    onCheckedChange = onToggleCrashReports,
                )
                navItem(
                    title = resources.getString(R.string.settings_privacy_policy),
                    description = resources.getString(R.string.settings_privacy_policy_desc),
                    onClick = onOpenPrivacyPolicy,
                )
            }

            SettingsCategory.LABS -> SettingsCard {
                val labs = settings.labsEnabled
                switchItem(
                    title = resources.getString(R.string.settings_enable_labs),
                    description = resources.getString(R.string.settings_enable_labs_desc),
                    checked = labs,
                    onCheckedChange = onToggleLabs,
                )
                switchItem(
                    title = resources.getString(R.string.settings_dev_updates),
                    description = resources.getString(R.string.settings_dev_updates_desc),
                    checked = settings.downloadDevUpdates,
                    onCheckedChange = onToggleDownloadDevUpdates,
                    enabled = labs,
                )
            }

            SettingsCategory.INFO -> SettingsCard {
                navItem(title = resources.getString(R.string.settings_version), description = "MangApp $appVersion", onClick = null)
                navItem(
                    title = resources.getString(R.string.settings_guide),
                    description = resources.getString(R.string.settings_guide_desc),
                    onClick = onOpenGuide,
                )
                navItem(
                    title = resources.getString(R.string.settings_changelog),
                    description = resources.getString(R.string.settings_changelog_desc),
                    onClick = onOpenChangelog,
                )
                navItem(
                    title = resources.getString(R.string.settings_report),
                    description = resources.getString(R.string.settings_report_desc),
                    onClick = onOpenReportProblem,
                )
                navItem(title = resources.getString(R.string.settings_restart_tutorial), onClick = onRestartTutorial)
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
    val resources = LocalResources.current
    var query by rememberSaveable { mutableStateOf("") }
    SettingsSearchField(query = query, onQueryChange = { query = it })

    val trimmed = query.trim()
    if (trimmed.isNotEmpty()) {
        val results = settingsSearchIndex(resources).filter { it.matches(trimmed) }
        if (results.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_search_empty, trimmed),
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
                stringResource(
                    R.string.settings_summary_join,
                    stringResource(settings.themeMode.summaryRes),
                    stringResource(settings.cardDensity.summaryRes),
                ),
            ),
            entry(
                SettingsCategory.READING,
                stringResource(
                    R.string.settings_summary_join,
                    stringResource(settings.readingMode.shortLabelRes),
                    stringResource(settings.spreadPageMode.summaryRes),
                ),
            ),
            entry(
                SettingsCategory.DOWNLOADS,
                stringResource(
                    R.string.settings_summary_join,
                    stringResource(
                        if (settings.autoDownloadEnabled) {
                            R.string.settings_summary_auto_download_on
                        } else {
                            R.string.settings_summary_auto_download_off
                        },
                    ),
                    stringResource(R.string.settings_manga_count, downloadedSeriesCount),
                ),
            ),
        ),
    )
    SettingsEntryGroup(
        listOf(
            // Le notizie prima dei numeri: se una fonte è ferma, la riga dice quale.
            SettingsEntry(
                title = stringResource(SettingsCategory.SOURCES.titleRes),
                summary = when (sourceIssues.size) {
                    0 -> stringResource(R.string.settings_summary_sources_active, activeSources, totalSources)
                    1 -> sourceIssues.single().let { (name, maintenance) ->
                        stringResource(
                            if (maintenance) {
                                R.string.settings_summary_source_maintenance
                            } else {
                                R.string.settings_summary_source_down
                            },
                            name,
                        )
                    }
                    else -> pluralStringResource(
                        R.plurals.settings_summary_sources_unavailable,
                        sourceIssues.size,
                        sourceIssues.size,
                    )
                },
                icon = SettingsCategory.SOURCES.icon,
                isWarning = sourceIssues.isNotEmpty(),
                onClick = { onOpenCategory(SettingsCategory.SOURCES, null) },
            ),
            entry(
                SettingsCategory.ACCOUNT,
                when {
                    isAniListConnecting -> stringResource(R.string.settings_summary_anilist_connecting)
                    aniListViewerName != null -> stringResource(R.string.settings_connected_as, aniListViewerName)
                    else -> stringResource(R.string.settings_summary_anilist_disconnected)
                },
            ),
            entry(
                SettingsCategory.PRIVACY,
                when {
                    settings.parentalControlEnabled -> stringResource(R.string.settings_summary_parental_on)
                    settings.hideAdultContent -> stringResource(R.string.settings_summary_adult_hidden)
                    else -> stringResource(R.string.settings_summary_parental_off)
                },
            ),
        ),
    )
    SettingsEntryGroup(
        listOf(
            entry(
                SettingsCategory.LABS,
                stringResource(
                    if (settings.labsEnabled) R.string.settings_summary_labs_on else R.string.settings_summary_labs_off,
                ),
            ),
            entry(SettingsCategory.INFO, "MangApp $appVersion"),
        ),
    )
}

/** I colori dinamici esistono da Android 12: sotto, la voce non si mostra né si cerca. */
private val DynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

private val CardDensity.summaryRes: Int
    get() = when (this) {
        CardDensity.COMPACT -> R.string.settings_summary_cards_compact
        CardDensity.NORMAL -> R.string.settings_summary_cards_normal
        CardDensity.LARGE -> R.string.settings_summary_cards_large
    }

private val SpreadPageMode.summaryRes: Int
    get() = when (this) {
        SpreadPageMode.FIT -> R.string.settings_summary_spreads_fit
        SpreadPageMode.SPLIT -> R.string.settings_summary_spreads_split
        SpreadPageMode.ROTATE -> R.string.settings_summary_spreads_rotate
    }

private val PageSpacingLabels = mapOf(
    0 to R.string.settings_page_spacing_zero,
    4 to R.string.settings_page_spacing_small,
    DEFAULT_READER_PAGE_SPACING_DP to R.string.settings_page_spacing_medium,
    16 to R.string.settings_page_spacing_large,
)

private val AppLanguage.optionRes: Int
    get() = when (this) {
        AppLanguage.SYSTEM -> R.string.settings_language_system
        AppLanguage.ITALIAN -> R.string.settings_language_italian
        AppLanguage.ENGLISH -> R.string.settings_language_english
    }

private val ThemeMode.labelRes: Int
    get() = when (this) {
        ThemeMode.AUTO -> R.string.enum_theme_auto
        ThemeMode.LIGHT -> R.string.enum_theme_light
        ThemeMode.DARK -> R.string.enum_theme_dark
    }

private val ThemeMode.summaryRes: Int
    get() = when (this) {
        ThemeMode.AUTO -> R.string.settings_summary_theme_auto
        ThemeMode.LIGHT -> R.string.settings_summary_theme_light
        ThemeMode.DARK -> R.string.settings_summary_theme_dark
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
private fun settingsSearchIndex(resources: Resources): List<SearchItem> = buildList {
    add(
        SearchItem(
            resources.getString(R.string.settings_theme),
            SettingsCategory.APPEARANCE,
            resources.getString(R.string.settings_keywords_theme),
        ),
    )
    if (canChooseAppLanguage()) {
        add(
            SearchItem(
                resources.getString(R.string.settings_language),
                SettingsCategory.APPEARANCE,
                resources.getString(R.string.settings_keywords_language),
            ),
        )
    }
    if (DynamicColorSupported) {
        add(
            SearchItem(
                resources.getString(R.string.settings_dynamic_color),
                SettingsCategory.APPEARANCE,
                resources.getString(R.string.settings_keywords_dynamic_color),
            ),
        )
    }
    add(
        SearchItem(
            resources.getString(R.string.settings_card_density),
            SettingsCategory.APPEARANCE,
            resources.getString(R.string.settings_keywords_card_density),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_animations),
            SettingsCategory.APPEARANCE,
            resources.getString(R.string.settings_keywords_animations),
        ),
    )
    add(SearchItem(resources.getString(R.string.settings_show_home_tab), SettingsCategory.APPEARANCE))
    add(
        SearchItem(
            resources.getString(R.string.settings_widget_title),
            SettingsCategory.APPEARANCE,
            target = ReadingWidgetKey,
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_reading_mode),
            SettingsCategory.READING,
            resources.getString(R.string.settings_keywords_reading_mode),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_double_pages),
            SettingsCategory.READING,
            resources.getString(R.string.settings_keywords_double_pages),
        ),
    )
    add(SearchItem(resources.getString(R.string.settings_page_spacing), SettingsCategory.READING))
    add(
        SearchItem(
            resources.getString(R.string.settings_double_tap_zoom),
            SettingsCategory.READING,
            resources.getString(R.string.settings_keywords_double_tap_zoom),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_reader_brightness),
            SettingsCategory.READING,
            resources.getString(R.string.settings_keywords_reader_brightness),
        ),
    )
    add(SearchItem(resources.getString(R.string.settings_keep_screen_on), SettingsCategory.READING))
    add(
        SearchItem(
            resources.getString(R.string.settings_screen_rotation),
            SettingsCategory.READING,
            resources.getString(R.string.settings_keywords_screen_rotation),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_wifi_only),
            SettingsCategory.DOWNLOADS,
            resources.getString(R.string.settings_keywords_wifi_only),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_auto_download),
            SettingsCategory.DOWNLOADS,
            resources.getString(R.string.settings_keywords_auto_download),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_smart_cleanup),
            SettingsCategory.DOWNLOADS,
            resources.getString(R.string.settings_keywords_smart_cleanup),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_manage_storage),
            SettingsCategory.DOWNLOADS,
            resources.getString(R.string.settings_keywords_manage_storage),
        ),
    )
    add(
        SearchItem(
            resources.getString(SettingsCategory.SOURCES.titleRes),
            SettingsCategory.SOURCES,
            resources.getString(R.string.settings_keywords_sources),
            target = null,
        ),
    )
    val sourceKeywords = resources.getString(R.string.settings_keywords_source_item)
    MangaSourceCatalog.descriptors.forEach {
        add(SearchItem(it.displayName, SettingsCategory.SOURCES, sourceKeywords))
    }
    add(
        SearchItem(
            resources.getString(R.string.settings_anilist_account),
            SettingsCategory.ACCOUNT,
            resources.getString(R.string.settings_keywords_anilist_account),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_anilist_sync_reading),
            SettingsCategory.ACCOUNT,
            resources.getString(R.string.settings_keywords_anilist_sync),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_anilist_sync_favorites),
            SettingsCategory.ACCOUNT,
            resources.getString(R.string.settings_keywords_anilist_sync),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_favorite_notifications),
            SettingsCategory.ACCOUNT,
            resources.getString(R.string.settings_keywords_favorite_notifications),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_backup_restore),
            SettingsCategory.ACCOUNT,
            resources.getString(R.string.settings_keywords_backup_restore),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_hide_adult),
            SettingsCategory.PRIVACY,
            resources.getString(R.string.settings_keywords_hide_adult),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_parental_control),
            SettingsCategory.PRIVACY,
            resources.getString(R.string.settings_keywords_parental_control),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_filtered_search),
            SettingsCategory.PRIVACY,
            resources.getString(R.string.settings_keywords_filtered_search),
        ),
    )
    add(SearchItem(resources.getString(R.string.settings_change_pin), SettingsCategory.PRIVACY))
    add(
        SearchItem(
            resources.getString(R.string.settings_biometric),
            SettingsCategory.PRIVACY,
            resources.getString(R.string.settings_keywords_biometric),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_crash_reports),
            SettingsCategory.PRIVACY,
            resources.getString(R.string.settings_keywords_crash_reports),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_privacy_policy),
            SettingsCategory.PRIVACY,
            resources.getString(R.string.settings_keywords_privacy_policy),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_search_labs),
            SettingsCategory.LABS,
            resources.getString(R.string.settings_keywords_labs),
            target = resources.getString(R.string.settings_enable_labs),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_search_dev_updates),
            SettingsCategory.LABS,
            resources.getString(R.string.settings_keywords_dev_updates),
            target = resources.getString(R.string.settings_dev_updates),
        ),
    )
    add(SearchItem(resources.getString(R.string.settings_version), SettingsCategory.INFO))
    add(
        SearchItem(
            resources.getString(R.string.settings_guide),
            SettingsCategory.INFO,
            resources.getString(R.string.settings_keywords_guide),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_changelog),
            SettingsCategory.INFO,
            resources.getString(R.string.settings_keywords_changelog),
        ),
    )
    add(
        SearchItem(
            resources.getString(R.string.settings_report),
            SettingsCategory.INFO,
            resources.getString(R.string.settings_keywords_report),
        ),
    )
    add(SearchItem(resources.getString(R.string.settings_restart_tutorial), SettingsCategory.INFO))
}
