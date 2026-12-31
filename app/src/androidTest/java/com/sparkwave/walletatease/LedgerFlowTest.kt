package com.sparkwave.walletatease

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.data.database.LedgerStore
import com.sparkwave.walletatease.core.data.repository.RoomLedgerRepository
import com.sparkwave.walletatease.core.model.LedgerData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class LedgerFlowTest {
    private lateinit var db: ExpenseDatabase
    private lateinit var repo: RoomLedgerRepository
    private val sample = Entry("", 105, "Groceries", "memo", "2026-12-01", false, "Milk")

    @Before fun open() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.databaseBuilder(context, ExpenseDatabase::class.java, "flow-test.db")
            .addMigrations(*ExpenseDatabase.migrations(context))
            .build().also { context.deleteDatabase("flow-test.db") }
        val activeLedgerStore = mockk<com.sparkwave.walletatease.core.data.ActiveLedgerStore>(relaxed = true) {
            io.mockk.every { activeLedgerId } returns kotlinx.coroutines.flow.MutableStateFlow("local-personal")
        }
        val authenticator = mockk<com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator>(relaxed = true)
        val syncController = mockk<com.sparkwave.walletatease.core.sync.SyncController>(relaxed = true)
        val errorReporter = mockk<com.sparkwave.walletatease.core.domain.account.ErrorReporter>(relaxed = true)
        val store = LedgerStore(db, activeLedgerStore, authenticator)
        repo = RoomLedgerRepository(db, store, activeLedgerStore, syncController, errorReporter, Dispatchers.IO)
    }

    @After fun close() { db.close(); InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase("flow-test.db") }

    @Test fun savedEntryReachesObservers() = runBlocking {
        val seen = mutableListOf<LedgerData>()
        val waiter = async(Dispatchers.Default) {
            repo.ledger.map { it.getOrThrow() }.first { ledger -> seen += ledger; ledger.entries.isNotEmpty() }
        }
        withTimeout(10_000) { while (seen.isEmpty()) kotlinx.coroutines.delay(20) }
        repo.save(sample).getOrThrow()
        val ledger = withTimeout(10_000) { waiter.await() }
        assertEquals(1, ledger.entries.size)
    }
}
