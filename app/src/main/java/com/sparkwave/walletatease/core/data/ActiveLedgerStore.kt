package com.sparkwave.walletatease.core.data

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Phase 2: Manages the active ledger selection.
 * Persists to SharedPreferences and exposes as StateFlow.
 *
 * The default active ledger is "local-personal" (the migration placeholder).
 * Phase 3+ will adopt this to the user's uid at first unlock.
 */
@Singleton
internal class ActiveLedgerStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs: SharedPreferences = context.getSharedPreferences("active_ledger", Context.MODE_PRIVATE)

    private val _activeLedgerId = MutableStateFlow(
        prefs.getString(KEY_ACTIVE_LEDGER, DEFAULT_LEDGER_ID) ?: DEFAULT_LEDGER_ID
    )
    val activeLedgerId: StateFlow<String> = _activeLedgerId.asStateFlow()

    fun selectLedger(ledgerId: String) {
        _activeLedgerId.value = ledgerId
        prefs.edit().putString(KEY_ACTIVE_LEDGER, ledgerId).apply()
    }

    companion object {
        private const val KEY_ACTIVE_LEDGER = "active_ledger_id"
        const val DEFAULT_LEDGER_ID = "local-personal"
    }
}
