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
        repo.saveCategory(null, "Coffee", "Food").getOrThrow()
        val id = (repo.save(sample.copy(category = "Coffee")).getOrThrow() as SaveResult.Saved).id
        repo.budget("Coffee", 200).getOrThrow()
        repo.budget("Groceries", 300).getOrThrow()
        assertTrue(repo.deleteCategory("Coffee", null).isFailure)
        repo.deleteCategory("Coffee", "Groceries").getOrThrow()
        val ledger = withTimeout(10000) { repo.ledger.first().getOrThrow() }
        assertEquals(sample.copy(id = id), ledger.entries.single())
        assertEquals(500L, ledger.budgets["Groceries"])
        assertFalse("Coffee" in ledger.categories)
    }

    @Test fun budgetOnParentWithChildrenFails() = runBlocking {
        assertTrue(repo.budget("Utilities", 100).isFailure)
        assertTrue(repo.budget("Utilities › Gas", 100).isSuccess)
    }

    @Test fun firstChildCreatesOtherAndMovesBudget() = runBlocking {
        repo.saveCategory(null, "Pets", "Pets").getOrThrow()
        repo.budget("Pets", 5000).getOrThrow()
        repo.saveCategory(null, "Pets › Food", "Food").getOrThrow()
        val ledger = withTimeout(10000) { repo.ledger.first().getOrThrow() }
        assertTrue("Pets › Other" in ledger.categories)
        assertEquals(5000L, ledger.budgets["Pets › Other"])
        assertFalse("Pets" in ledger.budgets)
    }

    @Test fun secondChildDoesNotTouchOther() = runBlocking {
        repo.saveCategory(null, "Pets", "Pets").getOrThrow()
        repo.budget("Pets", 5000).getOrThrow()
        repo.saveCategory(null, "Pets › Food", "Food").getOrThrow()
        repo.budget("Pets › Other", 7000).getOrThrow()
        repo.saveCategory(null, "Pets › Toys", "Gifts").getOrThrow()
        val ledger = withTimeout(10000) { repo.ledger.first().getOrThrow() }
        assertEquals(7000L, ledger.budgets["Pets › Other"])
        assertEquals(1, ledger.categories.count { it == "Pets › Other" })
    }

    @Test fun firstChildNamedOtherCreatesOnlyOne() = runBlocking {
        repo.saveCategory(null, "Kids", "Education").getOrThrow()
        repo.budget("Kids", 5000).getOrThrow()
        repo.saveCategory(null, "Kids › Other", "🏷️").getOrThrow()
        val ledger = withTimeout(10000) { repo.ledger.first().getOrThrow() }
        assertEquals(1, ledger.categories.count { it == "Kids › Other" })
        assertEquals(5000L, ledger.budgets["Kids › Other"])
        assertFalse("Kids" in ledger.budgets)
    }

    @Test fun renameIntoParentWithNoChildrenCreatesOther() = runBlocking {
        repo.saveCategory(null, "Gifts", "Gifts").getOrThrow()
        repo.saveCategory(null, "Cards", "Subscriptions").getOrThrow()
        repo.saveCategory("Cards", "Gifts › Cards", "Subscriptions").getOrThrow()
        val ledger = withTimeout(10000) { repo.ledger.first().getOrThrow() }
        assertTrue("Gifts › Other" in ledger.categories)
    }

    @Test fun removeBudgetDeletesRow() = runBlocking {
        repo.budget("Groceries", 100).getOrThrow()
        repo.removeBudget("Groceries").getOrThrow()
        val ledger = withTimeout(10000) { repo.ledger.first().getOrThrow() }
        assertFalse("Groceries" in ledger.budgets)
    }

    @Test fun deleteCategoryWithParentReplacementFails() = runBlocking {
        repo.saveCategory(null, "Pets", "Healthcare").getOrThrow()
        repo.saveCategory(null, "Pets › Food", "Food").getOrThrow()
        repo.saveCategory(null, "Toys", "Entertainment").getOrThrow()
        val result = repo.deleteCategory("Toys", "Pets")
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
                old.execSQL("INSERT INTO custom_categories VALUES('coffee','Coffee','Food')")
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
                assertEquals("Coffee", dao.categories().single().name)
                assertEquals("Other", dao.hidden().single())
                assertEquals("shopping", dao.deleted().single())
                migrated.openHelper.readableDatabase.query("SELECT seq FROM sqlite_sequence ORDER BY name").use {
                    assertEquals(2, it.count)
                    while (it.moveToNext()) assertEquals(99L, it.getLong(0))
                }
            } finally { migrated.close() }
        } finally { context.deleteDatabase(name) }
    }
}
