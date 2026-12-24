package com.lorenzo.mangadownloader.ui.reader

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.annotation.ExperimentalCoilApi
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import com.lorenzo.mangadownloader.data.model.ReaderChapter
import com.lorenzo.mangadownloader.data.model.ReaderPage
import com.lorenzo.mangadownloader.data.model.ReadingMode
import com.lorenzo.mangadownloader.ui.theme.MangaDownloaderTheme
import java.io.IOException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Dove riparte il lettore quando viene ricreato (rotazione, cambio di modalità, chiusura e
 * riapertura, capitolo dopo) e quando la pagina in vista può segnare letto il capitolo. Come nel
 * ViewModel, la pagina iniziale segue quella in vista.
 */
@OptIn(ExperimentalCoilApi::class, DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-w891dp-h891dp-mdpi")
class ReaderPositionTest {

    @get:Rule val composeRule = createComposeRule()

    private data class Visible(val chapter: String, val page: Int, val count: Int, val allowCompletion: Boolean)

    private val portrait = DpSize(400.dp, 800.dp)
    private val landscape = DpSize(800.dp, 400.dp)

    /** Letta solo alla composizione da zero: l'Activity girata è un'Activity nuova. */
    private var size = portrait
    private var open by mutableStateOf(true)
    private var chapter by mutableStateOf(chapter(1))
    private var pages by mutableStateOf(pagesOf(1, 30))
    private var readingMode by mutableStateOf(ReadingMode.VERTICAL)
    private var fullscreen by mutableStateOf(false)
    private var initialPageIndex by mutableIntStateOf(0)

    /** Altezza delle immagini, larghe 400; `null` = la pagina non si carica. */
    private var imageHeight: Int? = 700
    private val visible = mutableListOf<Visible>()

    private fun chapter(n: Int) = ReaderChapter(title = "Capitolo $n", relativePath = "Serie/chapter_$n.cbz")

    private fun pagesOf(chapter: Int, count: Int): List<ReaderPage> =
        List(count) { ReaderPage.Remote(url = "http://127.0.0.1:9/$chapter/$it.jpg", referer = "") }

    @Before
    fun setUp() {
        composeRule.mainClock.autoAdvance = false
        val context = ApplicationProvider.getApplicationContext<Context>()
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(context).components {
                add(
                    Interceptor { chain ->
                        val height = imageHeight
                        if (height == null) {
                            ErrorResult(null, chain.request, IOException("senza rete"))
                        } else {
                            SuccessResult(ColorImage(0xFF00FF00.toInt(), 400, height), chain.request, DataSource.MEMORY)
                        }
                    },
                )
            }.build(),
        )
    }

    @After
    fun tearDown() = SingletonImageLoader.reset()

    @Composable
    private fun Reader() {
        val screenSize = remember { size }
        // Come MainActivity: lo stato salvabile del lettore sopravvive alla sua chiusura.
        val holder = rememberSaveableStateHolder()
        MangaDownloaderTheme {
            if (!open) return@MangaDownloaderTheme
            holder.SaveableStateProvider("Reader") {
                Box(Modifier.requiredSize(screenSize)) {
                    ReaderScreen(
                        seriesTitle = "Serie",
                        chapter = chapter,
                        previousChapter = null,
                        nextChapter = null,
                        pages = pages,
                        isLoading = false,
                        readingMode = readingMode,
                        spreadPageMode = SpreadPageMode.FIT,
                        readerBrightnessEnabled = false,
                        readerBrightness = 1f,
                        readerPageSpacingDp = 0,
                        doubleTapZoomEnabled = false,
                        keepScreenOnEnabled = true,
                        allowLandscapeRotation = true,
                        fullscreen = fullscreen,
                        initialPageIndex = initialPageIndex,
                        onBack = {},
                        onSaveStreamingChapter = null,
                        onOpenPrevious = {},
                        onOpenNext = {},
                        onPageVisible = { page, count, allowCompletion ->
                            visible += Visible(chapter.title, page, count, allowCompletion)
                            initialPageIndex = page
                        },
                        onToggleFullscreen = { fullscreen = !fullscreen },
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
        }
    }

    private fun start(): StateRestorationTester {
        val tester = StateRestorationTester(composeRule)
        tester.setContent { Reader() }
        settle()
        return tester
    }

    /** Col clock fermo non ci sarebbero i fotogrammi per smontare il contenuto e rimontarlo. */
    private fun StateRestorationTester.recreate() {
        composeRule.mainClock.autoAdvance = true
        emulateSavedInstanceStateRestore()
        composeRule.mainClock.autoAdvance = false
        settle()
    }

    private fun settle() = repeat(4) { composeRule.mainClock.advanceTimeBy(500) }

    private fun change(block: () -> Unit) {
        composeRule.runOnUiThread {
            block()
            Snapshot.sendApplyNotifications()
        }
        settle()
    }

    private fun scrubTo(page: Int) {
        composeRule.onNodeWithContentDescription("Scorrimento rapido pagine")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(page.toFloat()) }
        change {}
    }

    private fun drag(dx: Float = 0f, dy: Float = 0f) {
        composeRule.onRoot().performTouchInput {
            swipe(center, center.copy(x = center.x + dx, y = center.y + dy), durationMillis = 600)
        }
        settle()
    }

    /** Quota della pagina [page] (su [imageHeight] note) già passata sopra il margine alto. */
    private fun fractionAboveTop(): Float {
        val root = composeRule.onRoot().fetchSemanticsNode().size
        val frameTop = (root.height - size.height.value) / 2f
        val top = frameTop + TopPadding
        val page = composeRule.onAllNodesWithContentDescription(chapter.title).fetchSemanticsNodes()
            .first { it.positionInRoot.y <= top + 1f && it.positionInRoot.y + it.size.height > top + 1f }
        return (top - page.positionInRoot.y) / page.size.height
    }

    // --- Ricreazione dell'Activity ---

    @Test
    fun vertical_recreation_keepsThePageInView() {
        initialPageIndex = 9
        val tester = start()
        scrubTo(15)
        drag(dy = -200f)
        val before = visible.last().page
        val fraction = fractionAboveTop()
        assertTrue("scorsa in avanti: $before", before >= 15)
        assertTrue("dentro la pagina: $fraction", fraction > 0.1f)

        visible.clear()
        tester.recreate()

        assertEquals(before, visible.last().page)
        assertEquals(fraction, fractionAboveTop(), 0.02f)
        assertTrue("ricreare non è leggere", visible.none { it.allowCompletion })
    }

    @Test
    fun vertical_rotationInsideATallPage_keepsTheSamePointOfThePage() {
        imageHeight = 6_000
        pages = pagesOf(1, 5)
        initialPageIndex = 2
        val tester = start()
        repeat(6) { drag(dy = -390f) }
        val fraction = fractionAboveTop()
        assertTrue("a metà pagina: $fraction", fraction in 0.2f..0.8f)

        size = landscape
        tester.recreate()

        assertEquals(2, visible.last().page)
        assertEquals(fraction, fractionAboveTop(), 0.02f)
    }

    @Test
    fun vertical_recreation_keepsTheResumePill() {
        val tester = start()
        scrubTo(15)
        scrubTo(4)
        composeRule.onNodeWithContentDescription("Torna a pagina 16").assertExists()

        tester.recreate()

        composeRule.onNodeWithContentDescription("Torna a pagina 16").assertExists()
        assertEquals(4, visible.last().page)
    }

    @Test
    fun paged_recreation_keepsPageAndResumePill() {
        readingMode = ReadingMode.PAGED
        val tester = start()
        scrubTo(15)
        scrubTo(4)

        tester.recreate()

        assertEquals(4, visible.last().page)
        composeRule.onNodeWithContentDescription("Torna a pagina 16").assertExists()
    }

    // --- Chiuso e riaperto sullo stesso capitolo, segnato non letto nel frattempo ---

    @Test
    fun vertical_reopenedAfterMarkUnread_startsFromTheBeginning() = checkReopenStartsOver()

    @Test
    fun paged_reopenedAfterMarkUnread_startsFromTheBeginning() {
        readingMode = ReadingMode.PAGED
        checkReopenStartsOver()
    }

    private fun checkReopenStartsOver() {
        start()
        scrubTo(29)
        assertEquals(29, visible.last().page)
        change { open = false }

        visible.clear()
        change {
            initialPageIndex = 0
            open = true
        }

        assertEquals(setOf(0), visible.map { it.page }.toSet())
        composeRule.onNodeWithContentDescription("Torna a pagina 30").assertDoesNotExist()
    }

    // --- Cambio di modalità ---

    @Test
    fun switchingMode_doesNotRepeatAnOldScrub() {
        readingMode = ReadingMode.PAGED
        start()
        scrubTo(15)
        drag(dx = 300f)
        assertEquals(14, visible.last().page)

        visible.clear()
        change { readingMode = ReadingMode.VERTICAL }
        assertEquals(14, visible.last().page)
        assertTrue("cambiare modalità non è leggere", visible.none { it.allowCompletion })

        scrubTo(3)
        change { readingMode = ReadingMode.PAGED }
        assertEquals(3, visible.last().page)
    }

    @Test
    fun switchingBetweenPagedModes_keepsTheControlsOnTheLastPage() {
        readingMode = ReadingMode.PAGED
        initialPageIndex = 29
        fullscreen = true
        start()
        composeRule.onNodeWithContentDescription("Capitolo successivo").assertExists()

        change { readingMode = ReadingMode.PAGED_RTL }
        composeRule.onNodeWithContentDescription("Capitolo successivo").assertExists()

        // E spariscono di nuovo lasciandola.
        drag(dx = -300f)
        assertEquals(28, visible.last().page)
        composeRule.onNodeWithContentDescription("Capitolo successivo").assertDoesNotExist()
    }

    // --- Capitolo di una pagina sola ---

    @Test
    fun singlePage_paged_completesOnceShown() {
        readingMode = ReadingMode.PAGED
        pages = pagesOf(1, 1)
        start()
        assertTrue(visible.last().allowCompletion)
    }

    @Test
    fun singlePage_notLoaded_neverCompletes() {
        imageHeight = null
        pages = pagesOf(1, 1)
        start()
        assertTrue(visible.isNotEmpty())
        change { readingMode = ReadingMode.PAGED }
        assertTrue(visible.none { it.allowCompletion })
    }

    @Test
    fun singlePage_vertical_completesWhenItFitsTheScreen() {
        imageHeight = 300
        pages = pagesOf(1, 1)
        start()
        assertTrue(visible.last().allowCompletion)
    }

    @Test
    fun singlePage_vertical_tall_completesOnlyAtTheEnd() {
        imageHeight = 2_000
        pages = pagesOf(1, 1)
        start()
        drag(dy = -200f)
        assertTrue("non è ancora finita", visible.none { it.allowCompletion })

        repeat(5) { drag(dy = -390f) }
        assertTrue(visible.last().allowCompletion)
    }

    // --- Capitolo successivo ---

    @Test
    fun nextChapter_isNotMarkedByTheOutgoingPages() {
        readingMode = ReadingMode.PAGED
        start()
        scrubTo(29)
        assertTrue(visible.last().allowCompletion)

        visible.clear()
        composeRule.runOnUiThread {
            chapter = chapter(2)
            pages = pagesOf(2, 12)
            initialPageIndex = 0
            Snapshot.sendApplyNotifications()
        }
        settle()

        assertFalse("$visible", visible.any { it.allowCompletion })
        assertEquals(setOf(0), visible.map { it.page }.toSet())
    }

    @Test
    fun nextChapter_keepsTheOldPagesWhileTheySlideOut() {
        readingMode = ReadingMode.PAGED
        start()
        val requested = visible.size
        composeRule.runOnUiThread {
            chapter = chapter(2)
            pages = emptyList()
            Snapshot.sendApplyNotifications()
        }
        repeat(4) { composeRule.mainClock.advanceTimeByFrame() }

        assertTrue(
            composeRule.onAllNodesWithContentDescription("Capitolo 1").fetchSemanticsNodes().isNotEmpty(),
        )
        assertEquals(requested, visible.size)
    }

    private companion object {
        /** Margine alto della lista senza barra di stato (ReaderTopBarReservedHeight). */
        const val TopPadding = 76f
    }
}
