package com.lorenzo.mangadownloader.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.lorenzo.mangadownloader.domain.reading.ReadChapterMemory
import com.lorenzo.mangadownloader.rememberListReadingMemory
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Girando pagina la memoria cambia, ma gli elenchi (invisibili) non devono rifare i conti. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ListReadingMemoryTest {

    @get:Rule val composeRule = createComposeRule()

    private fun memory(pages: Int) = mapOf(
        "a" to ReadChapterMemory(
            seriesKey = "dl:a",
            seriesTitle = "A",
            chapterLabel = "Capitolo 1",
            pagesRead = pages,
            pageCount = 20,
            isRead = false,
            lastReadAtMillis = 1L,
        ),
    )

    @Test
    fun staysFrozenWhileReading_andCatchesUpOnClose() {
        val atOpening = memory(1)
        val afterReading = memory(9)
        var current by mutableStateOf(atOpening)
        var readerOpen by mutableStateOf(false)
        var seen: Map<String, ReadChapterMemory>? = null
        composeRule.setContent { seen = rememberListReadingMemory(current, readerOpen) }

        readerOpen = true
        composeRule.waitForIdle()
        current = afterReading
        composeRule.waitForIdle()
        assertSame(atOpening, seen)

        readerOpen = false
        composeRule.waitForIdle()
        assertSame(afterReading, seen)
    }
}
