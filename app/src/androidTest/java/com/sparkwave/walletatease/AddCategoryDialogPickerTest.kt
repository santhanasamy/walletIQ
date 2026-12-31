package com.sparkwave.walletatease

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.categories.CategoryDraft
import com.sparkwave.walletatease.feature.categories.CategoryTarget
import com.sparkwave.walletatease.feature.transactioneditor.AddCategoryDialog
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
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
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
