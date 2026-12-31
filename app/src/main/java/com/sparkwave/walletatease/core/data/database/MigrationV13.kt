package com.sparkwave.walletatease.core.data.database

import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migration from schema v12 to v13: adds sync_quarantine table for dead-letter rejected writes.
 */
internal val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        Log.i("WalletAtEase", "MigrationV13: Starting migration from v12 to v13")

        try {
            // Drop custom indexes before Room validates (existing v12 installs have them from onOpen)
            dropCustomIndexes(db)

            // Create sync_quarantine table (exact SQL from task brief)
            db.execSQL("CREATE TABLE IF NOT EXISTS `sync_quarantine` (`ledger_id` TEXT NOT NULL, `collection` TEXT NOT NULL, `row_id` TEXT NOT NULL, `local_rev` INTEGER NOT NULL, `reason` TEXT NOT NULL, `detail` TEXT, `rejected_at` INTEGER NOT NULL, PRIMARY KEY(`ledger_id`, `collection`, `row_id`))")

            // Create index on ledger_id
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_quarantine_ledger_id` ON `sync_quarantine` (`ledger_id`)")

            Log.i("WalletAtEase", "MigrationV13: Migration completed successfully")
        } catch (e: Exception) {
            Log.e("WalletAtEase", "MigrationV13: Migration failed", e)
            throw e
        }
    }
}
