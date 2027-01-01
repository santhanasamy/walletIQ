package com.sparkwave.walletatease.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.sparkwave.walletatease.core.data.database.MIGRATION_12_13
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MigrationV13Test {
    private lateinit var dbFile: File
    private var db: SupportSQLiteDatabase? = null

    @Before
    fun setup() {
        // Create a v12 database file
        dbFile = File.createTempFile("test_migration", ".db")
        dbFile.deleteOnExit()

        val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(
            ApplicationProvider.getApplicationContext()
        )
            .name(dbFile.absolutePath)
            .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(12) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    createV12Schema(db)
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                }
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        db = helper.writableDatabase

        // Insert a test ledger to verify it survives migration
        db!!.insert("ledgers", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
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
    }

    @After
    fun teardown() {
        db?.close()
        dbFile.delete()
    }

    private fun createV12Schema(db: SupportSQLiteDatabase) {
        // Create room_master_table (Room version tracking)
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL("INSERT INTO room_master_table (id,identity_hash) VALUES(42, 'v12-hash')")

        // Create ledgers table from v12 schema
        db.execSQL("CREATE TABLE IF NOT EXISTS `ledgers` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `name` TEXT NOT NULL, `emoji` TEXT NOT NULL DEFAULT '🏠', `color` TEXT NOT NULL DEFAULT '', `owner_uid` TEXT NOT NULL, `currency` TEXT NOT NULL DEFAULT 'USD', `default_category_id` TEXT DEFAULT NULL, `start_date` TEXT DEFAULT NULL, `end_date` TEXT DEFAULT NULL, `archived` INTEGER NOT NULL DEFAULT 0, `created_at` INTEGER NOT NULL DEFAULT 0, `updated_at` INTEGER NOT NULL DEFAULT 0, `updated_by` TEXT NOT NULL DEFAULT '', `deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 1, `local_rev` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")
    }

    @Test
    fun `migration 12 to 13 creates sync_quarantine table and preserves data`() {
        // Run the migration
        MIGRATION_12_13.migrate(db!!)

        // Verify sync_quarantine table exists with 7 columns
        val cursor = db!!.query("PRAGMA table_info(sync_quarantine)")
        val columns = mutableListOf<String>()
        while (cursor.moveToNext()) {
            columns.add(cursor.getString(cursor.getColumnIndexOrThrow("name")))
        }
        cursor.close()

        org.junit.Assert.assertEquals("Expected 7 columns, got ${columns.size}: $columns", 7, columns.size)
        org.junit.Assert.assertTrue("ledger_id" in columns)
        org.junit.Assert.assertTrue("collection" in columns)
        org.junit.Assert.assertTrue("row_id" in columns)
        org.junit.Assert.assertTrue("local_rev" in columns)
        org.junit.Assert.assertTrue("reason" in columns)
        org.junit.Assert.assertTrue("detail" in columns)
        org.junit.Assert.assertTrue("rejected_at" in columns)

        // Verify index was created
        val indexCursor = db!!.query("SELECT name FROM sqlite_master WHERE type='index' AND name='index_sync_quarantine_ledger_id'")
        org.junit.Assert.assertTrue("Index index_sync_quarantine_ledger_id not created", indexCursor.moveToFirst())
        indexCursor.close()

        // Verify existing ledger row survived
        val ledgerCursor = db!!.query("SELECT id, name FROM ledgers WHERE id = 'test-ledger-1'")
        org.junit.Assert.assertTrue("Ledger row was lost during migration", ledgerCursor.moveToFirst())
        org.junit.Assert.assertEquals("test-ledger-1", ledgerCursor.getString(0))
        org.junit.Assert.assertEquals("Test Ledger", ledgerCursor.getString(1))
        ledgerCursor.close()
    }
}
