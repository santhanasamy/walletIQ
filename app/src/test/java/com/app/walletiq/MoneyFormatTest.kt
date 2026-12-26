package com.app.walletiq

import com.app.walletiq.core.data.PreferencesState
import com.app.walletiq.core.ui.amountPrefix
import com.app.walletiq.core.ui.displaySettings
import com.app.walletiq.core.ui.expenseMoneyShort
import com.app.walletiq.core.ui.signedMoney
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyFormatTest {

    private fun <T> withCurrency(code: String, block: () -> T): T {
        displaySettings = PreferencesState(
            dark = false,
            system = false,
            palette = "Emerald",
            currency = code,
            name = "",
            preferred = "",
            threshold = 80,
            biometrics = false,
            colors = emptyMap(),
            order = emptyList()
        )
        return try {
            block()
        } finally {
            displaySettings = null
        }
    }

    @Test
    fun usdHasSpaceAfterSymbol() = assertEquals("$ 450.00", withCurrency("USD") { dollars(45000) })

    @Test
    fun euroHasSpace() = assertEquals("€ 12.00", withCurrency("EUR") { dollars(1200) })

    @Test
    fun negativeDollarKeepsSignBeforeSymbol() = assertEquals("-$ 5.00", withCurrency("USD") { dollars(-500) })

    @Test
    fun negativeEuroKeepsSignBeforeSymbol() = assertEquals("-€ 5.00", withCurrency("EUR") { dollars(-500) })

    @Test
    fun poundGroupsThousands() = assertEquals("£ 1,234.50", withCurrency("GBP") { dollars(123450) })

    @Test
    fun signedRows() {
        assertEquals("+$ 12.00", withCurrency("USD") { signedMoney(1200, income = true) })
        assertEquals("−$ 12.00", withCurrency("USD") { signedMoney(1200, income = false) })
    }

    @Test
    fun shortForm() = withCurrency("USD") {
        assertEquals("$ 45", expenseMoneyShort(4500))
        assertEquals("$ 999", expenseMoneyShort(99999))
        assertEquals("$ 1k", expenseMoneyShort(100000))
        assertEquals("$ 1.2k", expenseMoneyShort(120000))
        assertEquals("$ 1.9k", expenseMoneyShort(185000))
    }

    @Test
    fun prefixOnlyWhenNotEmpty() = withCurrency("USD") {
        assertNull(amountPrefix(""))
        assertEquals("$ ", amountPrefix("4"))
    }
}
