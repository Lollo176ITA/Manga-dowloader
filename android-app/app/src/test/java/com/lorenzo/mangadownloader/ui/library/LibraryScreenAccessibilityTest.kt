package com.lorenzo.mangadownloader.ui.library

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.work.WorkInfo
import com.lorenzo.mangadownloader.app.MangaUiState
import com.lorenzo.mangadownloader.data.library.DownloadedSeries
import com.lorenzo.mangadownloader.data.sources.MangaSourceIds
import com.lorenzo.mangadownloader.testing.WithFontScale
import com.lorenzo.mangadownloader.testing.assertLabelsFitTheirButtons
import com.lorenzo.mangadownloader.testing.saveScreenshot
import com.lorenzo.mangadownloader.ui.theme.MangaDownloaderTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Libreria con TalkBack e con i caratteri grandi. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-w360dp-h800dp-xxhdpi")
class LibraryScreenAccessibilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun series(title: String) = DownloadedSeries(
        sourceId = MangaSourceIds.MANGAPILL,
        title = title,
        mangaUrl = "https://mangapill.com/manga/$title",
        coverFile = null,
        directory = File(title),
        chapters = emptyList(),
        totalChapterCount = 0,
        readChapterIds = emptySet(),
    )

    private fun render(fontScale: Float, statuses: Map<String, SeriesDownloadStatus> = emptyMap()) {
        composeRule.setContent {
            MangaDownloaderTheme {
                WithFontScale(fontScale) {
                    LibraryScreen(
                        state = MangaUiState(library = listOf(series("Berserk"), series("Vagabond"))),
                        downloadStatuses = statuses,
                        padding = PaddingValues(),
                        onOpenSeries = {},
                        onDeleteSeries = {},
                        onDeleteReadChapters = {},
                        onQueryChange = {},
                        onBrowse = {},
                        onStopDownloads = {},
                        onStopSeriesDownload = {},
                        onResume = {},
                        onSelectSort = {},
                        onMarkAllRead = {},
                    )
                }
            }
        }
    }

    @Test
    fun stopDownloadsButton_isLabelledForScreenReaders() {
        render(
            fontScale = 1f,
            statuses = mapOf(
                "x" to SeriesDownloadStatus(
                    sourceId = MangaSourceIds.MANGAPILL,
                    seriesTitle = "Monster",
                    mangaUrl = "https://mangapill.com/manga/Monster",
                    coverUrl = null,
                    message = null,
                    doneChapters = 0,
                    totalChapters = 3,
                    state = WorkInfo.State.ENQUEUED,
                    requestCount = 1,
                ),
            ),
        )
        // Due pulsanti con questo nome: quello sulla card della serie e quello che ferma tutto.
        composeRule.onAllNodes(hasContentDescription("Ferma download") and hasClickAction())
            .assertCountEquals(2)
    }

    @Test
    fun sortLabels_fitAtLargestFont() {
        render(fontScale = 2f)
        saveScreenshot(composeRule, "library-sort-2.0")
        assertLabelsFitTheirButtons(composeRule, listOf("Recenti", "A-Z", "Da leggere"))
    }
}
