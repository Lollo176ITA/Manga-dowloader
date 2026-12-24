package com.lorenzo.mangadownloader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.MaterialTheme
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.ParentalPinEntryState
import com.lorenzo.mangadownloader.app.ParentalPinSetupMode
import com.lorenzo.mangadownloader.app.ParentalPinSetupState
import com.lorenzo.mangadownloader.data.store.FavoriteNoticeKind
import com.lorenzo.mangadownloader.data.store.FavoriteSourceNotice
import com.lorenzo.mangadownloader.data.update.AppUpdateInfo
import com.lorenzo.mangadownloader.domain.reading.localizedChapterLabel
import com.lorenzo.mangadownloader.domain.sanitizeParentalPin
import com.lorenzo.mangadownloader.ui.library.formatBytes

@Composable
fun DeleteChapterDialog(
    chapterTitle: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val title = localizedChapterLabel(chapterTitle, LocalResources.current)
    ConfirmationDialog(
        title = stringResource(R.string.app_delete_chapter),
        text = stringResource(R.string.app_delete_chapter_text, title),
        confirmLabel = stringResource(R.string.common_delete),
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
    ConfirmationDialog(
        title = stringResource(R.string.app_delete_read_chapters),
        text = pluralStringResource(
            R.plurals.app_delete_read_text,
            readCount,
            readCount,
            seriesTitle,
            formatBytes(freedBytes, LocalResources.current),
        ),
        confirmLabel = stringResource(R.string.app_delete_read_confirm),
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
        title = { Text(stringResource(R.string.app_notifications_rationale_title)) },
        text = {
            Text(stringResource(R.string.app_notifications_rationale_text))
        },
        confirmButton = {
            TextButton(onClick = onAccept) { Text(stringResource(R.string.app_turn_on)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.app_not_now)) }
        },
    )
}

/** Primo crash dopo l'installazione: chiede se mandare questo e i prossimi in automatico. */
@Composable
fun CrashReportConsentDialog(
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onDismiss: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(stringResource(R.string.app_crash_consent_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.app_crash_consent_text))
                // Senza rientro laterale: il link resta allineato al testo.
                TextButton(
                    onClick = onOpenPrivacyPolicy,
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    Text(stringResource(R.string.settings_privacy_policy))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onAccept) { Text(stringResource(R.string.app_crash_consent_send)) }
        },
        dismissButton = {
            TextButton(onClick = onDecline) { Text(stringResource(R.string.app_crash_consent_decline)) }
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
        title = { Text(stringResource(R.string.app_update_available)) },
        shape = MaterialTheme.shapes.extraLarge,
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(scrollState),
            ) {
                Text(stringResource(R.string.app_update_version, update.versionName))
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
                                text = stringResource(R.string.changelog_title),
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
                        Text(stringResource(R.string.app_update_downloading))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !isInstalling,
            ) {
                Text(stringResource(R.string.app_update_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isInstalling,
            ) {
                Text(stringResource(R.string.app_update_later))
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
        stringResource(R.string.app_pin_change_title)
    } else {
        stringResource(R.string.app_pin_setup_title)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        shape = MaterialTheme.shapes.extraLarge,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.app_pin_setup_text))
                PinTextField(
                    value = state.pin,
                    onValueChange = onPinChange,
                    label = stringResource(R.string.app_pin_label),
                )
                PinTextField(
                    value = state.confirmPin,
                    onValueChange = onConfirmPinChange,
                    label = stringResource(R.string.app_pin_confirm_label),
                )
                state.errorMessage?.let { message ->
                    Text(text = message)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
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
        title = { Text(stringResource(R.string.app_pin_entry_title)) },
        shape = MaterialTheme.shapes.extraLarge,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.app_pin_entry_text))
                PinTextField(
                    value = state.pin,
                    onValueChange = onPinChange,
                    label = stringResource(R.string.app_pin_label),
                )
                state.errorMessage?.let { message ->
                    Text(text = message)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.app_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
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
                Text(stringResource(R.string.common_cancel))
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
                    title = stringResource(R.string.app_read),
                    description = null,
                    onClick = onRead,
                )
                if (onEditReadingState != null && readingStateIcon != null) {
                    FavoriteActionRow(
                        icon = readingStateIcon,
                        title = stringResource(R.string.app_reading_state),
                        description = readingStateSummary,
                        onClick = onEditReadingState,
                    )
                }
                onEditShelves?.let { onEdit ->
                    FavoriteActionRow(
                        icon = Icons.AutoMirrored.Outlined.Label,
                        title = stringResource(R.string.app_shelves),
                        description = shelvesSummary,
                        onClick = onEdit,
                    )
                }
                // Rimozione locale e immediata (nessun fetch di rete come dal dettaglio);
                // il ripensamento passa dalla snackbar "Annulla" mostrata dal chiamante.
                FavoriteActionRow(
                    icon = Icons.Outlined.StarBorder,
                    title = stringResource(R.string.app_favorite_remove),
                    description = null,
                    onClick = onRemoveFromFavorites,
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) }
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
