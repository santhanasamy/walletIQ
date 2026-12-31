package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.data.LedgerDocuments
import com.sparkwave.walletatease.core.data.SettingsRepository
import com.sparkwave.walletatease.core.data.backup.BackupPreferences
import com.sparkwave.walletatease.core.data.backup.BackupService
import com.sparkwave.walletatease.core.domain.account.AccountIdentity
import com.sparkwave.walletatease.core.domain.backup.BackupKind
import com.sparkwave.walletatease.core.domain.repository.LedgerRepository
import com.sparkwave.walletatease.feature.reminders.ReminderRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/**
 * Tests for backup format 11 compatibility and round-trip.
 * Verifies that:
 * - New backups are created in format 11
 * - Format 11 backups can be restored correctly
 * - Older formats (9, 10) can still be restored
 * - Future formats are rejected
 */
@RunWith(RobolectricTestRunner::class)
class BackupFormatElevenTest {
    private lateinit var repository: LedgerRepository
    private lateinit var documents: LedgerDocuments
    private lateinit var settings: SettingsRepository
    private lateinit var places: ReminderRepository
    private lateinit var identity: AccountIdentity
    private lateinit var errorReporter: com.sparkwave.walletatease.core.domain.account.ErrorReporter
    private lateinit var clock: Clock
    private lateinit var service: BackupService

    // Shape written by LedgerStore.backup() for format 11 (org.json drops null values).
    private val testLedgerJson = """
        {
            "format": 11,
            "ledger": {"id": "local-personal", "type": "PERSONAL", "name": "Personal", "emoji": "🏠", "currency": "USD"},
            "categories": [
                {"id": "b:groceries", "name": "Groceries", "icon": "🛒", "hidden": false, "deleted": false, "builtinKey": "groceries"},
                {"id": "b:housing", "name": "Housing", "icon": "🏠", "hidden": false, "deleted": false, "builtinKey": "housing"},
                {"id": "uuid-3", "name": "Hobbies", "icon": "🎨", "hidden": false, "deleted": false}
            ],
            "entries": [
                {"id": "uuid-1", "cents": 105, "categoryId": "b:groceries", "note": "memo", "description": "Milk", "date": "2026-12-01", "income": false}
            ],
            "rules": [
                {"id": "uuid-2", "cents": 1200, "categoryId": "b:housing", "note": "rent", "start": "2026-01-01", "frequency": "Monthly", "active": true, "income": false}
            ],
            "budgets": [
                {"categoryId": "b:groceries", "cents": 50000}
            ]
        }
    """.trimIndent()

    @Before
    fun setUp() {
        repository = mockk()
        documents = mockk()
        settings = mockk(relaxed = true)
        places = mockk(relaxed = true)
        errorReporter = mockk(relaxed = true)
        identity = object : AccountIdentity {
            override fun fileTag() = "test-user-123abc"
            override fun uidHash6() = "123abc"
            override fun emailHint() = "te•••@example.com"
            override fun provider() = "email"
        }
        clock = Clock.fixed(Instant.parse("2026-12-26T00:00:00Z"), ZoneId.of("UTC"))
        service = BackupService(repository, documents, settings, places, identity, errorReporter, clock, Dispatchers.Unconfined)

        coEvery { repository.backup() } returns Result.success(testLedgerJson)
        coEvery { repository.restore(any()) } returns Result.success(Unit)
        every { settings.financeSnapshot() } returns BackupPreferences("USD", "Test", "Food", 80, mapOf("Food" to 1), listOf("Food"))
        every { places.snapshot() } returns emptyList()
    }

    @Test
    fun newBackupsAreFormat11() = runTest {
        val doc = service.build(BackupKind.Backup).getOrThrow()
        val json = JSONObject(doc.json)
        assertEquals(11, json.getInt("format"))
    }

    @Test
    fun format11BackupRoundTrip() = runTest {
        // Build a format 11 backup
        val doc = service.build(BackupKind.Backup).getOrThrow()
        val backupJson = doc.json
        val parsed = JSONObject(backupJson)

        // Verify format
        assertEquals(11, parsed.getInt("format"))

        // Verify meta section exists
        assertTrue(parsed.has("meta"))
        val meta = parsed.getJSONObject("meta")
        assertTrue(meta.has("account"))
        assertTrue(meta.has("exportedAt"))
        assertTrue(meta.has("counts"))

        // Verify ledger data is preserved
        assertTrue(parsed.has("ledger"))

        // Restore the backup
        assertTrue(service.restore(backupJson).isSuccess)
    }

    @Test
    fun format10BackupCanBeRestored() = runTest {
        val format10 = """
            {
              "format": 10,
              "deletedCategories": [], "hiddenCategories": [], "categoryIcons": [],
              "customCategories": [{"name": "Hobbies", "icon": "🎨"}],
              "entries": [{"id": 1, "cents": 105, "category": "Groceries", "note": "memo", "date": "2026-12-01", "income": false, "description": "Milk"}],
              "budgets": {"Groceries": 50000},
              "rules": [{"id": 2, "cents": 1200, "category": "Housing", "note": "rent", "start": "2026-01-01", "frequency": "Monthly", "active": true, "income": false}],
              "occurrences": []
            }
        """.trimIndent()
        assertTrue(service.restore(format10).isSuccess)
    }

    @Test
    fun format9BackupCanBeRestored() = runTest {
        val format9 = """
            {
              "format": 9,
              "deletedCategories": [], "hiddenCategories": [], "customCategories": [], "categoryIcons": [],
              "entries": [{"id": 1, "cents": 105, "category": "Groceries", "note": "memo", "date": "2026-12-01", "income": false}],
              "budgets": {"Groceries": 50000},
              "rules": [],
              "occurrences": []
            }
        """.trimIndent()
        assertTrue(service.restore(format9).isSuccess)
    }

    @Test
    fun format12IsRejected() = runTest {
        val format12 = JSONObject()
        format12.put("format", 12)
        format12.put("ledger", testLedgerJson)

        assertTrue(service.restore(format12.toString()).isFailure)
    }

    @Test
    fun unsupportedFormatIsRejected() = runTest {
        val formatZero = JSONObject()
        formatZero.put("format", 0)

        assertTrue(service.restore(formatZero.toString()).isFailure)

        val format99 = JSONObject()
        format99.put("format", 99)

        assertTrue(service.restore(format99.toString()).isFailure)
    }

    @Test
    fun missingFormatFieldIsRejected() = runTest {
        val noFormat = JSONObject(testLedgerJson)
        noFormat.remove("format")

        assertTrue(service.restore(noFormat.toString()).isFailure)
    }
}
