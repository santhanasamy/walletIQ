package com.sparkwave.walletatease

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.BudgetChild
import com.sparkwave.walletatease.core.model.BudgetGroup
import com.sparkwave.walletatease.core.ui.components.BudgetGroupRow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class BudgetGroupRowTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun leafGroupHasNoExpandAffordance() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.padding(16.dp)) {
                        BudgetGroupRow(
                            group = BudgetGroup(
                                parent = "Groceries",
                                limit = 45000L,
                                allocated = 0L,
                                unallocated = 0L,
                                spent = 12580L,
                                unbudgetedSpent = 0L,
                                children = emptyList(),
                                overCount = 0,
                                hasChildren = false
                            ),
                            threshold = 80
                        )
                    }
                }
            }
        }

        // Leaf group should not have expand arrow
        compose.onNodeWithText("Groceries").assertExists()
        // Should show amount directly, not be clickable to expand
        compose.onNodeWithText("$ 125.80 of $ 450.00").assertExists()
    }

    @Test
    fun parentGroupExpandsToShowChildren() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.padding(16.dp)) {
                        BudgetGroupRow(
                            group = BudgetGroup(
                                parent = "Utilities",
                                limit = 20000L,
                                allocated = 0L,
                                unallocated = 0L,
                                spent = 20000L,
                                unbudgetedSpent = 5000L,
                                children = listOf(
                                    BudgetChild("Electric", 12000L, 11000L),
                                    BudgetChild("Home Gas", 8000L, 9000L)
                                ),
                                overCount = 1,
                                hasChildren = true
                            ),
                            threshold = 80
                        )
                    }
                }
            }
        }

        // Initially collapsed, children hidden
        compose.onNodeWithText("Utilities").assertExists()
        compose.onNodeWithText("Electric").assertDoesNotExist()
        compose.onNodeWithText("Home Gas").assertDoesNotExist()

        // Click to expand
        compose.onNodeWithText("Utilities").performClick()

        // Children should now be visible
        compose.onNodeWithText("Electric").assertExists()
        compose.onNodeWithText("Home Gas").assertExists()
    }

    @Test
    fun expandedChildrenCanBeCollapsed() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.padding(16.dp)) {
                        BudgetGroupRow(
                            group = BudgetGroup(
                                parent = "Utilities",
                                limit = 20000L,
                                allocated = 0L,
                                unallocated = 0L,
                                spent = 20000L,
                                unbudgetedSpent = 0L,
                                children = listOf(
                                    BudgetChild("Electric", 12000L, 11000L),
                                    BudgetChild("Home Gas", 8000L, 9000L)
                                ),
                                overCount = 1,
                                hasChildren = true
                            ),
                            threshold = 80
                        )
                    }
                }
            }
        }

        // Expand
        compose.onNodeWithText("Utilities").performClick()
        compose.onNodeWithText("Electric").assertExists()

        // Collapse
        compose.onNodeWithText("Utilities").performClick()
        compose.onNodeWithText("Electric").assertDoesNotExist()
    }

    @Test
    fun nOverBadgeShownWhenChildrenExceedBudget() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.padding(16.dp)) {
                        BudgetGroupRow(
                            group = BudgetGroup(
                                parent = "Housing",
                                limit = 180000L,
                                allocated = 0L,
                                unallocated = 0L,
                                spent = 185000L,
                                unbudgetedSpent = 0L,
                                children = listOf(
                                    BudgetChild("Mortgage", 150000L, 150000L),
                                    BudgetChild("HOA", 30000L, 35000L)
                                ),
                                overCount = 1,
                                hasChildren = true
                            ),
                            threshold = 80
                        )
                    }
                }
            }
        }

        // Badge should show "1 over"
        compose.onNodeWithText("1 over").assertExists()
    }

    @Test
    fun nOverBadgeShowsCorrectCountForMultipleOverBudget() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.padding(16.dp)) {
                        BudgetGroupRow(
                            group = BudgetGroup(
                                parent = "Utilities",
                                limit = 30000L,
                                allocated = 0L,
                                unallocated = 0L,
                                spent = 32000L,
                                unbudgetedSpent = 0L,
                                children = listOf(
                                    BudgetChild("Electric", 12000L, 13000L),
                                    BudgetChild("Home Gas", 8000L, 9000L),
                                    BudgetChild("Water", 10000L, 10000L)
                                ),
                                overCount = 2,
                                hasChildren = true
                            ),
                            threshold = 80
                        )
                    }
                }
            }
        }

        // Badge should show "2 over"
        compose.onNodeWithText("2 over").assertExists()
    }

    @Test
    fun notBudgetedLineShownWhenUnbudgetedSpendingExists() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.padding(16.dp)) {
                        BudgetGroupRow(
                            group = BudgetGroup(
                                parent = "Housing",
                                limit = 180000L,
                                allocated = 0L,
                                unallocated = 0L,
                                spent = 180000L,
                                unbudgetedSpent = 5000L,
                                children = listOf(
                                    BudgetChild("Mortgage", 150000L, 150000L),
                                    BudgetChild("HOA", 30000L, 30000L)
                                ),
                                overCount = 0,
                                hasChildren = true
                            ),
                            threshold = 80
                        )
                    }
                }
            }
        }

        // Initially collapsed, "Not budgeted" line should not be visible
        compose.onNodeWithText("Not budgeted: $ 50.00").assertDoesNotExist()

        // Expand
        compose.onNodeWithText("Housing").performClick()

        // Now "Not budgeted" line should be visible
        compose.onNodeWithText("Not budgeted: $ 50.00").assertExists()
    }

    @Test
    fun notBudgetedLineHiddenWhenUnbudgetedSpendingIsZero() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.padding(16.dp)) {
                        BudgetGroupRow(
                            group = BudgetGroup(
                                parent = "Housing",
                                limit = 180000L,
                                allocated = 0L,
                                unallocated = 0L,
                                spent = 180000L,
                                unbudgetedSpent = 0L,
                                children = listOf(
                                    BudgetChild("Mortgage", 150000L, 150000L),
                                    BudgetChild("HOA", 30000L, 30000L)
                                ),
                                overCount = 0,
                                hasChildren = true
                            ),
                            threshold = 80
                        )
                    }
                }
            }
        }

        // Expand
        compose.onNodeWithText("Housing").performClick()

        // "Not budgeted" line should not be visible
        compose.onNodeWithText("Not budgeted:").assertDoesNotExist()
    }

    @Test
    fun childTrailingSlotRendersForEachChild() {
        var clickedChild: String? = null

        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.padding(16.dp)) {
                        BudgetGroupRow(
                            group = BudgetGroup(
                                parent = "Utilities",
                                limit = 20000L,
                                allocated = 0L,
                                unallocated = 0L,
                                spent = 20000L,
                                unbudgetedSpent = 0L,
                                children = listOf(
                                    BudgetChild("Electric", 12000L, 11000L),
                                    BudgetChild("Home Gas", 8000L, 9000L)
                                ),
                                overCount = 0,
                                hasChildren = true
                            ),
                            threshold = 80,
                            childTrailing = { childName, fullCategory ->
                                androidx.compose.material3.TextButton(onClick = { clickedChild = fullCategory }) {
                                    androidx.compose.material3.Text("Edit $childName")
                                }
                            }
                        )
                    }
                }
            }
        }

        // Expand to show children
        compose.onNodeWithText("Utilities").performClick()

        // Child trailing buttons should be visible
        compose.onNodeWithText("Edit Electric").assertExists()
        compose.onNodeWithText("Edit Home Gas").assertExists()

        // Click one
        compose.onNodeWithText("Edit Electric").performClick()
        assertEquals("Utilities › Electric", clickedChild)
    }
}
