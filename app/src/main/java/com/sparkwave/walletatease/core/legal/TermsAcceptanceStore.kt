package com.sparkwave.walletatease.core.legal

import android.annotation.SuppressLint
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The legal-document version the bound account accepted, in the `app_lock` file next to the
 * binding. `AccountBindingStore.unbind()` removes the key, so an erased or switched account
 * accepts again; `rebind()` keeps it.
 */
@Singleton
internal class TermsAcceptanceStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("app_lock", Context.MODE_PRIVATE)

    /** The accepted version, or 0 when the account has not accepted any. */
    fun acceptedVersion(): Int = prefs.getInt(KEY, 0)

    // commit(): the acceptance must be on disk before the app opens past the gate.
    @SuppressLint("ApplySharedPref")
    fun accept(version: Int) {
        prefs.edit().putInt(KEY, version).commit()
    }

    companion object {
        const val KEY = "terms_accepted_version"
    }
}
