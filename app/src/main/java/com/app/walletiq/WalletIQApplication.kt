package com.app.walletiq

import android.app.Application
import com.app.walletiq.core.model.CategoryCatalogSource
import com.app.walletiq.core.model.IconPackSource
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class WalletIQApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CategoryCatalogSource.install(assets)
        IconPackSource.install(assets)
    }
}
