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
    val name: String, @ColumnInfo(defaultValue = "'ðŸ·ï¸'") val icon: String
)

@Entity(tableName = "hidden_categories")
internal data class HiddenRow(@PrimaryKey val name: String)

@Entity(tableName = "deleted_categories")
internal data class DeletedRow(@PrimaryKey @ColumnInfo(name = "name_key") val key: String)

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
        CategoryRow::class, HiddenRow::class, DeletedRow::class],
    version = 10, exportSchema = true
)
internal abstract class ExpenseDatabase : RoomDatabase() {
    abstract fun ledger(): LedgerDao

    companion object {
        val migrations = (1..9).map { version ->
            object : Migration(version, 10) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    upgradeLegacy(db, version)
                }
            }
        }.toTypedArray()
    }
}

private fun upgradeLegacy(db: SupportSQLiteDatabase, oldVersion: Int) {
    if (oldVersion < 2) createRecurring(db)
    if (oldVersion < 3) db.execSQL("ALTER TABLE recurring ADD COLUMN end_date TEXT")
    if (oldVersion < 4) createCustomCategories(db)
    if (oldVersion < 5) db.execSQL("ALTER TABLE recurring ADD COLUMN income INTEGER NOT NULL DEFAULT 0")
    if (oldVersion in 4..5) db.execSQL("ALTER TABLE custom_categories ADD COLUMN icon TEXT NOT NULL DEFAULT 'ðŸ·ï¸'")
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
    db.execSQL("CREATE TABLE custom_categories (name_key TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, icon TEXT NOT NULL DEFAULT 'ðŸ·ï¸')")
}
