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
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineReason
import com.sparkwave.walletatease.core.sync.quarantine.SyncQuarantineStore
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Push phase: chunks, one-by-one fallback on a denied chunk, quarantine, owner and viewer checks,
 * and the pull that always runs after the push phase.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SyncEnginePushTest {
    private lateinit var db: ExpenseDatabase
    private lateinit var adapter: FakeSyncAdapter
    private lateinit var quarantine: SyncQuarantineStore
    private lateinit var engine: SyncEngine

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java).allowMainThreadQueries().build()
        adapter = FakeSyncAdapter()
        // The user is a member, so the membership check after a denial keeps the ledger.
        adapter.addLedger(RemoteLedger(LEDGER, "SHARED", "Home", "🏠", "me", listOf("me")))
        quarantine = SyncQuarantineStore(db)
        engine = SyncEngine(db, adapter, quarantine)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `denied row is quarantined and the other rows are pushed`() = runTest {
        val sql = ledgerWithThreeEntries()
        adapter.denyRecord = { it.id == "e2" }

        val result = engine.syncLedger(LEDGER)

        assertTrue("expected Success, was $result", result is SyncResult.Success)
        assertEquals(1, (result as SyncResult.Success).quarantined)
        assertEquals(0, dirty(sql, "e1"))
        assertEquals(0, dirty(sql, "e3"))
        assertEquals(1, dirty(sql, "e2"))
        val entry = quarantine.entries(LEDGER).single()
        assertEquals("entries", entry.collection)
        assertEquals("e2", entry.rowId)
        assertEquals(1L, entry.localRev)
        assertEquals(QuarantineReason.PERMISSION_DENIED, entry.reason)
        assertTrue(adapter.getRecord(LEDGER, "entries", "e1") != null)
        assertTrue(adapter.getRecord(LEDGER, "entries", "e2") == null)
    }

    @Test
    fun `invalid row is quarantined as INVALID`() = runTest {
        val sql = ledgerWithThreeEntries()
        adapter.invalidRecord = { it.id == "e3" }

        val result = engine.syncLedger(LEDGER)

        assertEquals(1, (result as SyncResult.Success).quarantined)
        assertEquals(1, dirty(sql, "e3"))
        assertEquals(0, dirty(sql, "e1"))
        assertEquals(0, dirty(sql, "e2"))
        val entry = quarantine.entries(LEDGER).single()
        assertEquals("e3", entry.rowId)
        assertEquals(QuarantineReason.INVALID, entry.reason)
    }

    @Test
    fun `quarantined row is skipped while local_rev unchanged`() = runTest {
        ledgerWithThreeEntries()
        adapter.denyRecord = { it.id == "e2" }
        engine.syncLedger(LEDGER)
        val before = adapter.pushCalls.size

        val result = engine.syncLedger(LEDGER)

        assertTrue(result is SyncResult.Success)
        assertEquals(0, (result as SyncResult.Success).quarantined)
        assertTrue(adapter.pushCalls.drop(before).none { call -> call.any { it.id == "e2" } })
        assertEquals(1, quarantine.count())
    }

    @Test
    fun `edited quarantined row is pushed again`() = runTest {
        val sql = ledgerWithThreeEntries()
        adapter.denyRecord = { it.id == "e2" }
        engine.syncLedger(LEDGER)
        assertEquals(1, quarantine.count())

        sql.execSQL("UPDATE entries SET local_rev = 2, note = 'Edited' WHERE id = 'e2'")
        adapter.denyRecord = { false }
        val result = engine.syncLedger(LEDGER)

        assertTrue(result is SyncResult.Success)
        assertEquals(0, dirty(sql, "e2"))
        assertEquals(0, quarantine.count())
        assertTrue(adapter.getRecord(LEDGER, "entries", "e2") != null)
    }

    @Test
    fun `network failure during fallback leaves rows dirty and unquarantined`() = runTest {
        val sql = ledgerWithThreeEntries()
        adapter.denyRecord = { it.id == "e1" }
        adapter.networkFailAfterPushes = 1

        engine.syncLedger(LEDGER)

        // e1: a real single-row denial. e2: accepted (the one allowed push). e3: hit the network failure.
        assertEquals(1, dirty(sql, "e1"))
        assertEquals(0, dirty(sql, "e2"))
        assertEquals(1, dirty(sql, "e3"))
        val entries = quarantine.entries(LEDGER)
        assertEquals(listOf("e1"), entries.map { it.rowId })
        assertFalse(quarantine.isQuarantined(LEDGER, "entries", "e3", 1))
    }

    @Test
    fun `pull runs after a denial`() = runTest {
        val sql = ledgerWithThreeEntries()
        // Another device pushes an entry to the server first.
        val otherDb = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), ExpenseDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val otherSql = otherDb.openHelper.writableDatabase
            insertLedger(otherSql, LEDGER, "SHARED", owner = "me", dirty = 0)
            insertEntry(otherSql, "remote1", rev = 1)
            val other = SyncEngine(otherDb, adapter, SyncQuarantineStore(otherDb))
            assertTrue(other.syncLedger(LEDGER) is SyncResult.Success)
        } finally {
            otherDb.close()
        }
        adapter.denyRecord = { it.id == "e2" }

        val result = engine.syncLedger(LEDGER)

        assertTrue(result is SyncResult.Success)
        assertTrue((result as SyncResult.Success).pulled > 0)
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM entries WHERE id = 'remote1'"))
    }

    @Test
    fun `chunk partial success marks committed chunk clean`() = runTest {
        val sql = db.openHelper.writableDatabase
        insertLedger(sql, LEDGER, "SHARED", owner = "me", dirty = 0)
        db.runInTransaction {
            for (i in 1..501) insertEntry(sql, entryId(i), rev = 1)
        }
        adapter.denyRecord = { it.id == entryId(501) }

        val result = engine.syncLedger(LEDGER)

        assertEquals(SyncEngine.PUSH_CHUNK, adapter.pushCalls.first().size)
        assertTrue(adapter.pushCalls.all { it.size <= SyncEngine.PUSH_CHUNK })
        assertEquals(1, (result as SyncResult.Success).quarantined)
        assertEquals(500, count(sql, "SELECT COUNT(*) FROM entries WHERE dirty = 0"))
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM entries WHERE dirty = 1 AND id = '${entryId(501)}'"))
        assertEquals(entryId(501), quarantine.entries(LEDGER).single().rowId)
    }

    @Test
    fun `ledger row not owned by current uid is not pushed`() = runTest {
        val sql = db.openHelper.writableDatabase
        // updated_by matches owner_uid, so LedgersTable's own check would push it: the uid check must stop it.
        insertLedger(sql, LEDGER, "SHARED", owner = "debug-owner", dirty = 1, updatedBy = "debug-owner")
        insertEntry(sql, "e1", rev = 1)

        val result = engine.syncLedger(LEDGER, currentUid = "me")

        assertTrue(result is SyncResult.Success)
        assertEquals(0, count(sql, "SELECT COUNT(*) FROM ledgers WHERE id = '$LEDGER' AND dirty = 1"))
        assertTrue(adapter.pushCalls.none { call -> call.any { it.collection == "ledgers" } })
        assertEquals(0, dirty(sql, "e1"))
        assertEquals(0, quarantine.count())
    }

    @Test
    fun `viewer rows are quarantined as VIEWER and nothing is pushed`() = runTest {
        val sql = ledgerWithThreeEntries(owner = "owner")
        sql.execSQL(
            "INSERT INTO ledger_members (ledger_id, id, uid, display_name, role, status, dirty) " +
                "VALUES (?, 'm-me', 'me', 'Me', 'VIEWER', 'ACTIVE', 0)",
            arrayOf<Any>(LEDGER)
        )

        val result = engine.syncLedger(LEDGER, currentUid = "me")

        assertTrue("expected Success, was $result", result is SyncResult.Success)
        assertEquals(3, (result as SyncResult.Success).quarantined)
        assertTrue(adapter.pushCalls.isEmpty())
        assertEquals(3, count(sql, "SELECT COUNT(*) FROM entries WHERE dirty = 1"))
        val entries = quarantine.entries(LEDGER)
        assertEquals(setOf("e1", "e2", "e3"), entries.map { it.rowId }.toSet())
        assertTrue(entries.all { it.reason == QuarantineReason.VIEWER })
    }

    private fun ledgerWithThreeEntries(owner: String = "me"): SupportSQLiteDatabase {
        val sql = db.openHelper.writableDatabase
        insertLedger(sql, LEDGER, "SHARED", owner = owner, dirty = 0)
        insertEntry(sql, "e1", rev = 1)
        insertEntry(sql, "e2", rev = 1)
        insertEntry(sql, "e3", rev = 1)
        return sql
    }

    private fun insertLedger(
        sql: SupportSQLiteDatabase,
        id: String,
        type: String,
        owner: String,
        dirty: Int,
        updatedBy: String = owner
    ) {
        sql.execSQL(
            "INSERT INTO ledgers (id, type, name, owner_uid, currency, created_at, updated_at, updated_by, dirty, local_rev) " +
                "VALUES (?, ?, 'Home', ?, 'USD', 1000, 1000, ?, ?, 1)",
            arrayOf<Any>(id, type, owner, updatedBy, dirty)
        )
    }

    private fun insertEntry(sql: SupportSQLiteDatabase, id: String, rev: Long) {
        sql.execSQL(
            "INSERT INTO entries (id, ledger_id, cents, category_id, note, description, date, income, " +
                "created_at, updated_at, updated_by, dirty, local_rev) " +
                "VALUES (?, ?, 1000, 'b_food', 'Lunch', '', '2026-12-01', 0, 1000, 1000, 'me', 1, ?)",
            arrayOf<Any>(id, LEDGER, rev)
        )
    }

    private fun dirty(sql: SupportSQLiteDatabase, entryId: String): Int =
        count(sql, "SELECT dirty FROM entries WHERE id = '$entryId'")

    private fun count(sql: SupportSQLiteDatabase, query: String): Int =
        sql.query(query).use { if (it.moveToFirst()) it.getInt(0) else -1 }

    private fun entryId(i: Int) = "e%04d".format(i)

    private companion object {
        const val LEDGER = "11111111-2222-3333-4444-555555555555"
    }
}
