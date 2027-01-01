package com.sparkwave.walletatease

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.ui.components.SelectField
import com.sparkwave.walletatease.core.ui.components.SelectionDialog
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class SelectionDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test fun listsOptionsAndMarksSelected() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                SelectionDialog(
                    title = "Select Category",
                    options = listOf("Groceries", "Housing", "Dining"),
                    selected = "Housing",
                    label = { it },
                    onSelect = { },
                    onDismiss = { }
                )
            }
        }

        compose.onNodeWithText("Groceries").assertExists()
        compose.onNodeWithText("Housing").assertExists()
        compose.onNodeWithText("Dining").assertExists()

        compose.onNode(hasText("Housing") and isSelectable()).assertIsSelected()
        compose.onNode(hasText("Groceries") and isSelectable()).assertIsNotSelected()
    }

    @Test fun tappingRowSelectsAndDismisses() {
        var picked: String? = null
        var dismissed = false

        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                SelectionDialog(
                    title = "Select Category",
                    options = listOf("Groceries", "Housing", "Dining"),
                    selected = "Housing",
                    label = { it },
                    onSelect = { picked = it },
                    onDismiss = { dismissed = true }
                )
            }
        }

        compose.onNodeWithText("Dining").performClick()

        assertEquals("Dining", picked)
        assertTrue(dismissed)
    }

    @Test fun cancelDismissesWithoutSelecting() {
        var picked: String? = null
        var dismissed = false

        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                SelectionDialog(
                    title = "Select Category",
                    options = listOf("Groceries", "Housing", "Dining"),
                    selected = "Housing",
                    label = { it },
                    onSelect = { picked = it },
                    onDismiss = { dismissed = true }
                )
            }
        }

        compose.onNodeWithText("Cancel").performClick()

        assertTrue(dismissed)
        assertNull(picked)
    }

    @Test fun selectedNotInOptionsChecksNothing() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                SelectionDialog(
                    title = "Select Category",
                    options = listOf("Groceries", "Housing", "Dining"),
                    selected = "Gone",
                    label = { it },
                    onSelect = { },
                    onDismiss = { }
                )
            }
        }

        compose.onAllNodes(isSelectable()).assertAll(isNotSelected())
    }

    @Test fun longListScrollsAndCancelStaysVisible() {
        val options = (0..29).map { "Item $it" }

        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                SelectionDialog(
                    title = "Select Item",
                    options = options,
                    selected = null,
                    label = { it },
                    onSelect = { },
                    onDismiss = { }
                )
            }
        }

        compose.onNodeWithText("Cancel").assertIsDisplayed()

        // Find the scrollable container and scroll to Item 29
        compose.onNodeWithText("Item 0").assertExists()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Item 29"))
        compose.onNodeWithText("Item 29").assertIsDisplayed()
    }

    @Test fun leadingSlotRendersPerRow() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                SelectionDialog(
                    title = "Select Category",
                    options = listOf("Groceries", "Housing", "Dining"),
                    selected = "Housing",
                    label = { it },
                    onSelect = { },
                    onDismiss = { },
                    leading = { Box(Modifier.size(32.dp).testTag("lead-$it")) }
                )
            }
        }

        compose.onNodeWithTag("lead-Groceries", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("lead-Housing", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("lead-Dining", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun disabledSelectFieldDoesNotClick() {
        var clicked = false

        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                SelectField(
                    label = "Category",
                    value = "Select category",
                    onClick = { clicked = true },
                    enabled = false
                )
            }
        }

        compose.onNodeWithText("Select category").performClick()
        assertFalse(clicked)
    }

    @Test fun enabledSelectFieldClicks() {
        var clicked = false

        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                SelectField(
                    label = "Category",
                    value = "Select category",
                    onClick = { clicked = true },
                    enabled = true
                )
            }
        }

        compose.onNodeWithText("Select category").performClick()
        assertTrue(clicked)
    }
}
