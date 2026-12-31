package com.sparkwave.walletatease.core.data.account

import com.sparkwave.walletatease.core.data.ActiveLedgerStore
import com.sparkwave.walletatease.core.domain.account.DataSafetyGate
import com.sparkwave.walletatease.core.domain.account.SafetyAssessment
import com.sparkwave.walletatease.core.sync.SyncController
import com.sparkwave.walletatease.core.sync.SyncEngine
import javax.inject.Inject

/**
 * Phase 6: Sync-based data safety gate for account switching.
 * Data is safe when sync is on and dirtyCount == 0 after a forced syncNow.
 * Falls back to BackupDataSafetyGate when sync is unavailable.
 */
internal class SyncDataSafetyGate @Inject constructor(
    private val syncController: SyncController,
    private val syncEngine: SyncEngine,
    private val activeLedgerStore: ActiveLedgerStore,
    private val backupGate: BackupDataSafetyGate
) : DataSafetyGate {

    override suspend fun assess(): SafetyAssessment {
        // If sync is off, fall back to backup gate
        if (!syncController.isEnabled) {
            return backupGate.assess()
        }

        // Try to sync now (Finding 11: syncNow already syncs all ledgers)
        val syncResult = syncController.syncNow()

        // Finding 13: Use typed exceptions instead of string matching
        if (syncResult.isFailure) {
            val error = syncResult.exceptionOrNull()
            return when {
                // Another account is signed in: sync refused to touch this data, so back it up.
                error is com.sparkwave.walletatease.core.sync.AccountMismatchException -> {
                    SafetyAssessment.BackupRequired(SafetyAssessment.BackupRequired.Reason.AccountUnavailable)
                }
                error?.message?.contains("Network unavailable") == true ||
                error?.message?.contains("offline") == true -> {
                    SafetyAssessment.BackupRequired(SafetyAssessment.BackupRequired.Reason.Offline)
                }
                error?.message?.contains("Session expired") == true ||
                error?.message?.contains("Sign in") == true ||
                error?.message == "Not signed in" -> {
                    SafetyAssessment.BackupRequired(SafetyAssessment.BackupRequired.Reason.AccountUnavailable)
                }
                else -> {
                    SafetyAssessment.BackupRequired(SafetyAssessment.BackupRequired.Reason.SyncUnavailable)
                }
            }
        }

        // Finding 11: Check dirty count across ALL ledgers (not just active one)
        val totalDirtyCount = getTotalDirtyCount()
        return if (totalDirtyCount == 0) {
            SafetyAssessment.Safe
        } else {
            SafetyAssessment.SyncRequired(totalDirtyCount)
        }
    }

    /**
     * Finding 11: Get total dirty count across all ledgers.
     */
    private fun getTotalDirtyCount(): Int {
        val db = syncEngine.database.openHelper.readableDatabase
        var total = 0
        db.query("SELECT id FROM ledgers WHERE deleted = 0", emptyArray()).use { cursor ->
            while (cursor.moveToNext()) {
                val ledgerId = cursor.getString(0)
                total += syncEngine.dirtyCount(ledgerId)
            }
        }
        return total
    }
}
