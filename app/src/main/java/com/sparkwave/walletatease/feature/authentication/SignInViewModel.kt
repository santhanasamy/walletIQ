package com.sparkwave.walletatease.feature.authentication

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.ui.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

import com.sparkwave.walletatease.core.data.PinStore
import com.sparkwave.walletatease.core.data.AccountBindingStore
import com.sparkwave.walletatease.core.data.account.AccountDataEraser
import com.sparkwave.walletatease.core.data.backup.BackupService
import com.sparkwave.walletatease.core.data.backup.RescueOutcome
import com.sparkwave.walletatease.core.domain.account.DataSafetyGate
import com.sparkwave.walletatease.core.domain.account.SafetyAssessment
import com.sparkwave.walletatease.core.domain.backup.BackupCounts
import com.sparkwave.walletatease.core.domain.backup.BackupKind

/** [WipePending]: an earlier account switch didn't finish erasing, so nothing unlocks until the erase succeeds. */
internal enum class SignInMode { Choice, Passcode, PasscodeTip, LinkConfirm, Rebound, VerifyEmail, SwitchAccount, WipePending }

/** The word the user types to confirm erasing this device's data. */
internal const val ERASE_WORD = "ERASE"

/** Where Switch account started: Settings (bound account still signed in) or the sign-in screen (new account signed in). */
internal enum class SwitchOrigin { Settings, SignIn }

internal enum class RescueStatus { NotStarted, Saving, Verified, Failed }

internal data class SwitchState(
    val origin: SwitchOrigin,
    val fromHint: String?,
    val toHint: String?,
    val assessment: SafetyAssessment? = null,
    /** A rescue backup was saved from Settings before signing out. */
    val cleared: Boolean = false,
    /**
     * The person holding the phone may read this device's data. True for the Settings origin, after a
     * Settings clearance, on a device with no passcode (the user's decision), or once the passcode was entered.
     */
    val ownerVerified: Boolean = false,
    val rescue: RescueStatus = RescueStatus.NotStarted,
    val rescueCounts: BackupCounts? = null,
    val rescueError: UiText? = null,
    val confirmText: String = "",
    val erasing: Boolean = false,
    /** The wipe ran at least once, so the old data may be partly gone and Cancel is no longer offered. */
    val wipeStarted: Boolean = false
) {
    val dataSafe: Boolean get() = cleared || rescue == RescueStatus.Verified ||
        assessment == SafetyAssessment.NothingToLose || assessment == SafetyAssessment.Safe
    val canErase: Boolean get() = origin == SwitchOrigin.SignIn && dataSafe && confirmText.trim() == ERASE_WORD && !erasing &&
        (ownerVerified || assessment == SafetyAssessment.NothingToLose)
    val canContinue: Boolean get() = origin == SwitchOrigin.Settings && dataSafe
    val canCancel: Boolean get() = !erasing && !wipeStarted
    val canSaveRescue: Boolean get() = ownerVerified && !dataSafe && rescue != RescueStatus.Saving && assessment != null
}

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
    val emailAvailable: Boolean = false,
    val email: String = "",
    val password: String = "",
    val passwordConfirm: String = "",
    /** The email form creates a new account instead of signing in. */
    val signUp: Boolean = false,
    val emailBusy: Boolean = false,
    /** A non-error note, such as "reset email sent". */
    val notice: UiText? = null,
    /** Set only in [SignInMode.SwitchAccount]. */
    val switch: SwitchState? = null,
    /** The masked email shown in [SignInMode.VerifyEmail]. */
    val verifyHint: String? = null
)

/** An account that signed in but isn't bound yet. Kept in memory only. */
private data class PendingAccount(val uid: String, val provider: String, val email: String?)

private val EMAIL_PATTERN = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
internal const val MIN_PASSWORD_LENGTH = 6

internal fun weakPasswordMessage() = UiText.Res(R.string.signin_error_weak_password, listOf(MIN_PASSWORD_LENGTH))

@HiltViewModel
internal class SignInViewModel @Inject constructor(
    private val store: PinStore,
    private val binding: AccountBindingStore,
    private val authenticator: GoogleAuthenticator,
    private val gate: DataSafetyGate,
    private val eraser: AccountDataEraser,
    private val backups: BackupService,
    private val ledgerOwnership: com.sparkwave.walletatease.core.data.LedgerOwnership,
    private val errorReporter: com.sparkwave.walletatease.core.domain.account.ErrorReporter,
    private val io: CoroutineDispatcher,
    // Picks the account-link notice wording; its own file, never the app_lock keys.
    private val notices: com.sparkwave.walletatease.core.data.account.AccountNoticeStore
) : ViewModel() {
    private val _state = MutableStateFlow(run {
        val configured = store.configured()
        val googleAvailable = authenticator.available
        val passcodeNeedsGoogle = binding.linked() && !configured
        // An interrupted wipe must finish before anything unlocks.
        val wiping = eraser.pending()
        val unlocked = !wiping && checkRememberedSession()
        SignInState(
            configured = configured,
            unlocked = unlocked,
            busy = wiping,
            mode = if (wiping) SignInMode.WipePending else SignInMode.Choice,
            googleAvailable = googleAvailable,
            passcodeNeedsGoogle = passcodeNeedsGoogle,
            linkedWithEmail = binding.linkedWithEmail(),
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
    private var pendingProvider: String = AccountBindingStore.PROVIDER_GOOGLE
    private var pendingEmail: String? = null
    /** The signed-in account waiting in VerifyEmail or SwitchAccount. Never persisted. */
    private var pendingSwitch: PendingAccount? = null
    /** Passcode was tapped on an email-linked device, so the next email sign-in goes to PIN setup. */
    private var setupAfterSignIn = false
    private var emailJob: Job? = null
    private var assessJob: Job? = null
    private var rescueJob: Job? = null
    private var ownerPinJob: Job? = null

    init {
        // A remembered session is a way back into the bound account's data, like unlock().
        if (_state.value.unlocked) {
            binding.clearSwitchClearance()
        }
        if (_state.value.mode == SignInMode.WipePending) finishPendingWipe()
    }

    private fun wipePending() = _state.value.mode == SignInMode.WipePending

    private fun passcodeNeedsGoogle() = binding.linked() && !store.configured()

    private fun checkRememberedSession(): Boolean {
        val currentUid = authenticator.currentUid()
        return when {
            authenticator.emailAvailable && binding.linked() && currentUid != null && binding.matches(currentUid) -> true
            currentUid != null && (!binding.linked() || !binding.matches(currentUid)) -> {
                authenticator.signOut()
                false
            }
            else -> false
        }
    }

    private fun finishPendingWipe() {
        viewModelScope.launch {
            if (runErase().isSuccess) {
                authenticator.signOut()
                _state.update { it.copy(configured = store.configured()) }
                showChoice()
            } else {
                // Stay in WipePending: only a retry is offered until the erase succeeds.
                _state.update { it.copy(message = UiText.Res(R.string.signin_switch_error_erase), busy = false) }
            }
        }
    }

    fun retryPendingWipe() {
        if (_state.value.mode != SignInMode.WipePending || _state.value.busy) return
        _state.update { it.copy(busy = true, message = null) }
        finishPendingWipe()
    }

    private suspend fun runErase(): Result<Unit> = try {
        eraser.erase()
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun enter(pin: String) {
        if (_state.value.busy || wipePending()) return
        pending?.cancel()
        _state.update { it.copy(pin = pin, message = null) }
        if (_state.value.configured && pin.length in 4..8) checkPin(true)
    }
    fun confirm(value: String) { _state.update { it.copy(confirmation = value) } }
    fun error(message: UiText) { _state.update { it.copy(message = message, busy = false) } }
    fun unlock() {
        // Partly erased data must never unlock: biometrics and every other path end here.
        if (eraser.pending()) return
        pending?.cancel()
        cancelSwitchJobs()
        pinSetupAuthorized = false
        pendingUid = null
        pendingEmail = null
        pendingSwitch = null
        setupAfterSignIn = false
        // Any way back into the bound account's data voids an earlier Settings clearance.
        binding.clearSwitchClearance()
        _state.value = SignInState(
            configured = store.configured(),
            unlocked = true,
            googleAvailable = _state.value.googleAvailable,
            emailAvailable = _state.value.emailAvailable,
            busy = false
        )
    }

    private fun signInFirstMessage() =
        UiText.Res(if (binding.linkedWithEmail()) R.string.signin_error_email_first else R.string.signin_error_google_first)

    fun setEmail(value: String) { _state.update { it.copy(email = value, message = null, notice = null) } }
    fun setPassword(value: String) { _state.update { it.copy(password = value, message = null) } }
    fun setPasswordConfirm(value: String) { _state.update { it.copy(passwordConfirm = value, message = null) } }

    fun toggleSignUp() {
        if (_state.value.emailBusy) return
        _state.update { it.copy(signUp = !it.signUp, password = "", passwordConfirm = "", message = null, notice = null) }
    }

    private fun anyBusy() = _state.value.let { it.busy || it.googleBusy || it.emailBusy }

    /** Signs in, or signs up, with the email form. The account then links to the device like Google does. */
    fun submitEmail() {
        if (anyBusy() || wipePending()) return
        val input = _state.value
        val email = input.email.trim()
        val problem = when {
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
                handleResult(result, forSetup, AccountBindingStore.PROVIDER_EMAIL)
            } finally {
                _state.update { it.copy(emailBusy = false, password = "", passwordConfirm = "") }
            }
        }
    }

    fun resetPassword() {
        if (anyBusy() || wipePending()) return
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
        if (input.busy || input.mode == SignInMode.WipePending || input.pin.length !in 4..8) return
        if (!input.configured && binding.linked() && !pinSetupAuthorized) {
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
                            pendingUid?.let {
                                notices.setLinkNoticeKind(com.sparkwave.walletatease.core.data.account.LinkNoticeKind.Bind)
                                binding.link(it, pendingProvider, pendingEmail)
                            }
                            pendingUid = null
                            pendingEmail = null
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
        if (wipePending()) return
        if (passcodeNeedsGoogle()) {
            if (binding.linkedWithEmail()) {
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
        if (wipePending()) return
        pending?.cancel()
        _state.update { it.copy(busy = false) }
        when {
            _state.value.mode == SignInMode.LinkConfirm -> {
                pendingUid = null
                pendingEmail = null
                authenticator.signOut()
                showChoice()
            }
            _state.value.mode == SignInMode.VerifyEmail -> {
                pendingSwitch = null
                authenticator.signOut()
                showChoice()
            }
            _state.value.mode == SignInMode.SwitchAccount -> cancelSwitch()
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
            linkedWithEmail = binding.linkedWithEmail(),
            switch = null,
            verifyHint = null
        ) }
    }

    fun signInWithGoogle(activity: Activity) = startGoogle(activity, forSetup = false)

    private fun startGoogle(activity: Activity, forSetup: Boolean) {
        if (anyBusy() || wipePending()) return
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
                handleResult(result, forSetup, AccountBindingStore.PROVIDER_GOOGLE)
            } finally {
                _state.update { it.copy(googleBusy = false) }
            }
        }
    }

    private fun handleResult(result: GoogleSignInResult, forSetup: Boolean, provider: String) {
        when (result) {
            is GoogleSignInResult.Success -> onAccountSuccess(result, forSetup, provider)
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

    private fun onAccountSuccess(result: GoogleSignInResult.Success, forSetup: Boolean, provider: String) {
        setupAfterSignIn = false
        val uid = result.uid
        val email = result.email
        // The uid is all Wallet@Ease needs; Firebase keeps the session for remembered sign-ins.
        val check = BindingCheck(binding.linked(), binding.matches(uid), binding.matchesEmail(email), store.configured())
        when (decideAccount(check, result)) {
            AccountDecision.Bind -> {
                notices.setLinkNoticeKind(com.sparkwave.walletatease.core.data.account.LinkNoticeKind.Bind)
                binding.link(uid, provider, email)
                postUnlock()
            }
            AccountDecision.LinkConfirm -> {
                pendingUid = uid
                pendingProvider = provider
                pendingEmail = email
                _state.update { it.copy(
                    mode = SignInMode.LinkConfirm,
                    configured = true,
                    pin = "",
                    confirmation = "",
                    message = null
                ) }
            }
            AccountDecision.Unlock -> {
                binding.recordIdentity(uid, email)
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
            // matchesEmail(null) is false, so a Rebind decision always has an email.
            AccountDecision.Rebind -> rebindTo(uid, provider, email!!)
            AccountDecision.VerifyEmail -> {
                // The session stays live so the verification email can be sent and checked.
                pendingSwitch = PendingAccount(uid, provider, email)
                _state.update { it.copy(
                    mode = SignInMode.VerifyEmail,
                    verifyHint = email?.let { e -> AccountBindingStore.maskEmail(e) },
                    message = null,
                    notice = null
                ) }
            }
            AccountDecision.SwitchAccount -> openSwitch(PendingAccount(uid, provider, email))
        }
    }

    private fun rebindTo(uid: String, provider: String, email: String) {
        // Re-key the personal ledger from old uid to new uid
        // The old uid is the current personal ledger id (which is the old Firebase uid)
        viewModelScope.launch(io) {
            val oldUid = ledgerOwnership.getPersonalLedgerId()
            if (oldUid != null && oldUid != uid) {
                try {
                    ledgerOwnership.rebind(oldUid, uid)
                } catch (e: Exception) {
                    // Rebind failed - log and report to error reporter
                    android.util.Log.e("SignInViewModel", "Ledger rebind failed from $oldUid to $uid", e)
                    errorReporter.recordException(e, "SignInViewModel")
                    // Don't bind the new uid while data is still keyed to the old one
                    // Keep user on error state
                    withContext(Dispatchers.Main) {
                        _state.update { it.copy(
                            mode = SignInMode.Choice,
                            message = UiText.Res(R.string.signin_error_rebind_failed)
                        ) }
                    }
                    return@launch
                }
            }

            // After rebind completes, update binding and show Rebound screen
            withContext(Dispatchers.Main) {
                // Written before Rebound: the account-link notice after unlock uses the rebind wording.
                notices.setLinkNoticeKind(com.sparkwave.walletatease.core.data.account.LinkNoticeKind.Rebind)
                binding.rebind(uid, provider, email)
                pendingSwitch = null
                _state.update { it.copy(
                    mode = SignInMode.Rebound,
                    verifyHint = null,
                    message = null,
                    notice = null,
                    linkedWithEmail = binding.linkedWithEmail(),
                    passcodeNeedsGoogle = passcodeNeedsGoogle()
                ) }
            }
        }
    }

    fun acknowledgeRebind() {
        if (_state.value.mode != SignInMode.Rebound) return
        postUnlock()
    }

    fun sendVerification() {
        if (_state.value.mode != SignInMode.VerifyEmail || anyBusy()) return
        _state.update { it.copy(busy = true, message = null, notice = null) }
        viewModelScope.launch {
            val error = try {
                authenticator.sendEmailVerification()
            } finally {
                _state.update { it.copy(busy = false) }
            }
            _state.update { it.copy(
                message = error,
                notice = if (error == null) UiText.Res(R.string.signin_rebind_sent, listOf(it.verifyHint.orEmpty())) else null
            ) }
        }
    }

    fun checkVerification() {
        if (_state.value.mode != SignInMode.VerifyEmail || anyBusy()) return
        val account = pendingSwitch ?: return
        _state.update { it.copy(busy = true, message = null, notice = null) }
        viewModelScope.launch {
            val result = try {
                authenticator.reloadUser()
            } finally {
                _state.update { it.copy(busy = false) }
            }
            if (_state.value.mode != SignInMode.VerifyEmail) return@launch
            when {
                result is GoogleSignInResult.Success && result.emailVerified && result.uid == account.uid &&
                    result.email != null && binding.matchesEmail(result.email) -> rebindTo(result.uid, account.provider, result.email)
                result is GoogleSignInResult.Error -> _state.update { it.copy(message = result.message) }
                result == GoogleSignInResult.Network ->
                    _state.update { it.copy(message = UiText.Res(R.string.signin_error_no_internet)) }
                else -> _state.update { it.copy(message = UiText.Res(R.string.signin_rebind_not_verified)) }
            }
        }
    }

    fun switchInsteadOfVerify() {
        if (_state.value.mode != SignInMode.VerifyEmail || anyBusy()) return
        val account = pendingSwitch ?: return
        openSwitch(account)
    }

    /**
     * The login path: [account] is signed in and stays signed in until Cancel or Erase. A new account must not
     * read the old data, so a device with a passcode asks for it before the rescue backup (see [verifySwitchPin]).
     * With no passcode there is nothing to check: by the user's decision anyone holding the phone may save it.
     */
    private fun openSwitch(account: PendingAccount) {
        pendingSwitch = account
        val cleared = binding.switchCleared()
        _state.update { it.copy(
            mode = SignInMode.SwitchAccount,
            switch = SwitchState(
                origin = SwitchOrigin.SignIn,
                fromHint = binding.emailHint(),
                toHint = account.email?.let { e -> AccountBindingStore.maskEmail(e) },
                cleared = cleared,
                ownerVerified = cleared || !store.configured()
            ),
            pin = "",
            confirmation = "",
            message = null,
            notice = null,
            verifyHint = null
        ) }
        assess()
    }

    /** Settings → Switch account. The bound account's session stays live. */
    fun beginSwitch() {
        if (!_state.value.unlocked) return
        pendingSwitch = null
        _state.update { it.copy(
            unlocked = false,
            mode = SignInMode.SwitchAccount,
            switch = SwitchState(SwitchOrigin.Settings, binding.emailHint(), null, ownerVerified = true),
            message = null,
            notice = null
        ) }
        assess()
    }

    private fun assess() {
        assessJob?.cancel()
        assessJob = viewModelScope.launch {
            val assessment = try {
                gate.assess()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // When in doubt, ask for a backup.
                SafetyAssessment.BackupRequired(SafetyAssessment.BackupRequired.Reason.AccountUnavailable)
            }
            updateSwitch { it.copy(assessment = assessment) }
        }
    }

    private fun updateSwitch(change: (SwitchState) -> SwitchState) {
        _state.update { state -> state.switch?.let { state.copy(switch = change(it)) } ?: state }
    }

    private fun cancelSwitchJobs() {
        assessJob?.cancel()
        rescueJob?.cancel()
        ownerPinJob?.cancel()
        assessJob = null
        rescueJob = null
        ownerPinJob = null
    }

    fun setSwitchConfirm(value: String) = updateSwitch { it.copy(confirmText = value) }

    /** Login path: the device passcode proves the person holding the phone may save (and erase) this data. */
    fun verifySwitchPin(pin: String) {
        val switch = _state.value.switch ?: return
        if (switch.origin != SwitchOrigin.SignIn || switch.ownerVerified || ownerPinJob?.isActive == true) return
        _state.update { it.copy(message = null) }
        ownerPinJob = viewModelScope.launch {
            val ok = try {
                withContext(io) { store.verify(pin) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                _state.update { it.copy(message = UiText.Res(R.string.signin_error_check_pin)) }
                return@launch
            }
            if (ok) {
                updateSwitch { it.copy(ownerVerified = true) }
            } else {
                _state.update { it.copy(message = UiText.Res(R.string.signin_error_incorrect_pin)) }
            }
        }
    }

    /** Marks the rescue as saving before the file picker opens, and returns the suggested file name. */
    fun startRescue(): String {
        updateSwitch { if (it.ownerVerified) it.copy(rescue = RescueStatus.Saving, rescueError = null) else it }
        return backups.fileName(BackupKind.Rescue)
    }

    fun saveRescue(uri: String) {
        if (_state.value.switch?.ownerVerified != true) return
        updateSwitch { it.copy(rescue = RescueStatus.Saving, rescueError = null) }
        rescueJob?.cancel()
        rescueJob = viewModelScope.launch {
            val outcome = try {
                backups.saveVerified(uri, BackupKind.Rescue)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                RescueOutcome.Failed(UiText.Res(R.string.backup_rescue_error_build))
            }
            updateSwitch {
                when (outcome) {
                    is RescueOutcome.Verified ->
                        it.copy(rescue = RescueStatus.Verified, rescueCounts = outcome.counts, rescueError = null)
                    is RescueOutcome.Failed -> it.copy(rescue = RescueStatus.Failed, rescueError = outcome.reason)
                }
            }
        }
    }

    /** The picker closed without a file. Not an error. */
    fun rescueCancelled() = updateSwitch {
        if (it.rescue == RescueStatus.Saving) it.copy(rescue = RescueStatus.NotStarted) else it
    }

    /** Settings origin: the data is safe, so sign out and let the other account sign in. */
    fun continueSwitch() {
        val switch = _state.value.switch ?: return
        if (!switch.canContinue) return
        cancelSwitchJobs()
        binding.setSwitchClearance()
        authenticator.signOut()
        showChoice()
        _state.update { it.copy(configured = store.configured(), notice = UiText.Res(R.string.signin_switch_notice_sign_in_other)) }
    }

    /** SignIn origin: erases this device's data, then binds the signed-in account. */
    fun confirmErase() {
        val switch = _state.value.switch ?: return
        val account = pendingSwitch ?: return
        if (!switch.canErase) return
        cancelSwitchJobs()
        updateSwitch { it.copy(erasing = true, wipeStarted = true) }
        _state.update { it.copy(message = null) }
        viewModelScope.launch {
            if (runErase().isSuccess) {
                notices.setLinkNoticeKind(com.sparkwave.walletatease.core.data.account.LinkNoticeKind.Bind)
                binding.link(account.uid, account.provider, account.email)
                pendingSwitch = null
                _state.update { it.copy(
                    mode = SignInMode.Choice,
                    switch = null,
                    configured = store.configured(),
                    passcodeNeedsGoogle = passcodeNeedsGoogle(),
                    linkedWithEmail = binding.linkedWithEmail(),
                    pin = "",
                    confirmation = ""
                ) }
                // The PIN and the tip flag were erased, so this lands on the passcode tip.
                postUnlock()
            } else {
                updateSwitch { it.copy(erasing = false) }
                _state.update { it.copy(message = UiText.Res(R.string.signin_switch_error_erase)) }
            }
        }
    }

    fun cancelSwitch() {
        val switch = _state.value.switch ?: return
        if (!switch.canCancel) return
        cancelSwitchJobs()
        when (switch.origin) {
            SwitchOrigin.SignIn -> {
                authenticator.signOut()
                pendingSwitch = null
                showChoice()
            }
            SwitchOrigin.Settings -> unlock()
        }
    }

    private fun postUnlock() {
        // Adopt the personal ledger to this uid before unlocking
        viewModelScope.launch(io) {
            val uid = authenticator.currentUid()
            if (uid != null) {
                try {
                    ledgerOwnership.adopt(uid)
                } catch (e: Exception) {
                    // Adoption failed - log and report to Crashlytics
                    // Continue anyway since adoption is idempotent and will retry on next unlock/sync
                    android.util.Log.e("SignInViewModel", "Ledger adoption failed for uid $uid", e)
                    com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().recordException(e)
                }
            }

            // After adoption completes, proceed with unlock flow
            withContext(Dispatchers.Main) {
                if (!store.configured() && !binding.tipShown()) {
                    _state.update { it.copy(mode = SignInMode.PasscodeTip) }
                } else {
                    unlock()
                }
            }
        }
    }

    fun acceptPasscodeTip() {
        if (_state.value.mode != SignInMode.PasscodeTip) return
        binding.markTipShown()
        pinSetupAuthorized = true
        _state.update { it.copy(mode = SignInMode.Passcode, canSkipSetup = true) }
    }

    fun dismissPasscodeTip() {
        if (_state.value.mode != SignInMode.PasscodeTip) return
        binding.markTipShown()
        unlock()
    }

    fun profile(): GoogleProfile? = authenticator.currentProfile()

    fun signOut() {
        pending?.cancel()
        googleJob?.cancel()
        emailJob?.cancel()
        cancelSwitchJobs()
        pinSetupAuthorized = false
        setupAfterSignIn = false
        pendingUid = null
        pendingEmail = null
        pendingSwitch = null
        authenticator.signOut()
        _state.value = SignInState(
            configured = store.configured(),
            mode = if (eraser.pending()) SignInMode.WipePending else SignInMode.Choice,
            googleAvailable = authenticator.available,
            emailAvailable = authenticator.emailAvailable,
            passcodeNeedsGoogle = passcodeNeedsGoogle(),
            linkedWithEmail = binding.linkedWithEmail(),
            googleBusy = false
        )
    }
}
