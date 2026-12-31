package com.sparkwave.walletatease.sync

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.sync.RemoteLedger
import com.sparkwave.walletatease.core.sync.SyncEngine
import com.sparkwave.walletatease.core.sync.SyncResult
import com.sparkwave.walletatease.core.sync.fake.FakeSyncAdapter
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineEntry
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineReason
import com.sparkwave.walletatease.core.sync.quarantine.SyncQuarantineStore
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
 * Membership check after a denial on a SHARED/TRIP ledger: a removed member's unsynced rows go to
 * the quarantine as REMOVED instead of blocking the ledger, and a failed query changes nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SyncEngineMembershipTest {
    private lateinit var db: ExpenseDatabase
    private lateinit var adapter: FakeSyncAdapter
    private lateinit var quarantine: SyncQuarantineStore
    private lateinit var engine: SyncEngine

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java).allowMainThreadQueries().build()
        adapter = FakeSyncAdapter()
        quarantine = SyncQuarantineStore(db)
        engine = SyncEngine(db, adapter, quarantine)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `removed member with dirty rows quarantines them as REMOVED and keeps the ledger`() = runTest {
        val sql = syncedLedger(SHARED, "SHARED")
        insertEntry(sql, SHARED, "e1", rev = 1)
        insertEntry(sql, SHARED, "e2", rev = 1)
        adapter.denyRecord = { true }
        adapter.removeLedger(SHARED)

        val result = engine.syncLedger(SHARED)

        assertEquals(SyncResult.RemovedWithUnsyncedChanges(SHARED, unsynced = 2), result)
        val entries = quarantine.entries(SHARED)
        assertEquals(setOf("e1", "e2"), entries.map { it.rowId }.toSet())
        assertTrue(entries.all { it.reason == QuarantineReason.REMOVED })
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM ledgers WHERE id = '$SHARED'"))
        assertEquals(2, count(sql, "SELECT COUNT(*) FROM entries WHERE ledger_id = '$SHARED' AND dirty = 1"))
    }

    @Test
    fun `removed member with a pull denial quarantines dirty rows that were never pushed`() = runTest {
        val sql = syncedLedger(SHARED, "SHARED")
        insertEntry(sql, SHARED, "e1", rev = 1)
        // e2 was quarantined in an earlier run at its current rev, so the push skips it.
        insertEntry(sql, SHARED, "e2", rev = 3)
        quarantine.put(entry(SHARED, "e2", rev = 3, QuarantineReason.PERMISSION_DENIED))
        adapter.pushPermissionDenied = true
        adapter.pullPermissionDenied = true
        adapter.removeLedger(SHARED)

        val result = engine.syncLedger(SHARED)

        assertEquals(SyncResult.RemovedWithUnsyncedChanges(SHARED, unsynced = 2), result)
        val entries = quarantine.entries(SHARED).associateBy { it.rowId }
        assertEquals(setOf("e1", "e2"), entries.keys)
        assertTrue(entries.values.all { it.reason == QuarantineReason.REMOVED })
        assertEquals(3L, entries.getValue("e2").localRev)
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM ledgers WHERE id = '$SHARED'"))
    }

    @Test
    fun `removed member after all rows discarded removes the ledger`() = runTest {
        val sql = syncedLedger(SHARED, "SHARED")
        // A leftover entry for a row that is no longer dirty must go with the ledger.
        quarantine.put(entry(SHARED, "gone", rev = 1, QuarantineReason.REMOVED))
        adapter.pullPermissionDenied = true
        adapter.removeLedger(SHARED)

        val result = engine.syncLedger(SHARED)

        assertEquals(SyncResult.RemovedFromLedger(SHARED), result)
        assertEquals(0, count(sql, "SELECT COUNT(*) FROM ledgers WHERE id = '$SHARED'"))
        assertEquals(0, count(sql, "SELECT COUNT(*) FROM entries WHERE ledger_id = '$SHARED'"))
        assertTrue(quarantine.entries(SHARED).isEmpty())
    }

    @Test
    fun `removal skips the delete when a dirty row appears before the transaction`() = runTest {
        val sql = syncedLedger(SHARED, "SHARED")
        adapter.pullPermissionDenied = true
        adapter.removeLedger(SHARED)
        // A local write lands after the dirty check, before the delete transaction.
        engine.beforeRemovalTransaction = { insertEntry(sql, SHARED, "late", rev = 1) }

        val result = engine.syncLedger(SHARED)

        assertEquals(SyncResult.RemovedWithUnsyncedChanges(SHARED, unsynced = 1), result)
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM ledgers WHERE id = '$SHARED'"))
        assertEquals(1, count(sql, "SELECT dirty FROM entries WHERE id = 'late'"))
        val entry = quarantine.entries(SHARED).single()
        assertEquals("late", entry.rowId)
        assertEquals(QuarantineReason.REMOVED, entry.reason)
    }

    @Test
    fun `a second sync does not rewrite already REMOVED entries`() = runTest {
        val sql = syncedLedger(SHARED, "SHARED")
        insertEntry(sql, SHARED, "e1", rev = 1)
        adapter.pushPermissionDenied = true
        adapter.pullPermissionDenied = true
        adapter.removeLedger(SHARED)
        assertTrue(engine.syncLedger(SHARED) is SyncResult.RemovedWithUnsyncedChanges)
        val before = quarantine.entries(SHARED).single()
        // Count every UPDATE on the quarantine table from here on.
        sql.execSQL("CREATE TEMP TABLE quarantine_updates (n INTEGER)")
        sql.execSQL("CREATE TEMP TRIGGER quarantine_updated AFTER UPDATE ON sync_quarantine BEGIN INSERT INTO quarantine_updates VALUES (1); END")

        val again = engine.syncLedger(SHARED)

        assertEquals(SyncResult.RemovedWithUnsyncedChanges(SHARED, unsynced = 1), again)
        val after = quarantine.entries(SHARED).single()
        assertEquals(QuarantineReason.REMOVED, after.reason)
        assertEquals(before.rejectedAt, after.rejectedAt)
        assertEquals(0, count(sql, "SELECT COUNT(*) FROM quarantine_updates"))
    }

    @Test
    fun `still a member with a denied row returns Success with quarantined count`() = runTest {
        val sql = syncedLedger(SHARED, "SHARED")
        insertEntry(sql, SHARED, "e1", rev = 1)
        insertEntry(sql, SHARED, "e2", rev = 1)
        adapter.denyRecord = { it.id == "e2" }

        val result = engine.syncLedger(SHARED)

        assertTrue("expected Success, was $result", result is SyncResult.Success)
        assertEquals(1, (result as SyncResult.Success).pushed)
        assertEquals(1, result.quarantined)
        val entry = quarantine.entries(SHARED).single()
        assertEquals("e2", entry.rowId)
        assertEquals(QuarantineReason.PERMISSION_DENIED, entry.reason)
        assertEquals(0, count(sql, "SELECT dirty FROM entries WHERE id = 'e1'"))
        assertEquals(1, count(sql, "SELECT dirty FROM entries WHERE id = 'e2'"))
    }

    @Test
    fun `still a member with a denied pull reports a temporary error and keeps the run count`() = runTest {
        val sql = syncedLedger(SHARED, "SHARED")
        insertEntry(sql, SHARED, "e1", rev = 1)
        adapter.denyRecord = { true }
        adapter.pullPermissionDenied = true

        val result = engine.syncLedger(SHARED)

        assertTrue("expected Error, was $result", result is SyncResult.Error)
        result as SyncResult.Error
        assertTrue(result.message, result.message.startsWith("Temporary permission error"))
        assertEquals(1, result.quarantined)
        assertEquals(QuarantineReason.PERMISSION_DENIED, quarantine.entries(SHARED).single().reason)
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM ledgers WHERE id = '$SHARED'"))
    }

    @Test
    fun `membership query failure changes nothing`() = runTest {
        val sql = syncedLedger(SHARED, "SHARED")
        insertEntry(sql, SHARED, "e1", rev = 1)
        adapter.denyRecord = { true }
        adapter.removeLedger(SHARED)
        adapter.ledgersShouldFail = true

        val result = engine.syncLedger(SHARED)

        assertTrue("expected Error, was $result", result is SyncResult.Error)
        result as SyncResult.Error
        assertTrue(result.message, result.message.startsWith("Cannot verify ledger membership"))
        assertEquals(1, result.quarantined)
        val entry = quarantine.entries(SHARED).single()
        assertEquals(QuarantineReason.PERMISSION_DENIED, entry.reason)
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM ledgers WHERE id = '$SHARED'"))
        assertEquals(1, count(sql, "SELECT dirty FROM entries WHERE id = 'e1'"))
    }

    @Test
    fun `removed member on a never synced ledger keeps the old error`() = runTest {
        val sql = db.openHelper.writableDatabase
        insertLedger(sql, SHARED, "SHARED", dirty = 0)
        insertEntry(sql, SHARED, "e1", rev = 1)
        adapter.denyRecord = { true }
        adapter.pullPermissionDenied = true

        val result = engine.syncLedger(SHARED)

        assertTrue("expected Error, was $result", result is SyncResult.Error)
        assertTrue((result as SyncResult.Error).message.startsWith("Cannot access ledger"))
        assertEquals(QuarantineReason.PERMISSION_DENIED, quarantine.entries(SHARED).single().reason)
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM ledgers WHERE id = '$SHARED'"))
    }

    @Test
    fun `personal ledger never checks membership`() = runTest {
        val sql = syncedLedger(PERSONAL, "PERSONAL")
        insertEntry(sql, PERSONAL, "e1", rev = 1)
        adapter.denyRecord = { true }
        adapter.removeLedger(PERSONAL)
        // A membership query would fail and turn the result into an Error.
        adapter.ledgersShouldFail = true

        val pushOnly = engine.syncLedger(PERSONAL)

        assertTrue("expected Success, was $pushOnly", pushOnly is SyncResult.Success)
        assertEquals(1, (pushOnly as SyncResult.Success).quarantined)
        assertEquals(QuarantineReason.PERMISSION_DENIED, quarantine.entries(PERSONAL).single().reason)

        adapter.pullPermissionDenied = true
        val deniedPull = engine.syncLedger(PERSONAL)

        assertEquals("Permission denied for personal ledger", (deniedPull as SyncResult.Error).message)
        assertEquals(QuarantineReason.PERMISSION_DENIED, quarantine.entries(PERSONAL).single().reason)
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM ledgers WHERE id = '$PERSONAL'"))
    }

    /** A ledger with one clean entry that synced once while the fake listed it as a membership. */
    private suspend fun syncedLedger(id: String, type: String): SupportSQLiteDatabase {
        val sql = db.openHelper.writableDatabase
        insertLedger(sql, id, type, dirty = 0)
        insertEntry(sql, id, "base-$id", rev = 1)
        adapter.addLedger(RemoteLedger(id = id, type = type, name = "Home", emoji = "🏠", ownerUid = "owner", memberUids = listOf("owner", "me")))
        assertTrue(engine.syncLedger(id) is SyncResult.Success)
        return sql
    }

    private fun insertLedger(sql: SupportSQLiteDatabase, id: String, type: String, dirty: Int) {
        sql.execSQL(
            "INSERT INTO ledgers (id, type, name, owner_uid, currency, created_at, updated_at, updated_by, dirty, local_rev) " +
                "VALUES (?, ?, 'Home', 'owner', 'USD', 1000, 1000, 'owner', ?, 1)",
            arrayOf<Any>(id, type, dirty)
        )
    }

    private fun insertEntry(sql: SupportSQLiteDatabase, ledgerId: String, id: String, rev: Long) {
        sql.execSQL(
            "INSERT INTO entries (id, ledger_id, cents, category_id, note, description, date, income, " +
                "created_at, updated_at, updated_by, dirty, local_rev) " +
                "VALUES (?, ?, 1000, 'b_food', 'Lunch', '', '2026-12-01', 0, 1000, 1000, 'me', 1, ?)",
            arrayOf<Any>(id, ledgerId, rev)
        )
    }

    private fun entry(ledgerId: String, rowId: String, rev: Long, reason: QuarantineReason) =
        QuarantineEntry(ledgerId, "entries", rowId, rev, reason, detail = null, rejectedAt = 1L)

    private fun count(sql: SupportSQLiteDatabase, query: String): Int =
        sql.query(query).use { if (it.moveToFirst()) it.getInt(0) else -1 }

    private companion object {
        const val SHARED = "11111111-2222-3333-4444-555555555555"
        const val PERSONAL = "me-uid"
    }
}
