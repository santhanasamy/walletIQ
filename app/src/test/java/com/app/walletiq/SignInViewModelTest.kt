package com.app.walletiq

import android.app.Activity
import app.cash.turbine.test
import com.app.walletiq.core.data.GoogleAccountStore
import com.app.walletiq.core.data.PinStore
import com.app.walletiq.core.ui.UiText
import com.app.walletiq.feature.authentication.*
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
    private lateinit var google: GoogleAccountStore
    private lateinit var authenticator: FakeAuthenticator
    private lateinit var activity: Activity
    private lateinit var vm: SignInViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        pins = mockk(relaxed = false)
        google = mockk(relaxed = true)
        activity = mockk(relaxed = true)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createVm(
        pinConfigured: Boolean = false,
        googleLinked: Boolean = false,
        googleAvailable: Boolean = true,
        tipShown: Boolean = false,
        emailLinked: Boolean = false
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
        authenticator = FakeAuthenticator(googleAvailable, GoogleSignInResult.Success("u1", "User"))
        vm = SignInViewModel(pins, google, authenticator, dispatcher)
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
    fun otherAccountRejected() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        authenticator.next = GoogleSignInResult.Success("u2", "Other")
        vm.signInWithGoogle(activity)
        advanceUntilIdle()
        assertFalse(vm.state.value.unlocked)
        assertEquals(1, authenticator.signOutCount)
        assertEquals(UiText.Res(R.string.signin_error_account_not_linked), vm.state.value.message)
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

        vm = SignInViewModel(pins, google, authenticator, dispatcher)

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
        vm = SignInViewModel(pins, google, authenticator, dispatcher)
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
        vm = SignInViewModel(pins, google, authenticator, dispatcher)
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
        vm = SignInViewModel(pins, google, authenticator, dispatcher)
        assertFalse(vm.state.value.unlocked)
        assertEquals(1, authenticator.signOutCount)
    }

    @Test
    fun launchWithSessionButNoLinkedAccountSignsOutAndStaysLocked() = runTest {
        every { pins.configured() } returns true
        every { google.linked() } returns false
        every { google.matches(any()) } returns false
        authenticator = FakeAuthenticator(true, GoogleSignInResult.Success("u1", "User"))
        authenticator.currentUidValue = "u1"
        vm = SignInViewModel(pins, google, authenticator, dispatcher)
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
        vm = SignInViewModel(pins, google, authenticator, dispatcher)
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
        val vm2 = SignInViewModel(pins, google, authenticator2, dispatcher)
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
    fun emailSignInMismatchedUidSignsOutAndShowsError() = runTest {
        createVm(pinConfigured = true, googleLinked = true, emailLinked = true)
        every { google.matches("u2") } returns false
        every { google.matches("u1") } returns true
        authenticator.nextEmailResult = GoogleSignInResult.Success("u2", null)
        vm.setEmail("test@example.com")
        vm.setPassword("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertFalse(vm.state.value.unlocked)
        assertEquals(1, authenticator.signOutCount)
        assertEquals(UiText.Res(R.string.signin_error_email_not_linked), vm.state.value.message)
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
    fun linkedDeviceCannotSwitchToSignUp() = runTest {
        createVm(pinConfigured = true, googleLinked = true)
        assertTrue(vm.state.value.deviceLinked)
        vm.toggleSignUp()
        assertFalse(vm.state.value.signUp)
        assertEquals(UiText.Res(R.string.signin_error_signup_linked), vm.state.value.message)
        assertEquals(0, authenticator.emailSignInCount)
    }

    @Test
    fun linkedDeviceRejectsSignUpWithoutCallingFirebase() = runTest {
        createVm(pinConfigured = false, googleLinked = false)
        vm.toggleSignUp()
        assertTrue(vm.state.value.signUp)
        // Another account gets linked while the form is open (e.g. state restored after linking).
        every { google.linked() } returns true
        vm.setEmail("new@example.com")
        vm.setPassword("password123")
        vm.setPasswordConfirm("password123")
        vm.submitEmail()
        advanceUntilIdle()
        assertEquals(UiText.Res(R.string.signin_error_signup_linked), vm.state.value.message)
        assertEquals(0, authenticator.emailSignInCount)
    }

    @Test
    fun unlinkedDeviceOffersSignUp() = runTest {
        createVm(pinConfigured = false, googleLinked = false)
        assertFalse(vm.state.value.deviceLinked)
        vm.toggleSignUp()
        assertTrue(vm.state.value.signUp)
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

    override fun signOut() {
        signOutCount++
        currentUidValue = null
    }

    override fun currentUid(): String? = currentUidValue
}
