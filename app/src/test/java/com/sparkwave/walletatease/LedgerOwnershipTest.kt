package com.sparkwave.walletatease

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sparkwave.walletatease.core.data.ActiveLedgerStore
import com.sparkwave.walletatease.core.data.LedgerOwnership
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Phase 5: Tests for personal ledger ID adoption.
 * Verifies that local-personal → uid migration is idempotent and correct.
 * Uses Robolectric + in-memory Room database to test SQL behavior.
 */
@RunWith(RobolectricTestRunner::class)
class LedgerOwnershipTest {

    private lateinit var database: ExpenseDatabase
    private lateinit var activeLedgerStore: ActiveLedgerStore
    private lateinit var ledgerOwnership: LedgerOwnership

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Create in-memory database
        database = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(ExpenseDatabase.callback())
            .build()

        activeLedgerStore = ActiveLedgerStore(context)
        ledgerOwnership = LedgerOwnership(database, activeLedgerStore)

        // Initialize with local-personal ledger
        seedLocalPersonalLedger()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun seedLocalPersonalLedger() {
        val db = database.openHelper.writableDatabase
        db.execSQL("""
            INSERT INTO ledgers (id, type, name, emoji, color, owner_uid, currency,
                                default_category_id, start_date, archived,
                                created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES ('local-personal', 'PERSONAL', 'Personal', '💰', 'blue', '', 'USD',
                    'b_other', '2024-01-01', 0,
                    1704067200000, 1704067200000, '', 0, 1, 0)
        """.trimIndent())

        // Add a category
        db.execSQL("""
            INSERT INTO categories (ledger_id, id, parent_id, name, icon, color, sort_order, hidden, builtin_key,
                                   created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES ('local-personal', 'cat-1', NULL, 'Food', '🍔', 'orange', 0, 0, NULL,
                    1704067200000, 1704067200000, '', 0, 1, 0)
        """.trimIndent())

        // Add an entry
        db.execSQL("""
            INSERT INTO entries (id, ledger_id, cents, category_id, note, description, date, income,
                                recurring_id, occurrence_date, paid_by_member_id, split_mode,
                                created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES ('entry-1', 'local-personal', 1000, 'cat-1', 'Lunch', '', '2024-01-15', 0,
                    NULL, NULL, NULL, 'NONE',
                    1704067200000, 1704067200000, '', 0, 1, 0)
        """.trimIndent())

        activeLedgerStore.selectLedger("local-personal")
    }

    @Test
    fun `adopt rekeys local-personal to uid across all tables`() = runTest {
        val testUid = "test-uid-123"

        // Execute adopt
        ledgerOwnership.adopt(testUid)

        // Verify ledgers table
        database.openHelper.readableDatabase.query(
            "SELECT id, owner_uid, dirty FROM ledgers WHERE id = ?",
            arrayOf(testUid)
        ).use { cursor ->
            assertTrue("Ledger with new uid should exist", cursor.moveToFirst())
            assertEquals(testUid, cursor.getString(0))
            assertEquals(testUid, cursor.getString(1)) // the personal ledger is owned by the adopting uid
            assertEquals(1, cursor.getInt(2)) // marked dirty
        }

        // Verify old local-personal is gone
        database.openHelper.readableDatabase.query(
            "SELECT COUNT(*) FROM ledgers WHERE id = ?",
            arrayOf("local-personal")
        ).use { cursor ->
            cursor.moveToFirst()
            assertEquals(0, cursor.getInt(0))
        }

        // Verify categories were updated
        database.openHelper.readableDatabase.query(
            "SELECT ledger_id, dirty FROM categories WHERE id = ?",
            arrayOf("cat-1")
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(testUid, cursor.getString(0))
            assertEquals(1, cursor.getInt(1)) // marked dirty
        }

        // Verify entries were updated
        database.openHelper.readableDatabase.query(
            "SELECT ledger_id, dirty FROM entries WHERE id = ?",
            arrayOf("entry-1")
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(testUid, cursor.getString(0))
            assertEquals(1, cursor.getInt(1)) // marked dirty
        }

        // Verify ActiveLedgerStore was updated
        assertEquals(testUid, activeLedgerStore.activeLedgerId.first())
    }

    @Test
    fun `adopt is idempotent when already adopted`() = runTest {
        val testUid = "test-uid-123"

        // First adoption
        ledgerOwnership.adopt(testUid)

        // Reset dirty flags to detect if second call modifies anything
        val db = database.openHelper.writableDatabase
        db.execSQL("UPDATE ledgers SET dirty = 0 WHERE id = ?", arrayOf(testUid))
        db.execSQL("UPDATE categories SET dirty = 0 WHERE ledger_id = ?", arrayOf(testUid))
        db.execSQL("UPDATE entries SET dirty = 0 WHERE ledger_id = ?", arrayOf(testUid))

        // Second adoption (should be no-op)
        ledgerOwnership.adopt(testUid)

        // Verify dirty flags are still 0 (no SQL was executed)
        database.openHelper.readableDatabase.query(
            "SELECT dirty FROM ledgers WHERE id = ?",
            arrayOf(testUid)
        ).use { cursor ->
            cursor.moveToFirst()
            assertEquals("Should not re-dirty after idempotent adopt", 0, cursor.getInt(0))
        }
    }

    @Test
    fun `adopt rekeys local-personal even when different ledger is active`() = runTest {
        // Switch to a shared ledger
        val sharedLedgerId = "shared-ledger-uuid"
        val testUid = "test-uid-123"
        val db = database.openHelper.writableDatabase
        db.execSQL("""
            INSERT INTO ledgers (id, type, name, emoji, color, owner_uid, currency,
                                default_category_id, start_date, archived,
                                created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES (?, 'SHARED', 'Family', '👪', 'green', 'owner-uid', 'USD',
                    'b_other', '2024-01-01', 0,
                    1704067200000, 1704067200000, 'owner-uid', 0, 0, 0)
        """.trimIndent(), arrayOf(sharedLedgerId))

        activeLedgerStore.selectLedger(sharedLedgerId)

        // Adopt should re-key local-personal to uid even though a different ledger is active
        ledgerOwnership.adopt(testUid)

        // Verify local-personal was re-keyed to new uid
        database.openHelper.readableDatabase.query(
            "SELECT COUNT(*) FROM ledgers WHERE id = ?",
            arrayOf(testUid)
        ).use { cursor ->
            cursor.moveToFirst()
            assertEquals("Personal ledger should be re-keyed", 1, cursor.getInt(0))
        }

        // Verify old local-personal no longer exists
        database.openHelper.readableDatabase.query(
            "SELECT COUNT(*) FROM ledgers WHERE id = ?",
            arrayOf("local-personal")
        ).use { cursor ->
            cursor.moveToFirst()
            assertEquals("Old local-personal should be gone", 0, cursor.getInt(0))
        }

        // Verify active ledger stayed on shared ledger (not switched)
        assertEquals("Active ledger should remain on shared ledger", sharedLedgerId, activeLedgerStore.activeLedgerId.first())
    }

    @Test
    fun `adopt does nothing when local-personal does not exist`() = runTest {
        // Delete local-personal
        val db = database.openHelper.writableDatabase
        db.execSQL("DELETE FROM ledgers WHERE id = ?", arrayOf("local-personal"))
        db.execSQL("DELETE FROM categories WHERE ledger_id = ?", arrayOf("local-personal"))
        db.execSQL("DELETE FROM entries WHERE ledger_id = ?", arrayOf("local-personal"))

        activeLedgerStore.selectLedger("local-personal")

        // Try to adopt (should not crash, should do nothing)
        ledgerOwnership.adopt("test-uid-123")

        // Verify no ledger with test-uid exists
        database.openHelper.readableDatabase.query(
            "SELECT COUNT(*) FROM ledgers WHERE id = ?",
            arrayOf("test-uid-123")
        ).use { cursor ->
            cursor.moveToFirst()
            assertEquals(0, cursor.getInt(0))
        }
    }

    @Test
    fun `rebind rekeys old uid to new uid and marks dirty`() = runTest {
        val oldUid = "old-uid-456"
        val newUid = "new-uid-789"

        // First adopt to old uid
        ledgerOwnership.adopt(oldUid)

        // Reset dirty flags
        val db = database.openHelper.writableDatabase
        db.execSQL("UPDATE ledgers SET dirty = 0 WHERE id = ?", arrayOf(oldUid))
        db.execSQL("UPDATE categories SET dirty = 0 WHERE ledger_id = ?", arrayOf(oldUid))
        db.execSQL("UPDATE entries SET dirty = 0 WHERE ledger_id = ?", arrayOf(oldUid))

        // Rebind to new uid
        ledgerOwnership.rebind(oldUid, newUid)

        // Verify ledger re-keyed to new uid
        database.openHelper.readableDatabase.query(
            "SELECT id, dirty FROM ledgers WHERE id = ?",
            arrayOf(newUid)
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(newUid, cursor.getString(0))
            assertEquals(1, cursor.getInt(1)) // marked dirty for re-upload
        }

        // Verify old uid is gone
        database.openHelper.readableDatabase.query(
            "SELECT COUNT(*) FROM ledgers WHERE id = ?",
            arrayOf(oldUid)
        ).use { cursor ->
            cursor.moveToFirst()
            assertEquals(0, cursor.getInt(0))
        }

        // Verify categories re-keyed
        database.openHelper.readableDatabase.query(
            "SELECT ledger_id, dirty FROM categories WHERE id = ?",
            arrayOf("cat-1")
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(newUid, cursor.getString(0))
            assertEquals(1, cursor.getInt(1))
        }

        // Verify ActiveLedgerStore updated
        assertEquals(newUid, activeLedgerStore.activeLedgerId.first())
    }

    @Test
    fun `after a rebind the next sync pushes the personal ledger doc under the new uid`() = runTest {
        val oldUid = "old-uid-456"
        val newUid = "new-uid-789"
        ledgerOwnership.adopt(oldUid)
        val db = database.openHelper.writableDatabase
        // Rows last written by the old account, already synced.
        for (table in listOf("categories", "entries")) {
            db.execSQL("UPDATE $table SET updated_by = ?, dirty = 0 WHERE ledger_id = ?", arrayOf(oldUid, oldUid))
        }
        db.execSQL("UPDATE ledgers SET updated_by = ?, dirty = 0 WHERE id = ?", arrayOf(oldUid, oldUid))

        ledgerOwnership.rebind(oldUid, newUid)
        val adapter = com.sparkwave.walletatease.core.sync.fake.FakeSyncAdapter()
        val engine = com.sparkwave.walletatease.core.sync.SyncEngine(
            database, adapter, com.sparkwave.walletatease.core.sync.quarantine.SyncQuarantineStore(database)
        )
        val result = engine.syncLedger(newUid, newUid)

        assertTrue("expected Success, was $result", result is com.sparkwave.walletatease.core.sync.SyncResult.Success)
        val ledgerPush = adapter.pushCalls.flatten().filter { it.collection == "ledgers" }
        assertEquals(listOf(newUid), ledgerPush.map { it.id })
        assertEquals(ledgerPush.first(), adapter.pushCalls.first().first())
        assertNotNull(adapter.getRecord(newUid, "ledgers", newUid))
        assertEquals(0, engine.dirtyCount(newUid))
    }

    @Test
    fun `rebind deletes the ledger's quarantine entries`() = runTest {
        val oldUid = "old-uid-456"
        val newUid = "new-uid-789"
        ledgerOwnership.adopt(oldUid)
        val quarantine = com.sparkwave.walletatease.core.sync.quarantine.SyncQuarantineStore(database)
        for ((collection, rowId) in listOf("ledgers" to oldUid, "entries" to "entry-1")) {
            quarantine.put(
                com.sparkwave.walletatease.core.sync.quarantine.QuarantineEntry(
                    oldUid, collection, rowId, 1,
                    com.sparkwave.walletatease.core.sync.quarantine.QuarantineReason.PERMISSION_DENIED, null, 1L
                )
            )
        }

        ledgerOwnership.rebind(oldUid, newUid)

        assertTrue(quarantine.entries(oldUid).isEmpty())
        assertTrue(quarantine.entries(newUid).isEmpty())
    }

    @Test
    fun `rebind does nothing when active ledger is not the old uid`() = runTest {
        val oldUid = "old-uid-456"
        val newUid = "new-uid-789"

        // Set active to something other than oldUid
        activeLedgerStore.selectLedger("local-personal")

        // Try rebind
        ledgerOwnership.rebind(oldUid, newUid)

        // Verify local-personal unchanged
        database.openHelper.readableDatabase.query(
            "SELECT COUNT(*) FROM ledgers WHERE id = ?",
            arrayOf("local-personal")
        ).use { cursor ->
            cursor.moveToFirst()
            assertEquals(1, cursor.getInt(0))
        }

        // Verify no ledger with new uid created
        database.openHelper.readableDatabase.query(
            "SELECT COUNT(*) FROM ledgers WHERE id = ?",
            arrayOf(newUid)
        ).use { cursor ->
            cursor.moveToFirst()
            assertEquals(0, cursor.getInt(0))
        }
    }

    @Test
    fun `rebind does nothing when oldUid equals newUid`() = runTest {
        val uid = "same-uid"

        ledgerOwnership.adopt(uid)

        // Reset dirty
        val db = database.openHelper.writableDatabase
        db.execSQL("UPDATE ledgers SET dirty = 0 WHERE id = ?", arrayOf(uid))

        // Rebind to same uid
        ledgerOwnership.rebind(uid, uid)

        // Verify no change (dirty still 0)
        database.openHelper.readableDatabase.query(
            "SELECT dirty FROM ledgers WHERE id = ?",
            arrayOf(uid)
        ).use { cursor ->
            cursor.moveToFirst()
            assertEquals(0, cursor.getInt(0))
        }
    }

    @Test
    fun `adoption updates all synced tables`() = runTest {
        val testUid = "test-uid-123"
        val db = database.openHelper.writableDatabase

        // Add data to all synced tables
        db.execSQL("""
            INSERT INTO ledger_members (ledger_id, id, uid, email_lower, display_name, role, status,
                                        created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES ('local-personal', 'member-1', 'test-uid', 'test@example.com', 'Test', 'OWNER', 'ACTIVE',
                    1704067200000, 1704067200000, 'test-uid', 0, 1, 0)
        """.trimIndent())

        db.execSQL("""
            INSERT INTO recurring (id, ledger_id, cents, category_id, note, start_date, frequency, active,
                                  end_date, income, effective_on,
                                  created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES ('rule-1', 'local-personal', 5000, 'cat-1', 'Salary', '2024-01-01', 'MONTHLY', 1,
                    NULL, 1, NULL,
                    1704067200000, 1704067200000, '', 0, 1, 0)
        """.trimIndent())

        db.execSQL("""
            INSERT INTO budgets (ledger_id, category_id, cents,
                                created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES ('local-personal', 'cat-1', 10000,
                    1704067200000, 1704067200000, '', 0, 1, 0)
        """.trimIndent())

        db.execSQL("""
            INSERT INTO settlements (id, ledger_id, from_member_id, to_member_id, cents, date, note,
                                    created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES ('settle-1', 'local-personal', 'member-1', 'member-2', 2000, '2024-01-20', 'Split',
                    1704067200000, 1704067200000, '', 0, 1, 0)
        """.trimIndent())

        // Adopt
        ledgerOwnership.adopt(testUid)

        // Verify all tables updated
        val tables = listOf(
            "ledgers" to "id",
            "ledger_members" to "ledger_id",
            "categories" to "ledger_id",
            "entries" to "ledger_id",
            "recurring" to "ledger_id",
            "budgets" to "ledger_id",
            "settlements" to "ledger_id"
        )

        for ((table, column) in tables) {
            database.openHelper.readableDatabase.query(
                "SELECT COUNT(*) FROM $table WHERE $column = ?",
                arrayOf(testUid)
            ).use { cursor ->
                cursor.moveToFirst()
                val count = cursor.getInt(0)
                assertTrue("Table $table should have rows with new uid", count > 0)
            }

            // Verify no rows with local-personal remain
            database.openHelper.readableDatabase.query(
                "SELECT COUNT(*) FROM $table WHERE $column = ?",
                arrayOf("local-personal")
            ).use { cursor ->
                cursor.moveToFirst()
                assertEquals("Table $table should have no local-personal rows", 0, cursor.getInt(0))
            }
        }
    }

    @Test
    fun `adopt with empty uid does nothing`() = runTest {
        ledgerOwnership.adopt("")

        // Verify local-personal still exists
        database.openHelper.readableDatabase.query(
            "SELECT COUNT(*) FROM ledgers WHERE id = ?",
            arrayOf("local-personal")
        ).use { cursor ->
            cursor.moveToFirst()
            assertEquals(1, cursor.getInt(0))
        }
    }

    @Test
    fun `rebind with empty uids does nothing`() = runTest {
        ledgerOwnership.rebind("", "new-uid")
        ledgerOwnership.rebind("old-uid", "")
        ledgerOwnership.rebind("", "")

        // Verify local-personal unchanged
        database.openHelper.readableDatabase.query(
            "SELECT COUNT(*) FROM ledgers WHERE id = ?",
            arrayOf("local-personal")
        ).use { cursor ->
            cursor.moveToFirst()
            assertEquals(1, cursor.getInt(0))
        }
    }
}
