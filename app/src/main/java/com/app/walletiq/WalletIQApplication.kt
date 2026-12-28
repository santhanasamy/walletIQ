package com.app.walletiq

import android.app.Application
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.app.walletiq.core.model.CategoryCatalogSource
import com.app.walletiq.core.model.IconPackSource
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlin.concurrent.thread

@HiltAndroidApp
class WalletIQApplication : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject internal lateinit var realtimeSyncCoordinator: com.app.walletiq.core.sync.RealtimeSyncCoordinator
    @Inject internal lateinit var quarantineReleaseOnUpdate: com.app.walletiq.core.sync.quarantine.QuarantineReleaseOnUpdate

    override fun onCreate() {
        super.onCreate()
        CategoryCatalogSource.install(assets)
        IconPackSource.install(assets)
        realtimeSyncCoordinator.initialize()
        // First start after an install or update: give rows the cloud rejected another try (off the main thread).
        thread(name = "quarantine-release") {
            runCatching { quarantineReleaseOnUpdate.runOnce() }
                .onFailure { Log.w("WalletIQ", "Quarantine release on update failed", it) }
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
