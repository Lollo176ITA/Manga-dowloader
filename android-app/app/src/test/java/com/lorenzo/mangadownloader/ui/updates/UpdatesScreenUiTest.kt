package com.lorenzo.mangadownloader.ui.updates

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.lorenzo.mangadownloader.ui.theme.MangaDownloaderTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** La pagina vuota distingue "controllo spento" da "nessuna novità". */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class UpdatesScreenUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val actions = mutableListOf<String>()

    @Test
    fun checkOff_explainsItAndOffersToTurnItOn() {
        show(checkEnabled = false)

        composeRule.onNodeWithText("Nessun aggiornamento").assertDoesNotExist()
        composeRule.onNodeWithText("Attiva").performClick()

        assertEquals(listOf("enable"), actions)
    }

    @Test
    fun checkOn_offersToOpenFavorites() {
        show(checkEnabled = true)

        composeRule.onNodeWithText("Nessun aggiornamento").assertExists()
        composeRule.onNodeWithText("Vai ai preferiti").performClick()

        assertEquals(listOf("favorites"), actions)
    }

    private fun show(checkEnabled: Boolean) = composeRule.setContent {
        MangaDownloaderTheme {
            UpdatesScreen(
                events = emptyList(),
                checkEnabled = checkEnabled,
                padding = PaddingValues(),
                onSelect = {},
                onEnableCheck = { actions += "enable" },
                onOpenFavorites = { actions += "favorites" },
            )
        }
    }
}
