package com.sparkwave.walletatease.core.ui

import com.sparkwave.walletatease.core.data.PreferencesState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

internal val currencyCodes = listOf("USD", "EUR", "GBP", "CAD", "AUD", "INR")
internal var displaySettings by mutableStateOf<PreferencesState?>(null)

internal fun activeCurrency(): Currency = Currency.getInstance(displaySettings?.currency ?: "USD")

internal fun expenseMoney(cents: BigDecimal): String {
    val formatter = NumberFormat.getCurrencyInstance(Locale.US) as DecimalFormat
    formatter.currency = activeCurrency()
    val symbol = formatter.decimalFormatSymbols.currencySymbol
    formatter.positivePrefix = "$symbol "
    formatter.negativePrefix = "-$symbol "
    return formatter.format(cents.movePointLeft(2))
}

internal fun expenseMoneyShort(cents: Long): String {
    val symbol = activeCurrency().getSymbol(Locale.US)
    return if (cents < 100000) {
        val units = cents / 100
        "$symbol $units"
    } else {
        val thousands = BigDecimal(cents).movePointLeft(5).setScale(1, RoundingMode.HALF_UP)
        val formatted = thousands.toString().removeSuffix(".0")
        "$symbol ${formatted}k"
    }
}

internal fun signedMoney(cents: Long, income: Boolean): String =
    (if (income) "+" else "−") + expenseMoney(BigDecimal.valueOf(cents))

internal fun amountPrefix(value: String): String? =
    if (value.isEmpty()) null else "${activeCurrency().getSymbol(Locale.US)} "
