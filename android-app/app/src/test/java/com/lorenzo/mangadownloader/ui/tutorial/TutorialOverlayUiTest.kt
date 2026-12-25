package com.lorenzo.mangadownloader.ui.tutorial

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.lorenzo.mangadownloader.app.TutorialStep
import com.lorenzo.mangadownloader.testing.saveScreenshot
import com.lorenzo.mangadownloader.ui.info.GuideScreen
import com.lorenzo.mangadownloader.ui.theme.MangaDownloaderTheme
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
class TutorialOverlayUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var step by mutableStateOf(TutorialStep.SEARCH)
    private var next = 0
    private var skip = 0

    private fun render() = composeRule.setContent {
        MangaDownloaderTheme {
            TutorialOverlay(step, PaddingValues(), onNext = { next++ }, onSkip = { skip++ })
        }
    }

    @Test
    fun everyStep_offersNextAndSkip_andTheLastOneOnlyDone() {
        render()
        TutorialStep.entries.dropLast(1).forEach {
            step = it
            composeRule.onNodeWithText("Avanti").performClick()
            composeRule.onNodeWithText("Salta").performClick()
        }
        assertEquals(3 to 3, next to skip)

        step = TutorialStep.SETTINGS
        composeRule.onNodeWithText("Salta").assertDoesNotExist()
        composeRule.onNodeWithText("Fine").performClick()
        assertEquals(4, next)
        saveScreenshot(composeRule, "tutorial-settings")
    }

    @Test
    @Config(fontScale = 2f, qualifiers = "it-w640dp-h360dp-xhdpi")
    fun largeFontInLandscape_keepsTheButtonsOnScreen() {
        step = TutorialStep.FAVORITES
        render()
        composeRule.onNodeWithText("Avanti").assertIsDisplayed()
        composeRule.onNodeWithText("Salta").assertIsDisplayed()
        saveScreenshot(composeRule, "tutorial-large-font")
    }

    @Test
    fun backgroundIsInert_onlyDuringTheTour() {
        var active by mutableStateOf(true)
        var taps = 0
        composeRule.setContent {
            Box(Modifier.inertDuringTutorial(active)) { Button(onClick = { taps++ }) { Text("Sotto") } }
        }
        composeRule.onNodeWithText("Sotto").assertDoesNotExist()
        composeRule.onRoot().performTouchInput { click(Offset(60f, 60f)) }
        assertEquals(0, taps)

        active = false
        composeRule.onNodeWithText("Sotto").performClick()
        assertEquals(1, taps)
    }

    @Test
    fun guide_showsItsTopics() {
        composeRule.setContent { MangaDownloaderTheme { GuideScreen(PaddingValues()) } }
        composeRule.onNodeWithText("Leggere online e scaricare").assertIsDisplayed()
        composeRule.onNodeWithText("Lettore").assertIsDisplayed()
        saveScreenshot(composeRule, "guide")
    }
}
