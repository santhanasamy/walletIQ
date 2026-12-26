package com.app.walletiq

import com.app.walletiq.core.data.backup.BackupFileName
import com.app.walletiq.core.domain.backup.BackupKind
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class BackupFileNameTest {
    private val at = LocalDateTime.of(2026, 12, 25, 21, 24)

    @Test fun buildsSpecExample() = assertEquals("walletiq_rescue_santhana-k-4a49ac_all_20261225-2124_f10.json",
        BackupFileName.build(BackupKind.Rescue, BackupFileName.accountTag("santhana.k@gmail.com", "uid-1"), "all", at, 10))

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

    @Test fun csvHasNoFormat() = assertEquals("walletiq_transactions_account-4a49ac_all_20261225-2124.csv",
        BackupFileName.build(BackupKind.Transactions, "account-4a49ac", "all", at, null))

    @Test fun padsTimestamp() = assertTrue(BackupFileName.build(BackupKind.Backup, "account", "all",
        LocalDateTime.of(2027, 1, 5, 7, 3), 10).contains("_20270105-0703_f10.json"))

    @Test fun outputIsFileSystemSafe() = listOf("Ünïcødé+tag@x.com", "a.b@c", "@x.com", "😀@x.com").forEach {
        assertTrue(Regex("^walletiq_[a-z]+_[a-z0-9-]+_[a-z0-9-]+_\\d{8}-\\d{4}_f\\d+\\.json$")
            .matches(BackupFileName.build(BackupKind.Backup, BackupFileName.accountTag(it, "uid-1"), "all", at, 10)))
    }

    @Test(expected = IllegalArgumentException::class) fun csvRejectsFormat() {
        BackupFileName.build(BackupKind.Transactions, "account", "all", at, 10)
    }
}
