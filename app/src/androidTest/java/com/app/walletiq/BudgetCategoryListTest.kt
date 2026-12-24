package com.app.walletiq

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.feature.budget.components.BudgetCategoryList
import com.app.walletiq.feature.budget.components.BudgetSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BudgetCategoryListTest {
    @get:Rule val compose = createComposeRule()

    private val sections = listOf(
        BudgetSection("Groceries", emptyList()),
        BudgetSection("Housing", emptyList()),
        BudgetSection("Utilities", listOf("Utilities › Electric", "Utilities › Gas", "Utilities › Water"))
    )
    private val budgets = mapOf(
        "Groceries" to 45000L,
        "Utilities › Electric" to 12000L,
        "Utilities › Gas" to 8000L,
        "Utilities › Water" to 5000L
    )
    private val used = mapOf(
        "Groceries" to 12580L,
        "Utilities" to 25000L,
        "Utilities › Electric" to 11000L,
        "Utilities › Gas" to 9000L,
        "Utilities › Water" to 5000L
    )

    private fun show(onEditBudget: (String, Long?) -> Unit = { _, _ -> }) {
        compose.setContent {
            WalletIQTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 800.dp).padding(16.dp)) {
                        BudgetCategoryList(sections, budgets, used, threshold = 80, onEditBudget = onEditBudget)
                    }
                }
            }
        }
    }

    @Test fun utilitiesChildrenRenderWithShortLabels() {
        show()
        compose.onNodeWithTag("budget-section-Utilities").performClick()

        compose.onNodeWithText("Utilities").assertExists()
        compose.onNodeWithText("Electric").assertExists()
        compose.onNodeWithText("Gas").assertExists()
        compose.onNodeWithText("Water").assertExists()
        compose.onNodeWithText("Utilities › Electric").assertDoesNotExist()

        val utilitiesBounds = compose.onNodeWithText("Utilities").fetchSemanticsNode().boundsInRoot
        val electricBounds = compose.onNodeWithText("Electric").fetchSemanticsNode().boundsInRoot
        val gasBounds = compose.onNodeWithText("Gas").fetchSemanticsNode().boundsInRoot
        val waterBounds = compose.onNodeWithText("Water").fetchSemanticsNode().boundsInRoot
        assertTrue("Utilities should appear before Electric", utilitiesBounds.top < electricBounds.top)
        assertTrue("Electric should appear before Gas", electricBounds.top < gasBounds.top)
        assertTrue("Gas should appear before Water", gasBounds.top < waterBounds.top)
    }

    @Test fun eachUtilityRowShowsItsIconBadge() {
        show()
        compose.onNodeWithTag("budget-section-Utilities").performClick()

        // The header row is clickable, so its badge is merged into it; look in the unmerged tree
        compose.onNodeWithTag("utility-badge-Utilities", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("utility-badge-Utilities › Electric").assertExists()
        compose.onNodeWithTag("utility-badge-Utilities › Gas").assertExists()
    }

    @Test fun utilitiesCollapsedByDefault() {
        show()
        compose.onNodeWithTag("budget-pill-Utilities › Electric").assertDoesNotExist()

        compose.onNodeWithTag("budget-section-Utilities").performClick()
        compose.onNodeWithTag("budget-pill-Utilities › Electric").assertExists()
    }

    @Test fun parentWithChildrenHasNoPill() {
        show()
        compose.onNodeWithTag("budget-pill-Utilities").assertDoesNotExist()
        compose.onNodeWithTag("budget-section-Utilities").performClick()
        compose.onNodeWithTag("budget-pill-Utilities").assertDoesNotExist()
    }

    @Test fun pillOpensEditorForThatCategory() {
        var edited: Pair<String, Long?>? = null
        show { category, current -> edited = category to current }

        compose.onNodeWithTag("budget-pill-Groceries").performClick()

        assertEquals("Groceries" to 45000L, edited)
    }

    @Test fun unsetPillShowsSet() {
        show()
        compose.onNodeWithText("Set", substring = true).assertExists()
    }

    @Test fun setAndUnsetPillsHaveSameSize() {
        show()
        compose.onNodeWithTag("budget-section-Utilities").performClick()

        val groceriesPill = compose.onNodeWithTag("budget-pill-Groceries").fetchSemanticsNode()
        val housingPill = compose.onNodeWithTag("budget-pill-Housing").fetchSemanticsNode()

        val groceriesBounds = groceriesPill.boundsInRoot
        val housingBounds = housingPill.boundsInRoot

        assertEquals("Set and unset pills should have the same width", groceriesBounds.width, housingBounds.width, 0.1f)
        assertEquals("Set and unset pills should have the same height", groceriesBounds.height, housingBounds.height, 0.1f)
    }

    @Test fun longAmountDoesNotWrapOrBreakHeight() {
        val longBudgets = budgets + ("Groceries" to 9_999_999L) // $99,999.99
        compose.setContent {
            WalletIQTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 800.dp).padding(16.dp)) {
                        BudgetCategoryList(sections, longBudgets, used, threshold = 80, onEditBudget = { _, _ -> })
                    }
                }
            }
        }

        val groceriesPill = compose.onNodeWithTag("budget-pill-Groceries").fetchSemanticsNode()
        val housingPill = compose.onNodeWithTag("budget-pill-Housing").fetchSemanticsNode()

        val groceriesBounds = groceriesPill.boundsInRoot
        val housingBounds = housingPill.boundsInRoot

        assertEquals("Long amount pill should have the same height as unset pill", groceriesBounds.height, housingBounds.height, 0.1f)
    }
}
