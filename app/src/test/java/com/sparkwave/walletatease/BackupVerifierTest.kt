package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.data.backup.BackupBrand
import com.sparkwave.walletatease.core.data.backup.BackupVerifier
import com.sparkwave.walletatease.core.data.backup.VerifyResult
import com.sparkwave.walletatease.core.domain.backup.BackupCounts
import com.sparkwave.walletatease.core.domain.backup.BackupFormat
import org.junit.Assert.*
import org.junit.Test

class BackupVerifierTest {
    @Test fun matchingFileIsOk() = assertEquals(VerifyResult.Ok, BackupVerifier.verify(ELEVEN, BackupCounts(2, 1, 1, 1)))

    @Test fun truncatedFileIsUnreadable() =
        assertEquals(VerifyResult.Unreadable, BackupVerifier.verify(ELEVEN.dropLast(40), BackupCounts(2, 1, 1, 1)))

    @Test fun countMismatchFails() = assertEquals(
        VerifyResult.CountMismatch(BackupCounts(3, 1, 1, 1), BackupCounts(2, 1, 1, 1)),
        BackupVerifier.verify(ELEVEN, BackupCounts(3, 1, 1, 1))
    )

    @Test fun tamperedMetaFails() = assertTrue(
        BackupVerifier.verify(ELEVEN.replace("\"entries\": 2", "\"entries\": 5"), BackupCounts(2, 1, 1, 1)) is VerifyResult.CountMismatch
    )

    @Test fun legacyAppNameIsOk() {
        assertTrue(ELEVEN.contains("\"app\": \"${BackupBrand.LEGACY_APP_NAME}\""))
        assertEquals(VerifyResult.Ok, BackupVerifier.verify(ELEVEN, BackupCounts(2, 1, 1, 1)))
    }

    @Test fun newAppNameIsOk() = assertEquals(
        VerifyResult.Ok,
        BackupVerifier.verify(ELEVEN.replace("\"WalletIQ\"", "\"${BackupBrand.APP_NAME}\""), BackupCounts(2, 1, 1, 1))
    )

    @Test fun missingAppNameIsOk() = assertEquals(
        VerifyResult.Ok,
        BackupVerifier.verify(ELEVEN.replace("\"app\": \"WalletIQ\",", ""), BackupCounts(2, 1, 1, 1))
    )

    @Test fun olderFormatIsUnreadableForRescue() = assertEquals(
        VerifyResult.Unreadable,
        BackupVerifier.verify(ELEVEN.replace("\"format\": 11", "\"format\": 10"), BackupCounts(2, 1, 1, 1))
    )

    @Test fun formatRange() {
        assertTrue(BackupFormat.isSupported(1))
        assertTrue(BackupFormat.isSupported(10))
        assertTrue(BackupFormat.isSupported(11))
        assertFalse(BackupFormat.isSupported(12))
        assertFalse(BackupFormat.isSupported(0))
    }

    private companion object {
        val ELEVEN = """
            {
                "format": 11,
                "ledger": {"id": "test-ledger", "type": "PERSONAL", "name": "Personal", "emoji": "💰", "currency": "USD"},
                "categories": [
                    {"id": "b:food", "name": "Food", "icon": "🍔", "parentId": null, "hidden": false, "deleted": false, "builtinKey": "food"},
                    {"id": "uuid-1", "name": "Pets", "icon": "🐶", "parentId": null, "hidden": false, "deleted": false, "builtinKey": null}
                ],
                "entries": [
                    {"id": "e1", "cents": 105, "categoryId": "b:food", "note": "lunch", "description": "", "date": "2026-12-01", "income": false, "recurringId": null, "occurrenceDate": null},
                    {"id": "e2", "cents": 990, "categoryId": "uuid-1", "note": "food", "description": "", "date": "2026-12-02", "income": false, "recurringId": null, "occurrenceDate": null}
                ],
                "budgets": [
                    {"categoryId": "b:food", "cents": 50000}
                ],
                "rules": [
                    {"id": "r1", "cents": 35000, "categoryId": "b:food", "note": "rent", "start": "2026-12-01", "frequency": "Monthly", "active": true, "endDate": null, "income": false, "effectiveOn": "2026-12-01"}
                ],
                "preferences": {"currency": "EUR", "greetingName": "", "defaultCategory": "", "budgetThreshold": 80, "categoryColors": {}, "categoryOrder": []},
                "places": [],
                "meta": {
                    "app": "WalletIQ",
                    "appVersion": "1.3-dev",
                    "kind": "rescue",
                    "exportedAt": "2026-12-25T21:24:05-05:00",
                    "account": {"emailHint": "sa•••@gmail.com", "uidHash6": "4a49ac", "provider": "google"},
                    "scope": "all",
                    "counts": {
                        "entries": 2,
                        "rules": 1,
                        "budgets": 1,
                        "categories": 1
                    }
                }
            }
        """.trimIndent()
    }
}
