package com.sparkwave.walletatease.core.sync

import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Foreground real-time sync coordinator.
 *
 * While the app is in the foreground, sync is enabled, and a user is signed in:
 * - Attaches Firestore snapshot listeners to all local ledgers (personal + shared + trips)
 * - On remote changes, triggers a debounced syncNow() (push + cursor pull + LWW)
 * - Local writes (scheduleExpeditedSync) trigger immediate debounced sync instead of WorkManager
 *
 * Stops on background, disable, or sign-out. WorkManager remains as the background fallback.
 */
@Singleton
internal class RealtimeSyncCoordinator @Inject constructor(
    private val syncController: SyncController,
    private val database: ExpenseDatabase,
    private val authenticator: GoogleAuthenticator,
    private val adapter: SyncAdapter
) {
    // All state confined to single-threaded dispatcher for thread safety
    private val dispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private var isForeground = false
    private var currentUid: String? = null
    private var observerJobs = LinkedHashMap<String, Job>()
    private var syncConsumerJob: Job? = null
    private var authListenerJob: Job? = null
    private val syncRequestChannel = Channel<Unit>(Channel.CONFLATED)

    private val lifecycleObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
            scope.launch { onForeground() }
        }

        override fun onStop(owner: LifecycleOwner) {
            scope.launch { onBackground() }
        }
    }

    fun initialize() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(lifecycleObserver)

        // Single sequential consumer: receive → delay → drain channel → performSync
        // Never cancel running sync
        syncConsumerJob = scope.launch {
            for (request in syncRequestChannel) {
                delay(DEBOUNCE_MS)
                // Drain any additional requests that arrived during debounce
                while (syncRequestChannel.tryReceive().isSuccess) {
                    // discard
                }
                performSync()
            }
        }

        // Observe Firebase auth state changes
        authListenerJob = scope.launch {
            observeAuthState()
        }
    }

    private suspend fun observeAuthState() {
        authenticator.authStateFlow().collect { uid ->
            if (uid != currentUid) {
                val oldUid = currentUid
                currentUid = uid
                Log.i("WalletAtEase", "RealtimeSyncCoordinator: auth state changed from $oldUid to $uid")
                evaluateAndUpdate()
            }
        }
    }

    private fun onForeground() {
        isForeground = true
        evaluateAndUpdate()
    }

    private fun onBackground() {
        isForeground = false
        evaluateAndUpdate()
    }

    /**
     * Re-evaluate whether the coordinator should be active and update accordingly.
     * Called when foreground state changes, sync is enabled/disabled, auth state changes, or ledgers change.
     */
    private fun evaluateAndUpdate() {
        val shouldBeActive = isForeground && syncController.isEnabled && currentUid != null

        if (shouldBeActive && !_isActive.value) {
            start()
        } else if (!shouldBeActive && _isActive.value) {
            stop()
        }
    }

    private fun start() {
        if (_isActive.value) return

        Log.i("WalletAtEase", "RealtimeSyncCoordinator: starting")
        _isActive.value = true

        // Trigger immediate sync on entering foreground
        requestSync()

        // Attach listeners to all local ledgers
        scope.launch {
            updateLedgerListeners()
        }
    }

    private fun stop() {
        if (!_isActive.value) return

        Log.i("WalletAtEase", "RealtimeSyncCoordinator: stopping")
        _isActive.value = false

        // Cancel all listener jobs (don't cancel in-flight sync)
        observerJobs.values.forEach { it.cancel() }
        observerJobs.clear()

        // Schedule fallback WorkManager sync if dirty rows exist
        scope.launch {
            val hasDirtyRows = getAllLocalLedgerIds().any { ledgerId ->
                try {
                    syncController.engine.dirtyCount(ledgerId) > 0
                } catch (e: Exception) {
                    false
                }
            }
            if (hasDirtyRows) {
                syncController.enqueueBackgroundSync()
            }
        }
    }

    /**
     * Update the set of ledgers being observed.
     * Re-evaluates local ledgers and starts/stops listeners as needed.
     */
    private suspend fun updateLedgerListeners() {
        if (!_isActive.value) return

        val ledgerIds = getAllLocalLedgerIds()

        // Remove listeners for ledgers that no longer exist
        val toRemove = observerJobs.keys - ledgerIds.toSet()
        for (ledgerId in toRemove) {
            observerJobs[ledgerId]?.cancel()
            observerJobs.remove(ledgerId)
            Log.d("WalletAtEase", "RealtimeSyncCoordinator: stopped observing $ledgerId")
        }

        // Add listeners for new ledgers
        for (ledgerId in ledgerIds) {
            if (ledgerId !in observerJobs && _isActive.value) {
                val job = scope.launch {
                    observeLedger(ledgerId)
                }
                observerJobs[ledgerId] = job
                Log.d("WalletAtEase", "RealtimeSyncCoordinator: started observing $ledgerId")
            }
        }
    }

    private suspend fun observeLedger(ledgerId: String) {
        var backoffDelayMs = INITIAL_BACKOFF_MS
        while (_isActive.value && ledgerId in observerJobs.keys) {
            try {
                adapter.observe(ledgerId).collect { records ->
                    // Ignore empty events
                    if (records.isEmpty()) return@collect

                    // Note: adapter filters out local-pending writes via hasPendingWrites check
                    // The single post-ack echo (when serverUpdatedAt resolves) may trigger one extra sync
                    // but it's bounded and acceptable

                    Log.d("WalletAtEase", "RealtimeSyncCoordinator: received ${records.size} remote changes for $ledgerId")
                    requestSync()
                }
                // Flow completed successfully, reset backoff
                backoffDelayMs = INITIAL_BACKOFF_MS
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Listener error - close flow and remove from jobs, then retry with backoff
                Log.w("WalletAtEase", "RealtimeSyncCoordinator: error observing $ledgerId, retrying in ${backoffDelayMs}ms", e)

                // Remove this job reference - the outer loop will re-attach if still active
                observerJobs.remove(ledgerId)

                // Backoff before retry (avoid hot loop on permanent errors)
                delay(backoffDelayMs)
                backoffDelayMs = (backoffDelayMs * 2).coerceAtMost(MAX_BACKOFF_MS)

                // Break if we're no longer active
                if (!_isActive.value) break
            }
        }
    }

    /**
     * Request a debounced sync.
     * Called on remote changes or local writes (via scheduleExpeditedSync).
     */
    fun requestSync() {
        if (!_isActive.value) return
        syncRequestChannel.trySend(Unit)
    }

    private suspend fun performSync() {
        if (!_isActive.value) return

        Log.d("WalletAtEase", "RealtimeSyncCoordinator: running debounced sync")

        // syncNow is serialized inside SyncController with its own Mutex
        val result = syncController.syncNow()

        // After sync, re-evaluate ledger set in case new ledgers were discovered
        // or removed (e.g. after invitation accepted or removal)
        updateLedgerListeners()

        if (result.isFailure) {
            Log.w("WalletAtEase", "RealtimeSyncCoordinator: sync failed", result.exceptionOrNull())
        }
    }

    /**
     * Get all local ledger IDs (same set syncNow uses: personal + shared + trips).
     */
    private fun getAllLocalLedgerIds(): List<String> {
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
     * Notify the coordinator that sync was enabled/disabled.
     */
    fun onSyncEnabledChanged() {
        scope.launch { evaluateAndUpdate() }
    }

    fun shutdown() {
        scope.cancel()
        ProcessLifecycleOwner.get().lifecycle.removeObserver(lifecycleObserver)
    }

    companion object {
        private const val DEBOUNCE_MS = 800L
        private const val INITIAL_BACKOFF_MS = 1000L
        private const val MAX_BACKOFF_MS = 30000L
    }
}
