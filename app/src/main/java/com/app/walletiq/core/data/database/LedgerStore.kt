package com.app.walletiq.core.data.database

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.app.walletiq.*
import com.app.walletiq.core.data.database.ExpenseDatabase
import com.app.walletiq.feature.reports.recurringDates
import com.app.walletiq.core.model.categoryKey
import com.app.walletiq.core.model.defaultCategories
import com.app.walletiq.core.model.categoryCatalog
import com.app.walletiq.core.model.defaultCategoryIcon
import com.app.walletiq.core.model.isCategoryNameValid
import com.app.walletiq.core.model.categoryGlyphs
import com.app.walletiq.core.model.recurringIncomeFrequencies
import com.app.walletiq.core.model.recurringExpenseFrequencies
import com.app.walletiq.core.model.allIconKeys
import com.app.walletiq.core.domain.backup.BackupFormat
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONArray
import org.json.JSONObject

// Every table a JSON restore replaces, children before parents.
private val LEDGER_TABLES = listOf("recurring_occurrences", "recurring", "entries", "budgets",
 "custom_categories", "hidden_categories", "deleted_categories", "category_icons")

// Shared SQL operations for the repository and pre-ViewModel screens.
// Room alone owns opening, schema validation and migrations.
@Singleton
internal class LedgerStore @Inject constructor(private val room: ExpenseDatabase) {
 private val writableDatabase get() = room.openHelper.writableDatabase
 private val readableDatabase get() = writableDatabase

 fun customCategories(): List<String> =
  readableDatabase.query("SELECT name FROM custom_categories ORDER BY name_key").use { cursor ->
   buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
  }

 fun categoryIcons(): Map<String, String> {
  // Start with custom_categories (legacy), then override with category_icons (user choices)
  val legacy = readableDatabase.query("SELECT name,icon FROM custom_categories").use { cursor ->
   buildMap { while (cursor.moveToNext()) put(cursor.getString(0), cursor.getString(1)) }
  }
  val userIcons = readableDatabase.query("SELECT name,icon FROM category_icons").use { cursor ->
   buildMap { while (cursor.moveToNext()) put(cursor.getString(0), cursor.getString(1)) }
  }
  return legacy + userIcons
 }

 fun categoryIconOverrides(): Set<String> =
  readableDatabase.query("SELECT name FROM category_icons").use { cursor ->
   buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
  }

 fun deletedCategoryKeys(): Set<String> =
  readableDatabase.query("SELECT name_key FROM deleted_categories").use { cursor ->
   buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
  }

 fun categoryInUse(categories: List<String>): Boolean =
  entries().any { !it.income && it.category in categories } ||
   rules().any { !it.income && it.category in categories } || budgets().keys.any { it in categories }

 fun deleteCategory(category: String, categories: List<String>, replacement: String?) {
  val database = writableDatabase
  val affected = categories.filter { it == category || it.startsWith("$category › ") }
  require(replacement == null || (replacement in categories && replacement !in affected))
  database.beginTransaction()
  try {
   if (replacement == null) require(!categoryInUse(affected))
   val limits = budgets()
   var reassignedBudget = replacement?.let { limits[it] } ?: 0L
   affected.forEach { name ->
    if (replacement != null) {
     val value = ContentValues().apply { put("category", replacement) }
     database.update("entries", SQLiteDatabase.CONFLICT_ABORT, value, "income=0 AND category=?", arrayOf(name))
     database.update("recurring", SQLiteDatabase.CONFLICT_ABORT, value, "income=0 AND category=?", arrayOf(name))
     limits[name]?.let {
      reassignedBudget = Math.addExact(reassignedBudget, it)
      database.delete("budgets", "category=?", arrayOf(name))
     }
    }
    database.insert("deleted_categories", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply { put("name_key", categoryKey(name)) })
    // Delete category_icons rows for deleted categories
    database.delete("category_icons", "name_key=?", arrayOf(categoryKey(name)))
   }
   if (replacement != null && affected.any { it in limits }) setBudget(replacement, reassignedBudget)
   database.setTransactionSuccessful()
  } finally {
   database.endTransaction()
  }
 }

 fun createCategory(name: String, icon: String): Boolean {
  val database = writableDatabase
  database.beginTransaction()
  try {
   val key = categoryKey(name)
   if (key in deletedCategoryKeys()) {
    val savedName = (categoryCatalog.builtIn + customCategories()).firstOrNull { categoryKey(it) == key }
    if (savedName != null && savedName != name) return false
    database.delete("deleted_categories", "name_key=?", arrayOf(key))
    if (database.update("custom_categories", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply { put("icon", icon) }, "name_key=? AND name=?", arrayOf(key, name)) == 0) {
     if (!addCustomCategory(name, icon)) return false
    }
   } else if (!addCustomCategory(name, icon)) return false
   database.setTransactionSuccessful()
   return true
  } finally {
   database.endTransaction()
  }
 }

 fun hiddenCategories(): Set<String> =
  readableDatabase.query("SELECT name FROM hidden_categories").use { cursor ->
   buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
  }

 fun renameCategory(original: String, name: String, icon: String, categories: List<String>, icons: Map<String, String>): Boolean {
  val children = categories.filter { it.startsWith("$original › ") }
  if (children.isNotEmpty() && " › " in name) return false
  val changes = (listOf(original) + children).associateWith { name + it.removePrefix(original) }
  val reserved = categories.filterNot { it in changes }.map(::categoryKey).toSet() + deletedCategoryKeys()
  if (changes.values.any { categoryKey(it) in reserved }) return false
  val database = writableDatabase
  database.beginTransaction()
  try {
   changes.forEach { (old, updated) ->
    if (old in categoryCatalog.builtIn) {
     database.insert("hidden_categories", SQLiteDatabase.CONFLICT_IGNORE, ContentValues().apply { put("name", old) })
    }
    database.delete("custom_categories", "name_key=?", arrayOf(categoryKey(old)))
    check(addCustomCategory(updated, if (old == original) icon else icons[old] ?: defaultCategoryIcon(old)))
    if (old != updated) {
     val value = ContentValues().apply { put("category", updated) }
     database.update("entries", SQLiteDatabase.CONFLICT_ABORT, value, "category=? AND income=0", arrayOf(old))
     database.update("recurring", SQLiteDatabase.CONFLICT_ABORT, value, "category=? AND income=0", arrayOf(old))
     database.update("budgets", SQLiteDatabase.CONFLICT_ABORT, value, "category=?", arrayOf(old))
     // Move category_icons rows to new names
     val iconValue = ContentValues().apply { put("name_key", categoryKey(updated)); put("name", updated) }
     database.update("category_icons", SQLiteDatabase.CONFLICT_IGNORE, iconValue, "name_key=?", arrayOf(categoryKey(old)))
    } else if (old == original) {
     // Renaming to self (case change only) or icon changed: write chosen icon for the renamed item
     database.insert("category_icons", SQLiteDatabase.CONFLICT_REPLACE, ContentValues().apply {
      put("name_key", categoryKey(updated))
      put("name", updated)
      put("icon", icon)
     })
    }
   }
   database.setTransactionSuccessful()
   return true
  } finally {
   database.endTransaction()
  }
 }

 fun addCustomCategory(name: String, icon: String = "🏷️"): Boolean {
  val key = categoryKey(name)
  return writableDatabase.insert("custom_categories", SQLiteDatabase.CONFLICT_IGNORE, ContentValues().apply { put("name_key", key); put("name", name); put("icon", icon) }) != -1L
 }

 fun ensureOtherChild(parent: String) {
  val otherName = com.app.walletiq.core.model.otherChildOf(parent)
  // A parent keeps its own budget when it gains sub-categories (category + sub-category budgets).
  createCategory(otherName, "🏷️")
 }

 fun removeBudget(category: String) {
  writableDatabase.delete("budgets", "category=?", arrayOf(category))
 }

 fun rules(): List<RecurringRule> =
  readableDatabase.query("SELECT id,cents,category,note,start_date,frequency,active,end_date,income,effective_on FROM recurring ORDER BY id DESC").use { c ->
   buildList {
    while (c.moveToNext()) add(RecurringRule(
     id = c.getLong(0), cents = c.getLong(1), category = c.getString(2), note = c.getString(3),
     start = c.getString(4), frequency = c.getString(5), active = c.getInt(6) == 1,
     endDate = c.getString(7), income = c.getInt(8) == 1, effectiveOn = c.getString(9)
    ))
   }
  }

 fun occurrences(): List<RecurringOccurrence> =
  readableDatabase.query("SELECT recurring_id,date,entry_id FROM recurring_occurrences").use { c ->
   buildList {
    while (c.moveToNext()) add(RecurringOccurrence(c.getLong(0), c.getString(1), c.getLong(2)))
   }
  }
 fun addRule(cents: Long, category: String, note: String, start: String, frequency: String, endDate: String?, income: Boolean) {
  writableDatabase.insert("recurring", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
   put("cents", cents)
   put("category", category)
   put("note", note)
   put("start_date", start)
   put("frequency", frequency)
   put("active", 1)
   put("end_date", endDate)
   put("income", if (income) 1 else 0)
  })
 }
 fun updateRule(rule: RecurringRule, cents: Long, category: String, note: String, start: String, frequency: String, endDate: String?) {
  writableDatabase.update("recurring", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
   put("cents", cents); put("category", category); put("note", note)
   put("start_date", start); put("frequency", frequency); put("end_date", endDate)
   if (rule.start != start || rule.frequency != frequency || rule.endDate != endDate) {
    put("effective_on", LocalDate.now().toString())
   }
  }, "id=?", arrayOf(rule.id.toString()))
 }

 fun deleteRule(id: Long, deletePosted: Boolean = false) {
  val db = writableDatabase
  if (deletePosted) {
   db.beginTransaction()
   try {
    // Delete posted entries linked to this rule
    val entryIds = db.query(
     "SELECT entry_id FROM recurring_occurrences WHERE recurring_id=?",
     arrayOf(id.toString())
    ).use { cursor ->
     buildList { while (cursor.moveToNext()) add(cursor.getLong(0)) }
    }
    entryIds.forEach { entryId ->
     db.delete("entries", "id=?", arrayOf(entryId.toString()))
    }
    // Delete occurrence links
    db.delete("recurring_occurrences", "recurring_id=?", arrayOf(id.toString()))
    // Delete the rule
    db.delete("recurring", "id=?", arrayOf(id.toString()))
    db.setTransactionSuccessful()
   } finally {
    db.endTransaction()
   }
  } else {
   // Retain occurrence links so the forecast continues to recognize posted payments.
   db.delete("recurring", "id=?", arrayOf(id.toString()))
  }
 }

 fun toggleRule(id:Long,active:Boolean) {
  val values = ContentValues().apply {
   put("active", if(active) 1 else 0)
   // Fix #1: Resume after pause must not backfill - set effective_on = today when activating
   if (active) put("effective_on", LocalDate.now().toString())
  }
  writableDatabase.update("recurring", SQLiteDatabase.CONFLICT_ABORT, values, "id=?", arrayOf(id.toString()))
 }

 fun postedCount(ruleId: Long): Int {
  val db = readableDatabase
  // Count occurrences whose entry still exists
  return db.query(
   """SELECT COUNT(*) FROM recurring_occurrences o
      INNER JOIN entries e ON o.entry_id = e.id
      WHERE o.recurring_id = ?""",
   arrayOf(ruleId.toString())
  ).use { cursor ->
   if (cursor.moveToFirst()) cursor.getInt(0) else 0
  }
 }

 /**
  * Applies a schedule's new amount, category and note to the transactions it already posted.
  * Entries the user edited by hand since (they no longer match [old]) are left alone.
  */
 fun updatePostedEntries(old: RecurringRule, cents: Long, category: String, note: String) {
  val ruleId = old.id
  val db = writableDatabase
  db.beginTransaction()
  try {
   val entryIds = db.query(
    "SELECT entry_id FROM recurring_occurrences WHERE recurring_id=?",
    arrayOf(ruleId.toString())
   ).use { cursor ->
    buildList { while (cursor.moveToNext()) add(cursor.getLong(0)) }
   }
   val values = ContentValues().apply {
    put("cents", cents)
    put("category", category)
    put("note", note)
   }
   entryIds.forEach { entryId ->
    db.update("entries", SQLiteDatabase.CONFLICT_ABORT, values, "id=? AND cents=? AND category=? AND note=?",
     arrayOf(entryId.toString(), old.cents.toString(), old.category, old.note))
   }
   db.setTransactionSuccessful()
  } finally {
   db.endTransaction()
  }
 }
 fun generateDue(today: LocalDate = LocalDate.now()) {
  val db = writableDatabase
  db.beginTransaction()
  try {
   for (rule in rules()) {
    if (!rule.active) continue
    for (date in recurringDates(rule, LocalDate.MIN, today)) {
     val key = date.toString()
     val exists = db.query(
      "SELECT 1 FROM recurring_occurrences WHERE recurring_id=? AND date=?",
      arrayOf(rule.id.toString(), key)
     ).use { it.moveToFirst() }
     if (exists) continue
     val entryId = db.insert("entries", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
      put("cents", rule.cents)
      put("category", rule.category)
      put("note", rule.note)
      put("date", key)
      put("income", if (rule.income) 1 else 0)
     })
     db.insert("recurring_occurrences", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
      put("recurring_id", rule.id)
      put("date", key)
      put("entry_id", entryId)
     })
    }
   }
   db.setTransactionSuccessful()
  } finally {
   db.endTransaction()
  }
 }
 fun backup():String {
  val root=JSONObject().put("format",BackupFormat.CURRENT)
  root.put("deletedCategories", JSONArray(deletedCategoryKeys()))
  root.put("hiddenCategories", JSONArray(hiddenCategories()))
  val customCats = readableDatabase.query("SELECT name,icon FROM custom_categories").use { cursor ->
   buildList { while (cursor.moveToNext()) add(Pair(cursor.getString(0), cursor.getString(1))) }
  }
  root.put("customCategories", JSONArray(customCats.map { (name, icon) -> JSONObject().put("name", name).put("icon", icon) }))
  val userIcons = readableDatabase.query("SELECT name,icon FROM category_icons").use { cursor ->
   buildList { while (cursor.moveToNext()) add(Pair(cursor.getString(0), cursor.getString(1))) }
  }
  root.put("categoryIcons", JSONArray(userIcons.map { (name, icon) -> JSONObject().put("name", name).put("icon", icon) }))
  val e=JSONArray();entries().forEach { e.put(JSONObject().put("id",it.id).put("cents",it.cents).put("category",it.category).put("note",it.note).put("date",it.date).put("income",it.income).put("description",it.description)) };root.put("entries",e)
  val b=JSONObject();budgets().forEach { (k,v)->b.put(k,v) };root.put("budgets",b)
  val recurring = JSONArray()
  rules().forEach { rule ->
   recurring.put(JSONObject().put("id", rule.id).put("cents", rule.cents).put("category", rule.category)
    .put("note", rule.note).put("start", rule.start).put("frequency", rule.frequency)
    .put("active", rule.active).put("endDate", rule.endDate).put("income", rule.income).put("effectiveOn", rule.effectiveOn))
  }
  root.put("rules", recurring)
  val occ = JSONArray()
  occurrences().forEach { occ.put(JSONObject().put("rule", it.ruleId).put("date", it.date).put("entry", it.entryId)) }
  root.put("occurrences", occ)
  return root.toString(2)
 }

 fun restore(raw:String) {
  require(raw.length<20_000_000) { "Backup too large" }
  val root=JSONObject(raw)
  val format=root.getInt("format")
  require(BackupFormat.isSupported(format)) {"Unsupported backup"}

  // Use shared category rename mapping from core.model
  fun mapCategory(name: String): String = com.app.walletiq.core.model.migratedCategoryName(name)

  val custom = if (format >= 3) root.getJSONArray("customCategories") else JSONArray()
  val categoryIcons = if (format >= 9) root.getJSONArray("categoryIcons") else JSONArray()
  val es=root.getJSONArray("entries");val bs=root.getJSONObject("budgets");val rs=root.getJSONArray("rules");val os=root.getJSONArray("occurrences")
  require(es.length()<100000 && rs.length()<10000 && os.length()<100000) {"Backup too large"}
  val db=writableDatabase;db.beginTransaction()
  try {
   LEDGER_TABLES.forEach {db.delete(it,null,null)}
   val deleted = if (format >= 7) root.getJSONArray("deletedCategories") else JSONArray()
   for (i in 0 until deleted.length()) {
    val rawKey = deleted.getString(i)
    val mappedName = mapCategory(rawKey)
    val key = categoryKey(mappedName)
    require(isCategoryNameValid(mappedName))
    db.insert("deleted_categories", SQLiteDatabase.CONFLICT_IGNORE, ContentValues().apply { put("name_key", key) })
   }
   val hidden = if (format >= 6) root.getJSONArray("hiddenCategories") else JSONArray()
   for (i in 0 until hidden.length()) {
    val name = mapCategory(hidden.getString(i))
    require(name in categoryCatalog.builtIn)
    db.insert("hidden_categories", SQLiteDatabase.CONFLICT_IGNORE, ContentValues().apply { put("name", name) })
   }
   for (i in 0 until custom.length()) {
    val name = mapCategory(if (format >= 5) custom.getJSONObject(i).getString("name") else custom.getString(i))
    val icon = if (format >= 5) custom.getJSONObject(i).getString("icon") else "🏷️"
    require(name == name.trim() && isCategoryNameValid(name) && icon in categoryGlyphs) { "Invalid custom category" }
    addCustomCategory(name, icon) // CONFLICT_IGNORE inside; skip if collision
   }
   for (i in 0 until categoryIcons.length()) {
    val name = mapCategory(categoryIcons.getJSONObject(i).getString("name"))
    val icon = categoryIcons.getJSONObject(i).getString("icon")
    // Skip invalid entries: unknown category after mapping, or bad icon key
    if (name.trim() != name || !isCategoryNameValid(name) || icon !in allIconKeys) continue
    // Also skip if the mapped name is not a known category or income type
    val allNames = (categoryCatalog.builtIn + categoryCatalog.incomeTypes + customCategories()).map { categoryKey(it) }.toSet()
    if (categoryKey(name) !in allNames) continue
    db.insert("category_icons", SQLiteDatabase.CONFLICT_REPLACE, ContentValues().apply {
     put("name_key", categoryKey(name))
     put("name", name)
     put("icon", icon)
    })
   }
   for(i in 0 until es.length()) {
    val e=es.getJSONObject(i)
    require(e.getLong("cents")>0)
    LocalDate.parse(e.getString("date"))
    val income = e.getBoolean("income")
    val category = if (income) e.getString("category") else mapCategory(e.getString("category"))
    db.insert("entries", SQLiteDatabase.CONFLICT_ABORT,ContentValues().apply {
     put("id",e.getLong("id"))
     put("cents",e.getLong("cents"))
     put("category",category)
     put("note",e.getString("note"))
     put("date",e.getString("date"))
     put("income",if(income) 1 else 0)
     put("description",e.optString("description"))
    })
   }
   val keys=bs.keys()
   while(keys.hasNext()) {
    val k=keys.next()
    val mappedKey = mapCategory(k)
    db.insert("budgets", SQLiteDatabase.CONFLICT_REPLACE,ContentValues().apply {put("category",mappedKey);put("cents",bs.getLong(k))})
   }
   for (i in 0 until rs.length()) {
    val rule = rs.getJSONObject(i)
    val start = rule.getString("start")
    LocalDate.parse(start)
    val income = format >= 4 && rule.getBoolean("income")
    val category = if (income) rule.getString("category") else mapCategory(rule.getString("category"))
    val frequency = rule.getString("frequency")
    val validFrequencies = if (income) recurringIncomeFrequencies else recurringExpenseFrequencies
    require(frequency in validFrequencies)
    db.insert("recurring", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
     put("id", rule.getLong("id"))
     put("cents", rule.getLong("cents"))
     put("category", category)
     put("note", rule.getString("note"))
     put("start_date", start)
     put("effective_on", rule.optString("effectiveOn").takeIf { it.isNotBlank() && it != "null" }?.also { LocalDate.parse(it) })
     put("frequency", frequency)
     put("active", if (rule.getBoolean("active")) 1 else 0)
     put("end_date", rule.optString("endDate").takeIf { it.isNotBlank() && it != "null" }?.also { LocalDate.parse(it) })
     put("income", if (income) 1 else 0)
    })
   }
   for(i in 0 until os.length()) {val o=os.getJSONObject(i);db.insert("recurring_occurrences", SQLiteDatabase.CONFLICT_ABORT,ContentValues().apply {put("recurring_id",o.getLong("rule"));put("date",o.getString("date"));put("entry_id",o.getLong("entry"))})}
   // Links left behind by deleted schedules would otherwise attach to a new schedule that reuses the id
   // (a fresh install's AUTOINCREMENT only reaches the highest restored rule id).
   db.execSQL("DELETE FROM recurring_occurrences WHERE recurring_id NOT IN (SELECT id FROM recurring)")
   generateDue()
   db.setTransactionSuccessful()
  } finally {db.endTransaction()}
 }

 fun hasDuplicate(date: String, cents: Long, exceptId: Long?): Boolean {
  val where = if (exceptId == null) "date=? AND cents=?" else "date=? AND cents=? AND id<>?"
  val args = if (exceptId == null) arrayOf(date, cents.toString()) else arrayOf(date, cents.toString(), exceptId.toString())
  return readableDatabase.query("SELECT id FROM entries WHERE $where LIMIT 1", args)
   .use { it.moveToFirst() }
 }

 fun entries(): List<Entry> = readableDatabase.query("SELECT id,cents,category,note,date,income,description FROM entries ORDER BY date DESC,id DESC").use { c ->
  buildList { while(c.moveToNext()) add(Entry(c.getLong(0),c.getLong(1),c.getString(2),c.getString(3),c.getString(4),c.getInt(5)==1,c.getString(6))) }
 }
 fun add(cents: Long, category: String, note: String, date: String, income: Boolean, description: String = "") {
  writableDatabase.insert("entries", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply { put("cents",cents); put("category",category); put("note",note); put("date",date); put("income",if(income) 1 else 0); put("description", description) })
 }
 fun update(id: Long, cents: Long, category: String, note: String, date: String, income: Boolean, description: String = "") {
  writableDatabase.update("entries", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply { put("cents",cents);put("category",category);put("note",note);put("date",date);put("income",if(income) 1 else 0);put("description",description) }, "id=?", arrayOf(id.toString()))
 }
 fun delete(id: Long) { writableDatabase.delete("entries", "id=?", arrayOf(id.toString())) }
 fun budgets(): Map<String,Long> = readableDatabase.query("SELECT category,cents FROM budgets").use { c -> buildMap { while(c.moveToNext()) put(c.getString(0),c.getLong(1)) } }
 fun setBudget(category: String, cents: Long) { writableDatabase.insert("budgets", SQLiteDatabase.CONFLICT_REPLACE, ContentValues().apply { put("category",category);put("cents",cents) }) }

 fun setCategoryIcon(name: String, iconKey: String): Boolean {
  val key = categoryKey(name)
  writableDatabase.insert("category_icons", SQLiteDatabase.CONFLICT_REPLACE, ContentValues().apply {
   put("name_key", key)
   put("name", name)
   put("icon", iconKey)
  })
  return true
 }

 fun resetCategoryIcon(name: String): Boolean {
  val key = categoryKey(name)
  writableDatabase.delete("category_icons", "name_key=?", arrayOf(key))
  return true
 }

 fun counts(): com.app.walletiq.core.domain.backup.BackupCounts {
  val db = readableDatabase
  fun count(table: String) = db.query("SELECT COUNT(*) FROM $table").use { cursor ->
   cursor.moveToNext()
   cursor.getInt(0)
  }
  return com.app.walletiq.core.domain.backup.BackupCounts(
   entries = count("entries"),
   rules = count("recurring"),
   budgets = count("budgets"),
   categories = count("custom_categories")
  )
 }

 /** True when every ledger table is empty, including the hidden, deleted and icon tables the counts skip. */
 fun isEmpty(): Boolean {
  val db = readableDatabase
  return LEDGER_TABLES.all { table ->
   db.query("SELECT COUNT(*) FROM $table").use { cursor ->
    cursor.moveToNext()
    cursor.getInt(0) == 0
   }
  }
 }

 fun clearAll() {
  val db = writableDatabase
  db.beginTransaction()
  try {
   LEDGER_TABLES.forEach { db.delete(it, null, null) }
   db.setTransactionSuccessful()
  } finally {
   db.endTransaction()
  }
 }
}

