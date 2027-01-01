package com.sparkwave.walletatease

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnitRunner
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.data.database.LedgerStore
import com.sparkwave.walletatease.core.data.repository.RoomLedgerRepository
import com.sparkwave.walletatease.core.domain.repository.SaveResult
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
import io.mockk.mockk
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

    // Only the app-level helpers come from Hilt. The database is a fresh in-memory one per test;
    // the injected ExpenseDatabase is the dev app's real expenses.db and must never be touched here.
    @javax.inject.Inject internal lateinit var activeLedgerStore: com.sparkwave.walletatease.core.data.ActiveLedgerStore
    @javax.inject.Inject internal lateinit var authenticator: com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator
    @javax.inject.Inject internal lateinit var syncController: com.sparkwave.walletatease.core.sync.SyncController
    @javax.inject.Inject internal lateinit var errorReporter: com.sparkwave.walletatease.core.domain.account.ErrorReporter
    private lateinit var db: ExpenseDatabase
    private lateinit var repo: RoomLedgerRepository
    private lateinit var store: LedgerStore

    private val sample = Entry("", 105, "Groceries", "memo", "2026-12-01", false, "Milk")

    @Before fun open() {
        hilt.inject()
        // Install catalog and icon packs for tests (HiltTestApplication doesn't do this)
        com.sparkwave.walletatease.core.model.CategoryCatalogSource.install(context.assets)
        com.sparkwave.walletatease.core.model.IconPackSource.install(context.assets)
        db = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java)
            .addCallback(ExpenseDatabase.callback())
            .build()
        store = LedgerStore(db, activeLedgerStore, authenticator)
        repo = RoomLedgerRepository(db, store, activeLedgerStore, syncController, errorReporter, Dispatchers.IO)
    }

    @After fun close() = db.close()

    private suspend fun ledger() = withTimeout(10000) { repo.ledger.first().getOrThrow() }

    @Test fun duplicateReviewExcludesEditedId() = runBlocking {
        val id = (repo.save(sample).getOrThrow() as SaveResult.Saved).id
        assertEquals(SaveResult.PossibleDuplicate, repo.save(sample.copy(category = "Other")).getOrThrow())
        assertEquals(SaveResult.Saved(id), repo.save(sample.copy(id = id, note = "edit")).getOrThrow())
        repo.save(sample, true).getOrThrow()
        assertEquals(2, ledger().entries.size)
    }

    @Test fun backupRoundTripAndInvalidRestoreRollBack() = runBlocking {
        repo.save(sample).getOrThrow()
        repo.budget("Groceries", 700).getOrThrow()
        val json = repo.backup().getOrThrow()
        val broken = JSONObject(json)
        broken.getJSONArray("entries").getJSONObject(0).put("cents", -1)
        assertTrue(repo.restore(broken.toString()).isFailure)
        assertEquals("Milk", ledger().entries.single().description)
        repo.delete(ledger().entries.single().id).getOrThrow()
        repo.restore(json).getOrThrow()
        assertEquals(700L, ledger().budgets["Groceries"])
        assertEquals("memo", ledger().entries.single().note)
    }

    @Test fun backupIsFormatEleven() = runBlocking {
        repo.save(sample).getOrThrow()
        assertEquals(11, JSONObject(repo.backup().getOrThrow()).getInt("format"))
    }

    @Test fun formatTenBackupStillRestores() = runBlocking {
        // Real format-10 shape: integer ids, category names and a budgets object.
        val ten = JSONObject()
            .put("format", 10)
            .put("customCategories", org.json.JSONArray())
            .put("hiddenCategories", org.json.JSONArray())
            .put("deletedCategories", org.json.JSONArray())
            .put("categoryIcons", org.json.JSONArray())
            .put("entries", org.json.JSONArray().put(JSONObject()
                .put("id", 1).put("cents", 105).put("category", "Groceries").put("note", "memo")
                .put("date", "2026-12-01").put("income", false).put("description", "Milk")))
            .put("budgets", JSONObject().put("Groceries", 700))
            .put("rules", org.json.JSONArray())
            .put("occurrences", org.json.JSONArray())
        repo.save(sample.copy(note = "replaced")).getOrThrow()
        assertTrue(repo.restore(ten.toString()).isSuccess)
        assertEquals("memo", ledger().entries.single().note)
        assertEquals(700L, ledger().budgets["Groceries"])
    }

    @Test fun formatTwelveIsRejectedAndDataKept() = runBlocking {
        repo.save(sample).getOrThrow()
        val twelve = JSONObject(repo.backup().getOrThrow()).put("format", 12)
        assertTrue(repo.restore(twelve.toString()).isFailure)
        assertEquals(1, ledger().entries.size)
    }

    @Test fun postingTwiceDoesNotDuplicateOrReviveDeletedPayment() = runBlocking {
        val today = LocalDate.now()
        repo.saveRule(RecurringRule("", 350, "Housing", "rent", today.toString(),
            "Monthly", true, today.toString(), false)).getOrThrow()
        repo.postDue(today).getOrThrow()
        val id = ledger().entries.single().id
        repo.delete(id).getOrThrow()
        repo.postDue(today).getOrThrow()
        assertTrue(ledger().entries.isEmpty())
        // v12: the deleted payment stays as a tombstone that still marks the occurrence as posted.
        db.openHelper.writableDatabase.query("SELECT COUNT(*), MIN(deleted) FROM entries WHERE id=?", arrayOf(id)).use {
            it.moveToFirst()
            assertEquals(1, it.getInt(0))
            assertEquals(1, it.getInt(1))
        }
    }

    @Test fun reassignmentKeepsIdAndCombinesBudget() = runBlocking {
        repo.saveCategory(null, "Hobbies", "shopping-cart").getOrThrow()
        val id = (repo.save(sample.copy(category = "Hobbies")).getOrThrow() as SaveResult.Saved).id
        repo.budget("Hobbies", 200).getOrThrow()
        repo.budget("Groceries", 300).getOrThrow()
        assertTrue(repo.deleteCategory("Hobbies", null).isFailure)
        repo.deleteCategory("Hobbies", "Groceries").getOrThrow()
        val data = ledger()
        assertEquals(id, data.entries.single().id)
        assertEquals("Groceries", data.entries.single().category)
        assertEquals(500L, data.budgets["Groceries"])
        assertFalse("Hobbies" in data.categories)
    }

    @Test fun budgetOnParentWithChildrenAllowed() = runBlocking {
        // NEW RULE: Parent budgets are allowed even when children exist
        assertTrue(repo.budget("Utilities", 100).isSuccess)
        assertTrue(repo.budget("Utilities › Home Gas", 100).isSuccess)
        val data = ledger()
        assertEquals(100L, data.budgets["Utilities"])
        assertEquals(100L, data.budgets["Utilities › Home Gas"])
    }

    @Test fun firstChildCreatesOtherAndKeepsParentBudget() = runBlocking {
        // NEW RULE: First child creates Other, but parent budget stays on parent
        repo.saveCategory(null, "Hobbies", "shopping-cart").getOrThrow()
        repo.budget("Hobbies", 5000).getOrThrow()
        repo.saveCategory(null, "Hobbies › Crafts", "scissors").getOrThrow()
        val data = ledger()
        assertTrue("Hobbies › Other" in data.categories)
        assertEquals(5000L, data.budgets["Hobbies"]) // Budget stays on parent
        assertFalse("Hobbies › Other" in data.budgets) // Other has no budget
    }

    @Test fun secondChildDoesNotTouchOther() = runBlocking {
        repo.saveCategory(null, "Hobbies", "shopping-cart").getOrThrow()
        repo.budget("Hobbies", 5000).getOrThrow()
        repo.saveCategory(null, "Hobbies › Crafts", "scissors").getOrThrow()
        repo.budget("Hobbies › Other", 7000).getOrThrow()
        repo.saveCategory(null, "Hobbies › Gaming", "gamepad-2").getOrThrow()
        val data = ledger()
        // Parent budget and Other budget coexist
        assertEquals(5000L, data.budgets["Hobbies"])
        assertEquals(7000L, data.budgets["Hobbies › Other"])
        assertEquals(1, data.categories.count { it == "Hobbies › Other" })
    }

    @Test fun firstChildNamedOtherCreatesOnlyOne() = runBlocking {
        // NEW RULE: When first child is named "Other", parent budget stays on parent
        repo.saveCategory(null, "Projects", "briefcase").getOrThrow()
        repo.budget("Projects", 5000).getOrThrow()
        repo.saveCategory(null, "Projects › Other", "tag").getOrThrow()
        val data = ledger()
        assertEquals(1, data.categories.count { it == "Projects › Other" })
        assertEquals(5000L, data.budgets["Projects"]) // Budget stays on parent
        assertFalse("Projects › Other" in data.budgets) // Other has no budget yet
    }

    @Test fun renameIntoParentWithNoChildrenCreatesOther() = runBlocking {
        repo.saveCategory(null, "Office", "calculator").getOrThrow()
        repo.saveCategory(null, "Stationery", "pencil").getOrThrow()
        repo.saveCategory("Stationery", "Office › Stationery", "pencil").getOrThrow()
        val data = ledger()
        assertTrue("Office › Other" in data.categories)
    }

    @Test fun removeBudgetDeletesRow() = runBlocking {
        repo.budget("Groceries", 100).getOrThrow()
        repo.removeBudget("Groceries").getOrThrow()
        val data = ledger()
        assertFalse("Groceries" in data.budgets)
    }

    @Test fun deleteCategoryWithParentReplacementFails() = runBlocking {
        repo.saveCategory(null, "Hobbies", "shopping-cart").getOrThrow()
        repo.saveCategory(null, "Hobbies › Crafts", "scissors").getOrThrow()
        repo.saveCategory(null, "Sports", "dumbbell").getOrThrow()
        val result = repo.deleteCategory("Sports", "Hobbies")
        assertTrue(result.isFailure)
    }

    @Test fun toggleRuleSetsEffectiveOnWhenActivating() = runBlocking {
        val today = LocalDate.now()
        val rule = RecurringRule("", 350, "Housing", "rent", today.minusMonths(6).toString(),
            "Monthly", true, null, false)
        repo.saveRule(rule).getOrThrow()
        val ruleId = ledger().rules.single().id

        // Deactivate then reactivate
        repo.activate(ruleId, false).getOrThrow()
        assertFalse(ledger().rules.single().active)

        repo.activate(ruleId, true).getOrThrow()
        val reactivated = ledger().rules.single()
        assertTrue(reactivated.active)
        assertEquals(today.toString(), reactivated.effectiveOn)
    }

    @Test fun resumingPausedRuleDoesNotBackfillMissedPayments() = runBlocking {
        val today = LocalDate.now()
        val start = today.minusMonths(3)
        repo.saveRule(RecurringRule("", 350, "Housing", "rent", start.toString(), "Monthly", true, null, false)).getOrThrow()
        val ruleId = ledger().rules.single().id
        repo.activate(ruleId, false).getOrThrow()

        // Simulate the pause: only the first payment was posted before the rule was paused.
        val sql = db.openHelper.writableDatabase
        sql.execSQL("DELETE FROM entries WHERE recurring_id='$ruleId' AND occurrence_date>'$start'")
        assertEquals(listOf(start.toString()), ledger().entries.map { it.date })

        repo.activate(ruleId, true).getOrThrow()

        // Nothing is posted for the dates that fell inside the pause.
        val missed = ledger().entries.map { it.date }.filter { it > start.toString() && it < today.toString() }
        assertTrue("payments missed while paused were backfilled: $missed", missed.isEmpty())
    }

    @Test fun updatePostedSkipsEntriesEditedByHand() = runBlocking {
        val today = LocalDate.now()
        val rule = RecurringRule("", 350, "Housing", "rent", today.minusMonths(2).toString(), "Monthly", true, null, false)
        repo.saveRule(rule).getOrThrow()
        val ruleId = ledger().rules.single().id
        val handEdited = ledger().entries.first()
        db.openHelper.writableDatabase.execSQL("UPDATE entries SET cents=999 WHERE id='${handEdited.id}'")

        repo.saveRule(rule.copy(id = ruleId, cents = 400), updatePosted = true).getOrThrow()

        val after = ledger().entries
        assertEquals(999L, after.single { it.id == handEdited.id }.cents)
        assertTrue(after.filter { it.id != handEdited.id }.all { it.cents == 400L })
    }

    @Test fun deleteRuleWithDeletePostedRemovesEntries() = runBlocking {
        val today = LocalDate.now()
        val rule = RecurringRule("", 350, "Housing", "rent", today.minusMonths(2).toString(),
            "Monthly", true, null, false)
        repo.saveRule(rule).getOrThrow()
        repo.postDue(today).getOrThrow()

        val ruleId = ledger().rules.single().id
        val posted = ledger().entries
        assertTrue(posted.isNotEmpty())
        val postedIds = posted.map { it.id }.toSet()

        // Fix #4: delete with deletePosted = true removes entries
        repo.deleteRule(ruleId, deletePosted = true).getOrThrow()
        val data = ledger()
        assertTrue(data.rules.isEmpty())
        assertTrue(data.entries.none { it.id in postedIds })
        assertTrue(data.occurrences.isEmpty())
    }

    @Test fun deleteRuleWithoutDeletePostedKeepsEntries() = runBlocking {
        val today = LocalDate.now()
        val rule = RecurringRule("", 350, "Housing", "rent", today.minusMonths(2).toString(),
            "Monthly", true, null, false)
        repo.saveRule(rule).getOrThrow()
        repo.postDue(today).getOrThrow()

        val ruleId = ledger().rules.single().id
        val posted = ledger().entries
        assertTrue(posted.isNotEmpty())
        val postedCount = posted.size

        // Default behavior: keep entries
        repo.deleteRule(ruleId, deletePosted = false).getOrThrow()
        val data = ledger()
        assertTrue(data.rules.isEmpty())
        assertEquals(postedCount, data.entries.size)
    }

    @Test fun postedCountIncludesOnlyExistingEntries() = runBlocking {
        val today = LocalDate.now()
        val rule = RecurringRule("", 350, "Housing", "rent", today.minusMonths(2).toString(),
            "Monthly", true, null, false)
        repo.saveRule(rule).getOrThrow()
        repo.postDue(today).getOrThrow()

        val ruleId = ledger().rules.single().id
        val entries = ledger().entries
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
        val rule = RecurringRule("", 350, "Housing", "rent", today.minusMonths(2).toString(),
            "Monthly", true, null, false)
        repo.saveRule(rule).getOrThrow()
        repo.postDue(today).getOrThrow()

        val ruleId = ledger().rules.single().id
        val original = ledger().entries
        assertTrue(original.all { it.cents == 350L && it.category == "Housing" && it.note == "rent" })

        // Fix #2: update posted entries when updatePosted = true
        val updated = rule.copy(id = ruleId, cents = 400, category = "Utilities", note = "updated")
        repo.saveRule(updated, updatePosted = true).getOrThrow()

        val after = ledger().entries
        assertTrue(after.all { it.cents == 400L && it.category == "Utilities" && it.note == "updated" })
    }

    @Test fun saveRuleWithoutUpdatePostedKeepsOldValues() = runBlocking {
        val today = LocalDate.now()
        val rule = RecurringRule("", 350, "Housing", "rent", today.minusMonths(2).toString(),
            "Monthly", true, null, false)
        repo.saveRule(rule).getOrThrow()
        repo.postDue(today).getOrThrow()

        val ruleId = ledger().rules.single().id

        // Default: don't update posted entries
        val updated = rule.copy(id = ruleId, cents = 400, category = "Utilities", note = "updated")
        repo.saveRule(updated, updatePosted = false).getOrThrow()

        val after = ledger().entries
        assertTrue(after.all { it.cents == 350L && it.category == "Housing" && it.note == "rent" })
    }

    @Test fun migrateVersionElevenToTwelve() {
        val name = "migration-v11-v12-${UUID.randomUUID()}.db"
        try {
            // Create v11 schema with Long IDs
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { old ->
                old.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, cents INTEGER NOT NULL, category TEXT NOT NULL, note TEXT NOT NULL, date TEXT NOT NULL, income INTEGER NOT NULL, description TEXT NOT NULL DEFAULT '')")
                old.execSQL("CREATE TABLE budgets (category TEXT NOT NULL PRIMARY KEY, cents INTEGER NOT NULL)")
                old.execSQL("CREATE TABLE hidden_categories (name TEXT NOT NULL PRIMARY KEY)")
                old.execSQL("CREATE TABLE deleted_categories (name_key TEXT NOT NULL PRIMARY KEY)")
                old.execSQL("CREATE TABLE custom_categories (name_key TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, icon TEXT NOT NULL DEFAULT '🏷️')")
                old.execSQL("CREATE TABLE category_icons (name_key TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, icon TEXT NOT NULL)")
                old.execSQL("CREATE TABLE recurring (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, cents INTEGER NOT NULL, category TEXT NOT NULL, note TEXT NOT NULL, start_date TEXT NOT NULL, frequency TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1, end_date TEXT, income INTEGER NOT NULL DEFAULT 0, effective_on TEXT)")
                old.execSQL("CREATE TABLE recurring_occurrences (recurring_id INTEGER NOT NULL, date TEXT NOT NULL, entry_id INTEGER NOT NULL, PRIMARY KEY(recurring_id,date))")

                // Insert test data with Long IDs
                old.execSQL("INSERT INTO entries VALUES(7,105,'Groceries','memo','2026-12-01',0,'Milk')")
                old.execSQL("INSERT INTO entries VALUES(8,200,'Transport','taxi','2026-12-02',0,'')")
                old.execSQL("INSERT INTO recurring VALUES(3,1200,'Housing','rent','2026-01-01','Monthly',1,NULL,0,NULL)")
                old.execSQL("INSERT INTO recurring VALUES(4,500,'Subscriptions','netflix','2026-01-15','Monthly',1,NULL,0,NULL)")
                old.execSQL("INSERT INTO recurring_occurrences VALUES(3,'2026-01-01',7)")
                old.execSQL("INSERT INTO budgets VALUES('Groceries',50000)")
                old.execSQL("INSERT INTO budgets VALUES('Transport',30000)")
                old.execSQL("INSERT INTO custom_categories VALUES('hobbies','Hobbies','🎨')")
                old.execSQL("INSERT INTO hidden_categories VALUES('Subscriptions')")
                old.execSQL("INSERT INTO deleted_categories VALUES('shopping')")
                old.execSQL("INSERT INTO category_icons VALUES('groceries','Groceries','🛒')")
                old.version = 11
            }

            // Migrate to v12
            val migrated = Room.databaseBuilder(context, ExpenseDatabase::class.java, name)
                .addMigrations(*ExpenseDatabase.migrations(context)).build()

            try {
                val testActiveLedger = mockk<com.sparkwave.walletatease.core.data.ActiveLedgerStore>(relaxed = true) {
                    io.mockk.every { activeLedgerId } returns kotlinx.coroutines.flow.MutableStateFlow("local-personal")
                }
                val testAuthenticator = mockk<com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator>(relaxed = true)
                val testSyncController = mockk<com.sparkwave.walletatease.core.sync.SyncController>(relaxed = true)
                val testErrorReporter = mockk<com.sparkwave.walletatease.core.domain.account.ErrorReporter>(relaxed = true)
                val migratedStore = LedgerStore(migrated, testActiveLedger, testAuthenticator)
                val migratedRepo = RoomLedgerRepository(migrated, migratedStore, testActiveLedger, testSyncController, testErrorReporter, Dispatchers.IO)

                runBlocking {
                    val data = withTimeout(10000) { migratedRepo.ledger.first().getOrThrow() }

                    // Verify entries migrated with UUID String IDs
                    assertEquals(2, data.entries.size)
                    val groceryEntry = data.entries.find { it.category == "Groceries" }
                    assertNotNull(groceryEntry)
                    assertTrue(groceryEntry!!.id.length > 10) // UUID format
                    assertFalse(groceryEntry.id.all { it.isDigit() }) // Not a plain integer
                    assertEquals(105L, groceryEntry.cents)
                    assertEquals("memo", groceryEntry.note)
                    assertEquals("Milk", groceryEntry.description)

                    // Verify recurring rules migrated with UUID IDs
                    assertEquals(2, data.rules.size)
                    val housingRule = data.rules.find { it.category == "Housing" }
                    assertNotNull(housingRule)
                    assertTrue(housingRule!!.id.length > 10) // UUID format
                    assertEquals(1200L, housingRule.cents)
                    assertEquals("rent", housingRule.note)

                    // Verify recurring occurrences folded into entries
                    assertEquals(1, data.occurrences.size)
                    val occurrence = data.occurrences.single()
                    assertTrue(occurrence.ruleId.length > 10) // UUID format
                    assertTrue(occurrence.entryId.length > 10) // UUID format
                    assertEquals("2026-01-01", occurrence.date)

                    // Verify budgets migrated
                    assertEquals(2, data.budgets.size)
                    assertEquals(50000L, data.budgets["Groceries"])
                    assertEquals(30000L, data.budgets["Transport"])

                    // Verify custom categories exist
                    assertTrue("Hobbies" in data.categories)

                    // Verify hidden categories (Subscriptions should not appear in categories list)
                    assertFalse("Subscriptions" in data.categories)

                    // Verify category icons migrated
                    assertTrue(data.icons.containsKey("Groceries"))

                    // Verify built-in category IDs use b:<key> format
                    val sql = migrated.openHelper.readableDatabase
                    sql.query("SELECT id, builtin_key FROM categories WHERE ledger_id='local-personal' AND builtin_key IS NOT NULL LIMIT 1")
                        .use { cursor ->
                            assertTrue(cursor.moveToFirst())
                            val id = cursor.getString(0)
                            val key = cursor.getString(1)
                            assertEquals("b:$key", id)
                        }
                }
            } finally { migrated.close() }
        } finally { context.deleteDatabase(name) }
    }
}
