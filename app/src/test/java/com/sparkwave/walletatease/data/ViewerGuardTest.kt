package com.sparkwave.walletatease.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sparkwave.walletatease.core.data.ActiveLedgerStore
import com.sparkwave.walletatease.core.data.ReadOnlyLedgerException
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.data.database.LedgerStore
import com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The data-layer viewer guard: a VIEWER member of a shared or trip ledger cannot write locally. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ViewerGuardTest {
    private lateinit var database: ExpenseDatabase
    private lateinit var activeLedgerStore: ActiveLedgerStore
    private lateinit var store: LedgerStore
    private val uid = "me-uid"

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        activeLedgerStore = ActiveLedgerStore(context)
        val authenticator = mockk<GoogleAuthenticator>(relaxed = true)
        every { authenticator.currentUid() } returns uid
        store = LedgerStore(database, activeLedgerStore, authenticator)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun seedLedger(id: String, type: String) {
        store.ensureLedgerSeeded(id, type = type, name = id, ownerUid = "owner-uid")
        activeLedgerStore.selectLedger(id)
    }

    private fun addMember(ledgerId: String, memberUid: String, role: String) {
        database.openHelper.writableDatabase.execSQL(
            """INSERT INTO ledger_members (ledger_id, id, uid, email_lower, display_name, role, status,
                created_at, updated_at, updated_by, deleted, dirty, local_rev)
               VALUES (?, ?, ?, '', '', ?, 'ACTIVE', 0, 0, '', 0, 0, 0)""",
            arrayOf<Any?>(ledgerId, "m-$memberUid-$role", memberUid, role)
        )
    }

    private fun entryCount(ledgerId: String): Int =
        database.openHelper.writableDatabase.query(
            "SELECT COUNT(*) FROM entries WHERE ledger_id=?", arrayOf(ledgerId)
        ).use { it.moveToFirst(); it.getInt(0) }

    @Test
    fun `viewer add throws ReadOnlyLedgerException and writes nothing`() {
        seedLedger("shared-1", "SHARED")
        addMember("shared-1", uid, "VIEWER")

        assertTrue(store.isActiveLedgerReadOnly())
        try {
            store.add(500, "Food", "Lunch", "2026-12-01", false)
            fail("Expected ReadOnlyLedgerException")
        } catch (expected: ReadOnlyLedgerException) {
            // expected
        }
        assertEquals(0, entryCount("shared-1"))

        // A few other guarded writes also refuse.
        assertThrows { store.setBudget("Food", 1000) }
        assertThrows { store.createCategory("Pets", "🐶") }
        assertThrows { store.addRule(100, "Food", "Gym", "2026-01-01", "Monthly", null, false) }
    }

    @Test
    fun `editor and owner can add`() {
        seedLedger("trip-1", "TRIP")
        addMember("trip-1", uid, "EDITOR")
        assertFalse(store.isActiveLedgerReadOnly())
        store.add(500, "Food", "Lunch", "2026-12-01", false)
        assertEquals(1, entryCount("trip-1"))

        seedLedger("shared-2", "SHARED")
        addMember("shared-2", uid, "OWNER")
        assertFalse(store.isActiveLedgerReadOnly())
        store.add(700, "Food", "Dinner", "2026-12-02", false)
        assertEquals(1, entryCount("shared-2"))
    }

    @Test
    fun `missing member row allows writes`() {
        seedLedger("shared-3", "SHARED")
        // Another member is a viewer, but there is no row for the current uid.
        addMember("shared-3", "someone-else", "VIEWER")
        assertFalse(store.isActiveLedgerReadOnly())
        store.add(500, "Food", "Lunch", "2026-12-01", false)
        assertEquals(1, entryCount("shared-3"))
    }

    @Test
    fun `personal ledger is never read-only`() {
        seedLedger("personal-1", "PERSONAL")
        addMember("personal-1", uid, "VIEWER")
        assertFalse(store.isActiveLedgerReadOnly())
        store.add(500, "Food", "Lunch", "2026-12-01", false)
        assertEquals(1, entryCount("personal-1"))
    }

    @Test
    fun `generateDue on viewer ledger creates no rows`() {
        seedLedger("shared-4", "SHARED")
        // The rule exists before the role arrives (as if pulled by sync).
        store.addRule(100, "Food", "Gym", "2026-01-01", "Monthly", null, false)
        addMember("shared-4", uid, "VIEWER")

        store.generateDue(LocalDate.parse("2026-06-15"))
        assertEquals(0, entryCount("shared-4"))

        // Control: once the role is EDITOR the same call posts the due occurrences.
        database.openHelper.writableDatabase.execSQL(
            "UPDATE ledger_members SET role='EDITOR' WHERE ledger_id='shared-4' AND uid=?", arrayOf<Any?>(uid)
        )
        store.generateDue(LocalDate.parse("2026-06-15"))
        assertTrue(entryCount("shared-4") > 0)
    }

    @Test
    fun `viewer restore throws and leaves the ledger untouched`() {
        seedLedger("shared-5", "SHARED")
        store.add(500, "Food", "Lunch", "2026-12-01", false)
        val backup = store.backup()
        // The entry is synced, then the role arrives as VIEWER.
        database.openHelper.writableDatabase.execSQL("UPDATE entries SET dirty=0 WHERE ledger_id='shared-5'")
        addMember("shared-5", uid, "VIEWER")

        assertThrows { store.restore(backup) }

        database.openHelper.writableDatabase.query(
            "SELECT COUNT(*) FROM entries WHERE ledger_id='shared-5' AND (deleted=1 OR dirty=1)"
        ).use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        assertEquals(1, entryCount("shared-5"))
    }

    private fun assertThrows(block: () -> Unit) {
        try {
            block()
            fail("Expected ReadOnlyLedgerException")
        } catch (expected: ReadOnlyLedgerException) {
            // expected
        }
    }
}
