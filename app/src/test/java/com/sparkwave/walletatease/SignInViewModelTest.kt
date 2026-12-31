package com.sparkwave.walletatease

import android.app.Activity
import app.cash.turbine.test
import com.sparkwave.walletatease.core.data.AccountBindingStore
import com.sparkwave.walletatease.core.data.PinStore
import com.sparkwave.walletatease.core.data.account.AccountDataEraser
import com.sparkwave.walletatease.core.data.backup.BackupService
import com.sparkwave.walletatease.core.data.backup.RescueOutcome
import com.sparkwave.walletatease.core.domain.account.DataSafetyGate
import com.sparkwave.walletatease.core.domain.account.SafetyAssessment
import com.sparkwave.walletatease.core.domain.backup.BackupCounts
import com.sparkwave.walletatease.core.domain.backup.BackupKind
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.feature.authentication.*
import io.mockk.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SignInViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var pins: PinStore
    private lateinit var google: AccountBindingStore
    private lateinit var authenticator: FakeAuthenticator
    private lateinit var activity: Activity
    private lateinit var gate: DataSafetyGate
    private lateinit var eraser: AccountDataEraser
    private lateinit var backups: BackupService
    private lateinit var ledgerOwnership: com.sparkwave.walletatease.core.data.LedgerOwnership
    private lateinit var errorReporter: com.sparkwave.walletatease.core.domain.account.ErrorReporter
    private lateinit var vm: SignInViewModel
    private val notices = mockk<com.sparkwave.walletatease.core.data.account.AccountNoticeStore>(relaxed = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        pins = mockk(relaxed = false)
        google = mockk(relaxed = true)
        activity = mockk(relaxed = true)
        gate = mockk()
        eraser = mockk()
        backups = mockk()
        ledgerOwnership = mockk(relaxed = true)
        errorReporter = mockk(relaxed = true)
        coEvery { gate.assess() } returns SafetyAssessment.BackupRequired(SafetyAssessment.BackupRequired.Reason.SyncUnavailable)
        every { eraser.pending() } returns false
        coEvery { eraser.erase() } returns Result.success(Unit)
        every { backups.fileName(BackupKind.Rescue) } returns "walletatease_rescue_x.json"
        every { google.emailHint() } returns "sa•••@gmail.com"
        every { google.matchesEmail(any()) } returns false
        every { google.switchCleared() } returns false
    }

    private fun newVm(auth: GoogleAuthenticator = authenticator) =
        SignInViewModel(pins, google, auth, gate, eraser, backups, ledgerOwnership, errorReporter, dispatcher, notices)

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createVm(
        pinConfigured: Boolean = false,
        googleLinked: Boolean = false,
        googleAvailable: Boolean = true,
        tipShown: Boolean = false,
        emailLinked: Boolean = false,
        wipePending: Boolean = false,
        sessionUid: String? = null
    ) {
        every { pins.configured() } returns pinConfigured
        every { pins.verify(any()) } returns false
        every { pins.verify("1234") } returns true
        every { pins.set(any()) } just Runs
        every { google.linked() } returns googleLinked
        every { google.linkedWithEmail() } returns emailLinked
        every { google.matches(any()) } returns false
        every { google.matches("u1") } returns googleLinked
        every { google.tipShown() } returns tipShown
        every { google.markTipShown() } just Runs
        every { google.link(any()) } just Runs
        every { google.link(any(), any()) } just Runs
        every { google.link(any(), any(), any()) } just Runs
        every { google.emailHint() } returns "sa•••@gmail.com"
        every { google.matchesEmail(any()) } returns false
        every { google.switchCleared() } returns false
        every { eraser.pending() } returns wipePending
        authenticator = FakeAuthenticator(googleAvailable, GoogleSignInResult.Success("u1", "User"))
        authenticator.currentUidValue = sessionUid
        vm = newVm()
    }

    @Test
    fun firstGoogleSignInWithPinRequiresLinkConfirm() = runTest {
        createVm(pinConfigured = true, googleLinked = false)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(SignInMode.LinkConfirm, vm.state.value.mode)
        assertFalse(vm.state.value.unlocked)
        verify(exactly = 0) { google.link(any()) }
    }

    @Test
    fun firstGoogleSignInWithoutPinShowsTip() = runTest {
        createVm(pinConfigured = false, googleLinked = false, tipShown = false)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(SignInMode.PasscodeTip, vm.state.value.mode)
        assertFalse(vm.state.value.unlocked)
    }

    @Test
    fun dismissTipUnlocks() = runTest {
        createVm(pinConfigured = false, googleLinked = false, tipShown = false)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        vm.dismissPasscodeTip()
        verify(exactly = 1) { google.markTipShown() }
        assertTrue(vm.state.value.unlocked)
    }

    @Test
    fun acceptTipOpensPasscodeSetup() = runTest {
        createVm(pinConfigured = false, googleLinked = false, tipShown = false)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        vm.acceptPasscodeTip()
        assertEquals(SignInMode.Passcode, vm.state.value.mode)
        assertFalse(vm.state.value.configured)
        assertFalse(vm.state.value.unlocked)
    }

    @Test
    fun tipNotShownTwice() = runTest {
        createVm(pinConfigured = false, googleLinked = false, tipShown = true)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertTrue(vm.state.value.unlocked)
        assertNotEquals(SignInMode.PasscodeTip, vm.state.value.mode)
    }

    @Test
    fun sameAccountUnlocks() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertTrue(vm.state.value.unlocked)
        verify(exactly = 0) { google.link(any()) }
    }

    @Test
    fun otherAccountGoesToSwitchAccount() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        authenticator.next = GoogleSignInResult.Success("u2", "Other", "jo@gmail.com", true)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertFalse(vm.state.value.unlocked)
        assertEquals(SignInMode.SwitchAccount, vm.state.value.mode)
        assertEquals(0, authenticator.signOutCount)
        assertEquals("sa•••@gmail.com", vm.state.value.switch?.fromHint)
        assertTrue(vm.state.value.switch?.assessment is SafetyAssessment.BackupRequired)
    }

    @Test
    fun cancelShowsNoError() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        authenticator.next = GoogleSignInResult.Cancelled
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(null, vm.state.value.message)
        assertEquals(SignInMode.Choice, vm.state.value.mode)
        assertFalse(vm.state.value.unlocked)
    }

    @Test
    fun networkErrorShowsMessage() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        authenticator.next = GoogleSignInResult.Network
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.signin_error_no_internet), vm.state.value.message)
    }

    @Test
    fun noCredentialShowsMessage() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        authenticator.next = GoogleSignInResult.NoCredential
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.signin_error_no_account), vm.state.value.message)
    }

    @Test
    fun googleSignInIgnoredWhileBusy() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        val deferred = CompletableDeferred<GoogleSignInResult>()
        authenticator.deferred = deferred
        vm.signInWithGoogle(activity)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(1, authenticator.signInCount)
        deferred.complete(GoogleSignInResult.Success("u1", "User"))
        advanceUntilIdle()
    }

    @Test
    fun googleUnavailableDisablesButton() = runTest {
        createVm(pinConfigured = true, googleLinked = true, googleAvailable = false)
        assertFalse(vm.state.value.googleAvailable)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(0, authenticator.signInCount)
    }

    @Test
    fun existingPinStillUnlocks() = runTest {
        createVm(pinConfigured = true, googleLinked = false)
        vm.showPasscode(activity)
        vm.enter("1234")
        advanceUntilIdle()
        assertTrue(vm.state.value.unlocked)
        assertNotEquals(SignInMode.PasscodeTip, vm.state.value.mode)
    }

    @Test
    fun wrongPinKeepsPasscodeMode() = runTest {
        createVm(pinConfigured = true, googleLinked = false)
        vm.showPasscode(activity)
        vm.enter("9999")
        vm.checkPin()
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.signin_error_incorrect_pin), vm.state.value.message)
        assertEquals(SignInMode.Passcode, vm.state.value.mode)
    }

    @Test
    fun backReturnsToChoice() = runTest {
        createVm(pinConfigured = true, googleLinked = false)
        vm.showPasscode(activity)
        vm.enter("12")
        vm.back()
        assertEquals(SignInMode.Choice, vm.state.value.mode)
        assertEquals("", vm.state.value.pin)
    }

    @Test
    fun unlinkedGoogleWithExistingPinRequiresPinToLink() = runTest {
        createVm(pinConfigured = true, googleLinked = false)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(SignInMode.LinkConfirm, vm.state.value.mode)
        assertFalse(vm.state.value.unlocked)
        verify(exactly = 0) { google.link(any()) }
    }

    @Test
    fun linkConfirmCorrectPinLinksAndUnlocks() = runTest {
        createVm(pinConfigured = true, googleLinked = false)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(SignInMode.LinkConfirm, vm.state.value.mode)
        vm.enter("1234")
        advanceUntilIdle()
        verify(exactly = 1) { google.link("u1") }
        assertTrue(vm.state.value.unlocked)
        assertNotEquals(SignInMode.PasscodeTip, vm.state.value.mode)
    }

    @Test
    fun linkConfirmWrongPinDoesNotLink() = runTest {
        createVm(pinConfigured = true, googleLinked = false)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(SignInMode.LinkConfirm, vm.state.value.mode)
        vm.enter("9999")
        // In LinkConfirm mode, configured is true so auto-check happens
        // But the auto-check doesn't show a message if PIN is wrong
        // Need to manually trigger checkPin to get the message
        vm.checkPin()
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.signin_error_incorrect_pin), vm.state.value.message)
        assertEquals(SignInMode.LinkConfirm, vm.state.value.mode)
        verify(exactly = 0) { google.link(any()) }
    }

    @Test
    fun linkConfirmBackDiscardsPendingLink() = runTest {
        createVm(pinConfigured = true, googleLinked = false)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(SignInMode.LinkConfirm, vm.state.value.mode)
        vm.back()
        assertEquals(SignInMode.Choice, vm.state.value.mode)
        verify(exactly = 0) { google.link(any()) }
        // signOut called once on back from LinkConfirm
        assertEquals(1, authenticator.signOutCount)
    }

    @Test
    fun googleOnlyNoPinCannotSetPinWithoutGoogle() = runTest {
        createVm(pinConfigured = false, googleLinked = true)
        // Try to set PIN without authorization
        // Simulate unauthorized attempt: user somehow gets to Passcode mode without Google
        // In real app, showPasscode would trigger Google first
        // This tests the defense in depth: checkPin validates pinSetupAuthorized
        vm.enter("1234")
        vm.confirm("1234")
        vm.checkPin()
        // Message should appear without calling pins.set
        verify(exactly = 0) { pins.set(any()) }
        assertEquals(UiText.Res(R.string.signin_error_google_first), vm.state.value.message)
    }

    @Test
    fun googleOnlyPasscodeLoginRunsGoogleThenSetup() = runTest {
        createVm(pinConfigured = false, googleLinked = true)
        vm.showPasscode(activity)
        advanceUntilIdle()
        // showPasscode with passcodeNeedsGoogle triggers Google sign-in
        assertEquals(1, authenticator.signInCount)
        assertEquals(SignInMode.Passcode, vm.state.value.mode)
        assertFalse(vm.state.value.configured)
        // Now create PIN
        vm.enter("1234")
        vm.confirm("1234")
        vm.checkPin()
        advanceUntilIdle()
        verify(exactly = 1) { pins.set("1234") }
        assertTrue(vm.state.value.unlocked)
    }

    @Test
    fun firebaseSessionKeptAfterSuccessfulMatch() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertTrue(vm.state.value.unlocked)
        // signOut is NOT called after a successful match (session is kept)
        assertEquals(0, authenticator.signOutCount)
    }

    @Test
    fun unlockKeepsRealConfiguredFlag() = runTest {
        createVm(pinConfigured = false, googleLinked = true, tipShown = true)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertTrue(vm.state.value.unlocked)
        assertFalse(vm.state.value.configured)
    }

    @Test
    fun backDuringPinCheckResetsBusy() = runTest {
        createVm(pinConfigured = true, googleLinked = false)
        vm.showPasscode(activity)
        vm.enter("1234")
        // Don't wait for completion, call back immediately
        vm.back()
        assertFalse(vm.state.value.busy)
        assertEquals(SignInMode.Choice, vm.state.value.mode)
        // Should be able to enter again
        vm.showPasscode(activity)
        vm.enter("1234")
        advanceUntilIdle()
        assertTrue(vm.state.value.unlocked)
    }

    @Test
    fun tipActionsIgnoredOutsideTipMode() = runTest {
        createVm(pinConfigured = true, googleLinked = false)
        // Start in Choice mode
        assertEquals(SignInMode.Choice, vm.state.value.mode)
        vm.dismissPasscodeTip()
        assertFalse(vm.state.value.unlocked)
        assertEquals(SignInMode.Choice, vm.state.value.mode)

        vm.acceptPasscodeTip()
        assertFalse(vm.state.value.unlocked)
        assertEquals(SignInMode.Choice, vm.state.value.mode)
    }

    @Test
    fun setupNeverOverwritesExistingPin() = runTest {
        // Simulate race condition: VM created when configured=false, but by checkPin time it's true
        every { pins.configured() } returns false andThen true
        every { pins.verify(any()) } returns false
        every { pins.set(any()) } just Runs
        every { google.linked() } returns false
        every { google.matches(any()) } returns false
        every { google.tipShown() } returns true
        every { google.markTipShown() } just Runs
        every { google.link(any()) } just Runs
        authenticator = FakeAuthenticator(true, GoogleSignInResult.Success("u1", "User"))

        vm = newVm()

        // Sign in with Google (no PIN exists yet according to initial state)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()

        // Try to set a PIN - but configured() now returns true (race condition)
        vm.enter("1234")
        vm.confirm("1234")
        vm.checkPin()
        advanceUntilIdle()

        // The re-check should prevent overwrite
        verify(exactly = 0) { pins.set(any()) }
        assertFalse(vm.state.value.unlocked)
    }

    @Test
    fun correctPinUnlockCompletesWithoutSelfCancel() = runTest {
        createVm(pinConfigured = true, googleLinked = false)

        // Test auto-check path (triggered by enter when PIN length is 4-8)
        vm.showPasscode(activity)
        vm.enter("1234")
        advanceUntilIdle()
        assertTrue(vm.state.value.unlocked)
        assertFalse(vm.state.value.busy)

        // Reset and test manual Enter path
        createVm(pinConfigured = true, googleLinked = false)
        vm.showPasscode(activity)
        vm.enter("123")  // Too short for auto-check
        vm.checkPin()
        vm.enter("1234")
        vm.checkPin()
        advanceUntilIdle()
        assertTrue(vm.state.value.unlocked)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun googleOnlyUnavailableShowsMessage() = runTest {
        createVm(pinConfigured = false, googleLinked = true, googleAvailable = false)
        assertTrue(vm.state.value.passcodeNeedsGoogle)
        assertFalse(vm.state.value.googleAvailable)

        // Try Passcode login
        vm.showPasscode(activity)
        assertEquals(UiText.Res(R.string.signin_error_google_unavailable), vm.state.value.message)

        // Try Google sign-in
        vm.signInWithGoogle(activity)
        assertEquals(UiText.Res(R.string.signin_error_google_unavailable), vm.state.value.message)
    }

    @Test
    fun launchWithMatchingSessionStartsUnlocked() = runTest {
        every { pins.configured() } returns true
        every { google.linked() } returns true
        every { google.matches("u1") } returns true
        authenticator = FakeAuthenticator(true, GoogleSignInResult.Success("u1", "User"))
        authenticator.currentUidValue = "u1"
        vm = newVm()
        assertTrue(vm.state.value.unlocked)
        assertEquals(0, authenticator.signOutCount)
    }

    @Test
    fun launchWithNoSessionStartsLocked() = runTest {
        every { pins.configured() } returns true
        every { google.linked() } returns true
        every { google.matches(any()) } returns false
        authenticator = FakeAuthenticator(true, GoogleSignInResult.Success("u1", "User"))
        authenticator.currentUidValue = null
        vm = newVm()
        assertFalse(vm.state.value.unlocked)
        assertEquals(0, authenticator.signOutCount)
    }

    @Test
    fun launchWithMismatchedSessionSignsOutAndStaysLocked() = runTest {
        every { pins.configured() } returns true
        every { google.linked() } returns true
        every { google.matches("u2") } returns false
        every { google.matches("u1") } returns true
        authenticator = FakeAuthenticator(true, GoogleSignInResult.Success("u1", "User"))
        authenticator.currentUidValue = "u2"
        vm = newVm()
        assertFalse(vm.state.value.unlocked)
        assertEquals(1, authenticator.signOutCount)

        // Not blocked: the other account can still sign in and reach Switch account.
        authenticator.next = GoogleSignInResult.Success("u2", null, "jo@gmail.com", true)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(SignInMode.SwitchAccount, vm.state.value.mode)
    }

    @Test
    fun launchWithSessionButNoLinkedAccountSignsOutAndStaysLocked() = runTest {
        every { pins.configured() } returns true
        every { google.linked() } returns false
        every { google.matches(any()) } returns false
        authenticator = FakeAuthenticator(true, GoogleSignInResult.Success("u1", "User"))
        authenticator.currentUidValue = "u1"
        vm = newVm()
        assertFalse(vm.state.value.unlocked)
        assertEquals(1, authenticator.signOutCount)
    }

    @Test
    fun launchWithGoogleUnavailableIgnoresSession() = runTest {
        every { pins.configured() } returns true
        every { google.linked() } returns true
        every { google.matches("u1") } returns true
        authenticator = FakeAuthenticator(false, GoogleSignInResult.Success("u1", "User"))
        authenticator.currentUidValue = "u1"
        vm = newVm()
        assertFalse(vm.state.value.unlocked)
        assertEquals(0, authenticator.signOutCount)
    }

    @Test
    fun signOutResetsToLockedChoiceAndCallsAuthenticatorSignOut() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertTrue(vm.state.value.unlocked)
        vm.signOut()
        assertFalse(vm.state.value.unlocked)
        assertEquals(SignInMode.Choice, vm.state.value.mode)
        assertEquals(1, authenticator.signOutCount)
        assertNull(authenticator.currentUidValue)
    }

    @Test
    fun passcodeUnlockDoesNotCreateASession() = runTest {
        createVm(pinConfigured = true, googleLinked = false)
        vm.showPasscode(activity)
        vm.enter("1234")
        advanceUntilIdle()
        assertTrue(vm.state.value.unlocked)
        // No Google sign-in happened, so currentUidValue remains null
        assertNull(authenticator.currentUidValue)

        // Create a new VM with no session - it should start locked
        every { pins.configured() } returns true
        every { google.linked() } returns false
        every { google.matches(any()) } returns false
        val authenticator2 = FakeAuthenticator(true, GoogleSignInResult.Success("u1", "User"))
        authenticator2.currentUidValue = null
        val vm2 = newVm(authenticator2)
        assertFalse(vm2.state.value.unlocked)
    }

    @Test
    fun firstLinkKeepsSession() = runTest {
        createVm(pinConfigured = false, googleLinked = false, tipShown = false)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(SignInMode.PasscodeTip, vm.state.value.mode)
        assertEquals(0, authenticator.signOutCount)
        verify(exactly = 1) { google.link("u1") }
    }

    @Test
    fun tipDismissKeepsSession() = runTest {
        createVm(pinConfigured = false, googleLinked = false, tipShown = false)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        vm.dismissPasscodeTip()
        assertTrue(vm.state.value.unlocked)
        assertEquals(0, authenticator.signOutCount)
    }

    @Test
    fun tipAcceptKeepsSession() = runTest {
        createVm(pinConfigured = false, googleLinked = false, tipShown = false)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        vm.acceptPasscodeTip()
        assertEquals(SignInMode.Passcode, vm.state.value.mode)
        assertEquals(0, authenticator.signOutCount)
    }

    @Test
    fun passcodeLoginWithSkipKeepsSession() = runTest {
        createVm(pinConfigured = false, googleLinked = true)
        vm.showPasscode(activity)
        advanceUntilIdle()
        assertEquals(SignInMode.Passcode, vm.state.value.mode)
        assertTrue(vm.state.value.canSkipSetup)
        vm.back()
        assertTrue(vm.state.value.unlocked)
        assertEquals(0, authenticator.signOutCount)
    }

    @Test
    fun linkConfirmKeepsSession() = runTest {
        createVm(pinConfigured = true, googleLinked = false)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(SignInMode.LinkConfirm, vm.state.value.mode)
        vm.enter("1234")
        advanceUntilIdle()
        assertTrue(vm.state.value.unlocked)
        verify(exactly = 1) { google.link("u1") }
        assertEquals(0, authenticator.signOutCount)
    }

    @Test
    fun signOutWhileGoogleSignInInFlightKeepsStateLocked() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        val deferred = CompletableDeferred<GoogleSignInResult>()
        authenticator.deferred = deferred
        vm.signInWithGoogle(activity)
        assertTrue(vm.state.value.googleBusy)
        vm.signOut()
        assertFalse(vm.state.value.unlocked)
        assertFalse(vm.state.value.googleBusy)
        deferred.complete(GoogleSignInResult.Success("u1", "User"))
        advanceUntilIdle()
        assertFalse(vm.state.value.unlocked)
        assertEquals(SignInMode.Choice, vm.state.value.mode)
    }

    // Email/password authentication tests

    @Test
    fun emailInvalidEmailShowsError() = runTest {
        createVm(pinConfigured = false, googleLinked = false)
        vm.setEmail("notanemail")
        vm.setPassword("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.signin_error_invalid_email), vm.state.value.message)
        assertEquals(0, authenticator.emailSignInCount)
    }

    @Test
    fun emailEmptyPasswordShowsError() = runTest {
        createVm(pinConfigured = false, googleLinked = false)
        vm.setEmail("test@example.com")
        vm.setPassword("")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.signin_error_password_required), vm.state.value.message)
        assertEquals(0, authenticator.emailSignInCount)
    }

    @Test
    fun emailSignUpShortPasswordShowsError() = runTest {
        createVm(pinConfigured = false, googleLinked = false)
        vm.toggleSignUp()
        vm.setEmail("test@example.com")
        vm.setPassword("12345")
        vm.setPasswordConfirm("12345")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals(weakPasswordMessage(), vm.state.value.message)
        assertEquals(0, authenticator.emailSignInCount)
    }

    @Test
    fun emailSignUpPasswordMismatchShowsError() = runTest {
        createVm(pinConfigured = false, googleLinked = false)
        vm.toggleSignUp()
        vm.setEmail("test@example.com")
        vm.setPassword("password123")
        vm.setPasswordConfirm("password456")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.signin_error_password_mismatch), vm.state.value.message)
        assertEquals(0, authenticator.emailSignInCount)
    }

    @Test
    fun emailUnavailableShowsError() = runTest {
        createVm(pinConfigured = false, googleLinked = false, googleAvailable = false)
        vm.setEmail("test@example.com")
        vm.setPassword("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.signin_error_email_unavailable), vm.state.value.message)
        assertEquals(0, authenticator.emailSignInCount)
    }

    @Test
    fun firstEmailSignInOnFreshDeviceLinksAndShowsPasscodeTip() = runTest {
        createVm(pinConfigured = false, googleLinked = false, tipShown = false)
        authenticator.nextEmailResult = GoogleSignInResult.Success("u2", null)
        vm.setEmail("test@example.com")
        vm.setPassword("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals(SignInMode.PasscodeTip, vm.state.value.mode)
        assertFalse(vm.state.value.unlocked)
        verify(exactly = 1) { google.link("u2", "password") }
        assertEquals("test@example.com", authenticator.lastEmail)
        assertEquals("password123", authenticator.lastPassword)
        assertEquals(false, authenticator.lastCreate)
    }

    @Test
    fun emailSignInMatchingLinkedUidUnlocks() = runTest {
        createVm(pinConfigured = true, googleLinked = true, emailLinked = true)
        every { google.matches("u2") } returns true
        authenticator.nextEmailResult = GoogleSignInResult.Success("u2", null)
        vm.setEmail("test@example.com")
        vm.setPassword("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertTrue(vm.state.value.unlocked)
        verify(exactly = 0) { google.link(any(), any()) }
    }

    @Test
    fun emailSignInOtherAccountGoesToSwitchAccount() = runTest {
        createVm(pinConfigured = true, googleLinked = true, emailLinked = true)
        every { google.matches("u2") } returns false
        every { google.matches("u1") } returns true
        authenticator.nextEmailResult = GoogleSignInResult.Success("u2", null, "test@example.com", true)
        vm.setEmail("test@example.com")
        vm.setPassword("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertFalse(vm.state.value.unlocked)
        assertEquals(SignInMode.SwitchAccount, vm.state.value.mode)
        assertEquals(0, authenticator.signOutCount)
        assertEquals("sa•••@gmail.com", vm.state.value.switch?.fromHint)
        assertTrue(vm.state.value.switch?.assessment is SafetyAssessment.BackupRequired)
    }

    @Test
    fun emailSignInPinSetButNotLinkedShowsLinkConfirm() = runTest {
        createVm(pinConfigured = true, googleLinked = false)
        authenticator.nextEmailResult = GoogleSignInResult.Success("u2", null)
        vm.setEmail("test@example.com")
        vm.setPassword("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals(SignInMode.LinkConfirm, vm.state.value.mode)
        assertFalse(vm.state.value.unlocked)
        verify(exactly = 0) { google.link(any(), any()) }
    }

    @Test
    fun emailSignInLinkConfirmCorrectPinLinksWithProviderEmail() = runTest {
        createVm(pinConfigured = true, googleLinked = false)
        authenticator.nextEmailResult = GoogleSignInResult.Success("u2", null)
        vm.setEmail("test@example.com")
        vm.setPassword("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals(SignInMode.LinkConfirm, vm.state.value.mode)
        vm.enter("1234")
        advanceUntilIdle()
        verify(exactly = 1) { google.link("u2", "password") }
        assertTrue(vm.state.value.unlocked)
    }

    @Test
    fun emailLinkedDeviceNoPinShowPasscodeDoesNotStartGoogle() = runTest {
        createVm(pinConfigured = false, googleLinked = true, emailLinked = true)
        vm.showPasscode(activity)
        advanceUntilIdle()
        assertEquals(0, authenticator.signInCount)
        assertEquals(UiText.Res(R.string.signin_error_email_first), vm.state.value.message)
        assertEquals(SignInMode.Choice, vm.state.value.mode)
    }

    @Test
    fun emailLinkedDeviceShowPasscodeThenSignInGoesToSetupWithCanSkip() = runTest {
        createVm(pinConfigured = false, googleLinked = true, emailLinked = true)
        vm.showPasscode(activity)
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.signin_error_email_first), vm.state.value.message)
        // Now sign in with email
        every { google.matches("u2") } returns true
        authenticator.nextEmailResult = GoogleSignInResult.Success("u2", null)
        vm.setEmail("test@example.com")
        vm.setPassword("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals(SignInMode.Passcode, vm.state.value.mode)
        assertFalse(vm.state.value.configured)
        assertTrue(vm.state.value.canSkipSetup)
    }

    @Test
    fun emailPasswordAndConfirmClearedAfterSubmit() = runTest {
        createVm(pinConfigured = false, googleLinked = false, tipShown = true)
        authenticator.nextEmailResult = GoogleSignInResult.Success("u2", null)
        vm.setEmail("test@example.com")
        vm.setPassword("password123")
        vm.setPasswordConfirm("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals("", vm.state.value.password)
        assertEquals("", vm.state.value.passwordConfirm)
    }

    @Test
    fun emailBusyResetAfterSubmit() = runTest {
        createVm(pinConfigured = false, googleLinked = false, tipShown = true)
        authenticator.nextEmailResult = GoogleSignInResult.Success("u2", null)
        vm.setEmail("test@example.com")
        vm.setPassword("password123")
        vm.submitEmail()
        assertTrue(vm.state.value.emailBusy)
        advanceUntilIdle()
        assertFalse(vm.state.value.emailBusy)
    }

    @Test
    fun toggleSignUpClearsPasswordsAndMessages() = runTest {
        createVm(pinConfigured = false, googleLinked = false)
        vm.setEmail("test@example.com")
        vm.setPassword("password123")
        vm.setPasswordConfirm("password123")
        vm.toggleSignUp()
        assertEquals("", vm.state.value.password)
        assertEquals("", vm.state.value.passwordConfirm)
        assertTrue(vm.state.value.signUp)
        assertNull(vm.state.value.message)
        assertNull(vm.state.value.notice)
    }

    @Test
    fun resetPasswordSuccessSetsNotice() = runTest {
        createVm(pinConfigured = false, googleLinked = false)
        authenticator.nextResetError = null
        vm.setEmail("test@example.com")
        vm.resetPassword()
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.signin_notice_reset_sent), vm.state.value.notice)
        assertNull(vm.state.value.message)
        assertEquals(1, authenticator.resetCount)
    }

    @Test
    fun resetPasswordFailureSetsMessage() = runTest {
        createVm(pinConfigured = false, googleLinked = false)
        authenticator.nextResetError = UiText.Res(R.string.signin_error_no_internet)
        vm.setEmail("test@example.com")
        vm.resetPassword()
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.signin_error_no_internet), vm.state.value.message)
        assertNull(vm.state.value.notice)
    }

    @Test
    fun resetPasswordInvalidEmailShowsError() = runTest {
        createVm(pinConfigured = false, googleLinked = false)
        vm.setEmail("notanemail")
        vm.resetPassword()
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.signin_error_reset_needs_email), vm.state.value.message)
        assertEquals(0, authenticator.resetCount)
    }

    @Test
    fun signOutDuringEmailSignInKeepsAppLocked() = runTest {
        createVm(pinConfigured = true, googleLinked = true, emailLinked = true)
        every { google.matches("u2") } returns true
        val deferred = CompletableDeferred<GoogleSignInResult>()
        authenticator.emailDeferred = deferred
        vm.setEmail("test@example.com")
        vm.setPassword("password123")
        vm.submitEmail()
        assertTrue(vm.state.value.emailBusy)
        vm.signOut()
        assertFalse(vm.state.value.unlocked)
        assertFalse(vm.state.value.emailBusy)
        deferred.complete(GoogleSignInResult.Success("u2", null))
        advanceUntilIdle()
        assertFalse(vm.state.value.unlocked)
        assertEquals(SignInMode.Choice, vm.state.value.mode)
    }

    @Test
    fun googleFlowStillLinksWithProviderGoogle() = runTest {
        createVm(pinConfigured = false, googleLinked = false, tipShown = false)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        verify(exactly = 1) { google.link("u1", "google") }
    }

    @Test
    fun emailSignInIgnoredWhileBusy() = runTest {
        createVm(pinConfigured = true, googleLinked = true, emailLinked = true)
        every { google.matches("u2") } returns true
        val deferred = CompletableDeferred<GoogleSignInResult>()
        authenticator.emailDeferred = deferred
        vm.setEmail("test@example.com")
        vm.setPassword("password123")
        vm.submitEmail()
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals(1, authenticator.emailSignInCount)
        deferred.complete(GoogleSignInResult.Success("u2", null))
        advanceUntilIdle()
    }

    @Test
    fun emailSignUpCallsAuthenticatorWithCreateTrue() = runTest {
        createVm(pinConfigured = false, googleLinked = false, tipShown = true)
        vm.toggleSignUp()
        authenticator.nextEmailResult = GoogleSignInResult.Success("u2", null)
        vm.setEmail("test@example.com")
        vm.setPassword("password123")
        vm.setPasswordConfirm("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals(true, authenticator.lastCreate)
    }

    @Test
    fun emailSignInCallsAuthenticatorWithCreateFalse() = runTest {
        createVm(pinConfigured = false, googleLinked = false, tipShown = true)
        authenticator.nextEmailResult = GoogleSignInResult.Success("u2", null)
        vm.setEmail("test@example.com")
        vm.setPassword("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals(false, authenticator.lastCreate)
    }

    @Test
    fun emailTrimsWhitespace() = runTest {
        createVm(pinConfigured = false, googleLinked = false, tipShown = true)
        authenticator.nextEmailResult = GoogleSignInResult.Success("u2", null)
        vm.setEmail("  test@example.com  ")
        vm.setPassword("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals("test@example.com", authenticator.lastEmail)
    }

    @Test
    fun boundDeviceOpensSignUp() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        vm.toggleSignUp()
        assertTrue(vm.state.value.signUp)
        assertNull(vm.state.value.message)
    }

    @Test
    fun signUpOnBoundDeviceGoesToSwitchAccount() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        vm.toggleSignUp()
        assertTrue(vm.state.value.signUp)
        authenticator.nextEmailResult = GoogleSignInResult.Success("u2", null, "new@example.com", false)
        vm.setEmail("new@example.com")
        vm.setPassword("password123")
        vm.setPasswordConfirm("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals(1, authenticator.emailSignInCount)
        assertEquals(true, authenticator.lastCreate)
        assertEquals(SignInMode.SwitchAccount, vm.state.value.mode)
        assertEquals("ne•••@example.com", vm.state.value.switch?.toHint)
    }

    @Test
    fun unlinkedDeviceOffersSignUp() = runTest {
        createVm(pinConfigured = false, googleLinked = false)
        vm.toggleSignUp()
        assertTrue(vm.state.value.signUp)
    }

    /**
     * Bound device, Google sign-in as u2 / jo@gmail.com, which lands on Switch account.
     * [verifyOwner] enters the device passcode, which the rescue backup needs on this path.
     */
    private fun TestScope.switchToOtherAccount(verifyOwner: Boolean = true) {
        createVm(pinConfigured = true, googleLinked = true)
        authenticator.next = GoogleSignInResult.Success("u2", null, "jo@gmail.com", true)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(SignInMode.SwitchAccount, vm.state.value.mode)
        if (verifyOwner) {
            vm.verifySwitchPin("1234")
            advanceUntilIdle()
            assertTrue(vm.state.value.switch!!.ownerVerified)
        }
    }

    @Test
    fun loginPathRescueRequiresDevicePin() = runTest {
        coEvery { backups.saveVerified(any(), any()) } returns RescueOutcome.Verified(BackupCounts(3, 0, 0, 0))
        switchToOtherAccount(verifyOwner = false)
        assertFalse(vm.state.value.switch!!.ownerVerified)
        assertFalse(vm.state.value.switch!!.canSaveRescue)
        vm.saveRescue("content://r")
        advanceUntilIdle()
        coVerify(exactly = 0) { backups.saveVerified(any(), any()) }

        vm.verifySwitchPin("0000")
        advanceUntilIdle()
        assertFalse(vm.state.value.switch!!.ownerVerified)
        assertEquals(UiText.Res(R.string.signin_error_incorrect_pin), vm.state.value.message)

        vm.verifySwitchPin("1234")
        advanceUntilIdle()
        assertTrue(vm.state.value.switch!!.ownerVerified)
        assertNull(vm.state.value.message)
        assertTrue(vm.state.value.switch!!.canSaveRescue)
        vm.saveRescue("content://r")
        advanceUntilIdle()
        assertEquals(RescueStatus.Verified, vm.state.value.switch?.rescue)
        assertFalse(vm.state.value.unlocked)
    }

    @Test
    fun loginPathWithoutPinAllowsRescueWithoutProof() = runTest {
        coEvery { backups.saveVerified(any(), any()) } returns RescueOutcome.Verified(BackupCounts(3, 0, 0, 0))
        createVm(pinConfigured = false, googleLinked = true)
        authenticator.next = GoogleSignInResult.Success("u2", null, "jo@gmail.com", true)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(SignInMode.SwitchAccount, vm.state.value.mode)
        assertTrue(vm.state.value.switch!!.ownerVerified)
        assertTrue(vm.state.value.switch!!.canSaveRescue)
        vm.saveRescue("content://r")
        advanceUntilIdle()
        vm.setSwitchConfirm("ERASE")
        assertTrue(vm.state.value.switch!!.canErase)
    }

    @Test
    fun settingsSwitchIsOwnerVerified() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        vm.unlock()
        vm.beginSwitch()
        advanceUntilIdle()
        assertTrue(vm.state.value.switch!!.ownerVerified)
    }

    @Test
    fun loginPathEraseNeedsOwnerUnlessNothingToLose() = runTest {
        coEvery { gate.assess() } returns SafetyAssessment.NothingToLose
        switchToOtherAccount(verifyOwner = false)
        vm.setSwitchConfirm("ERASE")
        assertTrue(vm.state.value.switch!!.canErase)
    }

    @Test
    fun launchWithPendingWipeFailureBlocksPinBiometricAndSignIn() = runTest {
        coEvery { eraser.erase() } returns Result.failure(IllegalStateException())
        createVm(pinConfigured = true, googleLinked = true, wipePending = true)
        assertEquals(SignInMode.WipePending, vm.state.value.mode)
        assertTrue(vm.state.value.busy)
        advanceUntilIdle()
        assertEquals(SignInMode.WipePending, vm.state.value.mode)
        assertFalse(vm.state.value.busy)
        assertEquals(UiText.Res(R.string.signin_switch_error_erase), vm.state.value.message)

        vm.enter("1234")
        advanceUntilIdle()
        assertFalse(vm.state.value.unlocked)
        vm.checkPin()
        advanceUntilIdle()
        assertFalse(vm.state.value.unlocked)
        vm.unlock()
        assertFalse(vm.state.value.unlocked)
        authenticator.next = GoogleSignInResult.Success("u1", "User")
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertFalse(vm.state.value.unlocked)
        assertEquals(0, authenticator.signInCount)
        vm.setEmail("sam@example.com")
        vm.setPassword("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals(0, authenticator.emailSignInCount)
        vm.showPasscode(activity)
        vm.back()
        assertEquals(SignInMode.WipePending, vm.state.value.mode)
        verify(exactly = 0) { pins.verify(any()) }
    }

    @Test
    fun retryPendingWipeSucceedsThenShowsChoice() = runTest {
        var wipePending = true
        coEvery { eraser.erase() } returnsMany listOf(Result.failure(IllegalStateException()), Result.success(Unit))
        createVm(pinConfigured = true, googleLinked = true, wipePending = true)
        every { eraser.pending() } answers { wipePending }
        advanceUntilIdle()
        assertEquals(SignInMode.WipePending, vm.state.value.mode)

        wipePending = false
        every { pins.configured() } returns false
        vm.retryPendingWipe()
        assertTrue(vm.state.value.busy)
        advanceUntilIdle()
        coVerify(exactly = 2) { eraser.erase() }
        assertEquals(SignInMode.Choice, vm.state.value.mode)
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.message)
        assertFalse(vm.state.value.unlocked)
    }

    @Test
    fun launchWithRememberedSessionClearsSwitchClearance() = runTest {
        createVm(pinConfigured = true, googleLinked = true, sessionUid = "u1")
        assertTrue(vm.state.value.unlocked)
        verify { google.clearSwitchClearance() }
    }

    @Test
    fun rebindRefreshesProviderState() = runTest {
        createVm(pinConfigured = true, googleLinked = true, emailLinked = true)
        var emailProvider = true
        every { google.linkedWithEmail() } answers { emailProvider }
        every { google.rebind(any(), any(), any()) } answers {
            emailProvider = secondArg<String>() == AccountBindingStore.PROVIDER_EMAIL
        }
        every { google.matchesEmail("sam@example.com") } returns true
        authenticator.next = GoogleSignInResult.Success("u9", "Sam", "sam@example.com", true)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(SignInMode.Rebound, vm.state.value.mode)
        assertFalse(vm.state.value.linkedWithEmail)
    }

    @Test
    fun recreatedVerifiedEmailRebindsAndKeepsData() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        every { google.matchesEmail("sam@example.com") } returns true
        authenticator.next = GoogleSignInResult.Success("u9", "Sam", "sam@example.com", true)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(SignInMode.Rebound, vm.state.value.mode)
        verify { google.rebind("u9", AccountBindingStore.PROVIDER_GOOGLE, "sam@example.com") }
        coVerify(exactly = 0) { eraser.erase() }
        vm.acknowledgeRebind()
        advanceUntilIdle() // unlock waits for the ledger re-key to finish
        assertTrue(vm.state.value.unlocked)
    }

    @Test
    fun rebindWritesRebindNoticeKindBeforeRebound() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        every { google.matchesEmail("sam@example.com") } returns true
        val order = mutableListOf<String>()
        every { notices.setLinkNoticeKind(any()) } answers { order += "kind:${firstArg<com.sparkwave.walletatease.core.data.account.LinkNoticeKind>().key}" }
        every { google.rebind(any(), any(), any()) } answers { order += "rebind" }
        authenticator.next = GoogleSignInResult.Success("u9", "Sam", "sam@example.com", true)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertEquals(SignInMode.Rebound, vm.state.value.mode)
        assertEquals(listOf("kind:rebind", "rebind"), order)
    }

    @Test
    fun linkConfirmWritesBindNoticeKind() = runTest {
        createVm(pinConfigured = true, googleLinked = false)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        vm.enter("1234")
        advanceUntilIdle()
        verify(exactly = 1) { notices.setLinkNoticeKind(com.sparkwave.walletatease.core.data.account.LinkNoticeKind.Bind) }
        verify(exactly = 0) { notices.setLinkNoticeKind(com.sparkwave.walletatease.core.data.account.LinkNoticeKind.Rebind) }
        assertTrue(vm.state.value.unlocked)
    }

    @Test
    fun switchEraseWritesBindNoticeKind() = runTest {
        coEvery { backups.saveVerified(any(), any()) } returns RescueOutcome.Verified(BackupCounts(3, 0, 0, 0))
        switchToOtherAccount()
        vm.saveRescue("content://r")
        advanceUntilIdle()
        every { pins.configured() } returns false
        vm.setSwitchConfirm("ERASE")
        vm.confirmErase()
        advanceUntilIdle()
        verify(exactly = 1) { notices.setLinkNoticeKind(com.sparkwave.walletatease.core.data.account.LinkNoticeKind.Bind) }
    }

    @Test
    fun recreatedUnverifiedEmailDoesNotRebind() = runTest {
        createVm(pinConfigured = true, googleLinked = true, emailLinked = true)
        every { google.matchesEmail("sam@example.com") } returns true
        authenticator.nextEmailResult = GoogleSignInResult.Success("u9", null, "sam@example.com", false)
        vm.setEmail("sam@example.com")
        vm.setPassword("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals(SignInMode.VerifyEmail, vm.state.value.mode)
        verify(exactly = 0) { google.rebind(any(), any(), any()) }
        authenticator.reloadResult = GoogleSignInResult.Success("u9", null, "sam@example.com", false)
        vm.checkVerification()
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.signin_rebind_not_verified), vm.state.value.message)
        verify(exactly = 0) { google.rebind(any(), any(), any()) }
        authenticator.reloadResult = GoogleSignInResult.Success("u9", null, "sam@example.com", true)
        vm.checkVerification()
        advanceUntilIdle()
        assertEquals(SignInMode.Rebound, vm.state.value.mode)
        verify { google.rebind("u9", AccountBindingStore.PROVIDER_EMAIL, "sam@example.com") }
    }

    @Test
    fun eraseDisabledUntilRescueVerified() = runTest {
        switchToOtherAccount()
        vm.setSwitchConfirm("ERASE")
        vm.confirmErase()
        advanceUntilIdle()
        coVerify(exactly = 0) { eraser.erase() }
    }

    @Test
    fun rescuePickerCancelledKeepsEraseDisabled() = runTest {
        switchToOtherAccount()
        vm.startRescue()
        assertEquals(RescueStatus.Saving, vm.state.value.switch?.rescue)
        vm.rescueCancelled()
        vm.setSwitchConfirm("ERASE")
        assertEquals(RescueStatus.NotStarted, vm.state.value.switch?.rescue)
        assertNull(vm.state.value.message)
        assertFalse(vm.state.value.switch!!.canErase)
        coVerify(exactly = 0) { backups.saveVerified(any(), any()) }
    }

    @Test
    fun rescueFailureShowsReasonAndKeepsEraseDisabled() = runTest {
        coEvery { backups.saveVerified("content://r", BackupKind.Rescue) } returns
            RescueOutcome.Failed(UiText.Res(R.string.backup_rescue_error_mismatch))
        switchToOtherAccount()
        vm.saveRescue("content://r")
        advanceUntilIdle()
        assertEquals(RescueStatus.Failed, vm.state.value.switch?.rescue)
        assertEquals(UiText.Res(R.string.backup_rescue_error_mismatch), vm.state.value.switch?.rescueError)
        vm.setSwitchConfirm("ERASE")
        assertFalse(vm.state.value.switch!!.canErase)
    }

    @Test
    fun verifiedRescueThenEraseBindsNewAccountAndPromptsPasscode() = runTest {
        coEvery { backups.saveVerified(any(), any()) } returns RescueOutcome.Verified(BackupCounts(3, 0, 0, 0))
        switchToOtherAccount()
        vm.saveRescue("content://r")
        advanceUntilIdle()
        every { pins.configured() } returns false
        vm.setSwitchConfirm("ERASE")
        vm.confirmErase()
        advanceUntilIdle()
        coVerify(exactly = 1) { eraser.erase() }
        verify { google.link("u2", AccountBindingStore.PROVIDER_GOOGLE, "jo@gmail.com") }
        assertEquals(SignInMode.PasscodeTip, vm.state.value.mode)
    }

    @Test
    fun cancelSwitchLeavesDataAndBinding() = runTest {
        switchToOtherAccount()
        vm.cancelSwitch()
        advanceUntilIdle()
        assertEquals(1, authenticator.signOutCount)
        assertEquals(SignInMode.Choice, vm.state.value.mode)
        coVerify(exactly = 0) { eraser.erase() }
        verify(exactly = 0) {
            google.unbind()
            google.link(any(), any(), any())
            google.rebind(any(), any(), any())
        }
    }

    @Test
    fun eraseFailureKeepsScreenAndHidesCancel() = runTest {
        coEvery { eraser.erase() } returns Result.failure(IllegalStateException())
        coEvery { backups.saveVerified(any(), any()) } returns RescueOutcome.Verified(BackupCounts(3, 0, 0, 0))
        switchToOtherAccount()
        vm.saveRescue("content://r")
        advanceUntilIdle()
        vm.setSwitchConfirm("ERASE")
        vm.confirmErase()
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.signin_switch_error_erase), vm.state.value.message)
        assertFalse(vm.state.value.switch!!.canCancel)
        verify(exactly = 0) { google.link(any(), any(), any()) }
    }

    @Test
    fun settingsSwitchSavesThenSignsOutWithClearance() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        vm.unlock()
        coEvery { backups.saveVerified(any(), any()) } returns RescueOutcome.Verified(BackupCounts(1, 0, 0, 0))
        vm.beginSwitch()
        advanceUntilIdle()
        assertEquals(SwitchOrigin.Settings, vm.state.value.switch?.origin)
        assertEquals(0, authenticator.signOutCount)
        vm.saveRescue("content://r")
        advanceUntilIdle()
        vm.continueSwitch()
        verify { google.setSwitchClearance() }
        assertEquals(1, authenticator.signOutCount)
        assertEquals(UiText.Res(R.string.signin_switch_notice_sign_in_other), vm.state.value.notice)
    }

    @Test
    fun clearanceSkipsRescueOnLoginPath() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        every { google.switchCleared() } returns true
        authenticator.next = GoogleSignInResult.Success("u2", null, "jo@gmail.com", true)
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        vm.setSwitchConfirm("ERASE")
        assertTrue(vm.state.value.switch!!.canErase)
    }

    @Test
    fun unlockClearsSwitchClearance() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        vm.enter("1234")
        advanceUntilIdle()
        verify { google.clearSwitchClearance() }
    }

    @Test
    fun passcodeUnlocksOffline() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        authenticator.currentUidValue = null
        vm.showPasscode(activity)
        vm.enter("1234")
        advanceUntilIdle()
        assertTrue(vm.state.value.unlocked)
        assertEquals(0, authenticator.signInCount)
    }

    @Test
    fun launchWithPendingWipeFinishesEraseAndStaysLocked() = runTest {
        createVm(pinConfigured = true, googleLinked = true, wipePending = true, sessionUid = "u1")
        advanceUntilIdle()
        coVerify(exactly = 1) { eraser.erase() }
        assertFalse(vm.state.value.unlocked)
        assertFalse(vm.state.value.busy)
    }
}

internal class FakeAuthenticator(
    override var available: Boolean,
    internal var next: GoogleSignInResult
) : GoogleAuthenticator {
    internal var signInCount = 0
    internal var signOutCount = 0
    internal var deferred: CompletableDeferred<GoogleSignInResult>? = null
    internal var currentUidValue: String? = null
    internal var emailSignInCount = 0
    internal var resetCount = 0
    internal var emailDeferred: CompletableDeferred<GoogleSignInResult>? = null
    internal var nextEmailResult: GoogleSignInResult = GoogleSignInResult.Success("u2", null)
    internal var nextResetError: UiText? = null
    internal var lastEmail: String? = null
    internal var lastPassword: String? = null
    internal var lastCreate: Boolean? = null
    internal var verificationError: UiText? = null
    internal var reloadResult: GoogleSignInResult = GoogleSignInResult.Success("u1", "User")
    internal var verificationSentCount = 0
    internal var reloadCount = 0

    override suspend fun signIn(activity: Activity): GoogleSignInResult {
        signInCount++
        val result = deferred?.await() ?: next
        // Model Firebase behavior: successful sign-in creates a session
        if (result is GoogleSignInResult.Success) {
            currentUidValue = result.uid
        }
        return result
    }

    override val emailAvailable: Boolean
        get() = available

    override suspend fun signInWithEmail(email: String, password: String, create: Boolean): GoogleSignInResult {
        emailSignInCount++
        lastEmail = email
        lastPassword = password
        lastCreate = create
        val result = emailDeferred?.await() ?: nextEmailResult
        // Model Firebase behavior: successful sign-in creates a session
        if (result is GoogleSignInResult.Success) {
            currentUidValue = result.uid
        }
        return result
    }

    override suspend fun sendPasswordReset(email: String): UiText? {
        resetCount++
        lastEmail = email
        return nextResetError
    }

    override suspend fun sendEmailVerification(): UiText? {
        verificationSentCount++
        return verificationError
    }

    override suspend fun reloadUser(): GoogleSignInResult {
        reloadCount++
        return reloadResult
    }

    override fun signOut() {
        signOutCount++
        currentUidValue = null
    }

    override fun currentUid(): String? = currentUidValue
}
