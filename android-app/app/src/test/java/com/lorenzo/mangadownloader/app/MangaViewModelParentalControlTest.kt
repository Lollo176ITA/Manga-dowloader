package com.lorenzo.mangadownloader.app

import android.app.Application
import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.lorenzo.mangadownloader.data.library.DownloadStorage
import com.lorenzo.mangadownloader.data.update.AppUpdateInfo
import com.lorenzo.mangadownloader.data.update.AppUpdateRepository
import com.lorenzo.mangadownloader.domain.legacyParentalPinHash
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class MangaViewModelParentalControlTest {

    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        application.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?.let { root ->
                val libraryDir = root.resolve(DownloadStorage.LIBRARY_FOLDER_NAME)
                if (libraryDir.exists()) {
                    libraryDir.deleteRecursively()
                }
            }
    }

    @Test
    fun enablingParental_startsPinSetupWithoutEnablingImmediately() {
        val viewModel = createViewModel()

        viewModel.parental.setEnabled(true)

        val state = viewModel.state.value
        assertNotNull(state.parentalPinSetupState)
        assertEquals(ParentalPinSetupMode.CREATE, state.parentalPinSetupState?.mode)
        assertFalse(state.settings.parentalControlEnabled)
        assertFalse(state.settings.parentalPinConfigured)
    }

    @Test
    fun dismissingInitialPinSetup_keepsParentalDisabled() {
        val viewModel = createViewModel()
        viewModel.parental.setEnabled(true)

        viewModel.parental.dismissPinSetup()

        val state = viewModel.state.value
        assertNull(state.parentalPinSetupState)
        assertFalse(state.isParentalAuthInProgress)
        assertFalse(state.settings.parentalControlEnabled)
        assertFalse(state.settings.parentalPinConfigured)
    }

    @Test
    fun confirmingPinSetup_enablesParentalWithBiometricOff() {
        val viewModel = createViewModel()
        viewModel.parental.setEnabled(true)

        savePin(viewModel)

        val state = viewModel.state.value
        assertTrue(state.settings.parentalControlEnabled)
        assertTrue(state.settings.parentalPinConfigured)
        // Il telefono accetta ogni impronta registrata, anche quella del figlio: l'impronta
        // si accende solo su scelta esplicita.
        assertFalse(state.settings.parentalBiometricEnabled)
        assertNotNull(state.settings.parentalPinSalt)
        assertNotNull(state.settings.parentalPinHash)
        assertEquals(AppTab.LIBRARY, state.currentTab)
    }

    @Test
    fun disablingParentalFromSettings_requiresAuthAndClearsCredentials() {
        val viewModel = createConfiguredViewModel()

        viewModel.parental.setEnabled(false)
        completePendingAuthentication(viewModel)

        val state = viewModel.state.value
        assertFalse(state.settings.parentalControlEnabled)
        assertFalse(state.settings.parentalPinConfigured)
        assertFalse(state.settings.parentalBiometricEnabled)
        assertNull(state.settings.parentalPinSalt)
        assertNull(state.settings.parentalPinHash)
    }

    @Test
    fun openingSearchWithParental_afterAuth_movesToSearch() {
        val viewModel = createConfiguredViewModel()
        viewModel.selectTab(AppTab.FAVORITES)

        viewModel.selectTab(AppTab.SEARCH)

        val pendingState = viewModel.state.value
        assertEquals(AppTab.FAVORITES, pendingState.currentTab)
        assertEquals(AppTab.FAVORITES, pendingState.pendingSearchAccessReturnTab)

        completePendingAuthentication(viewModel)

        val state = viewModel.state.value
        assertEquals(AppTab.SEARCH, state.currentTab)
        assertNull(state.pendingSearchAccessReturnTab)
    }

    @Test
    fun cancelingSearchAuth_keepsPreviousTabAndClearsPendingRollbackState() {
        val viewModel = createConfiguredViewModel()
        viewModel.selectTab(AppTab.FAVORITES)

        viewModel.selectTab(AppTab.SEARCH)

        val pendingState = viewModel.state.value
        assertEquals(AppTab.FAVORITES, pendingState.pendingSearchAccessReturnTab)

        when {
            pendingState.biometricPromptRequest != null ->
                viewModel.parental.cancelBiometric(pendingState.biometricPromptRequest.requestId)
            pendingState.parentalPinEntryState != null ->
                viewModel.parental.dismissPinEntry()
            else -> fail("Expected an authentication prompt for Cerca")
        }

        val state = viewModel.state.value
        assertEquals(AppTab.FAVORITES, state.currentTab)
        assertNull(state.pendingSearchAccessReturnTab)
        assertNull(state.parentalPinEntryState)
        assertNull(state.biometricPromptRequest)
    }

    @Test
    fun filteredSearch_needsThePinToTurnOn_thenSearchOpensWithoutIt() {
        val viewModel = createConfiguredViewModel()

        viewModel.parental.setAllowFilteredSearch(true)
        assertFalse(viewModel.state.value.settings.parentalAllowFilteredSearch)
        completePendingAuthentication(viewModel)
        assertTrue(viewModel.state.value.settings.parentalAllowFilteredSearch)

        viewModel.selectTab(AppTab.SEARCH)

        val state = viewModel.state.value
        assertEquals(AppTab.SEARCH, state.currentTab)
        assertNull(state.parentalPinEntryState)
        assertNull(state.biometricPromptRequest)
        assertTrue(state.settings.hidesAdultContent())
        assertTrue(createViewModel().state.value.settings.parentalAllowFilteredSearch)
    }

    @Test
    fun turningFilteredSearchOff_needsNoPinAndLeavesSearch() {
        val viewModel = createConfiguredViewModel()
        viewModel.parental.setAllowFilteredSearch(true)
        completePendingAuthentication(viewModel)
        viewModel.selectTab(AppTab.SEARCH)

        viewModel.parental.setAllowFilteredSearch(false)

        val state = viewModel.state.value
        assertFalse(state.settings.parentalAllowFilteredSearch)
        assertNull(state.parentalPinEntryState)
        assertEquals(AppTab.LIBRARY, state.currentTab)
    }

    @Test
    fun legacyPinHash_isUpgradedToPbkdf2OnFirstCorrectUnlock() {
        createConfiguredViewModel()
        val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val salt = prefs.getString(KEY_PARENTAL_PIN_SALT, null)!!
        prefs.edit().putString(KEY_PARENTAL_PIN_HASH, legacyParentalPinHash(TEST_PIN, salt)).commit()

        val viewModel = createViewModel()
        viewModel.selectTab(AppTab.SEARCH)
        completePendingAuthentication(viewModel)

        assertEquals(AppTab.SEARCH, viewModel.state.value.currentTab)
        assertTrue(prefs.getString(KEY_PARENTAL_PIN_HASH, null)!!.startsWith("pbkdf2:"))
        // Il PIN giusto continua ad aprire anche dopo il ricalcolo.
        val restarted = createViewModel()
        restarted.selectTab(AppTab.SEARCH)
        completePendingAuthentication(restarted)
        assertEquals(AppTab.SEARCH, restarted.state.value.currentTab)
    }

    @Test
    fun enablingDownloadDevUpdates_persistsAndForcesPreviewUpdateCheck() = runBlocking {
        val updateRepository = RecordingUpdateRepository(application)
        val viewModel = createViewModel(updateRepository)

        viewModel.setLabsEnabled(true)
        viewModel.setDownloadDevUpdates(true)

        waitUntil { updateRepository.includePreviewCalls.isNotEmpty() }
        assertTrue(viewModel.state.value.settings.downloadDevUpdates)
        assertEquals(listOf(true), updateRepository.includePreviewCalls)

        val recreated = createViewModel(RecordingUpdateRepository(application))
        assertTrue(recreated.state.value.settings.downloadDevUpdates)
    }

    @Test
    fun disablingLabs_clearsDownloadDevUpdates() = runBlocking {
        val updateRepository = RecordingUpdateRepository(application)
        val viewModel = createViewModel(updateRepository)
        viewModel.setLabsEnabled(true)
        viewModel.setDownloadDevUpdates(true)
        waitUntil { updateRepository.includePreviewCalls.isNotEmpty() }

        viewModel.setLabsEnabled(false)

        val state = viewModel.state.value
        assertFalse(state.settings.labsEnabled)
        assertFalse(state.settings.downloadDevUpdates)
        assertFalse(state.settings.privacyBrightnessEnabled)
        assertEquals(1f, state.settings.readerBrightness, 0f)
    }

    @Test
    fun existingFavoritesSuppressFirstRunTutorialAndMarkItCompleted() {
        application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_TUTORIAL_COMPLETED, false)
            .putString(
                KEY_FAVORITES_JSON,
                """
                [
                  {
                    "sourceId": "mangaworld",
                    "title": "Existing Manga",
                    "mangaUrl": "https://example.test/manga/existing",
                    "coverUrl": "https://example.test/cover.jpg"
                  }
                ]
                """.trimIndent(),
            )
            .commit()

        val viewModel = createViewModel()

        val state = viewModel.state.value
        assertEquals(TutorialPhase.Idle, state.tutorialState.phase)
        assertTrue(state.settings.tutorialCompleted)

        val recreated = createViewModel()
        assertEquals(TutorialPhase.Idle, recreated.state.value.tutorialState.phase)
        assertTrue(recreated.state.value.settings.tutorialCompleted)
    }

    @Test
    fun appSettingsDoesNotExposeAutoReaderSpeed() {
        val settingFields = AppSettings::class.java.declaredFields.map { it.name }

        assertFalse(settingFields.contains("autoReaderSpeed"))
    }

    /**
     * La lettura in streaming non è più un interruttore: la lista capitoli offre sempre
     * entrambe le azioni (leggi / scarica), quindi l'impostazione non deve tornare.
     */
    @Test
    fun appSettingsDoesNotExposeStreamingReaderToggle() {
        val settingFields = AppSettings::class.java.declaredFields.map { it.name }

        assertFalse(settingFields.contains("streamingReaderEnabled"))
    }

    private fun createConfiguredViewModel(): MangaViewModel {
        return createViewModel().also { viewModel ->
            viewModel.parental.setEnabled(true)
            savePin(viewModel)
        }
    }

    @Test
    fun wrongPins_lockTheEntryForAWhile_evenAcrossRestarts() {
        val viewModel = createConfiguredViewModel()
        viewModel.selectTab(AppTab.SEARCH)
        repeat(4) {
            viewModel.parental.onPinEntryChange("000000")
            viewModel.parental.confirmPinEntry()
        }
        assertEquals("PIN non corretto", viewModel.state.value.parentalPinEntryState?.errorMessage)

        viewModel.parental.onPinEntryChange("000000")
        viewModel.parental.confirmPinEntry()
        assertEquals(
            "PIN non corretto. Riprova tra 30 secondi",
            viewModel.state.value.parentalPinEntryState?.errorMessage,
        )

        // Riaprire l'app non azzera il blocco, e durante il blocco neanche il PIN giusto passa.
        val restarted = createViewModel()
        restarted.selectTab(AppTab.SEARCH)
        restarted.parental.onPinEntryChange(TEST_PIN)
        restarted.parental.confirmPinEntry()
        assertTrue(
            restarted.state.value.parentalPinEntryState?.errorMessage.orEmpty().startsWith("Troppi tentativi"),
        )
        assertFalse(restarted.state.value.currentTab == AppTab.SEARCH)

        // Blocco scaduto: il PIN giusto apre e azzera il conto.
        application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove("parental_pin_lockout_duration").commit()
        restarted.parental.onPinEntryChange(TEST_PIN)
        restarted.parental.confirmPinEntry()
        assertEquals(AppTab.SEARCH, restarted.state.value.currentTab)
        assertEquals(
            0,
            application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt("parental_pin_failed_attempts", -1).coerceAtLeast(0),
        )
    }

    private fun savePin(viewModel: MangaViewModel, pin: String = TEST_PIN) {
        viewModel.parental.onPinSetupChange(pin = pin)
        viewModel.parental.onPinSetupChange(confirmPin = pin)
        viewModel.parental.confirmPinSetup()
    }

    private fun completePendingAuthentication(viewModel: MangaViewModel, pin: String = TEST_PIN) {
        val biometricRequest = viewModel.state.value.biometricPromptRequest
        if (biometricRequest != null) {
            viewModel.parental.usePinInsteadOfBiometric(biometricRequest.requestId)
        }

        val pinEntryState = viewModel.state.value.parentalPinEntryState
        if (pinEntryState != null) {
            viewModel.parental.onPinEntryChange(pin)
            viewModel.parental.confirmPinEntry()
            return
        }

        val request = viewModel.state.value.biometricPromptRequest
            ?: throw AssertionError("Expected biometric or PIN authentication")
        viewModel.parental.onBiometricSucceeded(request.requestId)
    }

    private fun createViewModel(
        appUpdateRepository: AppUpdateRepository = AppUpdateRepository(application),
    ): MangaViewModel = MangaViewModel(application, appUpdateRepository)

    private suspend fun waitUntil(condition: () -> Boolean) {
        withTimeout(1_000) {
            while (!condition()) {
                delay(10)
            }
        }
    }

    private class RecordingUpdateRepository(context: Context) : AppUpdateRepository(context) {
        val includePreviewCalls = mutableListOf<Boolean>()

        override suspend fun checkForUpdate(includePreview: Boolean): AppUpdateInfo? {
            includePreviewCalls += includePreview
            return null
        }

        override suspend fun refreshSourceConfig(force: Boolean) = Unit

        override suspend fun downloadUpdateApk(info: AppUpdateInfo): File {
            throw UnsupportedOperationException("Download is not used by these tests")
        }
    }

    companion object {
        private const val PREFS_NAME = "manga_downloader_prefs"
        private const val KEY_FAVORITES_JSON = "favorites_json"
        private const val KEY_TUTORIAL_COMPLETED = "tutorial_completed"
        private const val TEST_PIN = "123456"
        private const val KEY_PARENTAL_PIN_SALT = "parental_pin_salt"
        private const val KEY_PARENTAL_PIN_HASH = "parental_pin_hash"
    }
}
