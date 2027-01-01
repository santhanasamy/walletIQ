package com.sparkwave.walletatease

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.categoryCatalog
import com.sparkwave.walletatease.core.model.defaultCategories
import com.sparkwave.walletatease.feature.transactioneditor.Draft
import com.sparkwave.walletatease.feature.transactioneditor.EntryDialog
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class EntryDialogIncomeTypeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun incomeTypeSelectorVisibleWhenIncomeIsSelected() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                EntryDialog(
                    categories = defaultCategories,
                    onAddCategory = {},
                    onAddSubcategory = {},
                    value = Draft(
                        id = null,
                        amount = "2400.00",
                        category = "Salary",
                        note = "",
                        date = LocalDate.now().toString(),
                        income = true,
                        description = "",
                        incomeType = "Salary"
                    ),
                    onEdit = {},
                    onDismiss = {},
                    onSave = {}
                )
            }
        }

        // Income type label should be visible
        compose.onNodeWithText("Income type").assertIsDisplayed()

        // Income type chips should be visible
        compose.onNodeWithText("Salary").assertIsDisplayed()
        compose.onNodeWithText("Bonus").assertIsDisplayed()

        // Category selector should NOT be visible
        compose.onNodeWithText("Category", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun categorySelectorVisibleWhenExpenseIsSelected() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                EntryDialog(
                    categories = defaultCategories,
                    onAddCategory = {},
                    onAddSubcategory = {},
                    value = Draft(
                        id = null,
                        amount = "125.50",
                        category = "Groceries",
                        note = "",
                        date = LocalDate.now().toString(),
                        income = false,
                        description = "",
                        expenseCategory = "Groceries"
                    ),
                    onEdit = {},
                    onDismiss = {},
                    onSave = {}
                )
            }
        }

        // Category section should be visible
        compose.onNodeWithTag("category-section-title").assertExists()

        // Category grid should be visible with Groceries chip
        compose.onNodeWithTag("category-grid").assertExists()

        // Income type selector should NOT be visible
        compose.onNodeWithTag("income-type-section-title").assertDoesNotExist()
    }

    @Test
    fun incomeTypeSelectionUpdatesCategory() {
        var editedDraft: Draft? = null

        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                EntryDialog(
                    categories = defaultCategories,
                    onAddCategory = {},
                    onAddSubcategory = {},
                    value = Draft(
                        id = null,
                        amount = "2400.00",
                        category = "Salary",
                        note = "",
                        date = LocalDate.now().toString(),
                        income = true,
                        description = "",
                        incomeType = "Salary"
                    ),
                    onEdit = { editedDraft = it },
                    onDismiss = {},
                    onSave = {}
                )
            }
        }

        // Click on "Bonus" income type
        compose.onNodeWithText("Bonus").performClick()

        // Verify that the draft was updated with the new income type
        assertNotNull(editedDraft)
        assertEquals("Bonus", editedDraft!!.category)
        assertEquals("Bonus", editedDraft!!.incomeType)
    }

    @Test
    fun notePillsDisplayedForCategoryWithNotes() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                EntryDialog(
                    categories = defaultCategories,
                    onAddCategory = {},
                    onAddSubcategory = {},
                    value = Draft(
                        id = null,
                        amount = "125.50",
                        category = "Groceries",
                        note = "",
                        date = LocalDate.now().toString(),
                        income = false,
                        description = "",
                        expenseCategory = "Groceries"
                    ),
                    onEdit = {},
                    onDismiss = {},
                    onSave = {}
                )
            }
        }

        // Quick notes label should be visible
        compose.onNodeWithText("Quick notes").performScrollTo().assertIsDisplayed()

        // Some of the Groceries notes should be visible
        val groceriesNotes = categoryCatalog.notes("Groceries")
        assertTrue("Groceries should have notes", groceriesNotes.isNotEmpty())

        // Check that at least the first note is displayed
        compose.onNodeWithText(groceriesNotes[0]).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun notePillsNotDisplayedForCategoryWithoutNotes() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                EntryDialog(
                    categories = defaultCategories,
                    onAddCategory = {},
                    onAddSubcategory = {},
                    value = Draft(
                        id = null,
                        amount = "125.50",
                        category = "Housing",
                        note = "",
                        date = LocalDate.now().toString(),
                        income = false,
                        description = "",
                        expenseCategory = "Housing"
                    ),
                    onEdit = {},
                    onDismiss = {},
                    onSave = {}
                )
            }
        }

        // Quick notes label should NOT be visible for Housing (no notes)
        val housingNotes = categoryCatalog.notes("Housing")
        if (housingNotes.isEmpty()) {
            compose.onNodeWithText("Quick notes").assertDoesNotExist()
        }
    }

    @Test
    fun notePillTapSetsNoteText() {
        var editedDraft: Draft? = null

        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                EntryDialog(
                    categories = defaultCategories,
                    onAddCategory = {},
                    onAddSubcategory = {},
                    value = Draft(
                        id = null,
                        amount = "125.50",
                        category = "Groceries",
                        note = "",
                        date = LocalDate.now().toString(),
                        income = false,
                        description = "",
                        expenseCategory = "Groceries"
                    ),
                    onEdit = { editedDraft = it },
                    onDismiss = {},
                    onSave = {}
                )
            }
        }

        val groceriesNotes = categoryCatalog.notes("Groceries")
        assertTrue("Groceries should have notes", groceriesNotes.isNotEmpty())

        // Click on the first note pill using testTag
        compose.onNodeWithTag("note-pill-${groceriesNotes[0]}").performScrollTo().performClick()

        // Verify that the draft was updated with the note text
        assertNotNull(editedDraft)
        assertEquals(groceriesNotes[0], editedDraft!!.note)
    }

    @Test
    fun notePillTapAgainClearsNote() {
        var currentDraft = Draft(
            id = null,
            amount = "125.50",
            category = "Groceries",
            note = "Costco",
            date = LocalDate.now().toString(),
            income = false,
            description = "",
            expenseCategory = "Groceries"
        )

        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                EntryDialog(
                    categories = defaultCategories,
                    onAddCategory = {},
                    onAddSubcategory = {},
                    value = currentDraft,
                    onEdit = { currentDraft = it },
                    onDismiss = {},
                    onSave = {}
                )
            }
        }

        // The note pill for "Costco" should be selected (if Costco is in notes)
        val groceriesNotes = categoryCatalog.notes("Groceries")
        if (groceriesNotes.contains("Costco")) {
            // Click on the already-selected note pill using testTag
            compose.onNodeWithTag("note-pill-Costco").performScrollTo().performClick()

            // Verify that the note was cleared
            assertEquals("", currentDraft.note)
        }
    }

    @Test
    fun notePillsNotDisplayedForIncome() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                EntryDialog(
                    categories = defaultCategories,
                    onAddCategory = {},
                    onAddSubcategory = {},
                    value = Draft(
                        id = null,
                        amount = "2400.00",
                        category = "Salary",
                        note = "",
                        date = LocalDate.now().toString(),
                        income = true,
                        description = "",
                        incomeType = "Salary"
                    ),
                    onEdit = {},
                    onDismiss = {},
                    onSave = {}
                )
            }
        }

        // Quick notes should NOT be visible for income
        compose.onNodeWithText("Quick notes").assertDoesNotExist()
    }

    @Test
    fun switchingBetweenExpenseAndIncomeTogglesCorrectSelectors() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                val currentDraft = androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf(
                        Draft(
                            id = null,
                            amount = "125.50",
                            category = "Groceries",
                            note = "",
                            date = LocalDate.now().toString(),
                            income = false,
                            description = "",
                            expenseCategory = "Groceries"
                        )
                    )
                }

                EntryDialog(
                    categories = defaultCategories,
                    onAddCategory = {},
                    onAddSubcategory = {},
                    value = currentDraft.value,
                    onEdit = { currentDraft.value = it },
                    onDismiss = {},
                    onSave = {}
                )
            }
        }

        // Initially, expense is selected, so Category should be visible
        compose.onNodeWithTag("category-section-title").assertExists()
        compose.onNodeWithTag("income-type-section-title").assertDoesNotExist()

        // Switch to Income
        compose.onNodeWithText("Income").performClick()

        // Now income type should be visible, category should not
        compose.waitForIdle()
        compose.onNodeWithTag("income-type-section-title").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("category-section-title").assertDoesNotExist()
    }
}
