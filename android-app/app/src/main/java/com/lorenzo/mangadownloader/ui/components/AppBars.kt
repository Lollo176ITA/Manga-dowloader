package com.lorenzo.mangadownloader.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.AppTab
import com.lorenzo.mangadownloader.app.MangaInfoDialogState
import com.lorenzo.mangadownloader.app.MangaUiState
import com.lorenzo.mangadownloader.app.Screen
import com.lorenzo.mangadownloader.app.currentScreen
import com.lorenzo.mangadownloader.data.model.MangaDetails
import com.lorenzo.mangadownloader.data.model.containsAny
import com.lorenzo.mangadownloader.data.model.identityKey
import com.lorenzo.mangadownloader.data.sources.MangaSourceCatalog
import com.lorenzo.mangadownloader.data.store.unseenCount
import com.lorenzo.mangadownloader.domain.home.DiscoverGenre
import com.lorenzo.mangadownloader.domain.home.homeGreeting
import com.lorenzo.mangadownloader.domain.plainSynopsis
import com.lorenzo.mangadownloader.domain.series.SeriesIdentity
import com.lorenzo.mangadownloader.ui.theme.FavoriteYellow
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(
    state: MangaUiState,
    visibleTab: AppTab,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleFavoriteSeries: () -> Unit,
    onOpenSettings: () -> Unit,
    unseenUpdatesCount: Int,
    onOpenUpdates: () -> Unit,
    onMarkAllUpdatesSeen: () -> Unit,
    homeEditMode: Boolean = false,
    onToggleHomeEdit: () -> Unit = {},
    /** Tappa "Impostazioni" del giro iniziale: cerchia l'ingranaggio. */
    highlightSettings: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val selectedManga = state.selected
    val selectedSeries = state.selectedDownloadedSeries
    // Unica fonte di verità: la schermata in primo piano derivata dallo stato (vedi Screen.kt).
    // Evita di ri-ordinare a mano (e in modo divergente) la priorità delle schermate.
    val screen = state.currentScreen()
    val showBack = screen != Screen.Tabs
    val title = when (screen) {
        Screen.StorageManager -> stringResource(R.string.app_title_storage)
        Screen.Backup -> stringResource(R.string.app_title_backup)
        Screen.Feedback -> stringResource(R.string.app_title_feedback)
        Screen.Changelog -> stringResource(R.string.changelog_title)
        Screen.Guide -> stringResource(R.string.settings_guide)
        Screen.Settings -> stringResource(R.string.common_settings)
        Screen.SettingsCategory -> state.settingsCategory?.let { stringResource(it.titleRes) } ?: stringResource(R.string.common_settings)
        Screen.Updates -> stringResource(R.string.app_title_updates)
        Screen.Stats -> stringResource(R.string.app_title_stats)
        Screen.History -> stringResource(R.string.app_title_history)
        Screen.DiscoverGenre -> state.discovery.selectedGenre?.let { stringResource(it.labelRes) } ?: stringResource(R.string.app_title_discover)
        Screen.Reader -> "Manga Downloader"
        Screen.Detail -> selectedManga?.title ?: "Manga Downloader"
        Screen.DownloadedSeries -> selectedSeries?.title ?: "Manga Downloader"
        Screen.Tabs -> when (visibleTab) {
            // Il saluto è ricalcolato a ogni ricomposizione: non resta stantio oltre i confini
            // orari mentre l'app è in foreground (stesso criterio del vecchio HomeHeader).
            AppTab.HOME -> if (homeEditMode) {
                stringResource(R.string.app_title_edit_home)
            } else {
                stringResource(homeGreeting(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)))
            }
            AppTab.SEARCH -> stringResource(R.string.common_search)
            AppTab.FAVORITES -> stringResource(R.string.common_favorites)
            AppTab.LIBRARY -> stringResource(R.string.common_library)
        }
    }

    // La scelta del server vive nelle chip della tab Cerca (per lingua): in alto a destra
    // resta solo l'accesso diretto alle Impostazioni, senza menu intermedio.
    val showSettingsAction = screen == Screen.Tabs
    val showUpdatesAction = visibleTab == AppTab.FAVORITES && screen == Screen.Tabs

    CenterAlignedTopAppBar(
        modifier = modifier,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        navigationIcon = {
            if (showBack) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.common_back),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .padding(start = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Image(
                        painter = painterResource(id = R.mipmap.ic_launcher_new),
                        contentDescription = stringResource(R.string.app_logo_description),
                        modifier = Modifier.size(38.dp),
                    )
                }
            }
        },
        actions = {
            if (screen == Screen.Detail && selectedManga != null) {
                SynopsisAction(selectedManga)
            }

            if (selectedManga != null) {
                // La domanda è "questa SERIE è tra i preferiti?", non "questa copia su questa
                // fonte lo è": altrimenti la stella risulterebbe vuota aprendo da un altro
                // mirror e il tap, che agisce per serie, toglierebbe il preferito invece di
                // aggiungerlo. Stessa chiave usata dalle card della ricerca.
                val isFavorite = state.favoriteSeriesKeys.containsAny(
                    state.selectedSeriesKey,
                    SeriesIdentity.keyForTitle(selectedManga.title),
                )
                FavoriteToggleAction(
                    isFavorite = isFavorite,
                    onToggle = onToggleFavorite,
                )
            }

            // Stella anche sulla serie scaricata: magari il manga è stato scaricato senza
            // metterlo tra i preferiti. Solo con un URL d'origine (l'identità del preferito).
            val seriesMangaUrl = selectedSeries?.mangaUrl?.takeIf { it.isNotBlank() }
            if (screen == Screen.DownloadedSeries && selectedSeries != null && seriesMangaUrl != null) {
                val isSeriesFavorite = state.favoriteSeriesKeys.containsAny(
                    SeriesIdentity.keyForTitle(selectedSeries.title),
                    MangaSourceCatalog.identityKey(selectedSeries.sourceId, seriesMangaUrl),
                )
                FavoriteToggleAction(
                    isFavorite = isSeriesFavorite,
                    onToggle = onToggleFavoriteSeries,
                )
            }

            // Nel feed Aggiornamenti: azzera i "non visti" senza dover chiudere la schermata.
            if (screen == Screen.Updates && unseenUpdatesCount > 0) {
                IconButton(onClick = onMarkAllUpdatesSeen) {
                    Icon(
                        imageVector = Icons.Default.DoneAll,
                        contentDescription = stringResource(R.string.app_mark_all_seen),
                    )
                }
            }

            if (showUpdatesAction) {
                FavoriteUpdatesAction(
                    unseenCount = unseenUpdatesCount,
                    onClick = onOpenUpdates,
                )
            }

            // Matita della Home: personalizza i blocchi. In modifica diventa la spunta "Fine".
            if (screen == Screen.Tabs && visibleTab == AppTab.HOME) {
                IconButton(onClick = onToggleHomeEdit) {
                    Icon(
                        imageVector = if (homeEditMode) Icons.Filled.Done else Icons.Outlined.Edit,
                        contentDescription = stringResource(
                            if (homeEditMode) R.string.app_home_edit_done else R.string.app_home_customize,
                        ),
                    )
                }
            }

            if (showSettingsAction) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = if (highlightSettings) {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    } else {
                        Modifier
                    },
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.common_settings),
                    )
                }
            }

        },
    )
}

/** "i" della scheda: apre la trama. Non compare se la fonte non ne ha una. */
@Composable
internal fun SynopsisAction(manga: MangaDetails) {
    val hasSynopsis = remember(manga.description) { plainSynopsis(manga.description) != null }
    if (!hasSynopsis) return
    var open by rememberSaveable(manga.mangaUrl) { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = stringResource(R.string.detail_synopsis_cd),
        )
    }
    if (open) {
        MangaInfoDialog(
            info = MangaInfoDialogState(
                sourceId = manga.sourceId,
                title = manga.title,
                mangaUrl = manga.mangaUrl,
                coverUrl = manga.coverUrl,
                description = manga.description,
            ),
            onDismiss = { open = false },
        )
    }
}

@Composable
private fun FavoriteToggleAction(
    isFavorite: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledIconToggleButton(
        checked = isFavorite,
        onCheckedChange = { onToggle() },
        modifier = modifier,
        shape = if (isFavorite) MaterialTheme.shapes.medium else MaterialTheme.shapes.extraLarge,
        colors = IconButtonDefaults.filledIconToggleButtonColors(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            checkedContentColor = FavoriteYellow,
        ),
    ) {
        Icon(
            imageVector = if (isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
            contentDescription = stringResource(
                if (isFavorite) R.string.app_favorite_remove else R.string.app_favorite_add,
            ),
        )
    }
}

/** Azione "Aggiornamenti" con badge del numero di nuovi capitoli non visti (tab Preferiti). */
@Composable
private fun FavoriteUpdatesAction(
    unseenCount: Int,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        BadgedBox(
            badge = {
                if (unseenCount > 0) {
                    Badge { Text(if (unseenCount > 99) "99+" else "$unseenCount") }
                }
            },
        ) {
            Icon(
                imageVector = Icons.Default.Notifications,
                contentDescription = if (unseenCount > 0) {
                    stringResource(R.string.app_updates_unread, unseenCount)
                } else {
                    stringResource(R.string.app_title_updates)
                },
            )
        }
    }
}

@Composable
fun AppBottomBar(
    currentTab: AppTab,
    onSelect: (AppTab) -> Unit,
    favoritesBadgeCount: Int = 0,
    showHomeTab: Boolean = true,
    modifier: Modifier = Modifier,
) {
    ShortNavigationBar(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        if (showHomeTab) {
            AppTabEntry(
                tab = AppTab.HOME,
                selected = currentTab == AppTab.HOME,
                icon = Icons.Default.Home,
                label = stringResource(R.string.app_tab_home),
                onSelect = onSelect,
            )
        }
        AppTabEntry(
            tab = AppTab.SEARCH,
            selected = currentTab == AppTab.SEARCH,
            icon = Icons.Default.Search,
            label = stringResource(R.string.common_search),
            onSelect = onSelect,
        )
        AppTabEntry(
            tab = AppTab.FAVORITES,
            selected = currentTab == AppTab.FAVORITES,
            icon = Icons.Default.Star,
            label = stringResource(R.string.common_favorites),
            onSelect = onSelect,
            // Nuovi capitoli non ancora visti: visibili da qualunque tab, non solo dai Preferiti.
            badgeCount = favoritesBadgeCount,
        )
        AppTabEntry(
            tab = AppTab.LIBRARY,
            selected = currentTab == AppTab.LIBRARY,
            icon = Icons.AutoMirrored.Filled.LibraryBooks,
            label = stringResource(R.string.common_library),
            onSelect = onSelect,
        )
    }
}

@Composable
private fun AppTabEntry(
    tab: AppTab,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
) {
    ShortNavigationBarItem(
        modifier = modifier,
        selected = selected,
        onClick = { onSelect(tab) },
        icon = {
            if (badgeCount > 0) {
                val newChapters = pluralStringResource(
                    R.plurals.app_new_chapters_badge,
                    badgeCount,
                    badgeCount,
                )
                BadgedBox(
                    badge = {
                        Badge {
                            Text(
                                text = badgeCount.toString(),
                                modifier = Modifier.semantics {
                                    contentDescription = newChapters
                                },
                            )
                        }
                    },
                ) {
                    Icon(icon, contentDescription = null)
                }
            } else {
                Icon(icon, contentDescription = null)
            }
        },
        label = { Text(label) },
    )
}
