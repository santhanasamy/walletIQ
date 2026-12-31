package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.data.SettingsRepository
import com.sparkwave.walletatease.core.data.account.BackupDataSafetyGate
import com.sparkwave.walletatease.core.data.backup.BackupPreferences
import com.sparkwave.walletatease.core.domain.account.SafetyAssessment
import com.sparkwave.walletatease.core.domain.repository.LedgerRepository
import com.sparkwave.walletatease.feature.reminders.ReminderPlace
import com.sparkwave.walletatease.feature.reminders.ReminderRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class BackupDataSafetyGateTest {
    private val ledger: LedgerRepository = mockk()
    private val places: ReminderRepository = mockk()
    private val settings: SettingsRepository = mockk()
    private val gate = BackupDataSafetyGate(ledger, places, settings)
    private val required = SafetyAssessment.BackupRequired(SafetyAssessment.BackupRequired.Reason.SyncUnavailable)

    @Before
    fun setUp() {
        coEvery { ledger.isEmpty() } returns Result.success(true)
        every { places.snapshot() } returns emptyList()
        every { settings.financeSnapshot() } returns SettingsRepository.DEFAULT_FINANCE
    }

    @Test
    fun defaultsMatchAFreshInstall() {
        assertEquals(BackupPreferences("USD", "", "", 80, emptyMap(), emptyList()), SettingsRepository.DEFAULT_FINANCE)
    }

    @Test
    fun emptyDeviceHasNothingToLose() = runTest {
        assertEquals(SafetyAssessment.NothingToLose, gate.assess())
    }

    @Test
    fun anyLedgerRowNeedsBackup() = runTest {
        // LedgerStore.isEmpty() counts every ledger table: entries, rules, budgets and categories.
        coEvery { ledger.isEmpty() } returns Result.success(false)

        assertEquals(required, gate.assess())
    }

    @Test
    fun hiddenCategoryNeedsBackup() = runTest {
        // A hidden built-in category leaves the four backup counts at 0 but the store is not empty.
        coEvery { ledger.isEmpty() } returns Result.success(false)

        assertEquals(required, gate.assess())
    }

    @Test
    fun iconOverrideNeedsBackup() = runTest {
        // An icon override lives in category_icons, which the backup counts don't include.
        coEvery { ledger.isEmpty() } returns Result.success(false)

        assertEquals(required, gate.assess())
    }

    @Test
    fun placesAloneNeedBackup() = runTest {
        every { places.snapshot() } returns listOf(
            ReminderPlace("place:1", "Home", "", 1.0, 2.0, true)
        )

        assertEquals(required, gate.assess())
    }

    @Test
    fun changedPreferencesNeedBackup() = runTest {
        every { settings.financeSnapshot() } returns SettingsRepository.DEFAULT_FINANCE.copy(currency = "EUR")
        assertEquals(required, gate.assess())

        every { settings.financeSnapshot() } returns SettingsRepository.DEFAULT_FINANCE.copy(categoryColors = mapOf("Food" to 1))
        assertEquals(required, gate.assess())

        every { settings.financeSnapshot() } returns SettingsRepository.DEFAULT_FINANCE.copy(budgetThreshold = 90)
        assertEquals(required, gate.assess())
    }

    @Test
    fun emptinessFailureNeedsBackup() = runTest {
        coEvery { ledger.isEmpty() } returns Result.failure(IllegalStateException())

        assertEquals(required, gate.assess())
    }

    @Test
    fun placesFailureNeedsBackup() = runTest {
        every { places.snapshot() } throws IllegalStateException()

        assertEquals(required, gate.assess())
    }

    @Test
    fun preferencesFailureNeedsBackup() = runTest {
        every { settings.financeSnapshot() } throws IllegalStateException()

        assertEquals(required, gate.assess())
    }
}
