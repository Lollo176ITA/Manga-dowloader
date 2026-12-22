package com.lorenzo.mangadownloader.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.ui.components.FittingLabels
import com.lorenzo.mangadownloader.ui.components.SegmentedIconSpace
import com.lorenzo.mangadownloader.ui.components.SegmentedLabelPadding
import com.lorenzo.mangadownloader.ui.components.appCardColors
import com.lorenzo.mangadownloader.ui.widget.ReadingWidgetPinning
import kotlinx.coroutines.delay

/** Opacità del testo di una riga che dipende da un'altra impostazione spenta. */
private const val DisabledAlpha = 0.45f

// --- Radice: elenco delle categorie ----------------------------------------------------------

/** Una riga della radice: categoria (o risultato di ricerca) con riepilogo e freccia. */
class SettingsEntry(
    val title: String,
    val summary: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    /** Il riepilogo va in colore d'errore (es. una fonte in manutenzione). */
    val isWarning: Boolean = false,
)

/**
 * Gruppo di categorie: righe segmentate M3 Expressive (angoli grandi solo in cima e in fondo,
 * piccolo gap tra l'una e l'altra), icona su un cerchio pieno, riepilogo dei valori attuali e
 * freccia che dice "si apre".
 */
@Composable
fun SettingsEntryGroup(entries: List<SettingsEntry>, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        entries.forEachIndexed { index, entry ->
            SegmentedListItem(
                onClick = entry.onClick,
                shapes = ListItemDefaults.segmentedShapes(index = index, count = entries.size),
                colors = ListItemDefaults.segmentedColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                // Di default, con il riepilogo su due righe, icona e freccia salgono in alto e
                // sembrano decentrate: qui stanno sempre a metà riga.
                verticalAlignment = Alignment.CenterVertically,
                leadingContent = { CategoryBadge(entry.icon) },
                supportingContent = {
                    // Una riga sola: col testo grande del telefono il riepilogo finisce coi
                    // puntini invece di andare a capo, e l'elenco tiene l'altezza.
                    Text(
                        text = entry.summary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (entry.isWarning) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                },
                trailingContent = {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                },
            ) { Text(entry.title, style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/**
 * Icona della categoria su un cerchio: in chiaro pieno `primary`, in scuro il contenitore
 * tonale (un cerchio `primary` acceso su fondo scuro abbaglia). Un colore solo per tutte:
 * la differenza la fanno icona e testo, non un arcobaleno.
 */
@Composable
private fun CategoryBadge(icon: ImageVector) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val container = if (dark) colors.primaryContainer else colors.primary
    val content = if (dark) colors.onPrimaryContainer else colors.onPrimary
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(container, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
    }
}

/** Campo "Cerca nelle impostazioni" in cima alla radice: pillola piena, niente bordo. */
@Composable
fun SettingsSearchField(query: String, onQueryChange: (String) -> Unit) {
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(R.string.settings_search_placeholder)) },
        singleLine = true,
        shape = CircleShape,
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.settings_search_clear))
                }
            }
        } else {
            null
        },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

// --- Sotto-pagine: una card con le righe separate da divisori ---------------------------------

/** Raccoglie le righe di una [SettingsCard], così i divisori vanno solo *tra* le righe visibili. */
class SettingsCardScope internal constructor() {
    internal val items = mutableListOf<Pair<String?, @Composable () -> Unit>>()

    /** [key] identifica la riga per la ricerca (vedi [SettingsHighlight]); di solito il titolo. */
    fun item(key: String? = null, content: @Composable () -> Unit) {
        items += key to content
    }
}

/**
 * Voce da evidenziare, arrivando da un risultato della ricerca: la riga con quella chiave
 * scorre in vista e si illumina per un attimo, poi [onShown] la consuma.
 */
class SettingsHighlight(val key: String, val onShown: () -> Unit)

val LocalSettingsHighlight = staticCompositionLocalOf<SettingsHighlight?> { null }

/**
 * Card di una sotto-pagina: tutte le voci della categoria in un contenitore solo, separate da
 * un divisore sottile. Compatta: la pagina sta quasi sempre in una schermata.
 */
@Composable
fun SettingsCard(modifier: Modifier = Modifier, content: SettingsCardScope.() -> Unit) {
    val items = SettingsCardScope().apply(content).items
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = appCardColors(),
    ) {
        val highlight = LocalSettingsHighlight.current
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            items.forEachIndexed { index, (key, item) ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
                val target = highlight?.takeIf { key != null && it.key == key }
                Box(
                    modifier = Modifier
                        .then(if (target != null) Modifier.highlightOnce(target) else Modifier)
                        .padding(horizontal = 16.dp),
                ) { item() }
            }
        }
    }
}

/** Porta la riga in vista e la illumina col colore primario, che poi sfuma. */
@Composable
private fun Modifier.highlightOnce(target: SettingsHighlight): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val glow = remember { Animatable(0f) }
    val fade = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    LaunchedEffect(target) {
        requester.bringIntoView()
        glow.snapTo(1f)
        delay(700)
        glow.animateTo(0f, fade)
        target.onShown()
    }
    val color = MaterialTheme.colorScheme.primary
    return bringIntoViewRequester(requester)
        .drawBehind { drawRect(color.copy(alpha = 0.18f * glow.value)) }
}

/** Titolo, descrizione e avviso (in colore d'errore) di una riga. */
@Composable
private fun RowTexts(
    title: String,
    description: String?,
    warning: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (description != null) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (warning != null) {
            Text(
                text = warning,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/**
 * Riga con interruttore: l'intera riga commuta e TalkBack la annuncia come un unico elemento
 * "titolo, descrizione, interruttore attivato" (lo Switch non ha un handler proprio).
 * [enabled] `false` = la riga dipende da un'altra impostazione spenta, o è imposta: si legge
 * ma non si tocca.
 */
fun SettingsCardScope.switchItem(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    description: String? = null,
    warning: String? = null,
    enabled: Boolean = true,
) = item(key = title) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                enabled = enabled,
                role = Role.Switch,
            )
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowTexts(
            title = title,
            description = description,
            warning = warning,
            modifier = Modifier
                .weight(1f)
                .alpha(if (enabled) 1f else DisabledAlpha),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** Riga che apre qualcosa (freccia a destra) o, con [onClick] `null`, mostra solo un'informazione. */
fun SettingsCardScope.navItem(
    title: String,
    onClick: (() -> Unit)?,
    description: String? = null,
    enabled: Boolean = true,
) = item(key = title) { NavRow(title, onClick, description, enabled) }

@Composable
private fun NavRow(title: String, onClick: (() -> Unit)?, description: String?, enabled: Boolean = true) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier)
            .padding(vertical = 12.dp)
            .alpha(if (enabled) 1f else DisabledAlpha),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowTexts(title = title, description = description, modifier = Modifier.weight(1f))
        if (onClick != null) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Scelta singola tra poche opzioni (tema, densità, animazioni, modalità di lettura, …): titolo
 * piccolo sopra, bottoni a segmenti, nota sotto che spiega l'effetto della scelta corrente.
 * Il segmento scelto mostra la spunta al posto della sua icona; se le etichette non ci stanno
 * le icone spariscono (vedi [FittingLabels]).
 */
@OptIn(ExperimentalMaterial3Api::class)
fun <T> SettingsCardScope.choiceItem(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    icon: ((T) -> ImageVector)? = null,
    footer: String? = null,
) = item(key = title) {
    Column(modifier = Modifier.padding(vertical = 14.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        FittingLabels(
            labels = options.map { label(it) },
            style = MaterialTheme.typography.labelLarge,
            iconSpace = SegmentedIconSpace,
        ) { showIcons, labelStyle ->
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                options.forEachIndexed { index, option ->
                    val active = option == selected
                    SegmentedButton(
                        selected = active,
                        onClick = { onSelect(option) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                        contentPadding = SegmentedLabelPadding,
                        icon = {
                            if (!showIcons) {
                                // Niente icona: l'opzione scelta resta riconoscibile dal riempimento.
                            } else if (icon != null && !active) {
                                Icon(icon(option), contentDescription = null, modifier = Modifier.size(18.dp))
                            } else {
                                SegmentedButtonDefaults.Icon(active = active)
                            }
                        },
                        label = { Text(label(option), style = labelStyle, maxLines = 1, softWrap = false) },
                    )
                }
            }
        }
        if (footer != null) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** Numero piccolo (capitoli da scaricare/tenere) con − e + nella riga, al posto di un campo di testo. */
fun SettingsCardScope.stepperItem(
    title: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    min: Int,
    max: Int = 99,
    enabled: Boolean = true,
) = item(key = title) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowTexts(
            title = title,
            description = null,
            modifier = Modifier
                .weight(1f)
                .alpha(if (enabled) 1f else DisabledAlpha),
        )
        FilledTonalIconButton(
            onClick = { onValueChange((value - 1).coerceAtLeast(min)) },
            enabled = enabled && value > min,
        ) { Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.settings_decrease, title)) }
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .widthIn(min = 28.dp)
                .alpha(if (enabled) 1f else DisabledAlpha),
        )
        FilledTonalIconButton(
            onClick = { onValueChange((value + 1).coerceAtMost(max)) },
            enabled = enabled && value < max,
        ) { Icon(Icons.Default.Add, contentDescription = stringResource(R.string.settings_increase, title)) }
    }
}

/**
 * Account AniList: stato ("Connesso come…") con Connetti/Disconnetti a destra. Il matching
 * delle singole serie vive nel dettaglio del manga (vedi `AniListTrackingRow`).
 */
fun SettingsCardScope.aniListAccountItem(
    title: String,
    viewerName: String?,
    isConnecting: Boolean,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
) = item(key = title) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.AccountCircle,
            contentDescription = null,
            tint = if (viewerName != null) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(40.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        RowTexts(
            title = title,
            description = when {
                isConnecting -> stringResource(R.string.settings_anilist_connecting)
                viewerName != null -> stringResource(R.string.settings_connected_as, viewerName)
                else -> stringResource(R.string.settings_anilist_account_desc)
            },
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        if (viewerName == null) {
            // Tonale: con il contorno, in Material 1.5 il testo è grigio e l'unica azione
            // della pagina sembrava spenta.
            FilledTonalButton(onClick = onConnect, enabled = !isConnecting) { Text(stringResource(R.string.settings_connect)) }
        } else {
            OutlinedButton(onClick = onDisconnect) { Text(stringResource(R.string.settings_disconnect)) }
        }
    }
}

/**
 * Widget "Continua a leggere": chi non sa che esiste non lo va a cercare tra i widget del
 * telefono, quindi si offre da qui. Lo stato ("già nella Home") si rilegge a ogni ritorno
 * sull'app, perché l'aggiunta avviene nel dialog del launcher.
 */
fun SettingsCardScope.readingWidgetItem() = item(key = ReadingWidgetKey) { ReadingWidgetRow() }

/** Chiave fissa: il titolo della riga cambia a seconda che il widget sia già nella Home. */
const val ReadingWidgetKey = "widget"

@Composable
private fun ReadingWidgetRow() {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refreshTick++ }
    val placed = remember(refreshTick) { ReadingWidgetPinning.isPlaced(context) }
    val canPin = remember { ReadingWidgetPinning.canRequestPin(context) }
    NavRow(
        title = stringResource(
            if (canPin && !placed) R.string.settings_widget_add else R.string.settings_widget_title,
        ),
        onClick = if (canPin && !placed) {
            { ReadingWidgetPinning.requestPin(context) }
        } else {
            null
        },
        description = when {
            placed -> stringResource(R.string.settings_widget_placed_desc)
            canPin -> stringResource(R.string.settings_widget_pin_desc)
            else -> stringResource(R.string.settings_widget_manual_desc)
        },
    )
}
