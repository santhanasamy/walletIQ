package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.data.backup.BackupBrand
import com.sparkwave.walletatease.core.data.backup.BackupFileName
import com.sparkwave.walletatease.core.data.backup.ExportScope
import com.sparkwave.walletatease.core.domain.backup.BackupKind
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class BackupFileNameTest {
    private val at = LocalDateTime.of(2026, 12, 25, 21, 24)

    @Test fun buildsSpecExample() = assertEquals("walletatease_rescue_santhana-k-4a49ac_all_20261225-2124_f10.json",
        BackupFileName.build(BackupKind.Rescue, BackupFileName.accountTag("santhana.k@gmail.com", "uid-1"), ExportScope.All, at, 10))

    @Test fun newFilesUseTheWalletAtEasePrefix() = listOf(BackupKind.Backup, BackupKind.Rescue).forEach {
        val name = BackupFileName.build(it, "account", ExportScope.All, at, 11)
        assertTrue(name, name.startsWith("${BackupBrand.FILE_PREFIX}_"))
        assertFalse(name, name.startsWith("${BackupBrand.LEGACY_FILE_PREFIX}_"))
    }

    @Test fun sanitisesPlusDotsAndUnicode() {
        assertEquals("santhana-k-wallet-4a49ac", BackupFileName.accountTag("Santhana.K+wallet@Gmail.com", "uid-1"))
        assertEquals("jos-4a49ac", BackupFileName.accountTag("josé.ñ@x.com", "uid-1"))
    }

    @Test fun cutsTo20AndTrimsTrailingDash() {
        assertEquals("averyveryverylongema-4a49ac", BackupFileName.accountTag("averyveryverylongemailaddress@x.com", "uid-1"))
        assertEquals("abcdefghijklmnopqrs-4a49ac", BackupFileName.accountTag("abcdefghijklmnopqrs.tuv@x.com", "uid-1"))
    }

    @Test fun fallsBackToAccountWhenLocalPartEmpty() {
        assertEquals("account-4a49ac", BackupFileName.accountTag("+++@x.com", "uid-1"))
        assertEquals("account-afaec2", BackupFileName.accountTag(null, "uid-2"))
        assertEquals("account", BackupFileName.accountTag(null, null))
    }

    @Test fun csvHasNoFormat() = assertEquals("walletatease_transactions_account-4a49ac_all_20261225-2124.csv",
        BackupFileName.build(BackupKind.Transactions, "account-4a49ac", ExportScope.All, at, null))

    @Test fun padsTimestamp() = assertTrue(BackupFileName.build(BackupKind.Backup, "account", ExportScope.All,
        LocalDateTime.of(2027, 1, 5, 7, 3), 10).contains("_20270105-0703_f10.json"))

    @Test fun outputIsFileSystemSafe() = listOf("Ünïcødé+tag@x.com", "a.b@c", "@x.com", "😀@x.com").forEach {
        assertTrue(Regex("^walletatease_[a-z]+_[a-z0-9-]+_[a-z0-9-]+_\\d{8}-\\d{4}_f\\d+\\.json$")
            .matches(BackupFileName.build(BackupKind.Backup, BackupFileName.accountTag(it, "uid-1"), ExportScope.All, at, 10)))
    }

    @Test(expected = IllegalArgumentException::class) fun csvRejectsFormat() {
        BackupFileName.build(BackupKind.Transactions, "account", ExportScope.All, at, 10)
    }

    @Test fun rangeCsvSpecExample() = assertEquals("walletatease_transactions_santhana-k-4a49ac_20260615-20261231_20261226-1152.csv",
        BackupFileName.build(BackupKind.Transactions, BackupFileName.accountTag("santhana.k@gmail.com", "uid-1"),
            ExportScope.Range(LocalDate.of(2026, 6, 15), LocalDate.of(2026, 12, 31)), LocalDateTime.of(2026, 12, 26, 11, 52), null))

    @Test fun rangeCsvIsFileSystemSafe() = assertTrue(Regex("^walletatease_transactions_[a-z0-9-]+_\\d{8}-\\d{8}_\\d{8}-\\d{4}\\.csv$")
        .matches(BackupFileName.build(BackupKind.Transactions, "account", ExportScope.Range(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 1)), at, null)))

    @Test(expected = IllegalArgumentException::class) fun backupRejectsRange() {
        BackupFileName.build(BackupKind.Backup, "account", ExportScope.Range(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2)), at, 11)
    }

    @Test(expected = IllegalArgumentException::class) fun rangeRejectsReversedDates() {
        ExportScope.Range(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 1))
    }
}
