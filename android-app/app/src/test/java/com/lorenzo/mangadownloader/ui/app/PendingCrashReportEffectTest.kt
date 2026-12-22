package com.lorenzo.mangadownloader.ui.app

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.data.report.CrashReporter
import com.lorenzo.mangadownloader.testing.saveScreenshot
import com.lorenzo.mangadownloader.ui.theme.MangaDownloaderTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Un crash non deve mai uscire dal telefono senza un sì esplicito. L'invio è finto: niente rete. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class PendingCrashReportEffectTest {

    @get:Rule val composeRule = createComposeRule()

    private lateinit var application: Application
    private var reportsEnabled by mutableStateOf<Boolean?>(null)
    private val sent = mutableListOf<String>()
    private var sendSucceeds = true
    private var privacyOpened = 0

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        CrashReporter.clearLastCrash(application)
    }

    @After
    fun tearDown() {
        CrashReporter.clearLastCrash(application)
    }

    private fun recordCrash() {
        File(CrashReporter.crashFilePath(application)!!).apply {
            parentFile?.mkdirs()
            writeText("boom")
        }
    }

    private fun show(isConfigured: Boolean = true) {
        composeRule.setContent {
            MangaDownloaderTheme {
                Surface(Modifier.fillMaxSize()) {}
                PendingCrashReportEffect(
                    appContext = application,
                    reportsEnabled = reportsEnabled,
                    onAnswer = { reportsEnabled = it },
                    onOpenPrivacyPolicy = { privacyOpened++ },
                    isConfigured = isConfigured,
                    send = { report ->
                        sent += report
                        sendSucceeds
                    },
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun node(res: Int) = composeRule.onNodeWithText(application.getString(res))

    @Test
    fun noCrash_asksNothing() {
        show()
        node(R.string.app_crash_consent_title).assertDoesNotExist()
    }

    @Test
    fun unanswered_asksAndSendsNothing() {
        recordCrash()
        show()
        node(R.string.app_crash_consent_title).assertExists()
        saveScreenshot(composeRule, "crash-consent")
        node(R.string.settings_privacy_policy).performClick()
        composeRule.waitForIdle()

        assertEquals(1, privacyOpened)
        assertTrue(sent.isEmpty())
        assertNotNull(CrashReporter.readLastCrash(application))
    }

    @Test
    fun accepting_sendsTheReportAndClearsIt() {
        recordCrash()
        show()
        node(R.string.app_crash_consent_send).performClick()
        composeRule.waitForIdle()

        assertEquals(true, reportsEnabled)
        assertEquals(listOf("boom"), sent)
        assertNull(CrashReporter.readLastCrash(application))
    }

    @Test
    fun declining_deletesTheReportWithoutSending() {
        recordCrash()
        show()
        node(R.string.app_crash_consent_decline).performClick()
        composeRule.waitForIdle()

        assertEquals(false, reportsEnabled)
        assertTrue(sent.isEmpty())
        assertNull(CrashReporter.readLastCrash(application))
    }

    @Test
    fun alreadyAccepted_sendsWithoutAsking_andKeepsTheReportIfItFails() {
        recordCrash()
        reportsEnabled = true
        sendSucceeds = false
        show()

        node(R.string.app_crash_consent_title).assertDoesNotExist()
        assertEquals(listOf("boom"), sent)
        assertNotNull(CrashReporter.readLastCrash(application))
    }

    @Test
    fun buildWithoutRelay_neitherAsksNorSends() {
        recordCrash()
        show(isConfigured = false)

        node(R.string.app_crash_consent_title).assertDoesNotExist()
        assertTrue(sent.isEmpty())
        assertNull(CrashReporter.readLastCrash(application))
    }
}
