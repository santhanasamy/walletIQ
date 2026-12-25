package com.app.walletiq.core.data.database

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.app.walletiq.core.model.*

@Entity(tableName = "entries")
internal data class EntryRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val cents: Long, val category: String, val note: String, val date: String,
    val income: Boolean, @ColumnInfo(defaultValue = "''") val description: String
)

@Entity(tableName = "recurring")
internal data class RuleRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val cents: Long, val category: String, val note: String,
    @ColumnInfo(name = "start_date") val start: String,
    val frequency: String,
    @ColumnInfo(defaultValue = "1") val active: Boolean,
    @ColumnInfo(name = "end_date") val endDate: String?,
    @ColumnInfo(defaultValue = "0") val income: Boolean,
    @ColumnInfo(name = "effective_on") val effectiveOn: String?
)

@Entity(tableName = "recurring_occurrences", primaryKeys = ["recurring_id", "date"])
internal data class OccurrenceRow(
    @ColumnInfo(name = "recurring_id") val ruleId: Long, val date: String,
    @ColumnInfo(name = "entry_id") val entryId: Long
)

@Entity(tableName = "budgets")
internal data class BudgetRow(@PrimaryKey val category: String, val cents: Long)

@Entity(tableName = "custom_categories")
internal data class CategoryRow(
    @PrimaryKey @ColumnInfo(name = "name_key") val key: String,
    val name: String, @ColumnInfo(defaultValue = "'🏷️'") val icon: String
)

@Entity(tableName = "hidden_categories")
internal data class HiddenRow(@PrimaryKey val name: String)

@Entity(tableName = "deleted_categories")
internal data class DeletedRow(@PrimaryKey @ColumnInfo(name = "name_key") val key: String)

@Entity(tableName = "category_icons")
internal data class CategoryIconRow(
    @PrimaryKey @ColumnInfo(name = "name_key") val key: String,
    val name: String,
    val icon: String
)

@Dao
internal interface LedgerDao {
    @Query("SELECT * FROM entries ORDER BY date DESC, id DESC")
    fun entries(): List<Entry>

    @Query("SELECT id,cents,category,note,start_date AS start,frequency,active,end_date AS endDate,income,effective_on AS effectiveOn FROM recurring ORDER BY id DESC")
    fun rules(): List<RecurringRule>

    @Query("SELECT recurring_id AS ruleId,date,entry_id AS entryId FROM recurring_occurrences")
    fun occurrences(): List<RecurringOccurrence>

    @Query("SELECT * FROM budgets")
    fun budgets(): List<BudgetRow>

    @Query("SELECT * FROM custom_categories ORDER BY name_key")
    fun categories(): List<CategoryRow>

    @Query("SELECT name FROM hidden_categories")
    fun hidden(): List<String>

    @Query("SELECT name_key FROM deleted_categories")
    fun deleted(): List<String>

    @Query("SELECT EXISTS(SELECT 1 FROM entries WHERE date=:date AND cents=:cents AND (:exceptId IS NULL OR id<>:exceptId))")
    fun hasDuplicate(date: String, cents: Long, exceptId: Long?): Boolean

    @Insert fun insert(entry: EntryRow): Long
    @Update fun update(entry: EntryRow): Int
    @Query("DELETE FROM entries WHERE id=:id") fun delete(id: Long): Int
    @Upsert fun setBudget(row: BudgetRow)
}

@Database(
    entities = [EntryRow::class, RuleRow::class, OccurrenceRow::class, BudgetRow::class,
        CategoryRow::class, HiddenRow::class, DeletedRow::class, CategoryIconRow::class],
    version = 11, exportSchema = true
)
internal abstract class ExpenseDatabase : RoomDatabase() {
    abstract fun ledger(): LedgerDao

    companion object {
        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                upgradeToV11(db)
            }
        }

        val migrations = ((1..9).map { version ->
            object : Migration(version, 11) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    upgradeLegacy(db, version)
                    upgradeToV11(db)
                }
            }
        } + MIGRATION_10_11).toTypedArray()
    }
}

private fun upgradeLegacy(db: SupportSQLiteDatabase, oldVersion: Int) {
    if (oldVersion < 2) createRecurring(db)
    if (oldVersion < 3) db.execSQL("ALTER TABLE recurring ADD COLUMN end_date TEXT")
    if (oldVersion < 4) createCustomCategories(db)
    if (oldVersion < 5) db.execSQL("ALTER TABLE recurring ADD COLUMN income INTEGER NOT NULL DEFAULT 0")
    if (oldVersion in 4..5) db.execSQL("ALTER TABLE custom_categories ADD COLUMN icon TEXT NOT NULL DEFAULT '🏷️'")
    if (oldVersion < 7) db.execSQL("CREATE TABLE hidden_categories (name TEXT PRIMARY KEY)")
    if (oldVersion < 8) db.execSQL("CREATE TABLE deleted_categories (name_key TEXT PRIMARY KEY)")
    if (oldVersion < 9) {
     db.execSQL("ALTER TABLE entries ADD COLUMN description TEXT NOT NULL DEFAULT ''")
     db.execSQL("ALTER TABLE recurring ADD COLUMN effective_on TEXT")
    }
    // SQLite historically allowed NULL in a TEXT PRIMARY KEY. Room requires NOT NULL.
    // No conflict skipping: a bad row must abort the entire upgrade.
    fun rebuild(table: String, columns: String, definition: String) {
        db.execSQL("CREATE TABLE ${table}_room ($definition)")
        db.execSQL("INSERT INTO ${table}_room ($columns) SELECT $columns FROM $table")
        db.execSQL("DROP TABLE $table")
        db.execSQL("ALTER TABLE ${table}_room RENAME TO $table")
    }
    // Legacy AUTOINCREMENT ids lack an explicit NOT NULL constraint. Keep the
    // high water mark even when the newest rule was deleted (history references it).
    fun rebuildWithId(table: String, columns: String, definition: String) {
        val sequence = db.query("SELECT seq FROM sqlite_sequence WHERE name='$table'").use {
            if (it.moveToFirst()) it.getLong(0) else 0L
        }
        rebuild(table, "id,$columns", "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, $definition")
        db.execSQL("UPDATE sqlite_sequence SET seq=max(seq,$sequence) WHERE name='$table'")
    }
    rebuildWithId("entries", "cents,category,note,date,income,description",
        "cents INTEGER NOT NULL, category TEXT NOT NULL, note TEXT NOT NULL, date TEXT NOT NULL, income INTEGER NOT NULL, description TEXT NOT NULL DEFAULT ''")
    rebuildWithId("recurring", "cents,category,note,start_date,frequency,active,end_date,income,effective_on",
        "cents INTEGER NOT NULL, category TEXT NOT NULL, note TEXT NOT NULL, start_date TEXT NOT NULL, frequency TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1, end_date TEXT, income INTEGER NOT NULL DEFAULT 0, effective_on TEXT")
    rebuild("budgets", "category,cents", "category TEXT NOT NULL PRIMARY KEY, cents INTEGER NOT NULL")
    rebuild("hidden_categories", "name", "name TEXT NOT NULL PRIMARY KEY")
    rebuild("deleted_categories", "name_key", "name_key TEXT NOT NULL PRIMARY KEY")
}

private fun createRecurring(db: SupportSQLiteDatabase) {
    db.execSQL("CREATE TABLE IF NOT EXISTS recurring (id INTEGER PRIMARY KEY AUTOINCREMENT, cents INTEGER NOT NULL, category TEXT NOT NULL, note TEXT NOT NULL, start_date TEXT NOT NULL, frequency TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1)")
    db.execSQL("CREATE TABLE IF NOT EXISTS recurring_occurrences (recurring_id INTEGER NOT NULL, date TEXT NOT NULL, entry_id INTEGER NOT NULL, PRIMARY KEY(recurring_id,date))")
}

private fun createCustomCategories(db: SupportSQLiteDatabase) {
    db.execSQL("CREATE TABLE custom_categories (name_key TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, icon TEXT NOT NULL DEFAULT '🏷️')")
}

private fun upgradeToV11(db: SupportSQLiteDatabase) {
    // Create category_icons table
    db.execSQL("""
        CREATE TABLE IF NOT EXISTS category_icons (
            name_key TEXT PRIMARY KEY NOT NULL,
            name TEXT NOT NULL,
            icon TEXT NOT NULL
        )
    """.trimIndent())

    // Use shared rename mapping from core.model
    val renames = categoryRenamePairs

    // New built-in categories that might collide with custom categories (case-insensitive)
    // Exclude rename targets like "eat out" (from "Dining" → "Eat Out")
    val renameTargets = renames.values.map { categoryKey(it) }.toSet()
    val newBuiltIns = setOf(
        "travel", "pets", "insurance", "fitness", "subscriptions", "personal care",
        "home maintenance"
    ) - renameTargets

    db.beginTransaction()
    try {
        // De-duplicate custom categories that collide with new built-ins (case-insensitive)
        // But preserve rename targets (e.g., existing custom "Eat Out" when "Dining" → "Eat Out")
        val customToDelete = mutableListOf<String>()
        db.query("SELECT name_key, name FROM custom_categories").use { cursor ->
            while (cursor.moveToNext()) {
                val key = cursor.getString(0)
                val name = cursor.getString(1)
                if (key in newBuiltIns) {
                    customToDelete.add(key)
                    // Rewrite entries/recurring/budgets from case variant to built-in canonical name
                    val canonicalName = categoryCatalog.builtIn.firstOrNull { categoryKey(it) == key }
                    if (canonicalName != null && canonicalName != name) {
                        db.execSQL("UPDATE entries SET category=? WHERE category=? AND income=0", arrayOf(canonicalName, name))
                        db.execSQL("UPDATE recurring SET category=? WHERE category=? AND income=0", arrayOf(canonicalName, name))
                        db.execSQL("UPDATE budgets SET category=? WHERE category=?", arrayOf(canonicalName, name))
                    }
                }
            }
        }
        customToDelete.forEach { key ->
            db.execSQL("DELETE FROM custom_categories WHERE name_key=?", arrayOf(key))
        }

        // Apply category renames
        renames.forEach { (oldName, newName) ->
            val oldKey = categoryKey(oldName)
            val newKey = categoryKey(newName)

            // Rename in entries (income=0) - both exact match and children
            if (!oldName.contains(" › ")) {
                // This is a parent category - rename it and all children in one pass
                db.execSQL(
                    "UPDATE entries SET category = CASE " +
                    "WHEN category = ? THEN ? " +
                    "WHEN substr(category, 1, ?) = ? THEN ? || substr(category, ?) " +
                    "ELSE category END " +
                    "WHERE (category = ? OR substr(category, 1, ?) = ?) AND income=0",
                    arrayOf(
                        oldName, newName,  // exact match case
                        oldName.length + 3, "$oldName › ", newName + " › ", oldName.length + 4,  // child case
                        oldName, oldName.length + 3, "$oldName › "  // where clause
                    )
                )
            } else {
                // Child category - just rename exact match
                db.execSQL("UPDATE entries SET category=? WHERE category=? AND income=0", arrayOf(newName, oldName))
            }

            // Rename in recurring (income=0) - both exact match and children
            if (!oldName.contains(" › ")) {
                db.execSQL(
                    "UPDATE recurring SET category = CASE " +
                    "WHEN category = ? THEN ? " +
                    "WHEN substr(category, 1, ?) = ? THEN ? || substr(category, ?) " +
                    "ELSE category END " +
                    "WHERE (category = ? OR substr(category, 1, ?) = ?) AND income=0",
                    arrayOf(
                        oldName, newName,
                        oldName.length + 3, "$oldName › ", newName + " › ", oldName.length + 4,
                        oldName, oldName.length + 3, "$oldName › "
                    )
                )
            } else {
                db.execSQL("UPDATE recurring SET category=? WHERE category=? AND income=0", arrayOf(newName, oldName))
            }

            // Budgets: keep existing target or sum
            val oldBudget = db.query("SELECT cents FROM budgets WHERE category=?", arrayOf(oldName)).use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else null
            }
            val newBudget = db.query("SELECT cents FROM budgets WHERE category=?", arrayOf(newName)).use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else null
            }

            if (oldBudget != null) {
                if (newBudget != null) {
                    // Keep existing target, delete old
                    db.execSQL("DELETE FROM budgets WHERE category=?", arrayOf(oldName))
                } else {
                    // Just rename
                    db.execSQL("UPDATE budgets SET category=? WHERE category=?", arrayOf(newName, oldName))
                }
            }

            // Also rename custom children of this parent in budgets
            if (!oldName.contains(" › ")) {
                // Get all child budgets and rename them
                val childBudgets = mutableListOf<Pair<String, String>>()
                db.query("SELECT category FROM budgets WHERE substr(category, 1, ?) = ?",
                    arrayOf(oldName.length + 3, "$oldName › ")).use { cursor ->
                    while (cursor.moveToNext()) {
                        val oldChild = cursor.getString(0)
                        val childSuffix = oldChild.substring(oldName.length + 3)
                        val newChild = "$newName › $childSuffix"
                        childBudgets.add(oldChild to newChild)
                    }
                }
                childBudgets.forEach { (oldChild, newChild) ->
                    // Check if target exists
                    val targetExists = db.query("SELECT 1 FROM budgets WHERE category=?", arrayOf(newChild)).use { it.moveToFirst() }
                    if (targetExists) {
                        db.execSQL("DELETE FROM budgets WHERE category=?", arrayOf(oldChild))
                    } else {
                        db.execSQL("UPDATE budgets SET category=? WHERE category=?", arrayOf(newChild, oldChild))
                    }
                }
            }

            // Rename in hidden_categories - only if oldName exists
            db.execSQL("INSERT OR IGNORE INTO hidden_categories (name) SELECT ? FROM hidden_categories WHERE name=?",
                arrayOf(newName, oldName))
            db.execSQL("DELETE FROM hidden_categories WHERE name=?", arrayOf(oldName))

            // Rename in deleted_categories - only if oldKey exists
            db.execSQL("INSERT OR IGNORE INTO deleted_categories (name_key) SELECT ? FROM deleted_categories WHERE name_key=?",
                arrayOf(newKey, oldKey))
            db.execSQL("DELETE FROM deleted_categories WHERE name_key=?", arrayOf(oldKey))

            // Rename in custom_categories - only if oldKey exists
            db.execSQL(
                "INSERT OR IGNORE INTO custom_categories (name_key, name, icon) " +
                "SELECT ?, ?, icon FROM custom_categories WHERE name_key=?",
                arrayOf(newKey, newName, oldKey)
            )
            db.execSQL("DELETE FROM custom_categories WHERE name_key=?", arrayOf(oldKey))

            // Also rename custom children of this parent in custom_categories
            if (!oldName.contains(" › ")) {
                val childCategories = mutableListOf<Triple<String, String, String>>()
                val childPrefix = "$oldKey › "
                db.query("SELECT name_key, name, icon FROM custom_categories WHERE substr(name_key, 1, ?) = ?",
                    arrayOf(childPrefix.length, childPrefix)).use { cursor ->
                    while (cursor.moveToNext()) {
                        val oldChildKey = cursor.getString(0)
                        val oldChildName = cursor.getString(1)
                        val icon = cursor.getString(2)
                        val childSuffix = oldChildName.substring(oldName.length + 3)
                        val newChildName = "$newName › $childSuffix"
                        val newChildKey = categoryKey(newChildName)
                        childCategories.add(Triple(newChildKey, newChildName, icon))
                    }
                }
                childCategories.forEach { (newChildKey, newChildName, icon) ->
                    db.execSQL("INSERT OR IGNORE INTO custom_categories (name_key, name, icon) VALUES (?, ?, ?)",
                        arrayOf(newChildKey, newChildName, icon))
                }
                // Delete old children
                db.execSQL("DELETE FROM custom_categories WHERE substr(name_key, 1, ?) = ?",
                    arrayOf(childPrefix.length, childPrefix))
            }

            // Rename in category_icons - only if oldKey exists
            db.execSQL(
                "INSERT OR IGNORE INTO category_icons (name_key, name, icon) " +
                "SELECT ?, ?, icon FROM category_icons WHERE name_key=?",
                arrayOf(newKey, newName, oldKey)
            )
            db.execSQL("DELETE FROM category_icons WHERE name_key=?", arrayOf(oldKey))

            // Also rename custom children of this parent in category_icons
            if (!oldName.contains(" › ")) {
                val childIcons = mutableListOf<Triple<String, String, String>>()
                val childPrefix = "$oldKey › "
                db.query("SELECT name_key, name, icon FROM category_icons WHERE substr(name_key, 1, ?) = ?",
                    arrayOf(childPrefix.length, childPrefix)).use { cursor ->
                    while (cursor.moveToNext()) {
                        val oldChildKey = cursor.getString(0)
                        val oldChildName = cursor.getString(1)
                        val icon = cursor.getString(2)
                        val childSuffix = oldChildName.substring(oldName.length + 3)
                        val newChildName = "$newName › $childSuffix"
                        val newChildKey = categoryKey(newChildName)
                        childIcons.add(Triple(newChildKey, newChildName, icon))
                    }
                }
                childIcons.forEach { (newChildKey, newChildName, icon) ->
                    db.execSQL("INSERT OR IGNORE INTO category_icons (name_key, name, icon) VALUES (?, ?, ?)",
                        arrayOf(newChildKey, newChildName, icon))
                }
                // Delete old children
                db.execSQL("DELETE FROM category_icons WHERE substr(name_key, 1, ?) = ?",
                    arrayOf(childPrefix.length, childPrefix))
            }
        }

        db.setTransactionSuccessful()
    } finally {
        db.endTransaction()
    }
}

private fun categoryKey(name: String): String = name.lowercase(java.util.Locale.US)
