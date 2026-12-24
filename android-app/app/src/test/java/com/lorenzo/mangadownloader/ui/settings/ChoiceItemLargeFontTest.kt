package com.lorenzo.mangadownloader.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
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

/** Pulsanti a segmenti delle impostazioni: con i caratteri grandi le parole restano intere. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-w360dp-h800dp-xxhdpi")
class ChoiceItemLargeFontTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val groups = listOf(
        listOf("Auto", "Chiaro", "Scuro"),
        listOf("Telefono", "Italiano", "English"),
        listOf("Compatta", "Normale", "Grande"),
        listOf("Verticale", "Pagine", "Manga"),
        listOf("Zero", "Poco", "Medio", "Tanto"),
    )

    private fun check(fontScale: Float) {
        composeRule.setContent {
            MangaDownloaderTheme {
                WithFontScale(fontScale) {
                    Column {
                        SettingsCard {
                            groups.forEachIndexed { index, options ->
                                choiceItem(
                                    title = "Gruppo $index",
                                    options = options,
                                    selected = options.first(),
                                    label = { it },
                                    onSelect = {},
                                    icon = if (index == 0) { _ -> Icons.Default.LightMode } else null,
                                )
                            }
                        }
                    }
                }
            }
        }
        saveScreenshot(composeRule, "choice-item-$fontScale")
        assertLabelsFitTheirButtons(composeRule, groups.flatten())
    }

    @Test
    fun normalFont() = check(1f)

    @Test
    fun largeFont() = check(1.8f)

    @Test
    fun largestFont() = check(2f)
}
