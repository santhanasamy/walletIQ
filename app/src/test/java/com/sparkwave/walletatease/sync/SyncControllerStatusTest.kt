package com.sparkwave.walletatease.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sparkwave.walletatease.core.data.AccountBindingStore
import com.sparkwave.walletatease.core.data.ActiveLedgerStore
import com.sparkwave.walletatease.core.data.LedgerOwnership
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.data.database.LedgerStore
import com.sparkwave.walletatease.core.sync.SyncController
import com.sparkwave.walletatease.core.sync.SyncEngine
import com.sparkwave.walletatease.core.sync.SyncResult
import com.sparkwave.walletatease.core.sync.SyncStatus
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineEntry
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineReason
import com.sparkwave.walletatease.core.sync.quarantine.SyncQuarantineStore
import com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator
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
        val coordinator = mockk<com.sparkwave.walletatease.core.sync.RealtimeSyncCoordinator>(relaxed = true)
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

    @Test
    fun `syncNow fails with Not signed in when currentUid is null`() = runTest {
        every { authenticator.currentUid() } returns null

        val result = controller.syncNow()

        assertTrue(result.isFailure)
        assertEquals("Not signed in", result.exceptionOrNull()?.message)
        io.mockk.coVerify(exactly = 0) { engine.syncLedger(any(), any()) }
    }

    @Test
    fun `syncNow fails with AccountMismatchException when different uid`() = runTest {
        every { authenticator.currentUid() } returns "bob"
        every { binding.matches("bob") } returns false
        coEvery { engine.syncLedger(any(), any()) } returns SyncResult.Success(0, 0)

        val result = controller.syncNow()

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is com.sparkwave.walletatease.core.sync.AccountMismatchException)
        io.mockk.coVerify(exactly = 0) { engine.syncLedger(any(), any()) }
    }

    @Test
    fun `personalLastSyncAt is the Personal ledger's time even while another ledger is active`() = runTest {
        val db = database.openHelper.writableDatabase
        db.execSQL(
            "INSERT INTO ledgers (id, type, name, owner_uid, currency, created_at, updated_at, updated_by, dirty) " +
                "VALUES ('alice', 'PERSONAL', 'Personal', 'alice', 'USD', 1000, 1000, 'alice', 0)"
        )
        db.execSQL("INSERT INTO sync_state (ledger_id, collection, cursor_ms, last_success_at) VALUES ('alice', 'entries', 0, 5000)")
        db.execSQL("INSERT INTO sync_state (ledger_id, collection, cursor_ms, last_success_at) VALUES ('alice', 'budgets', 0, 7000)")
        db.execSQL("INSERT INTO sync_state (ledger_id, collection, cursor_ms, last_success_at) VALUES ('shared-1', 'entries', 0, 9000)")

        val status = controller.status.first()

        assertEquals(9000L, status.lastSyncAt)          // active ledger (shared-1)
        assertEquals(7000L, status.personalLastSyncAt)  // Personal ledger, latest collection
    }

    @Test
    fun `personalLastSyncAt is null until the Personal ledger has synced`() = runTest {
        val db = database.openHelper.writableDatabase
        db.execSQL(
            "INSERT INTO ledgers (id, type, name, owner_uid, currency, created_at, updated_at, updated_by, dirty) " +
                "VALUES ('alice', 'PERSONAL', 'Personal', 'alice', 'USD', 1000, 1000, 'alice', 0)"
        )
        db.execSQL("INSERT INTO sync_state (ledger_id, collection, cursor_ms, last_success_at) VALUES ('alice', 'entries', 0, 0)")
        db.execSQL("INSERT INTO sync_state (ledger_id, collection, cursor_ms, last_success_at) VALUES ('shared-1', 'entries', 0, 9000)")

        assertNull(controller.status.first().personalLastSyncAt)
    }
}
