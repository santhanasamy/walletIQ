package com.app.walletiq

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.feature.categories.CategoryDraft
import com.app.walletiq.feature.categories.CategoryTarget
import com.app.walletiq.feature.transactioneditor.AddCategoryDialog
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AddCategoryDialogPickerTest {
    @get:Rule val compose = createComposeRule()

    private val categories = listOf("Groceries", "Utilities", "Utilities › Electric", "Housing")

    @Test fun pickParentKeepsTypedName() {
        var draft by mutableStateOf(
            CategoryDraft(
                CategoryTarget.Settings,
                original = null,
                requireParent = false,
                icon = "",
                input = "",
                parent = ""
            )
        )

        compose.setContent {
            WalletIQTheme(palette = ExpensePalette.Emerald) {
                AddCategoryDialog(
                    categories = categories,
                    value = draft,
                    onEdit = { draft = it },
                    onDismiss = {},
                    onSave = {}
                )
            }
        }

        compose.onNode(hasSetTextAction()).performTextInput("Produce")
        compose.onNodeWithText("Top-level category").performClick()

        compose.onNodeWithText("Choose parent category").assertExists()
        compose.onNodeWithTag("utility-badge-Utilities", useUnmergedTree = true).assertExists()

        compose.onNode(hasText("Groceries") and isSelectable()).performClick()

        assertEquals("Groceries", draft.parent)
        assertEquals("Produce", draft.input)
        compose.onNodeWithText("Choose parent category").assertDoesNotExist()
    }
}
