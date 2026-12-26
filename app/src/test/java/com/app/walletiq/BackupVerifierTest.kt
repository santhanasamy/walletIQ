package com.app.walletiq

import com.app.walletiq.core.data.backup.BackupVerifier
import com.app.walletiq.core.data.backup.VerifyResult
import com.app.walletiq.core.domain.backup.BackupCounts
import com.app.walletiq.core.domain.backup.BackupFormat
import org.junit.Assert.*
import org.junit.Test

class BackupVerifierTest {
    @Test fun matchingFileIsOk() = assertEquals(VerifyResult.Ok, BackupVerifier.verify(TEN, BackupCounts(2, 1, 1, 1)))

    @Test fun truncatedFileIsUnreadable() =
        assertEquals(VerifyResult.Unreadable, BackupVerifier.verify(TEN.dropLast(40), BackupCounts(2, 1, 1, 1)))

    @Test fun countMismatchFails() = assertEquals(
        VerifyResult.CountMismatch(BackupCounts(3, 1, 1, 1), BackupCounts(2, 1, 1, 1)),
        BackupVerifier.verify(TEN, BackupCounts(3, 1, 1, 1))
    )

    @Test fun tamperedMetaFails() = assertTrue(
        BackupVerifier.verify(TEN.replace("\"entries\": 2", "\"entries\": 5"), BackupCounts(2, 1, 1, 1)) is VerifyResult.CountMismatch
    )

    @Test fun olderFormatIsUnreadableForRescue() = assertEquals(
        VerifyResult.Unreadable,
        BackupVerifier.verify(TEN.replace("\"format\": 10", "\"format\": 9"), BackupCounts(2, 1, 1, 1))
    )

    @Test fun formatRange() {
        assertTrue(BackupFormat.isSupported(1))
        assertTrue(BackupFormat.isSupported(10))
        assertFalse(BackupFormat.isSupported(11))
        assertFalse(BackupFormat.isSupported(0))
    }

    private companion object {
        val TEN = """
            {
                "format": 10,
                "deletedCategories": [],
                "hiddenCategories": [],
                "customCategories": [
                    { "name": "Pets", "icon": "🐶" }
                ],
                "categoryIcons": [],
                "entries": [
                    { "id": 1, "cents": 105, "category": "Food", "note": "", "date": "2026-12-01", "income": false, "description": "Lunch" },
                    { "id": 2, "cents": 990, "category": "Pets", "note": "", "date": "2026-12-02", "income": false, "description": "Food" }
                ],
                "budgets": { "Food": 50000 },
                "rules": [
                    { "id": 1, "cents": 35000, "category": "Housing", "note": "rent", "start": "2026-12-01", "frequency": "Monthly", "active": true, "endDate": "", "income": false, "effectiveOn": "2026-12-01" }
                ],
                "occurrences": [],
                "preferences": { "currency": "EUR", "greetingName": "", "defaultCategory": "", "budgetThreshold": 80, "categoryColors": {}, "categoryOrder": [] },
                "places": [],
                "meta": {
                    "app": "WalletIQ",
                    "appVersion": "1.3-dev",
                    "kind": "rescue",
                    "exportedAt": "2026-12-25T21:24:05-05:00",
                    "account": { "emailHint": "sa•••@gmail.com", "uidHash6": "4a49ac", "provider": "google" },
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
