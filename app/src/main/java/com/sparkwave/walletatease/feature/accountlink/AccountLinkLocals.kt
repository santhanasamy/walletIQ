package com.sparkwave.walletatease.feature.accountlink

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.delay

/**
 * The bound account's label (masked email, or the provider fallback) for the Online sync line and
 * Personal Ledger Details; null when the device is not bound, and in previews. SecureApp provides it.
 */
internal val LocalLinkedAccount = staticCompositionLocalOf<String?> { null }

/** The current time, refreshed once a minute while in composition, for relative sync times. */
@Composable
internal fun rememberMinuteNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(ACCOUNT_LINE_TICK_MS)
            now = System.currentTimeMillis()
        }
    }
    return now
}
