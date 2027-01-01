package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.data.LedgerDocuments
import com.sparkwave.walletatease.core.data.SettingsRepository
import com.sparkwave.walletatease.core.data.backup.BackupAccount
import com.sparkwave.walletatease.core.data.backup.BackupBrand
import com.sparkwave.walletatease.core.data.backup.BackupMeta
import com.sparkwave.walletatease.core.data.backup.BackupPlace
import com.sparkwave.walletatease.core.data.backup.BackupPreferences
import com.sparkwave.walletatease.core.data.backup.BackupService
import com.sparkwave.walletatease.core.data.backup.ExportScope
import com.sparkwave.walletatease.core.data.backup.RescueOutcome
import com.sparkwave.walletatease.core.data.backup.backupJson
import com.sparkwave.walletatease.core.domain.account.AccountIdentity
import com.sparkwave.walletatease.core.domain.backup.BackupCounts
import com.sparkwave.walletatease.core.domain.backup.BackupKind
import com.sparkwave.walletatease.core.domain.repository.LedgerRepository
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.feature.reminders.ReminderPlace
import com.sparkwave.walletatease.feature.reminders.ReminderRepository
import io.mockk.*
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class BackupServiceTest {
    private val repository = mockk<LedgerRepository>()
    private val documents = mockk<LedgerDocuments>()
    private val settings = mockk<SettingsRepository>(relaxed = true)
    private val places = mockk<ReminderRepository>(relaxed = true)
    private val errorReporter = mockk<com.sparkwave.walletatease.core.domain.account.ErrorReporter>(relaxed = true)
    private val identity = object : AccountIdentity {
        override fun fileTag() = "santhana-k-4a49ac"
        override fun uidHash6() = "4a49ac"
        override fun emailHint() = "sa•••@gmail.com"
        override fun provider() = "google"
    }
    private val clock = Clock.fixed(Instant.parse("2026-12-26T02:24:05Z"), ZoneId.of("America/New_York"))
    private val service = BackupService(repository, documents, settings, places, identity, errorReporter, clock, Dispatchers.Unconfined)

    @Before fun setUp() {
        coEvery { repository.backup() } returns Result.success(ROOM_JSON)
        coEvery { repository.restore(any()) } returns Result.success(Unit)
        every { settings.financeSnapshot() } returns BackupPreferences("EUR", "Santhana", "Food", 75, mapOf("Food" to 1), listOf("Food"))
        every { places.snapshot() } returns listOf(ReminderPlace("place:1", "Market", "Groceries", 12.97, 77.59, false))
    }

    @Test fun buildAddsMetaPreferencesAndPlaces() = runTest {
        val doc = service.build(BackupKind.Rescue).getOrThrow()
        val root = Json.parseToJsonElement(doc.json).jsonObject
        assertEquals(11, root["format"]!!.jsonPrimitive.int)
        val meta = backupJson.decodeFromJsonElement<BackupMeta>(root["meta"]!!)
        assertEquals(BackupBrand.APP_NAME, meta.app)
        assertEquals("rescue", meta.kind)
        assertEquals("2026-12-25T21:24:05-05:00", meta.exportedAt)
        assertEquals(BackupAccount("sa•••@gmail.com", "4a49ac", "google"), meta.account)
        assertEquals(BackupCounts(2, 1, 1, 1), meta.counts)
        assertEquals(doc.counts, meta.counts)
        assertEquals("EUR", root["preferences"]!!.jsonObject["currency"]!!.jsonPrimitive.content)
        assertEquals(1, root["places"]!!.jsonArray.size)
    }

    @Test fun fileNameUsesIdentityAndClock() =
        assertEquals("walletatease_rescue_santhana-k-4a49ac_all_20261225-2124_f11.json", service.fileName(BackupKind.Rescue))

    @Test fun transactionsFileNameUsesRange() = assertEquals("walletatease_transactions_santhana-k-4a49ac_20261201-20261231_20261225-2124.csv",
        service.fileName(BackupKind.Transactions, ExportScope.Range(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))))

    @Test fun saveVerifiedRereadsTheFile() = runTest {
        val written = slot<String>()
        coEvery { documents.write("content://x", capture(written), any(), any()) } returns Result.success(Unit)
        coEvery { documents.read("content://x") } answers { Result.success(written.captured) }
        assertEquals(RescueOutcome.Verified(BackupCounts(2, 1, 1, 1)), service.saveVerified("content://x", BackupKind.Rescue))
        coVerify(exactly = 1) { documents.read("content://x") }
    }

    @Test fun saveVerifiedFailsOnTruncatedReread() = runTest {
        val written = slot<String>()
        coEvery { documents.write("content://x", capture(written), any(), any()) } returns Result.success(Unit)
        coEvery { documents.read("content://x") } answers { Result.success(written.captured.dropLast(40)) }
        assertEquals(RescueOutcome.Failed(UiText.Res(R.string.backup_rescue_error_reread)), service.saveVerified("content://x", BackupKind.Rescue))
    }

    @Test fun saveVerifiedFailsWhenWriteFails() = runTest {
        coEvery { documents.write(any(), any(), any(), any()) } returns Result.failure(IllegalStateException())
        assertEquals(RescueOutcome.Failed(UiText.Res(R.string.ledger_error_write_file)), service.saveVerified("content://x", BackupKind.Rescue))
        coVerify(exactly = 0) { documents.read(any()) }
    }

    @Test fun saveVerifiedFailsWhenBuildFails() = runTest {
        coEvery { repository.backup() } returns Result.failure(IllegalStateException())
        assertEquals(RescueOutcome.Failed(UiText.Res(R.string.backup_rescue_error_build)), service.saveVerified("content://x", BackupKind.Rescue))
        coVerify(exactly = 0) { documents.write(any(), any(), any(), any()) }
    }

    @Test fun restoreFormatNineSkipsPreferencesAndPlaces() = runTest {
        assertTrue(service.restore(FORMAT9).isSuccess)
        coVerify(exactly = 1) { repository.restore(FORMAT9) }
        verify(exactly = 0) { settings.restoreFinance(any()); places.replaceAll(any()) }
    }

    @Test fun restoreAcceptsBackupsFromBeforeTheRename() = runTest {
        assertTrue(TEN_FULL.contains("\"app\": \"${BackupBrand.LEGACY_APP_NAME}\""))
        assertTrue(service.restore(TEN_FULL).isSuccess)
        assertTrue(service.restore(TEN_FULL.replace("\"app\": \"WalletIQ\",", "")).isSuccess)
    }

    @Test fun restoreFormatTenAppliesPreferencesAndPlaces() = runTest {
        service.restore(TEN_FULL).getOrThrow()
        verify { settings.restoreFinance(match { it.currency == "EUR" && it.categoryOrder == listOf("Food") }) }
        verify { places.replaceAll(listOf(BackupPlace("Market", "Groceries", 12.97, 77.59, false))) }
    }

    @Test fun failedRoomRestoreTouchesNothingElse() = runTest {
        coEvery { repository.restore(any()) } returns Result.failure(IllegalArgumentException())
        assertTrue(service.restore(TEN_FULL).isFailure)
        verify(exactly = 0) { settings.restoreFinance(any()); places.replaceAll(any()) }
    }

    @Test fun unsupportedFormatFailsBeforeAnyWrite() = runTest {
        assertTrue(service.restore(TEN_FULL.replace("\"format\": 10", "\"format\": 12")).isFailure)
        coVerify(exactly = 0) { repository.restore(any()) }
    }

    @Test fun foreignOwnerOnlyWhenHashesDiffer() = runTest {
        assertNull(service.foreignOwner(TEN_FULL))
        assertEquals("jo•••@gmail.com", service.foreignOwner(TEN_FULL.replace("4a49ac", "afaec2").replace("sa•••", "jo•••")))
        assertNull(service.foreignOwner(FORMAT9))
        assertNull(service.foreignOwner("not json"))
    }

    private companion object {
        val ROOM_JSON = """
            {
              "format": 10,
              "deletedCategories": [],
              "hiddenCategories": [],
              "customCategories": [{"name": "Pets", "icon": "🐶"}],
              "categoryIcons": [],
              "entries": [
                {"id": 1, "cents": 105, "category": "Food", "note": "", "date": "2026-12-01", "income": false, "description": "Lunch"},
                {"id": 2, "cents": 990, "category": "Pets", "note": "", "date": "2026-12-02", "income": false, "description": "Food"}
              ],
              "budgets": {"Food": 50000},
              "rules": [
                {"id": 1, "cents": 35000, "category": "Housing", "note": "rent", "start": "2026-12-01", "frequency": "Monthly", "active": true, "endDate": "", "income": false, "effectiveOn": "2026-12-01"}
              ],
              "occurrences": []
            }
        """.trimIndent()

        val FORMAT9 = """
            {
              "format": 9,
              "deletedCategories": [],
              "hiddenCategories": [],
              "customCategories": [],
              "categoryIcons": [],
              "entries": [],
              "budgets": {},
              "rules": [],
              "occurrences": []
            }
        """.trimIndent()

        val TEN_FULL = """
            {
              "format": 10,
              "deletedCategories": [],
              "hiddenCategories": [],
              "customCategories": [],
              "categoryIcons": [],
              "entries": [],
              "budgets": {},
              "rules": [],
              "occurrences": [],
              "preferences": {"currency": "EUR", "greetingName": "Santhana", "defaultCategory": "Food", "budgetThreshold": 75, "categoryColors": {"Food": 1}, "categoryOrder": ["Food"]},
              "places": [{"name": "Market", "category": "Groceries", "lat": 12.97, "lon": 77.59, "home": false}],
              "meta": {
                "app": "WalletIQ",
                "appVersion": "1.3-dev",
                "kind": "backup",
                "exportedAt": "2026-12-25T21:24:05-05:00",
                "account": {"emailHint": "sa•••@gmail.com", "uidHash6": "4a49ac", "provider": "google"},
                "scope": "all",
                "counts": {"entries": 0, "rules": 0, "budgets": 0, "categories": 0}
              }
            }
        """.trimIndent()
    }
}
