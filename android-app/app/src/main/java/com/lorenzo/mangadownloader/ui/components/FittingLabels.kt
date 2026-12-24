package com.lorenzo.mangadownloader.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Margine ai lati dell'etichetta nei pulsanti di [FittingLabels]. Il contenuto è centrato,
 * quindi quando c'è posto non si nota: serve a non sprecare larghezza quando manca.
 */
val FittingLabelPadding = 4.dp

/** Icona di un `SegmentedButton` (18dp) più il distacco dal testo (8dp). */
val SegmentedIconSpace = 26.dp
val SegmentedLabelPadding = PaddingValues(horizontal = FittingLabelPadding, vertical = 8.dp)

/** Solo un argine: serve ai caratteri al massimo, dove 6sp ne valgono 12 a dimensione normale. */
private const val MinLabelSp = 6f
private const val LabelStepSp = 0.5f

/**
 * Riga di pulsanti larghi uguali, con le etichette sempre intere su una riga sola: con i
 * caratteri grandi, o su un telefono stretto, le parole finivano tagliate ("Compatt"). Se lo
 * spazio non basta spariscono prima le icone, poi il testo si rimpicciolisce quanto serve,
 * uguale in tutto il gruppo.
 *
 * @param iconSpace larghezza dell'icona più il suo distacco dal testo (0 se non c'è).
 * @param gap distanza tra un pulsante e l'altro.
 * @param content i pulsanti: riceve se mostrare le icone e lo stile da dare alle etichette.
 */
@Composable
fun FittingLabels(
    labels: List<String>,
    style: TextStyle,
    iconSpace: Dp,
    modifier: Modifier = Modifier,
    gap: Dp = 0.dp,
    content: @Composable (showIcons: Boolean, labelStyle: TextStyle) -> Unit,
) {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val buttonWidth = (maxWidth - gap * (labels.size - 1)) / labels.size
        val (showIcons, labelStyle) = remember(labels, style, iconSpace, buttonWidth, density, measurer) {
            val available = with(density) { (buttonWidth - FittingLabelPadding * 2).toPx() }
            val iconPx = with(density) { iconSpace.toPx() }
            fun widest(candidate: TextStyle) = labels.maxOf { label ->
                measurer.measure(label, candidate, softWrap = false, maxLines = 1).size.width
            }

            var fitted = style
            var width = widest(fitted)
            val iconsFit = width + iconPx <= available
            while (width > available && fitted.fontSize.value > MinLabelSp) {
                val size = fitted.fontSize.value - LabelStepSp
                fitted = fitted.copy(
                    fontSize = size.sp,
                    // Senza ridurla, coi caratteri grandi la spaziatura da sola riempie il pulsante.
                    letterSpacing = style.letterSpacing * (size / style.fontSize.value),
                )
                width = widest(fitted)
            }
            iconsFit to fitted
        }
        content(showIcons, labelStyle)
    }
}
