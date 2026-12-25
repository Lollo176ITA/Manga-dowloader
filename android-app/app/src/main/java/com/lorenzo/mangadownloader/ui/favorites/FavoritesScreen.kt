package com.lorenzo.mangadownloader.ui.favorites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.FavoriteManga
import com.lorenzo.mangadownloader.data.anilist.UnmatchedAniListFavorite
import com.lorenzo.mangadownloader.data.model.MangaPublicationStatus
import com.lorenzo.mangadownloader.data.model.canonicalKey
import com.lorenzo.mangadownloader.data.store.FavoriteSeenState
import com.lorenzo.mangadownloader.data.store.FavoriteSourceNotice
import com.lorenzo.mangadownloader.domain.series.FavoriteReadingOverrides
import com.lorenzo.mangadownloader.domain.series.FavoriteReadingState
import com.lorenzo.mangadownloader.domain.series.FavoriteShelves
import com.lorenzo.mangadownloader.domain.series.FavoriteSort
import com.lorenzo.mangadownloader.domain.series.filterFavorites
import com.lorenzo.mangadownloader.domain.series.filterFavoritesByShelf
import com.lorenzo.mangadownloader.domain.series.sortFavorites
import com.lorenzo.mangadownloader.ui.components.EmptyState
import com.lorenzo.mangadownloader.ui.components.FavoriteActionsDialog
import com.lorenzo.mangadownloader.ui.components.FavoriteCard
import com.lorenzo.mangadownloader.ui.components.MangaPosterCard
import com.lorenzo.mangadownloader.ui.components.SearchField
import com.lorenzo.mangadownloader.ui.components.icon

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    favorites: List<FavoriteManga>,
    query: String,
    filterReadingState: FavoriteReadingState?,
    sort: FavoriteSort,
    // Tutte indicizzate per SeriesKey (l'identità del preferito), non per fonte.
    statusByKey: Map<String, MangaPublicationStatus>,
    seenByKey: Map<String, FavoriteSeenState>,
    // Stato mostrato (automatico o scelto a mano) e stato automatico, per il dialog.
    readingStateByKey: Map<String, FavoriteReadingState>,
    noticesByKey: Map<String, FavoriteSourceNotice>,
    padding: PaddingValues,
    onQueryChange: (String) -> Unit,
    onSelect: (FavoriteManga) -> Unit,
    onBrowse: () -> Unit,
    onSelectSort: (FavoriteSort) -> Unit,
    onSelectReadingState: (FavoriteReadingState?) -> Unit,
    onReadNow: (FavoriteManga) -> Unit,
    onRemoveFavorite: (FavoriteManga) -> Unit,
    shelves: FavoriteShelves = FavoriteShelves(),
    filterShelfId: String? = null,
    onSelectShelf: (String?) -> Unit = {},
    onCreateShelf: (String) -> String? = { null },
    onRenameShelf: (String, String) -> Boolean = { _, _ -> false },
    onDeleteShelf: (String) -> Unit = {},
    onSetShelves: (FavoriteManga, Set<String>) -> Unit = { _, _ -> },
    autoReadingStateByKey: Map<String, FavoriteReadingState> = readingStateByKey,
    readingOverrides: FavoriteReadingOverrides = FavoriteReadingOverrides(),
    onSetReadingState: (FavoriteManga, FavoriteReadingState?) -> Unit = { _, _ -> },
    // Favourites AniList che nessuna fonte espone: il tap ne rifà la ricerca.
    unmatchedAniList: List<UnmatchedAniListFavorite> = emptyList(),
    onPickUnmatched: (UnmatchedAniListFavorite) -> Unit = {},
    /** Suggerimento al primo uso, sopra le copertine; `null` se già chiuso. */
    tip: (@Composable () -> Unit)? = null,
) {
    val displayed = remember(
        favorites, query, sort, statusByKey, seenByKey, filterReadingState, readingStateByKey,
        shelves, filterShelfId,
    ) {
        sortFavorites(
            filterFavoritesByShelf(
                filterFavorites(favorites, query, filterReadingState, readingStateByKey),
                filterShelfId,
                shelves,
            ),
            sort,
            statusByKey,
            seenByKey,
        )
    }
    val shelfCounts = remember(shelves, favorites) { shelves.countsIn(favorites) }
    val readingStateCounts = remember(favorites, readingStateByKey) {
        favorites.groupingBy { readingStateByKey[it.canonicalKey()] ?: FavoriteReadingState.TO_READ }.eachCount()
    }

    var sortMenuExpanded by remember { mutableStateOf(false) }
    var actionsFor by remember { mutableStateOf<FavoriteManga?>(null) }
    var shelvesFor by remember { mutableStateOf<FavoriteManga?>(null) }
    var readingStateFor by remember { mutableStateOf<FavoriteManga?>(null) }
    var showShelvesManager by remember { mutableStateOf(false) }
    var unmatchedExpanded by rememberSaveable { mutableStateOf(false) }
    // Non sono preferiti dell'app: con un filtro attivo non c'entrano, con una ricerca sì.
    val unmatchedShown = remember(unmatchedAniList, query, filterReadingState, filterShelfId) {
        if (filterReadingState != null || filterShelfId != null) {
            emptyList()
        } else {
            unmatchedAniList.filter { query.isBlank() || it.displayTitle().contains(query.trim(), ignoreCase = true) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
    ) {
        SearchField(
            value = query,
            placeholder = stringResource(R.string.favorites_search_placeholder),
            onValueChange = onQueryChange,
        )

        if (favorites.isNotEmpty()) {
            // Una sola riga scorrevole: "Tutti", gli stati di lettura con il conteggio (quelli
            // vuoti nascosti, salvo il filtro attivo) e poi gli scaffali dell'utente. Un ri-tap
            // sulla chip attiva la spegne. Ordinamento e gestione scaffali restano a destra.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "all") {
                        FilterChip(
                            selected = filterReadingState == null && filterShelfId == null,
                            onClick = {
                                onSelectReadingState(null)
                                onSelectShelf(null)
                            },
                            label = { Text(stringResource(R.string.favorites_filter_all), maxLines = 1) },
                        )
                    }
                    val visibleStates = FavoriteReadingState.entries.filter {
                        (readingStateCounts[it] ?: 0) > 0 || it == filterReadingState
                    }
                    items(visibleStates, key = { "state-${it.name}" }) { readingState ->
                        FilterChip(
                            selected = filterReadingState == readingState,
                            onClick = {
                                onSelectReadingState(
                                    readingState.takeIf { filterReadingState != readingState },
                                )
                            },
                            label = {
                                Text(
                                    "${stringResource(readingState.shortLabelRes)} · ${readingStateCounts[readingState] ?: 0}",
                                    maxLines = 1,
                                )
                            },
                        )
                    }
                    items(shelves.shelves, key = { "shelf-${it.id}" }) { shelf ->
                        FilterChip(
                            selected = filterShelfId == shelf.id,
                            onClick = { onSelectShelf(shelf.id.takeIf { filterShelfId != it }) },
                            leadingIcon = {
                                Icon(
                                    Icons.AutoMirrored.Outlined.Label,
                                    contentDescription = null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                                )
                            },
                            label = {
                                Text("${shelf.name} · ${shelfCounts[shelf.id] ?: 0}", maxLines = 1)
                            },
                        )
                    }
                }
                Box {
                    IconButton(onClick = { sortMenuExpanded = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = stringResource(R.string.favorites_sort_cd),
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                    ) {
                        FavoriteSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(stringResource(option.labelRes)) },
                                trailingIcon = if (option == sort) {
                                    { Icon(Icons.Default.Check, contentDescription = null) }
                                } else {
                                    null
                                },
                                onClick = {
                                    sortMenuExpanded = false
                                    onSelectSort(option)
                                },
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.favorites_manage_shelves)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, contentDescription = null) },
                            onClick = {
                                sortMenuExpanded = false
                                showShelvesManager = true
                            },
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            when {
                favorites.isEmpty() -> {
                    EmptyState(
                        icon = Icons.Outlined.StarBorder,
                        title = stringResource(R.string.favorites_empty_title),
                        description = stringResource(R.string.favorites_empty_description),
                        actionLabel = stringResource(R.string.favorites_empty_action),
                        onAction = onBrowse,
                    )
                }
                displayed.isEmpty() -> {
                    EmptyState(
                        icon = Icons.Default.SearchOff,
                        title = stringResource(R.string.favorites_no_match_title),
                        actionLabel = stringResource(R.string.favorites_reset_filters),
                        onAction = {
                            onQueryChange("")
                            onSelectReadingState(null)
                            onSelectShelf(null)
                        },
                    )
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (tip != null) {
                            item(key = "tip", span = { GridItemSpan(maxLineSpan) }) { tip() }
                        }
                        items(
                            displayed,
                            key = { it.canonicalKey() },
                        ) { favorite ->
                            FavoriteCard(
                                favorite = favorite,
                                onClick = { onSelect(favorite) },
                                onLongClick = { actionsFor = favorite },
                                onMoreActions = { actionsFor = favorite },
                                readingState = readingStateByKey[favorite.canonicalKey()],
                                notice = noticesByKey[favorite.canonicalKey()],
                            )
                        }
                        if (unmatchedShown.isNotEmpty()) {
                            item(key = "unmatched-header", span = { GridItemSpan(maxLineSpan) }) {
                                UnmatchedAniListHeader(
                                    count = unmatchedShown.size,
                                    expanded = unmatchedExpanded,
                                    onToggle = { unmatchedExpanded = !unmatchedExpanded },
                                )
                            }
                            if (unmatchedExpanded) {
                                items(unmatchedShown, key = { "anilist-${it.id}" }) { entry ->
                                    MangaPosterCard(
                                        coverModel = entry.coverUrl,
                                        title = entry.displayTitle(),
                                        onClick = { onPickUnmatched(entry) },
                                        onClickLabel = stringResource(R.string.favorites_unmatched_click_label),
                                        cardStateDescription = stringResource(R.string.favorites_unmatched_state),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    actionsFor?.let { favorite ->
        FavoriteActionsDialog(
            title = favorite.title,
            notice = noticesByKey[favorite.canonicalKey()],
            onRead = {
                onReadNow(favorite)
                actionsFor = null
            },
            onRemoveFromFavorites = {
                onRemoveFavorite(favorite)
                actionsFor = null
            },
            onDismiss = { actionsFor = null },
            shelvesSummary = shelves.shelfIdsOf(favorite)
                .mapNotNull { shelves.shelf(it)?.name }
                .joinToString(", ")
                .ifEmpty { stringResource(R.string.favorites_no_shelves_summary) },
            onEditShelves = {
                shelvesFor = favorite
                actionsFor = null
            },
            readingStateSummary = readingStateSummary(
                shown = readingStateByKey[favorite.canonicalKey()] ?: FavoriteReadingState.TO_READ,
                manual = manualReadingState(favorite, readingOverrides, readingStateByKey),
            ),
            readingStateIcon = (readingStateByKey[favorite.canonicalKey()] ?: FavoriteReadingState.TO_READ).icon(),
            onEditReadingState = {
                readingStateFor = favorite
                actionsFor = null
            },
        )
    }

    readingStateFor?.let { favorite ->
        FavoriteReadingStateDialog(
            favoriteTitle = favorite.title,
            autoState = autoReadingStateByKey[favorite.canonicalKey()] ?: FavoriteReadingState.TO_READ,
            manualState = manualReadingState(favorite, readingOverrides, readingStateByKey),
            onSelect = { state ->
                onSetReadingState(favorite, state)
                readingStateFor = null
            },
            onDismiss = { readingStateFor = null },
        )
    }

    shelvesFor?.let { favorite ->
        ShelfPickerDialog(
            favoriteTitle = favorite.title,
            shelves = shelves.shelves,
            initiallySelected = shelves.shelfIdsOf(favorite),
            onCreateShelf = onCreateShelf,
            onConfirm = { ids ->
                onSetShelves(favorite, ids)
                shelvesFor = null
            },
            onDismiss = { shelvesFor = null },
        )
    }

    if (showShelvesManager) {
        ShelvesManageDialog(
            shelves = shelves.shelves,
            countsByShelf = shelfCounts,
            onCreateShelf = onCreateShelf,
            onRenameShelf = onRenameShelf,
            onDeleteShelf = onDeleteShelf,
            onDismiss = { showShelvesManager = false },
        )
    }
}

/**
 * Intestazione del gruppo "Senza scan": spiega perché quei titoli non sono tra i preferiti
 * (nessuna fonte li ha) e cosa fa il tocco, che è insieme spiegazione e rimedio.
 */
@Composable
private fun UnmatchedAniListHeader(count: Int, expanded: Boolean, onToggle: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(top = 12.dp, bottom = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.favorites_unmatched_header, count),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = stringResource(
                    if (expanded) R.string.favorites_collapse else R.string.favorites_expand,
                ),
            )
        }
        Text(
            text = stringResource(R.string.favorites_unmatched_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * La scelta manuale ancora valida per il preferito, `null` se lo stato è automatico. Una
 * scelta "Da leggere"/"In pausa" superata da una lettura successiva non conta più: lo si vede
 * dallo stato mostrato, che allora non coincide con la scelta.
 */
private fun manualReadingState(
    favorite: FavoriteManga,
    overrides: FavoriteReadingOverrides,
    shownByKey: Map<String, FavoriteReadingState>,
): FavoriteReadingState? {
    val override = overrides.overrideOf(favorite) ?: return null
    return override.state.takeIf { it == shownByKey[favorite.canonicalKey()] }
}

@Composable
private fun readingStateSummary(shown: FavoriteReadingState, manual: FavoriteReadingState?): String =
    stringResource(
        if (manual != null) R.string.favorites_reading_state_manual else R.string.favorites_reading_state_auto,
        stringResource(shown.labelRes),
    )
