package com.app.walletiq.core.data.database

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.app.walletiq.core.model.categoryCatalog
import com.app.walletiq.core.model.categoryKey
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
    // Read currency from SharedPreferences
    val prefs = context.getSharedPreferences("finance_preferences", Context.MODE_PRIVATE)
    val currency = prefs.getString("currency", "USD") ?: "USD"

    val now = Instant.now().toEpochMilli()

    db.beginTransaction()
    try {
        // 1. Create ledgers table with one personal ledger
        db.execSQL("""
            CREATE TABLE ledgers (
                id TEXT PRIMARY KEY NOT NULL,
                type TEXT NOT NULL,
                name TEXT NOT NULL,
                emoji TEXT NOT NULL DEFAULT '🏠',
                color TEXT NOT NULL DEFAULT '',
                owner_uid TEXT NOT NULL,
                currency TEXT NOT NULL DEFAULT 'USD',
                default_category_id TEXT,
                start_date TEXT,
                end_date TEXT,
                archived INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                updated_by TEXT NOT NULL DEFAULT '',
                deleted INTEGER NOT NULL DEFAULT 0,
                dirty INTEGER NOT NULL DEFAULT 1,
                local_rev INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent())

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
        db.execSQL("""
            CREATE TABLE ledger_members (
                ledger_id TEXT NOT NULL,
                id TEXT NOT NULL,
                uid TEXT NOT NULL DEFAULT '',
                email_lower TEXT NOT NULL DEFAULT '',
                display_name TEXT NOT NULL DEFAULT '',
                role TEXT NOT NULL DEFAULT 'EDITOR',
                status TEXT NOT NULL DEFAULT 'ACTIVE',
                created_at INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                updated_by TEXT NOT NULL DEFAULT '',
                deleted INTEGER NOT NULL DEFAULT 0,
                dirty INTEGER NOT NULL DEFAULT 1,
                local_rev INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (ledger_id, id)
            )
        """.trimIndent())

        // 3. Build categories table from built-ins + customs
        db.execSQL("""
            CREATE TABLE categories (
                ledger_id TEXT NOT NULL,
                id TEXT NOT NULL,
                parent_id TEXT,
                name TEXT NOT NULL,
                icon TEXT NOT NULL DEFAULT '🏷️',
                color TEXT NOT NULL DEFAULT '',
                sort_order INTEGER NOT NULL DEFAULT 0,
                hidden INTEGER NOT NULL DEFAULT 0,
                builtin_key TEXT,
                created_at INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                updated_by TEXT NOT NULL DEFAULT '',
                deleted INTEGER NOT NULL DEFAULT 0,
                dirty INTEGER NOT NULL DEFAULT 1,
                local_rev INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (ledger_id, id)
            )
        """.trimIndent())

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

        val deletedKeys = mutableSetOf<String>()
        db.query("SELECT name_key FROM deleted_categories").use { cursor ->
            while (cursor.moveToNext()) {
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
            val parentDeleted = parentKey in deletedKeys

            insertCategory(parentName, parentKey, null, parentIcon, parentHidden, parentDeleted)

            // Insert children if any
            if (parentCat.children.isNotEmpty()) {
                val parentId = categoryNameToId[parentName]!!
                for (childCat in parentCat.children) {
                    val childName = "$parentName › ${childCat.name}"
                    val childKey = childCat.key
                    val childIcon = userIconChoices[childName] ?: childCat.emoji
                    val childHidden = childName in hiddenCategories
                    val childDeleted = childKey in deletedKeys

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
            val deleted = key in deletedKeys

            insertCategory(name, key, null, icon, hidden, deleted)
        }

        // Insert custom categories
        db.query("SELECT name, icon FROM custom_categories ORDER BY name_key").use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0)
                val icon = cursor.getString(1)
                val key = categoryKey(name)
                val deleted = key in deletedKeys

                // Determine parent_id if this is a subcategory
                val parentId = if (" › " in name) {
                    val parentName = name.substringBefore(" › ")
                    categoryNameToId[parentName]
                } else null

                insertCategory(name, null, parentId, icon, false, deleted)
            }
        }

        // 4. Create entries table and migrate old entries
        db.execSQL("""
            CREATE TABLE entries (
                id TEXT PRIMARY KEY NOT NULL,
                ledger_id TEXT NOT NULL,
                cents INTEGER NOT NULL,
                category_id TEXT NOT NULL,
                note TEXT NOT NULL,
                description TEXT NOT NULL,
                date TEXT NOT NULL,
                income INTEGER NOT NULL,
                recurring_id TEXT,
                occurrence_date TEXT,
                paid_by_member_id TEXT,
                split_mode TEXT NOT NULL DEFAULT 'NONE',
                created_at INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                updated_by TEXT NOT NULL DEFAULT '',
                deleted INTEGER NOT NULL DEFAULT 0,
                dirty INTEGER NOT NULL DEFAULT 1,
                local_rev INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent())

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

                db.insert("entries", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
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
        db.execSQL("""
            CREATE TABLE entry_splits (
                entry_id TEXT NOT NULL,
                member_id TEXT NOT NULL,
                share_cents INTEGER NOT NULL DEFAULT 0,
                share_weight INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (entry_id, member_id)
            )
        """.trimIndent())

        // 6. Create recurring table and migrate rules
        db.execSQL("""
            CREATE TABLE recurring (
                id TEXT PRIMARY KEY NOT NULL,
                ledger_id TEXT NOT NULL,
                cents INTEGER NOT NULL,
                category_id TEXT NOT NULL,
                note TEXT NOT NULL,
                start_date TEXT NOT NULL,
                frequency TEXT NOT NULL,
                active INTEGER NOT NULL,
                end_date TEXT,
                income INTEGER NOT NULL,
                effective_on TEXT,
                created_at INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                updated_by TEXT NOT NULL DEFAULT '',
                deleted INTEGER NOT NULL DEFAULT 0,
                dirty INTEGER NOT NULL DEFAULT 1,
                local_rev INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent())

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

                db.insert("recurring", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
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
        db.execSQL("""
            CREATE TABLE budgets (
                ledger_id TEXT NOT NULL,
                category_id TEXT NOT NULL,
                cents INTEGER NOT NULL,
                created_at INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                updated_by TEXT NOT NULL DEFAULT '',
                deleted INTEGER NOT NULL DEFAULT 0,
                dirty INTEGER NOT NULL DEFAULT 1,
                local_rev INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (ledger_id, category_id)
            )
        """.trimIndent())

        db.query("SELECT category, cents FROM budgets").use { cursor ->
            while (cursor.moveToNext()) {
                val categoryName = cursor.getString(0)
                val cents = cursor.getLong(1)

                val categoryId = categoryNameToId[categoryName] ?: continue

                db.insert("budgets", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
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
        db.execSQL("""
            CREATE TABLE settlements (
                id TEXT PRIMARY KEY NOT NULL,
                ledger_id TEXT NOT NULL,
                from_member_id TEXT NOT NULL,
                to_member_id TEXT NOT NULL,
                cents INTEGER NOT NULL,
                date TEXT NOT NULL,
                note TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                updated_by TEXT NOT NULL DEFAULT '',
                deleted INTEGER NOT NULL DEFAULT 0,
                dirty INTEGER NOT NULL DEFAULT 1,
                local_rev INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent())

        // 9. Create sync_state table
        db.execSQL("""
            CREATE TABLE sync_state (
                ledger_id TEXT NOT NULL,
                collection TEXT NOT NULL,
                cursor_ms INTEGER NOT NULL DEFAULT 0,
                last_success_at INTEGER NOT NULL DEFAULT 0,
                last_error TEXT,
                PRIMARY KEY (ledger_id, collection)
            )
        """.trimIndent())

        // 10. Create indexes
        createSyncIndexes(db)

        // 11. Drop old tables
        db.execSQL("DROP TABLE IF EXISTS recurring_occurrences")
        db.execSQL("DROP TABLE IF EXISTS custom_categories")
        db.execSQL("DROP TABLE IF EXISTS hidden_categories")
        db.execSQL("DROP TABLE IF EXISTS deleted_categories")
        db.execSQL("DROP TABLE IF EXISTS category_icons")

        db.setTransactionSuccessful()
    } finally {
        db.endTransaction()
    }
}

/**
 * Creates indexes including partial and expression indexes that can't be declared in Room annotations.
 * Called from both the migration and from RoomDatabase.Callback.onCreate for fresh installs.
 */
internal fun createSyncIndexes(db: SupportSQLiteDatabase) {
    // Partial unique index: no duplicate category names within a ledger (case-insensitive), excluding deleted
    db.execSQL("""
        CREATE UNIQUE INDEX idx_categories_unique_name
        ON categories(ledger_id, lower(name))
        WHERE deleted = 0
    """.trimIndent())

    // Partial unique index: recurring occurrences are unique per rule+date
    db.execSQL("""
        CREATE UNIQUE INDEX idx_entries_recurring_occurrence
        ON entries(recurring_id, occurrence_date)
        WHERE recurring_id IS NOT NULL
    """.trimIndent())

    // Standard indexes for sync queries
    db.execSQL("CREATE INDEX idx_entries_ledger_date ON entries(ledger_id, date)")
    db.execSQL("CREATE INDEX idx_entries_ledger_dirty ON entries(ledger_id, dirty)")
    db.execSQL("CREATE INDEX idx_categories_ledger_dirty ON categories(ledger_id, dirty)")
    db.execSQL("CREATE INDEX idx_recurring_ledger_dirty ON recurring(ledger_id, dirty)")
    db.execSQL("CREATE INDEX idx_settlements_ledger_dirty ON settlements(ledger_id, dirty)")
}
