package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.domain.collab.CollaborationService
import com.sparkwave.walletatease.core.domain.collab.Invite
import com.sparkwave.walletatease.core.domain.collab.InviteStatus
import com.sparkwave.walletatease.core.model.MemberRole
import com.sparkwave.walletatease.feature.authentication.GoogleSignInResult
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator
import com.sparkwave.walletatease.feature.settings.connectedaccounts.CollaborationViewModel
import com.sparkwave.walletatease.feature.settings.connectedaccounts.CreatedTrip
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CollaborationViewModelTripTest {
    private val service = mockk<CollaborationService>(relaxed = true)
    private val auth = mockk<GoogleAuthenticator>(relaxed = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { service.pendingInvites() } returns flow { emit(emptyList()) }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun createTripCountsFailedInvitesAndStillCreatesTheTrip() = runBlocking {
        coEvery { service.createLedger(LedgerType.TRIP, any(), any(), any(), any(), any(), any()) } returns Result.success("trip-1")
        coEvery { service.invite("trip-1", "a@example.com", any(), any()) } returns Result.success(Unit)
        coEvery { service.invite("trip-1", "b@example.com", any(), any()) } returns Result.failure(Exception("denied"))
        coEvery { service.invite("trip-1", "c@example.com", any(), any()) } returns Result.failure(Exception("offline"))
        val vm = CollaborationViewModel(service, auth)

        val result = create(vm, listOf("a@example.com" to "A", "b@example.com" to "B", "c@example.com" to "C"))

        assertEquals(CreatedTrip("trip-1", failedInvites = 2), result.getOrThrow())
        coVerify(exactly = 3) { service.invite("trip-1", any(), any(), any()) }
    }

    @Test
    fun createTripReportsNoFailuresWhenEveryInviteSucceeds() = runBlocking {
        coEvery { service.createLedger(LedgerType.TRIP, any(), any(), any(), any(), any(), any()) } returns Result.success("trip-2")
        coEvery { service.invite(any(), any(), any(), any()) } returns Result.success(Unit)
        val vm = CollaborationViewModel(service, auth)

        val result = create(vm, listOf("a@example.com" to "A"))

        assertEquals(CreatedTrip("trip-2", failedInvites = 0), result.getOrThrow())
    }

    @Test
    fun createTripFailureSendsNoInvites() = runBlocking {
        coEvery { service.createLedger(LedgerType.TRIP, any(), any(), any(), any(), any(), any()) } returns Result.failure(Exception("offline"))
        val vm = CollaborationViewModel(service, auth)

        val result = create(vm, listOf("a@example.com" to "A"))

        assertTrue(result.isFailure)
        coVerify(exactly = 0) { service.invite(any(), any(), any(), any()) }
    }

    @Test
    fun failedInvitesListenerIsRetriedAndKeepsUpdating() = runBlocking {
        verifiedUser()
        val invite = Invite("l_me@example.com", "l", "Goa", "🏖", "Ann", "me@example.com",
            MemberRole.EDITOR, InviteStatus.PENDING, "m1")
        var subscriptions = 0
        every { service.pendingInvites() } returns flow {
            subscriptions++
            if (subscriptions == 1) throw IllegalStateException("UNAVAILABLE")
            emit(listOf(invite))
        }
        val vm = CollaborationViewModel(service, auth).apply { inviteRetryBaseMs = 1 }

        val invites = withTimeout(5_000) { vm.pendingInvites.first { it.isNotEmpty() } }

        assertEquals(listOf(invite), invites)
        assertEquals(2, subscriptions)
    }

    @Test
    fun unverifiedEmailNeedsVerificationAndReadsNoInvites() = runBlocking {
        every { auth.currentUid() } returns "uid"
        every { auth.currentEmail } returns "me@example.com"
        every { auth.isEmailVerified } returns false
        val vm = CollaborationViewModel(service, auth)

        assertTrue(vm.needsEmailVerification.value)
        assertEquals(emptyList<Invite>(), vm.pendingInvites.first())
        verify(exactly = 0) { service.pendingInvites() }
    }

    @Test
    fun noVerificationPromptWhenVerifiedOrSignedOut() {
        verifiedUser()
        assertFalse(CollaborationViewModel(service, auth).needsEmailVerification.value)

        every { auth.currentUid() } returns null
        every { auth.isEmailVerified } returns false
        assertFalse(CollaborationViewModel(service, auth).needsEmailVerification.value)
    }

    @Test
    fun refreshAfterVerifyingReloadsTheUserAndStartsInvites() = runBlocking {
        every { auth.currentUid() } returns "uid"
        every { auth.currentEmail } returns "me@example.com"
        var verified = false
        every { auth.isEmailVerified } answers { verified }
        coEvery { auth.reloadUser() } answers {
            verified = true
            GoogleSignInResult.Success("uid", null, "me@example.com", true)
        }
        val invite = Invite("l_me@example.com", "l", "Home", "🏠", "Ann", "me@example.com",
            MemberRole.EDITOR, InviteStatus.PENDING, "m1")
        every { service.pendingInvites() } returns flow { emit(listOf(invite)) }
        val vm = CollaborationViewModel(service, auth)
        assertTrue(vm.needsEmailVerification.value)

        val done = CompletableDeferred<Boolean>()
        vm.refreshVerification { done.complete(it) }

        assertTrue(withTimeout(5_000) { done.await() })
        coVerify(exactly = 1) { auth.reloadUser() }
        assertFalse(vm.needsEmailVerification.value)
        assertEquals(listOf(invite), withTimeout(5_000) { vm.pendingInvites.first { it.isNotEmpty() } })
    }

    @Test
    fun refreshWhileStillUnverifiedKeepsThePrompt() = runBlocking {
        every { auth.currentUid() } returns "uid"
        every { auth.currentEmail } returns "me@example.com"
        every { auth.isEmailVerified } returns false
        coEvery { auth.reloadUser() } returns GoogleSignInResult.Success("uid", null, "me@example.com", false)
        val vm = CollaborationViewModel(service, auth)

        val done = CompletableDeferred<Boolean>()
        vm.refreshVerification { done.complete(it) }

        assertFalse(withTimeout(5_000) { done.await() })
        assertTrue(vm.needsEmailVerification.value)
    }

    private fun verifiedUser() {
        every { auth.currentUid() } returns "uid"
        every { auth.currentEmail } returns "me@example.com"
        every { auth.isEmailVerified } returns true
    }

    private suspend fun create(vm: CollaborationViewModel, participants: List<Pair<String, String>>): Result<CreatedTrip> {
        val done = CompletableDeferred<Result<CreatedTrip>>()
        vm.createTrip("Goa", "🏖", "2026-12-01", "2026-12-05", "USD", participants) { done.complete(it) }
        return withTimeout(5_000) { done.await() }
    }
}
