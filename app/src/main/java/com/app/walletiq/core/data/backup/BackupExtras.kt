package com.app.walletiq.core.data.backup

import com.app.walletiq.core.domain.backup.BackupCounts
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

@Serializable
internal data class BackupMeta(
    val app: String = "WalletIQ",
    val appVersion: String,
    val kind: String,
    val exportedAt: String,
    val account: BackupAccount,
    val scope: String = "all",
    val counts: BackupCounts
)
