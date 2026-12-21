package com.lorenzo.mangadownloader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.MaterialTheme
import com.lorenzo.mangadownloader.app.ParentalPinEntryState
import com.lorenzo.mangadownloader.app.ParentalPinSetupMode
import com.lorenzo.mangadownloader.app.ParentalPinSetupState
import com.lorenzo.mangadownloader.data.store.FavoriteNoticeKind
import com.lorenzo.mangadownloader.data.store.FavoriteSourceNotice
import com.lorenzo.mangadownloader.data.update.AppUpdateInfo
import com.lorenzo.mangadownloader.domain.sanitizeParentalPin
import com.lorenzo.mangadownloader.ui.library.formatBytes

@Composable
fun DeleteChapterDialog(
    chapterTitle: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    ConfirmationDialog(
        title = "Elimina capitolo",
        text = "Vuoi eliminare $chapterTitle?",
        confirmLabel = "Elimina",
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}

/**
 * Conferma per "Elimina capitoli letti": anticipa il beneficio (quanti capitoli e quanto
 * spazio liberato) e rassicura che il progresso non si perde. [freedBytes] è la somma delle
 * dimensioni dei capitoli letti, calcolata dal chiamante.
 */
@Composable
fun DeleteReadChaptersDialog(
    seriesTitle: String,
    readCount: Int,
    freedBytes: Long,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val capitoli = if (readCount == 1) "1 capitolo letto" else "$readCount capitoli letti"
    ConfirmationDialog(
        title = "Elimina capitoli letti",
        text = "Eliminerai $capitoli di $seriesTitle, liberando ${formatBytes(freedBytes)}. " +
            "Restano segnati come letti e potrai riscaricarli; il capitolo in corso e quelli " +
            "non ancora letti non vengono toccati.",
        confirmLabel = "Elimina letti",
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}

/**
 * Spiega il perché PRIMA del prompt di sistema per POST_NOTIFICATIONS (mostrato a fine
 * tutorial): una richiesta con contesto evita la negazione riflessa, che su Android
 * diventa permanente al secondo rifiuto.
 */
@Composable
fun NotificationPermissionRationaleDialog(
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        icon = {
            Icon(
                imageVector = Icons.Default.Notifications,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text("Attiva le notifiche") },
        text = {
            Text(
                "Per avvisarti quando escono nuovi capitoli dei tuoi preferiti e per " +
                    "non interrompere i download lunghi ci serve il permesso di inviarti " +
                    "notifiche. Puoi cambiare idea in qualsiasi momento dalle impostazioni.",
            )
        },
        confirmButton = {
            TextButton(onClick = onAccept) { Text("Attiva") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Non ora") }
        },
    )
}

@Composable
fun AvailableUpdateDialog(
    update: AppUpdateInfo,
    isInstalling: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val scrollState = rememberScrollState()
    val releaseNotes = update.releaseNotes
        ?.lines()
        ?.map { it.trim() }
        ?.filter { it.isNotBlank() }
        .orEmpty()

    AlertDialog(
        onDismissRequest = {
            if (!isInstalling) {
                onDismiss()
            }
        },
        // Il tap fuori non chiude: il controllo aggiornamenti è throttlato a una volta al
        // giorno, quindi un tocco a vuoto farebbe sparire l'avviso fino al giorno dopo.
        // Per uscire ci sono "Più tardi" o il tasto indietro (bloccati durante l'installazione).
        properties = DialogProperties(
            dismissOnBackPress = !isInstalling,
            dismissOnClickOutside = false,
        ),
        title = { Text("Aggiornamento disponibile") },
        shape = MaterialTheme.shapes.extraLarge,
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(scrollState),
            ) {
                Text("È disponibile la versione ${update.versionName}")
                if (releaseNotes.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Novità",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            releaseNotes.forEach { note ->
                                Text(
                                    text = "• ${note.removePrefix("-").removePrefix("•").trim()}",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
                if (isInstalling) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppLoadingIndicator(modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Scaricamento installer...")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !isInstalling,
            ) {
                Text("Aggiorna")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isInstalling,
            ) {
                Text("Più tardi")
            }
        },
    )
}

@Composable
fun ParentalPinSetupDialog(
    state: ParentalPinSetupState,
    onPinChange: (String) -> Unit,
    onConfirmPinChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val title = if (state.mode == ParentalPinSetupMode.CHANGE) {
        "Cambia PIN parental"
    } else {
        "Configura parental control"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        shape = MaterialTheme.shapes.extraLarge,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Scegli un PIN numerico di 6 cifre per proteggere Cerca.")
                PinTextField(
                    value = state.pin,
                    onValueChange = onPinChange,
                    label = "PIN",
                )
                PinTextField(
                    value = state.confirmPin,
                    onValueChange = onConfirmPinChange,
                    label = "Conferma PIN",
                )
                state.errorMessage?.let { message ->
                    Text(text = message)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Salva")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annulla")
            }
        },
    )
}

@Composable
fun ParentalPinEntryDialog(
    state: ParentalPinEntryState,
    onPinChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Inserisci PIN") },
        shape = MaterialTheme.shapes.extraLarge,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Inserisci il PIN parental di 6 cifre.")
                PinTextField(
                    value = state.pin,
                    onValueChange = onPinChange,
                    label = "PIN",
                )
                state.errorMessage?.let { message ->
                    Text(text = message)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Conferma")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annulla")
            }
        },
    )
}

/**
 * Dialog di conferma riusabile (titolo + testo + azione di conferma + "Annulla").
 * Usato da [DeleteChapterDialog] e dai dialog di eliminazione serie (libreria, archivio).
 */
@Composable
fun ConfirmationDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        shape = MaterialTheme.shapes.extraLarge,
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annulla")
            }
        },
    )
}

/** Azioni rapide su un preferito (long-press): leggi subito o rimuovi senza aprire il dettaglio. */
@Composable
fun FavoriteActionsDialog(
    title: String,
    onRead: () -> Unit,
    onRemoveFromFavorites: () -> Unit,
    onDismiss: () -> Unit,
    // Avviso sull'approvvigionamento: qui c'è lo spazio per il testo esteso che sulla card
    // sta solo come icona.
    notice: FavoriteSourceNotice? = null,
    // Scaffali: riga mostrata solo se il chiamante gestisce gli scaffali.
    shelvesSummary: String? = null,
    onEditShelves: (() -> Unit)? = null,
    // Stato di lettura: riga mostrata solo se il chiamante lo gestisce.
    readingStateSummary: String? = null,
    readingStateIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onEditReadingState: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        shape = MaterialTheme.shapes.extraLarge,
        text = {
            Column {
                notice?.let {
                    Text(
                        text = it.label(LocalResources.current),
                        style = MaterialTheme.typography.bodyMedium,
                        color = when (it.kind) {
                            FavoriteNoticeKind.UNREACHABLE -> MaterialTheme.colorScheme.error
                            FavoriteNoticeKind.SOURCE_SWITCHED ->
                                MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                FavoriteActionRow(
                    icon = Icons.Default.PlayArrow,
                    title = "Leggi",
                    description = null,
                    onClick = onRead,
                )
                if (onEditReadingState != null && readingStateIcon != null) {
                    FavoriteActionRow(
                        icon = readingStateIcon,
                        title = "Stato",
                        description = readingStateSummary,
                        onClick = onEditReadingState,
                    )
                }
                onEditShelves?.let { onEdit ->
                    FavoriteActionRow(
                        icon = Icons.AutoMirrored.Outlined.Label,
                        title = "Scaffali",
                        description = shelvesSummary,
                        onClick = onEdit,
                    )
                }
                // Rimozione locale e immediata (nessun fetch di rete come dal dettaglio);
                // il ripensamento passa dalla snackbar "Annulla" mostrata dal chiamante.
                FavoriteActionRow(
                    icon = Icons.Outlined.StarBorder,
                    title = "Rimuovi dai preferiti",
                    description = null,
                    onClick = onRemoveFromFavorites,
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Chiudi") }
        },
    )
}

@Composable
private fun FavoriteActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String?,
    onClick: () -> Unit,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Campo di testo per un PIN numerico (mascherato, tastiera numerica). Riusato dai dialog parental. */
@Composable
private fun PinTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val textState = rememberTextFieldState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    // Ultimo PIN scambiato col controller: distingue le sue modifiche (l'azzeramento dopo un
    // PIN sbagliato) dall'eco di quello che si è appena digitato, che non va riscritto.
    var synced by remember { mutableStateOf(value) }
    LaunchedEffect(textState) {
        snapshotFlow { textState.text.toString() }.collect { text ->
            if (text != synced) {
                synced = text
                currentOnValueChange(text)
            }
        }
    }
    LaunchedEffect(value) {
        if (value != synced) {
            synced = value
            textState.setTextAndPlaceCursorAtEnd(value)
        }
    }
    OutlinedSecureTextField(
        state = textState,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        inputTransformation = PinInputTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
    )
}

/** Solo cifre e al massimo la lunghezza del PIN, con la stessa regola del controller. */
private val PinInputTransformation = InputTransformation {
    val text = asCharSequence().toString()
    val clean = sanitizeParentalPin(text)
    if (clean != text) replace(0, length, clean)
}
