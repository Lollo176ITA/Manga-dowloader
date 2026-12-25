package com.lorenzo.mangadownloader.ui.tutorial

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.app.TutorialStep
import com.lorenzo.mangadownloader.ui.components.appCardColors

private const val SCRIM_ALPHA = 0.6f

@get:StringRes
private val TutorialStep.titleRes: Int
    get() = when (this) {
        TutorialStep.SEARCH -> R.string.common_search
        TutorialStep.FAVORITES -> R.string.common_favorites
        TutorialStep.LIBRARY -> R.string.common_library
        TutorialStep.SETTINGS -> R.string.common_settings
    }

@get:StringRes
private val TutorialStep.textRes: Int
    get() = when (this) {
        TutorialStep.SEARCH -> R.string.tutorial_search_text
        TutorialStep.FAVORITES -> R.string.tutorial_favorites_text
        TutorialStep.LIBRARY -> R.string.tutorial_library_text
        TutorialStep.SETTINGS -> R.string.tutorial_settings_text
    }

/**
 * Tappa del giro iniziale sopra la tab che descrive: la scurisce e la spiega in una card in
 * basso. Va nel contenuto dello Scaffold, così le barre restano accese e mostrano dove si è.
 */
@Composable
fun TutorialOverlay(
    step: TutorialStep,
    padding: PaddingValues,
    onNext: () -> Unit,
    onSkip: () -> Unit,
) {
    val isLast = step == TutorialStep.entries.last()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA))
            .padding(padding)
            .padding(16.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            colors = appCardColors(),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                // Con i caratteri grandi scorre il testo: i pulsanti restano sempre in vista.
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        // TalkBack legge da solo ogni tappa nuova.
                        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(step.titleRes),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { heading() },
                        )
                        Text(
                            text = stringResource(
                                R.string.tutorial_progress,
                                step.ordinal + 1,
                                TutorialStep.entries.size,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = stringResource(step.textRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    horizontalArrangement = if (isLast) Arrangement.End else Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!isLast) {
                        TextButton(onClick = onSkip) { Text(stringResource(R.string.tutorial_skip)) }
                    }
                    Button(onClick = onNext) {
                        Text(stringResource(if (isLast) R.string.tutorial_finish else R.string.tutorial_next))
                    }
                }
            }
        }
    }
}

/** Durante il giro barre e schermata si vedono ma non rispondono, nemmeno a TalkBack. */
fun Modifier.inertDuringTutorial(active: Boolean): Modifier = if (!active) {
    this
} else {
    this
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
        }
        .clearAndSetSemantics { }
}
