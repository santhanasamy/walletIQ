package com.sparkwave.walletatease

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/**
 * Tests v11 → v12 migration:
 * - Migration completes without SQL errors
 * - Indexes are created correctly (the bug was indexes created before table renames)
 * - Data is preserved (entries, categories, budgets, recurring)
 * - Fresh installs create the same schema as migrated databases
 */
@RunWith(AndroidJUnit4::class)
class MigrationV12Test {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "migration-test"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ExpenseDatabase::class.java
    )

    @Test
    @Throws(IOException::class)
    fun migrate11To12_completesSuccessfully() {
        // Create v11 database with sample data
        helper.createDatabase(dbName, 11).apply {
            // Insert a sample entry
            execSQL(
                "INSERT INTO entries (cents, category, note, date, income, description) " +
                        "VALUES (1500, 'Groceries', 'Test entry', '2026-12-25', 0, 'Migration test')"
            )

            // Insert a budget
            execSQL("INSERT INTO budgets (category, cents) VALUES ('Groceries', 50000)")

            // Insert a recurring rule
            execSQL(
                "INSERT INTO recurring (cents, category, note, start_date, frequency, active, income) " +
                        "VALUES (2000, 'Utilities', 'Monthly bill', '2026-01-01', 'Monthly', 1, 0)"
            )

            close()
        }

        // Run migration
        val db = helper.runMigrationsAndValidate(dbName, 12, true, *ExpenseDatabase.migrations(context))

        // Create custom indexes (normally done in onOpen callback, but MigrationTestHelper doesn't call it)
        com.sparkwave.walletatease.core.data.database.createCustomIndexes(db)

        // Verify tables exist and have correct schema
        assertTrue("ledgers table should exist", tableExists(db, "ledgers"))
        assertTrue("categories table should exist", tableExists(db, "categories"))
        assertTrue("entries table should exist", tableExists(db, "entries"))
        assertTrue("recurring table should exist", tableExists(db, "recurring"))
        assertTrue("budgets table should exist", tableExists(db, "budgets"))

        // Verify indexes exist (the main bug was indexes created on wrong table names)
        assertTrue("Index idx_entries_recurring_occurrence should exist",
            indexExists(db, "idx_entries_recurring_occurrence"))
        assertTrue("Index idx_categories_unique_name should exist",
            indexExists(db, "idx_categories_unique_name"))
        assertTrue("Index index_entries_ledger_id_date should exist",
            indexExists(db, "index_entries_ledger_id_date"))

        // Verify data was migrated
        db.query("SELECT COUNT(*) FROM entries WHERE deleted=0").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Entry should be migrated", 1, cursor.getInt(0))
        }

        db.query("SELECT COUNT(*) FROM budgets WHERE deleted=0").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Budget should be migrated", 1, cursor.getInt(0))
        }

        db.query("SELECT COUNT(*) FROM recurring WHERE deleted=0").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Recurring rule should be migrated", 1, cursor.getInt(0))
        }

        // Verify entries have correct new schema
        db.query("SELECT id, ledger_id, category_id, recurring_id, occurrence_date FROM entries LIMIT 1").use { cursor ->
            assertTrue("Entry should exist", cursor.moveToFirst())
            val id = cursor.getString(0)
            val ledgerId = cursor.getString(1)
            val categoryId = cursor.getString(2)

            assertNotNull("Entry id should not be null", id)
            assertEquals("Entry ledger_id should be local-personal", "local-personal", ledgerId)
            assertNotNull("Entry category_id should not be null", categoryId)
            assertTrue("Category id should be built-in format", categoryId.startsWith("b:"))
        }

        db.close()
    }

    @Test
    @Throws(IOException::class)
    fun migrate11To12_withRecurringOccurrences() {
        // Create v11 database with recurring occurrences
        helper.createDatabase(dbName, 11).apply {
            // Insert a recurring rule
            execSQL(
                "INSERT INTO recurring (id, cents, category, note, start_date, frequency, active, income) " +
                        "VALUES (1, 5000, 'Subscriptions', 'Netflix', '2026-01-01', 'Monthly', 1, 0)"
            )

            // Insert an entry
            execSQL(
                "INSERT INTO entries (id, cents, category, note, date, income, description) " +
                        "VALUES (100, 5000, 'Subscriptions', 'Netflix', '2026-01-01', 0, '')"
            )

            // Link entry to recurring via recurring_occurrences
            execSQL("INSERT INTO recurring_occurrences (recurring_id, date, entry_id) VALUES (1, '2026-01-01', 100)")

            close()
        }

        // Run migration
        val db = helper.runMigrationsAndValidate(dbName, 12, true, *ExpenseDatabase.migrations(context))

        // Create custom indexes (normally done in onOpen callback, but MigrationTestHelper doesn't call it)
        com.sparkwave.walletatease.core.data.database.createCustomIndexes(db)

        // Verify recurring occurrence was folded into entry
        db.query("SELECT recurring_id, occurrence_date FROM entries WHERE deleted=0 AND recurring_id IS NOT NULL").use { cursor ->
            assertTrue("Posted entry should exist", cursor.moveToFirst())
            assertNotNull("Entry should have recurring_id", cursor.getString(0))
            assertEquals("Occurrence date should match", "2026-01-01", cursor.getString(1))
        }

        // Verify recurring_occurrences table was dropped
        assertFalse("recurring_occurrences should be dropped", tableExists(db, "recurring_occurrences"))

        db.close()
    }

    @Test
    fun freshInstall_createsCorrectSchema() {
        // Create a fresh database (no migration)
        val db = Room.databaseBuilder(context, ExpenseDatabase::class.java, "fresh-test")
            .addCallback(ExpenseDatabase.callback())
            .build()
            .openHelper
            .writableDatabase

        // Verify all tables exist
        assertTrue("ledgers table should exist", tableExists(db, "ledgers"))
        assertTrue("categories table should exist", tableExists(db, "categories"))
        assertTrue("entries table should exist", tableExists(db, "entries"))

        // Verify indexes exist (onCreate should call createSyncIndexes)
        assertTrue("Index idx_entries_recurring_occurrence should exist",
            indexExists(db, "idx_entries_recurring_occurrence"))
        assertTrue("Index idx_categories_unique_name should exist",
            indexExists(db, "idx_categories_unique_name"))

        db.close()
    }

    private fun tableExists(db: androidx.sqlite.db.SupportSQLiteDatabase, tableName: String): Boolean {
        return db.query(
            "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
            arrayOf(tableName)
        ).use { it.count > 0 }
    }

    private fun indexExists(db: androidx.sqlite.db.SupportSQLiteDatabase, indexName: String): Boolean {
        return db.query(
            "SELECT name FROM sqlite_master WHERE type='index' AND name=?",
            arrayOf(indexName)
        ).use { it.count > 0 }
    }
}
