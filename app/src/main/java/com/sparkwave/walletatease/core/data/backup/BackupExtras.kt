package com.sparkwave.walletatease.core.data.backup

import com.sparkwave.walletatease.core.domain.backup.BackupCounts
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal val backupJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** The `finance_preferences` values carried by a format 10 backup. `biometrics` is a device choice and is left out. */
@Serializable
internal data class BackupPreferences(
    val currency: String,
    val greetingName: String,
    val defaultCategory: String,
    val budgetThreshold: Int,
    val categoryColors: Map<String, Int>,
    val categoryOrder: List<String>
)

@Serializable
internal data class BackupPlace(val name: String, val category: String, val lat: Double, val lon: Double, val home: Boolean)

@Serializable
internal data class BackupAccount(val emailHint: String?, val uidHash6: String?, val provider: String?)

/**
 * The app name written to new backups (`meta.app`) and the prefix of new export file names.
 * Restore and verify check neither one, so backups made before the rename (`meta.app = "WalletIQ"`,
 * file names starting `walletiq_`) and backups without `meta.app` still restore and verify.
 */
internal object BackupBrand {
    const val APP_NAME = "Wallet@Ease"
    const val FILE_PREFIX = "walletatease"

    /** Written by versions before the rename; accepted, never written again. */
    const val LEGACY_APP_NAME = "WalletIQ"
    const val LEGACY_FILE_PREFIX = "walletiq"
}

@Serializable
internal data class BackupMeta(
    val app: String = BackupBrand.APP_NAME,
    val appVersion: String,
    val kind: String,
    val exportedAt: String,
    val account: BackupAccount,
    val scope: String = "all",
    val counts: BackupCounts
)
