package com.lorenzo.mangadownloader.ui.info

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.ui.components.appCardColors

private enum class GuideTopic(@param:StringRes val title: Int, @param:StringRes val text: Int) {
    ONLINE(R.string.guide_online_title, R.string.guide_online_text),
    READ_STATE(R.string.guide_read_state_title, R.string.guide_read_state_text),
    READER(R.string.guide_reader_title, R.string.guide_reader_text),
    SHELVES(R.string.guide_shelves_title, R.string.guide_shelves_text),
    NOTIFICATIONS(R.string.guide_notifications_title, R.string.guide_notifications_text),
    ANILIST(R.string.guide_anilist_title, R.string.guide_anilist_text),
    WIDGET(R.string.guide_widget_title, R.string.guide_widget_text),
    BACKUP(R.string.guide_backup_title, R.string.guide_backup_text),
}

/** "Guida": cosa si può fare e dove si trova, per quello che il giro iniziale non spiega. */
@Composable
fun GuideScreen(padding: PaddingValues) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(GuideTopic.entries, key = { it.name }) { topic ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = appCardColors(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(topic.title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(topic.text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
