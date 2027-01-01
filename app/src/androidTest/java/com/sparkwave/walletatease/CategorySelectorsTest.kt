package com.sparkwave.walletatease

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.categories.components.CategorySelectors
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class CategorySelectorsTest {
    @get:Rule val compose = createComposeRule()

    private val categories = listOf("Groceries", "Utilities", "Utilities › Electric", "Utilities › Gas")

    @Test fun parentFieldOpensDialogAndSelects() {
        var selected by mutableStateOf("")

        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                CategorySelectors(selected = selected, categories = categories, onSelect = { selected = it })
            }
        }

        compose.onNodeWithText("Select category").performClick()
        compose.onNodeWithText("Choose category").assertExists()

        compose.onNode(hasText("Groceries") and isSelectable()).performClick()

        assertEquals("Groceries", selected)
        compose.onNodeWithText("Choose category").assertDoesNotExist()
    }

    @Test fun subcategoryDisabledWithoutChildren() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                CategorySelectors(selected = "Groceries", categories = categories, onSelect = {})
            }
        }

        compose.onNodeWithText("None").assertIsNotEnabled()
    }

    @Test fun subcategoryPickAndClear() {
        var selected by mutableStateOf("Utilities › Electric")

        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                CategorySelectors(selected = selected, categories = categories, onSelect = { selected = it })
            }
        }

        compose.onNodeWithText("Electric").performClick()
        compose.onNode(hasText("Gas") and isSelectable()).performClick()
        assertEquals("Utilities › Gas", selected)

        compose.onNodeWithText("Gas").performClick()
        compose.onNode(hasText("No subcategory") and isSelectable()).performClick()
        assertEquals("Utilities", selected)
    }

    @Test fun subcategoryRowsShowCategoryIcons() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                CategorySelectors(selected = "Utilities › Electric", categories = categories, onSelect = {})
            }
        }

        compose.onNodeWithText("Electric").performClick()

        compose.onNodeWithTag("utility-badge-Utilities › Electric", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("utility-badge-Utilities › Gas", useUnmergedTree = true).assertExists()
    }

    @Test fun noDropdownPopupRemains() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                CategorySelectors(selected = "Utilities › Electric", categories = categories, onSelect = {})
            }
        }

        compose.onNodeWithText("Electric").performClick()
        compose.onNodeWithText("Cancel").performClick()

        compose.onNodeWithText("Choose subcategory").assertDoesNotExist()
    }
}
