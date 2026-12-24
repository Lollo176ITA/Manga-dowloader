package com.lorenzo.mangadownloader.ui.favorites

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.domain.series.FavoriteReadingState
import com.lorenzo.mangadownloader.ui.components.icon
import com.lorenzo.mangadownloader.ui.components.iconTint

/**
 * Sceglie lo stato di lettura di un preferito: "Automatico" (deciso dalle letture) o uno dei
 * cinque stati forzati a mano. Si applica al tocco, come un menu.
 *
 * [manualState] è la scelta manuale ancora valida, `null` se lo stato è automatico.
 */
@Composable
internal fun FavoriteReadingStateDialog(
    favoriteTitle: String,
    autoState: FavoriteReadingState,
    manualState: FavoriteReadingState?,
    onSelect: (FavoriteReadingState?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.favorites_reading_state_title)) },
        shape = MaterialTheme.shapes.extraLarge,
        text = {
            // Scorre: in orizzontale o con caratteri grandi le ultime voci non ci stanno.
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .selectableGroup(),
            ) {
                Text(
                    text = favoriteTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                ReadingStateOption(
                    label = stringResource(R.string.favorites_automatic),
                    description = stringResource(R.string.favorites_automatic_now, stringResource(autoState.labelRes)),
                    icon = Icons.Default.AutoMode,
                    iconTint = MaterialTheme.colorScheme.primary,
                    selected = manualState == null,
                    onClick = { onSelect(null) },
                )
                FavoriteReadingState.entries.forEach { state ->
                    ReadingStateOption(
                        label = stringResource(state.labelRes),
                        description = state.manualHintRes()?.let { stringResource(it) },
                        icon = state.icon(),
                        iconTint = state.iconTint(),
                        selected = manualState == state,
                        onClick = { onSelect(state) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) }
        },
    )
}

/** Cosa succede dopo la scelta: "Da leggere" e "In pausa" tornano automatici leggendo. */
@StringRes
private fun FavoriteReadingState.manualHintRes(): Int? = when (this) {
    FavoriteReadingState.TO_READ, FavoriteReadingState.PAUSED -> R.string.favorites_until_resume
    else -> null
}

@Composable
private fun ReadingStateOption(
    label: String,
    description: String?,
    icon: ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(12.dp))
        Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            description?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
