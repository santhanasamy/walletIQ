package com.sparkwave.walletatease.core.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sparkwave.walletatease.core.data.ActiveLedgerStore
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * WorkManager worker that runs periodic and expedited sync in the background.
 */
@HiltWorker
internal class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val engine: SyncEngine,
    private val activeLedgerStore: ActiveLedgerStore,
    private val controller: SyncController
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // Finding 11: Use controller's syncNow which syncs all ledgers
        if (!controller.isEnabled) {
            return Result.success()
        }

        return when (val result = controller.syncNow()) {
            is kotlin.Result -> {
                if (result.isSuccess) {
                    Result.success()
                } else {
                    val exception = result.exceptionOrNull()
                    when {
                        exception?.message?.contains("Session expired") == true -> Result.failure()
                        exception?.message?.contains("Network unavailable") == true -> Result.retry()
                        exception?.message?.contains("Removed from ledger") == true -> Result.failure()
                        else -> Result.retry()
                    }
                }
            }
        }
    }
}
