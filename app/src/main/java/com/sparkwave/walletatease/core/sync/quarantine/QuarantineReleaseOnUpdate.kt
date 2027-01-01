package com.sparkwave.walletatease.core.sync.quarantine

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Release on install or update (spec section 5.3): the first start after the app was installed or
 * updated clears the whole quarantine once, so rows the cloud rejected because of an app bug are
 * retried with the corrected payload on the next sync.
 *
 * Compares [android.content.pm.PackageInfo.lastUpdateTime], which changes on every install
 * (including a debug reinstall without a versionCode bump), with the value stored at the last
 * release. No stored value (first run) counts as a change. Does disk I/O: never call it on the
 * main thread.
 */
internal class QuarantineReleaseOnUpdate @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: SyncQuarantineStore
) {
    fun runOnce() {
        val installTime = try {
            context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        } catch (e: Exception) {
            Log.w("WalletAtEase", "Could not read the install time; quarantine kept", e)
            return
        }
        val prefs = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
        if (prefs.contains(KEY_LAST_INSTALL_TIME) && prefs.getLong(KEY_LAST_INSTALL_TIME, 0L) == installTime) return

        // Release first: if it fails, nothing is stored and the next start tries again.
        store.release()
        prefs.edit().putLong(KEY_LAST_INSTALL_TIME, installTime).commit()
    }

    private companion object {
        const val PREFS_FILE = "sync_quarantine"
        const val KEY_LAST_INSTALL_TIME = "last_install_time"
    }
}
