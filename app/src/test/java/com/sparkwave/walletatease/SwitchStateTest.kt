package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.domain.account.SafetyAssessment
import com.sparkwave.walletatease.feature.authentication.RescueStatus
import com.sparkwave.walletatease.feature.authentication.SwitchOrigin
import com.sparkwave.walletatease.feature.authentication.SwitchState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwitchStateTest {
    private val base = SwitchState(
        SwitchOrigin.SignIn,
        "sa•••@gmail.com",
        "jo•••@gmail.com",
        SafetyAssessment.BackupRequired(SafetyAssessment.BackupRequired.Reason.SyncUnavailable)
    )

    private val owner = base.copy(ownerVerified = true)

    @Test fun eraseNeedsVerifiedBackupAndExactWord() {
        assertFalse(owner.copy(confirmText = "ERASE").canErase)
        assertFalse(owner.copy(rescue = RescueStatus.Verified, confirmText = "erase").canErase)
        assertTrue(owner.copy(rescue = RescueStatus.Verified, confirmText = " ERASE ").canErase)
        assertFalse(owner.copy(rescue = RescueStatus.Failed, confirmText = "ERASE").canErase)
    }

    @Test fun nothingToLoseOrClearedSkipsBackup() {
        assertTrue(base.copy(assessment = SafetyAssessment.NothingToLose, confirmText = "ERASE").canErase)
        assertTrue(base.copy(cleared = true, ownerVerified = true, confirmText = "ERASE").canErase)
    }

    @Test fun ownerNotVerifiedByDefault() = assertFalse(base.ownerVerified)

    @Test fun rescueNeedsOwnerVerified() {
        assertFalse(base.canSaveRescue)
        assertTrue(owner.canSaveRescue)
    }

    @Test fun eraseNeedsOwnerVerifiedUnlessNothingToLose() {
        assertFalse(base.copy(rescue = RescueStatus.Verified, confirmText = "ERASE").canErase)
        assertFalse(base.copy(cleared = true, confirmText = "ERASE").canErase)
        assertTrue(base.copy(assessment = SafetyAssessment.NothingToLose, confirmText = "ERASE").canErase)
    }

    @Test fun settingsOriginContinuesNeverErases() {
        val s = base.copy(origin = SwitchOrigin.Settings, toHint = null, rescue = RescueStatus.Verified, confirmText = "ERASE")
        assertTrue(s.canContinue)
        assertFalse(s.canErase)
    }

    @Test fun cancelHiddenOnceWipeStarted() = assertFalse(base.copy(wipeStarted = true).canCancel)
}
