package com.sparkwave.walletatease.core.data.backup

import com.sparkwave.walletatease.core.domain.backup.BackupCounts
import com.sparkwave.walletatease.core.domain.backup.BackupFormat
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonArray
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
    fun countsOf(root: JsonObject): BackupCounts {
        // Count by shape, so format 11 (budgets array + categories with builtinKey) and
        // formats 1-10 (budgets object + customCategories) are both counted correctly.
        val categories = when (val custom = root["customCategories"]) {
            is JsonArray -> custom.size
            else -> (root["categories"] as? JsonArray)?.count { cat ->
                val key = (cat as? JsonObject)?.get("builtinKey")
                key == null || key is JsonNull || (key as? JsonPrimitive)?.content.isNullOrBlank()
            } ?: 0
        }
        val budgets = when (val b = root["budgets"]) {
            is JsonArray -> b.size
            is JsonObject -> b.size
            else -> 0
        }
        return BackupCounts(
            entries = (root["entries"] as? JsonArray)?.size ?: 0,
            rules = (root["rules"] as? JsonArray)?.size ?: 0,
            budgets = budgets,
            categories = categories
        )
    }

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
