package com.lorenzo.mangadownloader.ui.settings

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lorenzo.mangadownloader.ui.components.appCardColors
import com.lorenzo.mangadownloader.ui.widget.ReadingWidgetPinning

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
                    Text(
                        text = entry.summary,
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
        placeholder = { Text("Cerca nelle impostazioni") },
        singleLine = true,
        shape = CircleShape,
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "Cancella la ricerca")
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
    internal val items = mutableListOf<@Composable () -> Unit>()

    fun item(content: @Composable () -> Unit) {
        items += content
    }
}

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
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            items.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                item()
            }
        }
    }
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
) = item {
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
) = item { NavRow(title, onClick, description, enabled) }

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
 * Il segmento scelto mostra la spunta al posto della sua icona.
 */
@OptIn(ExperimentalMaterial3Api::class)
fun <T> SettingsCardScope.choiceItem(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    icon: ((T) -> ImageVector)? = null,
    footer: String? = null,
) = item {
    Column(modifier = Modifier.padding(vertical = 14.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, option ->
                val active = option == selected
                SegmentedButton(
                    selected = active,
                    onClick = { onSelect(option) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    icon = {
                        if (icon != null && !active) {
                            Icon(icon(option), contentDescription = null, modifier = Modifier.size(18.dp))
                        } else {
                            SegmentedButtonDefaults.Icon(active = active)
                        }
                    },
                    label = { Text(label(option), maxLines = 1, softWrap = false) },
                )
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
) = item {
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
        ) { Icon(Icons.Default.Remove, contentDescription = "Diminuisci: $title") }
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
        ) { Icon(Icons.Default.Add, contentDescription = "Aumenta: $title") }
    }
}

/**
 * Account AniList: stato ("Connesso come…") con Connetti/Disconnetti a destra. Il matching
 * delle singole serie vive nel dettaglio del manga (vedi `AniListTrackingRow`).
 */
fun SettingsCardScope.aniListAccountItem(
    viewerName: String?,
    isConnecting: Boolean,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
) = item {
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
            title = "Account AniList",
            description = when {
                isConnecting -> "Collegamento in corso…"
                viewerName != null -> "Connesso come $viewerName"
                else -> "Collega il tuo account per segnare su AniList ciò che leggi"
            },
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        if (viewerName == null) {
            OutlinedButton(onClick = onConnect, enabled = !isConnecting) { Text("Connetti") }
        } else {
            OutlinedButton(onClick = onDisconnect) { Text("Disconnetti") }
        }
    }
}

/**
 * Widget "Continua a leggere": chi non sa che esiste non lo va a cercare tra i widget del
 * telefono, quindi si offre da qui. Lo stato ("già nella Home") si rilegge a ogni ritorno
 * sull'app, perché l'aggiunta avviene nel dialog del launcher.
 */
fun SettingsCardScope.readingWidgetItem() = item { ReadingWidgetRow() }

@Composable
private fun ReadingWidgetRow() {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refreshTick++ }
    val placed = remember(refreshTick) { ReadingWidgetPinning.isPlaced(context) }
    val canPin = remember { ReadingWidgetPinning.canRequestPin(context) }
    NavRow(
        title = if (canPin && !placed) "Aggiungi il widget alla Home" else "Widget \"Continua a leggere\"",
        onClick = if (canPin && !placed) {
            { ReadingWidgetPinning.requestPin(context) }
        } else {
            null
        },
        description = when {
            placed -> "È già nella schermata Home. Riprendi l'ultima lettura con un tocco."
            canPin -> "Una striscia 4×1 nella schermata Home con l'ultima lettura: un tocco la riapre."
            else -> "Tieni premuto su uno spazio vuoto della schermata Home, scegli Widget e cerca MangApp."
        },
    )
}
