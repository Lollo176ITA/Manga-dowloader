package com.lorenzo.mangadownloader.ui.updates

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.lorenzo.mangadownloader.data.store.FavoriteUpdateEvent
import com.lorenzo.mangadownloader.ui.theme.MangaDownloaderTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Una schermata intera in inglese: testi dalle risorse ed etichetta salvata tradotta. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en")
class UpdatesScreenEnglishUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rowsAndHeadersAreInEnglish() {
        composeRule.setContent {
            MangaDownloaderTheme {
                UpdatesScreen(
                    events = listOf(
                        FavoriteUpdateEvent(
                            identityKey = "k",
                            title = "Berserk",
                            chapterLabel = "Capitolo 381",
                            chapterNumber = "381",
                            timestampMillis = System.currentTimeMillis(),
                        ),
                    ),
                    checkEnabled = true,
                    padding = PaddingValues(),
                    onSelect = {},
                    onEnableCheck = {},
                    onOpenFavorites = {},
                )
            }
        }

        composeRule.onNodeWithText("Today").assertExists()
        composeRule.onNodeWithText("New: Chapter 381").assertExists()
    }
}
