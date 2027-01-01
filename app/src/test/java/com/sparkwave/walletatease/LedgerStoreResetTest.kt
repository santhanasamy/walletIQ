package com.sparkwave.walletatease

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.data.database.LedgerStore
import com.sparkwave.walletatease.core.datareset.PersonScope
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tests for [LedgerStore] reset methods: [LedgerStore.tombstoneTransactions], [LedgerStore.emptyLedger],
 * [LedgerStore.countSoftReset]. Uses Robolectric + in-memory Room database to test SQL behavior.
 */
@RunWith(RobolectricTestRunner::class)
class LedgerStoreResetTest {

    private lateinit var database: ExpenseDatabase
    private lateinit var store: LedgerStore

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Create in-memory database
        database = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(ExpenseDatabase.callback())
            .build()

        // Create mocked dependencies
        val activeLedgerStore = mockk<com.sparkwave.walletatease.core.data.ActiveLedgerStore> {
            every { activeLedgerId } returns MutableStateFlow("local-personal")
        }
        val authenticator = mockk<com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator>(relaxed = true) {
            every { currentUid() } returns "test-uid"
        }

        store = LedgerStore(database, activeLedgerStore, authenticator)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun tombstoneTransactions_tripPaidBy_everyone() {
        // Seed a trip with 3 entries, 2 settlements
        val tripId = "trip-1"
        seedTrip(tripId, memberCount = 2)
        seedEntry(tripId, "e1", paidBy = "m1")
        seedEntry(tripId, "e2", paidBy = "m2")
        seedEntry(tripId, "e3", paidBy = "m1")
        seedSettlement(tripId, "s1", fromMember = "m1", toMember = "m2")
        seedSettlement(tripId, "s2", fromMember = "m2", toMember = "m1")

        // Count before
        val (entryCount, settlementCount) = store.countSoftReset(tripId, PersonScope.EVERYONE, emptySet(), emptySet())
        assertEquals(3, entryCount)
        assertEquals(2, settlementCount)

        // Tombstone everyone
        val (deleted, settlementsDeleted) = store.tombstoneTransactions(tripId, PersonScope.EVERYONE, emptySet(), emptySet())
        assertEquals(3, deleted)
        assertEquals(2, settlementsDeleted)

        // Verify tombstone columns set
        database.openHelper.readableDatabase.query("SELECT deleted, dirty, local_rev FROM entries WHERE ledger_id=?", arrayOf(tripId)).use { cursor ->
            var count = 0
            while (cursor.moveToNext()) {
                assertEquals(1, cursor.getInt(0)) // deleted
                assertEquals(1, cursor.getInt(1)) // dirty
                assertEquals(1, cursor.getInt(2)) // local_rev incremented from 0 to 1
                count++
            }
            assertEquals(3, count)
        }

        database.openHelper.readableDatabase.query("SELECT deleted, dirty, local_rev FROM settlements WHERE ledger_id=?", arrayOf(tripId)).use { cursor ->
            var count = 0
            while (cursor.moveToNext()) {
                assertEquals(1, cursor.getInt(0))
                assertEquals(1, cursor.getInt(1))
                assertEquals(1, cursor.getInt(2)) // local_rev incremented
                count++
            }
            assertEquals(2, count)
        }

        // Count after: should be zero
        val (after, afterSettlements) = store.countSoftReset(tripId, PersonScope.EVERYONE, emptySet(), emptySet())
        assertEquals(0, after)
        assertEquals(0, afterSettlements)
    }

    @Test
    fun tombstoneTransactions_sharedUpdatedBy_onlyMe() {
        // Seed a shared ledger with members
        val sharedId = "shared-1"
        seedSharedLedger(sharedId)

        // Seed members for uid mapping
        val db = database.openHelper.writableDatabase
        db.execSQL(
            """
            INSERT INTO ledger_members (ledger_id, id, uid, email_lower, display_name, role, status,
                                       created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES (?, 'm1', 'test-uid', 'test@example.com', 'Test User', 'EDITOR', 'ACTIVE',
                    1704067200000, 1704067200000, 'test-uid', 0, 0, 0)
            """.trimIndent(),
            arrayOf(sharedId)
        )
        db.execSQL(
            """
            INSERT INTO ledger_members (ledger_id, id, uid, email_lower, display_name, role, status,
                                       created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES (?, 'm2', 'other-uid', 'other@example.com', 'Other User', 'EDITOR', 'ACTIVE',
                    1704067200000, 1704067200000, 'other-uid', 0, 0, 0)
            """.trimIndent(),
            arrayOf(sharedId)
        )

        seedEntry(sharedId, "e1", updatedBy = "test-uid")
        seedEntry(sharedId, "e2", updatedBy = "other-uid")
        seedEntry(sharedId, "e3", updatedBy = "test-uid")

        // Seed settlements: s1 from my member id (should be removed), s2 from other person (should NOT be removed)
        seedSettlement(sharedId, "s1", fromMember = "m1", toMember = "m2")
        seedSettlement(sharedId, "s2", fromMember = "m2", toMember = "m1") // to my member id (should be removed)
        seedSettlement(sharedId, "s3", fromMember = "m2", toMember = "m3") // neither matches (should NOT be removed)

        // Count: only entries by test-uid, and settlements involving my member id
        val (entryCount, settlementCount) = store.countSoftReset(sharedId, PersonScope.ONLY_ME, emptySet(), setOf("test-uid"))
        assertEquals(2, entryCount)
        assertEquals(2, settlementCount) // s1 and s2 match (from m1 or to m1)

        // Tombstone only me
        val (deleted, settlementsDeleted) = store.tombstoneTransactions(sharedId, PersonScope.ONLY_ME, emptySet(), setOf("test-uid"))
        assertEquals(2, deleted)
        assertEquals(2, settlementsDeleted)

        // Verify: e1 and e3 tombstoned, e2 untouched
        database.openHelper.readableDatabase.query("SELECT id, deleted FROM entries WHERE ledger_id=? ORDER BY id", arrayOf(sharedId)).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("e1", cursor.getString(0))
            assertEquals(1, cursor.getInt(1))

            assertTrue(cursor.moveToNext())
            assertEquals("e2", cursor.getString(0))
            assertEquals(0, cursor.getInt(1)) // Not deleted

            assertTrue(cursor.moveToNext())
            assertEquals("e3", cursor.getString(0))
            assertEquals(1, cursor.getInt(1))
        }

        // Verify settlements: s1 and s2 tombstoned, s3 untouched
        database.openHelper.readableDatabase.query("SELECT id, deleted FROM settlements WHERE ledger_id=? ORDER BY id", arrayOf(sharedId)).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("s1", cursor.getString(0))
            assertEquals(1, cursor.getInt(1))

            assertTrue(cursor.moveToNext())
            assertEquals("s2", cursor.getString(0))
            assertEquals(1, cursor.getInt(1))

            assertTrue(cursor.moveToNext())
            assertEquals("s3", cursor.getString(0))
            assertEquals(0, cursor.getInt(1)) // Not deleted
        }
    }

    @Test
    fun tombstoneTransactions_tripPaidBy_selectedPeople() {
        val tripId = "trip-1"
        seedTrip(tripId, memberCount = 3)
        seedEntry(tripId, "e1", paidBy = "m1")
        seedEntry(tripId, "e2", paidBy = "m2")
        seedEntry(tripId, "e3", paidBy = "m3")
        seedSettlement(tripId, "s1", fromMember = "m1", toMember = "m2")
        seedSettlement(tripId, "s2", fromMember = "m2", toMember = "m3")

        // Select only m1 and m3
        val selected = setOf("m1", "m3")
        val (entryCount, settlementCount) = store.countSoftReset(tripId, PersonScope.SELECTED, selected, emptySet())
        assertEquals(2, entryCount) // e1 and e3
        assertEquals(2, settlementCount) // s1 (from m1), s2 (to m3)

        val (deleted, settlementsDeleted) = store.tombstoneTransactions(tripId, PersonScope.SELECTED, selected, emptySet())
        assertEquals(2, deleted)
        assertEquals(2, settlementsDeleted)

        // Verify e2 not deleted
        database.openHelper.readableDatabase.query("SELECT id, deleted FROM entries WHERE ledger_id=? AND id='e2'", arrayOf(tripId)).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(1))
        }
    }

    @Test
    fun tombstoneTransactions_idempotentSecondRun() {
        val tripId = "trip-1"
        seedTrip(tripId, memberCount = 1)
        seedEntry(tripId, "e1", paidBy = "m1")
        seedEntry(tripId, "e2", paidBy = "m1")

        // First run
        val (deleted1, _) = store.tombstoneTransactions(tripId, PersonScope.EVERYONE, emptySet(), emptySet())
        assertEquals(2, deleted1)

        // Second run: already tombstoned, count should be zero
        val (deleted2, _) = store.tombstoneTransactions(tripId, PersonScope.EVERYONE, emptySet(), emptySet())
        assertEquals(0, deleted2)
    }

    @Test
    fun tombstoneTransactions_otherLedgersUntouched() {
        val tripId = "trip-1"
        val otherTripId = "trip-2"
        seedTrip(tripId, memberCount = 1)
        seedTrip(otherTripId, memberCount = 1)
        seedEntry(tripId, "e1", paidBy = "m1")
        seedEntry(otherTripId, "e2", paidBy = "m1")

        // Tombstone tripId only
        store.tombstoneTransactions(tripId, PersonScope.EVERYONE, emptySet(), emptySet())

        // Verify trip-2 entry not deleted
        database.openHelper.readableDatabase.query("SELECT deleted FROM entries WHERE id='e2'", emptyArray()).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
    }

    @Test
    fun tombstoneTransactions_onlyDeletedZeroRows() {
        val tripId = "trip-1"
        seedTrip(tripId, memberCount = 1)
        seedEntry(tripId, "e1", paidBy = "m1", deleted = false)
        seedEntry(tripId, "e2", paidBy = "m1", deleted = true) // Already deleted

        val (deleted, _) = store.tombstoneTransactions(tripId, PersonScope.EVERYONE, emptySet(), emptySet())
        assertEquals(1, deleted) // Only e1 counted
    }

    @Test
    fun emptyLedger_restoresBuiltins() {
        val ledgerId = "personal"
        seedPersonalLedger(ledgerId)
        // Ensure built-in categories are seeded (emptyLedger does UPDATE, not INSERT)
        store.ensureLedgerSeeded(ledgerId, "PERSONAL", "Personal", "test-uid")

        // Hide and rename a built-in category (groceries)
        database.openHelper.writableDatabase.execSQL(
            "UPDATE categories SET hidden=1, name='Custom Groceries', deleted=0 WHERE ledger_id=? AND builtin_key='groceries'",
            arrayOf(ledgerId)
        )

        // Add a custom category
        seedCategory(ledgerId, "cat-custom", "Custom", builtin = false)
        seedEntry(ledgerId, "e1", paidBy = null, updatedBy = "test-uid")
        seedBudget(ledgerId, "groceries", 10000)
        seedRecurring(ledgerId, "r1")

        // Empty
        val (entries, settlements) = store.emptyLedger(ledgerId)
        assertEquals(1, entries)
        assertEquals(0, settlements)

        // Verify built-in restored
        database.openHelper.readableDatabase.query(
            "SELECT name, hidden, deleted FROM categories WHERE ledger_id=? AND builtin_key='groceries'",
            arrayOf(ledgerId)
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            val name = cursor.getString(0)
            assertEquals("Groceries", name) // Restored to catalog name
            assertEquals(0, cursor.getInt(1)) // Not hidden
            assertEquals(0, cursor.getInt(2)) // Not deleted
        }

        // Verify custom category deleted
        database.openHelper.readableDatabase.query(
            "SELECT deleted FROM categories WHERE ledger_id=? AND id='cat-custom'",
            arrayOf(ledgerId)
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }

        // Verify entries, budgets, recurring deleted
        database.openHelper.readableDatabase.query("SELECT deleted FROM entries WHERE id='e1'", emptyArray()).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }
        database.openHelper.readableDatabase.query("SELECT deleted FROM budgets WHERE ledger_id=?", arrayOf(ledgerId)).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }
        database.openHelper.readableDatabase.query("SELECT deleted FROM recurring WHERE id='r1'", emptyArray()).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }

        // Verify ledger row still exists
        database.openHelper.readableDatabase.query("SELECT id FROM ledgers WHERE id=?", arrayOf(ledgerId)).use { cursor ->
            assertTrue(cursor.moveToFirst())
        }
    }

    @Test
    fun emptyLedger_idempotentSecondRun() {
        val ledgerId = "personal"
        seedPersonalLedger(ledgerId)
        store.ensureLedgerSeeded(ledgerId, "PERSONAL", "Personal", "test-uid")
        seedEntry(ledgerId, "e1", paidBy = null, updatedBy = "test-uid")

        val (deleted1, _) = store.emptyLedger(ledgerId)
        assertEquals(1, deleted1)

        val (deleted2, _) = store.emptyLedger(ledgerId)
        assertEquals(0, deleted2)
    }

    @Test
    fun emptyLedger_otherLedgersUntouched() {
        val ledgerId1 = "personal-1"
        val ledgerId2 = "personal-2"
        seedPersonalLedger(ledgerId1)
        store.ensureLedgerSeeded(ledgerId1, "PERSONAL", "Personal 1", "test-uid")
        seedPersonalLedger(ledgerId2)
        store.ensureLedgerSeeded(ledgerId2, "PERSONAL", "Personal 2", "test-uid")
        seedEntry(ledgerId1, "e1", paidBy = null, updatedBy = "test-uid")
        seedEntry(ledgerId2, "e2", paidBy = null, updatedBy = "test-uid")
        seedCategory(ledgerId1, "cat-custom-1", "Custom1", builtin = false)
        seedCategory(ledgerId2, "cat-custom-2", "Custom2", builtin = false)

        // Empty ledger1 only
        store.emptyLedger(ledgerId1)

        // Verify ledger2 entries not deleted
        database.openHelper.readableDatabase.query("SELECT deleted FROM entries WHERE id='e2'", emptyArray()).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }

        // Verify ledger2 custom category not deleted
        database.openHelper.readableDatabase.query("SELECT deleted FROM categories WHERE id='cat-custom-2'", emptyArray()).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }

        // Verify ledger1 entry deleted
        database.openHelper.readableDatabase.query("SELECT deleted FROM entries WHERE id='e1'", emptyArray()).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }
    }

    // Helper functions to seed database

    private fun seedTrip(ledgerId: String, memberCount: Int) {
        val db = database.openHelper.writableDatabase
        db.execSQL(
            """
            INSERT INTO ledgers (id, type, name, emoji, color, owner_uid, currency, default_category_id, start_date, archived,
                                created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES (?, 'TRIP', 'Test Trip', '🏖️', 'blue', 'test-uid', 'USD', 'b_other', '2027-03-01', 0,
                    1704067200000, 1704067200000, 'test-uid', 0, 0, 0)
            """.trimIndent(),
            arrayOf(ledgerId)
        )
        // Seed members
        repeat(memberCount) { i ->
            db.execSQL(
                """
                INSERT INTO ledger_members (ledger_id, id, uid, email_lower, display_name, role, status,
                                           created_at, updated_at, updated_by, deleted, dirty, local_rev)
                VALUES (?, ?, ?, ?, ?, 'EDITOR', 'ACTIVE',
                        1704067200000, 1704067200000, 'test-uid', 0, 0, 0)
                """.trimIndent(),
                arrayOf(ledgerId, "m${i + 1}", "uid${i + 1}", "user${i + 1}@test.com", "User ${i + 1}")
            )
        }
    }

    private fun seedSharedLedger(ledgerId: String) {
        val db = database.openHelper.writableDatabase
        db.execSQL(
            """
            INSERT INTO ledgers (id, type, name, emoji, color, owner_uid, currency, default_category_id, start_date, archived,
                                created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES (?, 'SHARED', 'Shared Ledger', '👥', 'green', 'test-uid', 'USD', 'b_other', NULL, 0,
                    1704067200000, 1704067200000, 'test-uid', 0, 0, 0)
            """.trimIndent(),
            arrayOf(ledgerId)
        )
    }

    private fun seedPersonalLedger(ledgerId: String) {
        val db = database.openHelper.writableDatabase
        db.execSQL(
            """
            INSERT INTO ledgers (id, type, name, emoji, color, owner_uid, currency, default_category_id, start_date, archived,
                                created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES (?, 'PERSONAL', 'Personal', '💰', 'blue', 'test-uid', 'USD', 'b_other', NULL, 0,
                    1704067200000, 1704067200000, 'test-uid', 0, 0, 0)
            """.trimIndent(),
            arrayOf(ledgerId)
        )
    }

    private fun seedEntry(ledgerId: String, id: String, paidBy: String? = null, updatedBy: String = "test-uid", deleted: Boolean = false) {
        val db = database.openHelper.writableDatabase
        db.execSQL(
            """
            INSERT INTO entries (id, ledger_id, cents, category_id, note, description, date, income,
                                recurring_id, occurrence_date, paid_by_member_id, split_mode,
                                created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES (?, ?, 1000, 'b_other', 'Test', '', '2027-03-10', 0,
                    NULL, NULL, ?, 'NONE',
                    1704067200000, 1704067200000, ?, ?, 0, 0)
            """.trimIndent(),
            arrayOf(id, ledgerId, paidBy ?: "", updatedBy, if (deleted) 1 else 0)
        )
    }

    private fun seedSettlement(ledgerId: String, id: String, fromMember: String, toMember: String) {
        val db = database.openHelper.writableDatabase
        db.execSQL(
            """
            INSERT INTO settlements (id, ledger_id, from_member_id, to_member_id, cents, date, note,
                                    created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES (?, ?, ?, ?, 5000, '2027-03-15', '',
                    1704067200000, 1704067200000, 'test-uid', 0, 0, 0)
            """.trimIndent(),
            arrayOf(id, ledgerId, fromMember, toMember)
        )
    }

    private fun seedCategory(ledgerId: String, id: String, name: String, builtin: Boolean) {
        val db = database.openHelper.writableDatabase
        db.execSQL(
            """
            INSERT INTO categories (ledger_id, id, parent_id, name, icon, color, sort_order, hidden, builtin_key,
                                   created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES (?, ?, NULL, ?, '📦', 'blue', 0, 0, ?,
                    1704067200000, 1704067200000, 'test-uid', 0, 0, 0)
            """.trimIndent(),
            arrayOf(ledgerId, id, name, if (builtin) "custom" else null)
        )
    }

    private fun seedBudget(ledgerId: String, categoryId: String, cents: Long) {
        val db = database.openHelper.writableDatabase
        db.execSQL(
            """
            INSERT INTO budgets (ledger_id, category_id, cents,
                                created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES (?, ?, ?,
                    1704067200000, 1704067200000, 'test-uid', 0, 0, 0)
            """.trimIndent(),
            arrayOf(ledgerId, categoryId, cents)
        )
    }

    private fun seedRecurring(ledgerId: String, id: String) {
        val db = database.openHelper.writableDatabase
        db.execSQL(
            """
            INSERT INTO recurring (id, ledger_id, cents, category_id, note, start_date, frequency, active,
                                  end_date, income, effective_on,
                                  created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES (?, ?, 1000, 'b_other', 'Recurring', '2027-03-01', 'MONTHLY', 1,
                    NULL, 0, NULL,
                    1704067200000, 1704067200000, 'test-uid', 0, 0, 0)
            """.trimIndent(),
            arrayOf(id, ledgerId)
        )
    }
}
