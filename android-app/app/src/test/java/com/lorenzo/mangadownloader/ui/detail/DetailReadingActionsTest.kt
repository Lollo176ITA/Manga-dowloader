package com.lorenzo.mangadownloader.ui.detail

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.lorenzo.mangadownloader.data.library.DownloadStorage
import com.lorenzo.mangadownloader.data.model.ChapterEntry
import com.lorenzo.mangadownloader.data.model.MangaDetails
import com.lorenzo.mangadownloader.data.sources.MangaSourceIds
import com.lorenzo.mangadownloader.domain.series.DetailResume
import com.lorenzo.mangadownloader.testing.saveScreenshot
import com.lorenzo.mangadownloader.ui.components.SynopsisAction
import com.lorenzo.mangadownloader.ui.theme.MangaDownloaderTheme
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-w411dp-h891dp-xxhdpi")
class DetailReadingActionsTest {

    @get:Rule val composeRule = createComposeRule()

    private val chapters = (1..6).map { ChapterEntry("$it", BigDecimal(it), "https://mangapill.com/chapters/$it", "t-$it") }
    private var opened: ChapterEntry? = null
    private val marked = mutableListOf<Pair<List<String>, Boolean>>()

    private fun manga(description: String?) = MangaDetails(
        sourceId = MangaSourceIds.MANGAPILL,
        title = "Berserk",
        coverUrl = null,
        mangaUrl = "https://mangapill.com/manga/1",
        chapters = chapters,
        description = description,
    )

    private fun show(
        resume: DetailResume?,
        readIds: Set<String> = emptySet(),
        downloadedKeys: Set<String> = emptySet(),
    ) {
        composeRule.setContent {
            MangaDownloaderTheme {
                DetailScreen(
                    details = manga(description = "Gatsu, il Guerriero Nero, cerca vendetta."),
                    isLoading = false,
                    padding = PaddingValues(),
                    downloadedChapterKeys = downloadedKeys,
                    readChapterIds = readIds,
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
                    onReadChapter = { _, chapter -> opened = chapter },
                    resume = resume,
                    onSetChaptersRead = { _, items, read -> marked += items.map { it.numberText } to read },
                    onEnableAutoDownload = {},
                )
            }
        }
    }

    @Test
    fun coverAction_saysWhereAndOpensThatChapter() {
        show(DetailResume(chapters[2], pageIndex = 4, pageCount = 20))
        saveScreenshot(composeRule, "detail-resume")
        composeRule.onNodeWithContentDescription("Continua a leggere: Capitolo 3 · pagina 5 di 20").performClick()
        assertEquals("3", opened?.numberText)
    }

    @Test
    fun caughtUp_hasNoCoverAction() {
        show(resume = null)
        composeRule.onNodeWithContentDescription("a leggere", substring = true).assertDoesNotExist()
    }

    @Test
    fun synopsis_opensFromTheInfoIconAndCloses() {
        composeRule.setContent {
            MangaDownloaderTheme { SynopsisAction(manga(description = "Gatsu cerca <br>vendetta.")) }
        }
        composeRule.onNodeWithContentDescription("Trama").performClick()
        composeRule.onNodeWithText("Gatsu cerca \nvendetta.").assertExists()
        composeRule.onNodeWithText("Chiudi").performClick()
        composeRule.onNodeWithText("Gatsu cerca \nvendetta.").assertDoesNotExist()
    }

    @Test
    fun withoutSynopsis_hasNoInfoIcon() {
        composeRule.setContent { MangaDownloaderTheme { SynopsisAction(manga(description = " ")) } }
        composeRule.onNodeWithContentDescription("Trama").assertDoesNotExist()
    }

    @Test
    fun downloadedRow_isAsTallAsTheOthers() {
        show(resume = null, downloadedKeys = setOf(DownloadStorage.stableChapterId(chapters[0])))
        saveScreenshot(composeRule, "detail-downloaded-row")
        val (downloaded, other) = listOf("Capitolo 1", "Capitolo 2").map {
            composeRule.onNodeWithText(it).fetchSemanticsNode().size.height
        }
        assertEquals(other, downloaded)
    }

    @Test
    fun longPress_marksUpToHereSkippingTheOnesAlreadyRead() {
        show(DetailResume(chapters[1]), readIds = setOf(DownloadStorage.stableChapterId(chapters[0])))
        composeRule.onNodeWithText("Capitolo 3").performTouchInput { longClick() }
        composeRule.onNodeWithText("Segna come letti fino a qui").performClick()
        assertEquals(listOf(listOf("2", "3") to true), marked)
    }

    @Test
    fun longPress_onAReadChapter_marksItUnread() {
        show(DetailResume(chapters[1]), readIds = setOf(DownloadStorage.stableChapterId(chapters[0])))
        composeRule.onNodeWithText("Capitolo 1").performTouchInput { longClick() }
        composeRule.onNodeWithText("Segna come non letto").performClick()
        assertEquals(listOf(listOf("1") to false), marked)
    }
}
