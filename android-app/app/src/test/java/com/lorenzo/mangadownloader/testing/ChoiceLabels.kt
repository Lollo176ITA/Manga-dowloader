package com.lorenzo.mangadownloader.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertTrue

/** Compone [content] come con la dimensione dei caratteri di Android impostata a [fontScale]. */
@Composable
fun WithFontScale(fontScale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current.density
    CompositionLocalProvider(LocalDensity provides Density(density, fontScale), content = content)
}

/** Ogni etichetta si vede per intero: sta su una riga e non esce dal suo pulsante. */
fun assertLabelsFitTheirButtons(rule: ComposeContentTestRule, labels: List<String>) {
    rule.waitForIdle()
    labels.forEach { label ->
        val text = rule.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
        val button = checkNotNull(text.parent) { "\"$label\" non è dentro un pulsante" }
        val layouts = mutableListOf<TextLayoutResult>()
        val hasLayout = text.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        assertTrue("\"$label\" non è un testo disegnato", hasLayout == true)
        val needed = layouts.single().multiParagraph.maxIntrinsicWidth
        val left = text.positionInRoot.x
        val buttonLeft = button.positionInRoot.x
        val detail = "\"$label\": serve $needed px, testo $left+${text.size.width}, " +
            "pulsante $buttonLeft+${button.size.width}"
        assertTrue("Testo tagliato, $detail", needed <= text.size.width + 1f)
        assertTrue(
            "Testo fuori dal pulsante, $detail",
            left >= buttonLeft && left + text.size.width <= buttonLeft + button.size.width,
        )
    }
}
