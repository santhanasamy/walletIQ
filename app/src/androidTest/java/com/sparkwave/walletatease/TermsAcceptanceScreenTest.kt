package com.sparkwave.walletatease

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.legal.TermsAcceptanceScreen
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TermsAcceptanceScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private var accepted = false
    private var signedOut = false

    private fun show() {
        composeRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                TermsAcceptanceScreen(
                    onOpenPrivacy = {},
                    onOpenTerms = {},
                    onAccept = { accepted = true },
                    onSignOut = { signedOut = true }
                )
            }
        }
    }

    @Test
    fun continueEnabledOnlyAfterAgreeing() {
        show()
        composeRule.onNodeWithText("Continue").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithText("I agree to the Terms & Conditions and Privacy Policy").performScrollTo().performClick()

        composeRule.onNodeWithText("Continue").performScrollTo().assertIsEnabled().performClick()
        assertTrue(accepted)
        assertFalse(signedOut)
    }

    @Test
    fun signOutCallsHandler() {
        show()
        composeRule.onNodeWithText("Sign out").performScrollTo().performClick()
        assertTrue(signedOut)
        assertFalse(accepted)
    }
}
