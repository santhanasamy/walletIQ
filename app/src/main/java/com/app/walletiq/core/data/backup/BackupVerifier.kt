package com.app.walletiq.core.data.backup

import com.app.walletiq.core.domain.backup.BackupCounts
import com.app.walletiq.core.domain.backup.BackupFormat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal sealed interface VerifyResult {
    data object Ok : VerifyResult
    data object Unreadable : VerifyResult
    data class CountMismatch(val expected: BackupCounts, val actual: BackupCounts) : VerifyResult
}

internal object BackupVerifier {
    /** The single counting rule shared by the builder and the verifier. */
    fun countsOf(root: JsonObject): BackupCounts = BackupCounts(
        entries = root["entries"]?.jsonArray?.size ?: 0,
        rules = root["rules"]?.jsonArray?.size ?: 0,
        budgets = root["budgets"]?.jsonObject?.size ?: 0,
        categories = root["customCategories"]?.jsonArray?.size ?: 0
    )

    fun verify(raw: String, expected: BackupCounts): VerifyResult {
        val (actual, recorded) = runCatching {
            val root = Json.parseToJsonElement(raw).jsonObject
            if (root["format"]?.jsonPrimitive?.intOrNull != BackupFormat.CURRENT) return VerifyResult.Unreadable
            val meta = backupJson.decodeFromJsonElement(BackupMeta.serializer(), requireNotNull(root["meta"]))
            countsOf(root) to meta.counts
        }.getOrElse { return VerifyResult.Unreadable }
        return when {
            actual != expected -> VerifyResult.CountMismatch(expected, actual)
            recorded != expected -> VerifyResult.CountMismatch(expected, recorded)
            else -> VerifyResult.Ok
        }
    }
}
