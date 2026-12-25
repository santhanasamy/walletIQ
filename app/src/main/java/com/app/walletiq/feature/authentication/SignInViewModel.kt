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
    val canSkipSetup: Boolean = false,
    /** The device's linked account signs in with email, so passcode setup needs that sign-in first. */
    val linkedWithEmail: Boolean = false,
    /** An account is already linked to this device, so the form offers sign-in only, never sign-up. */
    val deviceLinked: Boolean = false,
    val emailAvailable: Boolean = false,
    val email: String = "",
    val password: String = "",
    val passwordConfirm: String = "",
    /** The email form creates a new account instead of signing in. */
    val signUp: Boolean = false,
    val emailBusy: Boolean = false,
    /** A non-error note, such as "reset email sent". */
    val notice: UiText? = null
)

private val EMAIL_PATTERN = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
internal const val MIN_PASSWORD_LENGTH = 6

internal fun weakPasswordMessage() = UiText.Res(R.string.signin_error_weak_password, listOf(MIN_PASSWORD_LENGTH))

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
            passcodeNeedsGoogle = passcodeNeedsGoogle,
            linkedWithEmail = google.linkedWithEmail(),
            deviceLinked = google.linked(),
            emailAvailable = authenticator.emailAvailable
        )
    })
    val state = _state.asStateFlow()
    private var pending: Job? = null
    private var googleJob: Job? = null
    /** Set only after a Google sign-in succeeded: from the tip, or from "Passcode login". */
    private var pinSetupAuthorized = false
    /** Google uid waiting for the existing PIN to confirm the link. Never persisted. */
    private var pendingUid: String? = null
    private var pendingProvider: String = GoogleAccountStore.PROVIDER_GOOGLE
    /** Passcode was tapped on an email-linked device, so the next email sign-in goes to PIN setup. */
    private var setupAfterSignIn = false
    private var emailJob: Job? = null

    private fun passcodeNeedsGoogle() = google.linked() && !store.configured()

    private fun checkRememberedSession(): Boolean {
        val currentUid = authenticator.currentUid()
        return when {
            authenticator.emailAvailable && google.linked() && currentUid != null && google.matches(currentUid) -> true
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
        setupAfterSignIn = false
        _state.value = SignInState(
            configured = store.configured(),
            unlocked = true,
            googleAvailable = _state.value.googleAvailable,
            emailAvailable = _state.value.emailAvailable,
            busy = false
        )
    }

    private fun signInFirstMessage() =
        UiText.Res(if (google.linkedWithEmail()) R.string.signin_error_email_first else R.string.signin_error_google_first)

    fun setEmail(value: String) { _state.update { it.copy(email = value, message = null, notice = null) } }
    fun setPassword(value: String) { _state.update { it.copy(password = value, message = null) } }
    fun setPasswordConfirm(value: String) { _state.update { it.copy(passwordConfirm = value, message = null) } }

    fun toggleSignUp() {
        if (_state.value.emailBusy) return
        // A linked device only accepts its own account, so a new one would be rejected and left orphaned.
        // Say so instead of opening the sign-up form; nothing is created in Firebase.
        if (!_state.value.signUp && google.linked()) {
            _state.update { it.copy(message = UiText.Res(R.string.signin_error_signup_linked), notice = null) }
            return
        }
        _state.update { it.copy(signUp = !it.signUp, password = "", passwordConfirm = "", message = null, notice = null) }
    }

    private fun anyBusy() = _state.value.let { it.busy || it.googleBusy || it.emailBusy }

    /** Signs in, or signs up, with the email form. The account then links to the device like Google does. */
    fun submitEmail() {
        if (anyBusy()) return
        val input = _state.value
        val email = input.email.trim()
        val problem = when {
            input.signUp && google.linked() -> UiText.Res(R.string.signin_error_signup_linked)
            !EMAIL_PATTERN.matches(email) -> UiText.Res(R.string.signin_error_invalid_email)
            input.password.isEmpty() -> UiText.Res(R.string.signin_error_password_required)
            input.signUp && input.password.length < MIN_PASSWORD_LENGTH -> weakPasswordMessage()
            input.signUp && input.password != input.passwordConfirm -> UiText.Res(R.string.signin_error_password_mismatch)
            !input.emailAvailable -> UiText.Res(R.string.signin_error_email_unavailable)
            else -> null
        }
        if (problem != null) {
            _state.update { it.copy(message = problem, notice = null) }
            return
        }
        val forSetup = setupAfterSignIn
        _state.update { it.copy(emailBusy = true, email = email, message = null, notice = null) }
        emailJob = viewModelScope.launch {
            try {
                val result = authenticator.signInWithEmail(email, input.password, input.signUp)
                if (_state.value.unlocked) {
                    authenticator.signOut()
                    return@launch
                }
                handleResult(result, forSetup, GoogleAccountStore.PROVIDER_EMAIL)
            } finally {
                _state.update { it.copy(emailBusy = false, password = "", passwordConfirm = "") }
            }
        }
    }

    fun resetPassword() {
        if (anyBusy()) return
        val email = _state.value.email.trim()
        if (!EMAIL_PATTERN.matches(email)) {
            _state.update { it.copy(message = UiText.Res(R.string.signin_error_reset_needs_email), notice = null) }
            return
        }
        if (!_state.value.emailAvailable) {
            _state.update { it.copy(message = UiText.Res(R.string.signin_error_email_unavailable), notice = null) }
            return
        }
        _state.update { it.copy(emailBusy = true, message = null, notice = null) }
        emailJob = viewModelScope.launch {
            try {
                val error = authenticator.sendPasswordReset(email)
                _state.update { it.copy(
                    message = error,
                    notice = if (error == null) UiText.Res(R.string.signin_notice_reset_sent) else null
                ) }
            } finally {
                _state.update { it.copy(emailBusy = false) }
            }
        }
    }

    fun checkPin(auto: Boolean = false) {
        val input = _state.value
        if (input.busy || input.pin.length !in 4..8) return
        if (!input.configured && google.linked() && !pinSetupAuthorized) {
            return error(signInFirstMessage())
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
                            pendingUid?.let { google.link(it, pendingProvider) }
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
            if (google.linkedWithEmail()) {
                setupAfterSignIn = true
                _state.update { it.copy(message = signInFirstMessage(), notice = null) }
            } else {
                startGoogle(activity, forSetup = true)
            }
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
            passcodeNeedsGoogle = passcodeNeedsGoogle(),
            linkedWithEmail = google.linkedWithEmail(),
            deviceLinked = google.linked()
        ) }
    }

    fun signInWithGoogle(activity: Activity) = startGoogle(activity, forSetup = false)

    private fun startGoogle(activity: Activity, forSetup: Boolean) {
        if (anyBusy()) return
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
                handleResult(result, forSetup, GoogleAccountStore.PROVIDER_GOOGLE)
            } finally {
                _state.update { it.copy(googleBusy = false) }
            }
        }
    }

    private fun handleResult(result: GoogleSignInResult, forSetup: Boolean, provider: String) {
        when (result) {
            is GoogleSignInResult.Success -> onAccountSuccess(result.uid, forSetup, provider)
            GoogleSignInResult.Cancelled -> {
                // No message, mode stays Choice
            }
            GoogleSignInResult.NoCredential -> {
                _state.update { it.copy(message = UiText.Res(R.string.signin_error_no_account)) }
            }
            GoogleSignInResult.Network -> {
                _state.update { it.copy(message = UiText.Res(R.string.signin_error_no_internet)) }
            }
            is GoogleSignInResult.Error -> {
                _state.update { it.copy(message = result.message) }
            }
        }
    }

    private fun onAccountSuccess(uid: String, forSetup: Boolean, provider: String) {
        setupAfterSignIn = false
        // The uid is all WalletIQ needs; Firebase keeps the session for remembered sign-ins.
        when {
            !google.linked() && !store.configured() -> {
                google.link(uid, provider)
                postUnlock()
            }
            !google.linked() -> {
                pendingUid = uid
                pendingProvider = provider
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
                    message = UiText.Res(
                        if (provider == GoogleAccountStore.PROVIDER_EMAIL) R.string.signin_error_email_not_linked
                        else R.string.signin_error_account_not_linked
                    )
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
        emailJob?.cancel()
        pinSetupAuthorized = false
        setupAfterSignIn = false
        pendingUid = null
        authenticator.signOut()
        _state.value = SignInState(
            configured = store.configured(),
            googleAvailable = authenticator.available,
            emailAvailable = authenticator.emailAvailable,
            passcodeNeedsGoogle = passcodeNeedsGoogle(),
            linkedWithEmail = google.linkedWithEmail(),
            deviceLinked = google.linked(),
            googleBusy = false
        )
    }
}
