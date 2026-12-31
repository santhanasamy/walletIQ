package com.sparkwave.walletatease.core.data.backup

import com.sparkwave.walletatease.BuildConfig
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.data.LedgerDocuments
import com.sparkwave.walletatease.core.data.SettingsRepository
import com.sparkwave.walletatease.core.data.repository.attempt
import com.sparkwave.walletatease.core.domain.account.AccountIdentity
import com.sparkwave.walletatease.core.domain.backup.BackupCounts
import com.sparkwave.walletatease.core.domain.backup.BackupFormat
import com.sparkwave.walletatease.core.domain.backup.BackupKind
import com.sparkwave.walletatease.core.domain.repository.LedgerRepository
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.feature.reminders.ReminderRepository
import java.time.Clock
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal data class BackupDocument(val json: String, val counts: BackupCounts)

internal sealed interface RescueOutcome {
    data class Verified(val counts: BackupCounts) : RescueOutcome
    data class Failed(val reason: UiText) : RescueOutcome
}

private val prettyJson = Json { prettyPrint = true }

/**
 * Builds, saves, verifies and restores JSON backups. The Room part comes from
 * [LedgerRepository.backup]; this class adds `preferences`, `places` and `meta` (format 10).
 */
internal class BackupService @Inject constructor(
    private val repository: LedgerRepository,
    private val documents: LedgerDocuments,
    private val settings: SettingsRepository,
    private val places: ReminderRepository,
    private val identity: AccountIdentity,
    private val errorReporter: com.sparkwave.walletatease.core.domain.account.ErrorReporter,
    private val clock: Clock,
    private val io: CoroutineDispatcher
) {
    fun fileName(kind: BackupKind, scope: ExportScope = ExportScope.All): String {
        val format = if (kind == BackupKind.Transactions) null else BackupFormat.CURRENT
        return BackupFileName.build(kind, identity.fileTag(), scope, LocalDateTime.now(clock), format)
    }

    suspend fun build(kind: BackupKind): Result<BackupDocument> {
        val room = repository.backup().getOrElse { return Result.failure(it) }
        return attempt(errorReporter) {
            withContext(io) {
                val root = Json.parseToJsonElement(room).jsonObject
                val counts = BackupVerifier.countsOf(root)
                val preferences = settings.financeSnapshot()
                val saved = places.snapshot().map { BackupPlace(it.name, it.category, it.latitude, it.longitude, it.home) }
                val meta = BackupMeta(
                    appVersion = BuildConfig.VERSION_NAME,
                    kind = kind.token,
                    exportedAt = OffsetDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS)
                        .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                    account = BackupAccount(identity.emailHint(), identity.uidHash6(), identity.provider()),
                    counts = counts
                )
                val document = JsonObject(root + mapOf(
                    "format" to JsonPrimitive(BackupFormat.CURRENT),
                    "preferences" to backupJson.encodeToJsonElement(BackupPreferences.serializer(), preferences),
                    "places" to backupJson.encodeToJsonElement(ListSerializer(BackupPlace.serializer()), saved),
                    "meta" to backupJson.encodeToJsonElement(BackupMeta.serializer(), meta)
                ))
                BackupDocument(prettyJson.encodeToString(JsonElement.serializer(), document), counts)
            }
        }
    }

    /** Builds, writes, reads back and verifies a backup. Every saved JSON backup goes through here. */
    suspend fun saveVerified(uri: String, kind: BackupKind): RescueOutcome {
        val document = build(kind).getOrElse { return failed(R.string.backup_rescue_error_build) }
        documents.write(uri, document.json, emptyList(), "").onFailure { return failed(R.string.ledger_error_write_file) }
        val raw = documents.read(uri).getOrElse { return failed(R.string.backup_rescue_error_reread) }
        return when (BackupVerifier.verify(raw, document.counts)) {
            VerifyResult.Ok -> RescueOutcome.Verified(document.counts)
            VerifyResult.Unreadable -> failed(R.string.backup_rescue_error_reread)
            is VerifyResult.CountMismatch -> failed(R.string.backup_rescue_error_mismatch)
        }
    }

    /**
     * Restores formats 1 to [BackupFormat.CURRENT]. Everything is parsed before the first write, and the
     * preferences and places are only replaced after the Room restore succeeds. Format 9 or older leaves them as they are.
     */
    suspend fun restore(raw: String): Result<Unit> {
        val parsed = attempt(errorReporter) {
            withContext(io) {
                val root = Json.parseToJsonElement(raw).jsonObject
                val format = requireNotNull(root["format"]).jsonPrimitive.int
                require(BackupFormat.isSupported(format)) { "Unsupported backup" }
                if (format < 10) null to null
                else root["preferences"]?.let { backupJson.decodeFromJsonElement(BackupPreferences.serializer(), it) } to
                    root["places"]?.let { backupJson.decodeFromJsonElement(ListSerializer(BackupPlace.serializer()), it) }
            }
        }.getOrElse { return Result.failure(it) }
        repository.restore(raw).onFailure { return Result.failure(it) }
        val (preferences, saved) = parsed
        return attempt(errorReporter) {
            withContext(io) {
                preferences?.let(settings::restoreFinance)
                saved?.let(places::replaceAll)
            }
            Unit
        }
    }

    /** The owner shown in the restore dialog, only when the file clearly belongs to another account. */
    suspend fun foreignOwner(raw: String): String? = withContext(io) {
        runCatching {
            val meta = Json.parseToJsonElement(raw).jsonObject["meta"] ?: return@runCatching null
            val account = backupJson.decodeFromJsonElement(BackupMeta.serializer(), meta).account
            val mine = identity.uidHash6()
            if (account.uidHash6 != null && mine != null && account.uidHash6 != mine) account.emailHint ?: account.uidHash6 else null
        }.getOrNull()
    }

    private fun failed(id: Int) = RescueOutcome.Failed(UiText.Res(id))
}
