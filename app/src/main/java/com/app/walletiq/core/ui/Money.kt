package com.app.walletiq.core.ui

import com.app.walletiq.core.data.PreferencesState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

internal val currencyCodes = listOf("USD", "EUR", "GBP", "CAD", "AUD", "INR")
internal var displaySettings by mutableStateOf<PreferencesState?>(null)

internal fun activeCurrency(): Currency = Currency.getInstance(displaySettings?.currency ?: "USD")

internal fun expenseMoney(cents: BigDecimal): String =
    NumberFormat.getCurrencyInstance(Locale.US).apply { currency = activeCurrency() }
        .format(cents.movePointLeft(2))
