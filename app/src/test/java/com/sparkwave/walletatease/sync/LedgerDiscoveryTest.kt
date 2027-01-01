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
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Discovery of remote ledgers missing locally, and the rule that a shared ledger is only
 * removed after a successful membership query that leaves it out.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LedgerDiscoveryTest {
    private lateinit var ownerDb: ExpenseDatabase
    private lateinit var inviteeDb: ExpenseDatabase
    private lateinit var adapter: FakeSyncAdapter
    private lateinit var owner: SyncEngine
    private lateinit var invitee: SyncEngine

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ownerDb = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java).allowMainThreadQueries().build()
        inviteeDb = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java).allowMainThreadQueries().build()
        adapter = FakeSyncAdapter()
        owner = SyncEngine(ownerDb, adapter, SyncQuarantineStore(ownerDb))
        invitee = SyncEngine(inviteeDb, adapter, SyncQuarantineStore(inviteeDb))
    }

    @After
    fun teardown() {
        ownerDb.close()
        inviteeDb.close()
    }

    @Test
    fun `discovery seeds a remote shared ledger and the pull fills it`() = runTest {
        val ownerSql = ownerDb.openHelper.writableDatabase
        insertLedger(ownerSql, SHARED_ID, "SHARED", "Home", dirty = 1, updatedAt = 1000)
        ownerSql.execSQL("""
            INSERT INTO entries (id, ledger_id, cents, category_id, note, description, date, income,
                                 created_at, updated_at, updated_by, dirty)
            VALUES ('entry1', '$SHARED_ID', 1500, 'b_food', 'Dinner', '', '2026-12-01', 0, 1000, 1000, 'owner', 1)
        """.trimIndent())
        assertTrue(owner.syncLedger(SHARED_ID) is SyncResult.Success)
        adapter.addLedger(remote(SHARED_ID, "SHARED", "Home"))

        val seeded = mutableListOf<RemoteLedger>()
        val ids = invitee.discoverRemoteLedgers { ledger ->
            seeded += ledger
            insertLedger(inviteeDb.openHelper.writableDatabase, ledger.id, ledger.type, ledger.name, dirty = 0, updatedAt = 0)
        }

        assertEquals(listOf(SHARED_ID), ids)
        assertEquals("owner", seeded.single().ownerUid)
        assertTrue(invitee.syncLedger(SHARED_ID) is SyncResult.Success)
        val sql = inviteeDb.openHelper.readableDatabase
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM entries WHERE ledger_id = '$SHARED_ID' AND id = 'entry1'"))
        // Nothing was dirty on the invitee side, so it never pushed the owner's ledger doc.
        assertEquals(0, count(sql, "SELECT COUNT(*) FROM ledgers WHERE id = '$SHARED_ID' AND dirty = 1"))
    }

    @Test
    fun `discovery skips ledgers already on the device and personal ledgers`() = runTest {
        insertLedger(inviteeDb.openHelper.writableDatabase, SHARED_ID, "SHARED", "Home", dirty = 0, updatedAt = 1000)
        adapter.addLedger(remote(SHARED_ID, "SHARED", "Home"))
        adapter.addLedger(remote("someone-uid", "PERSONAL", "Personal"))
        adapter.addLedger(remote(TRIP_ID, "TRIP", "Goa"))

        val seeded = mutableListOf<String>()
        val ids = invitee.discoverRemoteLedgers { seeded += it.id }

        assertEquals(listOf(TRIP_ID), ids)
        assertEquals(listOf(TRIP_ID), seeded)
    }

    @Test
    fun `discovery throws when the membership query fails`() = runTest {
        adapter.addLedger(remote(TRIP_ID, "TRIP", "Goa"))
        adapter.ledgersShouldFail = true
        var seeded = false

        try {
            invitee.discoverRemoteLedgers { seeded = true }
            fail("A failed membership query must not read as an empty list")
        } catch (expected: Exception) {
            // expected
        }
        assertTrue(!seeded)
    }

    @Test
    fun `a denied pull keeps the shared ledger when the membership query fails`() = runTest {
        val sql = syncedSharedLedger()
        adapter.pullPermissionDenied = true
        adapter.ledgersShouldFail = true

        val result = invitee.syncLedger(SHARED_ID)

        assertTrue(result is SyncResult.Error)
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM ledgers WHERE id = '$SHARED_ID'"))
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM entries WHERE ledger_id = '$SHARED_ID'"))
    }

    @Test
    fun `a denied pull keeps the shared ledger while the membership query still lists it`() = runTest {
        val sql = syncedSharedLedger()
        adapter.addLedger(remote(SHARED_ID, "SHARED", "Home"))
        adapter.pullPermissionDenied = true

        val result = invitee.syncLedger(SHARED_ID)

        assertTrue(result is SyncResult.Error)
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM ledgers WHERE id = '$SHARED_ID'"))
    }

    @Test
    fun `a denied pull removes the shared ledger once a successful query leaves it out`() = runTest {
        val sql = syncedSharedLedger()
        adapter.pullPermissionDenied = true

        val result = invitee.syncLedger(SHARED_ID)

        assertEquals(SyncResult.RemovedFromLedger(SHARED_ID), result)
        assertEquals(0, count(sql, "SELECT COUNT(*) FROM ledgers WHERE id = '$SHARED_ID'"))
        assertEquals(0, count(sql, "SELECT COUNT(*) FROM entries WHERE ledger_id = '$SHARED_ID'"))
    }

    @Test
    fun `a denied pull keeps a shared ledger that has unpushed entries`() = runTest {
        val sql = syncedSharedLedger()
        sql.execSQL("UPDATE entries SET dirty = 1 WHERE id = 'entry2'")
        adapter.pushPermissionDenied = true
        adapter.pullPermissionDenied = true

        // The membership query succeeds and leaves the ledger out, which alone would remove it.
        val result = invitee.syncLedger(SHARED_ID)

        // The unpushed entry is kept and waits in the quarantine as REMOVED, instead of an error loop.
        assertEquals(SyncResult.RemovedWithUnsyncedChanges(SHARED_ID, unsynced = 1), result)
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM ledgers WHERE id = '$SHARED_ID'"))
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM entries WHERE id = 'entry2' AND dirty = 1"))
        val entry = SyncQuarantineStore(inviteeDb).entries(SHARED_ID).single()
        assertEquals("entry2", entry.rowId)
        assertEquals(QuarantineReason.REMOVED, entry.reason)
    }

    @Test
    fun `a denied pull keeps a shared ledger whose own row is dirty`() = runTest {
        val sql = syncedSharedLedger()
        sql.execSQL("UPDATE ledgers SET dirty = 1 WHERE id = '$SHARED_ID'")
        adapter.pushPermissionDenied = true
        adapter.pullPermissionDenied = true

        val result = invitee.syncLedger(SHARED_ID)

        assertEquals(SyncResult.RemovedWithUnsyncedChanges(SHARED_ID, unsynced = 1), result)
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM ledgers WHERE id = '$SHARED_ID'"))
        val entry = SyncQuarantineStore(inviteeDb).entries(SHARED_ID).single()
        assertEquals("ledgers", entry.collection)
        assertEquals(QuarantineReason.REMOVED, entry.reason)
    }

    @Test
    fun `a denied pull never removes the personal ledger`() = runTest {
        val sql = inviteeDb.openHelper.writableDatabase
        insertLedger(sql, "me-uid", "PERSONAL", "Personal", dirty = 0, updatedAt = 1000)
        assertTrue(invitee.syncLedger("me-uid") is SyncResult.Success)
        adapter.pullPermissionDenied = true

        val result = invitee.syncLedger("me-uid")

        assertTrue(result is SyncResult.Error)
        assertEquals(1, count(sql, "SELECT COUNT(*) FROM ledgers WHERE id = 'me-uid'"))
    }

    /** A shared ledger with one entry that has synced successfully once. */
    private suspend fun syncedSharedLedger(): SupportSQLiteDatabase {
        val sql = inviteeDb.openHelper.writableDatabase
        insertLedger(sql, SHARED_ID, "SHARED", "Home", dirty = 0, updatedAt = 1000)
        sql.execSQL("""
            INSERT INTO entries (id, ledger_id, cents, category_id, note, description, date, income,
                                 created_at, updated_at, updated_by, dirty)
            VALUES ('entry2', '$SHARED_ID', 900, 'b_food', 'Lunch', '', '2026-12-02', 0, 1000, 1000, 'invitee', 0)
        """.trimIndent())
        assertTrue(invitee.syncLedger(SHARED_ID) is SyncResult.Success)
        return sql
    }

    private fun insertLedger(db: SupportSQLiteDatabase, id: String, type: String, name: String, dirty: Int, updatedAt: Long) {
        db.execSQL(
            "INSERT INTO ledgers (id, type, name, owner_uid, currency, created_at, updated_at, updated_by, dirty) " +
                "VALUES (?, ?, ?, 'owner', 'USD', 1000, ?, 'owner', ?)",
            arrayOf<Any>(id, type, name, updatedAt, dirty)
        )
    }

    private fun count(db: SupportSQLiteDatabase, sql: String): Int =
        db.query(sql).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    private fun remote(id: String, type: String, name: String) =
        RemoteLedger(id = id, type = type, name = name, emoji = "🏠", ownerUid = "owner", memberUids = listOf("owner", "invitee"))

    private companion object {
        const val SHARED_ID = "11111111-2222-3333-4444-555555555555"
        const val TRIP_ID = "66666666-7777-8888-9999-000000000000"
    }
}
