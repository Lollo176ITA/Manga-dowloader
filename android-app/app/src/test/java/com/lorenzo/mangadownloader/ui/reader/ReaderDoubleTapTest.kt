package com.lorenzo.mangadownloader.ui.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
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

/**
 * "Doppio tap" acceso o spento dal pannello deve valere subito, anche se la pagina è già stata
 * toccata: Compose avvia i gesti al primo tocco e continuava a usare il valore di allora.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-w411dp-h891dp-xxhdpi")
class ReaderDoubleTapTest {

    @get:Rule val composeRule = createComposeRule()

    private var doubleTapZoom by mutableStateOf(false)
    private var readingMode by mutableStateOf(ReadingMode.VERTICAL)
    private var fullscreen by mutableStateOf(true)
    private var toggles = 0

    private val chapter = ReaderChapter(title = "Capitolo 1", relativePath = "Serie/chapter_1.cbz")

    private val pages: List<ReaderPage> =
        List(3) { ReaderPage.Remote(url = "http://127.0.0.1:9/$it.jpg", referer = "") }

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
                    isLoading = false,
                    readingMode = readingMode,
                    spreadPageMode = SpreadPageMode.SPLIT,
                    readerBrightnessEnabled = false,
                    readerBrightness = 1f,
                    readerPageSpacingDp = 8,
                    doubleTapZoomEnabled = doubleTapZoom,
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
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
    }

    /** Col clock fermo le scritture di stato vanno notificate a mano, o non ricompongono. */
    private fun change(block: () -> Unit) {
        composeRule.runOnUiThread {
            block()
            Snapshot.sendApplyNotifications()
        }
        composeRule.mainClock.advanceTimeBy(1_000)
    }

    /** Vicino al bordo: in mezzo c'è la scheda "Tocca per riprovare", senza rete le pagine falliscono. */
    private fun TouchInjectionScope.emptyArea() = percentOffset(0.05f, 0.5f)

    private fun tapPage() {
        composeRule.onRoot().performTouchInput { click(emptyArea()) }
        composeRule.mainClock.advanceTimeBy(1_000)
    }

    /** Due tocchi: con lo zoom attivo ingrandiscono, senza sono due cambi di schermo intero. */
    private fun togglesFromDoubleTap(): Int {
        val before = toggles
        composeRule.onRoot().performTouchInput { doubleClick(emptyArea()) }
        composeRule.mainClock.advanceTimeBy(1_000)
        return toggles - before
    }

    @Test
    fun vertical_theSettingAppliesAfterThePageWasTouched() = checkSettingAppliesAtOnce()

    @Test
    fun paged_theSettingAppliesAfterThePageWasTouched() {
        change { readingMode = ReadingMode.PAGED }
        checkSettingAppliesAtOnce()
    }

    private fun checkSettingAppliesAtOnce() {
        tapPage()
        assertEquals(1, toggles)

        change { doubleTapZoom = true }
        assertEquals("Acceso: ingrandisce", 0, togglesFromDoubleTap())

        change { doubleTapZoom = false }
        assertEquals("Spento: due tocchi singoli", 2, togglesFromDoubleTap())
    }
}
