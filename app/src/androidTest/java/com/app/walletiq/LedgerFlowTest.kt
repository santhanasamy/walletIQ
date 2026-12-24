package com.app.walletiq

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.app.walletiq.core.data.database.ExpenseDatabase
import com.app.walletiq.core.data.database.LedgerStore
import com.app.walletiq.core.data.repository.RoomLedgerRepository
import com.app.walletiq.core.model.Ledger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class LedgerFlowTest {
    private lateinit var db: ExpenseDatabase
    private lateinit var repo: RoomLedgerRepository
    private val sample = Entry(0, 105, "Groceries", "memo", "2026-12-01", false, "Milk")

    @Before fun open() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.databaseBuilder(context, ExpenseDatabase::class.java, "flow-test.db").addMigrations(*ExpenseDatabase.migrations).build().also { context.deleteDatabase("flow-test.db") }
        repo = RoomLedgerRepository(db, LedgerStore(db), Dispatchers.IO)
    }

    @After fun close() { db.close(); InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase("flow-test.db") }

    @Test fun savedEntryReachesObservers() = runBlocking {
        val seen = mutableListOf<Ledger>()
        val waiter = async(Dispatchers.Default) {
            repo.ledger.map { it.getOrThrow() }.first { ledger -> seen += ledger; ledger.entries.isNotEmpty() }
        }
        withTimeout(10_000) { while (seen.isEmpty()) kotlinx.coroutines.delay(20) }
        repo.save(sample).getOrThrow()
        val ledger = withTimeout(10_000) { waiter.await() }
        assertEquals(1, ledger.entries.size)
    }
}
