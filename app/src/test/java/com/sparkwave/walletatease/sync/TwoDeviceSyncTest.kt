package com.sparkwave.walletatease.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.sync.SyncEngine
import com.sparkwave.walletatease.core.sync.fake.FakeSyncAdapter
import com.sparkwave.walletatease.core.sync.quarantine.SyncQuarantineStore
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests two simulated devices sharing a FakeSyncAdapter "server".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TwoDeviceSyncTest {
    private lateinit var device1Db: ExpenseDatabase
    private lateinit var device2Db: ExpenseDatabase
    private lateinit var sharedAdapter: FakeSyncAdapter
    private lateinit var engine1: SyncEngine
    private lateinit var engine2: SyncEngine

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        device1Db = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        device2Db = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        sharedAdapter = FakeSyncAdapter()
        engine1 = SyncEngine(device1Db, sharedAdapter, SyncQuarantineStore(device1Db))
        engine2 = SyncEngine(device2Db, sharedAdapter, SyncQuarantineStore(device2Db))

        // Setup ledger on both devices
        setupLedger(device1Db.openHelper.writableDatabase)
        setupLedger(device2Db.openHelper.writableDatabase)
    }

    @After
    fun teardown() {
        device1Db.close()
        device2Db.close()
    }

    private fun setupLedger(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("""
            INSERT INTO ledgers (id, type, name, owner_uid, currency, created_at, updated_at, updated_by, dirty)
            VALUES ('shared-ledger', 'SHARED', 'Home', 'user1', 'USD', 1000, 1000, 'user1', 0)
        """.trimIndent())
    }

    @Test
    fun `create on device1 propagates to device2`() = runTest {
        val db1 = device1Db.openHelper.writableDatabase
        val db2 = device2Db.openHelper.writableDatabase

        // Device 1: create entry
        db1.execSQL("""
            INSERT INTO entries (id, ledger_id, cents, category_id, note, description, date, income,
                                 created_at, updated_at, updated_by, dirty)
            VALUES ('entry1', 'shared-ledger', 1000, 'b_food', 'Lunch', '', '2024-01-01', 0,
                    1000, 1000, 'user1', 1)
        """.trimIndent())

        // Device 1: sync (push)
        engine1.syncLedger("shared-ledger")

        // Device 2: sync (pull)
        engine2.syncLedger("shared-ledger")

        // Verify device 2 has the entry
        db2.query("SELECT cents, note FROM entries WHERE id = 'entry1'", arrayOf()).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1000L, cursor.getLong(0))
            assertEquals("Lunch", cursor.getString(1))
        }
    }

    @Test
    fun `edit on device2 propagates to device1`() = runTest {
        val db1 = device1Db.openHelper.writableDatabase
        val db2 = device2Db.openHelper.writableDatabase

        // Device 1: create entry
        db1.execSQL("""
            INSERT INTO entries (id, ledger_id, cents, category_id, note, description, date, income,
                                 created_at, updated_at, updated_by, dirty)
            VALUES ('entry1', 'shared-ledger', 1000, 'b_food', 'Original', '', '2024-01-01', 0,
                    1000, 1000, 'user1', 1)
        """.trimIndent())
        engine1.syncLedger("shared-ledger")

        // Device 2: pull
        engine2.syncLedger("shared-ledger")

        // Device 2: edit
        db2.execSQL("""
            UPDATE entries
            SET cents = 1500, note = 'Edited', updated_at = 2000, updated_by = 'user2', dirty = 1, local_rev = local_rev + 1
            WHERE id = 'entry1'
        """.trimIndent())
        engine2.syncLedger("shared-ledger")

        // Device 1: pull
        engine1.syncLedger("shared-ledger")

        // Verify device 1 has the edit
        db1.query("SELECT cents, note FROM entries WHERE id = 'entry1'", arrayOf()).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1500L, cursor.getLong(0))
            assertEquals("Edited", cursor.getString(1))
        }
    }

    @Test
    fun `delete on device1 propagates as soft delete to device2`() = runTest {
        val db1 = device1Db.openHelper.writableDatabase
        val db2 = device2Db.openHelper.writableDatabase

        // Device 1: create entry
        db1.execSQL("""
            INSERT INTO entries (id, ledger_id, cents, category_id, note, description, date, income,
                                 created_at, updated_at, updated_by, dirty)
            VALUES ('entry1', 'shared-ledger', 1000, 'b_food', 'To delete', '', '2024-01-01', 0,
                    1000, 1000, 'user1', 1)
        """.trimIndent())
        engine1.syncLedger("shared-ledger")

        // Device 2: pull
        engine2.syncLedger("shared-ledger")

        // Device 1: soft delete
        db1.execSQL("""
            UPDATE entries
            SET deleted = 1, updated_at = 2000, dirty = 1, local_rev = local_rev + 1
            WHERE id = 'entry1'
        """.trimIndent())
        engine1.syncLedger("shared-ledger")

        // Device 2: pull
        engine2.syncLedger("shared-ledger")

        // Verify device 2 has the soft delete
        db2.query("SELECT deleted FROM entries WHERE id = 'entry1'", arrayOf()).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }
    }

    @Test
    fun `recurring post same occurrence on both devices ends with one entry`() = runTest {
        val db1 = device1Db.openHelper.writableDatabase
        val db2 = device2Db.openHelper.writableDatabase

        // Both devices: create same recurring rule
        val ruleId = "rule1"
        for (db in listOf(db1, db2)) {
            db.execSQL("""
                INSERT INTO recurring (id, ledger_id, cents, category_id, note, start_date, frequency, active,
                                       income, created_at, updated_at, updated_by, dirty)
                VALUES ('$ruleId', 'shared-ledger', 500, 'b_food', 'Coffee', '2024-01-01', 'Daily', 1,
                        0, 1000, 1000, 'user1', 0)
            """.trimIndent())
        }

        // Both devices: post same occurrence (deterministic id from rule_id + date)
        val occurrenceId = "occurrence-$ruleId-2024-01-01"
        for (db in listOf(db1, db2)) {
            db.execSQL("""
                INSERT INTO entries (id, ledger_id, cents, category_id, note, description, date, income,
                                     recurring_id, occurrence_date,
                                     created_at, updated_at, updated_by, dirty)
                VALUES ('$occurrenceId', 'shared-ledger', 500, 'b_food', 'Coffee', '', '2024-01-01', 0,
                        '$ruleId', '2024-01-01',
                        1000, 1000, 'user1', 1)
            """.trimIndent())
        }

        // Both devices: sync
        engine1.syncLedger("shared-ledger")
        engine2.syncLedger("shared-ledger")

        // Verify only one entry exists on each device
        for (db in listOf(db1, db2)) {
            db.query("SELECT COUNT(*) FROM entries WHERE recurring_id = '$ruleId'", arrayOf()).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        }
    }

    @Test
    fun `built-in categories never duplicate`() = runTest {
        val db1 = device1Db.openHelper.writableDatabase
        val db2 = device2Db.openHelper.writableDatabase

        // Both devices: insert same built-in category
        val builtinId = "b_food"
        for (db in listOf(db1, db2)) {
            db.execSQL("""
                INSERT INTO categories (ledger_id, id, name, icon, builtin_key,
                                        created_at, updated_at, updated_by, dirty)
                VALUES ('shared-ledger', '$builtinId', 'Food', '🍔', 'food',
                        1000, 1000, 'user1', 1)
            """.trimIndent())
        }

        // Both devices: sync
        engine1.syncLedger("shared-ledger")
        engine2.syncLedger("shared-ledger")

        // Verify only one category exists on each device
        for (db in listOf(db1, db2)) {
            db.query("SELECT COUNT(*) FROM categories WHERE id = '$builtinId'", arrayOf()).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        }
    }

    @Test
    fun `concurrent edits resolve with LWW`() = runTest {
        val db1 = device1Db.openHelper.writableDatabase
        val db2 = device2Db.openHelper.writableDatabase

        // Device 1: create entry
        db1.execSQL("""
            INSERT INTO entries (id, ledger_id, cents, category_id, note, description, date, income,
                                 created_at, updated_at, updated_by, dirty)
            VALUES ('entry1', 'shared-ledger', 1000, 'b_food', 'Original', '', '2024-01-01', 0,
                    1000, 1000, 'user1', 1)
        """.trimIndent())
        engine1.syncLedger("shared-ledger")

        // Device 2: pull
        engine2.syncLedger("shared-ledger")

        // Both devices: edit concurrently (without syncing)
        db1.execSQL("""
            UPDATE entries
            SET cents = 1200, note = 'Edit by user1', updated_at = 2000, updated_by = 'user1', dirty = 1, local_rev = local_rev + 1
            WHERE id = 'entry1'
        """.trimIndent())

        db2.execSQL("""
            UPDATE entries
            SET cents = 1500, note = 'Edit by user2', updated_at = 2100, updated_by = 'user2', dirty = 1, local_rev = local_rev + 1
            WHERE id = 'entry1'
        """.trimIndent())

        // Device 1: sync first
        engine1.syncLedger("shared-ledger")

        // Device 2: sync (later timestamp wins)
        engine2.syncLedger("shared-ledger")

        // Device 1: pull device2's change
        engine1.syncLedger("shared-ledger")

        // Verify device2's edit won (later timestamp)
        for (db in listOf(db1, db2)) {
            db.query("SELECT cents, note FROM entries WHERE id = 'entry1'", arrayOf()).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1500L, cursor.getLong(0))
                assertEquals("Edit by user2", cursor.getString(1))
            }
        }
    }
}
