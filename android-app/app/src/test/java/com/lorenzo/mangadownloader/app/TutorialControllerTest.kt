package com.lorenzo.mangadownloader.app

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.lorenzo.mangadownloader.data.store.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class TutorialControllerTest {

    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        application.getSharedPreferences(SettingsStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun vm() = MangaViewModel(application)
    private val MangaViewModel.tour get() = state.value.tutorialState
    private val MangaViewModel.tab get() = state.value.currentTab

    @Test
    fun firstLaunch_showsWelcome_untilDismissed() {
        val viewModel = vm()
        assertTrue(viewModel.tour.showWelcome)
        assertNull(viewModel.tour.step)

        viewModel.tutorial.finish()

        assertFalse(viewModel.tour.showWelcome)
        assertFalse(vm().tour.showWelcome)
    }

    @Test
    fun tour_visitsTheFourSteps_andEndsOnHome() {
        val viewModel = vm()
        viewModel.tutorial.start()
        val visited = mutableListOf<Pair<TutorialStep, AppTab>>()
        while (true) {
            visited += (viewModel.tour.step ?: break) to viewModel.tab
            viewModel.tutorial.next()
        }

        assertEquals(
            listOf(
                TutorialStep.SEARCH to AppTab.SEARCH,
                TutorialStep.FAVORITES to AppTab.FAVORITES,
                TutorialStep.LIBRARY to AppTab.LIBRARY,
                TutorialStep.SETTINGS to AppTab.LIBRARY,
            ),
            visited,
        )
        assertEquals(AppTab.HOME, viewModel.tab)
        assertTrue(viewModel.state.value.settings.tutorialCompleted)
    }

    @Test
    fun interruptedTour_showsWelcomeAgain() {
        vm().tutorial.start()
        assertTrue(vm().tour.showWelcome)
    }

    @Test
    fun back_returnsToThePreviousStep_andClosesFromTheFirst() {
        val viewModel = vm()
        viewModel.tutorial.start()
        viewModel.tutorial.next()

        viewModel.tutorial.back()
        assertEquals(TutorialStep.SEARCH, viewModel.tour.step)
        assertEquals(AppTab.SEARCH, viewModel.tab)

        viewModel.tutorial.back()
        assertNull(viewModel.tour.step)
        assertTrue(viewModel.state.value.settings.tutorialCompleted)
    }

    @Test
    fun parentalControl_searchStepDoesNotAskForThePin() {
        SettingsStore(application.getSharedPreferences(SettingsStore.PREFS_NAME, Context.MODE_PRIVATE))
            .persist(AppSettings(parentalControlEnabled = true, parentalPinConfigured = true))
        val viewModel = vm()

        viewModel.tutorial.start()

        assertEquals(TutorialStep.SEARCH, viewModel.tour.step)
        assertEquals(AppTab.LIBRARY, viewModel.tab)
        assertNull(viewModel.state.value.parentalPinEntryState)

        viewModel.tutorial.finish()
        assertEquals(AppTab.LIBRARY, viewModel.tab)
    }

    @Test
    fun restart_withHomeHidden_leavesItHidden() {
        val viewModel = vm()
        viewModel.setShowHomeTab(false)
        viewModel.openSettings()

        viewModel.tutorial.restart()
        assertEquals(Screen.Tabs, viewModel.state.value.currentScreen())
        assertEquals(TutorialStep.SEARCH, viewModel.tour.step)

        viewModel.tutorial.next()
        viewModel.tutorial.finish()
        assertFalse(viewModel.state.value.settings.showHomeTab)
        assertEquals(AppTab.SEARCH, viewModel.tab)
    }

    @Test
    fun dismissedTip_staysDismissed_untilTheTourIsReplayed() {
        val viewModel = vm()
        viewModel.tutorial.dismissTip(AppTip.READER)
        assertEquals(setOf(AppTip.READER), vm().state.value.settings.seenTips)

        viewModel.tutorial.restart()
        assertEquals(emptySet<AppTip>(), vm().state.value.settings.seenTips)
    }
}
