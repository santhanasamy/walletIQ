package com.sparkwave.walletatease.sync

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.sync.RemoteLedger
import com.sparkwave.walletatease.core.sync.SyncEngine
import com.sparkwave.walletatease.core.sync.SyncRecord
import com.sparkwave.walletatease.core.sync.SyncResult
import com.sparkwave.walletatease.core.sync.fake.FakeSyncAdapter
import com.sparkwave.walletatease.core.sync.quarantine.SyncQuarantineStore
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Spec section 10: the signed-in user's own personal ledger document was deleted in the console.
 * The device re-uploads the whole ledger once per app process, ledger doc first.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PersonalLedgerSelfHealTest {
    private lateinit var db: ExpenseDatabase
    private lateinit var sql: SupportSQLiteDatabase
    private lateinit var adapter: FakeSyncAdapter
    private lateinit var quarantine: SyncQuarantineStore
    private lateinit var engine: SyncEngine

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java).allowMainThreadQueries().build()
        sql = db.openHelper.writableDatabase
        adapter = FakeSyncAdapter()
        quarantine = SyncQuarantineStore(db)
        engine = SyncEngine(db, adapter, quarantine)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `deleted personal ledger doc is recreated from the device`() = runTest {
        personalLedgerWithEntries(UID, owner = UID)
        // Create-then-children rules: rows of the ledger are denied unless its doc exists on the
        // server or is written in the same batch; reads under a missing ledger doc are denied too.
        adapter.denyCall = { call -> deniedWithoutLedgerDoc(call, UID) }
        adapter.denyPull = { id -> adapter.getRecord(id, "ledgers", id) == null }

        val result = engine.syncLedger(UID, UID)

        assertTrue("expected Success, was $result", result is SyncResult.Success)
        assertEquals(0, (result as SyncResult.Success).quarantined)
        assertNotNull(adapter.getRecord(UID, "ledgers", UID))
        for (id in listOf("e1", "e2", "e3")) assertNotNull(id, adapter.getRecord(UID, "entries", id))
        assertEquals(0, engine.dirtyCount(UID))
        assertTrue(quarantine.entries(UID).isEmpty())
        // The re-upload went as one batch with the ledger doc first.
        val reupload = adapter.pushCalls.single { call -> call.any { it.collection == "ledgers" } }
        assertEquals("ledgers", reupload.first().collection)
        assertEquals(4, reupload.size)
    }

    @Test
    fun `self heal runs at most once per process`() = runTest {
        personalLedgerWithEntries(UID, owner = UID)
        adapter.denyRecord = { true }
        adapter.pullPermissionDenied = true

        val first = engine.syncLedger(UID, UID)
        val second = engine.syncLedger(UID, UID)

        assertTrue("expected Error, was $first", first is SyncResult.Error)
        assertTrue("expected Error, was $second", second is SyncResult.Error)
        val ledgerCalls = adapter.pushCalls.filter { call -> call.any { it.collection == "ledgers" } }
        // One re-upload batch, plus the one-by-one retry of the ledger doc after that batch was denied.
        assertEquals(1, ledgerCalls.count { it.size > 1 })
        assertEquals(2, ledgerCalls.size)
        // Every row of the ledger ends quarantined (ledger doc + 3 entries) and still dirty.
        assertEquals(setOf(UID, "e1", "e2", "e3"), quarantine.entries(UID).map { it.rowId }.toSet())
        assertEquals(4, engine.dirtyCount(UID))
    }

    @Test
    fun `other accounts personal ledger is never re-uploaded`() = runTest {
        personalLedgerWithEntries(OTHER, owner = OTHER)
        adapter.denyRecord = { true }

        val result = engine.syncLedger(OTHER, UID)

        assertTrue("expected Success, was $result", result is SyncResult.Success)
        assertEquals(1, (result as SyncResult.Success).quarantined)
        assertTrue(adapter.pushCalls.none { call -> call.any { it.collection == "ledgers" } })
        assertEquals("e3", quarantine.entries(OTHER).single().rowId)
        assertEquals(0, count("SELECT COUNT(*) FROM entries WHERE id IN ('e1', 'e2') AND dirty = 1"))
        assertEquals(0, count("SELECT dirty FROM ledgers WHERE id = '$OTHER'"))
    }

    @Test
    fun `shared ledger never self heals`() = runTest {
        insertLedger(SHARED, "SHARED", owner = UID)
        insertEntry(SHARED, "e1", dirty = 0)
        insertEntry(SHARED, "e3", dirty = 1)
        adapter.addLedger(RemoteLedger(id = SHARED, type = "SHARED", name = "Home", emoji = "🏠", ownerUid = UID, memberUids = listOf(UID)))
        adapter.denyRecord = { true }

        val result = engine.syncLedger(SHARED, UID)

        assertTrue("expected Success, was $result", result is SyncResult.Success)
        assertEquals(1, (result as SyncResult.Success).quarantined)
        assertTrue(adapter.pushCalls.none { call -> call.any { it.collection == "ledgers" } })
        assertEquals("e3", quarantine.entries(SHARED).single().rowId)
        assertEquals(0, count("SELECT dirty FROM entries WHERE id = 'e1'"))
        assertEquals(0, count("SELECT dirty FROM ledgers WHERE id = '$SHARED'"))
    }

    @Test
    fun `a clean device whose pull is denied re-uploads its personal ledger`() = runTest {
        cleanPersonalLedger()
        // Reads under a deleted ledger doc are denied; nothing on this device is dirty.
        adapter.denyPull = { id -> adapter.getRecord(id, "ledgers", id) == null }
        adapter.denyCall = { call -> deniedWithoutLedgerDoc(call, UID) }

        val result = engine.syncLedger(UID, UID)

        assertTrue("expected Success, was $result", result is SyncResult.Success)
        assertNotNull(adapter.getRecord(UID, "ledgers", UID))
        for (id in listOf("e1", "e2")) assertNotNull(id, adapter.getRecord(UID, "entries", id))
        assertEquals(0, engine.dirtyCount(UID))
        assertTrue(quarantine.entries(UID).isEmpty())
    }

    @Test
    fun `an invalid row on a healthy personal ledger does not re-upload`() = runTest {
        personalLedgerWithEntries(UID, owner = UID)
        sql.execSQL("INSERT INTO sync_state (ledger_id, collection, cursor_ms) VALUES (?, 'entries', 5000)", arrayOf<Any>(UID))
        adapter.invalidRecord = { it.id == "e3" }

        val result = engine.syncLedger(UID, UID)

        assertTrue("expected Success, was $result", result is SyncResult.Success)
        assertEquals(1, (result as SyncResult.Success).quarantined)
        assertTrue(adapter.pushCalls.none { call -> call.any { it.collection == "ledgers" } })
        val entry = quarantine.entries(UID).single()
        assertEquals("e3", entry.rowId)
        assertEquals(com.sparkwave.walletatease.core.sync.quarantine.QuarantineReason.INVALID, entry.reason)
        assertEquals(5000, count("SELECT cursor_ms FROM sync_state WHERE ledger_id = '$UID' AND collection = 'entries'"))
        assertEquals(0, count("SELECT COUNT(*) FROM entries WHERE id IN ('e1', 'e2') AND dirty = 1"))
    }

    @Test
    fun `a denied row on a healthy personal ledger does not re-upload`() = runTest {
        personalLedgerWithEntries(UID, owner = UID)
        sql.execSQL("INSERT INTO sync_state (ledger_id, collection, cursor_ms) VALUES (?, 'entries', 5000)", arrayOf<Any>(UID))
        // Only e3 is refused; the pull succeeds, so the ledger doc exists.
        adapter.denyRecord = { it.id == "e3" }

        val result = engine.syncLedger(UID, UID)

        assertTrue("expected Success, was $result", result is SyncResult.Success)
        assertEquals(1, (result as SyncResult.Success).quarantined)
        assertTrue(adapter.pushCalls.none { call -> call.any { it.collection == "ledgers" } })
        val entry = quarantine.entries(UID).single()
        assertEquals("e3", entry.rowId)
        assertEquals(com.sparkwave.walletatease.core.sync.quarantine.QuarantineReason.PERMISSION_DENIED, entry.reason)
        assertEquals(5000, count("SELECT cursor_ms FROM sync_state WHERE ledger_id = '$UID' AND collection = 'entries'"))
        assertEquals(0, count("SELECT COUNT(*) FROM entries WHERE id IN ('e1', 'e2') AND dirty = 1"))
    }

    @Test
    fun `a denied push of the personal ledger doc re-uploads the ledger`() = runTest {
        personalLedgerWithEntries(UID, owner = UID)
        sql.execSQL("UPDATE ledgers SET dirty = 1 WHERE id = ?", arrayOf<Any>(UID))
        // The pull succeeds, but the ledger doc write is refused (batch, then on its own).
        var ledgerChecks = 0
        adapter.denyRecord = { it.collection == "ledgers" && ledgerChecks++ < 2 }

        val result = engine.syncLedger(UID, UID)

        assertTrue("expected Success, was $result", result is SyncResult.Success)
        val reupload = adapter.pushCalls.last()
        assertEquals("ledgers", reupload.first().collection)
        assertEquals(4, reupload.size)
        assertNotNull(adapter.getRecord(UID, "ledgers", UID))
        assertTrue(quarantine.entries(UID).isEmpty())
        assertEquals(0, engine.dirtyCount(UID))
    }

    @Test
    fun `a self heal cut short by the network can run again`() = runTest {
        cleanPersonalLedger()
        adapter.denyPull = { id -> adapter.getRecord(id, "ledgers", id) == null }
        adapter.denyCall = { call -> deniedWithoutLedgerDoc(call, UID) }
        adapter.networkFailAfterPushes = 0

        val cutShort = engine.syncLedger(UID, UID)

        assertTrue("expected NetworkUnavailable, was $cutShort", cutShort is SyncResult.NetworkUnavailable)
        assertEquals(null, adapter.getRecord(UID, "ledgers", UID))

        // Clean again, so only a fresh self-heal (guard still unused) can bring the doc back.
        sql.execSQL("UPDATE ledgers SET dirty = 0")
        sql.execSQL("UPDATE entries SET dirty = 0")
        adapter.networkFailAfterPushes = -1
        val healed = engine.syncLedger(UID, UID)

        assertTrue("expected Success, was $healed", healed is SyncResult.Success)
        assertEquals(2, adapter.pushCalls.count { call -> call.size > 1 && call.any { it.collection == "ledgers" } })
        assertNotNull(adapter.getRecord(UID, "ledgers", UID))
        assertNotNull(adapter.getRecord(UID, "entries", "e1"))
        assertEquals(0, engine.dirtyCount(UID))
    }

    @Test
    fun `personal ledger with the signed-in id but another owner is never re-uploaded`() = runTest {
        personalLedgerWithEntries(UID, owner = OTHER)
        adapter.denyRecord = { true }

        val result = engine.syncLedger(UID, UID)

        assertTrue("expected Success, was $result", result is SyncResult.Success)
        assertTrue(adapter.pushCalls.none { call -> call.any { it.collection == "ledgers" } })
        assertEquals("e3", quarantine.entries(UID).single().rowId)
        assertEquals(0, count("SELECT COUNT(*) FROM entries WHERE id IN ('e1', 'e2') AND dirty = 1"))
    }

    @Test
    fun `personal ledger owned by the signed-in user under another id is never re-uploaded`() = runTest {
        personalLedgerWithEntries(OTHER, owner = UID)
        adapter.denyRecord = { true }

        val result = engine.syncLedger(OTHER, UID)

        assertTrue("expected Success, was $result", result is SyncResult.Success)
        assertTrue(adapter.pushCalls.none { call -> call.any { it.collection == "ledgers" } })
        assertEquals("e3", quarantine.entries(OTHER).single().rowId)
        assertEquals(0, count("SELECT COUNT(*) FROM entries WHERE id IN ('e1', 'e2') AND dirty = 1"))
    }

    @Test
    fun `markLedgerForReupload marks every row dirty releases quarantine and resets cursors`() = runTest {
        personalLedgerWithEntries(UID, owner = UID)
        sql.execSQL("INSERT INTO sync_state (ledger_id, collection, cursor_ms) VALUES (?, 'entries', 5000)", arrayOf<Any>(UID))
        quarantine.put(
            com.sparkwave.walletatease.core.sync.quarantine.QuarantineEntry(
                UID, "entries", "e3", 1, com.sparkwave.walletatease.core.sync.quarantine.QuarantineReason.PERMISSION_DENIED, null, 1L
            )
        )

        engine.markLedgerForReupload(UID)

        assertEquals(4, engine.dirtyCount(UID))
        assertEquals(3, count("SELECT COUNT(*) FROM entries WHERE ledger_id = '$UID' AND local_rev = 2"))
        assertEquals(2, count("SELECT local_rev FROM ledgers WHERE id = '$UID'"))
        assertEquals(0, count("SELECT cursor_ms FROM sync_state WHERE ledger_id = '$UID' AND collection = 'entries'"))
        assertTrue(quarantine.entries(UID).isEmpty())
    }

    /** A personal ledger (clean row) with two clean entries and one dirty entry. */
    private fun personalLedgerWithEntries(id: String, owner: String) {
        insertLedger(id, "PERSONAL", owner)
        insertEntry(id, "e1", dirty = 0)
        insertEntry(id, "e2", dirty = 0)
        insertEntry(id, "e3", dirty = 1)
    }

    /** An own personal ledger with two clean entries and nothing dirty. */
    private fun cleanPersonalLedger() {
        insertLedger(UID, "PERSONAL", UID)
        insertEntry(UID, "e1", dirty = 0)
        insertEntry(UID, "e2", dirty = 0)
    }

    private fun deniedWithoutLedgerDoc(call: List<SyncRecord>, ledgerId: String): Boolean {
        val touchesRows = call.any { it.ledgerId == ledgerId && it.collection != "ledgers" }
        val docExists = adapter.getRecord(ledgerId, "ledgers", ledgerId) != null ||
            call.any { it.collection == "ledgers" && it.id == ledgerId }
        return touchesRows && !docExists
    }

    private fun insertLedger(id: String, type: String, owner: String) {
        sql.execSQL(
            "INSERT INTO ledgers (id, type, name, owner_uid, currency, created_at, updated_at, updated_by, dirty, local_rev) " +
                "VALUES (?, ?, 'Home', ?, 'USD', 1000, 1000, ?, 0, 1)",
            arrayOf<Any>(id, type, owner, owner)
        )
    }

    private fun insertEntry(ledgerId: String, id: String, dirty: Int) {
        sql.execSQL(
            "INSERT INTO entries (id, ledger_id, cents, category_id, note, description, date, income, " +
                "created_at, updated_at, updated_by, dirty, local_rev) " +
                "VALUES (?, ?, 1000, 'b_food', 'Lunch', '', '2026-12-01', 0, 1000, 1000, 'me', ?, 1)",
            arrayOf<Any>(id, ledgerId, dirty)
        )
    }

    private fun count(query: String): Int =
        sql.query(query).use { if (it.moveToFirst()) it.getInt(0) else -1 }

    private companion object {
        const val UID = "me-uid"
        const val OTHER = "other-uid"
        const val SHARED = "11111111-2222-3333-4444-555555555555"
    }
}
