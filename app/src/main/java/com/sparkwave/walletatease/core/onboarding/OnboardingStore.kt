package com.sparkwave.walletatease.core.onboarding

import android.annotation.SuppressLint
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether the post-sign-in onboarding has been seen on this install, in its own `onboarding`
 * file. Unlike the Terms key it is not in `app_lock`, so unbind, account switch and data wipes
 * keep it: onboarding shows once per install.
 */
@Singleton
internal class OnboardingStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun seen(): Boolean = prefs.getBoolean(KEY, false)

    // commit(): the flag must be on disk before the app opens past the gate.
    @SuppressLint("ApplySharedPref")
    fun markSeen() {
        prefs.edit().putBoolean(KEY, true).commit()
    }

    companion object {
        const val FILE = "onboarding"
        const val KEY = "onboarding_seen"
    }
}
