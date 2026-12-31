package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.data.ActiveLedgerStore
import com.sparkwave.walletatease.core.data.account.BackupDataSafetyGate
import com.sparkwave.walletatease.core.data.account.SyncDataSafetyGate
import com.sparkwave.walletatease.core.domain.account.SafetyAssessment
import com.sparkwave.walletatease.core.sync.SyncController
import com.sparkwave.walletatease.core.sync.SyncEngine
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests for [SyncDataSafetyGate]: mapping sync errors to safety assessment reasons.
 */
class SyncDataSafetyGateTest {
    private val syncController: SyncController = mockk()
    private val syncEngine: SyncEngine = mockk()
    private val activeLedgerStore: ActiveLedgerStore = mockk()
    private val backupGate: BackupDataSafetyGate = mockk()

    @Test
    fun notSignedInMapsToAccountUnavailable() = runTest {
        every { syncController.isEnabled } returns true
        coEvery { syncController.syncNow() } returns Result.failure(Exception("Not signed in"))

        val gate = SyncDataSafetyGate(syncController, syncEngine, activeLedgerStore, backupGate)

        assertEquals(
            SafetyAssessment.BackupRequired(SafetyAssessment.BackupRequired.Reason.AccountUnavailable),
            gate.assess()
        )
    }
}
