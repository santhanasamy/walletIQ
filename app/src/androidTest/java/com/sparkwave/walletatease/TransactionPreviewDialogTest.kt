package com.sparkwave.walletatease

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.transactioneditor.TransactionPreviewDialog
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.YearMonth

/**
 * UI test for TransactionPreviewDialog.
 * Verifies that tapping a transaction row opens a preview with amount and Edit button.
 */
class TransactionPreviewDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun previewDialog_showsAmountAndEditButton() {
        val entry = Entry(
            id = "test-id-1",
            cents = 12580,
            category = "Groceries",
            note = "Weekly shop",
            date = YearMonth.of(2026, 12).atDay(8).toString(),
            income = false,
            description = "Market"
        )
        var editClicked = false
        var dismissClicked = false

        composeTestRule.setContent {
            WalletAtEaseTheme {
                TransactionPreviewDialog(
                    entry = entry,
                    onEdit = { editClicked = true },
                    onDelete = {},
                    onDismiss = { dismissClicked = true }
                )
            }
        }

        // Verify amount is displayed
        composeTestRule.onNodeWithText("−$ 125.80", substring = true).assertIsDisplayed()

        // Verify Edit button exists and can be clicked
        composeTestRule.onNodeWithText("Edit").assertIsDisplayed()
        composeTestRule.onNodeWithText("Edit").performClick()

        assertTrue("Edit button should trigger onEdit callback", editClicked)
    }
}
