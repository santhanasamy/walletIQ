package com.app.walletiq

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.app.walletiq.core.model.CategoryCatalogSource
import com.app.walletiq.core.model.IconPackSource
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class WalletIQApplication : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject internal lateinit var realtimeSyncCoordinator: com.app.walletiq.core.sync.RealtimeSyncCoordinator

    override fun onCreate() {
        super.onCreate()
        CategoryCatalogSource.install(assets)
        IconPackSource.install(assets)
        realtimeSyncCoordinator.initialize()
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
