package com.sparkwave.walletatease

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.legal.LegalDocuments
import com.sparkwave.walletatease.feature.legal.LegalDocumentScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LegalDocumentScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun showsTitleAndBack() {
        var back = false
        composeRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                LegalDocumentScreen("Privacy Policy", LegalDocuments.PRIVACY_URL, onBack = { back = true })
            }
        }

        composeRule.onNodeWithText("Privacy Policy").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()

        assertTrue(back)
    }
}
