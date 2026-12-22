package com.lorenzo.mangadownloader.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardDoubleArrowDown
import androidx.compose.material.icons.filled.KeyboardDoubleArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.SourceOptionUi
import com.lorenzo.mangadownloader.data.anilist.AniListTracking
import com.lorenzo.mangadownloader.data.library.DownloadStorage
import com.lorenzo.mangadownloader.data.model.ChapterEntry
import com.lorenzo.mangadownloader.data.model.MangaDetails
import com.lorenzo.mangadownloader.data.model.MangaPublicationStatus
import com.lorenzo.mangadownloader.data.model.displayLabel
import com.lorenzo.mangadownloader.data.sources.MangaSourceCatalog
import com.lorenzo.mangadownloader.domain.plainSynopsis
import com.lorenzo.mangadownloader.domain.reading.chapterCountLabel
import com.lorenzo.mangadownloader.domain.reading.localizedChapterLabel
import com.lorenzo.mangadownloader.domain.reading.localizedLabel
import com.lorenzo.mangadownloader.domain.reading.localizedShortLabel
import com.lorenzo.mangadownloader.domain.reading.readingUnitCountLabel
import com.lorenzo.mangadownloader.domain.series.DetailResume
import com.lorenzo.mangadownloader.domain.series.isRead
import com.lorenzo.mangadownloader.ui.anilist.AniListTrackingRow
import com.lorenzo.mangadownloader.ui.components.ChapterRow
import com.lorenzo.mangadownloader.ui.components.FullScreenLoading
import com.lorenzo.mangadownloader.ui.components.SeriesHeader
import com.lorenzo.mangadownloader.ui.components.icon
import com.lorenzo.mangadownloader.ui.theme.ReadGreen
import com.lorenzo.mangadownloader.ui.tutorial.LocalTutorialAnchor
import com.lorenzo.mangadownloader.ui.tutorial.TutorialAnchor
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    details: MangaDetails,
    isLoading: Boolean,
    padding: PaddingValues,
    downloadedChapterKeys: Set<String>,
    readChapterIds: Set<String>,
    autoDownloadEnabled: Boolean,
    // Selettore fonte: visibile solo per serie con un SeriesLink (multi-fonte).
    showSourceSelector: Boolean,
    sourceOptions: List<SourceOptionUi>,
    onOpenSourceMenu: () -> Unit,
    onSwitchSource: (SourceOptionUi) -> Unit,
    // Tracking AniList: la riga compare solo con l'account collegato (vedi AniListTrackingRow).
    showAniListTracking: Boolean,
    aniListTracking: AniListTracking?,
    onLinkAniList: () -> Unit,
    onOpenAniListTracker: () -> Unit,
    onStart: (MangaDetails, ChapterEntry, ChapterEntry) -> Unit,
    /**
     * Apre il capitolo: sta al chiamante decidere se dalla libreria o in streaming, perché
     * qui non sappiamo (né vogliamo sapere) cosa c'è su disco.
     */
    onReadChapter: (MangaDetails, ChapterEntry) -> Unit,
    /** Capitolo del pulsante "Continua a leggere"; `null` se si è in pari o non si sa ancora. */
    resume: DetailResume?,
    onSetChaptersRead: (MangaDetails, List<ChapterEntry>, Boolean) -> Unit,
    onEnableAutoDownload: () -> Unit,
) {
    var pendingStart by remember { mutableStateOf<ChapterEntry?>(null) }
    var pendingEnd by remember { mutableStateOf<ChapterEntry?>(null) }
    var startMenuExpanded by remember { mutableStateOf(false) }
    var endMenuExpanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val resources = LocalResources.current
    val chapters = details.chapters
    val chapterListItems = remember(chapters) { buildChapterListItems(chapters) }
    val hasChapters = chapters.isNotEmpty()
    // Meta della freccia di navigazione: l'ultimo capitolo letto (si riparte da lì),
    // oppure il fondo della lista se non c'è ancora nulla di letto.
    val jumpTarget = remember(chapterListItems, readChapterIds) {
        chapterJumpTarget(chapterListItems, readChapterIds)
            .let { it.copy(index = it.index + DETAIL_HEADER_ITEMS) }
    }
    val isAtJumpTarget by remember(jumpTarget.index) {
        derivedStateOf {
            val visibleItems = listState.layoutInfo.visibleItemsInfo
            visibleItems.isNotEmpty() &&
                listState.firstVisibleItemIndex > 0 &&
                visibleItems.last().index >= jumpTarget.index
        }
    }

    val startSelectRange: () -> Unit = {
        if (hasChapters) {
            pendingStart = chapters.first()
            pendingEnd = chapters.last()
            startMenuExpanded = false
            endMenuExpanded = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
    ) {
        // Intestazione e capitoli scorrono insieme: con trama e pulsanti, fissa in alto
        // lascerebbe alla lista metà schermo.
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item(key = "header", contentType = "header") {
                Column {
                    SeriesHeader(
                        coverModel = details.coverUrl,
                        title = details.title,
                        subtitle = pluralStringResource(
                            R.plurals.detail_available,
                            chapters.size,
                            readingUnitCountLabel(chapters, chapters.size, resources),
                        ),
                        status = details.status.displayLabel(resources),
                        statusColor = when (details.status) {
                            MangaPublicationStatus.ONGOING -> MaterialTheme.colorScheme.primary
                            MangaPublicationStatus.COMPLETED -> ReadGreen
                            MangaPublicationStatus.DROPPED -> MaterialTheme.colorScheme.error
                            MangaPublicationStatus.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        belowStatus = if (showSourceSelector) {
                            {
                                SourceSelector(
                                    activeSourceId = details.sourceId,
                                    options = sourceOptions,
                                    onOpenMenu = onOpenSourceMenu,
                                    onSwitchSource = onSwitchSource,
                                )
                            }
                        } else {
                            null
                        },
                    )
                    resume?.let { target ->
                        ResumeButton(target) { onReadChapter(details, target.chapter) }
                    }
                    remember(details.description) { plainSynopsis(details.description) }?.let { Synopsis(it) }
                    if (showAniListTracking) {
                        AniListTrackingRow(
                            tracking = aniListTracking,
                            onLink = onLinkAniList,
                            onOpenTracker = onOpenAniListTracker,
                        )
                    }
                }
            }
            if (isLoading && chapters.isEmpty()) {
                item(key = "loading") { FullScreenLoading(Modifier.fillParentMaxHeight(0.5f)) }
            }
            items(
                chapterListItems,
                key = { it.key },
                contentType = { it is ChapterListItem.Chapter },
            ) { item ->
                when (item) {
                    is ChapterListItem.VolumeHeader -> VolumeHeaderRow(item.title)
                    is ChapterListItem.Chapter -> {
                        val chapter = item.chapter
                        val isDownloaded = chapter.isDownloaded(downloadedChapterKeys)
                        ChapterRow(
                            chapter = chapter,
                            isDownloaded = isDownloaded,
                            isRead = chapter.isRead(readChapterIds),
                            // Un capitolo già scaricato non offre l'azione: al suo
                            // posto la riga mostra il badge "scaricato".
                            onDownload = if (isDownloaded) {
                                null
                            } else {
                                { onStart(details, chapter, chapter) }
                            },
                            onSetRead = { read -> onSetChaptersRead(details, listOf(chapter), read) },
                            onMarkReadUpTo = {
                                val upTo = chapters.take(chapters.indexOf(chapter) + 1)
                                onSetChaptersRead(details, upTo.filterNot { it.isRead(readChapterIds) }, true)
                            },
                        ) {
                            onReadChapter(details, chapter)
                        }
                    }
                }
            }
        }

        if (hasChapters) {
            val tutorialAnchorFor = LocalTutorialAnchor.current

            // Utility di navigazione lista (vai in cima/fondo): tenuta separata dalle
            // azioni primarie, come da linee guida M3. In basso a sinistra.
            SmallFloatingActionButton(
                onClick = {
                    scope.launch {
                        listState.animateScrollToItem(if (isAtJumpTarget) 0 else jumpTarget.index)
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp),
                shape = MaterialTheme.shapes.large,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Icon(
                    imageVector = if (isAtJumpTarget) {
                        Icons.Default.KeyboardDoubleArrowUp
                    } else {
                        Icons.Default.KeyboardDoubleArrowDown
                    },
                    contentDescription = stringResource(
                        when {
                            isAtJumpTarget -> R.string.detail_go_top_cd
                            jumpTarget.isLastRead -> R.string.detail_go_last_read_cd
                            else -> R.string.detail_go_bottom_cd
                        },
                    ),
                )
            }

            // Azione di download primaria: un solo Extended FAB che apre il selettore di
            // intervallo (la modalità che la maggior parte degli utenti preferisce).
            // L'intervallo è pre-impostato su tutti i capitoli, quindi "scarica tutto"
            // resta a un passo. Niente più due pulsanti separati.
            ExtendedFloatingActionButton(
                onClick = startSelectRange,
                // Il testo di questo FAB per TalkBack non esiste (Material 3 lo esclude, perché
                // può richiudersi): il nome del pulsante è la descrizione dell'icona.
                icon = {
                    Icon(Icons.Default.Download, contentDescription = stringResource(R.string.detail_download_fab))
                },
                text = { Text(stringResource(R.string.detail_download_fab)) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .then(tutorialAnchorFor(TutorialAnchor.DETAIL_DOWNLOAD)),
            )
        }
    }

    pendingStart?.let { startChapter ->
        val endOptions = remember(chapters, startChapter.url) {
            val startIndex = chapters.indexOfFirst { it.url == startChapter.url }
            if (startIndex >= 0) chapters.subList(startIndex, chapters.size)
            else listOf(startChapter)
        }
        val selectedEnd = pendingEnd
            ?.takeIf { endChapter -> endOptions.any { it.url == endChapter.url } }
            ?: endOptions.lastOrNull()
            ?: startChapter
        val rangeSummary = remember(chapters, startChapter.url, selectedEnd.url, downloadedChapterKeys) {
            downloadRangeSummary(chapters, startChapter.url, selectedEnd.url, downloadedChapterKeys)
        }
        DownloadRangeDialog(
            startChapter = startChapter,
            endChapter = selectedEnd,
            startOptions = chapters,
            endOptions = endOptions,
            selectedCount = rangeSummary.selectedCount,
            alreadyDownloadedCount = rangeSummary.alreadyDownloadedCount,
            startMenuExpanded = startMenuExpanded,
            endMenuExpanded = endMenuExpanded,
            autoDownloadEnabled = autoDownloadEnabled,
            onEnableAutoDownload = onEnableAutoDownload,
            onDismiss = {
                pendingStart = null
                pendingEnd = null
                startMenuExpanded = false
                endMenuExpanded = false
            },
            onOpenStartMenu = { startMenuExpanded = true },
            onDismissStartMenu = { startMenuExpanded = false },
            onOpenEndMenu = { endMenuExpanded = true },
            onDismissEndMenu = { endMenuExpanded = false },
            onSelectStart = { chapter ->
                val startIndex = chapters.indexOfFirst { it.url == chapter.url }
                val currentEndIndex = pendingEnd?.let { endChapter ->
                    chapters.indexOfFirst { it.url == endChapter.url }
                } ?: -1
                pendingStart = chapter
                if (currentEndIndex < startIndex) {
                    pendingEnd = chapter
                }
                startMenuExpanded = false
            },
            onSelectEnd = { chapter ->
                pendingEnd = chapter
                endMenuExpanded = false
            },
            onConfirm = { endChapter ->
                pendingStart = null
                pendingEnd = null
                startMenuExpanded = false
                endMenuExpanded = false
                onStart(details, startChapter, endChapter)
            },
        )
    }
}

/** Righe della lista prima dei capitoli: l'intestazione della serie. */
private const val DETAIL_HEADER_ITEMS = 1

/** Azione principale della scheda: riparte dal punto in cui si era rimasti. */
@Composable
private fun ResumeButton(target: DetailResume, onClick: () -> Unit) {
    val label = target.chapter.localizedShortLabel(LocalResources.current)
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .heightIn(min = 56.dp),
        shape = MaterialTheme.shapes.large,
    ) {
        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null)
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(
                text = stringResource(
                    if (target.isStart) R.string.detail_start_reading else R.string.detail_continue_reading,
                ),
                style = MaterialTheme.typography.labelLarge,
            )
            val page = target.pageIndex
            val count = target.pageCount
            Text(
                text = if (page != null && count != null && count > 0) {
                    stringResource(
                        R.string.detail_resume_position,
                        label,
                        stringResource(R.string.common_progress_page, (page + 1).coerceAtMost(count), count),
                    )
                } else {
                    label
                },
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Trama: tre righe, un tocco la apre tutta. */
@Composable
private fun Synopsis(text: String) {
    var expanded by rememberSaveable(text) { mutableStateOf(false) }
    var overflows by remember(text) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else SYNOPSIS_COLLAPSED_LINES,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
        )
        if (overflows) {
            TextButton(
                onClick = { expanded = !expanded },
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                Text(stringResource(if (expanded) R.string.detail_synopsis_less else R.string.detail_synopsis_more))
            }
        }
    }
}

private const val SYNOPSIS_COLLAPSED_LINES = 3

/**
 * Selettore della fonte attiva, nell'header a destra della cover sotto lo stato.
 * Aprendo il menu si caricano (lazy) le info comparative per fonte: capitoli disponibili
 * e ultimo uscito. Elenca tutte le fonti collegate alla serie, incluse quelle disattivate
 * dalle impostazioni: la disattivazione restringe la ricerca, non ciò che hai già.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourceSelector(
    activeSourceId: String,
    options: List<SourceOptionUi>,
    onOpenMenu: () -> Unit,
    onSwitchSource: (SourceOptionUi) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val resources = LocalResources.current
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { open ->
            expanded = open
            if (open) onOpenMenu()
        },
    ) {
        OutlinedTextField(
            value = "${MangaSourceCatalog.displayName(activeSourceId)} · " +
                MangaSourceCatalog.languageOf(activeSourceId).displayName,
            onValueChange = {},
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            readOnly = true,
            singleLine = true,
            label = { Text(stringResource(R.string.detail_source_label)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = MaterialTheme.shapes.large,
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                "${MangaSourceCatalog.displayName(option.sourceId)} · " +
                                    MangaSourceCatalog.languageOf(option.sourceId).displayName,
                            )
                            Text(
                                text = when {
                                    option.isLoading -> stringResource(R.string.detail_source_loading)
                                    option.hasError -> stringResource(R.string.common_source_unreachable)
                                    option.chapterCount != null -> {
                                        val count = chapterCountLabel(option.chapterCount, resources)
                                        option.lastChapterLabel?.let {
                                            stringResource(
                                                R.string.detail_source_last_chapter,
                                                count,
                                                localizedChapterLabel(it, resources),
                                            )
                                        } ?: count
                                    }
                                    else -> ""
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (option.hasError) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        if (!option.hasError && option.sourceId != activeSourceId) {
                            onSwitchSource(option)
                        }
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}

@Composable
private fun VolumeHeaderRow(title: String) {
    Text(
        text = title,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

internal sealed class ChapterListItem {
    abstract val key: String

    data class VolumeHeader(
        val title: String,
        override val key: String,
    ) : ChapterListItem()

    data class Chapter(
        val chapter: ChapterEntry,
    ) : ChapterListItem() {
        override val key: String = "chapter:${chapter.url}"
    }
}

/** Dove porta la freccia di navigazione, e se è davvero l'ultimo capitolo letto. */
internal data class ChapterJumpTarget(val index: Int, val isLastRead: Boolean)

/**
 * Bersaglio della freccia in basso a sinistra: l'ultimo capitolo letto, così si riprende da
 * dove si era arrivati invece di saltare all'ultimo uscito. Senza capitoli letti (o con lista
 * vuota) si torna al comportamento storico, cioè il fondo della lista.
 */
internal fun chapterJumpTarget(
    items: List<ChapterListItem>,
    readChapterIds: Set<String>,
): ChapterJumpTarget {
    val lastRead = items.indexOfLast {
        it is ChapterListItem.Chapter && it.chapter.isRead(readChapterIds)
    }
    return if (lastRead >= 0) {
        ChapterJumpTarget(index = lastRead, isLastRead = true)
    } else {
        ChapterJumpTarget(index = items.lastIndex.coerceAtLeast(0), isLastRead = false)
    }
}

internal fun buildChapterListItems(chapters: List<ChapterEntry>): List<ChapterListItem> {
    val items = mutableListOf<ChapterListItem>()
    var currentVolume: String? = null
    chapters.forEach { chapter ->
        val volume = chapter.volumeText?.trim()?.takeIf(String::isNotBlank)
        if (volume != null && volume != currentVolume) {
            items += ChapterListItem.VolumeHeader(
                title = volume,
                key = "volume:${items.size}:$volume",
            )
            currentVolume = volume
        } else if (volume == null) {
            currentVolume = null
        }
        items += ChapterListItem.Chapter(chapter)
    }
    return items
}

private fun ChapterEntry.isDownloaded(downloadedChapterKeys: Set<String>): Boolean {
    val stableId = DownloadStorage.stableChapterId(this)
    val numberKey = DownloadStorage.chapterNumberKey(displayNumber(), variantTag)
    return stableId in downloadedChapterKeys || numberKey in downloadedChapterKeys
}

/** Capitoli selezionati e quanti di questi sono già scaricati, nel range [startUrl]..[endUrl]. */
data class DownloadRangeSummary(val selectedCount: Int, val alreadyDownloadedCount: Int)

/** Funzione pura (testabile): conta i capitoli del range e quanti verrebbero saltati. */
fun downloadRangeSummary(
    chapters: List<ChapterEntry>,
    startUrl: String,
    endUrl: String,
    downloadedChapterKeys: Set<String>,
): DownloadRangeSummary {
    val start = chapters.indexOfFirst { it.url == startUrl }
    val end = chapters.indexOfFirst { it.url == endUrl }
    if (start < 0 || end < 0 || start > end) return DownloadRangeSummary(0, 0)
    val range = chapters.subList(start, end + 1)
    return DownloadRangeSummary(
        selectedCount = range.size,
        alreadyDownloadedCount = range.count { it.isDownloaded(downloadedChapterKeys) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadRangeDialog(
    startChapter: ChapterEntry,
    endChapter: ChapterEntry,
    startOptions: List<ChapterEntry>,
    endOptions: List<ChapterEntry>,
    selectedCount: Int,
    alreadyDownloadedCount: Int,
    startMenuExpanded: Boolean,
    endMenuExpanded: Boolean,
    autoDownloadEnabled: Boolean,
    onEnableAutoDownload: () -> Unit,
    onDismiss: () -> Unit,
    onOpenStartMenu: () -> Unit,
    onDismissStartMenu: () -> Unit,
    onOpenEndMenu: () -> Unit,
    onDismissEndMenu: () -> Unit,
    onSelectStart: (ChapterEntry) -> Unit,
    onSelectEnd: (ChapterEntry) -> Unit,
    onConfirm: (ChapterEntry) -> Unit,
) {
    val resources = LocalResources.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.detail_range_title)) },
        shape = MaterialTheme.shapes.extraLarge,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExposedDropdownMenuBox(
                    expanded = startMenuExpanded,
                    onExpandedChange = { if (it) onOpenStartMenu() else onDismissStartMenu() },
                ) {
                    OutlinedTextField(
                        value = startChapter.localizedLabel(resources),
                        onValueChange = {},
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                        readOnly = true,
                        singleLine = true,
                        label = { Text(stringResource(R.string.detail_range_from)) },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = startMenuExpanded)
                        },
                        shape = MaterialTheme.shapes.large,
                    )
                    ExposedDropdownMenu(
                        expanded = startMenuExpanded,
                        onDismissRequest = onDismissStartMenu,
                    ) {
                        startOptions.forEach { candidate ->
                            DropdownMenuItem(
                                text = { Text(candidate.localizedLabel(resources)) },
                                onClick = { onSelectStart(candidate) },
                                contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                            )
                        }
                    }
                }
                ExposedDropdownMenuBox(
                    expanded = endMenuExpanded,
                    onExpandedChange = { if (it) onOpenEndMenu() else onDismissEndMenu() },
                ) {
                    OutlinedTextField(
                        value = endChapter.localizedLabel(resources),
                        onValueChange = {},
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                        readOnly = true,
                        singleLine = true,
                        label = { Text(stringResource(R.string.detail_range_to)) },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = endMenuExpanded)
                        },
                        shape = MaterialTheme.shapes.large,
                    )
                    ExposedDropdownMenu(
                        expanded = endMenuExpanded,
                        onDismissRequest = onDismissEndMenu,
                    ) {
                        endOptions.forEach { candidate ->
                            DropdownMenuItem(
                                text = { Text(candidate.localizedLabel(resources)) },
                                onClick = { onSelectEnd(candidate) },
                                contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                            )
                        }
                    }
                }
                // Riepilogo live: quanti capitoli si scaricheranno davvero (i già presenti
                // vengono saltati dal worker), così la conferma non è più un "Avvia" alla cieca.
                val selectedText =
                    pluralStringResource(R.plurals.detail_range_selected, selectedCount, selectedCount)
                val summaryText = if (alreadyDownloadedCount > 0) {
                    stringResource(
                        R.string.detail_range_summary_with_skipped,
                        selectedText,
                        pluralStringResource(
                            R.plurals.detail_range_skipped,
                            alreadyDownloadedCount,
                            alreadyDownloadedCount,
                        ),
                    )
                } else {
                    selectedText
                }
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!autoDownloadEnabled) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoMode,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.detail_auto_download_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    text = stringResource(R.string.detail_auto_download_description),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                            TextButton(onClick = onEnableAutoDownload) {
                                Text(stringResource(R.string.detail_auto_download_enable))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val toDownload = (selectedCount - alreadyDownloadedCount).coerceAtLeast(0)
            TextButton(
                onClick = { onConfirm(endChapter) },
                enabled = toDownload > 0,
            ) {
                Text(
                    if (toDownload > 0) {
                        stringResource(R.string.detail_download_count, toDownload)
                    } else {
                        stringResource(R.string.detail_already_downloaded)
                    },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}
