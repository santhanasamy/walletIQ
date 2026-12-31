package com.sparkwave.walletatease.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.data.database.createCustomIndexes
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Regression test for v12→v13 migration with real v12 schema including custom indexes.
 * Reproduces the crash that existing v12 installs hit: custom indexes created by onOpen
 * aren't declared in entity annotations, so Room's post-migration validation fails.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MigrationV13RealSchemaTest {
    private lateinit var dbFile: File
    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = File.createTempFile("test_real_v12_", ".db", context.cacheDir)
        dbFile.deleteOnExit()
    }

    @After
    fun teardown() {
        dbFile.delete()
    }

    @Test
    fun `migration 12 to 13 succeeds with real v12 schema and custom indexes`() {
        // Step 1: Create a file-backed v12 database with real schema from 12.json
        val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.absolutePath)
            .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(12) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    createRealV12Schema(db)
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                }
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        var db = helper.writableDatabase

        // Step 2: Simulate an existing v12 install - create custom indexes (as onOpen would have)
        createCustomIndexes(db)

        // Step 3: Insert test data
        db.insert("ledgers", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
            put("id", "test-ledger-1")
            put("type", "PERSONAL")
            put("name", "Test Ledger")
            put("emoji", "🏠")
            put("owner_uid", "test-uid")
            put("currency", "USD")
            put("archived", 0)
            put("created_at", 1000000)
            put("updated_at", 1000000)
            put("updated_by", "test-uid")
            put("deleted", 0)
            put("dirty", 1)
            put("local_rev", 0)
        })

        db.insert("categories", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
            put("ledger_id", "test-ledger-1")
            put("id", "b:food")
            put("parent_id", null as String?)
            put("name", "Food")
            put("icon", "🍔")
            put("color", "")
            put("sort_order", 0)
            put("hidden", 0)
            put("builtin_key", "food")
            put("created_at", 1000000)
            put("updated_at", 1000000)
            put("updated_by", "test-uid")
            put("deleted", 0)
            put("dirty", 1)
            put("local_rev", 0)
        })

        // Verify custom indexes exist before migration
        val indexesBefore = db.query("SELECT name FROM sqlite_master WHERE type='index' AND name IN ('idx_categories_unique_name', 'idx_entries_recurring_occurrence')")
        var indexCount = 0
        while (indexesBefore.moveToNext()) {
            indexCount++
        }
        indexesBefore.close()
        org.junit.Assert.assertEquals("Custom indexes should exist before migration", 2, indexCount)

        db.close()
        helper.close()

        // Step 4: Open with production builder - this triggers migration 12→13
        // This would crash with "Migration didn't properly handle" if dropCustomIndexes wasn't called
        val roomDb = Room.databaseBuilder(context, ExpenseDatabase::class.java, dbFile.absolutePath)
            .addMigrations(*ExpenseDatabase.migrations(context))
            .addCallback(ExpenseDatabase.callback())
            .build()

        // Force open to trigger migration
        val roomOpenHelper = roomDb.openHelper.writableDatabase

        // Step 5: Verify migration succeeded
        // Check ledger row survived
        val ledgerCursor = roomOpenHelper.query("SELECT id, name FROM ledgers WHERE id = 'test-ledger-1'")
        org.junit.Assert.assertTrue("Ledger row should survive migration", ledgerCursor.moveToFirst())
        org.junit.Assert.assertEquals("test-ledger-1", ledgerCursor.getString(0))
        org.junit.Assert.assertEquals("Test Ledger", ledgerCursor.getString(1))
        ledgerCursor.close()

        // Check category row survived
        val categoryCursor = roomOpenHelper.query("SELECT id, name FROM categories WHERE id = 'b:food'")
        org.junit.Assert.assertTrue("Category row should survive migration", categoryCursor.moveToFirst())
        org.junit.Assert.assertEquals("b:food", categoryCursor.getString(0))
        org.junit.Assert.assertEquals("Food", categoryCursor.getString(1))
        categoryCursor.close()

        // Check sync_quarantine table was created
        val quarantineCursor = roomOpenHelper.query("PRAGMA table_info(sync_quarantine)")
        val columns = mutableListOf<String>()
        while (quarantineCursor.moveToNext()) {
            columns.add(quarantineCursor.getString(quarantineCursor.getColumnIndexOrThrow("name")))
        }
        quarantineCursor.close()
        org.junit.Assert.assertEquals("sync_quarantine should have 7 columns", 7, columns.size)

        // Check custom indexes were recreated by onOpen callback
        val indexesAfter = roomOpenHelper.query("SELECT name FROM sqlite_master WHERE type='index' AND name = 'idx_categories_unique_name'")
        org.junit.Assert.assertTrue("Custom index should exist after migration (recreated by onOpen)", indexesAfter.moveToFirst())
        indexesAfter.close()

        roomDb.close()
    }

    /**
     * Creates a complete real v12 database schema from 12.json (all tables and indexes).
     */
    private fun createRealV12Schema(db: SupportSQLiteDatabase) {
        // Create room_master_table with v12 identity hash from 12.json
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL("INSERT INTO room_master_table (id,identity_hash) VALUES(42, '594da422b79297ded35d6afed17d2ba7')")

        // Set user_version to 12
        db.execSQL("PRAGMA user_version = 12")

        // Create all v12 tables from 12.json (exact SQL)
        db.execSQL("CREATE TABLE IF NOT EXISTS `ledgers` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `name` TEXT NOT NULL, `emoji` TEXT NOT NULL DEFAULT '🏠', `color` TEXT NOT NULL DEFAULT '', `owner_uid` TEXT NOT NULL, `currency` TEXT NOT NULL DEFAULT 'USD', `default_category_id` TEXT DEFAULT NULL, `start_date` TEXT DEFAULT NULL, `end_date` TEXT DEFAULT NULL, `archived` INTEGER NOT NULL DEFAULT 0, `created_at` INTEGER NOT NULL DEFAULT 0, `updated_at` INTEGER NOT NULL DEFAULT 0, `updated_by` TEXT NOT NULL DEFAULT '', `deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 1, `local_rev` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")

        db.execSQL("CREATE TABLE IF NOT EXISTS `ledger_members` (`ledger_id` TEXT NOT NULL, `id` TEXT NOT NULL, `uid` TEXT NOT NULL DEFAULT '', `email_lower` TEXT NOT NULL DEFAULT '', `display_name` TEXT NOT NULL DEFAULT '', `role` TEXT NOT NULL DEFAULT 'EDITOR', `status` TEXT NOT NULL DEFAULT 'ACTIVE', `created_at` INTEGER NOT NULL DEFAULT 0, `updated_at` INTEGER NOT NULL DEFAULT 0, `updated_by` TEXT NOT NULL DEFAULT '', `deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 1, `local_rev` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`ledger_id`, `id`))")

        db.execSQL("CREATE TABLE IF NOT EXISTS `categories` (`ledger_id` TEXT NOT NULL, `id` TEXT NOT NULL, `parent_id` TEXT DEFAULT NULL, `name` TEXT NOT NULL, `icon` TEXT NOT NULL DEFAULT '🏷️', `color` TEXT NOT NULL DEFAULT '', `sort_order` INTEGER NOT NULL DEFAULT 0, `hidden` INTEGER NOT NULL DEFAULT 0, `builtin_key` TEXT DEFAULT NULL, `created_at` INTEGER NOT NULL DEFAULT 0, `updated_at` INTEGER NOT NULL DEFAULT 0, `updated_by` TEXT NOT NULL DEFAULT '', `deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 1, `local_rev` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`ledger_id`, `id`))")

        db.execSQL("CREATE TABLE IF NOT EXISTS `entries` (`id` TEXT NOT NULL, `ledger_id` TEXT NOT NULL, `cents` INTEGER NOT NULL, `category_id` TEXT NOT NULL, `note` TEXT NOT NULL, `description` TEXT NOT NULL, `date` TEXT NOT NULL, `income` INTEGER NOT NULL, `recurring_id` TEXT DEFAULT NULL, `occurrence_date` TEXT DEFAULT NULL, `paid_by_member_id` TEXT DEFAULT NULL, `split_mode` TEXT NOT NULL DEFAULT 'NONE', `created_at` INTEGER NOT NULL DEFAULT 0, `updated_at` INTEGER NOT NULL DEFAULT 0, `updated_by` TEXT NOT NULL DEFAULT '', `deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 1, `local_rev` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")

        db.execSQL("CREATE TABLE IF NOT EXISTS `entry_splits` (`entry_id` TEXT NOT NULL, `member_id` TEXT NOT NULL, `share_cents` INTEGER NOT NULL DEFAULT 0, `share_weight` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`entry_id`, `member_id`))")

        db.execSQL("CREATE TABLE IF NOT EXISTS `recurring` (`id` TEXT NOT NULL, `ledger_id` TEXT NOT NULL, `cents` INTEGER NOT NULL, `category_id` TEXT NOT NULL, `note` TEXT NOT NULL, `start_date` TEXT NOT NULL, `frequency` TEXT NOT NULL, `active` INTEGER NOT NULL, `end_date` TEXT, `income` INTEGER NOT NULL, `effective_on` TEXT, `created_at` INTEGER NOT NULL DEFAULT 0, `updated_at` INTEGER NOT NULL DEFAULT 0, `updated_by` TEXT NOT NULL DEFAULT '', `deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 1, `local_rev` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")

        db.execSQL("CREATE TABLE IF NOT EXISTS `budgets` (`ledger_id` TEXT NOT NULL, `category_id` TEXT NOT NULL, `cents` INTEGER NOT NULL, `created_at` INTEGER NOT NULL DEFAULT 0, `updated_at` INTEGER NOT NULL DEFAULT 0, `updated_by` TEXT NOT NULL DEFAULT '', `deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 1, `local_rev` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`ledger_id`, `category_id`))")

        db.execSQL("CREATE TABLE IF NOT EXISTS `settlements` (`id` TEXT NOT NULL, `ledger_id` TEXT NOT NULL, `from_member_id` TEXT NOT NULL, `to_member_id` TEXT NOT NULL, `cents` INTEGER NOT NULL, `date` TEXT NOT NULL, `note` TEXT NOT NULL DEFAULT '', `created_at` INTEGER NOT NULL DEFAULT 0, `updated_at` INTEGER NOT NULL DEFAULT 0, `updated_by` TEXT NOT NULL DEFAULT '', `deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 1, `local_rev` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")

        db.execSQL("CREATE TABLE IF NOT EXISTS `sync_state` (`ledger_id` TEXT NOT NULL, `collection` TEXT NOT NULL, `cursor_ms` INTEGER NOT NULL DEFAULT 0, `last_success_at` INTEGER NOT NULL DEFAULT 0, `last_error` TEXT DEFAULT NULL, PRIMARY KEY(`ledger_id`, `collection`))")

        // Create Room-declared indexes
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_categories_ledger_id_dirty` ON `categories` (`ledger_id`, `dirty`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_entries_ledger_id_date` ON `entries` (`ledger_id`, `date`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_entries_ledger_id_dirty` ON `entries` (`ledger_id`, `dirty`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_entries_category_id` ON `entries` (`category_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_ledger_id_dirty` ON `recurring` (`ledger_id`, `dirty`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_settlements_ledger_id_dirty` ON `settlements` (`ledger_id`, `dirty`)")
    }
}
