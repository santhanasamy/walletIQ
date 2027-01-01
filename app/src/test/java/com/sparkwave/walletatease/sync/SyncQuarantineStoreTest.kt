package com.sparkwave.walletatease.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.data.database.LedgerStore
import com.sparkwave.walletatease.core.data.ActiveLedgerStore
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineEntry
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineReason
import com.sparkwave.walletatease.core.sync.quarantine.SyncQuarantineStore
import com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SyncQuarantineStoreTest {
    private lateinit var database: ExpenseDatabase
    private lateinit var store: SyncQuarantineStore
    private lateinit var ledgerStore: LedgerStore
    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        store = SyncQuarantineStore(database)

        // Setup LedgerStore for clearAll test
        val activeLedgerStore = ActiveLedgerStore(context)
        val authenticator = object : GoogleAuthenticator {
            override val available: Boolean = false
            override suspend fun signIn(activity: android.app.Activity) = throw UnsupportedOperationException()
            override fun currentUid(): String? = null
            override fun signOut() {}
        }
        ledgerStore = LedgerStore(database, activeLedgerStore, authenticator)
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun `isQuarantined true only for same local_rev`() {
        val ledgerId = "ledger1"
        val collection = "entries"
        val rowId = "row1"
        val now = Instant.now().toEpochMilli()

        // Put with local_rev = 1
        store.put(QuarantineEntry(
            ledgerId = ledgerId,
            collection = collection,
            rowId = rowId,
            localRev = 1,
            reason = QuarantineReason.PERMISSION_DENIED,
            detail = "test",
            rejectedAt = now
        ))

        // Check rev 1: should be true
        org.junit.Assert.assertTrue(store.isQuarantined(ledgerId, collection, rowId, 1))

        // Check rev 2: should be false (different rev)
        org.junit.Assert.assertFalse(store.isQuarantined(ledgerId, collection, rowId, 2))
    }

    @Test
    fun `release by ledger leaves other ledgers`() {
        val now = Instant.now().toEpochMilli()

        // Add entries for two ledgers
        store.put(QuarantineEntry(
            ledgerId = "ledger1",
            collection = "entries",
            rowId = "row1",
            localRev = 1,
            reason = QuarantineReason.INVALID,
            detail = null,
            rejectedAt = now
        ))

        store.put(QuarantineEntry(
            ledgerId = "ledger2",
            collection = "entries",
            rowId = "row2",
            localRev = 1,
            reason = QuarantineReason.VIEWER,
            detail = null,
            rejectedAt = now
        ))

        // Release ledger1 only
        store.release(ledgerId = "ledger1")

        // ledger1 should be gone
        org.junit.Assert.assertTrue(store.entries(ledgerId = "ledger1").isEmpty())

        // ledger2 should remain
        org.junit.Assert.assertEquals(1, store.entries(ledgerId = "ledger2").size)
    }

    @Test
    fun `relabel changes reason for one ledger only`() {
        val now = Instant.now().toEpochMilli()

        // Add entries for two ledgers
        store.put(QuarantineEntry(
            ledgerId = "ledger1",
            collection = "entries",
            rowId = "row1",
            localRev = 1,
            reason = QuarantineReason.VIEWER,
            detail = null,
            rejectedAt = now
        ))

        store.put(QuarantineEntry(
            ledgerId = "ledger2",
            collection = "entries",
            rowId = "row2",
            localRev = 1,
            reason = QuarantineReason.VIEWER,
            detail = null,
            rejectedAt = now
        ))

        // Relabel ledger1 to REMOVED
        store.relabel("ledger1", QuarantineReason.REMOVED)

        // Check ledger1 reason changed
        val ledger1Entries = store.entries(ledgerId = "ledger1")
        org.junit.Assert.assertEquals(1, ledger1Entries.size)
        org.junit.Assert.assertEquals(QuarantineReason.REMOVED, ledger1Entries[0].reason)

        // Check ledger2 reason unchanged
        val ledger2Entries = store.entries(ledgerId = "ledger2")
        org.junit.Assert.assertEquals(1, ledger2Entries.size)
        org.junit.Assert.assertEquals(QuarantineReason.VIEWER, ledger2Entries[0].reason)
    }

    @Test
    fun `clearAll in LedgerStore empties quarantine`() = runBlocking {
        val now = Instant.now().toEpochMilli()

        // Add quarantine entries
        store.put(QuarantineEntry(
            ledgerId = "ledger1",
            collection = "entries",
            rowId = "row1",
            localRev = 1,
            reason = QuarantineReason.PERMISSION_DENIED,
            detail = "test",
            rejectedAt = now
        ))

        store.put(QuarantineEntry(
            ledgerId = "ledger2",
            collection = "members",
            rowId = "row2",
            localRev = 2,
            reason = QuarantineReason.INVALID,
            detail = null,
            rejectedAt = now
        ))

        // Should have 2 entries
        org.junit.Assert.assertEquals(2, store.count())

        // Call clearAll
        ledgerStore.clearAll()

        // Quarantine should be empty
        org.junit.Assert.assertEquals(0, store.count())
    }
}
