package com.sparkwave.walletatease.sync

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.sparkwave.walletatease.core.data.AccountBindingStore
import com.sparkwave.walletatease.core.data.ActiveLedgerStore
import com.sparkwave.walletatease.core.data.LedgerOwnership
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.data.database.LedgerStore
import com.sparkwave.walletatease.core.sync.RemoteLedger
import com.sparkwave.walletatease.core.sync.SyncController
import com.sparkwave.walletatease.core.sync.SyncEngine
import com.sparkwave.walletatease.core.sync.SyncResult
import com.sparkwave.walletatease.core.sync.fake.FakeSyncAdapter
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineEntry
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineReason
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineReleaseOnUpdate
import com.sparkwave.walletatease.core.sync.quarantine.SyncQuarantineStore
import com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Quarantine user actions (Retry, Discard, Discard all) and the release on install or update.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class QuarantineActionsTest {
    private lateinit var context: Context
    private lateinit var db: ExpenseDatabase
    private lateinit var sql: SupportSQLiteDatabase
    private lateinit var adapter: FakeSyncAdapter
    private lateinit var quarantine: SyncQuarantineStore
    private lateinit var engine: SyncEngine
    private lateinit var active: ActiveLedgerStore
    private lateinit var controller: SyncController

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("sync_prefs", Context.MODE_PRIVATE).edit().putBoolean("sync_enabled", true).commit()
        context.getSharedPreferences("sync_quarantine", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java).allowMainThreadQueries().build()
        sql = db.openHelper.writableDatabase
        adapter = FakeSyncAdapter()
        quarantine = SyncQuarantineStore(db)
        engine = SyncEngine(db, adapter, quarantine)
        active = ActiveLedgerStore(context)
        val authenticator = mockk<GoogleAuthenticator>(relaxed = true)
        every { authenticator.currentUid() } returns ME
        val binding = mockk<AccountBindingStore>()
        every { binding.matches(ME) } returns true
        every { binding.wipePending() } returns false
        val coordinator = mockk<com.sparkwave.walletatease.core.sync.RealtimeSyncCoordinator>(relaxed = true)
        controller = SyncController(
            context, engine, active, authenticator, LedgerOwnership(db, active), db,
            mockk<LedgerStore>(relaxed = true), binding, dagger.Lazy { coordinator }, quarantine
        )
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `retry releases the entry and the row is pushed again`() = runTest {
        syncedLedger(SHARED, "SHARED")
        insertEntry(sql, SHARED, "e1", cents = 1200)
        adapter.denyRecord = { it.id == "e1" }
        engine.syncLedger(SHARED, ME)
        assertEquals(listOf("e1"), quarantine.entries(SHARED).map { it.rowId })
        adapter.denyRecord = { false }

        val result = controller.retryQuarantined(SHARED, "entries", "e1")

        assertTrue(result.isSuccess)
        assertTrue(quarantine.entries().isEmpty())
        assertEquals(1200L, adapter.getRecord(SHARED, "entries", "e1")?.payload?.get("cents")?.toString()?.toLong())
        assertEquals(0, count("SELECT dirty FROM entries WHERE id = 'e1'"))
    }

    @Test
    fun `discard entry restores cloud version on next pull`() = runTest {
        // Device 2 shares the same fake backend.
        val db2 = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java).allowMainThreadQueries().build()
        try {
            val sql2 = db2.openHelper.writableDatabase
            val engine2 = SyncEngine(db2, adapter, SyncQuarantineStore(db2))
            syncedLedger(SHARED, "SHARED")
            insertEntry(sql, SHARED, "e1", cents = 1000)
            assertTrue(engine.syncLedger(SHARED, ME) is SyncResult.Success)
            insertLedger(sql2, SHARED, "SHARED")
            assertTrue(engine2.syncLedger(SHARED, OTHER) is SyncResult.Success)

            // Device 2 changes e1 in the cloud.
            sql2.execSQL("UPDATE entries SET cents = 1500, note = 'Cloud', updated_at = 2000, updated_by = '$OTHER', dirty = 1, local_rev = local_rev + 1 WHERE id = 'e1'")
            assertTrue(engine2.syncLedger(SHARED, OTHER) is SyncResult.Success)

            // Device 1 edits e1 later; the cloud refuses it.
            sql.execSQL("UPDATE entries SET cents = 9900, note = 'Local', updated_at = 3000, dirty = 1, local_rev = local_rev + 1 WHERE id = 'e1'")
            adapter.denyRecord = { it.id == "e1" && it.updatedBy == ME }
            engine.syncLedger(SHARED, ME)
            assertEquals(listOf("e1"), quarantine.entries(SHARED).map { it.rowId })
            assertEquals(9900, count("SELECT cents FROM entries WHERE id = 'e1'"))

            engine.discard(SHARED, "entries", "e1")
            engine.syncLedger(SHARED, ME)

            assertEquals(1500, count("SELECT cents FROM entries WHERE id = 'e1'"))
            assertEquals(0, count("SELECT dirty FROM entries WHERE id = 'e1'"))
            assertTrue(quarantine.entries().isEmpty())
        } finally {
            db2.close()
        }
    }

    @Test
    fun `discard local-only entry deletes it`() = runTest {
        syncedLedger(SHARED, "SHARED")
        insertEntry(sql, SHARED, "local", cents = 500)
        adapter.denyRecord = { it.id == "local" }
        engine.syncLedger(SHARED, ME)
        assertEquals(listOf("local"), quarantine.entries(SHARED).map { it.rowId })
        assertTrue(cursor("SELECT cursor_ms FROM sync_state WHERE ledger_id = '$SHARED' AND collection = 'entries'") > 0)

        engine.discard(SHARED, "entries", "local")

        assertEquals(0, count("SELECT COUNT(*) FROM entries WHERE id = 'local'"))
        assertTrue(quarantine.entries().isEmpty())
        assertEquals(0L, cursor("SELECT cursor_ms FROM sync_state WHERE ledger_id = '$SHARED' AND collection = 'entries'"))

        engine.syncLedger(SHARED, ME)
        assertEquals(0, count("SELECT COUNT(*) FROM entries WHERE id = 'local'"))
    }

    @Test
    fun `discard trip entry removes its splits`() = runTest {
        syncedLedger(TRIP, "TRIP")
        insertEntry(sql, TRIP, "t1", cents = 3000)
        sql.execSQL("INSERT INTO entry_splits (entry_id, member_id, share_cents, share_weight) VALUES ('t1', 'm-a', 1500, 1)")
        sql.execSQL("INSERT INTO entry_splits (entry_id, member_id, share_cents, share_weight) VALUES ('t1', 'm-b', 1500, 1)")
        active.selectLedger(TRIP)
        val store = LedgerStore(db, active, mockk(relaxed = true))
        assertEquals(mapOf("m-a" to 1500L, "m-b" to 1500L), store.tripSpentByPerson())
        quarantine.put(QuarantineEntry(TRIP, "entries", "t1", 1, QuarantineReason.PERMISSION_DENIED, null, 1L))

        engine.discard(TRIP, "entries", "t1")

        assertEquals(0, count("SELECT COUNT(*) FROM entry_splits WHERE entry_id = 't1'"))
        assertEquals(0, count("SELECT COUNT(*) FROM entries WHERE id = 't1'"))
        assertTrue(store.tripSpentByPerson().isEmpty())
    }

    @Test
    fun `discard ledger row keeps the ledger and resets the cursor`() = runTest {
        syncedLedger(SHARED, "SHARED", owner = ME)
        sql.execSQL("UPDATE ledgers SET name = 'Renamed', updated_at = 5000, dirty = 1, local_rev = local_rev + 1 WHERE id = '$SHARED'")
        adapter.denyRecord = { it.collection == "ledgers" }
        engine.syncLedger(SHARED, ME)
        assertEquals(listOf("ledgers"), quarantine.entries(SHARED).map { it.collection })
        assertTrue(cursor("SELECT cursor_ms FROM sync_state WHERE ledger_id = '$SHARED' AND collection = 'ledgers'") > 0)
        val entriesCursor = cursor("SELECT cursor_ms FROM sync_state WHERE ledger_id = '$SHARED' AND collection = 'entries'")

        engine.discard(SHARED, "ledgers", SHARED)

        assertEquals(1, count("SELECT COUNT(*) FROM ledgers WHERE id = '$SHARED'"))
        assertEquals(0, count("SELECT dirty FROM ledgers WHERE id = '$SHARED'"))
        assertTrue(quarantine.entries().isEmpty())
        assertEquals(0L, cursor("SELECT cursor_ms FROM sync_state WHERE ledger_id = '$SHARED' AND collection = 'ledgers'"))
        assertEquals(entriesCursor, cursor("SELECT cursor_ms FROM sync_state WHERE ledger_id = '$SHARED' AND collection = 'entries'"))

        // The pull restores the cloud copy.
        engine.syncLedger(SHARED, ME)
        sql.query("SELECT name FROM ledgers WHERE id = '$SHARED'").use {
            assertTrue(it.moveToFirst())
            assertEquals("Home", it.getString(0))
        }
    }

    @Test
    fun `discard all for a removed ledger leads to ledger removal on next sync`() = runTest {
        syncedLedger(SHARED, "SHARED")
        insertEntry(sql, SHARED, "e1", cents = 100)
        insertEntry(sql, SHARED, "e2", cents = 200)
        adapter.denyRecord = { true }
        adapter.removeLedger(SHARED)
        adapter.denyPull = { it == SHARED }
        assertTrue(engine.syncLedger(SHARED, ME) is SyncResult.RemovedWithUnsyncedChanges)
        assertEquals(2, quarantine.entries(SHARED).count { it.reason == QuarantineReason.REMOVED })

        val result = controller.discardQuarantined(SHARED)

        // The follow-up sync reports the removal, but the discard itself worked: no failure.
        assertTrue("expected success, was $result", result.isSuccess)
        assertEquals(0, count("SELECT COUNT(*) FROM ledgers WHERE id = '$SHARED'"))
        assertEquals(0, count("SELECT COUNT(*) FROM entries WHERE ledger_id = '$SHARED'"))
        assertTrue(quarantine.entries().isEmpty())
    }

    @Test
    fun `retry succeeds when an unrelated ledger fails to sync`() = runTest {
        syncedLedger(SHARED, "SHARED")
        insertEntry(sql, SHARED, "e1", cents = 1200)
        quarantine.put(QuarantineEntry(SHARED, "entries", "e1", 1, QuarantineReason.PERMISSION_DENIED, null, 1L))
        // Another ledger whose pull keeps failing makes the follow-up syncNow() a failure.
        insertLedger(sql, OTHER_SHARED, "SHARED", owner = ME)
        adapter.denyPull = { it == OTHER_SHARED }

        val result = controller.retryQuarantined(SHARED, "entries", "e1")

        assertTrue("expected success, was $result", result.isSuccess)
        assertTrue(quarantine.entries(SHARED).isEmpty())
    }

    @Test
    fun `discard one row leaves the other entries of the ledger`() = runTest {
        quarantine.put(QuarantineEntry(SHARED, "entries", "a", 1, QuarantineReason.PERMISSION_DENIED, null, 1L))
        quarantine.put(QuarantineEntry(SHARED, "entries", "b", 1, QuarantineReason.PERMISSION_DENIED, null, 1L))
        insertLedger(sql, SHARED, "SHARED")
        insertEntry(sql, SHARED, "a", cents = 1)
        insertEntry(sql, SHARED, "b", cents = 2)

        controller.discardQuarantined(SHARED, "entries", "a")

        assertEquals(listOf("b"), quarantine.entries(SHARED).map { it.rowId })
        assertEquals(0, count("SELECT COUNT(*) FROM entries WHERE id = 'a'"))
        assertEquals(1, count("SELECT COUNT(*) FROM entries WHERE id = 'b'"))
    }

    @Test
    fun `retry on the ledger row also releases its child rows`() = runTest {
        insertLedger(sql, SHARED, "SHARED")
        adapter.addLedger(RemoteLedger(id = SHARED, type = "SHARED", name = "Home", emoji = "🏠", ownerUid = OTHER, memberUids = listOf(OTHER, ME)))
        quarantine.put(QuarantineEntry(SHARED, "ledgers", SHARED, 1, QuarantineReason.PERMISSION_DENIED, null, 1L))
        quarantine.put(QuarantineEntry(SHARED, "entries", "c1", 1, QuarantineReason.PERMISSION_DENIED, null, 1L))
        quarantine.put(QuarantineEntry(SHARED, "categories", "c2", 1, QuarantineReason.PERMISSION_DENIED, null, 1L))
        quarantine.put(QuarantineEntry(TRIP, "entries", "other", 1, QuarantineReason.PERMISSION_DENIED, null, 1L))

        controller.retryQuarantined(SHARED, "ledgers", SHARED)

        assertTrue(quarantine.entries(SHARED).isEmpty())
        // Another ledger's entries stay.
        assertEquals(listOf("other"), quarantine.entries(TRIP).map { it.rowId })
    }

    @Test
    fun `discard keeps a row edited after it was quarantined`() = runTest {
        insertLedger(sql, SHARED, "SHARED")
        insertEntry(sql, SHARED, "e1", cents = 700)
        quarantine.put(QuarantineEntry(SHARED, "entries", "e1", 1, QuarantineReason.PERMISSION_DENIED, null, 1L))
        // The user edits e1 again: local_rev moves past the quarantined rev.
        sql.execSQL("UPDATE entries SET cents = 800, dirty = 1, local_rev = 2 WHERE id = 'e1'")

        engine.discard(SHARED, "entries", "e1")

        assertEquals(800, count("SELECT cents FROM entries WHERE id = 'e1'"))
        assertEquals(1, count("SELECT dirty FROM entries WHERE id = 'e1'"))
        assertTrue(quarantine.entries().isEmpty())
    }

    @Test
    fun `discard budget matches the row by category id`() = runTest {
        insertLedger(sql, SHARED, "SHARED")
        sql.execSQL("INSERT INTO budgets (ledger_id, category_id, cents, dirty, local_rev) VALUES ('$SHARED', 'b_food', 5000, 1, 1)")
        sql.execSQL("INSERT INTO budgets (ledger_id, category_id, cents, dirty, local_rev) VALUES ('$SHARED', 'b_rent', 9000, 1, 1)")
        quarantine.put(QuarantineEntry(SHARED, "budgets", "b_food", 1, QuarantineReason.PERMISSION_DENIED, null, 1L))

        engine.discard(SHARED, "budgets", "b_food")

        assertEquals(0, count("SELECT COUNT(*) FROM budgets WHERE ledger_id = '$SHARED' AND category_id = 'b_food'"))
        assertEquals(1, count("SELECT COUNT(*) FROM budgets WHERE ledger_id = '$SHARED' AND category_id = 'b_rent'"))
        assertTrue(quarantine.entries().isEmpty())
    }

    @Test
    fun `discard recurring rule deletes only that row`() = runTest {
        insertLedger(sql, SHARED, "SHARED")
        for (id in listOf("r1", "r2")) {
            sql.execSQL(
                "INSERT INTO recurring (id, ledger_id, cents, category_id, note, start_date, frequency, active, income, dirty, local_rev) " +
                    "VALUES ('$id', '$SHARED', 100, 'b_food', '', '2026-12-01', 'Monthly', 1, 0, 1, 1)"
            )
        }
        quarantine.put(QuarantineEntry(SHARED, "recurring", "r1", 1, QuarantineReason.INVALID, null, 1L))

        engine.discard(SHARED, "recurring", "r1")

        assertEquals(0, count("SELECT COUNT(*) FROM recurring WHERE id = 'r1'"))
        assertEquals(1, count("SELECT COUNT(*) FROM recurring WHERE id = 'r2'"))
        assertTrue(quarantine.entries().isEmpty())
    }

    @Test
    fun `release on update clears quarantine once per install time`() {
        val prefs = context.getSharedPreferences("sync_quarantine", Context.MODE_PRIVATE)
        val release = QuarantineReleaseOnUpdate(context, quarantine)
        fun quarantineOne() = quarantine.put(QuarantineEntry(SHARED, "entries", "e1", 1, QuarantineReason.INVALID, null, 1L))

        // First run: nothing stored yet counts as a change.
        quarantineOne()
        release.runOnce()
        assertEquals(0, quarantine.count())
        assertTrue(prefs.contains("last_install_time"))

        // Same install: nothing is released.
        quarantineOne()
        release.runOnce()
        assertEquals(1, quarantine.count())

        // A different stored value (the app was updated): released once, then left alone.
        prefs.edit().putLong("last_install_time", prefs.getLong("last_install_time", 0) - 1).commit()
        release.runOnce()
        assertEquals(0, quarantine.count())
        quarantineOne()
        release.runOnce()
        assertEquals(1, quarantine.count())
    }

    private suspend fun syncedLedger(id: String, type: String, owner: String = OTHER) {
        insertLedger(sql, id, type, owner)
        insertEntry(sql, id, "base-$id", cents = 1)
        adapter.addLedger(RemoteLedger(id = id, type = type, name = "Home", emoji = "🏠", ownerUid = owner, memberUids = listOf(OTHER, ME)))
        if (owner == ME) sql.execSQL("UPDATE ledgers SET dirty = 1 WHERE id = '$id'")
        assertTrue(engine.syncLedger(id, ME) is SyncResult.Success)
        assertNotNull(adapter.getRecord(id, "entries", "base-$id"))
        assertFalse(quarantine.entries().isNotEmpty())
    }

    /** A controller whose quarantine store throws, to test the local step failing. */
    private fun controllerWithBrokenQuarantine(): SyncController {
        val broken = mockk<SyncQuarantineStore>(relaxed = true)
        every { broken.entries(any()) } throws IllegalStateException("disk I/O error")
        every { broken.release(any(), any(), any()) } throws IllegalStateException("disk I/O error")
        val authenticator = mockk<GoogleAuthenticator>(relaxed = true)
        every { authenticator.currentUid() } returns ME
        val binding = mockk<AccountBindingStore>()
        every { binding.matches(ME) } returns true
        every { binding.wipePending() } returns false
        val coordinator = mockk<com.sparkwave.walletatease.core.sync.RealtimeSyncCoordinator>(relaxed = true)
        return SyncController(
            context, SyncEngine(db, adapter, broken), active, authenticator, LedgerOwnership(db, active), db,
            mockk<LedgerStore>(relaxed = true), binding, dagger.Lazy { coordinator }, broken
        )
    }

    @Test
    fun `discard returns failure when the local step throws and frees the lock`() = runTest {
        val broken = controllerWithBrokenQuarantine()

        val result = broken.discardQuarantined(SHARED, "entries", "e1")

        assertTrue(result.isFailure)
        // The sync lock was released: a sync after the failure still runs to the end.
        assertNotNull(broken.syncNow())
    }

    @Test
    fun `retry returns failure when the local step throws and frees the lock`() = runTest {
        val broken = controllerWithBrokenQuarantine()

        val result = broken.retryQuarantined(SHARED, "entries", "e1")

        assertTrue(result.isFailure)
        assertNotNull(broken.syncNow())
    }

    private fun insertLedger(sql: SupportSQLiteDatabase, id: String, type: String, owner: String = OTHER) {
        sql.execSQL(
            "INSERT INTO ledgers (id, type, name, owner_uid, currency, created_at, updated_at, updated_by, dirty, local_rev) " +
                "VALUES (?, ?, 'Home', ?, 'USD', 1000, 1000, ?, 0, 1)",
            arrayOf<Any>(id, type, owner, owner)
        )
    }

    private fun insertEntry(sql: SupportSQLiteDatabase, ledgerId: String, id: String, cents: Long) {
        sql.execSQL(
            "INSERT INTO entries (id, ledger_id, cents, category_id, note, description, date, income, " +
                "created_at, updated_at, updated_by, dirty, local_rev) " +
                "VALUES (?, ?, ?, 'b_food', 'Lunch', '', '2026-12-01', 0, 1000, 1000, ?, 1, 1)",
            arrayOf<Any>(id, ledgerId, cents, ME)
        )
    }

    private fun count(query: String): Int =
        sql.query(query).use { if (it.moveToFirst()) it.getInt(0) else -1 }

    private fun cursor(query: String): Long =
        sql.query(query).use { if (it.moveToFirst()) it.getLong(0) else -1L }

    private companion object {
        const val SHARED = "11111111-2222-3333-4444-555555555555"
        const val TRIP = "99999999-2222-3333-4444-555555555555"
        const val OTHER_SHARED = "77777777-2222-3333-4444-555555555555"
        const val ME = "me-uid"
        const val OTHER = "owner-uid"
    }
}
