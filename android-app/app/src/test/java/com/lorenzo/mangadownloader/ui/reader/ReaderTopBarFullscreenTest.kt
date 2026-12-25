package com.lorenzo.mangadownloader.ui.reader

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import com.lorenzo.mangadownloader.data.model.ReaderChapter
import com.lorenzo.mangadownloader.data.model.ReaderPage
import com.lorenzo.mangadownloader.data.model.ReadingMode
import com.lorenzo.mangadownloader.ui.theme.MangaDownloaderTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A schermo intero la barra col titolo non deve lampeggiare mentre si carica il capitolo dopo. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-w411dp-h891dp-xxhdpi")
class ReaderTopBarFullscreenTest {

    @get:Rule val composeRule = createComposeRule()

    private var chapter by mutableStateOf(chapter(1))
    private var pages by mutableStateOf(pagesOf(1))
    private var isLoading by mutableStateOf(false)
    private var fullscreen by mutableStateOf(true)
    private var toggles = 0

    private fun chapter(n: Int) = ReaderChapter(title = "Capitolo $n", relativePath = "Serie/chapter_$n.cbz")

    private fun pagesOf(n: Int): List<ReaderPage> =
        List(3) { ReaderPage.Remote(url = "http://127.0.0.1:9/$n/$it.jpg", referer = "") }

    @Before
    fun setUp() {
        // L'indicatore di caricamento gira all'infinito: il tempo lo fa avanzare il test.
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MangaDownloaderTheme {
                ReaderScreen(
                    seriesTitle = "Serie",
                    chapter = chapter,
                    previousChapter = null,
                    nextChapter = null,
                    pages = pages,
                    isLoading = isLoading,
                    readingMode = ReadingMode.VERTICAL,
                    spreadPageMode = SpreadPageMode.SPLIT,
                    readerBrightnessEnabled = false,
                    readerBrightness = 1f,
                    readerPageSpacingDp = 8,
                    doubleTapZoomEnabled = false,
                    keepScreenOnEnabled = true,
                    allowLandscapeRotation = false,
                    fullscreen = fullscreen,
                    initialPageIndex = 0,
                    onBack = {},
                    onSaveStreamingChapter = null,
                    onOpenPrevious = {},
                    onOpenNext = {},
                    onPageVisible = { _, _, _ -> },
                    onToggleFullscreen = {
                        toggles++
                        fullscreen = !fullscreen
                    },
                    onRetry = {},
                    onSelectReadingMode = {},
                    onSelectSpreadPageMode = {},
                    onReaderBrightnessChange = {},
                    onReaderBrightnessChangeFinished = {},
                    onSelectReaderPageSpacing = {},
                    onToggleDoubleTapZoom = {},
                    onToggleKeepScreenOn = {},
                    onToggleAllowLandscapeRotation = {},
                    tip = { Text("Suggerimento") },
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
    }

    private fun topBar() = composeRule.onNodeWithContentDescription("Indietro")

    /** Col clock fermo le scritture di stato vanno notificate a mano, o non ricompongono. */
    private fun change(block: () -> Unit) {
        composeRule.runOnUiThread {
            block()
            Snapshot.sendApplyNotifications()
        }
    }

    private fun startLoadingNextChapter() = change {
        chapter = chapter(2)
        pages = emptyList()
        isLoading = true
    }

    @Test
    fun tip_showsOnlyWithTheControls() {
        composeRule.onNodeWithText("Suggerimento").assertDoesNotExist()

        change { fullscreen = false }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onNodeWithText("Suggerimento").assertIsDisplayed()
    }

    @Test
    fun changingChapterInFullscreen_neverShowsTheBar() {
        topBar().assertDoesNotExist()

        startLoadingNextChapter()
        repeat(5) {
            composeRule.mainClock.advanceTimeByFrame()
            topBar().assertDoesNotExist()
        }
        change {
            pages = pagesOf(2)
            isLoading = false
        }
        repeat(5) {
            composeRule.mainClock.advanceTimeByFrame()
            topBar().assertDoesNotExist()
        }
    }

    @Test
    fun tapWhileLoading_bringsTheBarBack() {
        startLoadingNextChapter()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().performTouchInput { click() }
        composeRule.mainClock.advanceTimeBy(1_000)

        assertEquals(1, toggles)
        topBar().assertExists()
    }

    @Test
    fun failedLoadInFullscreen_showsTheBar() {
        startLoadingNextChapter()
        composeRule.mainClock.advanceTimeBy(500)
        change { isLoading = false }
        composeRule.mainClock.advanceTimeBy(1_000)

        topBar().assertExists()
    }
}
