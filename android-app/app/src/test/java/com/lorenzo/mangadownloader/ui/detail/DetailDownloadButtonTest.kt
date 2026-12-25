package com.lorenzo.mangadownloader.ui.detail

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.lorenzo.mangadownloader.data.model.ChapterEntry
import com.lorenzo.mangadownloader.data.model.MangaDetails
import com.lorenzo.mangadownloader.data.sources.MangaSourceIds
import com.lorenzo.mangadownloader.ui.theme.MangaDownloaderTheme
import java.math.BigDecimal
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Il pulsante "Scarica…" ha un nome per TalkBack: il testo da solo Material 3 lo nasconde. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DetailDownloadButtonTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun downloadButton_isLabelledForScreenReaders() {
        val details = MangaDetails(
            sourceId = MangaSourceIds.MANGAPILL,
            title = "Berserk",
            coverUrl = null,
            mangaUrl = "https://mangapill.com/manga/1",
            chapters = listOf(
                ChapterEntry("1", BigDecimal.ONE, "https://mangapill.com/chapters/1", "berserk-1"),
            ),
        )
        composeRule.setContent {
            MangaDownloaderTheme {
                DetailScreen(
                    details = details,
                    isLoading = false,
                    padding = PaddingValues(),
                    downloadedChapterKeys = emptySet(),
                    readChapterIds = emptySet(),
                    autoDownloadEnabled = false,
                    showSourceSelector = false,
                    sourceOptions = emptyList(),
                    onOpenSourceMenu = {},
                    onSwitchSource = {},
                    showAniListTracking = false,
                    aniListTracking = null,
                    onLinkAniList = {},
                    onOpenAniListTracker = {},
                    onStart = { _, _, _ -> },
                    onReadChapter = { _, _ -> },
                    resume = null,
                    onSetChaptersRead = { _, _, _ -> },
                    onEnableAutoDownload = {},
                    tip = { Text("Suggerimento") },
                )
            }
        }
        composeRule.onNodeWithContentDescription("Scarica…").assertHasClickAction()
        composeRule.onNodeWithText("Suggerimento").assertIsDisplayed()
        composeRule.onNodeWithText("Capitolo 1").assertExists()
    }
}
