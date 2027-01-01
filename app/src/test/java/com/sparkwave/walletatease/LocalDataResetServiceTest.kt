package com.sparkwave.walletatease

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.sparkwave.walletatease.core.data.ActiveLedgerStore
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.datareset.DataResetService
import com.sparkwave.walletatease.core.datareset.FailReason
import com.sparkwave.walletatease.core.datareset.HardAction
import com.sparkwave.walletatease.core.datareset.HardTarget
import com.sparkwave.walletatease.core.datareset.LedgerResetOutcome
import com.sparkwave.walletatease.core.datareset.LocalDataResetService
import com.sparkwave.walletatease.core.datareset.PersonScope
import com.sparkwave.walletatease.core.datareset.ResetProgress
import com.sparkwave.walletatease.core.datareset.SoftTarget
import com.sparkwave.walletatease.core.domain.collab.CollaborationService
import com.sparkwave.walletatease.core.domain.repository.LedgerRepository
import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.core.sync.SyncController
import com.google.firebase.firestore.FirebaseFirestoreException
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CancellationException

@OptIn(ExperimentalCoroutinesApi::class)
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [33])
class LocalDataResetServiceTest {

    /** Relaxed repository whose ledger list is empty unless the block stubs it again. */
    private fun repoMock(block: LedgerRepository.() -> Unit = {}): LedgerRepository =
        mockk(relaxed = true) {
            every { ledgers } returns flowOf(Result.success(emptyList()))
            block()
        }

    private fun createService(
        isNetworkAvailable: Boolean = true,
        repository: LedgerRepository = repoMock(),
        collaboration: CollaborationService = mockk(relaxed = true),
        activeLedgerStore: ActiveLedgerStore = mockk(relaxed = true) {
            every { activeLedgerId } returns MutableStateFlow("local-personal")
        },
        syncController: SyncController = mockk(relaxed = true)
    ): LocalDataResetService {
        // Real Robolectric context; connectivity is driven through Robolectric shadows.
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<Context>()
        val database = mockk<ExpenseDatabase>(relaxed = true)

        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = org.robolectric.Shadows.shadowOf(connectivityManager)
        if (isNetworkAvailable) {
            val network = connectivityManager.activeNetwork!!
            val capabilities = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
            org.robolectric.Shadows.shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            org.robolectric.Shadows.shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            shadowCm.setNetworkCapabilities(network, capabilities)
        } else {
            shadowCm.setActiveNetworkInfo(null)
            shadowCm.setDefaultNetworkActive(false)
        }

        return LocalDataResetService(
            context = context,
            database = database,
            repository = repository,
            collaboration = collaboration,
            activeLedgerStore = activeLedgerStore,
            syncController = syncController
        )
    }

    @Test
    fun offlinePreCheck_delete_returnsOffline() = runTest {
        val collaboration = mockk<CollaborationService>(relaxed = true)
        val service = createService(isNetworkAvailable = false, collaboration = collaboration)

        val ledger = LedgerInfo(
            id = "shared-1",
            type = LedgerType.SHARED,
            name = "Shared",
            emoji = "🤝",
            color = "blue",
            ownerUid = "test-uid",
            currency = "USD",
            members = emptyList(),
            archived = false
        )
        val target = HardTarget(
            ledger = ledger,
            action = HardAction.DELETE,
            selected = true,
            membersAffected = 2,
            hasUnsyncedChanges = false
        )

        val results = service.hardReset(listOf(target)) {}

        assertEquals(1, results.size)
        val outcome = results[0]
        assertTrue(outcome is LedgerResetOutcome.Failed)
        assertEquals(FailReason.OFFLINE, (outcome as LedgerResetOutcome.Failed).reason)

        // Verify remote delete was never called
        coVerify(exactly = 0) { collaboration.deleteLedger(any()) }
    }

    @Test
    fun offlinePreCheck_leave_returnsOffline() = runTest {
        val collaboration = mockk<CollaborationService>(relaxed = true)
        val service = createService(isNetworkAvailable = false, collaboration = collaboration)

        val ledger = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Trip",
            emoji = "✈️",
            color = "green",
            ownerUid = "other-uid",
            currency = "USD",
            members = emptyList(),
            archived = false
        )
        val target = HardTarget(
            ledger = ledger,
            action = HardAction.LEAVE,
            selected = true,
            membersAffected = 0,
            hasUnsyncedChanges = false
        )

        val results = service.hardReset(listOf(target)) {}

        assertEquals(1, results.size)
        val outcome = results[0]
        assertTrue(outcome is LedgerResetOutcome.Failed)
        assertEquals(FailReason.OFFLINE, (outcome as LedgerResetOutcome.Failed).reason)

        // Verify remote leave was never called
        coVerify(exactly = 0) { collaboration.leave(any()) }
    }

    @Test
    fun remoteCallTimeout_delete_returnsNotConfirmed() = runTest {
        val collaboration = mockk<CollaborationService>(relaxed = true) {
            coEvery { deleteLedger(any()) } coAnswers {
                delay(25_000) // Longer than 20s timeout
                Result.success(Unit)
            }
        }
        val service = createService(isNetworkAvailable = true, collaboration = collaboration)

        val ledger = LedgerInfo(
            id = "shared-1",
            type = LedgerType.SHARED,
            name = "Shared",
            emoji = "🤝",
            color = "blue",
            ownerUid = "test-uid",
            currency = "USD",
            members = emptyList(),
            archived = false
        )
        val target = HardTarget(
            ledger = ledger,
            action = HardAction.DELETE,
            selected = true,
            membersAffected = 2,
            hasUnsyncedChanges = false
        )

        val results = service.hardReset(listOf(target)) {}

        assertEquals(1, results.size)
        val outcome = results[0]
        assertTrue(outcome is LedgerResetOutcome.Failed)
        assertEquals(FailReason.NOT_CONFIRMED, (outcome as LedgerResetOutcome.Failed).reason)
    }

    @Test
    fun leaveFallback_notFound_removesLocalCopy() = runTest {
        val exception = mockk<FirebaseFirestoreException>(relaxed = true) {
            every { code } returns FirebaseFirestoreException.Code.NOT_FOUND
        }
        val collaboration = mockk<CollaborationService>(relaxed = true) {
            coEvery { leave(any()) } returns Result.failure(exception)
        }
        val service = createService(isNetworkAvailable = true, collaboration = collaboration)

        val ledger = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Trip",
            emoji = "✈️",
            color = "green",
            ownerUid = "other-uid",
            currency = "USD",
            members = emptyList(),
            archived = false
        )
        val target = HardTarget(
            ledger = ledger,
            action = HardAction.LEAVE,
            selected = true,
            membersAffected = 0,
            hasUnsyncedChanges = false
        )

        val results = service.hardReset(listOf(target)) {}

        assertEquals(1, results.size)
        val outcome = results[0]
        // Should be Done because fallback removes local copy
        assertTrue(outcome is LedgerResetOutcome.Done)
        assertEquals(HardAction.LEAVE, (outcome as LedgerResetOutcome.Done).action)
    }

    @Test
    fun leaveFallback_permissionDenied_removesLocalCopy() = runTest {
        val exception = mockk<FirebaseFirestoreException>(relaxed = true) {
            every { code } returns FirebaseFirestoreException.Code.PERMISSION_DENIED
        }
        val collaboration = mockk<CollaborationService>(relaxed = true) {
            coEvery { leave(any()) } returns Result.failure(exception)
        }
        val service = createService(isNetworkAvailable = true, collaboration = collaboration)

        val ledger = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Trip",
            emoji = "✈️",
            color = "green",
            ownerUid = "other-uid",
            currency = "USD",
            members = emptyList(),
            archived = false
        )
        val target = HardTarget(
            ledger = ledger,
            action = HardAction.LEAVE,
            selected = true,
            membersAffected = 0,
            hasUnsyncedChanges = false
        )

        val results = service.hardReset(listOf(target)) {}

        assertEquals(1, results.size)
        val outcome = results[0]
        // Should be Done because fallback removes local copy
        assertTrue(outcome is LedgerResetOutcome.Done)
        assertEquals(HardAction.LEAVE, (outcome as LedgerResetOutcome.Done).action)
    }

    @Test
    fun failureInOneLedgerDoesNotStopOthers() = runTest {
        val collaboration = mockk<CollaborationService>(relaxed = true) {
            coEvery { deleteLedger("shared-1") } returns Result.failure(RuntimeException("Network error"))
            coEvery { deleteLedger("shared-2") } returns Result.success(Unit)
        }
        val service = createService(isNetworkAvailable = true, collaboration = collaboration)

        val ledger1 = LedgerInfo(
            id = "shared-1",
            type = LedgerType.SHARED,
            name = "Shared 1",
            emoji = "🤝",
            color = "blue",
            ownerUid = "test-uid",
            currency = "USD",
            members = emptyList(),
            archived = false
        )
        val ledger2 = LedgerInfo(
            id = "shared-2",
            type = LedgerType.SHARED,
            name = "Shared 2",
            emoji = "👥",
            color = "green",
            ownerUid = "test-uid",
            currency = "USD",
            members = emptyList(),
            archived = false
        )
        val targets = listOf(
            HardTarget(ledger1, HardAction.DELETE, true, 1, false),
            HardTarget(ledger2, HardAction.DELETE, true, 2, false)
        )

        val results = service.hardReset(targets) {}

        assertEquals(2, results.size)
        // First should fail
        assertTrue(results[0] is LedgerResetOutcome.Failed)
        assertEquals("Shared 1", results[0].ledgerName)
        // Second should succeed
        assertTrue(results[1] is LedgerResetOutcome.Done)
        assertEquals("Shared 2", results[1].ledgerName)
    }

    @Test
    fun activeLedgerDeleted_selectsPersonal() = runTest {
        val personalLedger = LedgerInfo(
            id = "personal",
            type = LedgerType.PERSONAL,
            name = "Personal",
            emoji = "💰",
            color = "blue",
            ownerUid = "test-uid",
            currency = "USD",
            members = emptyList(),
            archived = false
        )
        val sharedLedger = LedgerInfo(
            id = "shared-1",
            type = LedgerType.SHARED,
            name = "Shared",
            emoji = "🤝",
            color = "green",
            ownerUid = "test-uid",
            currency = "USD",
            members = emptyList(),
            archived = false
        )

        val activeLedgerStore = mockk<ActiveLedgerStore>(relaxed = true) {
            every { activeLedgerId } returns MutableStateFlow("shared-1")
        }
        val repository = repoMock {
            every { ledgers } returns flowOf(Result.success(listOf(personalLedger)))
            coEvery { selectLedger(any()) } returns Result.success(Unit)
        }
        val collaboration = mockk<CollaborationService>(relaxed = true) {
            coEvery { deleteLedger("shared-1") } returns Result.success(Unit)
        }

        val service = createService(
            isNetworkAvailable = true,
            repository = repository,
            collaboration = collaboration,
            activeLedgerStore = activeLedgerStore
        )

        val target = HardTarget(sharedLedger, HardAction.DELETE, true, 2, false)
        service.hardReset(listOf(target)) {}

        // Verify Personal was selected
        coVerify { repository.selectLedger("personal") }
    }

    @Test
    fun expeditedSync_onlyWhenSyncEnabled() = runTest {
        val syncController = mockk<SyncController>(relaxed = true) {
            every { isEnabled } returns true
        }
        val repository = repoMock {
            coEvery { tombstoneTransactions(any(), any(), any(), any()) } returns Result.success(
                com.sparkwave.walletatease.core.datareset.ResetCount("Personal", emptyList(), 5, 0)
            )
        }
        val service = createService(syncController = syncController, repository = repository)

        val ledger = LedgerInfo(
            id = "personal",
            type = LedgerType.PERSONAL,
            name = "Personal",
            emoji = "💰",
            color = "blue",
            ownerUid = "test-uid",
            currency = "USD",
            members = emptyList(),
            archived = false
        )
        val target = SoftTarget(ledger, emptyList(), PersonScope.EVERYONE, emptySet(), false)

        service.softReset(listOf(target)) {}

        verify { syncController.scheduleExpeditedSync() }
    }

    @Test
    fun noExpeditedSync_whenSyncDisabled() = runTest {
        val syncController = mockk<SyncController>(relaxed = true) {
            every { isEnabled } returns false
        }
        val repository = repoMock {
            coEvery { tombstoneTransactions(any(), any(), any(), any()) } returns Result.success(
                com.sparkwave.walletatease.core.datareset.ResetCount("Personal", emptyList(), 5, 0)
            )
        }
        val service = createService(syncController = syncController, repository = repository)

        val ledger = LedgerInfo(
            id = "personal",
            type = LedgerType.PERSONAL,
            name = "Personal",
            emoji = "💰",
            color = "blue",
            ownerUid = "test-uid",
            currency = "USD",
            members = emptyList(),
            archived = false
        )
        val target = SoftTarget(ledger, emptyList(), PersonScope.EVERYONE, emptySet(), false)

        service.softReset(listOf(target)) {}

        verify(exactly = 0) { syncController.scheduleExpeditedSync() }
    }

    @Test
    fun softPreview_onlyMe_listsOnlyMeInPeople() = runTest {
        val me = com.sparkwave.walletatease.core.datareset.ResetPerson("m1", "uid1", "Me", true)
        val other = com.sparkwave.walletatease.core.datareset.ResetPerson("m2", "uid2", "Other", false)

        val repository = repoMock {
            coEvery { countSoftReset(any(), any(), any(), any()) } returns Result.success(
                com.sparkwave.walletatease.core.datareset.ResetCount("Trip", emptyList(), 10, 2)
            )
            coEvery { hasUnsyncedChanges(any()) } returns Result.success(false)
        }
        val service = createService(repository = repository)

        val ledger = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Trip",
            emoji = "✈️",
            color = "green",
            ownerUid = "uid1",
            currency = "USD",
            members = emptyList(),
            archived = false
        )
        val target = SoftTarget(ledger, listOf(me, other), PersonScope.ONLY_ME, emptySet(), false)

        val counts = service.previewSoft(listOf(target))

        assertEquals(1, counts.size)
        val count = counts[0]
        assertEquals(1, count.people.size)
        assertTrue(count.people[0].isMe)
        assertEquals("Me", count.people[0].name)
    }

    @Test
    fun softPreview_everyone_emptyPeopleList() = runTest {
        val me = com.sparkwave.walletatease.core.datareset.ResetPerson("m1", "uid1", "Me", true)
        val other = com.sparkwave.walletatease.core.datareset.ResetPerson("m2", "uid2", "Other", false)

        val repository = repoMock {
            coEvery { countSoftReset(any(), any(), any(), any()) } returns Result.success(
                com.sparkwave.walletatease.core.datareset.ResetCount("Trip", emptyList(), 10, 2)
            )
            coEvery { hasUnsyncedChanges(any()) } returns Result.success(false)
        }
        val service = createService(repository = repository)

        val ledger = LedgerInfo(
            id = "trip-1",
            type = LedgerType.TRIP,
            name = "Trip",
            emoji = "✈️",
            color = "green",
            ownerUid = "uid1",
            currency = "USD",
            members = emptyList(),
            archived = false
        )
        val target = SoftTarget(ledger, listOf(me, other), PersonScope.EVERYONE, emptySet(), false)

        val counts = service.previewSoft(listOf(target))

        assertEquals(1, counts.size)
        val count = counts[0]
        assertEquals(0, count.people.size)
    }

    @Test(expected = CancellationException::class)
    fun cancellationException_notSwallowed_softReset() = runTest {
        val repository = repoMock {
            coEvery { tombstoneTransactions(any(), any(), any(), any()) } throws CancellationException("Cancelled")
        }
        val service = createService(repository = repository)

        val ledger = LedgerInfo(
            id = "personal",
            type = LedgerType.PERSONAL,
            name = "Personal",
            emoji = "💰",
            color = "blue",
            ownerUid = "test-uid",
            currency = "USD",
            members = emptyList(),
            archived = false
        )
        val target = SoftTarget(ledger, emptyList(), PersonScope.EVERYONE, emptySet(), false)

        service.softReset(listOf(target)) {}
    }

    @Test(expected = CancellationException::class)
    fun cancellationException_notSwallowed_hardReset() = runTest {
        val repository = repoMock {
            coEvery { emptyLedger(any()) } throws CancellationException("Cancelled")
        }
        val service = createService(repository = repository)

        val ledger = LedgerInfo(
            id = "personal",
            type = LedgerType.PERSONAL,
            name = "Personal",
            emoji = "💰",
            color = "blue",
            ownerUid = "test-uid",
            currency = "USD",
            members = emptyList(),
            archived = false
        )
        val target = HardTarget(ledger, HardAction.EMPTY, true, 0, false)

        service.hardReset(listOf(target)) {}
    }
}
