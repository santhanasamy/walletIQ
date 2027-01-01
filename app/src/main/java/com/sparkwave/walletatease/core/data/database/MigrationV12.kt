package com.sparkwave.walletatease.core.data.database

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sparkwave.walletatease.core.model.categoryCatalog
import com.sparkwave.walletatease.core.model.categoryKey
import java.time.Instant

/**
 * Migration from schema v11 (Long ids, 5 category tables) to v12 (UUID String ids, single
 * categories table, ledger scoping, soft deletes, trip-ready tables).
 *
 * This migration:
 * - Creates one personal ledger with placeholder id `local-personal`
 * - Builds categories from built-ins + customs, using id-based references
 * - Migrates entries, recurring, budgets to UUID ids
 * - Drops recurring_occurrences (folded into entries)
 * - Marks all rows dirty for first sync
 */
internal fun upgradeToV12(db: SupportSQLiteDatabase, context: Context) {
    Log.i("WalletAtEase", "MigrationV12: Starting migration from v11 to v12")

    // Drop custom indexes before Room validates (harmless if they don't exist yet)
    dropCustomIndexes(db)

    // Read currency from SharedPreferences
    val prefs = context.getSharedPreferences("finance_preferences", Context.MODE_PRIVATE)
    val currency = prefs.getString("currency", "USD") ?: "USD"

    val now = Instant.now().toEpochMilli()

    db.beginTransaction()
    try {
        // 1. Create ledgers table with one personal ledger
        // Use exact DDL from exported schema (12.json)
        db.execSQL("CREATE TABLE IF NOT EXISTS `ledgers` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `name` TEXT NOT NULL, `emoji` TEXT NOT NULL DEFAULT '🏠', `color` TEXT NOT NULL DEFAULT '', `owner_uid` TEXT NOT NULL, `currency` TEXT NOT NULL DEFAULT 'USD', `default_category_id` TEXT DEFAULT NULL, `start_date` TEXT DEFAULT NULL, `end_date` TEXT DEFAULT NULL, `archived` INTEGER NOT NULL DEFAULT 0, `created_at` INTEGER NOT NULL DEFAULT 0, `updated_at` INTEGER NOT NULL DEFAULT 0, `updated_by` TEXT NOT NULL DEFAULT '', `deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 1, `local_rev` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")

        db.insert("ledgers", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
            put("id", "local-personal")
            put("type", "PERSONAL")
            put("name", "Personal")
            put("emoji", "🏠")
            put("owner_uid", "")
            put("currency", currency)
            put("created_at", now)
            put("updated_at", now)
            put("dirty", 1)
        })

        // 2. Create ledger_members table (empty for now, will be populated when sync is enabled)
        // Use exact DDL from exported schema (12.json)
        db.execSQL("CREATE TABLE IF NOT EXISTS `ledger_members` (`ledger_id` TEXT NOT NULL, `id` TEXT NOT NULL, `uid` TEXT NOT NULL DEFAULT '', `email_lower` TEXT NOT NULL DEFAULT '', `display_name` TEXT NOT NULL DEFAULT '', `role` TEXT NOT NULL DEFAULT 'EDITOR', `status` TEXT NOT NULL DEFAULT 'ACTIVE', `created_at` INTEGER NOT NULL DEFAULT 0, `updated_at` INTEGER NOT NULL DEFAULT 0, `updated_by` TEXT NOT NULL DEFAULT '', `deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 1, `local_rev` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`ledger_id`, `id`))")

        // 3. Build categories table from built-ins + customs
        // Use exact DDL from exported schema (12.json)
        db.execSQL("CREATE TABLE IF NOT EXISTS `categories` (`ledger_id` TEXT NOT NULL, `id` TEXT NOT NULL, `parent_id` TEXT DEFAULT NULL, `name` TEXT NOT NULL, `icon` TEXT NOT NULL DEFAULT '🏷️', `color` TEXT NOT NULL DEFAULT '', `sort_order` INTEGER NOT NULL DEFAULT 0, `hidden` INTEGER NOT NULL DEFAULT 0, `builtin_key` TEXT DEFAULT NULL, `created_at` INTEGER NOT NULL DEFAULT 0, `updated_at` INTEGER NOT NULL DEFAULT 0, `updated_by` TEXT NOT NULL DEFAULT '', `deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 1, `local_rev` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`ledger_id`, `id`))")

        // Track category name → id mapping for migration
        val categoryNameToId = mutableMapOf<String, String>()

        // Helper to insert category
        fun insertCategory(name: String, key: String?, parentId: String?, icon: String, hidden: Boolean, deleted: Boolean) {
            val id = if (key != null) builtinCategoryId(key) else randomUuid()
            categoryNameToId[name] = id

            db.insert("categories", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                put("ledger_id", "local-personal")
                put("id", id)
                put("parent_id", parentId)
                put("name", name)
                put("icon", icon)
                put("hidden", if (hidden) 1 else 0)
                put("builtin_key", key)
                put("created_at", now)
                put("updated_at", now)
                put("deleted", if (deleted) 1 else 0)
                put("dirty", 1)
            })
        }

        // Load hidden and deleted sets from old tables
        val hiddenCategories = mutableSetOf<String>()
        db.query("SELECT name FROM hidden_categories").use { cursor ->
            while (cursor.moveToNext()) {
                hiddenCategories.add(cursor.getString(0))
            }
        }

        // Load deleted category keys from v11 (stored as lowercase with › separator)
        val deletedKeys = mutableSetOf<String>()
        db.query("SELECT name_key FROM deleted_categories").use { cursor ->
            while (cursor.moveToNext()) {
                // v11 stored categoryKey(fullName) which is lowercase "parent › child"
                deletedKeys.add(cursor.getString(0))
            }
        }

        // Load custom category icons
        val customIcons = mutableMapOf<String, String>()
        db.query("SELECT name, icon FROM custom_categories").use { cursor ->
            while (cursor.moveToNext()) {
                customIcons[cursor.getString(0)] = cursor.getString(1)
            }
        }

        // Load user-chosen icons from category_icons
        val userIconChoices = mutableMapOf<String, String>()
        db.query("SELECT name, icon FROM category_icons").use { cursor ->
            while (cursor.moveToNext()) {
                userIconChoices[cursor.getString(0)] = cursor.getString(1)
            }
        }

        // Insert built-in expense categories from catalog
        for (parentCat in categoryCatalog.categories) {
            val parentName = parentCat.name
            val parentKey = parentCat.key
            val parentIcon = userIconChoices[parentName] ?: parentCat.emoji
            val parentHidden = parentName in hiddenCategories
            // Compare using categoryKey(name) to match v11's storage format
            val parentDeleted = categoryKey(parentName) in deletedKeys

            insertCategory(parentName, parentKey, null, parentIcon, parentHidden, parentDeleted)

            // Insert children if any
            if (parentCat.children.isNotEmpty()) {
                val parentId = categoryNameToId[parentName]!!
                for (childCat in parentCat.children) {
                    val childName = "$parentName › ${childCat.name}"
                    val childKey = childCat.key
                    val childIcon = userIconChoices[childName] ?: childCat.emoji
                    val childHidden = childName in hiddenCategories
                    // Compare using categoryKey(name) to match v11's storage format
                    val childDeleted = categoryKey(childName) in deletedKeys

                    insertCategory(childName, childKey, parentId, childIcon, childHidden, childDeleted)
                }
            }
        }

        // Insert income categories
        for (cat in categoryCatalog.income) {
            val name = cat.name
            val key = cat.key
            val icon = userIconChoices[name] ?: cat.emoji
            val hidden = name in hiddenCategories
            // Compare using categoryKey(name) to match v11's storage format
            val deleted = categoryKey(name) in deletedKeys

            insertCategory(name, key, null, icon, hidden, deleted)
        }

        // Insert custom categories, handling case-only collisions with built-ins
        db.query("SELECT name, icon FROM custom_categories ORDER BY name_key").use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0)
                val icon = cursor.getString(1)
                val key = categoryKey(name)
                val deleted = key in deletedKeys

                // Check for case-only collision with built-in category (same lower(name) within parent)
                val parentName = if (" › " in name) name.substringBefore(" › ") else null
                val baseName = if (" › " in name) name.substringAfter(" › ") else name

                // Find if there's already a built-in with the same lower(name) in this parent
                val collidingBuiltin = categoryNameToId.keys.firstOrNull { existingName ->
                    val existingParent = if (" › " in existingName) existingName.substringBefore(" › ") else null
                    val existingBase = if (" › " in existingName) existingName.substringAfter(" › ") else existingName

                    // Same parent (or both top-level) and case-insensitive match
                    existingParent == parentName && categoryKey(existingBase) == categoryKey(baseName) && existingName != name
                }

                if (collidingBuiltin != null) {
                    // Finding 8: Map the custom name to the colliding built-in's id before continue
                    // so entries/budgets in this custom category don't fall to "Other"
                    categoryNameToId[name] = categoryNameToId[collidingBuiltin]!!
                    Log.i("WalletAtEase", "MigrationV12: Skipping custom category '$name' due to case-insensitive collision with built-in '$collidingBuiltin', mapping to built-in id")
                    continue
                }

                // Determine parent_id if this is a subcategory
                val parentId = if (" › " in name) {
                    val parentNameFull = name.substringBefore(" › ")
                    categoryNameToId[parentNameFull]
                } else null

                insertCategory(name, null, parentId, icon, false, deleted)
            }
        }

        // 4. Create entries table and migrate old entries
        // Use exact DDL from exported schema (12.json)
        db.execSQL("CREATE TABLE IF NOT EXISTS `entries_v12` (`id` TEXT NOT NULL, `ledger_id` TEXT NOT NULL, `cents` INTEGER NOT NULL, `category_id` TEXT NOT NULL, `note` TEXT NOT NULL, `description` TEXT NOT NULL, `date` TEXT NOT NULL, `income` INTEGER NOT NULL, `recurring_id` TEXT DEFAULT NULL, `occurrence_date` TEXT DEFAULT NULL, `paid_by_member_id` TEXT DEFAULT NULL, `split_mode` TEXT NOT NULL DEFAULT 'NONE', `created_at` INTEGER NOT NULL DEFAULT 0, `updated_at` INTEGER NOT NULL DEFAULT 0, `updated_by` TEXT NOT NULL DEFAULT '', `deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 1, `local_rev` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")

        // Track old entry id → new UUID for recurring_occurrences
        val oldEntryIdToNew = mutableMapOf<Long, String>()

        // Track old recurring id → new UUID
        val oldRecurringIdToNew = mutableMapOf<Long, String>()

        // Pre-generate UUIDs for all recurring rules (needed for deterministic occurrence ids)
        db.query("SELECT id FROM recurring").use { cursor ->
            while (cursor.moveToNext()) {
                val oldId = cursor.getLong(0)
                oldRecurringIdToNew[oldId] = randomUuid()
            }
        }

        // Load recurring occurrences to link entries to rules
        val entryToOccurrence = mutableMapOf<Long, Pair<Long, String>>() // entryId -> (ruleId, date)
        db.query("SELECT entry_id, recurring_id, date FROM recurring_occurrences").use { cursor ->
            while (cursor.moveToNext()) {
                val entryId = cursor.getLong(0)
                val ruleId = cursor.getLong(1)
                val date = cursor.getString(2)
                entryToOccurrence[entryId] = ruleId to date
            }
        }

        // Migrate entries
        db.query("SELECT id, cents, category, note, description, date, income FROM entries").use { cursor ->
            while (cursor.moveToNext()) {
                val oldId = cursor.getLong(0)
                val cents = cursor.getLong(1)
                val categoryName = cursor.getString(2)
                val note = cursor.getString(3)
                val description = cursor.getString(4)
                val date = cursor.getString(5)
                val income = cursor.getInt(6)

                // Map category name to id
                val categoryId = categoryNameToId[categoryName] ?: categoryNameToId["Other"] ?: builtinCategoryId("other")

                // Check if this entry is from a recurring rule
                val (recurringId, occurrenceDate) = if (oldId in entryToOccurrence) {
                    val (oldRuleId, occDate) = entryToOccurrence[oldId]!!
                    val newRuleId = oldRecurringIdToNew[oldRuleId]!!
                    // Use deterministic UUID for occurrences
                    newRuleId to occDate
                } else {
                    null to null
                }

                // Generate new UUID (deterministic for recurring occurrences)
                val newId = if (recurringId != null && occurrenceDate != null) {
                    uuidv5(recurringId, occurrenceDate)
                } else {
                    randomUuid()
                }

                oldEntryIdToNew[oldId] = newId

                db.insert("entries_v12", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                    put("id", newId)
                    put("ledger_id", "local-personal")
                    put("cents", cents)
                    put("category_id", categoryId)
                    put("note", note)
                    put("description", description)
                    put("date", date)
                    put("income", income)
                    put("recurring_id", recurringId)
                    put("occurrence_date", occurrenceDate)
                    put("split_mode", "NONE")
                    put("created_at", now)
                    put("updated_at", now)
                    put("dirty", 1)
                })
            }
        }

        // 5. Create entry_splits table (empty for now, will be used for trips)
        // Use exact DDL from exported schema (12.json)
        db.execSQL("CREATE TABLE IF NOT EXISTS `entry_splits` (`entry_id` TEXT NOT NULL, `member_id` TEXT NOT NULL, `share_cents` INTEGER NOT NULL DEFAULT 0, `share_weight` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`entry_id`, `member_id`))")

        // 6. Create recurring table and migrate rules
        // Use exact DDL from exported schema (12.json)
        db.execSQL("CREATE TABLE IF NOT EXISTS `recurring_v12` (`id` TEXT NOT NULL, `ledger_id` TEXT NOT NULL, `cents` INTEGER NOT NULL, `category_id` TEXT NOT NULL, `note` TEXT NOT NULL, `start_date` TEXT NOT NULL, `frequency` TEXT NOT NULL, `active` INTEGER NOT NULL, `end_date` TEXT, `income` INTEGER NOT NULL, `effective_on` TEXT, `created_at` INTEGER NOT NULL DEFAULT 0, `updated_at` INTEGER NOT NULL DEFAULT 0, `updated_by` TEXT NOT NULL DEFAULT '', `deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 1, `local_rev` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")

        db.query("SELECT id, cents, category, note, start_date, frequency, active, end_date, income, effective_on FROM recurring").use { cursor ->
            while (cursor.moveToNext()) {
                val oldId = cursor.getLong(0)
                val cents = cursor.getLong(1)
                val categoryName = cursor.getString(2)
                val note = cursor.getString(3)
                val startDate = cursor.getString(4)
                val frequency = cursor.getString(5)
                val active = cursor.getInt(6)
                val endDate = cursor.getString(7)
                val income = cursor.getInt(8)
                val effectiveOn = cursor.getString(9)

                val categoryId = categoryNameToId[categoryName] ?: categoryNameToId["Other"] ?: builtinCategoryId("other")
                val newId = oldRecurringIdToNew[oldId]!!

                db.insert("recurring_v12", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                    put("id", newId)
                    put("ledger_id", "local-personal")
                    put("cents", cents)
                    put("category_id", categoryId)
                    put("note", note)
                    put("start_date", startDate)
                    put("frequency", frequency)
                    put("active", active)
                    put("end_date", endDate)
                    put("income", income)
                    put("effective_on", effectiveOn)
                    put("created_at", now)
                    put("updated_at", now)
                    put("dirty", 1)
                })
            }
        }

        // 7. Create budgets table and migrate
        // Use exact DDL from exported schema (12.json)
        db.execSQL("CREATE TABLE IF NOT EXISTS `budgets_v12` (`ledger_id` TEXT NOT NULL, `category_id` TEXT NOT NULL, `cents` INTEGER NOT NULL, `created_at` INTEGER NOT NULL DEFAULT 0, `updated_at` INTEGER NOT NULL DEFAULT 0, `updated_by` TEXT NOT NULL DEFAULT '', `deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 1, `local_rev` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`ledger_id`, `category_id`))")

        db.query("SELECT category, cents FROM budgets").use { cursor ->
            while (cursor.moveToNext()) {
                val categoryName = cursor.getString(0)
                val cents = cursor.getLong(1)

                val categoryId = categoryNameToId[categoryName] ?: continue

                db.insert("budgets_v12", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                    put("ledger_id", "local-personal")
                    put("category_id", categoryId)
                    put("cents", cents)
                    put("created_at", now)
                    put("updated_at", now)
                    put("dirty", 1)
                })
            }
        }

        // 8. Create settlements table (empty, for trips)
        // Use exact DDL from exported schema (12.json)
        db.execSQL("CREATE TABLE IF NOT EXISTS `settlements` (`id` TEXT NOT NULL, `ledger_id` TEXT NOT NULL, `from_member_id` TEXT NOT NULL, `to_member_id` TEXT NOT NULL, `cents` INTEGER NOT NULL, `date` TEXT NOT NULL, `note` TEXT NOT NULL DEFAULT '', `created_at` INTEGER NOT NULL DEFAULT 0, `updated_at` INTEGER NOT NULL DEFAULT 0, `updated_by` TEXT NOT NULL DEFAULT '', `deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 1, `local_rev` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")

        // 9. Create sync_state table
        // Use exact DDL from exported schema (12.json)
        db.execSQL("CREATE TABLE IF NOT EXISTS `sync_state` (`ledger_id` TEXT NOT NULL, `collection` TEXT NOT NULL, `cursor_ms` INTEGER NOT NULL DEFAULT 0, `last_success_at` INTEGER NOT NULL DEFAULT 0, `last_error` TEXT DEFAULT NULL, PRIMARY KEY(`ledger_id`, `collection`))")

        // 10. Drop old v11 tables (including overlapping names)
        db.execSQL("DROP TABLE IF EXISTS entries")
        db.execSQL("DROP TABLE IF EXISTS recurring")
        db.execSQL("DROP TABLE IF EXISTS budgets")
        db.execSQL("DROP TABLE IF EXISTS recurring_occurrences")
        db.execSQL("DROP TABLE IF EXISTS custom_categories")
        db.execSQL("DROP TABLE IF EXISTS hidden_categories")
        db.execSQL("DROP TABLE IF EXISTS deleted_categories")
        db.execSQL("DROP TABLE IF EXISTS category_icons")

        // 11. Rename temp tables to final names
        db.execSQL("ALTER TABLE entries_v12 RENAME TO entries")
        db.execSQL("ALTER TABLE recurring_v12 RENAME TO recurring")
        db.execSQL("ALTER TABLE budgets_v12 RENAME TO budgets")

        // 12. Create Room-declared indexes only (after rename, so tables have final names)
        // Custom partial indexes are created after Room validation in a separate callback
        Log.i("WalletAtEase", "MigrationV12: Creating Room-declared indexes")
        createRoomDeclaredIndexes(db)

        db.setTransactionSuccessful()
        Log.i("WalletAtEase", "MigrationV12: Migration completed successfully")
    } catch (e: Exception) {
        Log.e("WalletAtEase", "MigrationV12: Migration failed", e)
        throw e
    } finally {
        db.endTransaction()
    }
}

/**
 * Creates only the indexes declared in Room entity annotations.
 * Called from migrations to satisfy Room's validation.
 * Custom partial indexes are created separately to avoid validation conflicts.
 */
internal fun createRoomDeclaredIndexes(db: SupportSQLiteDatabase) {
    // Standard indexes for sync queries - use exact format from exported schema (12.json)
    // These match the @Index annotations in the entity classes
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_entries_ledger_id_date` ON `entries` (`ledger_id`, `date`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_entries_ledger_id_dirty` ON `entries` (`ledger_id`, `dirty`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_entries_category_id` ON `entries` (`category_id`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_categories_ledger_id_dirty` ON `categories` (`ledger_id`, `dirty`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_ledger_id_dirty` ON `recurring` (`ledger_id`, `dirty`)")
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_settlements_ledger_id_dirty` ON `settlements` (`ledger_id`, `dirty`)")
}

/**
 * Custom index names that createCustomIndexes creates and dropCustomIndexes drops.
 * Keep this list in sync so migrations can drop them before Room validation.
 */
private val CUSTOM_INDEX_NAMES = listOf(
    "idx_categories_unique_name",
    "idx_entries_recurring_occurrence"
)

/**
 * Drops custom indexes before Room validation.
 * Migrations must call this before Room validates, because existing v12 installs
 * have these indexes (created by onOpen) but the entity annotations don't declare them.
 */
internal fun dropCustomIndexes(db: SupportSQLiteDatabase) {
    for (indexName in CUSTOM_INDEX_NAMES) {
        db.execSQL("DROP INDEX IF EXISTS `$indexName`")
    }
}

/**
 * Creates custom partial and expression indexes that can't be declared in Room annotations.
 * Called from RoomDatabase.Callback.onOpen after Room validation completes.
 * Fail-safe: logs errors and deduplicates if index creation fails.
 */
internal fun createCustomIndexes(db: SupportSQLiteDatabase) {
    try {
        // Partial unique index: no duplicate category names within a ledger (case-insensitive), excluding deleted
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `idx_categories_unique_name` ON `categories` (`ledger_id`, lower(`name`)) WHERE `deleted` = 0")
    } catch (e: Exception) {
        // Index creation can fail if there are duplicate rows (e.g., case-only renames during migration)
        android.util.Log.e("WalletAtEase", "Failed to create idx_categories_unique_name, deduplicating...", e)

        // Deduplicate: for each collision (same ledger + lower(name), both live) keep one winner.
        // Built-ins (id 'b:...') always win over custom rows; otherwise the smaller id wins.
        // Rows that point at a loser are re-pointed to the winner before the loser is tombstoned.
        db.execSQL("DROP TABLE IF EXISTS `_cat_dedup`")
        db.execSQL("""
            CREATE TEMP TABLE `_cat_dedup` AS
            SELECT c1.id AS loser,
                   (SELECT c2.id FROM categories c2
                     WHERE c2.ledger_id = c1.ledger_id AND lower(c2.name) = lower(c1.name) AND c2.deleted = 0
                     ORDER BY (c2.id LIKE 'b:%') DESC, c2.id ASC LIMIT 1) AS winner,
                   c1.ledger_id AS ledger_id
            FROM categories c1
            WHERE c1.deleted = 0
        """.trimIndent())
        db.execSQL("DELETE FROM `_cat_dedup` WHERE loser = winner")
        db.execSQL("UPDATE entries SET category_id = (SELECT winner FROM `_cat_dedup` d WHERE d.loser = entries.category_id), dirty = 1, local_rev = local_rev + 1 WHERE category_id IN (SELECT loser FROM `_cat_dedup`)")
        db.execSQL("UPDATE recurring SET category_id = (SELECT winner FROM `_cat_dedup` d WHERE d.loser = recurring.category_id), dirty = 1, local_rev = local_rev + 1 WHERE category_id IN (SELECT loser FROM `_cat_dedup`)")
        db.execSQL("UPDATE categories SET parent_id = (SELECT winner FROM `_cat_dedup` d WHERE d.loser = categories.parent_id), dirty = 1, local_rev = local_rev + 1 WHERE parent_id IN (SELECT loser FROM `_cat_dedup`)")
        // Budgets are keyed (ledger_id, category_id): drop a loser's budget when the winner already has one.
        db.execSQL("DELETE FROM budgets WHERE category_id IN (SELECT d.loser FROM `_cat_dedup` d JOIN budgets b2 ON b2.ledger_id = d.ledger_id AND b2.category_id = d.winner)")
        db.execSQL("UPDATE budgets SET category_id = (SELECT winner FROM `_cat_dedup` d WHERE d.loser = budgets.category_id), dirty = 1, local_rev = local_rev + 1 WHERE category_id IN (SELECT loser FROM `_cat_dedup`)")
        db.execSQL("UPDATE categories SET deleted = 1, dirty = 1, local_rev = local_rev + 1 WHERE id IN (SELECT loser FROM `_cat_dedup`)")
        db.execSQL("DROP TABLE IF EXISTS `_cat_dedup`")

        // Retry index creation
        try {
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `idx_categories_unique_name` ON `categories` (`ledger_id`, lower(`name`)) WHERE `deleted` = 0")
        } catch (retryError: Exception) {
            android.util.Log.e("WalletAtEase", "Still failed to create idx_categories_unique_name after dedup", retryError)
        }
    }

    try {
        // Partial unique index: recurring occurrences are unique per rule+date
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `idx_entries_recurring_occurrence` ON `entries` (`recurring_id`, `occurrence_date`) WHERE `recurring_id` IS NOT NULL")
    } catch (e: Exception) {
        android.util.Log.e("WalletAtEase", "Failed to create idx_entries_recurring_occurrence", e)
        // This index is for future use; failure is non-fatal
    }
}
