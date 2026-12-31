package com.sparkwave.walletatease

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sparkwave.walletatease.core.data.ActiveLedgerStore
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.data.database.LedgerStore
import com.sparkwave.walletatease.core.data.repository.RoomLedgerRepository
import com.sparkwave.walletatease.core.model.trip.Split
import com.sparkwave.walletatease.core.sync.SyncController
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Unit tests for trip spending and payment aggregation methods.
 * Tests tripSpentByPerson() and tripPaidByPerson() with various scenarios.
 */
@RunWith(RobolectricTestRunner::class)
class TripAggregationTest {

    private lateinit var database: ExpenseDatabase
    private lateinit var store: LedgerStore
    private lateinit var repository: RoomLedgerRepository
    private lateinit var activeLedgerStore: ActiveLedgerStore
    private val testDispatcher = UnconfinedTestDispatcher()
    private val tripLedgerId = "trip-ledger-1"

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        // Create in-memory database
        database = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        // Setup active ledger store with trip ledger
        activeLedgerStore = ActiveLedgerStore(mockk(relaxed = true))
        activeLedgerStore.selectLedger(tripLedgerId)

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
                VALUES ('$tripLedgerId', 'member-1', 'uid-1', 'alice@test.com', 'Alice', 'OWNER', 'ACTIVE',
                    0, 0, '', 0, 1, 0)
            """)
            execSQL("""
                INSERT INTO ledger_members (ledger_id, id, uid, email_lower, display_name, role, status,
                    created_at, updated_at, updated_by, deleted, dirty, local_rev)
                VALUES ('$tripLedgerId', 'member-2', 'uid-2', 'bob@test.com', 'Bob', 'EDITOR', 'ACTIVE',
                    0, 0, '', 0, 1, 0)
            """)
            execSQL("""
                INSERT INTO ledger_members (ledger_id, id, uid, email_lower, display_name, role, status,
                    created_at, updated_at, updated_by, deleted, dirty, local_rev)
                VALUES ('$tripLedgerId', 'member-3', 'uid-3', 'carol@test.com', 'Carol', 'EDITOR', 'ACTIVE',
                    0, 0, '', 0, 1, 0)
            """)
        }

        // Create a test category
        database.openHelper.writableDatabase.execSQL("""
            INSERT INTO categories (ledger_id, id, name, icon, builtin_key, created_at, updated_at,
                updated_by, deleted, dirty, local_rev)
            VALUES ('$tripLedgerId', 'cat-food', 'Food', '🍔', 'food', 0, 0, '', 0, 1, 0)
        """)

        store = LedgerStore(database, activeLedgerStore, mockk(relaxed = true))
        repository = RoomLedgerRepository(
            database,
            store,
            activeLedgerStore,
            mockk<SyncController>(relaxed = true),
            mockk(relaxed = true),
            testDispatcher
        )
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun tripSpentByPerson_emptyTrip_returnsEmptyMap() = runTest {
        val result = repository.tripSpentByPerson().getOrThrow()

        assertEquals(emptyMap<String, Long>(), result)
    }

    @Test
    fun tripSpentByPerson_singleEntry_equalSplit_returnsCorrectShares() = runTest {
        // Create entry: $60 split equally among 3 members
        val entry = Entry("", 6000, "Food", "Dinner", "2026-12-25", false)
        val splits = listOf(
            Split("member-1", 2000, 0),
            Split("member-2", 2000, 0),
            Split("member-3", 2000, 0)
        )

        repository.saveTripEntry(entry, "member-1", splits).getOrThrow()

        val result = repository.tripSpentByPerson().getOrThrow()

        assertEquals(3, result.size)
        assertEquals(2000L, result["member-1"])
        assertEquals(2000L, result["member-2"])
        assertEquals(2000L, result["member-3"])
    }

    @Test
    fun tripSpentByPerson_multipleEntries_aggregatesCorrectly() = runTest {
        // Entry 1: $30 split equally between Alice and Bob
        val entry1 = Entry("", 3000, "Food", "Lunch", "2026-12-25", false)
        repository.saveTripEntry(
            entry1,
            "member-1",
            listOf(Split("member-1", 1500, 0), Split("member-2", 1500, 0))
        ).getOrThrow()

        // Entry 2: $60 split equally among all three
        val entry2 = Entry("", 6000, "Food", "Dinner", "2026-12-25", false)
        repository.saveTripEntry(
            entry2,
            "member-2",
            listOf(
                Split("member-1", 2000, 0),
                Split("member-2", 2000, 0),
                Split("member-3", 2000, 0)
            )
        ).getOrThrow()

        val result = repository.tripSpentByPerson().getOrThrow()

        assertEquals(3, result.size)
        assertEquals(3500L, result["member-1"]) // 1500 + 2000
        assertEquals(3500L, result["member-2"]) // 1500 + 2000
        assertEquals(2000L, result["member-3"]) // 0 + 2000
    }

    @Test
    fun tripSpentByPerson_unequalSplit_returnsCorrectShares() = runTest {
        // Entry: $100 with custom split (Alice 50%, Bob 30%, Carol 20%)
        val entry = Entry("", 10000, "Food", "Fancy dinner", "2026-12-25", false)
        val splits = listOf(
            Split("member-1", 5000, 50),
            Split("member-2", 3000, 30),
            Split("member-3", 2000, 20)
        )

        repository.saveTripEntry(entry, "member-1", splits).getOrThrow()

        val result = repository.tripSpentByPerson().getOrThrow()

        assertEquals(3, result.size)
        assertEquals(5000L, result["member-1"])
        assertEquals(3000L, result["member-2"])
        assertEquals(2000L, result["member-3"])
    }

    @Test
    fun tripSpentByPerson_deletedEntry_excludedFromAggregation() = runTest {
        // Create and then delete an entry
        val entry = Entry("", 6000, "Food", "Dinner", "2026-12-25", false)
        val splits = listOf(Split("member-1", 3000, 0), Split("member-2", 3000, 0))

        val saved = repository.saveTripEntry(entry, "member-1", splits).getOrThrow() as com.sparkwave.walletatease.core.domain.repository.SaveResult.Saved
        repository.delete(saved.id).getOrThrow()

        val result = repository.tripSpentByPerson().getOrThrow()

        assertEquals(emptyMap<String, Long>(), result)
    }

    @Test
    fun tripPaidByPerson_emptyTrip_returnsEmptyMap() = runTest {
        val result = repository.tripPaidByPerson().getOrThrow()

        assertEquals(emptyMap<String, Long>(), result)
    }

    @Test
    fun tripPaidByPerson_singleEntry_returnsCorrectPayment() = runTest {
        // Alice pays $60
        val entry = Entry("", 6000, "Food", "Dinner", "2026-12-25", false)
        val splits = listOf(
            Split("member-1", 2000, 0),
            Split("member-2", 2000, 0),
            Split("member-3", 2000, 0)
        )

        repository.saveTripEntry(entry, "member-1", splits).getOrThrow()

        val result = repository.tripPaidByPerson().getOrThrow()

        assertEquals(1, result.size)
        assertEquals(6000L, result["member-1"])
    }

    @Test
    fun tripPaidByPerson_multipleEntries_aggregatesCorrectly() = runTest {
        // Entry 1: Alice pays $30
        val entry1 = Entry("", 3000, "Food", "Lunch", "2026-12-25", false)
        repository.saveTripEntry(
            entry1,
            "member-1",
            listOf(Split("member-1", 1500, 0), Split("member-2", 1500, 0))
        ).getOrThrow()

        // Entry 2: Bob pays $60
        val entry2 = Entry("", 6000, "Food", "Dinner", "2026-12-25", false)
        repository.saveTripEntry(
            entry2,
            "member-2",
            listOf(
                Split("member-1", 2000, 0),
                Split("member-2", 2000, 0),
                Split("member-3", 2000, 0)
            )
        ).getOrThrow()

        // Entry 3: Alice pays another $20
        val entry3 = Entry("", 2000, "Food", "Snack", "2026-12-26", false)
        repository.saveTripEntry(
            entry3,
            "member-1",
            listOf(Split("member-1", 1000, 0), Split("member-2", 1000, 0))
        ).getOrThrow()

        val result = repository.tripPaidByPerson().getOrThrow()

        assertEquals(2, result.size)
        assertEquals(5000L, result["member-1"]) // 3000 + 2000
        assertEquals(6000L, result["member-2"]) // 6000
    }

    @Test
    fun tripPaidByPerson_deletedEntry_excludedFromAggregation() = runTest {
        // Create entry where Alice pays
        val entry = Entry("", 6000, "Food", "Dinner", "2026-12-25", false)
        val splits = listOf(Split("member-1", 3000, 0), Split("member-2", 3000, 0))

        val saved = repository.saveTripEntry(entry, "member-1", splits).getOrThrow() as com.sparkwave.walletatease.core.domain.repository.SaveResult.Saved
        repository.delete(saved.id).getOrThrow()

        val result = repository.tripPaidByPerson().getOrThrow()

        assertEquals(emptyMap<String, Long>(), result)
    }

    @Test
    fun tripSpentAndPaid_combinedScenario_correctBalances() = runTest {
        // Scenario:
        // - Alice pays $60, split equally among all (each owes $20)
        // - Bob pays $30, split with Carol only (each owes $15)
        // Expected spent: Alice $20, Bob $20+$15=$35, Carol $20+$15=$35
        // Expected paid: Alice $60, Bob $30

        val entry1 = Entry("", 6000, "Food", "Dinner", "2026-12-25", false)
        repository.saveTripEntry(
            entry1,
            "member-1",
            listOf(
                Split("member-1", 2000, 0),
                Split("member-2", 2000, 0),
                Split("member-3", 2000, 0)
            )
        ).getOrThrow()

        val entry2 = Entry("", 3000, "Food", "Dessert", "2026-12-25", false)
        repository.saveTripEntry(
            entry2,
            "member-2",
            listOf(
                Split("member-2", 1500, 0),
                Split("member-3", 1500, 0)
            )
        ).getOrThrow()

        val spent = repository.tripSpentByPerson().getOrThrow()
        val paid = repository.tripPaidByPerson().getOrThrow()

        // Verify spent
        assertEquals(3, spent.size)
        assertEquals(2000L, spent["member-1"])
        assertEquals(3500L, spent["member-2"])
        assertEquals(3500L, spent["member-3"])

        // Verify paid
        assertEquals(2, paid.size)
        assertEquals(6000L, paid["member-1"])
        assertEquals(3000L, paid["member-2"])
    }
}
