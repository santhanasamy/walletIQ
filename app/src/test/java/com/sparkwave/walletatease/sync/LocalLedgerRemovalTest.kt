package com.sparkwave.walletatease.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.sync.firestore.FirestoreCollaborationService
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineEntry
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineReason
import com.sparkwave.walletatease.core.sync.quarantine.SyncQuarantineStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Spec section 5.3: a ledger's quarantine entries go with it. Leave ledger and delete ledger share
 * [FirestoreCollaborationService.deleteLocalLedger] for the local removal.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LocalLedgerRemovalTest {
    private lateinit var db: ExpenseDatabase
    private lateinit var quarantine: SyncQuarantineStore

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java).allowMainThreadQueries().build()
        quarantine = SyncQuarantineStore(db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `leaving a ledger deletes its rows, sync state and quarantine entries only`() {
        insertLedger(LEFT)
        insertLedger(KEPT)
        for (ledger in listOf(LEFT, KEPT)) {
            insertEntry(ledger, "e-$ledger")
            db.openHelper.writableDatabase.execSQL(
                "INSERT INTO sync_state (ledger_id, collection, cursor_ms) VALUES (?, 'entries', 5000)",
                arrayOf<Any>(ledger)
            )
            quarantine.put(QuarantineEntry(ledger, "entries", "e-$ledger", 1, QuarantineReason.VIEWER, null, 1L))
        }

        FirestoreCollaborationService.deleteLocalLedger(db, LEFT)

        assertTrue(quarantine.entries(LEFT).isEmpty())
        assertEquals(0, count("SELECT COUNT(*) FROM ledgers WHERE id = '$LEFT'"))
        assertEquals(0, count("SELECT COUNT(*) FROM entries WHERE ledger_id = '$LEFT'"))
        assertEquals(0, count("SELECT COUNT(*) FROM sync_state WHERE ledger_id = '$LEFT'"))
        // Another ledger is untouched.
        assertEquals(1, quarantine.entries(KEPT).size)
        assertEquals(1, count("SELECT COUNT(*) FROM entries WHERE ledger_id = '$KEPT'"))
        assertEquals(1, count("SELECT COUNT(*) FROM sync_state WHERE ledger_id = '$KEPT'"))
    }

    private fun insertLedger(id: String) {
        db.openHelper.writableDatabase.execSQL(
            "INSERT INTO ledgers (id, type, name, owner_uid, currency, created_at, updated_at, updated_by, dirty, local_rev) " +
                "VALUES (?, 'SHARED', 'Home', 'owner', 'USD', 1000, 1000, 'owner', 0, 1)",
            arrayOf<Any>(id)
        )
    }

    private fun insertEntry(ledgerId: String, id: String) {
        db.openHelper.writableDatabase.execSQL(
            "INSERT INTO entries (id, ledger_id, cents, category_id, note, description, date, income, " +
                "created_at, updated_at, updated_by, dirty, local_rev) " +
                "VALUES (?, ?, 1000, 'b_food', 'Lunch', '', '2026-12-01', 0, 1000, 1000, 'me', 1, 1)",
            arrayOf<Any>(id, ledgerId)
        )
    }

    private fun count(query: String): Int =
        db.openHelper.readableDatabase.query(query).use { if (it.moveToFirst()) it.getInt(0) else -1 }

    private companion object {
        const val LEFT = "11111111-2222-3333-4444-555555555555"
        const val KEPT = "66666666-7777-8888-9999-000000000000"
    }
}
