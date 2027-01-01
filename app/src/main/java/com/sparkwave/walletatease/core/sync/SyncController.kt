package com.sparkwave.walletatease.core.sync

import android.content.Context
import android.content.SharedPreferences
import androidx.work.*
import com.sparkwave.walletatease.core.data.ActiveLedgerStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import android.util.Log
import java.util.concurrent.TimeUnit

/**
 * Domain-layer sync controller.
 * Manages sync enable/disable, status, and manual sync triggering.
 */
@Singleton
internal class SyncController @Inject constructor(
    @ApplicationContext private val context: Context,
    internal val engine: SyncEngine,
    private val activeLedgerStore: ActiveLedgerStore,
    private val authenticator: com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator,
    private val ledgerOwnership: com.sparkwave.walletatease.core.data.LedgerOwnership,
    private val database: com.sparkwave.walletatease.core.data.database.ExpenseDatabase,
    private val ledgerStore: com.sparkwave.walletatease.core.data.database.LedgerStore,
    private val binding: com.sparkwave.walletatease.core.data.AccountBindingStore,
    private val realtimeCoordinatorProvider: dagger.Lazy<RealtimeSyncCoordinator>,
    private val quarantine: com.sparkwave.walletatease.core.sync.quarantine.SyncQuarantineStore
) {
    private val prefs: SharedPreferences = context.getSharedPreferences("sync_prefs", Context.MODE_PRIVATE)
    private val syncMutex = kotlinx.coroutines.sync.Mutex()

    private val _syncState = MutableStateFlow(SyncStatus.State.IDLE)
    private val _lastError = MutableStateFlow<String?>(null)
    private val _mergeChoice = MutableStateFlow<MergeChoice?>(null)

    /**
     * First-time sync merge choice when both device and cloud have data.
     * UI should observe this and present the choice to the user.
     */
    val mergeChoice: StateFlow<MergeChoice?> = _mergeChoice.asStateFlow()

    companion object {
        private const val PREF_SYNC_ENABLED = "sync_enabled"
        private const val WORK_TAG_PERIODIC = "sync_periodic"
        private const val WORK_TAG_EXPEDITED = "sync_expedited"
    }

    /**
     * Whether sync is enabled globally.
     */
    var isEnabled: Boolean
        get() = prefs.getBoolean(PREF_SYNC_ENABLED, false)
        private set(value) {
            prefs.edit().putBoolean(PREF_SYNC_ENABLED, value).apply()
            if (value) {
                schedulePeriodicSync()
            } else {
                cancelPeriodicSync()
            }
            // Notify realtime coordinator of sync enabled/disabled
            realtimeCoordinatorProvider.get().onSyncEnabledChanged()
        }

    /**
     * Observable sync status for the active ledger.
     * Quarantined rows (all ledgers) turn an idle state into ATTENTION, and an emptied quarantine
     * (Retry, Discard) turns ATTENTION back to IDLE without waiting for the next sync.
     */
    val status: Flow<SyncStatus> = combine(
        _syncState,
        _lastError,
        activeLedgerStore.activeLedgerId,
        quarantine.observeCount()
    ) { rawState, error, ledgerId, quarantinedCount ->
        val state = when {
            rawState == SyncStatus.State.IDLE && quarantinedCount > 0 -> SyncStatus.State.ATTENTION
            rawState == SyncStatus.State.ATTENTION && quarantinedCount == 0 -> SyncStatus.State.IDLE
            else -> rawState
        }

        val dirtyCount = if (ledgerId.isNotEmpty()) {
            engine.dirtyCount(ledgerId)
        } else {
            0
        }

        val lastSyncAt: Long? = if (ledgerId.isNotEmpty()) {
            readLastSuccessAt(ledgerId)
        } else {
            null
        }

        SyncStatus(
            enabled = isEnabled,
            state = state,
            lastSyncAt = lastSyncAt,
            dirtyCount = dirtyCount,
            error = error,
            quarantinedCount = quarantinedCount,
            personalLastSyncAt = readPersonalLastSuccessAt()
        )
    }.flowOn(Dispatchers.IO)

    /** The Personal ledger's last successful sync, found by type: its id is not known in a passcode session. */
    private fun readPersonalLastSuccessAt(): Long? {
        val db = database.openHelper.readableDatabase
        return db.query(
            "SELECT MAX(s.last_success_at) FROM sync_state s JOIN ledgers l ON l.id = s.ledger_id " +
                "WHERE l.type = 'PERSONAL' AND l.deleted = 0",
            emptyArray()
        ).use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) {
                cursor.getLong(0).takeIf { it > 0 }
            } else {
                null
            }
        }
    }

    private fun readLastSuccessAt(ledgerId: String): Long? {
        val db = database.openHelper.readableDatabase
        return db.query(
            "SELECT MAX(last_success_at) FROM sync_state WHERE ledger_id = ?",
            arrayOf(ledgerId)
        ).use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) {
                cursor.getLong(0).takeIf { it > 0 }
            } else {
                null
            }
        }
    }

    /**
     * Enable sync and perform first upload.
     * Checks for first-time sync conflicts and may require user decision via mergeChoice.
     * @return Result with error message if failed
     */
    suspend fun enable(): Result<Unit> = withContext(Dispatchers.IO) { enableOnIo() }

    private suspend fun enableOnIo(): Result<Unit> {
        if (isEnabled) return Result.success(Unit)

        // Check that user is signed in
        val uid = authenticator.currentUid()
        if (uid == null) {
            return Result.failure(Exception("Not signed in"))
        }

        // Adopt personal ledger before enabling sync
        ledgerOwnership.adopt(uid)

        // Finding 11: Get actual personal ledger id after adopt (don't assume it's uid)
        val ledgerId = getPersonalLedgerId(uid) ?: claimPersonalLedger(uid)
            ?: return Result.failure(Exception("Personal ledger not found"))
        val deviceHasData = checkDeviceHasData(ledgerId)
        val cloudHasData = checkCloudHasData(ledgerId)

        if (deviceHasData && cloudHasData) {
            // Both have data - require user decision
            _mergeChoice.value = MergeChoice(ledgerId, deviceHasData, cloudHasData)
            return Result.success(Unit)  // Don't enable yet, wait for user decision
        }

        // No conflict - enable and sync
        isEnabled = true
        return syncNow()
    }

    /**
     * User decided how to handle first-time sync conflict.
     * Call this after the user makes a choice from mergeChoice.
     */
    suspend fun resolveMergeConflict(decision: MergeDecision): Result<Unit> =
        withContext(Dispatchers.IO) { resolveOnIo(decision) }

    private suspend fun resolveOnIo(decision: MergeDecision): Result<Unit> {
        val choice = _mergeChoice.value ?: return Result.failure(Exception("No merge conflict pending"))
        _mergeChoice.value = null

        return when (decision) {
            MergeDecision.USE_CLOUD -> {
                // Clear local data and pull from cloud
                clearLocalData(choice.ledgerId)
                isEnabled = true
                syncNow()
            }
            MergeDecision.MERGE_BOTH -> {
                // Enable and perform merge during sync
                isEnabled = true
                performMergeSync(choice.ledgerId)
            }
        }
    }

    private fun checkDeviceHasData(ledgerId: String): Boolean {
        val db = database.openHelper.readableDatabase
        // Check if any entries, categories, or budgets exist for this ledger
        db.query(
            "SELECT COUNT(*) FROM entries WHERE ledger_id = ? AND deleted = 0 LIMIT 1",
            arrayOf(ledgerId)
        ).use { cursor ->
            if (cursor.moveToFirst() && cursor.getInt(0) > 0) return true
        }
        db.query(
            "SELECT COUNT(*) FROM categories WHERE ledger_id = ? AND deleted = 0 AND builtin_key IS NULL LIMIT 1",
            arrayOf(ledgerId)
        ).use { cursor ->
            if (cursor.moveToFirst() && cursor.getInt(0) > 0) return true
        }
        return false
    }

    private suspend fun checkCloudHasData(ledgerId: String): Boolean {
        return try {
            val ledgers = engine.getRemoteLedgers()
            val remoteLedger = ledgers.find { it.id == ledgerId }
            if (remoteLedger == null) return false

            // Pull one record from each collection to check if cloud has data
            for (collection in listOf("entries", "categories", "budgets")) {
                val page = engine.pullCollection(ledgerId, collection, null)
                if (page.records.any { !it.deleted }) {
                    return true
                }
            }
            false
        } catch (e: Exception) {
            false  // Assume no cloud data on error
        }
    }

    private fun clearLocalData(ledgerId: String) {
        val db = database.openHelper.writableDatabase
        database.runInTransaction {
            db.execSQL("DELETE FROM entries WHERE ledger_id = ?", arrayOf(ledgerId))
            db.execSQL("DELETE FROM categories WHERE ledger_id = ? AND builtin_key IS NULL", arrayOf(ledgerId))
            db.execSQL("DELETE FROM recurring WHERE ledger_id = ?", arrayOf(ledgerId))
            db.execSQL("DELETE FROM budgets WHERE ledger_id = ?", arrayOf(ledgerId))
            db.execSQL("DELETE FROM ledger_members WHERE ledger_id = ?", arrayOf(ledgerId))
            db.execSQL("DELETE FROM sync_state WHERE ledger_id = ?", arrayOf(ledgerId))
            db.execSQL("DELETE FROM sync_quarantine WHERE ledger_id = ?", arrayOf(ledgerId))

            // Finding 10: Mark kept built-ins and ledger row clean so cloud wins
            db.execSQL("""
                UPDATE categories
                SET dirty = 0, updated_at = 0, local_rev = 0
                WHERE ledger_id = ? AND builtin_key IS NOT NULL
            """.trimIndent(), arrayOf(ledgerId))

            db.execSQL("""
                UPDATE ledgers
                SET dirty = 0, updated_at = 0, local_rev = 0
                WHERE id = ?
            """.trimIndent(), arrayOf(ledgerId))
        }
    }

    private suspend fun performMergeSync(ledgerId: String): Result<Unit> {
        // Pull from cloud and merge with local data
        // The merge logic is handled by the SyncTable apply methods
        // which already implement union by id and category name collision handling
        return syncNow()
    }

    /**
     * Disable sync and cancel all background jobs.
     */
    fun disable() {
        isEnabled = false
    }

    /**
     * Finding 11: Manually trigger sync now for ALL ledgers (expedited).
     * Serialized across all callers with syncMutex.
     */
    suspend fun syncNow(): Result<Unit> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            if (!isEnabled) {
                return@withContext Result.failure(Exception("Sync is disabled"))
            }

            // Check that user is signed in
            if (authenticator.currentUid() == null) {
                return@withContext Result.failure(Exception("Not signed in"))
            }

            // The local data belongs to the bound account. While a different account is signed in
            // (SwitchAccount, before the wipe) or a wipe is pending, syncing would run that account's
            // membership checks and discovery against this data: never push, pull, delete or seed then.
            if (!signedInAsBoundAccount()) {
                return@withContext Result.failure(AccountMismatchException())
            }

            _syncState.value = SyncStatus.State.SYNCING

            return@withContext try {
            // Seed ledgers this device doesn't know yet, so the loop below pulls them too.
            discoverRemoteLedgers()

            // Finding 11: Get all local ledger IDs (personal + shared + trips)
            val ledgerIds = getAllLedgerIds()
            if (ledgerIds.isEmpty()) {
                _syncState.value = SyncStatus.State.IDLE
                return@withContext Result.success(Unit)
            }

            var anyErrors = false
            var errorMessage: String? = null
            var removedLedgerId: String? = null

            // Sync each ledger
            val uid = authenticator.currentUid()
            for (ledgerId in ledgerIds) {
                when (val result = engine.syncLedger(ledgerId, uid)) {
                    is SyncResult.Success -> {
                        // Continue to next ledger
                    }
                    is SyncResult.Error -> {
                        anyErrors = true
                        errorMessage = result.message
                    }
                    is SyncResult.RemovedWithUnsyncedChanges -> {
                        // Not an error: the ledger stays and its unsynced rows wait in the quarantine.
                        Log.i("WalletAtEase", "Removed from a ledger with ${result.unsynced} unsynced change(s)")
                    }
                    is SyncResult.RemovedFromLedger -> {
                        removedLedgerId = result.ledgerId
                        // If active ledger was removed, select personal ledger
                        if (removedLedgerId == activeLedgerStore.activeLedgerId.value) {
                            selectPersonalLedger()
                        }
                    }
                    is SyncResult.SessionExpired -> {
                        _syncState.value = SyncStatus.State.ERROR
                        _lastError.value = "Sign in again to sync"
                        return@withContext Result.failure(Exception("Session expired"))
                    }
                    is SyncResult.NetworkUnavailable -> {
                        _syncState.value = SyncStatus.State.OFFLINE
                        _lastError.value = "Network unavailable"
                        return@withContext Result.failure(Exception("Network unavailable"))
                    }
                }
            }

            if (removedLedgerId != null) {
                _syncState.value = SyncStatus.State.ERROR
                _lastError.value = "You were removed from a ledger"
                return@withContext Result.failure(Exception("Removed from ledger"))
            }

            if (anyErrors) {
                _syncState.value = SyncStatus.State.ERROR
                _lastError.value = errorMessage
                return@withContext Result.failure(Exception(errorMessage ?: "Sync error"))
            }

                // Nothing failed; rows the cloud rejected still need the user's attention.
                _syncState.value = if (quarantine.count() > 0) SyncStatus.State.ATTENTION else SyncStatus.State.IDLE
                _lastError.value = null
                Result.success(Unit)
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                _syncState.value = SyncStatus.State.ERROR
                _lastError.value = e.message
                Result.failure(e)
            }
        }
    }

    /**
     * Retry (Couldn't sync list): releases the matching quarantine entries (one row, one ledger, or
     * all when every filter is null) and runs [syncNow], so the rows are pushed again.
     * Retrying the ledger row releases every entry of that ledger: its child rows were most likely
     * denied because the ledger doc was missing, and the ledger doc is pushed first.
     * The release waits for a running sync, so it never races that sync's push.
     * @return the result of the local step: a failure if the release throws (no sync runs then),
     *   else success. The follow-up [syncNow] reports its own outcome through the sync status.
     */
    suspend fun retryQuarantined(ledgerId: String? = null, collection: String? = null, rowId: String? = null): Result<Unit> {
        val released = localQuarantineStep {
            if (collection == "ledgers" && ledgerId != null) {
                quarantine.release(ledgerId = ledgerId)
            } else {
                quarantine.release(ledgerId, collection, rowId)
            }
        }
        if (released.isSuccess) syncNow()
        return released
    }

    /**
     * Discard (Couldn't sync list): discards the matching quarantined rows of [ledgerId] through
     * [SyncEngine.discard], then runs [syncNow] so the pull restores the cloud copies. With
     * [collection] and [rowId] both null it discards every entry of the ledger ("Discard all").
     * The discard waits for a running sync, so that sync can't move the reset pull cursor forward again.
     * @return the result of the local step: a failure if the discard throws (no sync runs then),
     *   else success. The follow-up [syncNow] reports its own outcome (for example "You were removed
     *   from a ledger" after Discard all on a REMOVED ledger) through the sync status.
     */
    suspend fun discardQuarantined(ledgerId: String, collection: String? = null, rowId: String? = null): Result<Unit> {
        val discarded = localQuarantineStep {
            quarantine.entries(ledgerId)
                .filter { (collection == null || it.collection == collection) && (rowId == null || it.rowId == rowId) }
                .forEach { engine.discard(it.ledgerId, it.collection, it.rowId) }
        }
        if (discarded.isSuccess) syncNow()
        return discarded
    }

    /**
     * Runs the local part of Retry or Discard on IO under [syncMutex]. A throw (database error) becomes
     * a failure instead of escaping to the caller; `withLock` releases the mutex either way.
     */
    private suspend fun localQuarantineStep(step: () -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            try {
                step()
                Result.success(Unit)
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (e: Exception) {
                Log.w("SyncController", "Quarantine action failed", e)
                Result.failure(e)
            }
        }
    }

    private fun signedInAsBoundAccount(): Boolean {
        val uid = authenticator.currentUid() ?: return false
        return !binding.wipePending() && binding.matches(uid)
    }

    /**
     * Seeds remote shared/trip ledgers missing locally. Seeded rows are clean (dirty = 0) with
     * updated_at = 0, so the pull that follows overwrites them and nothing is pushed for them.
     * A failed membership query is logged and skipped: the local ledgers still sync.
     */
    private suspend fun discoverRemoteLedgers() {
        if (authenticator.currentUid() == null) return
        try {
            val seeded = engine.discoverRemoteLedgers { remote ->
                ledgerStore.ensureLedgerSeeded(
                    ledgerId = remote.id,
                    type = remote.type,
                    name = remote.name,
                    ownerUid = remote.ownerUid,
                    dirty = 0,
                    updatedAt = 0
                )
            }
            if (seeded.isNotEmpty()) Log.i("WalletAtEase", "Discovered ${seeded.size} remote ledger(s)")
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("WalletAtEase", "Ledger discovery failed", e)
        }
    }

    /**
     * Finding 11: Get all local ledger IDs (personal, shared, trips).
     */
    private fun getAllLedgerIds(): List<String> {
        val db = database.openHelper.readableDatabase
        val ids = mutableListOf<String>()
        db.query("SELECT id FROM ledgers WHERE deleted = 0", emptyArray()).use { cursor ->
            while (cursor.moveToNext()) {
                ids.add(cursor.getString(0))
            }
        }
        return ids
    }

    /**
     * Finding 11, Finding 8: Select personal ledger after removal.
     */
    private fun selectPersonalLedger() {
        val uid = authenticator.currentUid() ?: return
        getPersonalLedgerId(uid)?.let { personalLedgerId ->
            activeLedgerStore.selectLedger(personalLedgerId)
        }
    }

    /**
     * Finding 11: Get personal ledger ID for a given uid.
     */
    /**
     * No personal ledger owned by [uid] after adopt: a fresh install may not have created one yet, or
     * lazy seeding created the uid ledger without an owner. Claim the unowned one, else create it.
     */
    private fun claimPersonalLedger(uid: String): String? {
        val db = database.openHelper.writableDatabase
        db.execSQL(
            "UPDATE ledgers SET owner_uid = ?, dirty = 1, local_rev = local_rev + 1 " +
                "WHERE id = ? AND type = 'PERSONAL' AND (owner_uid IS NULL OR owner_uid = '')",
            arrayOf(uid, uid)
        )
        if (getPersonalLedgerId(uid) == null) {
            val otherPersonal = db.query("SELECT 1 FROM ledgers WHERE type = 'PERSONAL' AND deleted = 0", emptyArray())
                .use { it.moveToFirst() }
            // Never create a second personal ledger next to one that holds another account's data.
            if (otherPersonal) return null
            ledgerStore.ensureLedgerSeeded(uid, "PERSONAL", "Personal", uid)
        }
        if (activeLedgerStore.activeLedgerId.value == ActiveLedgerStore.DEFAULT_LEDGER_ID) activeLedgerStore.selectLedger(uid)
        return getPersonalLedgerId(uid)
    }

    private fun getPersonalLedgerId(uid: String): String? {
        val db = database.openHelper.readableDatabase
        return db.query("SELECT id FROM ledgers WHERE type = 'PERSONAL' AND owner_uid = ? AND deleted = 0", arrayOf(uid)).use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getString(0)
            } else {
                null
            }
        }
    }

    private fun schedulePeriodicSync() {
        val workManager = WorkManager.getInstance(context)

        // Periodic sync every 15 minutes
        val periodicRequest = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .addTag(WORK_TAG_PERIODIC)
            .build()

        workManager.enqueueUniquePeriodicWork(
            WORK_TAG_PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            periodicRequest
        )
    }

    private fun cancelPeriodicSync() {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelAllWorkByTag(WORK_TAG_PERIODIC)
    }

    /**
     * Schedule expedited sync after a write (called by repository).
     * When the foreground coordinator is active, requests an immediate debounced in-process sync
     * WITHOUT enqueueing WorkManager (to avoid concurrent syncs).
     * When coordinator is not active, enqueue WorkManager as fallback.
     * A scheduling failure must never fail the write itself.
     */
    fun scheduleExpeditedSync() {
        if (!isEnabled) return

        // If foreground coordinator is active, trigger immediate debounced sync only
        val coordinator = realtimeCoordinatorProvider.get()
        if (coordinator.isActive.value) {
            coordinator.requestSync()
        } else {
            // Coordinator not active - enqueue WorkManager as fallback
            runCatching { enqueueExpeditedSync() }
                .onFailure { Log.e("WalletAtEase", "Could not schedule sync", it) }
        }
    }

    /**
     * Enqueue background WorkManager sync (called by coordinator on stop if dirty rows exist).
     */
    internal fun enqueueBackgroundSync() {
        if (!isEnabled) return
        runCatching { enqueueExpeditedSync() }
            .onFailure { Log.e("WalletAtEase", "Could not schedule background sync", it) }
    }

    private fun enqueueExpeditedSync() {
        val workManager = WorkManager.getInstance(context)

        // Finding 9: Drop setExpedited rather than implement getForegroundInfo
        // Reason: simpler and safer. SyncWorker doesn't override getForegroundInfo, which is
        // required for expedited work on API 26-30. The work will still run as a regular request.
        val expeditedRequest = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .addTag(WORK_TAG_EXPEDITED)
            .build()

        workManager.enqueueUniqueWork(
            WORK_TAG_EXPEDITED,
            ExistingWorkPolicy.APPEND_OR_REPLACE,  // Don't cancel running worker
            expeditedRequest
        )
    }
}

/** The signed-in account isn't the one this device's data is bound to, or a wipe is pending. */
internal class AccountMismatchException : Exception("Signed-in account does not own this device's data")
