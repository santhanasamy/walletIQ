package com.sparkwave.walletatease

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.budget.components.BudgetCategoryList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BudgetCategoryListTest {
    @get:Rule val compose = createComposeRule()

    private val categories = listOf(
        "Groceries",
        "Housing",
        "Housing › Mortgage",
        "Housing › HOA",
        "Housing › Lawn Care",
        "Utilities",
        "Utilities › Electric",
        "Utilities › Home Gas",
        "Utilities › Water"
    )

    private val budgets = mapOf(
        "Groceries" to 45000L,
        "Housing › Mortgage" to 150000L,
        "Housing › HOA" to 30000L,
        "Utilities › Electric" to 12000L,
        "Utilities › Home Gas" to 8000L
    )

    private val spending = mapOf(
        "Groceries" to 12580L,
        "Housing › Mortgage" to 150000L,
        "Housing › HOA" to 35000L,
        "Housing › Lawn Care" to 5000L,
        "Utilities › Electric" to 11000L,
        "Utilities › Home Gas" to 9000L,
        "Utilities › Water" to 5000L
    )

    private fun show(onEditBudget: (String, Long?) -> Unit = { _, _ -> }) {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 800.dp).padding(16.dp)) {
                        BudgetCategoryList(
                            categories = categories,
                            budgets = budgets,
                            spending = spending,
                            threshold = 80,
                            onEditBudget = onEditBudget
                        )
                    }
                }
            }
        }
    }

    @Test
    fun parentWithChildrenShowsOwnPill() {
        show()
        // Housing parent should have its own pill even though it has children
        compose.onNodeWithTag("budget-pill-Housing").assertExists()
    }

    @Test
    fun parentWithNoExplicitBudgetShowsSetPill() {
        // Create a test case where Transportation has children but NO explicit parent budget
        val testCategories = listOf(
            "Groceries",
            "Transportation",
            "Transportation › Gas",
            "Transportation › Maintenance"
        )

        val testBudgets = mapOf(
            "Groceries" to 45000L
        )

        val testSpending = mapOf(
            "Groceries" to 12580L,
            "Transportation › Gas" to 5000L
        )

        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 800.dp).padding(16.dp)) {
                        BudgetCategoryList(
                            categories = testCategories,
                            budgets = testBudgets,
                            spending = testSpending,
                            threshold = 80,
                            onEditBudget = { _, _ -> }
                        )
                    }
                }
            }
        }

        // Transportation parent should have a pill showing "Set" since it has no explicit budget
        compose.onNodeWithTag("budget-pill-Transportation").assertExists()
        compose.onNodeWithTag("budget-pill-Transportation").assertTextContains("Set")
    }

    @Test
    fun leafParentShowsItsOwnPill() {
        show()
        // Groceries is a leaf parent with a budget
        compose.onNodeWithTag("budget-pill-Groceries").assertExists()
    }

    @Test
    fun expandShowsChildrenWithShortNames() {
        show()
        compose.onNodeWithText("Utilities", useUnmergedTree = true).performClick()

        compose.onNodeWithText("Electric").assertExists()
        compose.onNodeWithText("Home Gas").assertExists()
        compose.onNodeWithText("Water").assertExists()
        compose.onNodeWithText("Utilities › Electric").assertDoesNotExist()

        val utilitiesBounds = compose.onNodeWithText("Utilities").fetchSemanticsNode().boundsInRoot
        val electricBounds = compose.onNodeWithText("Electric").fetchSemanticsNode().boundsInRoot
        val gasBounds = compose.onNodeWithText("Home Gas").fetchSemanticsNode().boundsInRoot
        val waterBounds = compose.onNodeWithText("Water").fetchSemanticsNode().boundsInRoot
        assertTrue("Utilities should appear before Electric", utilitiesBounds.top < electricBounds.top)
        assertTrue("Electric should appear before Home Gas", electricBounds.top < gasBounds.top)
        assertTrue("Home Gas should appear before Water", gasBounds.top < waterBounds.top)
    }

    @Test
    fun expandedChildrenShowPills() {
        show()
        compose.onNodeWithText("Utilities", useUnmergedTree = true).performClick()

        compose.onNodeWithTag("budget-pill-Utilities › Electric").assertExists()
        compose.onNodeWithTag("budget-pill-Utilities › Home Gas").assertExists()
        compose.onNodeWithTag("budget-pill-Utilities › Water").assertExists()
    }

    @Test
    fun parentWithChildrenHasPill() {
        show()
        // Utilities parent should have its own pill even though it has children
        compose.onNodeWithTag("budget-pill-Utilities").assertExists()
        compose.onNodeWithText("Utilities", useUnmergedTree = true).performClick()
        // Pill should still exist when expanded
        compose.onNodeWithTag("budget-pill-Utilities").assertExists()
    }

    @Test
    fun nOverBadgeAppearsWhenChildrenExceedBudget() {
        show()
        // Housing has HOA over budget (35000 > 30000), and Utilities has Home Gas over (9000 > 8000)
        // So both should show "1 over" badge
        compose.onAllNodesWithText("1 over").assertCountEquals(2)
    }

    @Test
    fun notBudgetedLineShownWhenUnbudgetedSpendingExists() {
        show()
        compose.onNodeWithText("Housing", useUnmergedTree = true).performClick()

        // Housing › Lawn Care has 5000 spending but no budget
        compose.onNodeWithText("Not budgeted: $ 50.00").assertExists()
    }

    @Test
    fun notBudgetedLineHiddenWhenNoUnbudgetedSpending() {
        // Create test data where all children have budgets
        val testCategories = listOf(
            "Utilities",
            "Utilities › Electric",
            "Utilities › Home Gas"
        )

        val testBudgets = mapOf(
            "Utilities › Electric" to 12000L,
            "Utilities › Home Gas" to 8000L
        )

        val testSpending = mapOf(
            "Utilities › Electric" to 11000L,
            "Utilities › Home Gas" to 9000L
        )

        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 800.dp).padding(16.dp)) {
                        BudgetCategoryList(
                            categories = testCategories,
                            budgets = testBudgets,
                            spending = testSpending,
                            threshold = 80,
                            onEditBudget = { _, _ -> }
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("Utilities", useUnmergedTree = true).performClick()

        // All children have budgets, so "Not budgeted" line should not appear
        compose.onNodeWithText("Not budgeted:").assertDoesNotExist()
    }

    @Test
    fun collapsedByDefault() {
        show()
        compose.onNodeWithTag("budget-pill-Utilities › Electric").assertDoesNotExist()

        compose.onNodeWithText("Utilities", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("budget-pill-Utilities › Electric").assertExists()
    }

    @Test
    fun pillOpensEditorForThatCategory() {
        var edited: Pair<String, Long?>? = null
        show { category, current -> edited = category to current }

        compose.onNodeWithTag("budget-pill-Groceries").performClick()

        assertEquals("Groceries" to 45000L, edited)
    }

    @Test
    fun childPillOpensEditorForFullCategory() {
        var edited: Pair<String, Long?>? = null
        show { category, current -> edited = category to current }

        compose.onNodeWithText("Utilities", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("budget-pill-Utilities › Electric").performClick()

        assertEquals("Utilities › Electric" to 12000L, edited)
    }

    @Test
    fun unsetPillShowsSet() {
        show()
        compose.onNodeWithText("Housing", useUnmergedTree = true).performClick()
        // Housing › Lawn Care has no budget, so its pill should show "Set"
        compose.onNodeWithTag("budget-pill-Housing › Lawn Care").assertTextContains("Set")
    }

    @Test
    fun setAndUnsetPillsHaveSameSize() {
        show()
        compose.onNodeWithText("Housing", useUnmergedTree = true).performClick()

        val mortgagePill = compose.onNodeWithTag("budget-pill-Housing › Mortgage").fetchSemanticsNode()
        val lawnCarePill = compose.onNodeWithTag("budget-pill-Housing › Lawn Care").fetchSemanticsNode()

        val mortgageBounds = mortgagePill.boundsInRoot
        val lawnCareBounds = lawnCarePill.boundsInRoot

        assertEquals("Set and unset pills should have the same width", mortgageBounds.width, lawnCareBounds.width, 0.1f)
        assertEquals("Set and unset pills should have the same height", mortgageBounds.height, lawnCareBounds.height, 0.1f)
    }

    @Test
    fun longAmountDoesNotWrapOrBreakHeight() {
        val longBudgets = budgets + ("Groceries" to 9_999_999L) // $99,999.99
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 800.dp).padding(16.dp)) {
                        BudgetCategoryList(
                            categories = categories,
                            budgets = longBudgets,
                            spending = spending,
                            threshold = 80,
                            onEditBudget = { _, _ -> }
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("Housing", useUnmergedTree = true).performClick()

        val groceriesPill = compose.onNodeWithTag("budget-pill-Groceries").fetchSemanticsNode()
        val lawnCarePill = compose.onNodeWithTag("budget-pill-Housing › Lawn Care").fetchSemanticsNode()

        val groceriesBounds = groceriesPill.boundsInRoot
        val lawnCareBounds = lawnCarePill.boundsInRoot

        assertEquals("Long amount pill should have the same height as unset pill", groceriesBounds.height, lawnCareBounds.height, 0.1f)
    }

    @Test
    fun overAllocatedShowsInRed() {
        // Set explicit parent budget lower than child budgets total
        val testCategories = listOf("Eat Out", "Eat Out › Lunch", "Eat Out › Dinner")
        val testBudgets = mapOf(
            "Eat Out" to 30000L, // Parent budget
            "Eat Out › Lunch" to 20000L,
            "Eat Out › Dinner" to 15000L  // Total = 35000, over by 5000
        )
        val testSpending = mapOf(
            "Eat Out › Lunch" to 18000L,
            "Eat Out › Dinner" to 12000L
        )

        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 800.dp).padding(16.dp)) {
                        BudgetCategoryList(
                            categories = testCategories,
                            budgets = testBudgets,
                            spending = testSpending,
                            threshold = 80,
                            onEditBudget = { _, _ -> }
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("Eat Out", useUnmergedTree = true).performClick()

        // Should show "Over-allocated by $ 50.00" in red
        compose.onNodeWithText("Over-allocated by", substring = true).assertExists()
        compose.onNodeWithText("$ 50.00", substring = true).assertExists()
    }

    @Test
    fun unallocatedShownWhenChildrenBelowParent() {
        // Set explicit parent budget higher than child budgets total
        val testCategories = listOf("Eat Out", "Eat Out › Lunch", "Eat Out › Dinner")
        val testBudgets = mapOf(
            "Eat Out" to 50000L, // Parent budget
            "Eat Out › Lunch" to 20000L,
            "Eat Out › Dinner" to 15000L  // Total = 35000, unallocated = 15000
        )
        val testSpending = mapOf(
            "Eat Out › Lunch" to 18000L,
            "Eat Out › Dinner" to 12000L
        )

        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 800.dp).padding(16.dp)) {
                        BudgetCategoryList(
                            categories = testCategories,
                            budgets = testBudgets,
                            spending = testSpending,
                            threshold = 80,
                            onEditBudget = { _, _ -> }
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("Eat Out", useUnmergedTree = true).performClick()

        // Should show "Unallocated: $ 150.00" (full text to avoid matching child pill with same amount)
        compose.onNodeWithText("Unallocated: $ 150.00").assertExists()
    }

    @Test
    fun budgetPillFitsFourDigitAmount() {
        val budgets = mapOf("Groceries" to 125000L)

        compose.setContent {
            WalletAtEaseTheme {
                Surface {
                    Box(Modifier.padding(16.dp)) {
                        BudgetCategoryList(
                            categories = listOf("Groceries"),
                            budgets = budgets,
                            spending = emptyMap(),
                            threshold = 80,
                            onEditBudget = { _, _ -> }
                        )
                    }
                }
            }
        }

        val node = compose.onNodeWithText("$ 1,250.00")
        node.assertExists()

        val textLayoutResults = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        node.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(textLayoutResults)

        // The pill text is maxLines = 1 with Ellipsis, so a too-narrow pill shows up as an ellipsized line.
        assertFalse("\"$ 1,250.00\" should not be ellipsized in the budget pill", textLayoutResults[0].isLineEllipsized(0))
    }
}
