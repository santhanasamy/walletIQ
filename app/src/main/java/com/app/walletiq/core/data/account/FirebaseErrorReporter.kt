package com.app.walletiq.core.data.account

import android.util.Log
import com.app.walletiq.core.domain.account.ErrorReporter
import com.google.firebase.crashlytics.FirebaseCrashlytics
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Firebase Crashlytics implementation of [ErrorReporter].
 */
@Singleton
internal class FirebaseErrorReporter @Inject constructor() : ErrorReporter {
    override fun recordException(exception: Throwable, tag: String?) {
        Log.e("WalletIQ", "${tag ?: "WalletIQ"} failed: ${exception.message}", exception)
        FirebaseCrashlytics.getInstance().recordException(exception)
    }
}
