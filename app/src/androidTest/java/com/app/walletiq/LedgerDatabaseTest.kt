package com.app.walletiq

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnitRunner
import com.app.walletiq.core.data.database.ExpenseDatabase
import com.app.walletiq.core.data.database.LedgerStore
import com.app.walletiq.core.data.repository.RoomLedgerRepository
import com.app.walletiq.core.domain.repository.SaveResult
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*

class TrackerTestRunner : AndroidJUnitRunner() {
    override fun newApplication(cl: ClassLoader, name: String, context: Context): Application =
        super.newApplication(cl, HiltTestApplication::class.java.name, context)
}

@HiltAndroidTest
class LedgerDatabaseTest {
    @get:Rule val hilt = HiltAndroidRule(this)
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: ExpenseDatabase
    private lateinit var repo: RoomLedgerRepository
    private val sample = Entry(0, 105, "Groceries", "memo", "2026-12-01", false, "Milk")

    @Before fun open() {
        hilt.inject()
        // Install catalog and icon packs for tests (HiltTestApplication doesn't do this)
        com.app.walletiq.core.model.CategoryCatalogSource.install(context.assets)
        com.app.walletiq.core.model.IconPackSource.install(context.assets)
        db = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java).build()
        repo = RoomLedgerRepository(db, LedgerStore(db), Dispatchers.IO)
    }

    @After fun close() = db.close()

    @Test fun duplicateReviewExcludesEditedId() = runBlocking {
        val id = (repo.save(sample).getOrThrow() as SaveResult.Saved).id
        assertEquals(SaveResult.PossibleDuplicate, repo.save(sample.copy(category = "Other")).getOrThrow())
        assertEquals(SaveResult.Saved(id), repo.save(sample.copy(id = id, note = "edit")).getOrThrow())
        repo.save(sample, true).getOrThrow()
        assertEquals(2, db.ledger().entries().size)
    }

    @Test fun backupRoundTripAndInvalidRestoreRollBack() = runBlocking {
        repo.save(sample).getOrThrow()
        repo.budget("Groceries", 700).getOrThrow()
        val json = repo.backup().getOrThrow()
        val broken = JSONObject(json)
        broken.getJSONArray("entries").getJSONObject(0).put("cents", -1)
        assertTrue(repo.restore(broken.toString()).isFailure)
        assertEquals("Milk", db.ledger().entries().single().description)
        repo.delete(db.ledger().entries().single().id).getOrThrow()
        repo.restore(json).getOrThrow()
        assertEquals(700L, db.ledger().budgets().single().cents)
        assertEquals("memo", db.ledger().entries().single().note)
    }

    @Test fun backupIsFormatTen() = runBlocking {
        repo.save(sample).getOrThrow()
        assertEquals(10, JSONObject(repo.backup().getOrThrow()).getInt("format"))
    }

    @Test fun formatNineBackupStillRestores() = runBlocking {
        repo.save(sample).getOrThrow()
        val nine = JSONObject(repo.backup().getOrThrow()).put("format", 9)
        repo.delete(db.ledger().entries().single().id).getOrThrow()
        assertTrue(repo.restore(nine.toString()).isSuccess)
        assertEquals(1, db.ledger().entries().size)
    }

    @Test fun formatElevenIsRejectedAndDataKept() = runBlocking {
        repo.save(sample).getOrThrow()
        val eleven = JSONObject(repo.backup().getOrThrow()).put("format", 11)
        assertTrue(repo.restore(eleven.toString()).isFailure)
        assertEquals(1, db.ledger().entries().size)
    }

    @Test fun postingTwiceDoesNotDuplicateOrReviveDeletedPayment() = runBlocking {
        val today = LocalDate.now()
        repo.saveRule(RecurringRule(0, 350, "Housing", "rent", today.toString(),
            "Monthly", true, today.toString(), false)).getOrThrow()
        repo.postDue(today).getOrThrow()
        val id = db.ledger().entries().single().id
        repo.delete(id).getOrThrow()
        repo.postDue(today).getOrThrow()
        assertTrue(db.ledger().entries().isEmpty())
        assertEquals(id, db.ledger().occurrences().single().entryId)
    }

    @Test fun reassignmentKeepsIdAndCombinesBudget() = runBlocking {
        repo.saveCategory(null, "Hobbies", "shopping-cart").getOrThrow()
        val id = (repo.save(sample.copy(category = "Hobbies")).getOrThrow() as SaveResult.Saved).id
        repo.budget("Hobbies", 200).getOrThrow()
        repo.budget("Groceries", 300).getOrThrow()
        assertTrue(repo.deleteCategory("Hobbies", null).isFailure)
        repo.deleteCategory("Hobbies", "Groceries").getOrThrow()
        val ledger = withTimeout(10000) { repo.ledger.first().getOrThrow() }
        assertEquals(id, ledger.entries.single().id)
        assertEquals("Groceries", ledger.entries.single().category)
        assertEquals(500L, ledger.budgets["Groceries"])
        assertFalse("Hobbies" in ledger.categories)
    }

    @Test fun budgetOnParentWithChildrenAllowed() = runBlocking {
        // NEW RULE: Parent budgets are allowed even when children exist
        assertTrue(repo.budget("Utilities", 100).isSuccess)
        assertTrue(repo.budget("Utilities › Home Gas", 100).isSuccess)
        val ledger = withTimeout(10000) { repo.ledger.first().getOrThrow() }
        assertEquals(100L, ledger.budgets["Utilities"])
        assertEquals(100L, ledger.budgets["Utilities › Home Gas"])
    }

    @Test fun firstChildCreatesOtherAndKeepsParentBudget() = runBlocking {
        // NEW RULE: First child creates Other, but parent budget stays on parent
        repo.saveCategory(null, "Hobbies", "shopping-cart").getOrThrow()
        repo.budget("Hobbies", 5000).getOrThrow()
        repo.saveCategory(null, "Hobbies › Crafts", "scissors").getOrThrow()
        val ledger = withTimeout(10000) { repo.ledger.first().getOrThrow() }
        assertTrue("Hobbies › Other" in ledger.categories)
        assertEquals(5000L, ledger.budgets["Hobbies"]) // Budget stays on parent
        assertFalse("Hobbies › Other" in ledger.budgets) // Other has no budget
    }

    @Test fun secondChildDoesNotTouchOther() = runBlocking {
        repo.saveCategory(null, "Hobbies", "shopping-cart").getOrThrow()
        repo.budget("Hobbies", 5000).getOrThrow()
        repo.saveCategory(null, "Hobbies › Crafts", "scissors").getOrThrow()
        repo.budget("Hobbies › Other", 7000).getOrThrow()
        repo.saveCategory(null, "Hobbies › Gaming", "gamepad-2").getOrThrow()
        val ledger = withTimeout(10000) { repo.ledger.first().getOrThrow() }
        // Parent budget and Other budget coexist
        assertEquals(5000L, ledger.budgets["Hobbies"])
        assertEquals(7000L, ledger.budgets["Hobbies › Other"])
        assertEquals(1, ledger.categories.count { it == "Hobbies › Other" })
    }

    @Test fun firstChildNamedOtherCreatesOnlyOne() = runBlocking {
        // NEW RULE: When first child is named "Other", parent budget stays on parent
        repo.saveCategory(null, "Projects", "briefcase").getOrThrow()
        repo.budget("Projects", 5000).getOrThrow()
        repo.saveCategory(null, "Projects › Other", "tag").getOrThrow()
        val ledger = withTimeout(10000) { repo.ledger.first().getOrThrow() }
        assertEquals(1, ledger.categories.count { it == "Projects › Other" })
        assertEquals(5000L, ledger.budgets["Projects"]) // Budget stays on parent
        assertFalse("Projects › Other" in ledger.budgets) // Other has no budget yet
    }

    @Test fun renameIntoParentWithNoChildrenCreatesOther() = runBlocking {
        repo.saveCategory(null, "Office", "calculator").getOrThrow()
        repo.saveCategory(null, "Stationery", "pencil").getOrThrow()
        repo.saveCategory("Stationery", "Office › Stationery", "pencil").getOrThrow()
        val ledger = withTimeout(10000) { repo.ledger.first().getOrThrow() }
        assertTrue("Office › Other" in ledger.categories)
    }

    @Test fun removeBudgetDeletesRow() = runBlocking {
        repo.budget("Groceries", 100).getOrThrow()
        repo.removeBudget("Groceries").getOrThrow()
        val ledger = withTimeout(10000) { repo.ledger.first().getOrThrow() }
        assertFalse("Groceries" in ledger.budgets)
    }

    @Test fun deleteCategoryWithParentReplacementFails() = runBlocking {
        repo.saveCategory(null, "Hobbies", "shopping-cart").getOrThrow()
        repo.saveCategory(null, "Hobbies › Crafts", "scissors").getOrThrow()
        repo.saveCategory(null, "Sports", "dumbbell").getOrThrow()
        val result = repo.deleteCategory("Sports", "Hobbies")
        assertTrue(result.isFailure)
    }

    @Test fun migratePopulatedVersionNine() {
        val name = "migration-${UUID.randomUUID()}.db"
        try {
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { old ->
                old.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT, cents INTEGER NOT NULL, category TEXT NOT NULL, note TEXT NOT NULL, date TEXT NOT NULL, income INTEGER NOT NULL, description TEXT NOT NULL DEFAULT '')")
                old.execSQL("CREATE TABLE budgets (category TEXT PRIMARY KEY, cents INTEGER NOT NULL)")
                old.execSQL("CREATE TABLE hidden_categories (name TEXT PRIMARY KEY)")
                old.execSQL("CREATE TABLE deleted_categories (name_key TEXT PRIMARY KEY)")
                old.execSQL("CREATE TABLE custom_categories (name_key TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, icon TEXT NOT NULL DEFAULT '🏷️')")
                old.execSQL("CREATE TABLE IF NOT EXISTS recurring (id INTEGER PRIMARY KEY AUTOINCREMENT, cents INTEGER NOT NULL, category TEXT NOT NULL, note TEXT NOT NULL, start_date TEXT NOT NULL, frequency TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1)")
                old.execSQL("CREATE TABLE IF NOT EXISTS recurring_occurrences (recurring_id INTEGER NOT NULL, date TEXT NOT NULL, entry_id INTEGER NOT NULL, PRIMARY KEY(recurring_id,date))")
                old.execSQL("ALTER TABLE recurring ADD COLUMN end_date TEXT")
                old.execSQL("ALTER TABLE recurring ADD COLUMN income INTEGER NOT NULL DEFAULT 0")
                old.execSQL("ALTER TABLE recurring ADD COLUMN effective_on TEXT")
                old.execSQL("INSERT INTO entries VALUES(7,105,'Groceries','memo','2026-12-01',0,'Milk')")
                old.execSQL("INSERT INTO budgets VALUES('Groceries',500)")
                old.execSQL("INSERT INTO recurring VALUES(3,105,'Groceries','memo','2026-12-01','Monthly',1,NULL,0,NULL)")
                old.execSQL("INSERT INTO recurring_occurrences VALUES(3,'2026-12-01',7)")
                old.execSQL("INSERT INTO custom_categories VALUES('hobbies','Hobbies','shopping-cart')")
                old.execSQL("INSERT INTO hidden_categories VALUES('Other')")
                old.execSQL("INSERT INTO deleted_categories VALUES('shopping')")
                old.execSQL("UPDATE sqlite_sequence SET seq=99")
                old.version = 9
            }
            val migrated = Room.databaseBuilder(context, ExpenseDatabase::class.java, name)
                .addMigrations(*ExpenseDatabase.migrations).build()
            try {
                val dao = migrated.ledger()
                assertEquals(sample.copy(id = 7), dao.entries().single())
                assertEquals(500L, dao.budgets().single().cents)
                assertEquals(3L, dao.rules().single().id)
                assertEquals(7L, dao.occurrences().single().entryId)
                val categories = dao.categories()
                println("DEBUG migratePopulatedVersionNine: categories = ${categories.map { it.name }}")
                assertEquals("Hobbies", categories.single { it.name == "Hobbies" }.name)
                assertEquals("Other", dao.hidden().single())
                assertEquals("shopping", dao.deleted().single())
                migrated.openHelper.readableDatabase.query("SELECT seq FROM sqlite_sequence ORDER BY name").use {
                    assertEquals(2, it.count)
                    while (it.moveToNext()) assertEquals(99L, it.getLong(0))
                }
            } finally { migrated.close() }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun migrateVersionTenToElevenRenamesAndCreatesIconTable() {
        val name = "migration-${UUID.randomUUID()}.db"
        try {
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { old ->
                old.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, cents INTEGER NOT NULL, category TEXT NOT NULL, note TEXT NOT NULL, date TEXT NOT NULL, income INTEGER NOT NULL, description TEXT NOT NULL DEFAULT '')")
                old.execSQL("CREATE TABLE budgets (category TEXT NOT NULL PRIMARY KEY, cents INTEGER NOT NULL)")
                old.execSQL("CREATE TABLE hidden_categories (name TEXT NOT NULL PRIMARY KEY)")
                old.execSQL("CREATE TABLE deleted_categories (name_key TEXT NOT NULL PRIMARY KEY)")
                old.execSQL("CREATE TABLE custom_categories (name_key TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, icon TEXT NOT NULL DEFAULT '🏷️')")
                old.execSQL("CREATE TABLE recurring (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, cents INTEGER NOT NULL, category TEXT NOT NULL, note TEXT NOT NULL, start_date TEXT NOT NULL, frequency TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1, end_date TEXT, income INTEGER NOT NULL DEFAULT 0, effective_on TEXT)")
                old.execSQL("CREATE TABLE recurring_occurrences (recurring_id INTEGER NOT NULL, date TEXT NOT NULL, entry_id INTEGER NOT NULL, PRIMARY KEY(recurring_id,date))")
                old.execSQL("INSERT INTO entries VALUES(1,100,'Dining','lunch','2026-12-01',0,'')")
                old.execSQL("INSERT INTO entries VALUES(2,200,'Utilities › Gas','bill','2026-12-02',0,'')")
                old.execSQL("INSERT INTO budgets VALUES('Dining',500)")
                old.execSQL("INSERT INTO budgets VALUES('Utilities › Gas',300)")
                old.execSQL("INSERT INTO recurring VALUES(1,100,'Dining','lunch','2026-12-01','Monthly',1,NULL,0,NULL)")
                old.execSQL("INSERT INTO hidden_categories VALUES('Dining')")
                old.execSQL("INSERT INTO deleted_categories VALUES('dining › takeout')")
                old.execSQL("INSERT INTO custom_categories VALUES('dining › breakfast','Dining › Breakfast','☕')")
                old.version = 10
            }
            val migrated = Room.databaseBuilder(context, ExpenseDatabase::class.java, name)
                .addMigrations(*ExpenseDatabase.migrations).build()
            try {
                val dao = migrated.ledger()
                // Verify entries were renamed
                val entries = dao.entries()
                assertEquals(2, entries.size)
                assertTrue(entries.any { it.category == "Eat Out" })
                assertTrue(entries.any { it.category == "Utilities › Home Gas" })

                // Verify budgets were renamed
                val budgets = dao.budgets()
                assertTrue(budgets.any { it.category == "Eat Out" && it.cents == 500L })
                assertTrue(budgets.any { it.category == "Utilities › Home Gas" && it.cents == 300L })

                // Verify recurring were renamed
                val rules = dao.rules()
                println("DEBUG migratePopulatedVersionNine: rules = ${rules.map { it.category }}")
                assertEquals("Eat Out", rules.single { it.category == "Eat Out" }.category)

                // Verify hidden_categories were renamed
                val hidden = dao.hidden()
                assertTrue("Eat Out" in hidden)

                // Verify deleted_categories were renamed
                val deleted = dao.deleted()
                assertTrue("eat out › takeout" in deleted)

                // Verify custom_categories were renamed
                val categories = dao.categories()
                assertTrue(categories.any { it.key == "eat out › breakfast" && it.name == "Eat Out › Breakfast" })

                // Verify category_icons table was created
                migrated.openHelper.readableDatabase.query("SELECT name FROM sqlite_master WHERE type='table' AND name='category_icons'").use {
                    assertTrue(it.moveToFirst())
                }
            } finally { migrated.close() }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun migrateVersionTenToElevenHandlesCustomChildrenAndCollisions() {
        val name = "migration-${UUID.randomUUID()}.db"
        try {
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { old ->
                old.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, cents INTEGER NOT NULL, category TEXT NOT NULL, note TEXT NOT NULL, date TEXT NOT NULL, income INTEGER NOT NULL, description TEXT NOT NULL DEFAULT '')")
                old.execSQL("CREATE TABLE budgets (category TEXT NOT NULL PRIMARY KEY, cents INTEGER NOT NULL)")
                old.execSQL("CREATE TABLE hidden_categories (name TEXT NOT NULL PRIMARY KEY)")
                old.execSQL("CREATE TABLE deleted_categories (name_key TEXT NOT NULL PRIMARY KEY)")
                old.execSQL("CREATE TABLE custom_categories (name_key TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, icon TEXT NOT NULL DEFAULT '🏷️')")
                old.execSQL("CREATE TABLE recurring (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, cents INTEGER NOT NULL, category TEXT NOT NULL, note TEXT NOT NULL, start_date TEXT NOT NULL, frequency TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1, end_date TEXT, income INTEGER NOT NULL DEFAULT 0, effective_on TEXT)")
                old.execSQL("CREATE TABLE recurring_occurrences (recurring_id INTEGER NOT NULL, date TEXT NOT NULL, entry_id INTEGER NOT NULL, PRIMARY KEY(recurring_id,date))")
                // Insert custom "Dining › Pizza" child
                old.execSQL("INSERT INTO custom_categories VALUES('dining › pizza','Dining › Pizza','🍕')")
                // Insert existing custom "Eat Out" that collides with the renamed "Dining"
                old.execSQL("INSERT INTO custom_categories VALUES('eat out','Eat Out','🍽️')")
                // Insert a custom category that collides with new built-in "Travel"
                old.execSQL("INSERT INTO custom_categories VALUES('travel','TRAVEL','✈️')")
                // Insert entries
                old.execSQL("INSERT INTO entries VALUES(1,100,'Dining › Pizza','pizza','2026-12-01',0,'')")
                old.execSQL("INSERT INTO entries VALUES(2,200,'Dining','generic','2026-12-02',0,'')")
                old.execSQL("INSERT INTO entries VALUES(3,300,'Eat Out','pre-existing','2026-12-03',0,'')")
                old.execSQL("INSERT INTO entries VALUES(4,400,'TRAVEL','trip','2026-12-04',0,'')")
                // Insert budgets
                old.execSQL("INSERT INTO budgets VALUES('Dining',500)")
                old.execSQL("INSERT INTO budgets VALUES('Eat Out',300)")
                old.version = 10
            }
            val migrated = Room.databaseBuilder(context, ExpenseDatabase::class.java, name)
                .addMigrations(*ExpenseDatabase.migrations).build()
            try {
                val dao = migrated.ledger()
                // Verify custom "Dining › Pizza" was renamed to "Eat Out › Pizza"
                val categories = dao.categories()
                assertTrue(categories.any { it.key == "eat out › pizza" && it.name == "Eat Out › Pizza" })
                assertFalse(categories.any { it.key == "dining › pizza" })

                // Verify entries were renamed
                val entries = dao.entries()
                assertTrue(entries.any { it.category == "Eat Out › Pizza" && it.note == "pizza" })
                assertTrue(entries.any { it.category == "Eat Out" && it.note == "generic" })
                assertTrue(entries.any { it.category == "Eat Out" && it.note == "pre-existing" })

                // Verify collision: custom "Eat Out" should remain (original one kept)
                assertTrue(categories.any { it.name == "Eat Out" })

                // Verify collision dedupe: custom "TRAVEL" should be dropped (new built-in wins)
                assertFalse(categories.any { it.key == "travel" })
                // Entry should be rewritten to canonical "Travel"
                assertTrue(entries.any { it.category == "Travel" && it.note == "trip" })

                // Verify budgets: existing "Eat Out" kept
                val budgets = dao.budgets()
                assertEquals(300L, budgets.single { it.category == "Eat Out" }.cents)
            } finally { migrated.close() }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun toggleRuleSetsEffectiveOnWhenActivating() = runBlocking {
        val today = LocalDate.now()
        val rule = RecurringRule(0, 350, "Housing", "rent", today.minusMonths(6).toString(),
            "Monthly", true, null, false)
        repo.saveRule(rule).getOrThrow()
        val ruleId = db.ledger().rules().single().id

        // Deactivate then reactivate
        repo.activate(ruleId, false).getOrThrow()
        assertFalse(db.ledger().rules().single().active)

        repo.activate(ruleId, true).getOrThrow()
        val reactivated = db.ledger().rules().single()
        assertTrue(reactivated.active)
        assertEquals(today.toString(), reactivated.effectiveOn)
    }

    @Test fun resumingPausedRuleDoesNotBackfillMissedPayments() = runBlocking {
        val today = LocalDate.now()
        val start = today.minusMonths(3)
        repo.saveRule(RecurringRule(0, 350, "Housing", "rent", start.toString(), "Monthly", true, null, false)).getOrThrow()
        val ruleId = db.ledger().rules().single().id
        repo.activate(ruleId, false).getOrThrow()

        // Simulate the pause: only the first payment was posted before the rule was paused.
        val sql = db.openHelper.writableDatabase
        sql.execSQL("DELETE FROM entries WHERE id IN (SELECT entry_id FROM recurring_occurrences WHERE recurring_id=$ruleId AND date>'$start')")
        sql.execSQL("DELETE FROM recurring_occurrences WHERE recurring_id=$ruleId AND date>'$start'")
        assertEquals(listOf(start.toString()), db.ledger().entries().map { it.date })

        repo.activate(ruleId, true).getOrThrow()

        // Nothing is posted for the dates that fell inside the pause.
        val missed = db.ledger().entries().map { it.date }.filter { it > start.toString() && it < today.toString() }
        assertTrue("payments missed while paused were backfilled: $missed", missed.isEmpty())
    }

    @Test fun updatePostedSkipsEntriesEditedByHand() = runBlocking {
        val today = LocalDate.now()
        val rule = RecurringRule(0, 350, "Housing", "rent", today.minusMonths(2).toString(), "Monthly", true, null, false)
        repo.saveRule(rule).getOrThrow()
        val ruleId = db.ledger().rules().single().id
        val handEdited = db.ledger().entries().first()
        db.openHelper.writableDatabase.execSQL("UPDATE entries SET cents=999 WHERE id=${handEdited.id}")

        repo.saveRule(rule.copy(id = ruleId, cents = 400), updatePosted = true).getOrThrow()

        val after = db.ledger().entries()
        assertEquals(999L, after.single { it.id == handEdited.id }.cents)
        assertTrue(after.filter { it.id != handEdited.id }.all { it.cents == 400L })
    }

    @Test fun deleteRuleWithDeletePostedRemovesEntries() = runBlocking {
        val today = LocalDate.now()
        val rule = RecurringRule(0, 350, "Housing", "rent", today.minusMonths(2).toString(),
            "Monthly", true, null, false)
        repo.saveRule(rule).getOrThrow()
        repo.postDue(today).getOrThrow()

        val ruleId = db.ledger().rules().single().id
        val posted = db.ledger().entries()
        assertTrue(posted.isNotEmpty())
        val postedIds = posted.map { it.id }.toSet()

        // Fix #4: delete with deletePosted = true removes entries
        repo.deleteRule(ruleId, deletePosted = true).getOrThrow()
        assertTrue(db.ledger().rules().isEmpty())
        assertTrue(db.ledger().entries().none { it.id in postedIds })
        assertTrue(db.ledger().occurrences().isEmpty())
    }

    @Test fun deleteRuleWithoutDeletePostedKeepsEntries() = runBlocking {
        val today = LocalDate.now()
        val rule = RecurringRule(0, 350, "Housing", "rent", today.minusMonths(2).toString(),
            "Monthly", true, null, false)
        repo.saveRule(rule).getOrThrow()
        repo.postDue(today).getOrThrow()

        val ruleId = db.ledger().rules().single().id
        val posted = db.ledger().entries()
        assertTrue(posted.isNotEmpty())
        val postedCount = posted.size

        // Default behavior: keep entries
        repo.deleteRule(ruleId, deletePosted = false).getOrThrow()
        assertTrue(db.ledger().rules().isEmpty())
        assertEquals(postedCount, db.ledger().entries().size)
    }

    @Test fun postedCountIncludesOnlyExistingEntries() = runBlocking {
        val today = LocalDate.now()
        val rule = RecurringRule(0, 350, "Housing", "rent", today.minusMonths(2).toString(),
            "Monthly", true, null, false)
        repo.saveRule(rule).getOrThrow()
        repo.postDue(today).getOrThrow()

        val ruleId = db.ledger().rules().single().id
        val entries = db.ledger().entries()
        val initialCount = entries.size

        val posted = repo.postedCount(ruleId).getOrThrow()
        assertEquals(initialCount, posted)

        // Delete one entry manually
        repo.delete(entries.first().id).getOrThrow()

        // Posted count should decrease
        val afterDelete = repo.postedCount(ruleId).getOrThrow()
        assertEquals(initialCount - 1, afterDelete)
    }

    @Test fun saveRuleWithUpdatePostedModifiesEntries() = runBlocking {
        val today = LocalDate.now()
        val rule = RecurringRule(0, 350, "Housing", "rent", today.minusMonths(2).toString(),
            "Monthly", true, null, false)
        repo.saveRule(rule).getOrThrow()
        repo.postDue(today).getOrThrow()

        val ruleId = db.ledger().rules().single().id
        val original = db.ledger().entries()
        assertTrue(original.all { it.cents == 350L && it.category == "Housing" && it.note == "rent" })

        // Fix #2: update posted entries when updatePosted = true
        val updated = rule.copy(id = ruleId, cents = 400, category = "Utilities", note = "updated")
        repo.saveRule(updated, updatePosted = true).getOrThrow()

        val after = db.ledger().entries()
        assertTrue(after.all { it.cents == 400L && it.category == "Utilities" && it.note == "updated" })
    }

    @Test fun saveRuleWithoutUpdatePostedKeepsOldValues() = runBlocking {
        val today = LocalDate.now()
        val rule = RecurringRule(0, 350, "Housing", "rent", today.minusMonths(2).toString(),
            "Monthly", true, null, false)
        repo.saveRule(rule).getOrThrow()
        repo.postDue(today).getOrThrow()

        val ruleId = db.ledger().rules().single().id
        val original = db.ledger().entries()

        // Default: don't update posted entries
        val updated = rule.copy(id = ruleId, cents = 400, category = "Utilities", note = "updated")
        repo.saveRule(updated, updatePosted = false).getOrThrow()

        val after = db.ledger().entries()
        assertTrue(after.all { it.cents == 350L && it.category == "Housing" && it.note == "rent" })
    }
}
