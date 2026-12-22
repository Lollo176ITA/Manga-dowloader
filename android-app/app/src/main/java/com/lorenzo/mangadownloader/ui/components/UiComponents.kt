package com.lorenzo.mangadownloader.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveDone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.WorkInfo
import coil3.compose.AsyncImage
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.FavoriteManga
import com.lorenzo.mangadownloader.app.MangaInfoDialogState
import com.lorenzo.mangadownloader.data.library.DownloadedChapter
import com.lorenzo.mangadownloader.data.model.ChapterEntry
import com.lorenzo.mangadownloader.data.model.MangaSearchResult
import com.lorenzo.mangadownloader.data.model.ReaderChapter
import com.lorenzo.mangadownloader.data.store.FavoriteNoticeKind
import com.lorenzo.mangadownloader.data.store.FavoriteSourceNotice
import com.lorenzo.mangadownloader.domain.plainSynopsis
import com.lorenzo.mangadownloader.domain.reading.formatChapterDate
import com.lorenzo.mangadownloader.domain.reading.localizedChapterLabel
import com.lorenzo.mangadownloader.domain.reading.localizedShortLabel
import com.lorenzo.mangadownloader.domain.series.FavoriteReadingState
import com.lorenzo.mangadownloader.ui.library.SeriesDownloadStatus
import com.lorenzo.mangadownloader.ui.library.hasReaderProgress
import com.lorenzo.mangadownloader.ui.library.isReaderCompleted
import com.lorenzo.mangadownloader.ui.library.readerProgressDescription
import com.lorenzo.mangadownloader.ui.library.resumeChapter
import com.lorenzo.mangadownloader.ui.theme.AnimationLevel
import com.lorenzo.mangadownloader.ui.theme.FavoriteYellow
import com.lorenzo.mangadownloader.ui.theme.LocalAnimationLevel
import com.lorenzo.mangadownloader.ui.theme.ReadGreen

/**
 * Colori standard delle card "contenitore" dell'app (sfondo `surfaceContainerHigh`).
 * Punto unico per il token colore: usato da `ResultCard`/`FavoriteCard`/`LibrarySeriesCard`/
 * `SettingsSection`/`StorageHeader`. La `shape` resta scelta dal singolo call site.
 */
@Composable
fun appCardColors(): CardColors = CardDefaults.cardColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
)

/**
 * Indicatore di caricamento a tutta pagina, centrato in alto. Stato di "loading" condiviso
 * tra le schermate (ricerca, libreria, archivio, dettaglio).
 */
@Composable
fun FullScreenLoading(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        AppLoadingIndicator(modifier = Modifier.padding(top = 24.dp))
    }
}

@Composable
fun SearchField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null,
) {
    // Tasto "Cerca" sulla tastiera al posto del generico "Fine": l'invio chiude sempre la
    // tastiera (libera la griglia dei risultati) e, dove ha senso confermare subito
    // (tab Cerca), lancia la ricerca senza aspettare il debounce via [onSearch].
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        placeholder = { Text(placeholder) },
        singleLine = true,
        leadingIcon = {
            Icon(imageVector = Icons.Default.Search, contentDescription = null)
        },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = stringResource(R.string.app_clear))
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = {
                focusManager.clearFocus()
                onSearch?.invoke()
            },
        ),
        shape = MaterialTheme.shapes.extraLarge,
    )
}

@Composable
fun CoverImage(
    model: Any?,
    title: String,
    modifier: Modifier = Modifier,
) {
    if (model != null) {
        // Decorativa: il titolo è sempre scritto accanto, TalkBack lo leggerebbe due volte.
        AsyncImage(
            model = model,
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = title.take(1).uppercase(),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Stato vuoto coerente con le linee guida M3: icona + titolo + (opzionale) descrizione
 * e una sola CTA che porta al passo successivo, invece di un semplice testo "Nessun…".
 * Trasforma un vicolo cieco in un'azione chiara.
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        if (!description.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = onAction, shape = MaterialTheme.shapes.large) {
                Text(actionLabel)
            }
        }
        if (secondaryActionLabel != null && onSecondaryAction != null) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onSecondaryAction) {
                Text(secondaryActionLabel)
            }
        }
    }
}

/**
 * Elenco delle ricerche recenti: l'utente tocca una voce per rilanciare quella ricerca
 * senza ridigitarla (meno passaggi). Mostrato quando la barra di ricerca è vuota.
 */
@Composable
fun RecentSearches(
    queries: List<String>,
    onPick: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.app_recent_searches),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClear) {
                Text(stringResource(R.string.app_recent_searches_clear))
            }
        }
        queries.forEach { query ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(query) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = query,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun SeriesHeader(
    coverModel: Any?,
    title: String,
    subtitle: String,
    status: String? = null,
    statusColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onDownloadAll: (() -> Unit)? = null,
    // Slot opzionale renderizzato nella colonna a destra della cover, sotto lo stato
    // (es. il selettore fonte nella schermata dettaglio).
    belowStatus: (@Composable () -> Unit)? = null,
    // Azione sulla copertina (es. "Continua a leggere"): non toglie spazio alla lista sotto.
    coverAction: CoverAction? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(104.dp)
                .height(156.dp)
                .clip(MaterialTheme.shapes.extraLarge)
                .then(
                    coverAction?.let { action ->
                        Modifier
                            .clickable(role = Role.Button, onClick = action.onClick)
                            .semantics { contentDescription = action.description }
                    } ?: Modifier,
                ),
        ) {
            CoverImage(model = coverModel, title = title, modifier = Modifier.fillMaxSize())
            coverAction?.let { CoverActionStrip(it.label, Modifier.align(Alignment.BottomCenter)) }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!status.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelLarge,
                    color = statusColor,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            belowStatus?.let { content ->
                Spacer(modifier = Modifier.height(10.dp))
                content()
            }
        }
        onDownloadAll?.let { downloadAll ->
            IconButton(onClick = downloadAll) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = stringResource(R.string.app_download_whole_manga),
                )
            }
        }
    }
}

/** Azione della copertina in [SeriesHeader]: [label] è la striscia, [description] la legge TalkBack. */
data class CoverAction(val label: String, val description: String, val onClick: () -> Unit)

@Composable
private fun CoverActionStrip(label: String, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.labelLarge
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.PlayArrow,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(18.dp),
        )
        // La copertina è stretta: coi testi grandi o i numeri lunghi si rimpicciolisce, non si taglia.
        Text(
            text = label,
            style = style,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize),
        )
    }
}

/** Card di un risultato di ricerca: [MangaPosterCard] con info, stella e badge fonte. */
@Composable
fun ResultCard(
    result: MangaSearchResult,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShowInfo: () -> Unit,
    sourceLabel: String? = null,
) {
    MangaPosterCard(
        coverModel = result.coverUrl,
        title = result.title,
        onClick = onClick,
        topStartBadge = { InfoBadge(title = result.title, onClick = onShowInfo) },
        topEndBadge = {
            FavoriteToggleBadge(isFavorite = isFavorite, onClick = onToggleFavorite)
        },
        bottomStartBadge = sourceLabel?.let { label -> { SourceBadge(label = label) } },
    )
}

/**
 * Badge col nome corto della fonte, sovrapposto alla cover (stesso stile dello ScoreBadge
 * di Scopri). Usato nella ricerca aggregata, dove lo stesso titolo appare da più fonti
 * con card altrimenti identiche.
 */
@Composable
fun SourceBadge(
    label: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
internal fun InfoBadge(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(36.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = Color.Black.copy(alpha = 0.45f),
            contentColor = Color.White,
        ),
    ) {
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = stringResource(R.string.app_info_about, title),
            modifier = Modifier.size(20.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoriteToggleBadge(
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val grows = LocalAnimationLevel.current == AnimationLevel.FULL
    val scale by animateFloatAsState(
        targetValue = if (isFavorite && grows) 1.05f else 1f,
        label = "favoriteBadgeScale",
    )
    FilledIconToggleButton(
        checked = isFavorite,
        onCheckedChange = { onClick() },
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(36.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = if (isFavorite) MaterialTheme.shapes.medium else MaterialTheme.shapes.extraLarge,
        colors = IconButtonDefaults.filledIconToggleButtonColors(
            containerColor = Color.Black.copy(alpha = 0.45f),
            contentColor = Color.White,
            checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            checkedContentColor = FavoriteYellow,
        ),
    ) {
        Icon(
            imageVector = if (isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
            contentDescription = stringResource(
                if (isFavorite) R.string.app_favorite_remove else R.string.app_favorite_add,
            ),
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Card di un preferito: [MangaPosterCard] con menu azioni e icona dello stato di lettura. */
@Composable
fun FavoriteCard(
    favorite: FavoriteManga,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onMoreActions: (() -> Unit)? = null,
    readingState: FavoriteReadingState? = null,
    // La fonte non compare finché non c'è qualcosa da dire: nessun avviso = card pulita,
    // perché il preferito è il manga, non il manga-su-una-fonte.
    notice: FavoriteSourceNotice? = null,
) {
    MangaPosterCard(
        coverModel = favorite.coverUrl,
        title = favorite.title,
        onClick = onClick,
        onClickLabel = stringResource(R.string.app_open),
        onLongClick = onLongClick,
        onLongClickLabel = stringResource(R.string.app_more_actions),
        bottomStartBadge = notice?.let { { FavoriteNoticeBadge(notice = it) } },
        topEndBadge = onMoreActions?.let { actions ->
            {
                IconButton(
                    onClick = actions,
                    modifier = Modifier
                        .size(32.dp)
                        .background(
                            color = Color.Black.copy(alpha = 0.45f),
                            shape = CircleShape,
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.app_more_actions),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        },
        titleTrailing = {
            Spacer(modifier = Modifier.width(6.dp))
            // Icona di stato lettura al posto della stella: qui sono tutti preferiti,
            // l'informazione utile è a che punto sei ("Da leggere/In lettura/Completato"...).
            val state = readingState ?: FavoriteReadingState.TO_READ
            Icon(
                imageVector = state.icon(),
                contentDescription = stringResource(state.labelRes),
                tint = state.iconTint(),
                modifier = Modifier.size(16.dp),
            )
        },
    )
}

/**
 * Avviso sull'approvvigionamento di un preferito, in basso a sinistra sulla copertina.
 *
 * Solo icona: nella griglia a 3 colonne un'etichetta di testo verrebbe troncata. Il testo
 * completo resta accessibile — è il `contentDescription` letto da TalkBack, e compare per
 * esteso nel dialog delle azioni (pressione lunga).
 */
@Composable
fun FavoriteNoticeBadge(
    notice: FavoriteSourceNotice,
    modifier: Modifier = Modifier,
) {
    val container = when (notice.kind) {
        FavoriteNoticeKind.UNREACHABLE -> MaterialTheme.colorScheme.errorContainer
        FavoriteNoticeKind.SOURCE_SWITCHED -> MaterialTheme.colorScheme.secondaryContainer
    }
    val content = when (notice.kind) {
        FavoriteNoticeKind.UNREACHABLE -> MaterialTheme.colorScheme.onErrorContainer
        FavoriteNoticeKind.SOURCE_SWITCHED -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(container)
            .padding(4.dp),
    ) {
        Icon(
            imageVector = notice.icon(),
            contentDescription = notice.label(LocalResources.current),
            tint = content,
            modifier = Modifier.size(14.dp),
        )
    }
}

/** Icona dell'avviso: "scambio" per il cambio mirror, "nuvola barrata" per l'irraggiungibile. */
fun FavoriteSourceNotice.icon(): ImageVector = when (kind) {
    FavoriteNoticeKind.SOURCE_SWITCHED -> Icons.Default.SwapHoriz
    FavoriteNoticeKind.UNREACHABLE -> Icons.Default.CloudOff
}

/**
 * Icona dello stato di lettura di un preferito: una progressione "libro chiuso → libro
 * aperto → fatto", più pausa e stop per i due stati che sceglie solo l'utente.
 */
fun FavoriteReadingState.icon(): ImageVector = when (this) {
    FavoriteReadingState.TO_READ -> Icons.Default.Book
    FavoriteReadingState.IN_PROGRESS -> Icons.AutoMirrored.Filled.MenuBook
    FavoriteReadingState.PAUSED -> Icons.Default.PauseCircle
    FavoriteReadingState.COMPLETED -> Icons.Default.CheckCircle
    FavoriteReadingState.DROPPED -> Icons.Default.Block
}

/** Colore dell'icona di stato: neutro / primary / verde "letto" / errore per "Abbandonato". */
@Composable
fun FavoriteReadingState.iconTint(): Color = when (this) {
    FavoriteReadingState.TO_READ, FavoriteReadingState.PAUSED -> MaterialTheme.colorScheme.onSurfaceVariant
    FavoriteReadingState.IN_PROGRESS -> MaterialTheme.colorScheme.primary
    FavoriteReadingState.COMPLETED -> ReadGreen
    FavoriteReadingState.DROPPED -> MaterialTheme.colorScheme.error
}

/**
 * Data di uscita del capitolo, in coda alla riga e in `labelSmall`: è un dettaglio di contorno,
 * non deve competere col numero del capitolo. Non si mostra nulla quando la fonte non la
 * pubblica (Mangapill, TCB Scans) o quando il capitolo è stato scaricato prima che l'app la
 * salvasse — vedi [ChapterEntry.publishedAtMillis].
 */
@Composable
private fun ChapterDateLabel(publishedAtMillis: Long?) {
    val resources = LocalResources.current
    val label = publishedAtMillis?.let { millis ->
        remember(millis, resources) { formatChapterDate(millis, System.currentTimeMillis(), resources) }
    } ?: return
    Text(
        text = label,
        modifier = Modifier.padding(start = 12.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Riga della lista capitoli, con due azioni distinte invece di una sola modale: il corpo
 * della riga apre il capitolo (dalla libreria se c'è, altrimenti in streaming), l'icona a
 * destra lo scarica. Prima il tocco faceva l'una o l'altra cosa a seconda di un
 * interruttore nelle impostazioni, che quasi nessuno trovava.
 *
 * L'icona di download è un *pulsante* solo finché il capitolo non è scaricato; quando lo è
 * diventa un badge non interattivo (icona diversa, niente ripple), così non si confonde
 * uno stato con un'azione.
 */
@Composable
fun ChapterRow(
    chapter: ChapterEntry,
    isDownloaded: Boolean = false,
    isRead: Boolean = false,
    onDownload: (() -> Unit)? = null,
    onSetRead: ((Boolean) -> Unit)? = null,
    onMarkReadUpTo: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    var readMenuExpanded by remember(chapter.url) { mutableStateOf(false) }
    val containerColor = if (isDownloaded || isRead) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val readChapterLabel = stringResource(R.string.app_read_chapter)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                onClickLabel = readChapterLabel,
                onClick = onClick,
                onLongClickLabel = stringResource(R.string.app_read_state_options),
                onLongClick = if (onSetRead != null) {
                    { readMenuExpanded = true }
                } else {
                    null
                },
            ),
        color = containerColor,
    ) {
        if (onSetRead != null) {
            ReadStateMenu(
                expanded = readMenuExpanded,
                isRead = isRead,
                onDismiss = { readMenuExpanded = false },
                onSetRead = onSetRead,
                onMarkReadUpTo = onMarkReadUpTo,
            )
        }
        Row(
            modifier = Modifier.padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = chapter.localizedShortLabel(LocalResources.current),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            ChapterDateLabel(chapter.publishedAtMillis)
            if (isRead) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = stringResource(R.string.app_chapter_read),
                    tint = ReadGreen,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(22.dp),
                )
            }
            when {
                // Stesso ingombro del pulsante di download: a fine download la riga non si accorcia.
                isDownloaded -> Icon(
                    imageVector = Icons.Default.DownloadDone,
                    contentDescription = stringResource(R.string.app_chapter_downloaded),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(22.dp),
                )

                onDownload != null -> IconButton(onClick = onDownload) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = stringResource(R.string.app_download_chapter),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }

                else -> Spacer(modifier = Modifier.width(12.dp))
            }
        }
    }
}

/** Menu del tocco prolungato su un capitolo: letto o non letto a mano, senza aprirlo. */
@Composable
private fun ReadStateMenu(
    expanded: Boolean,
    isRead: Boolean,
    onDismiss: () -> Unit,
    onSetRead: (Boolean) -> Unit,
    onMarkReadUpTo: (() -> Unit)?,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(if (isRead) R.string.app_mark_unread else R.string.app_mark_read)) },
            leadingIcon = {
                Icon(if (isRead) Icons.Default.RemoveDone else Icons.Default.Done, contentDescription = null)
            },
            onClick = {
                onDismiss()
                onSetRead(!isRead)
            },
        )
        if (onMarkReadUpTo != null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.app_mark_read_up_to)) },
                leadingIcon = { Icon(Icons.Default.DoneAll, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onMarkReadUpTo()
                },
            )
        }
    }
}

@Composable
fun DownloadedChapterRow(
    chapter: DownloadedChapter,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onSetRead: ((Boolean) -> Unit)? = null,
    onMarkReadUpTo: (() -> Unit)? = null,
) {
    val containerColor = if (chapter.isRead) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    // Long-press: gestione manuale dello stato "letto" (capitolo letto altrove, o da
    // rileggere) senza doverlo aprire nel reader.
    var readMenuExpanded by remember(chapter.relativePath) { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                onClick = onOpen,
                onLongClickLabel = stringResource(R.string.app_read_state_options),
                onLongClick = if (onSetRead != null) {
                    { readMenuExpanded = true }
                } else {
                    null
                },
            ),
        color = containerColor,
    ) {
        if (onSetRead != null) {
            ReadStateMenu(
                expanded = readMenuExpanded,
                isRead = chapter.isRead,
                onDismiss = { readMenuExpanded = false },
                onSetRead = onSetRead,
                onMarkReadUpTo = onMarkReadUpTo,
            )
        }
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = localizedChapterLabel(chapter.title, LocalResources.current),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            ChapterDateLabel(chapter.publishedAtMillis)
            Box(
                modifier = Modifier.width(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    chapter.isReaderCompleted() -> {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = stringResource(R.string.common_progress_completed),
                            tint = ReadGreen,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    chapter.hasReaderProgress() -> {
                        Icon(
                            imageVector = Icons.Default.Bookmark,
                            contentDescription = chapter.readerProgressDescription(LocalResources.current),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.app_delete_chapter),
                )
            }
        }
    }
}

@Composable
fun ReaderChapterNavigationRow(
    previousChapter: ReaderChapter?,
    nextChapter: ReaderChapter?,
    onOpenPrevious: () -> Unit,
    onOpenNext: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onOpenPrevious,
            enabled = previousChapter != null,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.app_previous))
        }
        TextButton(
            onClick = onOpenNext,
            enabled = nextChapter != null,
        ) {
            Text(stringResource(R.string.app_next))
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
            )
        }
    }
}

@Composable
fun DownloadedSeriesActionBar(
    readCount: Int,
    totalCount: Int,
    firstChapter: DownloadedChapter?,
    resumeChapter: DownloadedChapter?,
    onOpenChapter: (DownloadedChapter) -> Unit,
) {
    Surface(
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = when {
                    totalCount == 0 -> stringResource(R.string.app_no_chapters_available)
                    readCount == 0 -> pluralStringResource(
                        R.plurals.app_chapters_downloaded,
                        totalCount,
                        totalCount,
                    )
                    readCount >= totalCount -> pluralStringResource(
                        R.plurals.app_series_completed,
                        totalCount,
                        readCount,
                        totalCount,
                    )
                    else -> pluralStringResource(
                        R.plurals.app_chapters_read,
                        totalCount,
                        readCount,
                        totalCount,
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { firstChapter?.let(onOpenChapter) },
                    enabled = firstChapter != null,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(stringResource(R.string.app_start_from_beginning))
                }
                FilledTonalButton(
                    onClick = { resumeChapter?.let(onOpenChapter) },
                    enabled = resumeChapter != null,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Text(stringResource(R.string.app_resume))
                }
            }
        }
    }
}

@Composable
fun NumberSettingField(
    label: String,
    value: Int,
    enabled: Boolean,
    onValueChange: (Int) -> Unit,
) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { newText ->
            val digits = newText.filter(Char::isDigit).take(3)
            text = digits
            digits.toIntOrNull()?.let(onValueChange)
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        shape = MaterialTheme.shapes.large,
    )
}

@Composable
fun SeriesActionsMenu(
    expanded: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    onShowInfo: () -> Unit,
    onDelete: () -> Unit,
    // Mostrata solo quando ci sono capitoli letti da poter liberare (altrimenti null).
    onDeleteReadChapters: (() -> Unit)? = null,
    // Mostrata solo quando ci sono capitoli ancora da leggere (altrimenti null).
    onMarkAllRead: (() -> Unit)? = null,
) {
    Box {
        IconButton(onClick = onExpand) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.app_manga_actions),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss,
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.app_info)) },
                leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                onClick = onShowInfo,
            )
            if (onMarkAllRead != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.app_mark_all_read)) },
                    leadingIcon = { Icon(Icons.Default.DoneAll, contentDescription = null) },
                    onClick = onMarkAllRead,
                )
            }
            if (onDeleteReadChapters != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.app_delete_read_chapters)) },
                    leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                    onClick = onDeleteReadChapters,
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.common_delete)) },
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                onClick = onDelete,
            )
        }
    }
}

@Composable
fun SeriesDownloadSummary(
    status: SeriesDownloadStatus,
    onStopDownloads: () -> Unit,
) {
    val supporting = when {
        status.state == WorkInfo.State.RUNNING && status.totalChapters > 0 ->
            pluralStringResource(
                R.plurals.app_download_progress,
                status.totalChapters,
                status.doneChapters,
                status.totalChapters,
            )
        status.state == WorkInfo.State.ENQUEUED || status.state == WorkInfo.State.BLOCKED ->
            if (status.requestCount > 1) {
                stringResource(R.string.app_queued_count, status.requestCount)
            } else {
                stringResource(R.string.app_queued)
            }
        else -> null
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            supporting?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (status.state == WorkInfo.State.RUNNING) {
                Spacer(modifier = Modifier.height(4.dp))
                DownloadProgressIndicator(
                    doneChapters = status.doneChapters,
                    totalChapters = status.totalChapters,
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        FilledTonalIconButton(
            onClick = onStopDownloads,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(32.dp),
            shape = MaterialTheme.shapes.medium,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
        ) {
            Icon(
                imageVector = Icons.Default.Stop,
                contentDescription = stringResource(R.string.app_stop_download),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** Finestra con la trama: dalla "i" delle card di ricerca e della barra della scheda. */
@Composable
internal fun MangaInfoDialog(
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
