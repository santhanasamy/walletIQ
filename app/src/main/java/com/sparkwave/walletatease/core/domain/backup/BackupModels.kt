package com.sparkwave.walletatease.core.domain.backup

import kotlinx.serialization.Serializable

internal enum class BackupKind(val token: String, val extension: String) {
    Backup("backup", "json"),
    Rescue("rescue", "json"),
    Transactions("transactions", "csv")
}

/** Item counts of a backup. `categories` means custom categories. */
@Serializable
internal data class BackupCounts(val entries: Int, val rules: Int, val budgets: Int, val categories: Int)

internal object BackupFormat {
    const val CURRENT = 11
    val SUPPORTED = 1..CURRENT
    fun isSupported(format: Int) = format in SUPPORTED
}
