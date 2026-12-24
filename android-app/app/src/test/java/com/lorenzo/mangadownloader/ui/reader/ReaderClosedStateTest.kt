package com.lorenzo.mangadownloader.ui.reader

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.lorenzo.mangadownloader.ForgetClosedReaderEffect
import com.lorenzo.mangadownloader.app.Screen
import com.lorenzo.mangadownloader.rememberReaderFullscreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Cosa resta del lettore alla ricreazione dell'Activity e cosa si dimentica alla sua chiusura. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReaderClosedStateTest {

    @get:Rule val composeRule = createComposeRule()

    private var readerOpen by mutableStateOf(true)
    private lateinit var fullscreen: MutableState<Boolean>

    @Test
    fun fullscreen_survivesRecreation_butNotClosing() {
        val tester = StateRestorationTester(composeRule)
        tester.setContent { fullscreen = rememberReaderFullscreen(readerOpen) }
        composeRule.runOnIdle { fullscreen.value = true }

        tester.emulateSavedInstanceStateRestore()
        composeRule.runOnIdle { assertTrue(fullscreen.value) }

        readerOpen = false
        composeRule.runOnIdle { assertFalse(fullscreen.value) }
        readerOpen = true
        composeRule.runOnIdle { assertFalse(fullscreen.value) }
    }

    /** A processo ricreato il ViewModel riparte senza capitolo aperto. */
    @Test
    fun fullscreen_isDroppedWhenTheReaderIsGoneAfterRecreation() {
        val tester = StateRestorationTester(composeRule)
        tester.setContent { fullscreen = rememberReaderFullscreen(readerOpen) }
        composeRule.runOnIdle { fullscreen.value = true }

        composeRule.runOnUiThread { readerOpen = false }
        tester.emulateSavedInstanceStateRestore()
        composeRule.runOnIdle { assertFalse(fullscreen.value) }
    }

    @Test
    fun closingTheReader_forgetsItsScrollPosition() {
        lateinit var list: LazyListState
        composeRule.setContent {
            val holder = rememberSaveableStateHolder()
            ForgetClosedReaderEffect(holder, readerOpen)
            if (readerOpen) {
                holder.SaveableStateProvider(Screen.Reader.toString()) { list = rememberLazyListState() }
            }
        }
        composeRule.runOnIdle { list.requestScrollToItem(7) }

        readerOpen = false
        composeRule.waitForIdle()
        readerOpen = true
        composeRule.runOnIdle { assertEquals(0, list.firstVisibleItemIndex) }
    }
}
