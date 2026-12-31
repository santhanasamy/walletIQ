package com.sparkwave.walletatease.sync

import com.sparkwave.walletatease.core.sync.PushResult
import com.sparkwave.walletatease.core.sync.SyncRecord
import com.sparkwave.walletatease.core.sync.fake.FakeSyncAdapter
import com.sparkwave.walletatease.core.sync.firestore.InvalidArgumentException
import com.sparkwave.walletatease.core.sync.firestore.NetworkUnavailableException
import com.sparkwave.walletatease.core.sync.firestore.PermissionDeniedException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for FakeSyncAdapter: controllable error injection and call recording.
 */
class FakeSyncAdapterTest {

    private lateinit var adapter: FakeSyncAdapter

    @Before
    fun setup() {
        adapter = FakeSyncAdapter()
    }

    private fun buildRecord(
        collection: String = "entries",
        ledgerId: String = "ledger-1",
        id: String = "entry-1",
        updatedAt: Long = 1000L,
        updatedBy: String = "user-1",
        deleted: Boolean = false
    ) = SyncRecord(
        collection = collection,
        ledgerId = ledgerId,
        id = id,
        updatedAt = updatedAt,
        updatedBy = updatedBy,
        deleted = deleted,
        payload = buildJsonObject {
            put("id", id)
            put("amount", 100)
        }
    )

    @Test
    fun `denied record fails whole push and stores nothing`() = runTest {
        val records = listOf(
            buildRecord(id = "entry-1"),
            buildRecord(id = "entry-2"),
            buildRecord(id = "entry-3")
        )

        // Deny the second record
        adapter.denyRecord = { it.id == "entry-2" }

        try {
            adapter.push("ledger-1", records)
            fail("Expected PermissionDeniedException")
        } catch (e: PermissionDeniedException) {
            // Expected
        }

        // Nothing should be stored (all-or-nothing)
        assertNull(adapter.getRecord("ledger-1", "entries", "entry-1"))
        assertNull(adapter.getRecord("ledger-1", "entries", "entry-2"))
        assertNull(adapter.getRecord("ledger-1", "entries", "entry-3"))

        // The call should still be recorded
        assertEquals(1, adapter.pushCalls.size)
        assertEquals(3, adapter.pushCalls[0].size)
    }

    @Test
    fun `invalid record throws InvalidArgumentException`() = runTest {
        val records = listOf(
            buildRecord(id = "entry-1"),
            buildRecord(id = "entry-2")
        )

        // Mark the first record as invalid
        adapter.invalidRecord = { it.id == "entry-1" }

        try {
            adapter.push("ledger-1", records)
            fail("Expected InvalidArgumentException")
        } catch (e: InvalidArgumentException) {
            // Expected
        }

        // Nothing should be stored
        assertNull(adapter.getRecord("ledger-1", "entries", "entry-1"))
        assertNull(adapter.getRecord("ledger-1", "entries", "entry-2"))

        // The call should be recorded
        assertEquals(1, adapter.pushCalls.size)
    }

    @Test
    fun `network fails after N pushes`() = runTest {
        adapter.networkFailAfterPushes = 2

        // First push: succeeds
        adapter.push("ledger-1", listOf(buildRecord(id = "entry-1")))

        // Second push: succeeds
        adapter.push("ledger-1", listOf(buildRecord(id = "entry-2")))

        // Third push: fails
        try {
            adapter.push("ledger-1", listOf(buildRecord(id = "entry-3")))
            fail("Expected NetworkUnavailableException")
        } catch (e: NetworkUnavailableException) {
            // Expected
        }

        // First two should be stored
        assertNotNull(adapter.getRecord("ledger-1", "entries", "entry-1"))
        assertNotNull(adapter.getRecord("ledger-1", "entries", "entry-2"))

        // Third should not be stored
        assertNull(adapter.getRecord("ledger-1", "entries", "entry-3"))

        // All three calls should be recorded
        assertEquals(3, adapter.pushCalls.size)
    }

    @Test
    fun `existing flags take precedence over predicates`() = runTest {
        val records = listOf(buildRecord(id = "entry-1"))

        // Test 1: pushPermissionDenied takes precedence over denyRecord
        adapter.pushPermissionDenied = true
        adapter.denyRecord = { it.id == "entry-1" }

        try {
            adapter.push("ledger-1", records)
            fail("Expected PermissionDeniedException from pushPermissionDenied flag")
        } catch (e: PermissionDeniedException) {
            // Should be from the flag, which uses "fake push" message
            assertTrue(e.message?.contains("fake push") == true)
        }

        // Test 2: pushShouldFail takes precedence over denyRecord
        adapter.clear()
        adapter.pushShouldFail = true
        adapter.denyRecord = { it.id == "entry-1" }

        val result = adapter.push("ledger-1", records)
        assertTrue(result is PushResult.Failure)
        assertEquals("Fake push failure", (result as PushResult.Failure).error)

        // Nothing should be stored in either case
        assertNull(adapter.getRecord("ledger-1", "entries", "entry-1"))
    }
}
