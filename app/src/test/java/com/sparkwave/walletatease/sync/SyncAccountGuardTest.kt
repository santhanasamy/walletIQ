package com.sparkwave.walletatease.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sparkwave.walletatease.core.data.AccountBindingStore
import com.sparkwave.walletatease.core.data.ActiveLedgerStore
import com.sparkwave.walletatease.core.data.LedgerOwnership
import com.sparkwave.walletatease.core.data.account.BackupDataSafetyGate
import com.sparkwave.walletatease.core.data.account.SyncDataSafetyGate
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.data.database.LedgerStore
import com.sparkwave.walletatease.core.domain.account.SafetyAssessment
import com.sparkwave.walletatease.core.sync.AccountMismatchException
import com.sparkwave.walletatease.core.sync.SyncController
import com.sparkwave.walletatease.core.sync.SyncEngine
import com.sparkwave.walletatease.core.sync.SyncResult
import com.sparkwave.walletatease.core.sync.quarantine.SyncQuarantineStore
import com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Sync must never run for an account the device's data isn't bound to (SwitchAccount before the
 * wipe), or while a wipe is pending: no discovery, no push or pull, so nothing can be deleted or seeded.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SyncAccountGuardTest {
    private lateinit var context: Context
    private lateinit var database: ExpenseDatabase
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
        val active = ActiveLedgerStore(context)
        val coordinator = mockk<com.sparkwave.walletatease.core.sync.RealtimeSyncCoordinator>(relaxed = true)
        controller = SyncController(
            context, engine, active, authenticator, LedgerOwnership(database, active), database, ledgerStore, binding,
            dagger.Lazy { coordinator }, SyncQuarantineStore(database)
        )
        coEvery { engine.discoverRemoteLedgers(any()) } returns emptyList()
        coEvery { engine.syncLedger(any(), any()) } returns SyncResult.Success(0, 0)
        every { binding.wipePending() } returns false
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun mismatchedAccountNeverSyncsDiscoversOrDeletes() = runTest {
        every { authenticator.currentUid() } returns "bob"
        every { binding.matches("bob") } returns false

        val result = controller.syncNow()

        assertTrue(result.exceptionOrNull() is AccountMismatchException)
        coVerify(exactly = 0) { engine.discoverRemoteLedgers(any()) }
        coVerify(exactly = 0) { engine.syncLedger(any(), any()) }
        verify(exactly = 0) { ledgerStore.ensureLedgerSeeded(any(), any(), any(), any(), any(), any()) }
        assertEquals(1, ledgerCount())
    }

    @Test
    fun pendingWipeBlocksSyncEvenForTheBoundAccount() = runTest {
        every { authenticator.currentUid() } returns "alice"
        every { binding.matches("alice") } returns true
        every { binding.wipePending() } returns true

        val result = controller.syncNow()

        assertTrue(result.exceptionOrNull() is AccountMismatchException)
        coVerify(exactly = 0) { engine.syncLedger(any(), any()) }
    }

    @Test
    fun signedOutNeverSyncs() = runTest {
        every { authenticator.currentUid() } returns null

        val result = controller.syncNow()
        assertTrue(result.isFailure)
        assertEquals("Not signed in", result.exceptionOrNull()?.message)
        coVerify(exactly = 0) { engine.syncLedger(any(), any()) }
    }

    @Test
    fun boundAccountDiscoversThenSyncsEveryLedger() = runTest {
        every { authenticator.currentUid() } returns "alice"
        every { binding.matches("alice") } returns true

        assertTrue(controller.syncNow().isSuccess)
        coVerify(exactly = 1) { engine.discoverRemoteLedgers(any()) }
        coVerify(exactly = 1) { engine.syncLedger("shared-1", "alice") }
    }

    @Test
    fun safetyGateAsksForABackupWhenSyncRefusesTheAccount() = runTest {
        every { authenticator.currentUid() } returns "bob"
        every { binding.matches("bob") } returns false
        val gate = SyncDataSafetyGate(controller, engine, ActiveLedgerStore(context), mockk<BackupDataSafetyGate>())

        assertEquals(
            SafetyAssessment.BackupRequired(SafetyAssessment.BackupRequired.Reason.AccountUnavailable),
            gate.assess()
        )
    }

    private fun ledgerCount(): Int =
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM ledgers").use { it.moveToFirst(); it.getInt(0) }
}
