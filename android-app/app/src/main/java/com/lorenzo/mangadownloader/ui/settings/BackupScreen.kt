package com.lorenzo.mangadownloader.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.ui.components.appCardColors

/**
 * Schermata "Backup e ripristino": esporta/importa preferiti e impostazioni in un file JSON via
 * Storage Access Framework. Salvare è l'azione principale (non rischia nulla); il ripristino sta
 * sotto, con la sostituzione in rosso e in fondo. La conferma per la sostituzione (REPLACE) è
 * gestita dal chiamante (vedi `BackupActions`).
 */
@Composable
fun BackupScreen(
    padding: PaddingValues,
    onExport: () -> Unit,
    onImportMerge: () -> Unit,
    onImportReplace: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BackupContentsCard()

        val height = ButtonDefaults.MediumContainerHeight
        Button(
            onClick = onExport,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = height),
            shapes = ButtonDefaults.shapesFor(height),
            contentPadding = ButtonDefaults.contentPaddingFor(height, hasStartIcon = true),
        ) {
            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(ButtonDefaults.iconSizeFor(height)))
            Spacer(modifier = Modifier.size(ButtonDefaults.iconSpacingFor(height)))
            Text("Salva un backup", style = ButtonDefaults.textStyleFor(height))
        }

        Column {
            Text(
                text = "Ripristina da un file",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = appCardColors(),
            ) {
                RestoreRow(
                    icon = Icons.AutoMirrored.Filled.CallMerge,
                    title = "Importa e unisci",
                    description = "Aggiunge i preferiti del file a quelli che hai già",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    titleColor = MaterialTheme.colorScheme.onSurface,
                    onClick = onImportMerge,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                RestoreRow(
                    icon = Icons.Default.Restore,
                    title = "Sostituisci tutto",
                    description = "Cancella preferiti e impostazioni attuali e mette quelli del file",
                    tint = MaterialTheme.colorScheme.error,
                    titleColor = MaterialTheme.colorScheme.error,
                    onClick = onImportReplace,
                )
            }
        }
    }
}

/**
 * Cosa finisce nel file e cosa no, in due colonne: prima era una frase in cima e non si
 * capiva al volo che i progressi di lettura restano sul telefono.
 */
@Composable
private fun BackupContentsCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = appCardColors(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ContentsHeading("Nel file")
            ContentsPair("Preferiti", "Impostazioni", included = true)
            ContentsPair("Descrizioni", "Ricerche recenti", included = true)
            Spacer(modifier = Modifier.size(4.dp))
            ContentsHeading("Restano su questo telefono")
            ContentsPair("Progressi di lettura", "Capitoli scaricati", included = false)
        }
    }
}

@Composable
private fun ContentsHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ContentsPair(first: String, second: String, included: Boolean) {
    Row(modifier = Modifier.fillMaxWidth()) {
        ContentsItem(first, included, Modifier.weight(1f))
        ContentsItem(second, included, Modifier.weight(1f))
    }
}

@Composable
private fun ContentsItem(text: String, included: Boolean, modifier: Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (included) Icons.Default.CheckCircle else Icons.Default.DoNotDisturbOn,
            // Il simbolo dice "c'è / non c'è": TalkBack lo legge già dal titolo del gruppo.
            contentDescription = null,
            tint = if (included) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun RestoreRow(
    icon: ImageVector,
    title: String,
    description: String,
    tint: Color,
    titleColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor)
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
