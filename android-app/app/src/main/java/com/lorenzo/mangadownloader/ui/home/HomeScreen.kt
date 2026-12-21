package com.lorenzo.mangadownloader.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.MangaUiState
import com.lorenzo.mangadownloader.app.TutorialPhase
import com.lorenzo.mangadownloader.app.hidesAdultContent
import com.lorenzo.mangadownloader.app.withoutAdultContent
import com.lorenzo.mangadownloader.data.anilist.AniListManga
import com.lorenzo.mangadownloader.data.library.DownloadedChapter
import com.lorenzo.mangadownloader.data.store.FavoriteUpdateEvent
import com.lorenzo.mangadownloader.domain.home.DiscoverGenre
import com.lorenzo.mangadownloader.domain.home.HomeBlock
import com.lorenzo.mangadownloader.domain.home.HomeStats
import com.lorenzo.mangadownloader.domain.home.computeHomeStats
import com.lorenzo.mangadownloader.domain.home.computeReadingHistory
import com.lorenzo.mangadownloader.domain.formatStatNumber
import com.lorenzo.mangadownloader.domain.home.progressLabel
import com.lorenzo.mangadownloader.domain.home.reconcileHomeBlocks
import com.lorenzo.mangadownloader.domain.reading.ReadChapterMemory
import com.lorenzo.mangadownloader.domain.reading.ResumeTarget
import com.lorenzo.mangadownloader.domain.reading.canReopenStreaming
import com.lorenzo.mangadownloader.domain.reading.computeHomeResume
import com.lorenzo.mangadownloader.domain.reading.currentReadingStreak
import com.lorenzo.mangadownloader.domain.reading.lastDiaryDays
import com.lorenzo.mangadownloader.domain.reading.localizedChapterLabel
import com.lorenzo.mangadownloader.ui.components.AppLoadingIndicator
import com.lorenzo.mangadownloader.ui.components.CardDensity
import com.lorenzo.mangadownloader.ui.components.LocalCardDensity
import com.lorenzo.mangadownloader.ui.components.MangaRowCard
import com.lorenzo.mangadownloader.ui.components.UnseenDot
import com.lorenzo.mangadownloader.ui.history.WeekBarChart
import java.time.LocalDate

/**
 * Tab Home: il centro dell'app. Il saluto e l'azione di personalizzazione vivono nella top bar
 * ([AppTopBar]); qui restano la card onboarding (solo al primo avvio) e i blocchi contenuto
 * ([HomeBlock]) nell'ordine/visibilità scelti dall'utente. La modalità modifica ([editMode],
 * comandata dalla top bar) sostituisce i contenuti con una lista di card riordinabili (frecce
 * su/giù e mostra/nascondi), come una schermata dedicata. Stateless/hoisted: legge
 * [MangaUiState] e delega tutto ai callback. Il blocco Scopri è escluso del tutto sotto
 * controllo parentale.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: MangaUiState,
    editMode: Boolean,
    padding: PaddingValues,
    onResume: (DownloadedChapter) -> Unit,
    /** Riapre una lettura in streaming: non ha un file, si passa dalla scheda della serie. */
    onResumeStreamingChapter: (ReadChapterMemory) -> Unit,
    onOpenUpdate: (FavoriteUpdateEvent) -> Unit,
    onOpenAllUpdates: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenStats: () -> Unit,
    onPickDiscover: (AniListManga) -> Unit,
    onShowDiscoverInfo: (AniListManga) -> Unit,
    onDismissDiscoverInfo: () -> Unit,
    onLoadDiscover: () -> Unit,
    onLoadRecommendations: () -> Unit,
    onRefreshFeeds: () -> Unit,
    onOpenGenre: (DiscoverGenre) -> Unit,
    onSearchFirst: () -> Unit,
    onStartTutorial: () -> Unit,
    onDismissTutorial: () -> Unit,
    onMoveBlock: (HomeBlock, Boolean) -> Unit,
    onSetBlockHidden: (HomeBlock, Boolean) -> Unit,
) {
    val settings = state.settings
    val resources = LocalResources.current
    // Densità globale delle card (impostazione stile tema): guida anche le varianti
    // compatte/estese dei blocchi Riprendi e Statistiche.
    val density = LocalCardDensity.current

    // Scopri e Consigliati sono vetrine AniList: entrambe escluse sotto controllo parentale.
    val blocks = remember(settings.homeBlockOrder, settings.parentalControlEnabled) {
        reconcileHomeBlocks(settings.homeBlockOrder)
            .filter {
                (it != HomeBlock.DISCOVER && it != HomeBlock.RECOMMENDED) ||
                    !settings.parentalControlEnabled
            }
    }
    val hidden = settings.hiddenHomeBlocks
    // "Riprendi" guarda sia i capitoli scaricati sia le letture in streaming: chi legge solo
    // online ha comunque un progresso da riprendere.
    val continueItem = remember(state.library, state.readingMemory) {
        computeHomeResume(state.library, state.readingMemory)
    }
    val recentUpdates = remember(state.favoriteUpdates) {
        state.favoriteUpdates.sortedByDescending { it.timestampMillis }.take(5)
    }
    val stats = remember(state.library, state.favorites, state.readingMemory) {
        computeHomeStats(state.library, state.favorites.size, state.readingMemory)
    }
    val streak = remember(state.readingDiary) {
        currentReadingStreak(state.readingDiary, LocalDate.now())
    }
    val lastWeek = remember(state.readingDiary) {
        lastDiaryDays(state.readingDiary, days = 7, today = LocalDate.now())
    }
    val readingHistory = remember(state.library, state.readingMemory) {
        computeReadingHistory(state.readingMemory, state.library, limit = 10)
    }
    val hideAdult = settings.hidesAdultContent()
    val discovery = remember(state.discovery, hideAdult) {
        if (hideAdult) state.discovery.withoutAdultContent() else state.discovery
    }
    val hasDiscoverSections = discovery.trending.isNotEmpty() ||
        discovery.topRated.isNotEmpty() ||
        discovery.newest.isNotEmpty()
    // Il blocco Scopri "ha qualcosa da mostrare" se ci sono risultati, sta caricando, oppure c'è
    // un errore (in errore mostriamo un retry invece di far sparire il blocco).
    val discoverHasContent = hasDiscoverSections ||
        discovery.isLoadingSections ||
        discovery.sectionsError != null
    // Stessa logica per i Consigliati; senza semi (né preferiti né letture) il blocco sparisce.
    val recommendations = remember(state.recommendations, hideAdult) {
        if (hideAdult) state.recommendations.withoutAdultContent() else state.recommendations
    }
    val recommendedHasContent = recommendations.items.isNotEmpty() ||
        recommendations.isLoading ||
        recommendations.error != null
    // L'utente ha già dei contenuti? Considera anche la libreria scaricata: chi ha download non
    // deve vedere l'empty state "La tua Home si riempie mentre leggi".
    val hasAnyContent = continueItem != null ||
        state.favorites.isNotEmpty() ||
        state.favoriteUpdates.isNotEmpty() ||
        state.library.isNotEmpty()

    fun isBlockEmpty(block: HomeBlock): Boolean = when (block) {
        HomeBlock.RESUME -> continueItem == null
        HomeBlock.FAVORITE_UPDATES -> state.favoriteUpdates.isEmpty()
        HomeBlock.DISCOVER -> !discoverHasContent
        HomeBlock.RECOMMENDED -> !recommendedHasContent
        HomeBlock.STATS -> stats.isEmpty()
        HomeBlock.HISTORY -> readingHistory.isEmpty()
    }

    // Carica Scopri solo se il blocco è presente E non nascosto: evita fetch AniList sprecati
    // quando l'utente ha nascosto il blocco.
    if (HomeBlock.DISCOVER in blocks && HomeBlock.DISCOVER !in hidden) {
        LaunchedEffect(Unit) { onLoadDiscover() }
    }
    if (HomeBlock.RECOMMENDED in blocks && HomeBlock.RECOMMENDED !in hidden) {
        LaunchedEffect(Unit) { onLoadRecommendations() }
    }

    // Le vetrine AniList si rinnovano da sole una volta al giorno (cache con rollover alle 9):
    // il pull-to-refresh è il modo per chiedere contenuti nuovi prima di allora. L'indicatore
    // compare solo quando c'è già qualcosa da rinfrescare — al primo caricamento ci pensano già
    // gli spinner dei singoli blocchi, due indicatori sarebbero rumore.
    val pullState = rememberPullToRefreshState()
    val isRefreshingFeeds = !editMode && (
        (discovery.isLoadingSections && hasDiscoverSections) ||
            (recommendations.isLoading && recommendations.items.isNotEmpty())
        )

    PullToRefreshBox(
        isRefreshing = isRefreshingFeeds,
        onRefresh = { if (!editMode) onRefreshFeeds() },
        state = pullState,
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(if (editMode) 12.dp else 16.dp),
        ) {
            if (editMode) {
                // Modalità modifica: solo la lista dei blocchi come card, niente contenuti.
                item(key = "edit-hint") {
                    Text(
                        text = stringResource(R.string.home_edit_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                blocks.forEachIndexed { index, block ->
                    item(key = "ctrl-${block.name}") {
                        HomeBlockEditRow(
                            block = block,
                            index = index,
                            lastIndex = blocks.lastIndex,
                            hidden = block in hidden,
                            onMove = onMoveBlock,
                            onSetHidden = onSetBlockHidden,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            } else {
                if (state.tutorialState.phase == TutorialPhase.Welcome) {
                    item(key = "onboarding") {
                        HomeOnboardingCard(
                            onStart = onStartTutorial,
                            onDismiss = onDismissTutorial,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }

                if (!hasAnyContent) {
                    item(key = "empty") {
                        HomeEmptyState(onSearchFirst = onSearchFirst)
                    }
                }

                blocks.forEach { block ->
                    // I blocchi nascosti o vuoti non occupano spazio.
                    if (block in hidden || isBlockEmpty(block)) return@forEach

                    when (block) {
                        HomeBlock.RESUME -> item(key = "b-resume") {
                            HomeResumeCard(
                                item = continueItem!!,
                                onResume = { target ->
                                    when (target) {
                                        is ResumeTarget.Downloaded -> onResume(target.chapter)
                                        is ResumeTarget.Streaming ->
                                            onResumeStreamingChapter(target.memory)
                                    }
                                },
                                compact = density == CardDensity.COMPACT,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }

                        HomeBlock.FAVORITE_UPDATES -> item(key = "b-updates") {
                            HomeSection(
                                title = stringResource(R.string.home_updates_title),
                                trailingActionLabel = stringResource(R.string.home_updates_see_all),
                                onTrailingAction = onOpenAllUpdates,
                            ) {
                                HomeCarousel(recentUpdates) { event ->
                                    MangaRowCard(
                                        coverModel = event.coverUrl,
                                        title = event.title,
                                        subtitle = localizedChapterLabel(event.chapterLabel, resources),
                                        onClick = { onOpenUpdate(event) },
                                        inCarousel = true,
                                        cardStateDescription = stringResource(R.string.home_unread).takeIf { !event.seen },
                                        trailing = { if (!event.seen) UnseenDot() },
                                    )
                                }
                            }
                        }

                        HomeBlock.DISCOVER -> {
                            item(key = "b-discover-header") {
                                HomeSectionTitle(title = stringResource(R.string.home_discover_title))
                            }
                            item(key = "b-discover-genres") {
                                HomeGenreRow(onOpenGenre = onOpenGenre)
                            }
                            val sectionsError = discovery.sectionsError
                            when {
                                hasDiscoverSections -> {
                                    discoverySection(
                                        key = "trending",
                                        title = resources.getString(R.string.home_discover_trending),
                                        items = discovery.trending,
                                        onPick = onPickDiscover,
                                        onShowInfo = onShowDiscoverInfo,
                                    )
                                    discoverySection(
                                        key = "top-rated",
                                        title = resources.getString(R.string.home_discover_top_rated),
                                        items = discovery.topRated,
                                        onPick = onPickDiscover,
                                        onShowInfo = onShowDiscoverInfo,
                                    )
                                    discoverySection(
                                        key = "newest",
                                        title = resources.getString(R.string.home_discover_newest),
                                        items = discovery.newest,
                                        onPick = onPickDiscover,
                                        onShowInfo = onShowDiscoverInfo,
                                    )
                                }
                                discovery.isLoadingSections -> item(key = "b-discover-loading") { HomeDiscoverLoading() }
                                sectionsError != null -> item(key = "b-discover-error") {
                                    HomeDiscoverError(message = sectionsError, onRetry = onLoadDiscover)
                                }
                            }
                        }

                        HomeBlock.RECOMMENDED -> {
                            item(key = "b-recommended-header") {
                                HomeSectionTitle(title = stringResource(R.string.home_recommended_title))
                            }
                            when {
                                recommendations.items.isNotEmpty() -> item(key = "b-recommended-row") {
                                    HomeCarousel(recommendations.items) { manga ->
                                        DiscoveryCard(
                                            manga = manga,
                                            onClick = { onPickDiscover(manga) },
                                            onShowInfo = { onShowDiscoverInfo(manga) },
                                        )
                                    }
                                }
                                recommendations.isLoading -> item(key = "b-recommended-loading") {
                                    HomeDiscoverLoading()
                                }
                                recommendations.error != null -> item(key = "b-recommended-error") {
                                    HomeDiscoverError(
                                        message = recommendations.error,
                                        onRetry = onLoadRecommendations,
                                    )
                                }
                            }
                        }

                        HomeBlock.STATS -> item(key = "b-stats") {
                            HomeSection(
                                title = stringResource(R.string.home_stats_title),
                                trailingActionLabel = stringResource(R.string.home_see_everything),
                                onTrailingAction = onOpenStats,
                            ) {
                                when (density) {
                                    CardDensity.COMPACT -> HomeStatsCompactRow(
                                        stats = stats,
                                        streak = streak,
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                    CardDensity.NORMAL -> HomeStatsGrid(
                                        stats = stats,
                                        streak = streak,
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                    CardDensity.LARGE -> Column(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        HomeStatsGrid(stats = stats, streak = streak)
                                        Card(
                                            shape = MaterialTheme.shapes.large,
                                            colors = CardDefaults.cardColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            ),
                                        ) {
                                            WeekBarChart(
                                                days = lastWeek,
                                                modifier = Modifier.padding(14.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HomeBlock.HISTORY -> item(key = "b-history") {
                            HomeSection(
                                title = stringResource(R.string.home_history_title),
                                trailingActionLabel = stringResource(R.string.home_see_everything),
                                onTrailingAction = onOpenHistory,
                            ) {
                                HomeCarousel(readingHistory) { entry ->
                                    MangaRowCard(
                                        coverModel = entry.series?.coverFile,
                                        title = entry.memory.seriesTitle,
                                        subtitle = localizedChapterLabel(entry.memory.chapterLabel, resources),
                                        caption = entry.memory.progressLabel(resources),
                                        onClick = when {
                                            entry.chapter != null -> {
                                                { onResume(entry.chapter) }
                                            }
                                            // Letta in streaming: nessun file, ma l'indirizzo
                                            // basta a tornarci (se il record lo conserva).
                                            entry.memory.canReopenStreaming() -> {
                                                { onResumeStreamingChapter(entry.memory) }
                                            }
                                            else -> null
                                        },
                                        onClickLabel = stringResource(R.string.home_reopen_chapter),
                                        inCarousel = true,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    discovery.info?.let { manga ->
        AniListInfoDialog(manga = manga, onDismiss = onDismissDiscoverInfo)
    }
}

/**
 * Card di un blocco in modalità modifica: nome e descrizione (o "Nascosto") + frecce di
 * riordino + occhio per nascondere. I blocchi nascosti restano in lista, attenuati.
 */
@Composable
private fun HomeBlockEditRow(
    block: HomeBlock,
    index: Int,
    lastIndex: Int,
    hidden: Boolean,
    onMove: (HomeBlock, Boolean) -> Unit,
    onSetHidden: (HomeBlock, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (hidden) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = block.displayName(),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (hidden) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Text(
                    text = if (hidden) stringResource(R.string.home_block_hidden) else block.editDescription(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { onMove(block, true) }, enabled = index > 0) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.home_block_move_up, block.displayName()))
            }
            IconButton(onClick = { onMove(block, false) }, enabled = index < lastIndex) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.home_block_move_down, block.displayName()))
            }
            IconButton(onClick = { onSetHidden(block, !hidden) }) {
                Icon(
                    imageVector = if (hidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = stringResource(
                        if (hidden) R.string.home_block_show else R.string.home_block_hide,
                        block.displayName(),
                    ),
                )
            }
        }
    }
}

/**
 * Stato iniziale della Home (stile mockup): non lascia il vuoto, spiega cosa apparirà e offre
 * l'azione chiave — cercare il primo manga.
 */
@Composable
private fun HomeEmptyState(onSearchFirst: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Outlined.AutoStories,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.home_empty_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.home_empty_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onSearchFirst, shape = MaterialTheme.shapes.large) {
            Text(stringResource(R.string.home_empty_search_first))
        }
    }
}

@Composable
private fun HomeDiscoverLoading() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        AppLoadingIndicator()
    }
}

@Composable
private fun HomeDiscoverError(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onRetry) { Text(stringResource(R.string.common_retry)) }
    }
}

/** Griglia 3×2 delle statistiche di lettura (calcoli in [computeHomeStats] + streak dal diario). */
@Composable
private fun HomeStatsGrid(stats: HomeStats, streak: Int, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(
                value = formatStatNumber(stats.chaptersRead, LocalResources.current),
                label = stringResource(R.string.home_stats_chapters_read),
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = formatStatNumber(stats.pagesRead, LocalResources.current),
                label = stringResource(R.string.home_stats_pages_read),
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(
                value = formatStatNumber(stats.seriesReadCount, LocalResources.current),
                label = stringResource(R.string.home_stats_series_read),
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = formatStatNumber(stats.seriesCount, LocalResources.current),
                label = stringResource(R.string.home_stats_series_in_library),
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(
                value = formatStatNumber(streak, LocalResources.current),
                label = pluralStringResource(R.plurals.home_stats_streak_days, streak),
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = formatStatNumber(stats.favoritesCount, LocalResources.current),
                label = stringResource(R.string.common_favorites),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Variante compatta (taglia S): una sola card con i tre numeri chiave in riga. */
@Composable
private fun HomeStatsCompactRow(stats: HomeStats, streak: Int, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CompactStat(formatStatNumber(stats.chaptersRead, LocalResources.current), stringResource(R.string.home_stats_chapters), Modifier.weight(1f))
            CompactStat(formatStatNumber(stats.pagesRead, LocalResources.current), stringResource(R.string.home_stats_pages), Modifier.weight(1f))
            CompactStat(formatStatNumber(streak, LocalResources.current), stringResource(R.string.home_stats_streak_short), Modifier.weight(1f))
        }
    }
}

@Composable
private fun CompactStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HomeBlock.displayName(): String = stringResource(
    when (this) {
        HomeBlock.RESUME -> R.string.home_block_resume
        HomeBlock.FAVORITE_UPDATES -> R.string.home_updates_title
        HomeBlock.DISCOVER -> R.string.home_discover_title
        HomeBlock.RECOMMENDED -> R.string.home_recommended_title
        HomeBlock.STATS -> R.string.home_stats_title
        HomeBlock.HISTORY -> R.string.home_history_title
    },
)

/** Sottotitolo del blocco nella modalità modifica. */
@Composable
private fun HomeBlock.editDescription(): String = stringResource(
    when (this) {
        HomeBlock.RESUME -> R.string.home_block_resume_description
        HomeBlock.FAVORITE_UPDATES -> R.string.home_block_updates_description
        HomeBlock.DISCOVER -> R.string.home_block_discover_description
        HomeBlock.RECOMMENDED -> R.string.home_block_recommended_description
        HomeBlock.STATS -> R.string.home_block_stats_description
        HomeBlock.HISTORY -> R.string.home_block_history_description
    },
)

/** Carosello "Esplora per genere": card compatte, colori container ciclici, icona per genere. */
@Composable
private fun HomeGenreRow(onOpenGenre: (DiscoverGenre) -> Unit, modifier: Modifier = Modifier) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(DiscoverGenre.entries) { index, genre ->
            GenreCard(genre = genre, index = index, onClick = { onOpenGenre(genre) })
        }
    }
}

@Composable
private fun GenreCard(genre: DiscoverGenre, index: Int, onClick: () -> Unit) {
    val (container, content) = when (index % 3) {
        0 -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        1 -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    }
    Card(
        modifier = Modifier.clickable(
            onClick = onClick,
            onClickLabel = stringResource(R.string.home_explore_genre, stringResource(genre.labelRes)),
        ),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
    ) {
        Text(
            text = stringResource(genre.labelRes),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}
