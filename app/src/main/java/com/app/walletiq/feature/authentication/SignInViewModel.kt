package com.app.walletiq.feature.authentication

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.walletiq.R
import com.app.walletiq.core.ui.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

import com.app.walletiq.core.data.PinStore
import com.app.walletiq.core.data.GoogleAccountStore

internal enum class SignInMode { Choice, Passcode, PasscodeTip, LinkConfirm }

internal data class SignInState(
    val configured: Boolean,
    val unlocked: Boolean = false,
    val pin: String = "",
    val confirmation: String = "",
    val message: UiText? = null,
    val busy: Boolean = false,
    val mode: SignInMode = SignInMode.Choice,
    val googleAvailable: Boolean = false,
    val googleBusy: Boolean = false,
    /** Google is linked but no PIN exists, so "Passcode login" needs Google first. */
    val passcodeNeedsGoogle: Boolean = false,
    /** PIN setup was reached after a Google sign-in, so Back unlocks and reads "Skip". */
    val canSkipSetup: Boolean = false
)

@HiltViewModel
internal class SignInViewModel @Inject constructor(
    private val store: PinStore,
    private val google: GoogleAccountStore,
    private val authenticator: GoogleAuthenticator,
    private val io: CoroutineDispatcher
) : ViewModel() {
    private val _state = MutableStateFlow(run {
        val configured = store.configured()
        val googleAvailable = authenticator.available
        val passcodeNeedsGoogle = google.linked() && !configured
        val unlocked = checkRememberedSession()
        SignInState(
            configured = configured,
            unlocked = unlocked,
            googleAvailable = googleAvailable,
            passcodeNeedsGoogle = passcodeNeedsGoogle
        )
    })
    val state = _state.asStateFlow()
    private var pending: Job? = null
    private var googleJob: Job? = null
    /** Set only after a Google sign-in succeeded: from the tip, or from "Passcode login". */
    private var pinSetupAuthorized = false
    /** Google uid waiting for the existing PIN to confirm the link. Never persisted. */
    private var pendingUid: String? = null

    private fun passcodeNeedsGoogle() = google.linked() && !store.configured()

    private fun checkRememberedSession(): Boolean {
        val currentUid = authenticator.currentUid()
        return when {
            authenticator.available && google.linked() && currentUid != null && google.matches(currentUid) -> true
            currentUid != null && (!google.linked() || !google.matches(currentUid)) -> {
                authenticator.signOut()
                false
            }
            else -> false
        }
    }

    fun enter(pin: String) {
        if (_state.value.busy) return
        pending?.cancel()
        _state.update { it.copy(pin = pin, message = null) }
        if (_state.value.configured && pin.length in 4..8) checkPin(true)
    }
    fun confirm(value: String) { _state.update { it.copy(confirmation = value) } }
    fun error(message: UiText) { _state.update { it.copy(message = message, busy = false) } }
    fun unlock() {
        pending?.cancel()
        pinSetupAuthorized = false
        pendingUid = null
        _state.value = SignInState(
            configured = store.configured(),
            unlocked = true,
            googleAvailable = _state.value.googleAvailable,
            busy = false
        )
    }

    fun checkPin(auto: Boolean = false) {
        val input = _state.value
        if (input.busy || input.pin.length !in 4..8) return
        if (!input.configured && google.linked() && !pinSetupAuthorized) {
            return error(UiText.Res(R.string.signin_error_google_first))
        }
        if (!input.configured && input.pin != input.confirmation) return error(UiText.Res(R.string.signin_error_pin_mismatch))
        val linking = input.mode == SignInMode.LinkConfirm
        pending?.cancel()
        pending = viewModelScope.launch {
            if (auto) delay(150) else _state.update { it.copy(busy = true) }
            try {
                val ok = withContext(io) {
                    if (input.configured) store.verify(input.pin)
                    else if (!store.configured()) { store.set(input.pin); true }
                    else false
                }
                if (!_state.value.unlocked && _state.value.pin == input.pin) {
                    if (ok) {
                        if (linking) {
                            pendingUid?.let { google.link(it) }
                            pendingUid = null
                        }
                        pending = null  // Clear before unlock to avoid self-cancel
                        unlock()
                    }
                    else if (!auto) _state.update { it.copy(
                        pin = "",
                        confirmation = "",
                        message = UiText.Res(R.string.signin_error_incorrect_pin),
                        busy = false
                    ) }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                error(UiText.Res(R.string.signin_error_check_pin))
            }
        }
    }

    fun showPasscode(activity: Activity) {
        if (passcodeNeedsGoogle()) {
            startGoogle(activity, forSetup = true)
            return
        }
        pinSetupAuthorized = false
        _state.update { it.copy(mode = SignInMode.Passcode, message = null, canSkipSetup = false) }
    }

    fun back() {
        pending?.cancel()
        _state.update { it.copy(busy = false) }
        when {
            _state.value.mode == SignInMode.LinkConfirm -> {
                pendingUid = null
                authenticator.signOut()
                showChoice()
            }
            pinSetupAuthorized -> unlock()
            else -> showChoice()
        }
    }

    private fun showChoice() {
        pending?.cancel()
        pinSetupAuthorized = false
        _state.update { it.copy(
            mode = SignInMode.Choice,
            pin = "",
            confirmation = "",
            message = null,
            busy = false,
            canSkipSetup = false,
            passcodeNeedsGoogle = passcodeNeedsGoogle()
        ) }
    }

    fun signInWithGoogle(activity: Activity) = startGoogle(activity, forSetup = false)

    private fun startGoogle(activity: Activity, forSetup: Boolean) {
        if (_state.value.googleBusy || _state.value.busy) return
        if (!_state.value.googleAvailable) {
            if (passcodeNeedsGoogle()) {
                _state.update { it.copy(message = UiText.Res(R.string.signin_error_google_unavailable)) }
            }
            return
        }

        _state.update { it.copy(googleBusy = true, message = null) }
        googleJob = viewModelScope.launch {
            try {
                val result = authenticator.signIn(activity)
                if (_state.value.unlocked) {
                    authenticator.signOut()
                    return@launch
                }
                when (result) {
                    is GoogleSignInResult.Success -> onGoogleSuccess(result.uid, forSetup)
                    GoogleSignInResult.Cancelled -> {
                        // No message, mode stays Choice
                    }
                    GoogleSignInResult.NoCredential -> {
                        _state.update { it.copy(
                            message = UiText.Res(R.string.signin_error_no_account)
                        ) }
                    }
                    GoogleSignInResult.Network -> {
                        _state.update { it.copy(
                            message = UiText.Res(R.string.signin_error_no_internet)
                        ) }
                    }
                    is GoogleSignInResult.Error -> {
                        _state.update { it.copy(message = result.message) }
                    }
                }
            } finally {
                _state.update { it.copy(googleBusy = false) }
            }
        }
    }

    private fun onGoogleSuccess(uid: String, forSetup: Boolean) {
        // The uid is all WalletIQ needs; Firebase keeps the session for remembered sign-ins.
        when {
            !google.linked() && !store.configured() -> {
                google.link(uid)
                postUnlock()
            }
            !google.linked() -> {
                pendingUid = uid
                _state.update { it.copy(
                    mode = SignInMode.LinkConfirm,
                    configured = true,
                    pin = "",
                    confirmation = "",
                    message = null
                ) }
            }
            google.matches(uid) -> {
                if (forSetup && !store.configured()) {
                    pinSetupAuthorized = true
                    _state.update { it.copy(
                        mode = SignInMode.Passcode,
                        configured = false,
                        pin = "",
                        confirmation = "",
                        message = null,
                        canSkipSetup = true
                    ) }
                } else {
                    postUnlock()
                }
            }
            else -> {
                authenticator.signOut()
                _state.update { it.copy(
                    message = UiText.Res(R.string.signin_error_account_not_linked)
                ) }
            }
        }
    }

    private fun postUnlock() {
        if (!store.configured() && !google.tipShown()) {
            _state.update { it.copy(mode = SignInMode.PasscodeTip) }
        } else {
            unlock()
        }
    }

    fun acceptPasscodeTip() {
        if (_state.value.mode != SignInMode.PasscodeTip) return
        google.markTipShown()
        pinSetupAuthorized = true
        _state.update { it.copy(mode = SignInMode.Passcode, canSkipSetup = true) }
    }

    fun dismissPasscodeTip() {
        if (_state.value.mode != SignInMode.PasscodeTip) return
        google.markTipShown()
        unlock()
    }

    fun profile(): GoogleProfile? = authenticator.currentProfile()

    fun signOut() {
        pending?.cancel()
        googleJob?.cancel()
        pinSetupAuthorized = false
        pendingUid = null
        authenticator.signOut()
        _state.value = SignInState(
            configured = store.configured(),
            googleAvailable = authenticator.available,
            passcodeNeedsGoogle = passcodeNeedsGoogle(),
            googleBusy = false
        )
    }
}
