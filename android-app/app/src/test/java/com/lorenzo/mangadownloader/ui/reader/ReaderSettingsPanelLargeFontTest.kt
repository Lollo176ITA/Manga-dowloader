package com.lorenzo.mangadownloader.ui.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.lorenzo.mangadownloader.data.model.ReadingMode
import com.lorenzo.mangadownloader.testing.WithFontScale
import com.lorenzo.mangadownloader.testing.assertLabelsFitTheirButtons
import com.lorenzo.mangadownloader.testing.saveScreenshot
import com.lorenzo.mangadownloader.ui.theme.MangaDownloaderTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pannello del lettore: con i caratteri grandi le parole dei pulsanti restano intere. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-w360dp-h800dp-xxhdpi")
class ReaderSettingsPanelLargeFontTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val italian = listOf(
        "Verticale", "Pagine", "Manga",
        "Adatta", "Dividi", "Ruota",
        "Zero", "Poco", "Medio", "Tanto",
        "Doppio tap", "Schermo on", "Rotazione",
    )

    private fun check(fontScale: Float, labels: List<String>, name: String) {
        composeRule.setContent {
            MangaDownloaderTheme {
                WithFontScale(fontScale) {
                    Box(Modifier.padding(12.dp)) {
                        IntegratedReaderSettingsPanel(
                            readingMode = ReadingMode.VERTICAL,
                            spreadPageMode = SpreadPageMode.FIT,
                            readerBrightnessEnabled = false,
                            readerBrightness = 1f,
                            readerPageSpacingDp = 0,
                            doubleTapZoomEnabled = true,
                            keepScreenOnEnabled = true,
                            allowLandscapeRotation = false,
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
        saveScreenshot(composeRule, "reader-panel-$name")
        assertLabelsFitTheirButtons(composeRule, labels)
    }

    @Test
    fun normalFont() = check(1f, italian, "1.0")

    @Test
    fun largeFont() = check(1.8f, italian, "1.8")

    @Test
    fun largestFont() = check(2f, italian, "2.0")

    @Test
    @Config(qualifiers = "en-w360dp-h800dp-xxhdpi")
    fun largestFont_english() = check(
        2f,
        listOf(
            "Vertical", "Pages", "Manga",
            "Fit", "Split", "Rotate",
            "None", "Small", "Medium", "Large",
            "Double tap", "Screen on", "Rotation",
        ),
        "2.0-en",
    )
}
