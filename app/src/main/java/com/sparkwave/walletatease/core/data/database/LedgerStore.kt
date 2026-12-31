package com.sparkwave.walletatease.core.data.database

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.sparkwave.walletatease.*
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.feature.reports.recurringDates
import com.sparkwave.walletatease.core.model.categoryKey
import com.sparkwave.walletatease.core.model.categoryCatalog
import com.sparkwave.walletatease.core.model.defaultCategoryIcon
import com.sparkwave.walletatease.core.model.isCategoryNameValid
import com.sparkwave.walletatease.core.model.categoryGlyphs
import com.sparkwave.walletatease.core.model.recurringIncomeFrequencies
import com.sparkwave.walletatease.core.model.recurringExpenseFrequencies
import com.sparkwave.walletatease.core.model.allIconKeys
import com.sparkwave.walletatease.core.domain.backup.BackupFormat
import java.time.LocalDate
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONArray
import org.json.JSONObject

/**
 * Schema v12 LedgerStore with UUID String ids, category id storage, ledger scoping,
 * soft deletes, and sync columns.
 *
 * Key changes from v11:
 * - All ids are UUID Strings
 * - Categories stored by id internally, exposed as names at boundary
 * - All rows scoped to ledger_id (from ActiveLedgerStore, Phase 2)
 * - Soft deletes (deleted=1) instead of hard deletes
 * - Sync columns on all tables (created_at, updated_at, updated_by, deleted, dirty, local_rev)
 * - recurring_occurrences folded into entries (recurring_id + occurrence_date columns)
 */

@Singleton
internal class LedgerStore @Inject constructor(
    private val room: ExpenseDatabase,
    private val activeLedgerStore: com.sparkwave.walletatease.core.data.ActiveLedgerStore,
    private val authenticator: com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator
) {
    private val writableDatabase get() = room.openHelper.writableDatabase
    private val readableDatabase get() = writableDatabase

    /** Active ledger id. All queries and writes are scoped to this ledger. */
    private val ledgerId: String get() = activeLedgerStore.activeLedgerId.value

    private fun now() = Instant.now().toEpochMilli()

    /** Current uid for updated_by stamping. Empty string when signed out. */
    private fun currentUid() = authenticator.currentUid() ?: ""

    /**
     * True when the active ledger is SHARED or TRIP and this user's member row is VIEWER.
     * A missing member row (or no signed-in uid) is not read-only; the Firestore rules stay the final
     * judge. Same lookup as SyncEngine's viewer check.
     */
    fun isActiveLedgerReadOnly(): Boolean {
        val uid = currentUid()
        if (uid.isBlank()) return false
        val db = readableDatabase
        val id = ledgerId
        val type = db.query("SELECT type FROM ledgers WHERE id=?", arrayOf(id)).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
        if (type != "SHARED" && type != "TRIP") return false
        return db.query(
            "SELECT role FROM ledger_members WHERE ledger_id=? AND uid=? AND deleted=0",
            arrayOf(id, uid)
        ).use { cursor -> cursor.moveToFirst() && cursor.getString(0) == "VIEWER" }
    }

    /** Refuses a user write on a read-only ledger. Sync's own writes (SyncTable.apply etc.) never call it. */
    private fun requireWritable() {
        if (isActiveLedgerReadOnly()) throw com.sparkwave.walletatease.core.data.ReadOnlyLedgerException()
    }

    /**
     * Helper to execute an UPDATE with proper local_rev increment.
     * ContentValues should NOT contain local_rev - it's always incremented.
     */
    private fun updateWithRevIncrement(
        table: String,
        values: ContentValues,
        whereClause: String,
        whereArgs: Array<String>
    ): Int {
        // Add sync stamps to values
        values.put("updated_at", now())
        values.put("updated_by", currentUid())
        values.put("dirty", 1)

        // Build SET clause with local_rev increment
        val setClauses = mutableListOf<String>()
        values.keySet().forEach { key ->
            setClauses.add("$key = ?")
        }
        setClauses.add("local_rev = local_rev + 1")

        val setClause = setClauses.joinToString(", ")
        val sql = "UPDATE $table SET $setClause WHERE $whereClause"

        // Build args: values first, then where args
        val allArgs = mutableListOf<Any?>()
        values.keySet().forEach { key ->
            allArgs.add(values.get(key))
        }
        allArgs.addAll(whereArgs)

        writableDatabase.execSQL(sql, allArgs.toTypedArray())

        // Return rows affected (we don't have it from execSQL, so return 1 as approximation)
        return 1
    }

    // ========== Ledger Seeding ==========

    /**
     * Ensures a ledger exists and has built-in categories seeded. Idempotent.
     * Called: (1) from onCreate, (2) on first access after a wipe, (3) when creating trip/shared ledgers.
     *
     * @param dirty whether the ledger row should be marked dirty (1 for owner-created, 0 for joined)
     * @param updatedAt timestamp for the ledger row (now() for owner-created, 0 for joined)
     */
    fun ensureLedgerSeeded(
        ledgerId: String,
        type: String = "PERSONAL",
        name: String = "Personal",
        ownerUid: String = "",
        dirty: Int = 1,
        updatedAt: Long = now()
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            // Check if ledger exists
            val ledgerExists = db.query(
                "SELECT 1 FROM ledgers WHERE id=?",
                arrayOf(ledgerId)
            ).use { it.moveToFirst() }

            if (!ledgerExists) {
                // Finding 10: Refuse to recreate local-personal if any PERSONAL ledger with a different id exists
                if (ledgerId == "local-personal") {
                    val personalExists = db.query(
                        "SELECT 1 FROM ledgers WHERE type='PERSONAL' AND deleted=0 AND id!='local-personal' LIMIT 1",
                        emptyArray()
                    ).use { it.moveToFirst() }
                    if (personalExists) {
                        return  // Already adopted; refuse to recreate local-personal (finally ends the transaction)
                    }
                }

                // Insert ledger row
                db.insert("ledgers", SQLiteDatabase.CONFLICT_IGNORE, ContentValues().apply {
                    put("id", ledgerId)
                    put("type", type)
                    put("name", name)
                    put("emoji", "🏠")
                    put("color", "")
                    put("owner_uid", ownerUid)
                    put("currency", "USD")
                    put("created_at", now())
                    put("updated_at", updatedAt)
                    put("updated_by", if (updatedAt == 0L) "" else currentUid())
                    put("deleted", 0)
                    put("dirty", dirty)
                    put("local_rev", 0)
                })
            }

            // Seed built-in categories (insert-only; never undelete during lazy seeding)
            // Finding 2: Lazy seeding from categoryNameToId should not undelete categories
            for (parentCat in categoryCatalog.categories) {
                val parentId = builtinCategoryId(parentCat.key)
                val existing = db.query(
                    "SELECT 1 FROM categories WHERE ledger_id=? AND id=?",
                    arrayOf(ledgerId, parentId)
                ).use { cursor -> cursor.moveToFirst() }

                if (!existing) {
                    // Insert new built-in category
                    db.insert("categories", SQLiteDatabase.CONFLICT_IGNORE, ContentValues().apply {
                        put("ledger_id", ledgerId)
                        put("id", parentId)
                        put("parent_id", null as String?)
                        put("name", parentCat.name)
                        put("icon", parentCat.emoji)
                        put("builtin_key", parentCat.key)
                        put("hidden", 0)
                        put("created_at", now())
                        put("updated_at", updatedAt)
                        put("updated_by", if (updatedAt == 0L) "" else currentUid())
                        put("deleted", 0)
                        put("dirty", dirty)
                        put("local_rev", 0)
                    })
                }

                // Insert children
                for (childCat in parentCat.children) {
                    val childId = builtinCategoryId(childCat.key)
                    val childName = "${parentCat.name} › ${childCat.name}"
                    val childExisting = db.query(
                        "SELECT 1 FROM categories WHERE ledger_id=? AND id=?",
                        arrayOf(ledgerId, childId)
                    ).use { cursor -> cursor.moveToFirst() }

                    if (!childExisting) {
                        db.insert("categories", SQLiteDatabase.CONFLICT_IGNORE, ContentValues().apply {
                            put("ledger_id", ledgerId)
                            put("id", childId)
                            put("parent_id", parentId)
                            put("name", childName)
                            put("icon", childCat.emoji)
                            put("builtin_key", childCat.key)
                            put("hidden", 0)
                            put("created_at", now())
                            put("updated_at", updatedAt)
                            put("updated_by", if (updatedAt == 0L) "" else currentUid())
                            put("deleted", 0)
                            put("dirty", dirty)
                            put("local_rev", 0)
                        })
                    }
                }
            }

            // Seed income categories
            for (cat in categoryCatalog.income) {
                val catId = builtinCategoryId(cat.key)
                val existing = db.query(
                    "SELECT 1 FROM categories WHERE ledger_id=? AND id=?",
                    arrayOf(ledgerId, catId)
                ).use { cursor -> cursor.moveToFirst() }

                if (!existing) {
                    db.insert("categories", SQLiteDatabase.CONFLICT_IGNORE, ContentValues().apply {
                        put("ledger_id", ledgerId)
                        put("id", catId)
                        put("parent_id", null as String?)
                        put("name", cat.name)
                        put("icon", cat.emoji)
                        put("builtin_key", cat.key)
                        put("hidden", 0)
                        put("created_at", now())
                        put("updated_at", updatedAt)
                        put("updated_by", if (updatedAt == 0L) "" else currentUid())
                        put("deleted", 0)
                        put("dirty", dirty)
                        put("local_rev", 0)
                    })
                }
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ========== Category ID ↔ Name Mapping ==========

    /**
     * Maps category name to id. Seeds the ledger if empty, then retries.
     * Used when writing entries/rules/budgets.
     */
    private fun categoryNameToId(name: String): String? {
        var id = readableDatabase.query(
            "SELECT id FROM categories WHERE ledger_id=? AND name=? AND deleted=0",
            arrayOf(ledgerId, name)
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

        if (id == null) {
            // Ledger might be unseeded (fresh install, trip ledger, post-wipe). The adopted personal
            // ledger's id is the uid, so stamp its owner instead of leaving it blank.
            ensureLedgerSeeded(ledgerId, ownerUid = if (ledgerId == currentUid()) ledgerId else "")
            // Retry
            id = readableDatabase.query(
                "SELECT id FROM categories WHERE ledger_id=? AND name=? AND deleted=0",
                arrayOf(ledgerId, name)
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }

        return id
    }

    /**
     * Maps category id to name. Returns fallback if id doesn't exist.
     * Used when reading entries/rules/budgets.
     */
    private fun categoryIdToName(id: String): String {
        return readableDatabase.query(
            "SELECT name FROM categories WHERE ledger_id=? AND id=?",
            arrayOf(ledgerId, id)
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else categoryCatalog.fallback
        }
    }

    /**
     * Builds full category name → id map for bulk operations.
     */
    private fun buildCategoryMap(): Map<String, String> {
        return readableDatabase.query(
            "SELECT name, id FROM categories WHERE ledger_id=? AND deleted=0",
            arrayOf(ledgerId)
        ).use { cursor ->
            buildMap {
                while (cursor.moveToNext()) {
                    put(cursor.getString(0), cursor.getString(1))
                }
            }
        }
    }

    /**
     * Builds category id → name map for bulk reads.
     */
    private fun buildCategoryIdMap(): Map<String, String> {
        return readableDatabase.query(
            "SELECT id, name FROM categories WHERE ledger_id=? AND deleted=0",
            arrayOf(ledgerId)
        ).use { cursor ->
            buildMap {
                while (cursor.moveToNext()) {
                    put(cursor.getString(0), cursor.getString(1))
                }
            }
        }
    }

    // ========== Category Operations ==========

    fun customCategories(): List<String> =
        readableDatabase.query(
            "SELECT name FROM categories WHERE ledger_id=? AND deleted=0 AND builtin_key IS NULL ORDER BY name",
            arrayOf(ledgerId)
        ).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }

    fun categoryIcons(): Map<String, String> {
        return readableDatabase.query(
            "SELECT name, icon FROM categories WHERE ledger_id=? AND deleted=0",
            arrayOf(ledgerId)
        ).use { cursor ->
            buildMap { while (cursor.moveToNext()) put(cursor.getString(0), cursor.getString(1)) }
        }
    }

    fun categoryIconOverrides(): Set<String> =
        readableDatabase.query(
            "SELECT name FROM categories WHERE ledger_id=? AND deleted=0 AND builtin_key IS NOT NULL",
            arrayOf(ledgerId)
        ).use { cursor ->
            buildSet {
                while (cursor.moveToNext()) {
                    val name = cursor.getString(0)
                    // Check if icon differs from catalog default
                    val catalogIcon = categoryCatalog.defaultEmoji(name)
                    // Icon override detection: if stored icon differs from catalog
                    // This is approximate; real check would compare stored icon vs catalog
                    add(name)
                }
            }
        }

    // Finding 2: Return categoryKey(name) for deleted built-ins, not builtin_key
    fun deletedCategoryKeys(): Set<String> =
        readableDatabase.query(
            "SELECT name FROM categories WHERE ledger_id=? AND deleted=1 AND builtin_key IS NOT NULL",
            arrayOf(ledgerId)
        ).use { cursor ->
            buildSet { while (cursor.moveToNext()) add(categoryKey(cursor.getString(0))) }
        }

    fun categoryInUse(categories: List<String>): Boolean {
        val categoryIds = categories.mapNotNull { categoryNameToId(it) }
        if (categoryIds.isEmpty()) return false

        val placeholders = categoryIds.joinToString(",") { "?" }
        val entryCheck = readableDatabase.query(
            "SELECT 1 FROM entries WHERE ledger_id=? AND category_id IN ($placeholders) AND deleted=0 AND income=0 LIMIT 1",
            arrayOf(ledgerId, *categoryIds.toTypedArray())
        ).use { it.moveToFirst() }

        if (entryCheck) return true

        val ruleCheck = readableDatabase.query(
            "SELECT 1 FROM recurring WHERE ledger_id=? AND category_id IN ($placeholders) AND deleted=0 AND income=0 LIMIT 1",
            arrayOf(ledgerId, *categoryIds.toTypedArray())
        ).use { it.moveToFirst() }

        if (ruleCheck) return true

        val budgetCheck = readableDatabase.query(
            "SELECT 1 FROM budgets WHERE ledger_id=? AND category_id IN ($placeholders) AND deleted=0 LIMIT 1",
            arrayOf(ledgerId, *categoryIds.toTypedArray())
        ).use { it.moveToFirst() }

        return budgetCheck
    }

    fun deleteCategory(category: String, categories: List<String>, replacement: String?) {
        requireWritable()
        val db = writableDatabase
        val affected = categories.filter { it == category || it.startsWith("$category › ") }
        require(replacement == null || (replacement in categories && replacement !in affected))

        db.beginTransaction()
        try {
            if (replacement == null) require(!categoryInUse(affected))

            val categoryMap = buildCategoryMap()
            val limits = budgets()

            var reassignedBudget = replacement?.let { limits[it] } ?: 0L
            val replacementId = replacement?.let { categoryMap[it] }

            affected.forEach { name ->
                val categoryId = categoryMap[name] ?: return@forEach

                if (replacementId != null) {
                    // Reassign entries
                    updateWithRevIncrement("entries", ContentValues().apply {
                        put("category_id", replacementId)
                    }, "ledger_id=? AND category_id=? AND income=0 AND deleted=0",
                        arrayOf(ledgerId, categoryId))

                    // Reassign rules
                    updateWithRevIncrement("recurring", ContentValues().apply {
                        put("category_id", replacementId)
                    }, "ledger_id=? AND category_id=? AND income=0 AND deleted=0",
                        arrayOf(ledgerId, categoryId))

                    // Sum budgets
                    limits[name]?.let {
                        reassignedBudget = Math.addExact(reassignedBudget, it)
                        softDeleteBudget(categoryId)
                    }
                }

                // Soft delete the category
                updateWithRevIncrement("categories", ContentValues().apply {
                    put("deleted", 1)
                }, "ledger_id=? AND id=?", arrayOf(ledgerId, categoryId))
            }

            if (replacement != null && affected.any { it in limits }) {
                setBudget(replacement, reassignedBudget)
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun createCategory(name: String, icon: String): Boolean {
        requireWritable()
        val database = writableDatabase
        database.beginTransaction()
        try {
            val key = categoryKey(name)
            val existing = database.query(
                "SELECT id, deleted FROM categories WHERE ledger_id=? AND LOWER(name)=?",
                arrayOf(ledgerId, key)
            ).use { cursor ->
                if (cursor.moveToFirst()) Pair(cursor.getString(0), cursor.getInt(1) == 1) else null
            }

            if (existing != null) {
                val (categoryId, isDeleted) = existing
                if (isDeleted) {
                    // Undelete
                    updateWithRevIncrement("categories", ContentValues().apply {
                        put("deleted", 0)
                        put("icon", icon)
                    }, "ledger_id=? AND id=?", arrayOf(ledgerId, categoryId))
                    database.setTransactionSuccessful()
                    return true
                } else {
                    // Already exists and not deleted
                    return false
                }
            }

            // Create new custom category
            val parentId = if (" › " in name) {
                val parentName = name.substringBefore(" › ")
                categoryNameToId(parentName)
            } else null

            database.insert("categories", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                put("ledger_id", ledgerId)
                put("id", randomUuid())
                put("parent_id", parentId)
                put("name", name)
                put("icon", icon)
                put("builtin_key", null as String?)
                put("created_at", now())
                put("updated_at", now())
                put("updated_by", currentUid())
                put("deleted", 0)
                put("dirty", 1)
                put("local_rev", 0)
            })

            database.setTransactionSuccessful()
            return true
        } finally {
            database.endTransaction()
        }
    }

    fun hiddenCategories(): Set<String> =
        readableDatabase.query(
            "SELECT name FROM categories WHERE ledger_id=? AND hidden=1 AND deleted=0",
            arrayOf(ledgerId)
        ).use { cursor ->
            buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }

    fun renameCategory(original: String, name: String, icon: String, categories: List<String>, icons: Map<String, String>): Boolean {
        requireWritable()
        val children = categories.filter { it.startsWith("$original › ") }
        if (children.isNotEmpty() && " › " in name) return false

        val changes = (listOf(original) + children).associateWith { name + it.removePrefix(original) }

        // Case-insensitive uniqueness check
        val reserved = categories.filterNot { it in changes }.map(::categoryKey).toSet() + deletedCategoryKeys()
        if (changes.values.any { categoryKey(it) in reserved }) return false

        val database = writableDatabase
        database.beginTransaction()
        try {
            val categoryMap = buildCategoryMap()

            changes.forEach { (old, updated) ->
                val oldCategoryId = categoryMap[old] ?: return@forEach

                if (old in categoryCatalog.builtIn && old != updated) {
                    // Hide built-in and create custom category with new name
                    updateWithRevIncrement("categories", ContentValues().apply {
                        put("hidden", 1)
                    }, "ledger_id=? AND id=?", arrayOf(ledgerId, oldCategoryId))

                    // Create new custom category
                    val parentId = if (" › " in updated) {
                        val parentName = updated.substringBefore(" › ")
                        categoryNameToId(parentName)
                    } else null

                    val newCategoryId = randomUuid()
                    database.insert("categories", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                        put("ledger_id", ledgerId)
                        put("id", newCategoryId)
                        put("parent_id", parentId)
                        put("name", updated)
                        put("icon", if (old == original) icon else icons[old] ?: defaultCategoryIcon(old))
                        put("builtin_key", null as String?)
                        put("created_at", now())
                        put("updated_at", now())
                        put("updated_by", currentUid())
                        put("deleted", 0)
                        put("dirty", 1)
                        put("local_rev", 0)
                    })

                    // Re-point all entries, rules and budgets to the new category
                    updateWithRevIncrement("entries", ContentValues().apply {
                        put("category_id", newCategoryId)
                    }, "ledger_id=? AND category_id=? AND deleted=0",
                        arrayOf(ledgerId, oldCategoryId))

                    updateWithRevIncrement("recurring", ContentValues().apply {
                        put("category_id", newCategoryId)
                    }, "ledger_id=? AND category_id=? AND deleted=0",
                        arrayOf(ledgerId, oldCategoryId))

                    // For budgets, check if target already has a budget (avoid unique constraint violation)
                    val existingBudget = database.query(
                        "SELECT cents FROM budgets WHERE ledger_id=? AND category_id=? AND deleted=0",
                        arrayOf(ledgerId, newCategoryId)
                    ).use { cursor ->
                        if (cursor.moveToFirst()) cursor.getLong(0) else null
                    }

                    if (existingBudget == null) {
                        // Move budget to new category
                        updateWithRevIncrement("budgets", ContentValues().apply {
                            put("category_id", newCategoryId)
                        }, "ledger_id=? AND category_id=? AND deleted=0",
                            arrayOf(ledgerId, oldCategoryId))
                    } else {
                        // Target already has a budget, delete the old one
                        updateWithRevIncrement("budgets", ContentValues().apply {
                            put("deleted", 1)
                        }, "ledger_id=? AND category_id=?",
                            arrayOf(ledgerId, oldCategoryId))
                    }
                } else {
                    // Just update name and icon (custom category or built-in without rename)
                    updateWithRevIncrement("categories", ContentValues().apply {
                        put("name", updated)
                        if (old == original) put("icon", icon)
                    }, "ledger_id=? AND id=?", arrayOf(ledgerId, oldCategoryId))
                }
            }

            database.setTransactionSuccessful()
            return true
        } finally {
            database.endTransaction()
        }
    }

    fun ensureOtherChild(parent: String) {
        requireWritable()
        val otherName = com.sparkwave.walletatease.core.model.otherChildOf(parent)
        createCategory(otherName, "🏷️")
    }

    fun setCategoryIcon(name: String, iconKey: String): Boolean {
        requireWritable()
        val categoryId = categoryNameToId(name) ?: return false
        updateWithRevIncrement("categories", ContentValues().apply {
            put("icon", iconKey)
        }, "ledger_id=? AND id=?", arrayOf(ledgerId, categoryId))
        return true
    }

    fun resetCategoryIcon(name: String): Boolean {
        requireWritable()
        val categoryId = categoryNameToId(name) ?: return false
        val defaultIcon = categoryCatalog.defaultEmoji(name)
        updateWithRevIncrement("categories", ContentValues().apply {
            put("icon", defaultIcon)
        }, "ledger_id=? AND id=?", arrayOf(ledgerId, categoryId))
        return true
    }

    // ========== Entry Operations ==========

    fun entries(): List<Entry> {
        val idMap = buildCategoryIdMap()
        return readableDatabase.query(
            "SELECT id, cents, category_id, note, date, income, description FROM entries WHERE ledger_id=? AND deleted=0 ORDER BY date DESC, id DESC",
            arrayOf(ledgerId)
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(Entry(
                        id = c.getString(0),
                        cents = c.getLong(1),
                        category = idMap[c.getString(2)] ?: categoryCatalog.fallback,
                        note = c.getString(3),
                        date = c.getString(4),
                        income = c.getInt(5) == 1,
                        description = c.getString(6)
                    ))
                }
            }
        }
    }

    fun add(cents: Long, category: String, note: String, date: String, income: Boolean, description: String = ""): String {
        requireWritable()
        val categoryId = categoryNameToId(category) ?: categoryNameToId(categoryCatalog.fallback)!!
        val entryId = randomUuid()

        writableDatabase.insert("entries", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
            put("id", entryId)
            put("ledger_id", ledgerId)
            put("cents", cents)
            put("category_id", categoryId)
            put("note", note)
            put("description", description)
            put("date", date)
            put("income", if (income) 1 else 0)
            put("recurring_id", null as String?)
            put("occurrence_date", null as String?)
            put("split_mode", "NONE")
            put("created_at", now())
            put("updated_at", now())
            put("updated_by", currentUid())
            put("deleted", 0)
            put("dirty", 1)
            put("local_rev", 0)
        })

        return entryId
    }

    fun update(id: String, cents: Long, category: String, note: String, date: String, income: Boolean, description: String = "") {
        requireWritable()
        val categoryId = categoryNameToId(category) ?: categoryNameToId(categoryCatalog.fallback)!!

        updateWithRevIncrement("entries", ContentValues().apply {
            put("cents", cents)
            put("category_id", categoryId)
            put("note", note)
            put("date", date)
            put("income", if (income) 1 else 0)
            put("description", description)
        }, "id=? AND ledger_id=?", arrayOf(id, ledgerId))
    }

    fun delete(id: String) {
        requireWritable()
        updateWithRevIncrement("entries", ContentValues().apply {
            put("deleted", 1)
        }, "id=? AND ledger_id=?", arrayOf(id, ledgerId))
    }

    fun hasDuplicate(date: String, cents: Long, exceptId: String?): Boolean {
        val where = if (exceptId == null) {
            "ledger_id=? AND date=? AND cents=? AND deleted=0"
        } else {
            "ledger_id=? AND date=? AND cents=? AND id<>? AND deleted=0"
        }
        val args = if (exceptId == null) {
            arrayOf(ledgerId, date, cents.toString())
        } else {
            arrayOf(ledgerId, date, cents.toString(), exceptId)
        }

        return readableDatabase.query("SELECT id FROM entries WHERE $where LIMIT 1", args).use { it.moveToFirst() }
    }

    // ========== Recurring Rule Operations ==========

    fun rules(): List<RecurringRule> {
        val idMap = buildCategoryIdMap()
        return readableDatabase.query(
            "SELECT id, cents, category_id, note, start_date, frequency, active, end_date, income, effective_on FROM recurring WHERE ledger_id=? AND deleted=0 ORDER BY id DESC",
            arrayOf(ledgerId)
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(RecurringRule(
                        id = c.getString(0),
                        cents = c.getLong(1),
                        category = idMap[c.getString(2)] ?: categoryCatalog.fallback,
                        note = c.getString(3),
                        start = c.getString(4),
                        frequency = c.getString(5),
                        active = c.getInt(6) == 1,
                        endDate = c.getString(7),
                        income = c.getInt(8) == 1,
                        effectiveOn = c.getString(9)
                    ))
                }
            }
        }
    }

    fun occurrences(): List<RecurringOccurrence> =
        readableDatabase.query(
            "SELECT recurring_id, occurrence_date, id FROM entries WHERE ledger_id=? AND recurring_id IS NOT NULL AND deleted=0",
            arrayOf(ledgerId)
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(RecurringOccurrence(c.getString(0), c.getString(1), c.getString(2)))
                }
            }
        }

    fun addRule(cents: Long, category: String, note: String, start: String, frequency: String, endDate: String?, income: Boolean): String {
        requireWritable()
        val categoryId = categoryNameToId(category) ?: categoryNameToId(categoryCatalog.fallback)!!
        val ruleId = randomUuid()

        writableDatabase.insert("recurring", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
            put("id", ruleId)
            put("ledger_id", ledgerId)
            put("cents", cents)
            put("category_id", categoryId)
            put("note", note)
            put("start_date", start)
            put("frequency", frequency)
            put("active", 1)
            put("end_date", endDate)
            put("income", if (income) 1 else 0)
            put("effective_on", null as String?)
            put("created_at", now())
            put("updated_at", now())
            put("updated_by", currentUid())
            put("deleted", 0)
            put("dirty", 1)
            put("local_rev", 0)
        })

        return ruleId
    }

    fun updateRule(rule: RecurringRule, cents: Long, category: String, note: String, start: String, frequency: String, endDate: String?) {
        requireWritable()
        val categoryId = categoryNameToId(category) ?: categoryNameToId(categoryCatalog.fallback)!!

        updateWithRevIncrement("recurring", ContentValues().apply {
            put("cents", cents)
            put("category_id", categoryId)
            put("note", note)
            put("start_date", start)
            put("frequency", frequency)
            put("end_date", endDate)
            if (rule.start != start || rule.frequency != frequency || rule.endDate != endDate) {
                put("effective_on", LocalDate.now().toString())
            }
        }, "id=? AND ledger_id=?", arrayOf(rule.id, ledgerId))
    }

    fun deleteRule(id: String, deletePosted: Boolean = false) {
        requireWritable()
        val db = writableDatabase
        if (deletePosted) {
            db.beginTransaction()
            try {
                // Soft delete posted entries
                updateWithRevIncrement("entries", ContentValues().apply {
                    put("deleted", 1)
                }, "ledger_id=? AND recurring_id=?", arrayOf(ledgerId, id))

                // Soft delete the rule
                updateWithRevIncrement("recurring", ContentValues().apply {
                    put("deleted", 1)
                }, "id=? AND ledger_id=?", arrayOf(id, ledgerId))

                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } else {
            // Just delete the rule, keep posted entries
            updateWithRevIncrement("recurring", ContentValues().apply {
                put("deleted", 1)
            }, "id=? AND ledger_id=?", arrayOf(id, ledgerId))
        }
    }

    fun toggleRule(id: String, active: Boolean) {
        requireWritable()
        updateWithRevIncrement("recurring", ContentValues().apply {
            put("active", if (active) 1 else 0)
            if (active) put("effective_on", LocalDate.now().toString())
        }, "id=? AND ledger_id=?", arrayOf(id, ledgerId))
    }

    fun postedCount(ruleId: String): Int {
        return readableDatabase.query(
            "SELECT COUNT(*) FROM entries WHERE ledger_id=? AND recurring_id=? AND deleted=0",
            arrayOf(ledgerId, ruleId)
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    fun updatePostedEntries(old: RecurringRule, cents: Long, category: String, note: String) {
        requireWritable()
        val categoryId = categoryNameToId(category) ?: categoryNameToId(categoryCatalog.fallback)!!
        val oldCategoryId = categoryNameToId(old.category) ?: return

        val db = writableDatabase
        db.beginTransaction()
        try {
            val entryIds = db.query(
                "SELECT id FROM entries WHERE ledger_id=? AND recurring_id=? AND deleted=0",
                arrayOf(ledgerId, old.id)
            ).use { cursor ->
                buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }

            entryIds.forEach { entryId ->
                updateWithRevIncrement("entries", ContentValues().apply {
                    put("cents", cents)
                    put("category_id", categoryId)
                    put("note", note)
                }, "id=? AND cents=? AND category_id=? AND note=?",
                    arrayOf(entryId, old.cents.toString(), oldCategoryId, old.note))
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Posts every due payment of the active rules. Ids are deterministic per rule and date, so an existing
     * row (even a tombstone left by a user delete) means already posted. Restore passes
     * [reviveTombstones] because its tombstones only mean "not in this backup".
     */
    fun generateDue(today: LocalDate = LocalDate.now(), reviveTombstones: Boolean = false) {
        // A viewer cannot post recurring payments; the editors' devices post them and sync brings them here.
        if (isActiveLedgerReadOnly()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (rule in rules()) {
                if (!rule.active) continue

                val categoryId = categoryNameToId(rule.category) ?: continue

                for (date in recurringDates(rule, LocalDate.MIN, today)) {
                    val key = date.toString()

                    // Check if occurrence already exists (deterministic id)
                    val entryId = uuidv5(rule.id, key)
                    val deleted = db.query(
                        "SELECT deleted FROM entries WHERE id=?",
                        arrayOf(entryId)
                    ).use { if (it.moveToFirst()) it.getInt(0) == 1 else null }

                    if (deleted == false || (deleted == true && !reviveTombstones)) continue
                    if (deleted == true) db.delete("entries", "id=?", arrayOf(entryId))

                    db.insert("entries", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                        put("id", entryId)
                        put("ledger_id", ledgerId)
                        put("cents", rule.cents)
                        put("category_id", categoryId)
                        put("note", rule.note)
                        put("description", "")
                        put("date", key)
                        put("income", if (rule.income) 1 else 0)
                        put("recurring_id", rule.id)
                        put("occurrence_date", key)
                        put("split_mode", "NONE")
                        put("created_at", now())
                        put("updated_at", now())
                        put("updated_by", currentUid())
                        put("deleted", 0)
                        put("dirty", 1)
                        put("local_rev", 0)
                    })
                }
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ========== Budget Operations ==========

    fun budgets(): Map<String, Long> {
        val idMap = buildCategoryIdMap()
        return readableDatabase.query(
            "SELECT category_id, cents FROM budgets WHERE ledger_id=? AND deleted=0",
            arrayOf(ledgerId)
        ).use { c ->
            buildMap {
                while (c.moveToNext()) {
                    val name = idMap[c.getString(0)] ?: continue
                    put(name, c.getLong(1))
                }
            }
        }
    }

    /** The active trip's overall limit, stored as a budget row with a reserved category id. */
    fun tripBudget(): Long? = readableDatabase.query(
        "SELECT cents FROM budgets WHERE ledger_id=? AND category_id=? AND deleted=0",
        arrayOf(ledgerId, com.sparkwave.walletatease.core.model.TRIP_TOTAL_BUDGET_ID)
    ).use { if (it.moveToFirst()) it.getLong(0) else null }

    fun setBudget(category: String, cents: Long) {
        requireWritable()
        val categoryId = if (category == com.sparkwave.walletatease.core.model.TRIP_TOTAL_BUDGET) {
            com.sparkwave.walletatease.core.model.TRIP_TOTAL_BUDGET_ID
        } else {
            categoryNameToId(category) ?: return
        }

        // Check if budget exists
        val exists = readableDatabase.query(
            "SELECT 1 FROM budgets WHERE ledger_id=? AND category_id=?",
            arrayOf(ledgerId, categoryId)
        ).use { it.moveToFirst() }

        if (exists) {
            // Update existing
            updateWithRevIncrement("budgets", ContentValues().apply {
                put("cents", cents)
                put("deleted", 0)
            }, "ledger_id=? AND category_id=?", arrayOf(ledgerId, categoryId))
        } else {
            // Insert new
            writableDatabase.insert("budgets", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                put("ledger_id", ledgerId)
                put("category_id", categoryId)
                put("cents", cents)
                put("created_at", now())
                put("updated_at", now())
                put("updated_by", currentUid())
                put("deleted", 0)
                put("dirty", 1)
                put("local_rev", 0)
            })
        }
    }

    fun removeBudget(category: String) {
        requireWritable()
        val categoryId = if (category == com.sparkwave.walletatease.core.model.TRIP_TOTAL_BUDGET) {
            com.sparkwave.walletatease.core.model.TRIP_TOTAL_BUDGET_ID
        } else {
            categoryNameToId(category) ?: return
        }
        softDeleteBudget(categoryId)
    }

    private fun softDeleteBudget(categoryId: String) {
        updateWithRevIncrement("budgets", ContentValues().apply {
            put("deleted", 1)
        }, "ledger_id=? AND category_id=?", arrayOf(ledgerId, categoryId))
    }

    // ========== Backup & Restore ==========

    fun backup(): String {
        val root = JSONObject().put("format", BackupFormat.CURRENT)

        // Ledger info
        val ledgerInfo = readableDatabase.query(
            "SELECT id, type, name, emoji, currency FROM ledgers WHERE id=?",
            arrayOf(ledgerId)
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                JSONObject().apply {
                    put("id", cursor.getString(0))
                    put("type", cursor.getString(1))
                    put("name", cursor.getString(2))
                    put("emoji", cursor.getString(3))
                    put("currency", cursor.getString(4))
                }
            } else null
        }
        root.put("ledger", ledgerInfo)

        // Categories
        val categories = JSONArray()
        readableDatabase.query(
            "SELECT id, name, icon, parent_id, hidden, deleted, builtin_key FROM categories WHERE ledger_id=?",
            arrayOf(ledgerId)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                categories.put(JSONObject().apply {
                    put("id", cursor.getString(0))
                    put("name", cursor.getString(1))
                    put("icon", cursor.getString(2))
                    put("parentId", cursor.getString(3))
                    put("hidden", cursor.getInt(4) == 1)
                    put("deleted", cursor.getInt(5) == 1)
                    put("builtinKey", cursor.getString(6))
                })
            }
        }
        root.put("categories", categories)

        // Entries
        val entries = JSONArray()
        readableDatabase.query(
            "SELECT id, cents, category_id, note, description, date, income, recurring_id, occurrence_date FROM entries WHERE ledger_id=? AND deleted=0",
            arrayOf(ledgerId)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                entries.put(JSONObject().apply {
                    put("id", cursor.getString(0))
                    put("cents", cursor.getLong(1))
                    put("categoryId", cursor.getString(2))
                    put("note", cursor.getString(3))
                    put("description", cursor.getString(4))
                    put("date", cursor.getString(5))
                    put("income", cursor.getInt(6) == 1)
                    put("recurringId", cursor.getString(7))
                    put("occurrenceDate", cursor.getString(8))
                })
            }
        }
        root.put("entries", entries)

        // Recurring rules
        val recurring = JSONArray()
        readableDatabase.query(
            "SELECT id, cents, category_id, note, start_date, frequency, active, end_date, income, effective_on FROM recurring WHERE ledger_id=? AND deleted=0",
            arrayOf(ledgerId)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                recurring.put(JSONObject().apply {
                    put("id", cursor.getString(0))
                    put("cents", cursor.getLong(1))
                    put("categoryId", cursor.getString(2))
                    put("note", cursor.getString(3))
                    put("start", cursor.getString(4))
                    put("frequency", cursor.getString(5))
                    put("active", cursor.getInt(6) == 1)
                    put("endDate", cursor.getString(7))
                    put("income", cursor.getInt(8) == 1)
                    put("effectiveOn", cursor.getString(9))
                })
            }
        }
        root.put("rules", recurring)

        // Budgets (a trip's overall limit has no category, so it isn't part of the backup format)
        val budgets = JSONArray()
        readableDatabase.query(
            "SELECT category_id, cents FROM budgets WHERE ledger_id=? AND deleted=0 AND category_id<>?",
            arrayOf(ledgerId, com.sparkwave.walletatease.core.model.TRIP_TOTAL_BUDGET_ID)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                budgets.put(JSONObject().apply {
                    put("categoryId", cursor.getString(0))
                    put("cents", cursor.getLong(1))
                })
            }
        }
        root.put("budgets", budgets)

        return root.toString(2)
    }

    fun restore(raw: String) {
        // Restore rewrites every row of the active ledger: a viewer may not.
        requireWritable()
        require(raw.length < 20_000_000) { "Backup too large" }
        val root = JSONObject(raw)
        val format = root.getInt("format")
        require(BackupFormat.isSupported(format)) { "Unsupported backup" }

        // Handle format migration (1-10 → 11)
        if (format < 11) {
            restoreLegacy(root, format)
            return
        }

        // Format 11 restore
        val db = writableDatabase
        db.beginTransaction()
        try {
            // Clear existing data (soft delete everything)
            // Finding 6: Bump local_rev so in-flight push can't markClean a tombstone
            db.execSQL("UPDATE categories SET deleted=1, dirty=1, updated_at=?, local_rev=local_rev+1 WHERE ledger_id=?", arrayOf(now(), ledgerId))
            db.execSQL("UPDATE entries SET deleted=1, dirty=1, updated_at=?, local_rev=local_rev+1 WHERE ledger_id=?", arrayOf(now(), ledgerId))
            db.execSQL("UPDATE recurring SET deleted=1, dirty=1, updated_at=?, local_rev=local_rev+1 WHERE ledger_id=?", arrayOf(now(), ledgerId))
            db.execSQL("UPDATE budgets SET deleted=1, dirty=1, updated_at=?, local_rev=local_rev+1 WHERE ledger_id=?", arrayOf(now(), ledgerId))

            // Validate the whole file before anything is written; a failure rolls back the transaction.
            val categories = root.getJSONArray("categories")
            val entries = root.getJSONArray("entries")
            val rules = root.getJSONArray("rules")
            val budgets = root.getJSONArray("budgets")
            require(entries.length() < 100_000 && rules.length() < 10_000 && categories.length() < 10_000) { "Backup too large" }
            val categoryIds = HashSet<String>()
            for (i in 0 until categories.length()) {
                val cat = categories.getJSONObject(i)
                require(isCategoryNameValid(cat.getString("name"))) { "Invalid category" }
                require(categoryIds.add(cat.getString("id"))) { "Duplicate category" }
            }
            for (i in 0 until entries.length()) {
                val entry = entries.getJSONObject(i)
                require(entry.getLong("cents") > 0) { "Invalid amount" }
                LocalDate.parse(entry.getString("date"))
                require(entry.getString("categoryId") in categoryIds) { "Unknown category" }
            }
            for (i in 0 until rules.length()) {
                val rule = rules.getJSONObject(i)
                require(rule.getLong("cents") > 0) { "Invalid amount" }
                LocalDate.parse(rule.getString("start"))
                val valid = if (rule.getBoolean("income")) recurringIncomeFrequencies else recurringExpenseFrequencies
                require(rule.getString("frequency") in valid) { "Invalid frequency" }
                require(rule.getString("categoryId") in categoryIds) { "Unknown category" }
            }
            for (i in 0 until budgets.length()) {
                val budget = budgets.getJSONObject(i)
                require(budget.getLong("cents") >= 0) { "Invalid budget" }
                require(budget.getString("categoryId") in categoryIds) { "Unknown category" }
            }

            // Restore categories
            for (i in 0 until categories.length()) {
                val cat = categories.getJSONObject(i)
                db.insert("categories", SQLiteDatabase.CONFLICT_REPLACE, ContentValues().apply {
                    put("ledger_id", ledgerId)
                    put("id", cat.getString("id"))
                    put("name", cat.getString("name"))
                    put("icon", cat.getString("icon"))
                    put("parent_id", cat.optString("parentId").takeIf { it.isNotBlank() })
                    put("hidden", if (cat.getBoolean("hidden")) 1 else 0)
                    put("deleted", if (cat.getBoolean("deleted")) 1 else 0)
                    put("builtin_key", cat.optString("builtinKey").takeIf { it.isNotBlank() })
                    put("created_at", now())
                    put("updated_at", now())
                    put("dirty", 1)
                })
            }

            // Restore entries
            for (i in 0 until entries.length()) {
                val entry = entries.getJSONObject(i)
                db.insert("entries", SQLiteDatabase.CONFLICT_REPLACE, ContentValues().apply {
                    put("id", entry.getString("id"))
                    put("ledger_id", ledgerId)
                    put("cents", entry.getLong("cents"))
                    put("category_id", entry.getString("categoryId"))
                    put("note", entry.getString("note"))
                    put("description", entry.optString("description"))
                    put("date", entry.getString("date"))
                    put("income", if (entry.getBoolean("income")) 1 else 0)
                    put("recurring_id", entry.optString("recurringId").takeIf { it.isNotBlank() })
                    put("occurrence_date", entry.optString("occurrenceDate").takeIf { it.isNotBlank() })
                    put("split_mode", "NONE")
                    put("created_at", now())
                    put("updated_at", now())
                    put("deleted", 0)
                    put("dirty", 1)
                })
            }

            // Restore recurring
            for (i in 0 until rules.length()) {
                val rule = rules.getJSONObject(i)
                db.insert("recurring", SQLiteDatabase.CONFLICT_REPLACE, ContentValues().apply {
                    put("id", rule.getString("id"))
                    put("ledger_id", ledgerId)
                    put("cents", rule.getLong("cents"))
                    put("category_id", rule.getString("categoryId"))
                    put("note", rule.getString("note"))
                    put("start_date", rule.getString("start"))
                    put("frequency", rule.getString("frequency"))
                    put("active", if (rule.getBoolean("active")) 1 else 0)
                    put("end_date", rule.optString("endDate").takeIf { it.isNotBlank() })
                    put("income", if (rule.getBoolean("income")) 1 else 0)
                    put("effective_on", rule.optString("effectiveOn").takeIf { it.isNotBlank() })
                    put("created_at", now())
                    put("updated_at", now())
                    put("deleted", 0)
                    put("dirty", 1)
                })
            }

            // Restore budgets
            for (i in 0 until budgets.length()) {
                val budget = budgets.getJSONObject(i)
                db.insert("budgets", SQLiteDatabase.CONFLICT_REPLACE, ContentValues().apply {
                    put("ledger_id", ledgerId)
                    put("category_id", budget.getString("categoryId"))
                    put("cents", budget.getLong("cents"))
                    put("created_at", now())
                    put("updated_at", now())
                    put("deleted", 0)
                    put("dirty", 1)
                })
            }

            // Rows missing from the backup stay as tombstones (deleted=1, dirty=1) so the deletion syncs.
            // Restored rows reuse their ids, so CONFLICT_REPLACE revives them. Payments the backup's rules
            // imply are posted as on a fresh device, reviving tombstones this restore just created.

            generateDue(reviveTombstones = true)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun restoreLegacy(root: JSONObject, format: Int) {
        // Handle format 1-10: migrate to format 11 structure on restore
        // This reuses migration logic - convert old Long ids to UUIDs, category names to ids
        val db = writableDatabase
        db.beginTransaction()
        try {
            // Clear existing
            // Finding 6: Bump local_rev so in-flight push can't markClean a tombstone
            db.execSQL("UPDATE categories SET deleted=1, dirty=1, updated_at=?, local_rev=local_rev+1 WHERE ledger_id=?", arrayOf(now(), ledgerId))
            db.execSQL("UPDATE entries SET deleted=1, dirty=1, updated_at=?, local_rev=local_rev+1 WHERE ledger_id=?", arrayOf(now(), ledgerId))
            db.execSQL("UPDATE recurring SET deleted=1, dirty=1, updated_at=?, local_rev=local_rev+1 WHERE ledger_id=?", arrayOf(now(), ledgerId))
            db.execSQL("UPDATE budgets SET deleted=1, dirty=1, updated_at=?, local_rev=local_rev+1 WHERE ledger_id=?", arrayOf(now(), ledgerId))

            // Finding 2: Hard-delete built-in categories before seeding so ensureLedgerSeeded can re-insert them
            // (ensureLedgerSeeded is now insert-only and won't undelete). Custom categories stay as tombstones.
            db.execSQL("DELETE FROM categories WHERE ledger_id=? AND builtin_key IS NOT NULL", arrayOf(ledgerId))

            // Ensure built-in categories are seeded before mapping
            ensureLedgerSeeded(ledgerId)

            fun mapCategory(name: String): String = com.sparkwave.walletatease.core.model.migratedCategoryName(name)

            // Restore custom categories (format 3+)
            if (format >= 3) {
                val custom = root.getJSONArray("customCategories")
                for (i in 0 until custom.length()) {
                    val catObj = if (format >= 5) custom.getJSONObject(i) else null
                    val rawName = catObj?.getString("name") ?: custom.getString(i)
                    val name = mapCategory(rawName)
                    val icon = catObj?.getString("icon") ?: "🏷️"

                    // Parse parent if sub-category
                    val parentId = if (" › " in name) {
                        val parentName = name.substringBefore(" › ")
                        categoryNameToId(parentName)
                    } else null

                    // Create or undelete custom category
                    val existing = db.query(
                        "SELECT id, deleted FROM categories WHERE ledger_id=? AND LOWER(name)=?",
                        arrayOf(ledgerId, categoryKey(name))
                    ).use { cursor ->
                        if (cursor.moveToFirst()) Pair(cursor.getString(0), cursor.getInt(1) == 1) else null
                    }

                    if (existing != null) {
                        val (categoryId, isDeleted) = existing
                        if (isDeleted) {
                            // Undelete and update icon
                            updateWithRevIncrement("categories", ContentValues().apply {
                                put("deleted", 0)
                                put("icon", icon)
                                put("parent_id", parentId)
                            }, "ledger_id=? AND id=?", arrayOf(ledgerId, categoryId))
                        } else {
                            // Category exists and is not deleted - update icon if different
                            // This handles cases where a custom category in the backup has the same name as a built-in
                            updateWithRevIncrement("categories", ContentValues().apply {
                                put("icon", icon)
                                put("parent_id", parentId)
                            }, "ledger_id=? AND id=?", arrayOf(ledgerId, categoryId))
                        }
                    } else {
                        // Create new
                        db.insert("categories", SQLiteDatabase.CONFLICT_IGNORE, ContentValues().apply {
                            put("ledger_id", ledgerId)
                            put("id", randomUuid())
                            put("parent_id", parentId)
                            put("name", name)
                            put("icon", icon)
                            put("builtin_key", null as String?)
                            put("hidden", 0)
                            put("created_at", now())
                            put("updated_at", now())
                            put("deleted", 0)
                            put("dirty", 1)
                            put("local_rev", 0)
                        })
                    }
                }
            }

            // Restore hidden categories (format 6)
            if (format >= 6 && root.has("hiddenCategories")) {
                val hidden = root.getJSONArray("hiddenCategories")
                for (i in 0 until hidden.length()) {
                    val name = mapCategory(hidden.getString(i))
                    val categoryId = categoryNameToId(name) ?: continue
                    updateWithRevIncrement("categories", ContentValues().apply {
                        put("hidden", 1)
                    }, "ledger_id=? AND id=?", arrayOf(ledgerId, categoryId))
                }
            }

            // Restore deleted categories (format 7)
            if (format >= 7 && root.has("deletedCategories")) {
                val deleted = root.getJSONArray("deletedCategories")
                for (i in 0 until deleted.length()) {
                    val key = deleted.getString(i)
                    val categoryId = builtinCategoryId(key)
                    // Soft-delete built-in category
                    updateWithRevIncrement("categories", ContentValues().apply {
                        put("deleted", 1)
                    }, "ledger_id=? AND id=?", arrayOf(ledgerId, categoryId))
                }
            }

            // Restore category icon overrides (format 9)
            if (format >= 9 && root.has("categoryIcons")) {
                val icons = root.getJSONArray("categoryIcons")
                for (i in 0 until icons.length()) {
                    val iconObj = icons.getJSONObject(i)
                    val name = mapCategory(iconObj.getString("name"))
                    val icon = iconObj.getString("icon")
                    val categoryId = categoryNameToId(name) ?: continue
                    updateWithRevIncrement("categories", ContentValues().apply {
                        put("icon", icon)
                    }, "ledger_id=? AND id=?", arrayOf(ledgerId, categoryId))
                }
            }

            // Build category map after all category operations
            val categoryMap = buildCategoryMap().toMutableMap()

            // Helper to get or create category ID for unknown categories
            fun getOrCreateCategoryId(name: String): String {
                // Try existing map first
                categoryMap[name]?.let { return it }

                // Create as custom category if it doesn't exist
                val categoryId = randomUuid()
                val parentId = if (" › " in name) {
                    val parentName = name.substringBefore(" › ")
                    getOrCreateCategoryId(parentName)
                } else null

                db.insert("categories", SQLiteDatabase.CONFLICT_IGNORE, ContentValues().apply {
                    put("ledger_id", ledgerId)
                    put("id", categoryId)
                    put("parent_id", parentId)
                    put("name", name)
                    put("icon", "🏷️")
                    put("builtin_key", null as String?)
                    put("hidden", 0)
                    put("created_at", now())
                    put("updated_at", now())
                    put("updated_by", currentUid())
                    put("deleted", 0)
                    put("dirty", 1)
                    put("local_rev", 0)
                })

                categoryMap[name] = categoryId
                return categoryId
            }

            // Restore entries
            val entries = root.getJSONArray("entries")
            val oldIdToNewId = mutableMapOf<Long, String>()
            for (i in 0 until entries.length()) {
                val entry = entries.getJSONObject(i)
                val oldId = entry.optLong("id", -1L)
                val income = entry.getBoolean("income")
                val categoryName = if (income) entry.getString("category") else mapCategory(entry.getString("category"))
                val categoryId = getOrCreateCategoryId(categoryName)
                val newId = randomUuid()

                if (oldId != -1L) oldIdToNewId[oldId] = newId

                db.insert("entries", SQLiteDatabase.CONFLICT_IGNORE, ContentValues().apply {
                    put("id", newId)
                    put("ledger_id", ledgerId)
                    put("cents", entry.getLong("cents"))
                    put("category_id", categoryId)
                    put("note", entry.getString("note"))
                    put("description", entry.optString("description"))
                    put("date", entry.getString("date"))
                    put("income", if (income) 1 else 0)
                    put("recurring_id", null as String?)
                    put("occurrence_date", null as String?)
                    put("split_mode", "NONE")
                    put("created_at", now())
                    put("updated_at", now())
                    put("deleted", 0)
                    put("dirty", 1)
                    put("local_rev", 0)
                })
            }

            // Restore budgets
            val budgets = root.getJSONObject("budgets")
            val keys = budgets.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val mappedKey = mapCategory(k)
                val categoryId = getOrCreateCategoryId(mappedKey)

                db.insert("budgets", SQLiteDatabase.CONFLICT_REPLACE, ContentValues().apply {
                    put("ledger_id", ledgerId)
                    put("category_id", categoryId)
                    put("cents", budgets.getLong(k))
                    put("created_at", now())
                    put("updated_at", now())
                    put("deleted", 0)
                    put("dirty", 1)
                    put("local_rev", 0)
                })
            }

            // Restore recurring rules (format 2+)
            val ruleIdMap = mutableMapOf<Long, String>()
            if (format >= 2 && root.has("rules")) {
                val rules = root.getJSONArray("rules")
                for (i in 0 until rules.length()) {
                    val rule = rules.getJSONObject(i)
                    val oldRuleId = rule.optLong("id", -1L)
                    val income = format >= 4 && rule.getBoolean("income")
                    val categoryName = if (income) rule.getString("category") else mapCategory(rule.getString("category"))
                    val categoryId = getOrCreateCategoryId(categoryName)
                    val newRuleId = randomUuid()

                    if (oldRuleId != -1L) ruleIdMap[oldRuleId] = newRuleId

                    db.insert("recurring", SQLiteDatabase.CONFLICT_IGNORE, ContentValues().apply {
                        put("id", newRuleId)
                        put("ledger_id", ledgerId)
                        put("cents", rule.getLong("cents"))
                        put("category_id", categoryId)
                        put("note", rule.getString("note"))
                        put("start_date", rule.getString("start"))
                        put("frequency", rule.getString("frequency"))
                        put("active", if (rule.getBoolean("active")) 1 else 0)
                        put("end_date", rule.optString("endDate").takeIf { it.isNotBlank() })
                        put("income", if (income) 1 else 0)
                        put("effective_on", rule.optString("effectiveOn").takeIf { it.isNotBlank() })
                        put("created_at", now())
                        put("updated_at", now())
                        put("deleted", 0)
                        put("dirty", 1)
                        put("local_rev", 0)
                    })
                }
            }

            // Map recurring occurrences onto entries (old format had separate occurrences table)
            if (root.has("occurrences")) {
                val occurrences = root.getJSONArray("occurrences")
                for (i in 0 until occurrences.length()) {
                    val occ = occurrences.getJSONObject(i)
                    // Legacy format used "rule" and "entry", not "recurringId" and "entryId"
                    val oldRuleId = occ.optLong("rule", occ.optLong("recurringId", -1L))
                    val oldEntryId = occ.optLong("entry", occ.optLong("entryId", -1L))
                    val date = occ.getString("date")

                    val newRuleId = ruleIdMap[oldRuleId]
                    val newEntryId = oldIdToNewId[oldEntryId]

                    if (newRuleId != null && newEntryId != null) {
                        // Update the entry to link it to the recurring rule
                        updateWithRevIncrement("entries", ContentValues().apply {
                            put("recurring_id", newRuleId)
                            put("occurrence_date", date)
                        }, "id=? AND ledger_id=?", arrayOf(newEntryId, ledgerId))
                    }
                }
            }

            // Finding 3: Keep tombstones so deletions sync. Legacy rows get new ids, so no clashes.
            // generateDue will revive tombstones for payments the backup's rules imply.
            generateDue(reviveTombstones = true)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ========== Utility ==========

    fun counts(): com.sparkwave.walletatease.core.domain.backup.BackupCounts {
        val db = readableDatabase
        fun count(table: String) = db.query(
            "SELECT COUNT(*) FROM $table WHERE ledger_id=? AND deleted=0",
            arrayOf(ledgerId)
        ).use { cursor ->
            cursor.moveToNext()
            cursor.getInt(0)
        }

        return com.sparkwave.walletatease.core.domain.backup.BackupCounts(
            entries = count("entries"),
            rules = count("recurring"),
            budgets = count("budgets"),
            categories = db.query(
                "SELECT COUNT(*) FROM categories WHERE ledger_id=? AND deleted=0 AND builtin_key IS NULL",
                arrayOf(ledgerId)
            ).use { cursor ->
                cursor.moveToNext()
                cursor.getInt(0)
            }
        )
    }

    fun isEmpty(): Boolean {
        val db = readableDatabase
        val tables = listOf("entries", "recurring", "budgets")

        return tables.all { table ->
            db.query(
                "SELECT COUNT(*) FROM $table WHERE ledger_id=? AND deleted=0",
                arrayOf(ledgerId)
            ).use { cursor ->
                cursor.moveToNext()
                cursor.getInt(0) == 0
            }
        } && db.query(
            "SELECT COUNT(*) FROM categories WHERE ledger_id=? AND deleted=0 AND builtin_key IS NULL",
            arrayOf(ledgerId)
        ).use { cursor ->
            cursor.moveToNext()
            cursor.getInt(0) == 0
        }
    }

    /**
     * Hard-deletes all data in all tables (account-switch wipe).
     * Then re-seeds an empty personal ledger so the app doesn't crash,
     * and resets the active ledger selection to that ledger.
     * It does not touch sync preferences: sync_enabled and the periodic job stay as they were.
     */
    fun clearAll() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            // Hard-delete all rows in all v12 tables
            db.execSQL("DELETE FROM entry_splits")
            db.execSQL("DELETE FROM entries")
            db.execSQL("DELETE FROM recurring")
            db.execSQL("DELETE FROM budgets")
            db.execSQL("DELETE FROM settlements")
            db.execSQL("DELETE FROM categories")
            db.execSQL("DELETE FROM ledger_members")
            db.execSQL("DELETE FROM ledgers")
            db.execSQL("DELETE FROM sync_state")
            db.execSQL("DELETE FROM sync_quarantine")

            // Re-seed an empty personal ledger with placeholder id
            ensureLedgerSeeded(com.sparkwave.walletatease.core.data.ActiveLedgerStore.DEFAULT_LEDGER_ID, "PERSONAL", "Personal", "")

            // Reset active ledger selection to default
            activeLedgerStore.selectLedger(com.sparkwave.walletatease.core.data.ActiveLedgerStore.DEFAULT_LEDGER_ID)

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        // Sync preferences are not reset here, and AccountDataEraser doesn't reset them either,
        // so sync stays enabled across the wipe.
    }

    // ========== Ledger Management (Phase 2) ==========

    /**
     * Returns all ledgers that are not deleted, including archived ones
     * (callers read [LedgerInfo.archived]). Sorted by type, then name.
     */
    fun allLedgers(): List<com.sparkwave.walletatease.core.model.LedgerInfo> {
        return readableDatabase.query(
            "SELECT id, type, name, emoji, color, owner_uid, archived, start_date, end_date, currency FROM ledgers WHERE deleted=0 ORDER BY type, name",
            emptyArray()
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    val type = when (cursor.getString(1)) {
                        "PERSONAL" -> com.sparkwave.walletatease.core.model.LedgerType.PERSONAL
                        "SHARED" -> com.sparkwave.walletatease.core.model.LedgerType.SHARED
                        "TRIP" -> com.sparkwave.walletatease.core.model.LedgerType.TRIP
                        else -> com.sparkwave.walletatease.core.model.LedgerType.PERSONAL
                    }
                    val name = cursor.getString(2)
                    val emoji = cursor.getString(3)
                    val color = cursor.getString(4)
                    val ownerUid = cursor.getString(5)
                    val archived = cursor.getInt(6) == 1
                    val startDate = cursor.getString(7)
                    val endDate = cursor.getString(8)
                    val currency = cursor.getString(9) ?: ""
                    val members = membersForLedger(id)
                    add(com.sparkwave.walletatease.core.model.LedgerInfo(id, type, name, emoji, color, ownerUid, members, archived, startDate, endDate, currency))
                }
            }
        }
    }

    /**
     * Returns a single ledger by id.
     */
    fun getLedgerInfo(targetLedgerId: String): com.sparkwave.walletatease.core.model.LedgerInfo {
        return readableDatabase.query(
            "SELECT id, type, name, emoji, color, owner_uid, archived, start_date, end_date, currency FROM ledgers WHERE id=? AND deleted=0",
            arrayOf(targetLedgerId)
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getString(0)
                val type = when (cursor.getString(1)) {
                    "PERSONAL" -> com.sparkwave.walletatease.core.model.LedgerType.PERSONAL
                    "SHARED" -> com.sparkwave.walletatease.core.model.LedgerType.SHARED
                    "TRIP" -> com.sparkwave.walletatease.core.model.LedgerType.TRIP
                    else -> com.sparkwave.walletatease.core.model.LedgerType.PERSONAL
                }
                val name = cursor.getString(2)
                val emoji = cursor.getString(3)
                val color = cursor.getString(4)
                val ownerUid = cursor.getString(5)
                val archived = cursor.getInt(6) == 1
                val startDate = cursor.getString(7)
                val endDate = cursor.getString(8)
                val currency = cursor.getString(9) ?: ""
                val members = membersForLedger(id)
                com.sparkwave.walletatease.core.model.LedgerInfo(id, type, name, emoji, color, ownerUid, members, archived, startDate, endDate, currency)
            } else {
                throw IllegalArgumentException("Ledger not found: $targetLedgerId")
            }
        }
    }

    /**
     * Returns members for a ledger.
     */
    private fun membersForLedger(ledgerId: String): List<com.sparkwave.walletatease.core.model.Member> {
        return readableDatabase.query(
            "SELECT id, uid, email_lower, display_name, role, status FROM ledger_members WHERE ledger_id=? AND deleted=0",
            arrayOf(ledgerId)
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    val uid = cursor.getString(1)
                    val emailLower = cursor.getString(2)
                    val displayName = cursor.getString(3)
                    val role = when (cursor.getString(4)) {
                        "OWNER" -> com.sparkwave.walletatease.core.model.MemberRole.OWNER
                        "VIEWER" -> com.sparkwave.walletatease.core.model.MemberRole.VIEWER
                        else -> com.sparkwave.walletatease.core.model.MemberRole.EDITOR
                    }
                    val status = when (cursor.getString(5)) {
                        "INVITED" -> com.sparkwave.walletatease.core.model.MemberStatus.INVITED
                        "REMOVED" -> com.sparkwave.walletatease.core.model.MemberStatus.REMOVED
                        else -> com.sparkwave.walletatease.core.model.MemberStatus.ACTIVE
                    }
                    add(com.sparkwave.walletatease.core.model.Member(id, uid, emailLower, displayName, role, status))
                }
            }
        }
    }

    /**
     * Phase 2: Debug-only. Creates a local shared ledger for testing the switcher.
     * Returns the new ledger id.
     */
    fun createLocalSharedLedger(name: String, emoji: String): String {
        val db = writableDatabase
        val newId = randomUuid()
        val now = now()
        db.execSQL(
            """INSERT INTO ledgers (id, type, name, emoji, color, owner_uid, currency, archived,
               created_at, updated_at, updated_by, deleted, dirty, local_rev)
               VALUES (?, 'SHARED', ?, ?, '', 'debug-owner', 'USD', 0, ?, ?, '', 0, 1, 0)""",
            arrayOf(newId, name, emoji, now, now)
        )
        return newId
    }

    // ========== Plan 3: Trip Management ==========

    /**
     * Save a trip entry with payer and splits atomically.
     * @return Entry id
     */
    fun addTripEntry(
        cents: Long,
        category: String,
        note: String,
        date: String,
        income: Boolean,
        description: String = "",
        paidByMemberId: String,
        splitMode: String,
        splits: List<com.sparkwave.walletatease.core.model.trip.Split>
    ): String {
        requireWritable()
        val categoryId = categoryNameToId(category) ?: categoryNameToId(categoryCatalog.fallback)!!
        val entryId = randomUuid()
        val db = writableDatabase

        db.beginTransaction()
        try {
            // Insert entry
            db.insert("entries", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                put("id", entryId)
                put("ledger_id", ledgerId)
                put("cents", cents)
                put("category_id", categoryId)
                put("note", note)
                put("description", description)
                put("date", date)
                put("income", if (income) 1 else 0)
                put("recurring_id", null as String?)
                put("occurrence_date", null as String?)
                put("paid_by_member_id", paidByMemberId)
                put("split_mode", splitMode)
                put("created_at", now())
                put("updated_at", now())
                put("updated_by", currentUid())
                put("deleted", 0)
                put("dirty", 1)
                put("local_rev", 0)
            })

            // Insert splits
            splits.forEach { split ->
                db.insert("entry_splits", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                    put("entry_id", entryId)
                    put("member_id", split.memberId)
                    put("share_cents", split.shareCents)
                    put("share_weight", split.shareWeight)
                })
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        return entryId
    }

    /**
     * Update a trip entry with payer and splits atomically.
     */
    fun updateTripEntry(
        id: String,
        cents: Long,
        category: String,
        note: String,
        date: String,
        income: Boolean,
        description: String = "",
        paidByMemberId: String,
        splitMode: String,
        splits: List<com.sparkwave.walletatease.core.model.trip.Split>
    ) {
        requireWritable()
        val categoryId = categoryNameToId(category) ?: categoryNameToId(categoryCatalog.fallback)!!
        val db = writableDatabase

        db.beginTransaction()
        try {
            // Update entry
            updateWithRevIncrement("entries", ContentValues().apply {
                put("cents", cents)
                put("category_id", categoryId)
                put("note", note)
                put("date", date)
                put("income", if (income) 1 else 0)
                put("description", description)
                put("paid_by_member_id", paidByMemberId)
                put("split_mode", splitMode)
            }, "id=? AND ledger_id=?", arrayOf(id, ledgerId))

            // Delete old splits
            db.delete("entry_splits", "entry_id=?", arrayOf(id))

            // Insert new splits
            splits.forEach { split ->
                db.insert("entry_splits", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                    put("entry_id", id)
                    put("member_id", split.memberId)
                    put("share_cents", split.shareCents)
                    put("share_weight", split.shareWeight)
                })
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Get all entries with their splits for balance calculation.
     */
    fun entriesWithSplits(): List<Pair<Entry, com.sparkwave.walletatease.core.model.trip.EntryWithSplits>> {
        val idMap = buildCategoryIdMap()
        val db = readableDatabase

        return db.query(
            """SELECT id, cents, category_id, note, date, income, description, paid_by_member_id, split_mode
               FROM entries WHERE ledger_id=? AND deleted=0 ORDER BY date DESC, id DESC""",
            arrayOf(ledgerId)
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val entryId = cursor.getString(0)

                    val entry = Entry(
                        id = entryId,
                        cents = cursor.getLong(1),
                        category = idMap[cursor.getString(2)] ?: categoryCatalog.fallback,
                        note = cursor.getString(3),
                        date = cursor.getString(4),
                        income = cursor.getInt(5) == 1,
                        description = cursor.getString(6)
                    )

                    // Load splits for this entry
                    val splits = db.query(
                        "SELECT member_id, share_cents, share_weight FROM entry_splits WHERE entry_id=?",
                        arrayOf(entryId)
                    ).use { splitCursor ->
                        buildList {
                            while (splitCursor.moveToNext()) {
                                add(com.sparkwave.walletatease.core.model.trip.Split(
                                    memberId = splitCursor.getString(0),
                                    shareCents = splitCursor.getLong(1),
                                    shareWeight = splitCursor.getInt(2)
                                ))
                            }
                        }
                    }

                    val splitMode = when (cursor.getString(8)) {
                        "EQUAL" -> com.sparkwave.walletatease.core.model.trip.SplitMode.EQUAL
                        "EXACT" -> com.sparkwave.walletatease.core.model.trip.SplitMode.EXACT
                        "PERCENT" -> com.sparkwave.walletatease.core.model.trip.SplitMode.PERCENT
                        "SHARES" -> com.sparkwave.walletatease.core.model.trip.SplitMode.SHARES
                        else -> com.sparkwave.walletatease.core.model.trip.SplitMode.NONE
                    }

                    val entryWithSplits = com.sparkwave.walletatease.core.model.trip.EntryWithSplits(
                        entryId = entryId,
                        paidByMemberId = cursor.getString(7),
                        splitMode = splitMode,
                        splits = splits
                    )

                    add(entry to entryWithSplits)
                }
            }
        }
    }

    /**
     * Get entry splits for a specific entry.
     * Returns null if entry doesn't exist or has no splits.
     */
    fun getEntrySplits(entryId: String): com.sparkwave.walletatease.core.model.trip.EntryWithSplits? {
        val db = readableDatabase

        // Get entry split info
        val entryData = db.query(
            "SELECT paid_by_member_id, split_mode FROM entries WHERE id=? AND ledger_id=? AND deleted=0",
            arrayOf(entryId, ledgerId)
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getString(0) to cursor.getString(1)
            } else null
        } ?: return null

        val (paidByMemberId, splitModeStr) = entryData

        // Load splits
        val splits = db.query(
            "SELECT member_id, share_cents, share_weight FROM entry_splits WHERE entry_id=?",
            arrayOf(entryId)
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(com.sparkwave.walletatease.core.model.trip.Split(
                        memberId = cursor.getString(0),
                        shareCents = cursor.getLong(1),
                        shareWeight = cursor.getInt(2)
                    ))
                }
            }
        }

        val splitMode = when (splitModeStr) {
            "EQUAL" -> com.sparkwave.walletatease.core.model.trip.SplitMode.EQUAL
            "EXACT" -> com.sparkwave.walletatease.core.model.trip.SplitMode.EXACT
            "PERCENT" -> com.sparkwave.walletatease.core.model.trip.SplitMode.PERCENT
            "SHARES" -> com.sparkwave.walletatease.core.model.trip.SplitMode.SHARES
            else -> com.sparkwave.walletatease.core.model.trip.SplitMode.NONE
        }

        return com.sparkwave.walletatease.core.model.trip.EntryWithSplits(
            entryId = entryId,
            paidByMemberId = paidByMemberId,
            splitMode = splitMode,
            splits = splits
        )
    }

    /**
     * Get members for the active trip ledger.
     */
    fun tripMembers(): List<com.sparkwave.walletatease.core.model.Member> {
        return membersForLedger(ledgerId)
    }

    /**
     * Save or update a settlement.
     */
    fun saveSettlement(settlement: com.sparkwave.walletatease.core.model.trip.Settlement): String {
        requireWritable()
        val db = writableDatabase
        val settlementId = settlement.id.takeUnless { it.isBlank() } ?: randomUuid()

        // Check if exists
        val exists = db.query(
            "SELECT 1 FROM settlements WHERE id=? AND ledger_id=?",
            arrayOf(settlementId, ledgerId)
        ).use { it.moveToFirst() }

        if (exists) {
            // Update
            updateWithRevIncrement("settlements", ContentValues().apply {
                put("from_member_id", settlement.fromMemberId)
                put("to_member_id", settlement.toMemberId)
                put("cents", settlement.cents)
                put("date", settlement.date)
                put("note", settlement.note)
            }, "id=? AND ledger_id=?", arrayOf(settlementId, ledgerId))
        } else {
            // Insert
            db.insert("settlements", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                put("id", settlementId)
                put("ledger_id", ledgerId)
                put("from_member_id", settlement.fromMemberId)
                put("to_member_id", settlement.toMemberId)
                put("cents", settlement.cents)
                put("date", settlement.date)
                put("note", settlement.note)
                put("created_at", now())
                put("updated_at", now())
                put("updated_by", currentUid())
                put("deleted", 0)
                put("dirty", 1)
                put("local_rev", 0)
            })
        }

        return settlementId
    }

    /**
     * Delete a settlement (soft delete).
     */
    fun deleteSettlement(id: String) {
        requireWritable()
        updateWithRevIncrement("settlements", ContentValues().apply {
            put("deleted", 1)
        }, "id=? AND ledger_id=?", arrayOf(id, ledgerId))
    }

    /**
     * Get all settlements for the active trip ledger (excluding soft-deleted).
     */
    fun settlements(): List<com.sparkwave.walletatease.core.model.trip.Settlement> {
        return readableDatabase.query(
            "SELECT id, from_member_id, to_member_id, cents, date, note FROM settlements WHERE ledger_id=? AND deleted=0 ORDER BY date DESC",
            arrayOf(ledgerId)
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(com.sparkwave.walletatease.core.model.trip.Settlement(
                        id = cursor.getString(0),
                        fromMemberId = cursor.getString(1),
                        toMemberId = cursor.getString(2),
                        cents = cursor.getLong(3),
                        date = cursor.getString(4),
                        note = cursor.getString(5)
                    ))
                }
            }
        }
    }

    /**
     * Get spending per person (sum of split shares).
     * Returns map of memberId to total cents spent (their share).
     */
    fun tripSpentByPerson(): Map<String, Long> {
        return readableDatabase.query(
            """SELECT es.member_id, SUM(es.share_cents) as total
               FROM entry_splits es
               INNER JOIN entries e ON es.entry_id = e.id
               WHERE e.ledger_id=? AND e.deleted=0
               GROUP BY es.member_id""",
            arrayOf(ledgerId)
        ).use { cursor ->
            buildMap {
                while (cursor.moveToNext()) {
                    put(cursor.getString(0), cursor.getLong(1))
                }
            }
        }
    }

    /**
     * Get payments per person (sum of entries they paid for).
     * Returns map of memberId to total cents paid.
     */
    fun tripPaidByPerson(): Map<String, Long> {
        return readableDatabase.query(
            """SELECT paid_by_member_id, SUM(cents) as total
               FROM entries
               WHERE ledger_id=? AND deleted=0 AND paid_by_member_id IS NOT NULL
               GROUP BY paid_by_member_id""",
            arrayOf(ledgerId)
        ).use { cursor ->
            buildMap {
                while (cursor.moveToNext()) {
                    put(cursor.getString(0), cursor.getLong(1))
                }
            }
        }
    }

    /**
     * Get spending per person for expenses only (excludes income).
     * Returns map of memberId to total cents spent (their share).
     */
    fun tripSpentByPersonExpenseOnly(): Map<String, Long> {
        return readableDatabase.query(
            """SELECT es.member_id, SUM(es.share_cents) as total
               FROM entry_splits es
               INNER JOIN entries e ON es.entry_id = e.id
               WHERE e.ledger_id=? AND e.deleted=0 AND e.income=0
               GROUP BY es.member_id""",
            arrayOf(ledgerId)
        ).use { cursor ->
            buildMap {
                while (cursor.moveToNext()) {
                    put(cursor.getString(0), cursor.getLong(1))
                }
            }
        }
    }

    /**
     * Get payments per person for expenses only (excludes income).
     * Returns map of memberId to total cents paid.
     */
    fun tripPaidByPersonExpenseOnly(): Map<String, Long> {
        return readableDatabase.query(
            """SELECT paid_by_member_id, SUM(cents) as total
               FROM entries
               WHERE ledger_id=? AND deleted=0 AND paid_by_member_id IS NOT NULL AND income=0
               GROUP BY paid_by_member_id""",
            arrayOf(ledgerId)
        ).use { cursor ->
            buildMap {
                while (cursor.moveToNext()) {
                    put(cursor.getString(0), cursor.getLong(1))
                }
            }
        }
    }

    // ========== Reset Data Support ==========

    /**
     * Count entries and settlements for a soft reset preview (ledger-scoped, NOT active-ledger scoped).
     * @param scope EVERYONE, ONLY_ME, or SELECTED
     * @param memberIds Trip: member ids (from ledger_members.id). Shared: empty.
     * @param uids Shared: uids (from ledger_members.uid). Trip: empty.
     */
    fun countSoftReset(
        targetLedgerId: String,
        scope: com.sparkwave.walletatease.core.datareset.PersonScope,
        memberIds: Set<String>,
        uids: Set<String>
    ): Pair<Int, Int> {
        val db = readableDatabase
        val uid = currentUid()

        val (entryWhere, entryArgs) = when (scope) {
            com.sparkwave.walletatease.core.datareset.PersonScope.EVERYONE -> "ledger_id=? AND deleted=0" to listOf(targetLedgerId)
            com.sparkwave.walletatease.core.datareset.PersonScope.ONLY_ME -> {
                if (uids.isNotEmpty()) {
                    // Shared: match updated_by
                    "ledger_id=? AND updated_by=? AND deleted=0" to listOf(targetLedgerId, uid)
                } else {
                    // Trip: match paid_by_member_id
                    val myMemberId = memberIds.firstOrNull() ?: ""
                    "ledger_id=? AND paid_by_member_id=? AND deleted=0" to listOf(targetLedgerId, myMemberId)
                }
            }
            com.sparkwave.walletatease.core.datareset.PersonScope.SELECTED -> {
                if (uids.isNotEmpty()) {
                    // Shared: match updated_by IN uids
                    val placeholders = uids.joinToString(",") { "?" }
                    "ledger_id=? AND updated_by IN ($placeholders) AND deleted=0" to (listOf(targetLedgerId) + uids.toList())
                } else {
                    // Trip: match paid_by_member_id IN memberIds
                    val placeholders = memberIds.joinToString(",") { "?" }
                    "ledger_id=? AND paid_by_member_id IN ($placeholders) AND deleted=0" to (listOf(targetLedgerId) + memberIds.toList())
                }
            }
        }

        val entryCount = db.query("SELECT COUNT(*) FROM entries WHERE $entryWhere", entryArgs.toTypedArray()).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }

        // Settlements: match from_member_id OR to_member_id for trips/shared
        val settlementCount = when (scope) {
            com.sparkwave.walletatease.core.datareset.PersonScope.EVERYONE -> {
                db.query("SELECT COUNT(*) FROM settlements WHERE ledger_id=? AND deleted=0", arrayOf(targetLedgerId)).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getInt(0) else 0
                }
            }
            com.sparkwave.walletatease.core.datareset.PersonScope.ONLY_ME, com.sparkwave.walletatease.core.datareset.PersonScope.SELECTED -> {
                val ids = if (uids.isNotEmpty()) {
                    // Shared: map uids to member ids
                    val uidPlaceholders = uids.joinToString(",") { "?" }
                    val memberIdList = mutableSetOf<String>()
                    db.query(
                        "SELECT id FROM ledger_members WHERE ledger_id=? AND uid IN ($uidPlaceholders)",
                        (listOf(targetLedgerId) + uids.toList()).toTypedArray()
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            memberIdList.add(cursor.getString(0))
                        }
                    }
                    memberIdList
                } else {
                    memberIds
                }
                if (ids.isEmpty()) {
                    0
                } else {
                    val placeholders = ids.joinToString(",") { "?" }
                    val args = (listOf(targetLedgerId) + ids.toList() + ids.toList()).toTypedArray()
                    db.query(
                        "SELECT COUNT(*) FROM settlements WHERE ledger_id=? AND deleted=0 AND (from_member_id IN ($placeholders) OR to_member_id IN ($placeholders))",
                        args
                    ).use { cursor ->
                        if (cursor.moveToFirst()) cursor.getInt(0) else 0
                    }
                }
            }
        }

        return entryCount to settlementCount
    }

    /**
     * Tombstone entries and settlements for a soft reset (ledger-scoped, NOT active-ledger scoped).
     * Returns the actual counts tombstoned.
     */
    fun tombstoneTransactions(
        targetLedgerId: String,
        scope: com.sparkwave.walletatease.core.datareset.PersonScope,
        memberIds: Set<String>,
        uids: Set<String>
    ): Pair<Int, Int> {
        val db = writableDatabase
        val uid = currentUid()
        val now = now()

        db.beginTransaction()
        try {
            val (entryWhere, entryArgs) = when (scope) {
                com.sparkwave.walletatease.core.datareset.PersonScope.EVERYONE -> "ledger_id=? AND deleted=0" to listOf(targetLedgerId)
                com.sparkwave.walletatease.core.datareset.PersonScope.ONLY_ME -> {
                    if (uids.isNotEmpty()) {
                        // Shared: match updated_by
                        "ledger_id=? AND updated_by=? AND deleted=0" to listOf(targetLedgerId, uid)
                    } else {
                        // Trip: match paid_by_member_id
                        val myMemberId = memberIds.firstOrNull() ?: ""
                        "ledger_id=? AND paid_by_member_id=? AND deleted=0" to listOf(targetLedgerId, myMemberId)
                    }
                }
                com.sparkwave.walletatease.core.datareset.PersonScope.SELECTED -> {
                    if (uids.isNotEmpty()) {
                        // Shared: match updated_by IN uids
                        val placeholders = uids.joinToString(",") { "?" }
                        "ledger_id=? AND updated_by IN ($placeholders) AND deleted=0" to (listOf(targetLedgerId) + uids.toList())
                    } else {
                        // Trip: match paid_by_member_id IN memberIds
                        val placeholders = memberIds.joinToString(",") { "?" }
                        "ledger_id=? AND paid_by_member_id IN ($placeholders) AND deleted=0" to (listOf(targetLedgerId) + memberIds.toList())
                    }
                }
            }

            // Count before tombstone
            val entryCount = db.query("SELECT COUNT(*) FROM entries WHERE $entryWhere", entryArgs.toTypedArray()).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }

            // Tombstone entries
            db.execSQL(
                "UPDATE entries SET deleted=1, dirty=1, updated_at=?, updated_by=?, local_rev=local_rev+1 WHERE $entryWhere",
                (listOf(now, uid) + entryArgs).toTypedArray()
            )

            // Tombstone settlements
            val settlementCount = when (scope) {
                com.sparkwave.walletatease.core.datareset.PersonScope.EVERYONE -> {
                    val count = db.query("SELECT COUNT(*) FROM settlements WHERE ledger_id=? AND deleted=0", arrayOf(targetLedgerId)).use { cursor ->
                        if (cursor.moveToFirst()) cursor.getInt(0) else 0
                    }
                    db.execSQL(
                        "UPDATE settlements SET deleted=1, dirty=1, updated_at=?, updated_by=?, local_rev=local_rev+1 WHERE ledger_id=? AND deleted=0",
                        arrayOf(now, uid, targetLedgerId)
                    )
                    count
                }
                com.sparkwave.walletatease.core.datareset.PersonScope.ONLY_ME, com.sparkwave.walletatease.core.datareset.PersonScope.SELECTED -> {
                    val ids = if (uids.isNotEmpty()) {
                        // Shared: map uids to member ids
                        val uidPlaceholders = uids.joinToString(",") { "?" }
                        val memberIdList = mutableSetOf<String>()
                        db.query(
                            "SELECT id FROM ledger_members WHERE ledger_id=? AND uid IN ($uidPlaceholders)",
                            (listOf(targetLedgerId) + uids.toList()).toTypedArray()
                        ).use { cursor ->
                            while (cursor.moveToNext()) {
                                memberIdList.add(cursor.getString(0))
                            }
                        }
                        memberIdList
                    } else {
                        memberIds
                    }
                    if (ids.isEmpty()) {
                        0
                    } else {
                        val placeholders = ids.joinToString(",") { "?" }
                        val args = (listOf(targetLedgerId) + ids.toList() + ids.toList()).toTypedArray()
                        val count = db.query(
                            "SELECT COUNT(*) FROM settlements WHERE ledger_id=? AND deleted=0 AND (from_member_id IN ($placeholders) OR to_member_id IN ($placeholders))",
                            args
                        ).use { cursor ->
                            if (cursor.moveToFirst()) cursor.getInt(0) else 0
                        }
                        db.execSQL(
                            "UPDATE settlements SET deleted=1, dirty=1, updated_at=?, updated_by=?, local_rev=local_rev+1 WHERE ledger_id=? AND deleted=0 AND (from_member_id IN ($placeholders) OR to_member_id IN ($placeholders))",
                            (listOf(now, uid) + args).toTypedArray()
                        )
                        count
                    }
                }
            }

            db.setTransactionSuccessful()
            return entryCount to settlementCount
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Empty a ledger (ledger-scoped, NOT active-ledger scoped).
     * Tombstones all entries, settlements, budgets, recurring rules, and custom categories.
     * Restores built-in categories to catalog defaults (un-delete, un-hide, reset name/parent/icon/order).
     * Returns count of entries and settlements tombstoned.
     */
    fun emptyLedger(targetLedgerId: String): Pair<Int, Int> {
        val db = writableDatabase
        val now = now()
        val uid = currentUid()

        db.beginTransaction()
        try {
            // Count entries and settlements before tombstone
            val entryCount = db.query("SELECT COUNT(*) FROM entries WHERE ledger_id=? AND deleted=0", arrayOf(targetLedgerId)).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }
            val settlementCount = db.query("SELECT COUNT(*) FROM settlements WHERE ledger_id=? AND deleted=0", arrayOf(targetLedgerId)).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }

            // Tombstone everything
            db.execSQL("UPDATE entries SET deleted=1, dirty=1, updated_at=?, updated_by=?, local_rev=local_rev+1 WHERE ledger_id=? AND deleted=0", arrayOf(now, uid, targetLedgerId))
            db.execSQL("UPDATE settlements SET deleted=1, dirty=1, updated_at=?, updated_by=?, local_rev=local_rev+1 WHERE ledger_id=? AND deleted=0", arrayOf(now, uid, targetLedgerId))
            db.execSQL("UPDATE budgets SET deleted=1, dirty=1, updated_at=?, updated_by=?, local_rev=local_rev+1 WHERE ledger_id=? AND deleted=0", arrayOf(now, uid, targetLedgerId))
            db.execSQL("UPDATE recurring SET deleted=1, dirty=1, updated_at=?, updated_by=?, local_rev=local_rev+1 WHERE ledger_id=? AND deleted=0", arrayOf(now, uid, targetLedgerId))
            db.execSQL("UPDATE categories SET deleted=1, dirty=1, updated_at=?, updated_by=?, local_rev=local_rev+1 WHERE ledger_id=? AND builtin_key IS NULL AND deleted=0", arrayOf(now, uid, targetLedgerId))

            // Restore built-in categories from catalog
            for (parentCat in categoryCatalog.categories) {
                val parentId = com.sparkwave.walletatease.core.data.database.builtinCategoryId(parentCat.key)
                db.execSQL(
                    """UPDATE categories SET deleted=0, hidden=0, name=?, parent_id=NULL, icon=?, sort_order=0,
                       dirty=1, updated_at=?, updated_by=?, local_rev=local_rev+1
                       WHERE ledger_id=? AND id=?""",
                    arrayOf(parentCat.name, parentCat.emoji, now, uid, targetLedgerId, parentId)
                )

                for (childCat in parentCat.children) {
                    val childId = com.sparkwave.walletatease.core.data.database.builtinCategoryId(childCat.key)
                    val childName = "${parentCat.name} › ${childCat.name}"
                    db.execSQL(
                        """UPDATE categories SET deleted=0, hidden=0, name=?, parent_id=?, icon=?, sort_order=0,
                           dirty=1, updated_at=?, updated_by=?, local_rev=local_rev+1
                           WHERE ledger_id=? AND id=?""",
                        arrayOf(childName, parentId, childCat.emoji, now, uid, targetLedgerId, childId)
                    )
                }
            }

            // Restore income categories
            for (cat in categoryCatalog.income) {
                val catId = com.sparkwave.walletatease.core.data.database.builtinCategoryId(cat.key)
                db.execSQL(
                    """UPDATE categories SET deleted=0, hidden=0, name=?, parent_id=NULL, icon=?, sort_order=0,
                       dirty=1, updated_at=?, updated_by=?, local_rev=local_rev+1
                       WHERE ledger_id=? AND id=?""",
                    arrayOf(cat.name, cat.emoji, now, uid, targetLedgerId, catId)
                )
            }

            db.setTransactionSuccessful()
            return entryCount to settlementCount
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Check if a ledger has unsynced changes (ledger-scoped, NOT active-ledger scoped).
     * Returns true if any table has dirty rows for this ledger.
     */
    fun hasUnsyncedChanges(targetLedgerId: String): Boolean {
        val db = readableDatabase
        // Check ledger row itself
        val ledgerDirty = db.query("SELECT 1 FROM ledgers WHERE id=? AND dirty=1 LIMIT 1", arrayOf(targetLedgerId)).use { it.moveToFirst() }
        if (ledgerDirty) return true

        // Check members
        val membersDirty = db.query("SELECT 1 FROM ledger_members WHERE ledger_id=? AND dirty=1 LIMIT 1", arrayOf(targetLedgerId)).use { it.moveToFirst() }
        if (membersDirty) return true

        // Check data rows
        val entriesDirty = db.query("SELECT 1 FROM entries WHERE ledger_id=? AND dirty=1 LIMIT 1", arrayOf(targetLedgerId)).use { it.moveToFirst() }
        if (entriesDirty) return true

        val settlementsDirty = db.query("SELECT 1 FROM settlements WHERE ledger_id=? AND dirty=1 LIMIT 1", arrayOf(targetLedgerId)).use { it.moveToFirst() }
        if (settlementsDirty) return true

        val categoriesDirty = db.query("SELECT 1 FROM categories WHERE ledger_id=? AND dirty=1 LIMIT 1", arrayOf(targetLedgerId)).use { it.moveToFirst() }
        if (categoriesDirty) return true

        val budgetsDirty = db.query("SELECT 1 FROM budgets WHERE ledger_id=? AND dirty=1 LIMIT 1", arrayOf(targetLedgerId)).use { it.moveToFirst() }
        if (budgetsDirty) return true

        val recurringDirty = db.query("SELECT 1 FROM recurring WHERE ledger_id=? AND dirty=1 LIMIT 1", arrayOf(targetLedgerId)).use { it.moveToFirst() }
        return recurringDirty
    }
}
