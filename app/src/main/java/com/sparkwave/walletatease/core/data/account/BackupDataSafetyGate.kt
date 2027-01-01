package com.sparkwave.walletatease.core.data.account

import com.sparkwave.walletatease.core.data.SettingsRepository
import com.sparkwave.walletatease.core.domain.account.DataSafetyGate
import com.sparkwave.walletatease.core.domain.account.SafetyAssessment
import com.sparkwave.walletatease.core.domain.repository.LedgerRepository
import com.sparkwave.walletatease.feature.reminders.ReminderRepository
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

/**
 * Says [SafetyAssessment.NothingToLose] only when [LedgerRepository.isEmpty] is true (it checks the active
 * ledger only: live entries, recurring rules, budgets and custom categories), there are no places and
 * the finance preferences are still at their defaults. Anything else, or any failure while checking,
 * asks for a backup.
 */
internal class BackupDataSafetyGate @Inject constructor(
    private val ledger: LedgerRepository,
    private val places: ReminderRepository,
    private val settings: SettingsRepository
) : DataSafetyGate {
    override suspend fun assess(): SafetyAssessment {
        val required = SafetyAssessment.BackupRequired(SafetyAssessment.BackupRequired.Reason.SyncUnavailable)
        val untouched = try {
            ledger.isEmpty().getOrElse { return required } &&
                places.snapshot().isEmpty() &&
                settings.financeSnapshot() == SettingsRepository.DEFAULT_FINANCE
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            false
        }
        return if (untouched) SafetyAssessment.NothingToLose else required
    }
}
