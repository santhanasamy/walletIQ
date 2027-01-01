package com.sparkwave.walletatease.trip

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sparkwave.walletatease.core.data.ActiveLedgerStore
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.data.database.LedgerStore
import com.sparkwave.walletatease.core.data.repository.RoomLedgerRepository
import com.sparkwave.walletatease.core.domain.repository.SaveResult
import com.sparkwave.walletatease.core.domain.repository.TripBalances
import com.sparkwave.walletatease.core.model.Entry
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.MemberRole
import com.sparkwave.walletatease.core.model.MemberStatus
import com.sparkwave.walletatease.core.model.trip.*
import com.sparkwave.walletatease.core.sync.SyncController
import io.mockk.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/**
 * Repository tests for trip features using Robolectric with in-memory Room database.
 * Tests save trip entry, settlements CRUD, member flows, and balance calculation flows.
 */
@RunWith(RobolectricTestRunner::class)
class TripRepositoryTest {

    private lateinit var database: ExpenseDatabase
    private lateinit var store: LedgerStore
    private lateinit var activeLedgerStore: ActiveLedgerStore
    private lateinit var syncController: SyncController
    private lateinit var repository: RoomLedgerRepository
    private val testDispatcher = UnconfinedTestDispatcher()
    private val tripLedgerId = "trip-1"

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        // Mock FirebaseCrashlytics to avoid initialization issues in tests
        mockkStatic(com.google.firebase.crashlytics.FirebaseCrashlytics::class)
        val mockCrashlytics = mockk<com.google.firebase.crashlytics.FirebaseCrashlytics>(relaxed = true)
        every { com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance() } returns mockCrashlytics

        // Create in-memory database
        database = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        // Setup active ledger store with trip ledger
        activeLedgerStore = ActiveLedgerStore(mockk(relaxed = true))
        activeLedgerStore.selectLedger(tripLedgerId)

        store = LedgerStore(database, activeLedgerStore, mockk(relaxed = true))

        // Mock sync controller
        syncController = mockk(relaxed = true)

        // Create trip ledger
        database.openHelper.writableDatabase.execSQL("""
            INSERT INTO ledgers (id, type, name, emoji, color, owner_uid, currency, archived,
                created_at, updated_at, updated_by, deleted, dirty, local_rev)
            VALUES ('$tripLedgerId', 'TRIP', 'Test Trip', '✈️', '', 'owner-uid', 'USD', 0,
                0, 0, '', 0, 1, 0)
        """)

        // Create test members
        database.openHelper.writableDatabase.apply {
            execSQL("""
                INSERT INTO ledger_members (ledger_id, id, uid, email_lower, display_name, role, status,
                    created_at, updated_at, updated_by, deleted, dirty, local_rev)
                VALUES ('$tripLedgerId', 'alice', 'uid-1', 'alice@test.com', 'Alice', 'OWNER', 'ACTIVE',
                    0, 0, '', 0, 1, 0)
            """)
            execSQL("""
                INSERT INTO ledger_members (ledger_id, id, uid, email_lower, display_name, role, status,
                    created_at, updated_at, updated_by, deleted, dirty, local_rev)
                VALUES ('$tripLedgerId', 'bob', 'uid-2', 'bob@test.com', 'Bob', 'EDITOR', 'ACTIVE',
                    0, 0, '', 0, 1, 0)
            """)
            execSQL("""
                INSERT INTO ledger_members (ledger_id, id, uid, email_lower, display_name, role, status,
                    created_at, updated_at, updated_by, deleted, dirty, local_rev)
                VALUES ('$tripLedgerId', 'charlie', 'uid-3', 'charlie@test.com', 'Charlie', 'EDITOR', 'ACTIVE',
                    0, 0, '', 0, 1, 0)
            """)
        }

        // Create test category
        database.openHelper.writableDatabase.execSQL("""
            INSERT INTO categories (ledger_id, id, name, icon, builtin_key, created_at, updated_at,
                updated_by, deleted, dirty, local_rev)
            VALUES ('$tripLedgerId', 'cat-food', 'Food', '🍔', 'food', 0, 0, '', 0, 1, 0)
        """)

        repository = RoomLedgerRepository(
            database = database,
            store = store,
            activeLedgerStore = activeLedgerStore,
            syncController = syncController,
            errorReporter = mockk(relaxed = true),
            io = testDispatcher
        )
    }

    @After
    fun tearDown() {
        database.close()
        unmockkStatic(com.google.firebase.crashlytics.FirebaseCrashlytics::class)
    }

    // ========== SAVE TRIP ENTRY ==========

    @Test
    fun `saveTripEntry - new entry with valid splits`() = runTest {
        val entry = Entry(
            id = "",
            cents = 300,
            category = "Food",
            note = "Dinner",
            date = "2026-01-01",
            income = false
        )

        val splits = listOf(
            Split("alice", 100),
            Split("bob", 100),
            Split("charlie", 100)
        )

        val result = repository.saveTripEntry(entry, "alice", splits)

        assertTrue(result.isSuccess)
        val saved = (result.getOrNull() as SaveResult.Saved)
        assertNotNull(saved.id)
        assertTrue(saved.id.isNotBlank())

        verify { syncController.scheduleExpeditedSync() }
    }

    @Test
    fun `saveTripEntry - update existing entry`() = runTest {
        // First create an entry
        val entry1 = Entry(
            id = "",
            cents = 300,
            category = "Food",
            note = "Original",
            date = "2026-01-02",
            income = false
        )

        val splits1 = listOf(
            Split("alice", 150),
            Split("bob", 150)
        )

        val result1 = repository.saveTripEntry(entry1, "alice", splits1)
        assertTrue(result1.isSuccess)
        val saved1 = (result1.getOrNull() as SaveResult.Saved)
        val entryId = saved1.id

        // Now update it
        val entry2 = Entry(
            id = entryId,
            cents = 500,
            category = "Food",
            note = "Updated",
            date = "2026-01-02",
            income = false
        )

        val splits2 = listOf(
            Split("alice", 200),
            Split("bob", 150),
            Split("charlie", 150)
        )

        val result2 = repository.saveTripEntry(entry2, "bob", splits2)

        assertTrue(result2.isSuccess)
        val saved2 = (result2.getOrNull() as SaveResult.Saved)
        assertEquals(entryId, saved2.id)

        verify(atLeast = 2) { syncController.scheduleExpeditedSync() }
    }

    @Test
    fun `saveTripEntry - splits must sum to entry amount`() = runTest {
        val entry = Entry(
            id = "",
            cents = 300,
            category = "Food",
            note = "",
            date = "2026-01-01",
            income = false
        )

        val invalidSplits = listOf(
            Split("alice", 150),
            Split("bob", 100)
            // Sum = 250, but entry is 300
        )

        val result = repository.saveTripEntry(entry, "alice", invalidSplits)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("sum to entry amount") == true)
    }

    @Test
    fun `saveTripEntry - duplicate check`() = runTest {
        val entry = Entry(
            id = "",
            cents = 100,
            category = "Food",
            note = "",
            date = "2026-01-01",
            income = false
        )

        val splits = listOf(Split("alice", 50), Split("bob", 50))

        // First save
        val result1 = repository.saveTripEntry(entry, "alice", splits, acceptDuplicate = false)
        assertTrue(result1.isSuccess)

        // Try to save duplicate
        val result2 = repository.saveTripEntry(entry, "alice", splits, acceptDuplicate = false)

        assertTrue(result2.isSuccess)
        assertEquals(SaveResult.PossibleDuplicate, result2.getOrNull())
    }

    @Test
    fun `saveTripEntry - validation failures`() = runTest {
        val validSplits = listOf(Split("alice", 100))

        // Zero amount
        var entry = Entry("", 0, "Food", "", "2026-01-01", false)
        var result = repository.saveTripEntry(entry, "alice", validSplits)
        assertTrue(result.isFailure)

        // Empty category
        entry = Entry("", 100, "", "", "2026-01-01", false)
        result = repository.saveTripEntry(entry, "alice", validSplits)
        assertTrue(result.isFailure)

        // Empty payer
        entry = Entry("", 100, "Food", "", "2026-01-01", false)
        result = repository.saveTripEntry(entry, "", validSplits)
        assertTrue(result.isFailure)

        // Empty splits
        entry = Entry("", 100, "Food", "", "2026-01-01", false)
        result = repository.saveTripEntry(entry, "alice", emptyList())
        assertTrue(result.isFailure)

        // Invalid date
        entry = Entry("", 100, "Food", "", "invalid-date", false)
        result = repository.saveTripEntry(entry, "alice", validSplits)
        assertTrue(result.isFailure)
    }

    // ========== SETTLEMENTS ==========

    @Test
    fun `saveSettlement - creates new settlement`() = runTest {
        val settlement = Settlement(
            id = "",
            fromMemberId = "bob",
            toMemberId = "alice",
            cents = 100,
            date = "2026-01-05",
            note = "Paid back"
        )

        val result = repository.saveSettlement(settlement)

        assertTrue(result.isSuccess)
        verify { syncController.scheduleExpeditedSync() }
    }

    @Test
    fun `saveSettlement - validation failures`() = runTest {
        // Zero amount
        var settlement = Settlement("", "bob", "alice", 0, "2026-01-05")
        var result = repository.saveSettlement(settlement)
        assertTrue(result.isFailure)

        // Empty from member
        settlement = Settlement("", "", "alice", 100, "2026-01-05")
        result = repository.saveSettlement(settlement)
        assertTrue(result.isFailure)

        // Empty to member
        settlement = Settlement("", "bob", "", 100, "2026-01-05")
        result = repository.saveSettlement(settlement)
        assertTrue(result.isFailure)

        // Same from and to member
        settlement = Settlement("", "alice", "alice", 100, "2026-01-05")
        result = repository.saveSettlement(settlement)
        assertTrue(result.isFailure)

        // Invalid date
        settlement = Settlement("", "bob", "alice", 100, "not-a-date")
        result = repository.saveSettlement(settlement)
        assertTrue(result.isFailure)
    }

    @Test
    fun `deleteSettlement - soft deletes settlement`() = runTest {
        // First create a settlement
        val settlement = Settlement("", "bob", "alice", 100, "2026-01-05")
        val saveResult = repository.saveSettlement(settlement)
        assertTrue(saveResult.isSuccess)

        // Get the settlement ID from the database
        val settlements = store.settlements()
        assertTrue(settlements.isNotEmpty())
        val settlementId = settlements.first().id

        // Delete it
        val result = repository.deleteSettlement(settlementId)

        assertTrue(result.isSuccess)
        verify(atLeast = 2) { syncController.scheduleExpeditedSync() }
    }

    // ========== SPLIT MODE DETECTION ==========

    @Test
    fun `saveTripEntry - detects EQUAL split mode`() = runTest {
        val entry = Entry("", 300, "Food", "", "2026-01-01", false)
        val splits = listOf(
            Split("alice", 100, 0),
            Split("bob", 100, 0),
            Split("charlie", 100, 0)
        )

        val result = repository.saveTripEntry(entry, "alice", splits)

        assertTrue(result.isSuccess)
        val saved = (result.getOrNull() as SaveResult.Saved)

        // Verify split mode was detected correctly by checking stored entry
        val entryData = repository.getEntrySplits(saved.id).getOrNull()
        assertNotNull(entryData)
        assertEquals(SplitMode.EQUAL, entryData!!.splitMode)
    }

    @Test
    fun `saveTripEntry - detects PERCENT split mode`() = runTest {
        val entry = Entry("", 1000, "Food", "", "2026-01-01", false)
        val splits = listOf(
            Split("alice", 500, 50),
            Split("bob", 300, 30),
            Split("charlie", 200, 20)
        )

        val result = repository.saveTripEntry(entry, "alice", splits)

        assertTrue(result.isSuccess)
        val saved = (result.getOrNull() as SaveResult.Saved)

        val entryData = repository.getEntrySplits(saved.id).getOrNull()
        assertNotNull(entryData)
        assertEquals(SplitMode.PERCENT, entryData!!.splitMode)
    }

    @Test
    fun `saveTripEntry - detects SHARES split mode`() = runTest {
        val entry = Entry("", 400, "Food", "", "2026-01-01", false)
        val splits = listOf(
            Split("alice", 200, 2),
            Split("bob", 100, 1),
            Split("charlie", 100, 1)
        )

        val result = repository.saveTripEntry(entry, "alice", splits)

        assertTrue(result.isSuccess)
        val saved = (result.getOrNull() as SaveResult.Saved)

        val entryData = repository.getEntrySplits(saved.id).getOrNull()
        assertNotNull(entryData)
        assertEquals(SplitMode.SHARES, entryData!!.splitMode)
    }

    @Test
    fun `saveTripEntry - detects EXACT split mode`() = runTest {
        val entry = Entry("", 300, "Food", "", "2026-01-01", false)
        val splits = listOf(
            Split("alice", 150, 0),
            Split("bob", 100, 0),
            Split("charlie", 50, 0)
        )

        val result = repository.saveTripEntry(entry, "alice", splits)

        assertTrue(result.isSuccess)
        val saved = (result.getOrNull() as SaveResult.Saved)

        val entryData = repository.getEntrySplits(saved.id).getOrNull()
        assertNotNull(entryData)
        assertEquals(SplitMode.EXACT, entryData!!.splitMode)
    }

    // ========== INTEGRATION NOTES ==========

    /*
     * Note: tripMembers, tripBalances, and tripSettlements are Flows that combine
     * database invalidation tracking with the active ledger id.
     *
     * These flows are tested indirectly through:
     * 1. The store methods they call (tripMembers(), entriesWithSplits(), settlements())
     * 2. The balance calculation logic (tested in BalancesTest.kt)
     * 3. Integration tests that verify Flow emissions on data changes
     *
     * Full Flow testing requires instrumented tests with a real Room database,
     * which are covered in the instrumented test suite.
     */

    @Test
    fun tripBudgetSavesForBuiltInCategory() = runTest(testDispatcher) {
        store.ensureLedgerSeeded(tripLedgerId, "TRIP", "Test Trip", "owner-uid")
        val result = repository.budget("Groceries", 50_000)
        assertTrue("trip budget failed: ${result.exceptionOrNull()}", result.isSuccess)
        assertEquals(50_000L, store.budgets()["Groceries"])
    }

    @Test
    fun tripTotalBudgetSavesEditsAndRemoves() = runTest(testDispatcher) {
        store.ensureLedgerSeeded(tripLedgerId, "TRIP", "Test Trip", "owner-uid")
        val total = com.sparkwave.walletatease.core.model.TRIP_TOTAL_BUDGET

        val saved = repository.budget(total, 200_000)
        assertTrue("trip total failed: ${saved.exceptionOrNull()}", saved.isSuccess)
        assertEquals(200_000L, store.tripBudget())
        // The overall limit is not a category budget.
        assertTrue(store.budgets().isEmpty())
        assertEquals(200_000L, repository.ledger.first().getOrThrow().tripBudget)

        assertTrue(repository.budget(total, 150_000).isSuccess)
        assertEquals(150_000L, store.tripBudget())

        assertTrue(repository.removeBudget(total).isSuccess)
        assertEquals(null, store.tripBudget())
    }

    // ========== TRIP SUMMARY ==========

    @Test
    fun `tripSummary - computes total and per-member amounts`() = runTest {
        // Add two expense entries: alice pays 500, bob pays 300
        // Split 1: alice 300, bob 150, charlie 50
        // Split 2: alice 100, bob 100, charlie 100
        val entry1 = Entry("", 500, "Food", "Lunch", "2026-01-01", false)
        val splits1 = listOf(Split("alice", 300), Split("bob", 150), Split("charlie", 50))
        val result1 = repository.saveTripEntry(entry1, "alice", splits1)
        assertTrue(result1.isSuccess)

        val entry2 = Entry("", 300, "Food", "Dinner", "2026-01-02", false)
        val splits2 = listOf(Split("alice", 100), Split("bob", 100), Split("charlie", 100))
        val result2 = repository.saveTripEntry(entry2, "bob", splits2)
        assertTrue(result2.isSuccess)

        // Collect tripSummary
        val summary = repository.tripSummary.first().getOrThrow()

        // Total spent = 500 + 300 = 800
        assertEquals(800L, summary.totalSpent)

        // Paid by member: alice 500, bob 300
        assertEquals(500L, summary.paidByMember["alice"])
        assertEquals(300L, summary.paidByMember["bob"])
        assertNull(summary.paidByMember["charlie"])

        // Share by member: alice 400, bob 250, charlie 150
        assertEquals(400L, summary.shareByMember["alice"])
        assertEquals(250L, summary.shareByMember["bob"])
        assertEquals(150L, summary.shareByMember["charlie"])
    }

    @Test
    fun `tripSummary - excludes deleted entries`() = runTest {
        // Add an entry and then delete it
        val entry = Entry("", 300, "Food", "Lunch", "2026-01-01", false)
        val splits = listOf(Split("alice", 300))
        val result = repository.saveTripEntry(entry, "alice", splits)
        assertTrue(result.isSuccess)
        val entryId = (result.getOrNull() as SaveResult.Saved).id

        // Delete the entry
        repository.delete(entryId)

        // Collect tripSummary - should be empty
        val summary = repository.tripSummary.first().getOrThrow()
        assertEquals(0L, summary.totalSpent)
        assertTrue(summary.paidByMember.isEmpty())
        assertTrue(summary.shareByMember.isEmpty())
    }

    @Test
    fun `tripSummary - excludes income entries`() = runTest {
        // Add an expense entry
        val expense = Entry("", 300, "Food", "Lunch", "2026-01-01", false)
        val splits = listOf(Split("alice", 300))
        val result1 = repository.saveTripEntry(expense, "alice", splits)
        assertTrue(result1.isSuccess)

        // Add an income trip entry with splits (should be excluded from tripSummary)
        val income = Entry("", 500, "Food", "Refund", "2026-01-02", true)
        val incomeSplits = listOf(Split("bob", 500))
        val result2 = repository.saveTripEntry(income, "bob", incomeSplits)
        assertTrue(result2.isSuccess)

        // Collect tripSummary - should only count the expense (300), not the income (500)
        val summary = repository.tripSummary.first().getOrThrow()
        assertEquals(300L, summary.totalSpent)
        assertEquals(300L, summary.paidByMember["alice"])
        assertNull(summary.paidByMember["bob"]) // Bob's income payment should not appear
        assertEquals(300L, summary.shareByMember["alice"])
        assertNull(summary.shareByMember["bob"]) // Bob's income split should not appear
    }

    // ========== ALL LEDGERS WITH TRIP FIELDS ==========

    @Test
    fun `allLedgers - returns startDate, endDate, and currency for trip ledgers`() = runTest {
        // Update the trip ledger to have start/end dates and currency
        database.openHelper.writableDatabase.execSQL("""
            UPDATE ledgers
            SET start_date = '2026-06-01', end_date = '2026-06-10', currency = 'EUR'
            WHERE id = '$tripLedgerId'
        """)

        val ledgers = store.allLedgers()
        val tripLedger = ledgers.find { it.id == tripLedgerId }

        assertNotNull(tripLedger)
        assertEquals("2026-06-01", tripLedger!!.startDate)
        assertEquals("2026-06-10", tripLedger.endDate)
        assertEquals("EUR", tripLedger.currency)
    }

    @Test
    fun `allLedgers - handles null dates and empty currency`() = runTest {
        // Create a ledger without trip fields
        database.openHelper.writableDatabase.execSQL("""
            INSERT INTO ledgers (id, type, name, emoji, color, owner_uid, currency, archived,
                created_at, updated_at, updated_by, deleted, dirty, local_rev, start_date, end_date)
            VALUES ('personal-1', 'PERSONAL', 'My Wallet', '💰', '', 'owner-uid', 'USD', 0,
                0, 0, '', 0, 1, 0, NULL, NULL)
        """)

        val ledgers = store.allLedgers()
        val personalLedger = ledgers.find { it.id == "personal-1" }

        assertNotNull(personalLedger)
        assertNull(personalLedger!!.startDate)
        assertNull(personalLedger.endDate)
        assertEquals("USD", personalLedger.currency)
    }
}
