package com.lorenzo.mangadownloader.app

import android.content.Context
import androidx.annotation.StringRes
import androidx.biometric.BiometricManager
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.data.store.ParentalLockoutStore
import com.lorenzo.mangadownloader.domain.generateParentalPinSalt
import com.lorenzo.mangadownloader.domain.hashParentalPin
import com.lorenzo.mangadownloader.domain.isLegacyParentalPinHash
import com.lorenzo.mangadownloader.domain.verifyParentalPin
import com.lorenzo.mangadownloader.domain.parentalLockoutLabel
import com.lorenzo.mangadownloader.domain.parentalPinLockoutMillis
import com.lorenzo.mangadownloader.domain.sanitizeParentalPin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

enum class ParentalAction {
    OPEN_SEARCH,
    CHANGE_PIN,
    DISABLE_PARENTAL_CONTROL,
    ENABLE_BIOMETRIC,
    DISABLE_BIOMETRIC,
    ALLOW_FILTERED_SEARCH,
}

enum class ParentalPinSetupMode {
    CREATE,
    CHANGE,
}

data class ParentalPinSetupState(
    val mode: ParentalPinSetupMode,
    val pin: String = "",
    val confirmPin: String = "",
    val errorMessage: String? = null,
    val completionAction: ParentalAction? = null,
)

data class ParentalPinEntryState(
    val action: ParentalAction,
    val pin: String = "",
    val errorMessage: String? = null,
)

data class ParentalBiometricPromptRequest(
    val requestId: Long,
    val action: ParentalAction,
    val title: String,
    val subtitle: String,
)

/**
 * Controllo parentale estratto da [MangaViewModel]: creazione/cambio PIN, sblocco con PIN o
 * biometria, blocco dopo tentativi errati e accesso protetto a Cerca. Lavora sullo stesso
 * [MutableStateFlow] del ViewModel (i campi `parental*` di [MangaUiState] restano lì) e
 * persiste le impostazioni tramite [updateSettings], così lo stato ha una sola fonte.
 */
class ParentalControlController(
    private val state: MutableStateFlow<MangaUiState>,
    private val context: Context,
    private val lockoutStore: ParentalLockoutStore,
    private val updateSettings: ((AppSettings) -> AppSettings) -> Unit,
) {
    private var nextBiometricRequestId = 1L

    private inline fun updateState(transform: MangaUiState.() -> MangaUiState) {
        state.update(transform)
    }

    private fun text(@StringRes id: Int): String = context.resources.getString(id)

    fun setEnabled(enabled: Boolean) {
        val currentSettings = state.value.settings
        if (enabled) {
            if (currentSettings.parentalControlEnabled) return
            startPinSetup(mode = ParentalPinSetupMode.CREATE)
            return
        }

        if (!currentSettings.parentalControlEnabled) return
        if (!currentSettings.parentalPinConfigured) {
            disable(clearCredentials = true)
        } else {
            requestAuthentication(ParentalAction.DISABLE_PARENTAL_CONTROL)
        }
    }

    fun requestChangePin() {
        val settings = state.value.settings
        if (!settings.parentalControlEnabled) return
        if (!settings.parentalPinConfigured) {
            startPinSetup(mode = ParentalPinSetupMode.CREATE)
        } else {
            requestAuthentication(ParentalAction.CHANGE_PIN)
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        val settings = state.value.settings
        if (!settings.parentalControlEnabled || !settings.parentalPinConfigured) return
        val action = if (enabled) {
            ParentalAction.ENABLE_BIOMETRIC
        } else {
            ParentalAction.DISABLE_BIOMETRIC
        }
        requestAuthentication(action)
    }

    /**
     * Allentare (Cerca senza PIN) chiede il PIN; stringere no. Spegnendola mentre si è su Cerca
     * si torna in Libreria, come quando si attiva il controllo genitori.
     */
    fun setAllowFilteredSearch(enabled: Boolean) {
        val settings = state.value.settings
        if (!settings.parentalControlEnabled) return
        if (enabled) {
            if (!settings.parentalAllowFilteredSearch) {
                requestAuthentication(ParentalAction.ALLOW_FILTERED_SEARCH)
            }
            return
        }
        updateSettings { it.copy(parentalAllowFilteredSearch = false) }
        updateState {
            copy(currentTab = if (currentTab == AppTab.SEARCH) AppTab.LIBRARY else currentTab)
        }
    }

    fun onPinSetupChange(pin: String? = null, confirmPin: String? = null) {
        val setupState = state.value.parentalPinSetupState ?: return
        updateState {
            copy(
                parentalPinSetupState = setupState.copy(
                    pin = pin?.let(::sanitizeParentalPin) ?: setupState.pin,
                    confirmPin = confirmPin?.let(::sanitizeParentalPin) ?: setupState.confirmPin,
                    errorMessage = null,
                ),
            )
        }
    }

    fun dismissPinSetup() {
        val setupState = state.value.parentalPinSetupState ?: return
        if (setupState.mode == ParentalPinSetupMode.CREATE && !state.value.settings.parentalPinConfigured) {
            disable(clearCredentials = true)
            return
        }
        updateState {
            copy(
                parentalPinSetupState = null,
                isParentalAuthInProgress = false,
                pendingSearchAccessReturnTab = if (setupState.completionAction == ParentalAction.OPEN_SEARCH) {
                    null
                } else {
                    pendingSearchAccessReturnTab
                },
            )
        }
    }

    fun confirmPinSetup() {
        val setupState = state.value.parentalPinSetupState ?: return
        when {
            setupState.pin.length != PARENTAL_PIN_LENGTH -> {
                updateState {
                    copy(
                        parentalPinSetupState = setupState.copy(
                            errorMessage = text(R.string.parental_pin_length),
                        ),
                    )
                }
            }
            setupState.confirmPin.length != PARENTAL_PIN_LENGTH -> {
                updateState {
                    copy(
                        parentalPinSetupState = setupState.copy(
                            errorMessage = text(R.string.parental_pin_confirm),
                        ),
                    )
                }
            }
            setupState.pin != setupState.confirmPin -> {
                updateState {
                    copy(
                        parentalPinSetupState = setupState.copy(
                            errorMessage = text(R.string.parental_pin_mismatch),
                        ),
                    )
                }
            }
            else -> {
                val salt = generateParentalPinSalt()
                val hash = hashParentalPin(setupState.pin, salt)
                val wasHidingAdult = state.value.settings.hidesAdultContent()
                updateSettings {
                    it.copy(
                        parentalControlEnabled = true,
                        parentalPinConfigured = true,
                        // Spento finché non lo accende il genitore: il telefono accetta ogni
                        // impronta registrata, anche quella del figlio.
                        parentalBiometricEnabled = false,
                        // Attivandolo da zero Cerca parte bloccata, anche se un backup
                        // ripristinato prima aveva lasciato la ricerca filtrata accesa.
                        parentalAllowFilteredSearch = it.parentalControlEnabled &&
                            it.parentalAllowFilteredSearch,
                        parentalPinSalt = salt,
                        parentalPinHash = hash,
                    )
                }
                updateState {
                    copy(
                        currentTab = if (
                            setupState.completionAction == null &&
                            (currentTab == AppTab.SEARCH || currentTab == AppTab.HOME)
                        ) {
                            // Attivando il parental si atterra su Libreria: Home e Cerca
                            // mostrano/portano a contenuti online che il parental limita.
                            AppTab.LIBRARY
                        } else {
                            currentTab
                        },
                        parentalPinSetupState = null,
                        isParentalAuthInProgress = false,
                        errorMessage = if (wasHidingAdult) {
                            errorMessage
                        } else {
                            text(R.string.message_adult_filter_enabled)
                        },
                    )
                }
                setupState.completionAction?.let(::completeAction)
            }
        }
    }

    fun onPinEntryChange(pin: String) {
        val pinEntryState = state.value.parentalPinEntryState ?: return
        updateState {
            copy(
                parentalPinEntryState = pinEntryState.copy(
                    pin = sanitizeParentalPin(pin),
                    errorMessage = null,
                ),
            )
        }
    }

    fun dismissPinEntry() {
        val pinEntryState = state.value.parentalPinEntryState ?: return
        updateState {
            copy(
                parentalPinEntryState = null,
                isParentalAuthInProgress = false,
                pendingSearchAccessReturnTab = if (pinEntryState.action == ParentalAction.OPEN_SEARCH) {
                    null
                } else {
                    pendingSearchAccessReturnTab
                },
            )
        }
    }

    fun confirmPinEntry() {
        val pinEntryState = state.value.parentalPinEntryState ?: return
        val settings = state.value.settings
        if (pinEntryState.pin.length != PARENTAL_PIN_LENGTH) {
            updateState {
                copy(
                    parentalPinEntryState = pinEntryState.copy(
                        errorMessage = text(R.string.parental_pin_enter),
                    ),
                )
            }
            return
        }

        val salt = settings.parentalPinSalt
        val expectedHash = settings.parentalPinHash
        if (salt.isNullOrBlank() || expectedHash.isNullOrBlank()) {
            updateState {
                copy(
                    parentalPinEntryState = null,
                    isParentalAuthInProgress = false,
                    errorMessage = text(R.string.parental_reconfigure),
                )
            }
            disable(clearCredentials = true)
            return
        }

        val remainingLockout = lockoutStore.remainingLockoutMillis()
        if (remainingLockout > 0) {
            updateState {
                copy(
                    parentalPinEntryState = pinEntryState.copy(
                        pin = "",
                        errorMessage = context.resources.getString(
                            R.string.parental_too_many_attempts,
                            parentalLockoutLabel(remainingLockout, context.resources),
                        ),
                    ),
                )
            }
            return
        }

        if (!verifyParentalPin(pinEntryState.pin, salt, expectedHash)) {
            val attempts = lockoutStore.failedAttempts() + 1
            val lockout = parentalPinLockoutMillis(attempts)
            lockoutStore.recordFailure(lockoutMillis = lockout)
            updateState {
                copy(
                    parentalPinEntryState = pinEntryState.copy(
                        pin = "",
                        errorMessage = if (lockout > 0) {
                            context.resources.getString(
                                R.string.parental_wrong_pin_retry,
                                parentalLockoutLabel(lockout, context.resources),
                            )
                        } else {
                            text(R.string.parental_wrong_pin)
                        },
                    ),
                )
            }
            return
        }
        lockoutStore.reset()
        if (isLegacyParentalPinHash(expectedHash)) {
            // PIN impostato prima del PBKDF2: ora che lo conosciamo lo si risalva col nuovo hash.
            val newSalt = generateParentalPinSalt()
            val newHash = hashParentalPin(pinEntryState.pin, newSalt)
            updateSettings { it.copy(parentalPinSalt = newSalt, parentalPinHash = newHash) }
        }

        updateState {
            copy(
                parentalPinEntryState = null,
                isParentalAuthInProgress = false,
            )
        }
        completeAction(pinEntryState.action)
    }

    fun onBiometricSucceeded(requestId: Long) {
        val request = state.value.biometricPromptRequest ?: return
        if (request.requestId != requestId) return
        updateState {
            copy(
                biometricPromptRequest = null,
                isParentalAuthInProgress = false,
            )
        }
        completeAction(request.action)
    }

    fun usePinInsteadOfBiometric(requestId: Long) {
        val request = state.value.biometricPromptRequest ?: return
        if (request.requestId != requestId) return
        showPinEntryForAction(request.action)
    }

    fun cancelBiometric(requestId: Long, message: String? = null) {
        val request = state.value.biometricPromptRequest ?: return
        if (request.requestId != requestId) return
        updateState {
            copy(
                biometricPromptRequest = null,
                isParentalAuthInProgress = false,
                pendingSearchAccessReturnTab = if (request.action == ParentalAction.OPEN_SEARCH) {
                    null
                } else {
                    pendingSearchAccessReturnTab
                },
                errorMessage = message ?: errorMessage,
            )
        }
    }

    fun requestSearchAccess() {
        val settings = state.value.settings
        val originTab = state.value.currentTab
        if (!settings.searchRequiresParentalUnlock()) {
            updateState { copy(currentTab = AppTab.SEARCH) }
            return
        }
        updateState { copy(pendingSearchAccessReturnTab = originTab) }
        if (!settings.parentalPinConfigured) {
            startPinSetup(
                mode = ParentalPinSetupMode.CREATE,
                completionAction = ParentalAction.OPEN_SEARCH,
            )
            return
        }
        requestAuthentication(ParentalAction.OPEN_SEARCH)
    }

    private fun requestAuthentication(action: ParentalAction) {
        if (state.value.isParentalAuthInProgress) return
        val settings = state.value.settings
        if (!settings.parentalPinConfigured) {
            startPinSetup(mode = ParentalPinSetupMode.CREATE, completionAction = action)
            return
        }
        if (settings.parentalBiometricEnabled && state.value.isBiometricAvailable) {
            val requestId = nextBiometricRequestId++
            updateState {
                copy(
                    isParentalAuthInProgress = true,
                    parentalPinEntryState = null,
                    biometricPromptRequest = ParentalBiometricPromptRequest(
                        requestId = requestId,
                        action = action,
                        title = text(R.string.parental_title),
                        subtitle = text(
                            when (action) {
                                ParentalAction.OPEN_SEARCH -> R.string.parental_auth_open_search
                                ParentalAction.CHANGE_PIN -> R.string.parental_auth_change_pin
                                ParentalAction.DISABLE_PARENTAL_CONTROL -> R.string.parental_auth_disable
                                ParentalAction.ENABLE_BIOMETRIC,
                                ParentalAction.DISABLE_BIOMETRIC -> R.string.parental_auth_biometric
                                ParentalAction.ALLOW_FILTERED_SEARCH -> R.string.parental_auth_filtered_search
                            },
                        ),
                    ),
                )
            }
        } else {
            showPinEntryForAction(action)
        }
    }

    private fun startPinSetup(
        mode: ParentalPinSetupMode,
        completionAction: ParentalAction? = null,
    ) {
        updateState {
            copy(
                isParentalAuthInProgress = true,
                parentalPinEntryState = null,
                biometricPromptRequest = null,
                parentalPinSetupState = ParentalPinSetupState(
                    mode = mode,
                    completionAction = completionAction,
                ),
            )
        }
    }

    private fun showPinEntryForAction(action: ParentalAction) {
        updateState {
            copy(
                biometricPromptRequest = null,
                isParentalAuthInProgress = true,
                parentalPinEntryState = ParentalPinEntryState(action = action),
            )
        }
    }

    private fun completeAction(action: ParentalAction) {
        when (action) {
            ParentalAction.OPEN_SEARCH -> updateState {
                copy(
                    currentTab = AppTab.SEARCH,
                    pendingSearchAccessReturnTab = null,
                )
            }
            ParentalAction.CHANGE_PIN -> startPinSetup(mode = ParentalPinSetupMode.CHANGE)
            ParentalAction.DISABLE_PARENTAL_CONTROL -> disable(clearCredentials = true)
            ParentalAction.ENABLE_BIOMETRIC -> updateSettings { it.copy(parentalBiometricEnabled = true) }
            ParentalAction.DISABLE_BIOMETRIC -> updateSettings { it.copy(parentalBiometricEnabled = false) }
            ParentalAction.ALLOW_FILTERED_SEARCH ->
                updateSettings { it.copy(parentalAllowFilteredSearch = true) }
        }
    }

    private fun disable(clearCredentials: Boolean) {
        updateSettings {
            if (clearCredentials) {
                it.copy(
                    parentalControlEnabled = false,
                    parentalPinConfigured = false,
                    parentalBiometricEnabled = false,
                    parentalAllowFilteredSearch = false,
                    parentalPinSalt = null,
                    parentalPinHash = null,
                )
            } else {
                it.copy(
                    parentalControlEnabled = false,
                    parentalBiometricEnabled = false,
                    parentalAllowFilteredSearch = false,
                )
            }
        }
        updateState {
            copy(
                currentTab = if (currentTab == AppTab.SEARCH) AppTab.LIBRARY else currentTab,
                pendingSearchAccessReturnTab = null,
                parentalPinSetupState = null,
                parentalPinEntryState = null,
                biometricPromptRequest = null,
                isParentalAuthInProgress = false,
            )
        }
    }

    companion object {
        private const val PARENTAL_PIN_LENGTH = 6

        fun isBiometricAvailable(context: Context): Boolean {
            return BiometricManager.from(context)
                .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
        }
    }
}
