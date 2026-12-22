package com.lorenzo.mangadownloader.ui.search

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.MangaInfoDialogState
import com.lorenzo.mangadownloader.app.MangaUiState
import com.lorenzo.mangadownloader.data.model.MangaSearchResult
import com.lorenzo.mangadownloader.data.sources.MangaSourceCatalog
import com.lorenzo.mangadownloader.data.sources.MangaSourceLanguage
import com.lorenzo.mangadownloader.data.sources.SearchScope
import com.lorenzo.mangadownloader.domain.plainSynopsis
import com.lorenzo.mangadownloader.domain.series.GroupedSearchResult
import com.lorenzo.mangadownloader.ui.components.AppLoadingIndicator
import com.lorenzo.mangadownloader.ui.components.EmptyState
import com.lorenzo.mangadownloader.ui.components.FullScreenLoading
import com.lorenzo.mangadownloader.ui.components.RecentSearches
import com.lorenzo.mangadownloader.ui.components.ResultCard
import com.lorenzo.mangadownloader.ui.components.SearchField
import com.lorenzo.mangadownloader.ui.components.icon
import com.lorenzo.mangadownloader.ui.tutorial.LocalTutorialAnchor
import com.lorenzo.mangadownloader.ui.tutorial.TutorialAnchor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    state: MangaUiState,
    padding: PaddingValues,
    onQueryChange: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    onRefresh: () -> Unit,
    onSelectSeries: (GroupedSearchResult) -> Unit,
    // La stella agisce sulla SERIE (il gruppo), non sul singolo risultato di una fonte.
    onToggleFavorite: (GroupedSearchResult) -> Unit,
    onShowInfo: (MangaSearchResult) -> Unit,
    onDismissInfo: () -> Unit,
    onSelectLanguage: (MangaSourceLanguage) -> Unit,
    onSelectAllSources: () -> Unit,
) {
    val trimmed = state.query.trim()
    val pullState = rememberPullToRefreshState()

    // Lingue effettivamente interrogabili: quelle con almeno una fonte attiva. Con una sola
    // lingua rimasta lo scope è di fatto "tutte le fonti attive", a prescindere da cosa era
    // stato salvato in precedenza — le caption devono dirlo, non mentire su un filtro morto.
    val availableLanguages = remember(state.settings.disabledSourceIds) {
        MangaSourceCatalog.languagesWithEnabledSources(state.settings.disabledSourceIds)
    }
    val scope = if (availableLanguages.size > 1) state.settings.searchScope else SearchScope.ALL

    val tutorialAnchorFor = LocalTutorialAnchor.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
    ) {
        SearchField(
            value = state.query,
            placeholder = stringResource(R.string.search_placeholder),
            onValueChange = onQueryChange,
            modifier = tutorialAnchorFor(TutorialAnchor.SEARCH_BAR),
            // Invio dalla tastiera = conferma subito: bypassa il debounce e libera lo schermo.
            onSearch = onRefresh,
        )

        // Ambito cambiabile a 1 tap. L'utente sceglie per lingua (Tutte · Italiano · English),
        // non per server: i nomi delle fonti non dicono nulla a chi non le conosce. Con una
        // sola lingua attiva non c'è nulla da scegliere e la riga sparisce.
        if (availableLanguages.size > 1) {
            SearchScopeChips(
                scope = scope,
                languages = availableLanguages,
                onSelectLanguage = onSelectLanguage,
                onSelectAllSources = onSelectAllSources,
            )
        }

        PullToRefreshBox(
            isRefreshing = state.isSearching && state.groupedResults.isNotEmpty(),
            onRefresh = onRefresh,
            state = pullState,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    state.isSearching && state.groupedResults.isEmpty() -> {
                        FullScreenLoading()
                    }
                    // Errore di rete/fonte con lista vuota: stato dedicato con Riprova,
                    // non un falso "Nessun risultato" (stesso pattern della tab Scopri).
                    state.searchError != null && state.groupedResults.isEmpty() -> {
                        EmptyState(
                            icon = Icons.Default.CloudOff,
                            title = stringResource(R.string.search_failed_title),
                            description = state.searchError,
                            actionLabel = stringResource(R.string.common_retry),
                            onAction = onRefresh,
                        )
                    }
                    state.groupedResults.isNotEmpty() -> {
                        val anchorFor = LocalTutorialAnchor.current
                        val firstKey = state.groupedResults.first().seriesKey
                        Column(modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = pluralStringResource(
                                    scope.resultsCaptionRes(),
                                    state.groupedResults.size,
                                    state.groupedResults.size,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
                            )
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(3),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    state.groupedResults,
                                    key = { it.seriesKey },
                                ) { group ->
                                    val primary = group.primary
                                    val cardModifier = if (group.seriesKey == firstKey) {
                                        anchorFor(TutorialAnchor.SEARCH_RESULT_FIRST)
                                    } else {
                                        Modifier
                                    }
                                    Box(modifier = cardModifier) {
                                        ResultCard(
                                            result = primary.copy(title = group.title, coverUrl = group.coverUrl),
                                            isFavorite = group.seriesKey in state.favoriteSeriesKeys,
                                            onClick = { onSelectSeries(group) },
                                            onToggleFavorite = { onToggleFavorite(group) },
                                            onShowInfo = { onShowInfo(primary) },
                                            // Una card = una serie: se la serie è su più fonti
                                            // il badge dice quante, altrimenti la sigla fonte
                                            // come prima (due edizioni diverse restano distinte).
                                            sourceLabel = if (group.results.size > 1) {
                                                pluralStringResource(
                                                    R.plurals.search_source_count,
                                                    group.results.size,
                                                    group.results.size,
                                                )
                                            } else {
                                                MangaSourceCatalog.shortDisplayName(primary.sourceId)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    trimmed.isEmpty() -> {
                        if (state.recentSearches.isNotEmpty()) {
                            RecentSearches(
                                queries = state.recentSearches,
                                onPick = onQueryChange,
                                onClear = onClearRecentSearches,
                            )
                        } else {
                            EmptyState(
                                icon = Icons.Default.Search,
                                title = stringResource(R.string.search_start_title),
                                description = stringResource(R.string.search_start_description),
                            )
                        }
                    }
                    scope == SearchScope.ALL -> {
                        EmptyState(
                            icon = Icons.Default.SearchOff,
                            title = stringResource(R.string.search_no_results_title),
                            description = stringResource(R.string.search_no_results_any, trimmed),
                            actionLabel = stringResource(R.string.search_clear),
                            onAction = { onQueryChange("") },
                        )
                    }
                    else -> {
                        // Vicolo cieco più frequente della ricerca: il titolo magari esiste
                        // in un'altra lingua o su un'altra fonte. La CTA primaria estende
                        // la ricerca a tutte in 1 tap.
                        EmptyState(
                            icon = Icons.Default.SearchOff,
                            title = stringResource(R.string.search_no_results_title),
                            description = stringResource(scope.emptyResultsRes(), trimmed),
                            actionLabel = stringResource(R.string.search_all_sources),
                            onAction = onSelectAllSources,
                            secondaryActionLabel = stringResource(R.string.search_clear),
                            onSecondaryAction = { onQueryChange("") },
                        )
                    }
                }
            }
        }
    }

    state.mangaInfoDialog?.let { info ->
        MangaInfoDialog(
            info = info,
            onDismiss = onDismissInfo,
        )
    }
}

/** Caption "N risultati …" della ricerca aggregata. */
@PluralsRes
private fun SearchScope.resultsCaptionRes(): Int = when (language) {
    MangaSourceLanguage.ITA -> R.plurals.search_results_ita
    MangaSourceLanguage.ENG -> R.plurals.search_results_eng
    null -> R.plurals.search_results_all
}

/** Descrizione dello stato vuoto "Nessun manga trovato per \"q\" …". */
@StringRes
private fun SearchScope.emptyResultsRes(): Int = when (language) {
    MangaSourceLanguage.ITA -> R.string.search_no_results_ita
    MangaSourceLanguage.ENG -> R.string.search_no_results_eng
    null -> R.string.search_no_results_all
}

/**
 * Riga di FilterChip per l'ambito della ricerca: "Tutte" più una chip per ciascuna delle
 * [languages] con fonti attive, che attivano la ricerca aggregata sulle fonti corrispondenti.
 */
@Composable
private fun SearchScopeChips(
    scope: SearchScope,
    languages: List<MangaSourceLanguage>,
    onSelectLanguage: (MangaSourceLanguage) -> Unit,
    onSelectAllSources: () -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "all") {
            FilterChip(
                selected = scope == SearchScope.ALL,
                onClick = onSelectAllSources,
                label = { Text(stringResource(R.string.search_scope_all)) },
            )
        }
        items(languages, key = { "lang_${it.name}" }) { language ->
            FilterChip(
                selected = scope.language == language,
                onClick = { onSelectLanguage(language) },
                label = { Text(language.displayName) },
            )
        }
    }
}

@Composable
private fun MangaInfoDialog(
    info: MangaInfoDialogState,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(info.title) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                when {
                    info.isLoading -> {
                        AppLoadingIndicator(modifier = Modifier.padding(vertical = 16.dp))
                        Text(stringResource(R.string.search_info_loading))
                    }
                    !info.errorMessage.isNullOrBlank() -> {
                        Text(info.errorMessage)
                    }
                    info.description.isNullOrBlank() -> {
                        Text(stringResource(R.string.search_info_unavailable))
                    }
                    else -> {
                        Text(remember(info.description) { plainSynopsis(info.description) }.orEmpty())
                    }
                }
            }
        },
        shape = MaterialTheme.shapes.extraLarge,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close))
            }
        },
    )
}

/** Al posto della ricerca, sotto controllo parentale e prima del PIN. */
@Composable
fun SearchLockedContent(padding: PaddingValues, onUnlock: () -> Unit) {
    EmptyState(
        icon = Icons.Default.Lock,
        title = stringResource(R.string.search_locked_title),
        description = stringResource(R.string.search_locked_description),
        actionLabel = stringResource(R.string.search_unlock),
        onAction = onUnlock,
        modifier = Modifier.padding(padding),
    )
}
