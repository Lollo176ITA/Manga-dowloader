package com.lorenzo.mangadownloader.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Tappe del giro iniziale, in ordine, con la tab che ognuna mostra. */
enum class TutorialStep(val tab: AppTab) {
    SEARCH(AppTab.SEARCH),
    FAVORITES(AppTab.FAVORITES),
    LIBRARY(AppTab.LIBRARY),

    /** L'ingranaggio sta nella barra in alto di ogni tab: si resta dove si è. */
    SETTINGS(AppTab.LIBRARY),
}

/** Suggerimenti al primo uso, uno per schermata: chiusi una volta, non tornano. */
enum class AppTip { DETAIL, READER, FAVORITES }

data class TutorialUiState(
    /** Card di benvenuto nella Home (primo avvio). */
    val showWelcome: Boolean = false,
    /** Tappa in corso; `null` se il giro non è aperto. */
    val step: TutorialStep? = null,
)

/**
 * Giro iniziale e suggerimenti al primo uso. Il giro cambia solo tab: non usa la rete e non
 * tocca libreria e preferiti. Condivide il [MutableStateFlow] del ViewModel.
 */
class TutorialController(
    private val state: MutableStateFlow<MangaUiState>,
    private val updateSettings: ((AppSettings) -> AppSettings) -> Unit,
    private val selectTab: (AppTab) -> Unit,
) {
    fun start() = goTo(TutorialStep.entries.first())

    fun next() = moveBy(1)

    /** Tappa precedente; dalla prima chiude il giro. */
    fun back() = moveBy(-1)

    /** Fine, "Salta" o "Non ora": il giro non si ripropone. */
    fun finish() {
        val wasTouring = state.value.tutorialState.step != null
        updateSettings { it.copy(tutorialCompleted = true) }
        state.update { it.copy(tutorialState = TutorialUiState()) }
        if (wasTouring) selectTab(state.value.settings.startTab())
    }

    /** "Rivedi il tutorial" nelle Impostazioni: riapre il giro e riattiva i suggerimenti. */
    fun restart() {
        updateSettings { it.copy(seenTips = emptySet()) }
        state.update {
            // Una serie scaricata lasciata aperta coprirebbe la tappa Libreria.
            it.copy(showSettings = false, settingsCategory = null, selectedDownloadedSeries = null)
        }
        start()
    }

    fun dismissTip(tip: AppTip) = updateSettings { it.copy(seenTips = it.seenTips + tip) }

    private fun moveBy(delta: Int) {
        val current = state.value.tutorialState.step ?: return
        val target = TutorialStep.entries.getOrNull(current.ordinal + delta)
        if (target == null) finish() else goTo(target)
    }

    private fun goTo(step: TutorialStep) {
        state.update { it.copy(tutorialState = TutorialUiState(step = step)) }
        // Col controllo genitori Cerca chiederebbe il PIN: la tappa si spiega dalla tab corrente.
        val locked = step.tab == AppTab.SEARCH && state.value.settings.searchRequiresParentalUnlock()
        if (!locked) selectTab(step.tab)
    }
}
