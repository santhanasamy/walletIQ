package com.sparkwave.walletatease.settings

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.sync.SyncController
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineEntry
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineReason
import com.sparkwave.walletatease.core.sync.quarantine.SyncQuarantineStore
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.core.ui.expenseMoney
import com.sparkwave.walletatease.feature.settings.syncissues.SyncIssuesViewModel
import com.sparkwave.walletatease.feature.settings.syncissues.issueLine
import com.sparkwave.walletatease.feature.settings.syncissues.issueTypeRes
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Couldn't sync page: grouping, Retry / Discard wiring and the row descriptions.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SyncIssuesViewModelTest {
    private lateinit var db: ExpenseDatabase
    private lateinit var sql: SupportSQLiteDatabase
    private lateinit var store: SyncQuarantineStore
    private lateinit var controller: SyncController

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java).allowMainThreadQueries().build()
        sql = db.openHelper.writableDatabase
        store = SyncQuarantineStore(db)
        controller = mockk(relaxed = true)
        coEvery { controller.retryQuarantined(any(), any(), any()) } returns Result.success(Unit)
        coEvery { controller.discardQuarantined(any(), any(), any()) } returns Result.success(Unit)
    }

    @After
    fun teardown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun ledger(id: String, name: String) = sql.execSQL(
        "INSERT INTO ledgers (id, type, name, owner_uid, currency, created_at, updated_at, updated_by, dirty, local_rev) " +
            "VALUES (?, 'SHARED', ?, 'me', 'USD', 1000, 1000, 'me', 0, 1)",
        arrayOf<Any>(id, name)
    )

    private fun category(ledgerId: String, id: String, name: String) = sql.execSQL(
        "INSERT INTO categories (ledger_id, id, name, created_at, updated_at, updated_by, dirty, local_rev) " +
            "VALUES (?, ?, ?, 1000, 1000, 'me', 0, 1)",
        arrayOf<Any>(ledgerId, id, name)
    )

    private fun entry(ledgerId: String, id: String, cents: Long, categoryId: String) = sql.execSQL(
        "INSERT INTO entries (id, ledger_id, cents, category_id, note, description, date, income, " +
            "created_at, updated_at, updated_by, dirty, local_rev) " +
            "VALUES (?, ?, ?, ?, 'Lunch', '', '2026-12-01', 0, 1000, 1000, 'me', 1, 1)",
        arrayOf<Any>(id, ledgerId, cents, categoryId)
    )

    private fun quarantine(ledgerId: String, collection: String, rowId: String, at: Long) = store.put(
        QuarantineEntry(ledgerId, collection, rowId, 1, QuarantineReason.PERMISSION_DENIED, "denied", at)
    )

    private fun viewModel() = SyncIssuesViewModel(store, controller, Dispatchers.IO)

    private fun awaitGroups(vm: SyncIssuesViewModel, size: Int) = runBlocking {
        withTimeout(5_000) { vm.state.first { it.size == size } }
    }

    @Test
    fun `groups items by ledger`() {
        ledger("L1", "Home")
        ledger("L2", "Paris trip")
        category("L1", "c_food", "Food")
        entry("L1", "e1", 1250, "c_food")
        entry("L1", "e2", 300, "c_food")
        entry("L2", "e3", 999, "c_food")
        quarantine("L1", "entries", "e1", 1)
        quarantine("L2", "entries", "e3", 2)
        quarantine("L1", "entries", "e2", 3)

        val groups = awaitGroups(viewModel(), 2)

        assertEquals(listOf("Home", "Paris trip"), groups.map { it.first })
        assertEquals(listOf("e1", "e2"), groups[0].second.map { it.entry.rowId })
        assertEquals(listOf("e3"), groups[1].second.map { it.entry.rowId })
        assertEquals("Food · ${expenseMoney(BigDecimal(1250))}", groups[0].second[0].title)
    }

    @Test
    fun `retry calls retryQuarantined for that row`() {
        ledger("L1", "Home")
        entry("L1", "e1", 1250, "c_food")
        quarantine("L1", "entries", "e1", 1)
        val vm = viewModel()
        val item = awaitGroups(vm, 1)[0].second[0]

        vm.retry(item)

        coVerify(timeout = 5_000) { controller.retryQuarantined("L1", "entries", "e1") }
    }

    @Test
    fun `retry all retries everything`() {
        val vm = viewModel()

        vm.retryAll()

        coVerify(timeout = 5_000) { controller.retryQuarantined(null, null, null) }
    }

    @Test
    fun `discard calls discardQuarantined for that row`() {
        ledger("L1", "Home")
        entry("L1", "e1", 1250, "c_food")
        quarantine("L1", "entries", "e1", 1)
        val vm = viewModel()
        val item = awaitGroups(vm, 1)[0].second[0]

        vm.discard(item)

        coVerify(timeout = 5_000) { controller.discardQuarantined("L1", "entries", "e1") }
    }

    @Test
    fun `discard all calls discardQuarantined for the ledger`() {
        val vm = viewModel()

        vm.discardAll("L1")

        coVerify(timeout = 5_000) { controller.discardQuarantined("L1", null, null) }
    }

    @Test
    fun `list refreshes after an action`() {
        ledger("L1", "Home")
        entry("L1", "e1", 1250, "c_food")
        quarantine("L1", "entries", "e1", 1)
        coEvery { controller.retryQuarantined(any(), any(), any()) } answers {
            store.release()
            Result.success(Unit)
        }
        val vm = viewModel()
        val item = awaitGroups(vm, 1)[0].second[0]

        vm.retry(item)

        assertTrue(awaitGroups(vm, 0).isEmpty())
    }

    @Test
    fun `failed local discard step emits a message and reloads the list`() {
        ledger("L1", "Home")
        entry("L1", "e1", 1250, "c_food")
        quarantine("L1", "entries", "e1", 1)
        // The controller answers failure only when its local quarantine step failed.
        coEvery { controller.discardQuarantined(any(), any(), any()) } answers {
            store.release()
            Result.failure(IllegalStateException("disk I/O error"))
        }
        val vm = viewModel()
        val item = awaitGroups(vm, 1)[0].second[0]

        vm.discard(item)

        assertEquals(UiText.Res(R.string.sync_issues_action_failed), awaitMessage(vm))
        assertTrue(awaitGroups(vm, 0).isEmpty())
        vm.messageShown()
        assertNull(vm.message.value)
    }

    @Test
    fun `throwing discard emits a message and does not crash`() {
        coEvery { controller.discardQuarantined(any(), any(), any()) } throws IllegalStateException("disk I/O error")
        val vm = viewModel()

        vm.discardAll("L1")

        assertEquals(UiText.Res(R.string.sync_issues_action_failed), awaitMessage(vm))
    }

    @Test
    fun `successful retry emits no message`() {
        val vm = viewModel()

        vm.retryAll()

        coVerify(timeout = 5_000) { controller.retryQuarantined(null, null, null) }
        assertNull(vm.message.value)
    }

    @Test
    fun `successful discard all emits no message`() {
        ledger("L1", "Home")
        entry("L1", "e1", 1250, "c_food")
        quarantine("L1", "entries", "e1", 1)
        coEvery { controller.discardQuarantined(any(), any(), any()) } answers {
            store.release()
            Result.success(Unit)
        }
        val vm = viewModel()
        awaitGroups(vm, 1)

        vm.discardAll("L1")

        assertTrue(awaitGroups(vm, 0).isEmpty())
        assertNull(vm.message.value)
    }

    @Test
    fun `each item type has its own label`() {
        assertEquals(R.string.sync_issues_type_entry, issueTypeRes("entries"))
        assertEquals(R.string.sync_issues_type_budget, issueTypeRes("budgets"))
        assertEquals(R.string.sync_issues_type_recurring, issueTypeRes("recurring"))
        assertEquals(R.string.sync_issues_type_category, issueTypeRes("categories"))
        assertEquals(R.string.sync_issues_type_member, issueTypeRes("members"))
        assertEquals(R.string.sync_issues_type_settlement, issueTypeRes("settlements"))
        assertEquals(R.string.sync_issues_type_ledger, issueTypeRes("ledgers"))
        // Unit tests have no Android resources: read the English labels from strings.xml.
        val strings = java.io.File("src/main/res/values/strings.xml").readText()
        listOf("entry" to "Entry", "budget" to "Budget", "recurring" to "Recurring", "category" to "Category",
            "member" to "Member", "settlement" to "Settlement", "ledger" to "Ledger").forEach { (kind, label) ->
            assertTrue(kind, "<string name=\"sync_issues_type_$kind\">$label</string>" in strings)
        }
        assertEquals("Entry · Food · \$ 12.00", issueLine("Entry", "Food · \$ 12.00", "Removed item"))
        assertEquals("Entry · Removed item", issueLine("Entry", "", "Removed item"))
    }

    private fun awaitMessage(vm: SyncIssuesViewModel) = runBlocking {
        withTimeout(5_000) { vm.message.first { it != null } }
    }

    @Test
    fun `describe falls back when row is missing`() {
        val item = store.describe(
            QuarantineEntry("gone", "entries", "missing", 1, QuarantineReason.INVALID, null, 1)
        )

        assertEquals("", item.title)
        assertEquals("", item.ledgerName)
        assertEquals("missing", item.entry.rowId)
    }

    @Test
    fun `describe names each collection`() {
        ledger("L1", "Home")
        category("L1", "c_food", "Food")
        sql.execSQL(
            "INSERT INTO ledger_members (ledger_id, id, uid, email_lower, display_name) VALUES ('L1', 'm1', 'u1', 'a@b.c', 'Asha')"
        )
        sql.execSQL("INSERT INTO budgets (ledger_id, category_id, cents) VALUES ('L1', 'c_food', 5000)")
        sql.execSQL(
            "INSERT INTO recurring (id, ledger_id, cents, category_id, note, start_date, frequency, active, income) " +
                "VALUES ('r1', 'L1', 700, 'c_food', '', '2026-12-01', 'Weekly', 1, 0)"
        )
        sql.execSQL(
            "INSERT INTO settlements (id, ledger_id, from_member_id, to_member_id, cents, date) " +
                "VALUES ('s1', 'L1', 'm1', 'm2', 2500, '2026-12-01')"
        )
        fun title(collection: String, rowId: String) = store.describe(
            QuarantineEntry("L1", collection, rowId, 1, QuarantineReason.PERMISSION_DENIED, null, 1)
        ).title

        assertEquals("Asha", title("members", "m1"))
        assertEquals("Food", title("categories", "c_food"))
        assertEquals("Food", title("budgets", "c_food"))
        assertEquals("Food", title("recurring", "r1"))
        assertEquals(expenseMoney(BigDecimal(2500)), title("settlements", "s1"))
        assertEquals("Home", title("ledgers", "L1"))
        assertEquals("Home", store.describe(
            QuarantineEntry("L1", "ledgers", "L1", 1, QuarantineReason.VIEWER, null, 1)
        ).ledgerName)
    }
}
