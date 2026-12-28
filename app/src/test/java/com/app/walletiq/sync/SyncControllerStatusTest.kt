package com.app.walletiq.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.app.walletiq.core.data.AccountBindingStore
import com.app.walletiq.core.data.ActiveLedgerStore
import com.app.walletiq.core.data.LedgerOwnership
import com.app.walletiq.core.data.database.ExpenseDatabase
import com.app.walletiq.core.data.database.LedgerStore
import com.app.walletiq.core.sync.SyncController
import com.app.walletiq.core.sync.SyncEngine
import com.app.walletiq.core.sync.SyncResult
import com.app.walletiq.core.sync.SyncStatus
import com.app.walletiq.core.sync.quarantine.QuarantineEntry
import com.app.walletiq.core.sync.quarantine.QuarantineReason
import com.app.walletiq.core.sync.quarantine.SyncQuarantineStore
import com.app.walletiq.feature.authentication.GoogleAuthenticator
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Sync status with quarantined rows: ATTENTION (not ERROR) when the only problem left is the
 * quarantine, and a removed member with unsynced changes is not an error.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SyncControllerStatusTest {
    private lateinit var context: Context
    private lateinit var database: ExpenseDatabase
    private lateinit var quarantine: SyncQuarantineStore
    private lateinit var active: ActiveLedgerStore
    private val engine = mockk<SyncEngine>()
    private val authenticator = mockk<GoogleAuthenticator>(relaxed = true)
    private val binding = mockk<AccountBindingStore>()
    private val ledgerStore = mockk<LedgerStore>(relaxed = true)
    private lateinit var controller: SyncController

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("sync_prefs", Context.MODE_PRIVATE).edit().putBoolean("sync_enabled", true).commit()
        database = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java).allowMainThreadQueries().build()
        database.openHelper.writableDatabase.execSQL(
            "INSERT INTO ledgers (id, type, name, owner_uid, currency, created_at, updated_at, updated_by, dirty) " +
                "VALUES ('shared-1', 'SHARED', 'Home', 'alice', 'USD', 1000, 1000, 'alice', 0)"
        )
        quarantine = SyncQuarantineStore(database)
        active = ActiveLedgerStore(context)
        active.selectLedger("shared-1")
        val coordinator = mockk<com.app.walletiq.core.sync.RealtimeSyncCoordinator>(relaxed = true)
        controller = SyncController(
            context, engine, active, authenticator, LedgerOwnership(database, active), database, ledgerStore, binding,
            dagger.Lazy { coordinator }, quarantine
        )
        coEvery { engine.discoverRemoteLedgers(any()) } returns emptyList()
        every { engine.dirtyCount(any()) } returns 0
        every { authenticator.currentUid() } returns "alice"
        every { binding.matches("alice") } returns true
        every { binding.wipePending() } returns false
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun `status is ATTENTION when only quarantined rows remain`() = runTest {
        quarantine.put(QuarantineEntry("shared-1", "entries", "e1", 1, QuarantineReason.PERMISSION_DENIED, null, 1L))
        coEvery { engine.syncLedger(any(), any()) } returns SyncResult.Success(0, 0, quarantined = 1)

        val result = controller.syncNow()

        assertTrue(result.isSuccess)
        val status = controller.status.first()
        assertEquals(SyncStatus.State.ATTENTION, status.state)
        assertNull(status.error)
        assertEquals(1, status.quarantinedCount)
    }

    @Test
    fun `status is IDLE once the quarantine is empty`() = runTest {
        coEvery { engine.syncLedger(any(), any()) } returns SyncResult.Success(0, 0)

        assertTrue(controller.syncNow().isSuccess)

        val status = controller.status.first()
        assertEquals(SyncStatus.State.IDLE, status.state)
        assertEquals(0, status.quarantinedCount)
    }

    @Test
    fun `removed with unsynced changes is not an error and keeps the active ledger`() = runTest {
        quarantine.put(QuarantineEntry("shared-1", "entries", "e1", 1, QuarantineReason.REMOVED, null, 1L))
        coEvery { engine.syncLedger(any(), any()) } returns SyncResult.RemovedWithUnsyncedChanges("shared-1", unsynced = 1)

        val result = controller.syncNow()

        assertTrue(result.isSuccess)
        val status = controller.status.first()
        assertEquals(SyncStatus.State.ATTENTION, status.state)
        assertNull(status.error)
        assertEquals(1, status.quarantinedCount)
        assertEquals("shared-1", active.activeLedgerId.value)
    }

    @Test
    fun `an errored ledger keeps ERROR even with quarantined rows`() = runTest {
        quarantine.put(QuarantineEntry("shared-1", "entries", "e1", 1, QuarantineReason.PERMISSION_DENIED, null, 1L))
        coEvery { engine.syncLedger(any(), any()) } returns SyncResult.Error("boom")

        assertTrue(controller.syncNow().isFailure)

        val status = controller.status.first()
        assertEquals(SyncStatus.State.ERROR, status.state)
        assertEquals("boom", status.error)
        assertEquals(1, status.quarantinedCount)
    }

    @Test
    fun `syncNow passes the signed-in uid to the engine`() = runTest {
        coEvery { engine.syncLedger(any(), any()) } returns SyncResult.Success(0, 0)

        controller.syncNow()

        io.mockk.coVerify(exactly = 1) { engine.syncLedger("shared-1", "alice") }
    }
}
