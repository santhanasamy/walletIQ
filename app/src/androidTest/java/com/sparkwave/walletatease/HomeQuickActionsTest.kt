package com.sparkwave.walletatease

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.home.components.HomeQuickActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

class HomeQuickActionsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun at360DpButtonsInEachRowAreSameWidthAndRowSpansFullWidth() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 360.dp, height = 200.dp)) {
                        HomeQuickActions(
                            expense = {},
                            income = {},
                            reports = {},
                            budgets = {}
                        )
                    }
                }
            }
        }

        // At 360dp, layout should be 2×2 grid
        val expenseNode = compose.onNodeWithText("Add expense")
        val incomeNode = compose.onNodeWithText("Add income")
        val reportsNode = compose.onNodeWithText("View reports")
        val budgetsNode = compose.onNodeWithText("Manage budgets")

        val expenseBounds = expenseNode.fetchSemanticsNode().boundsInRoot
        val incomeBounds = incomeNode.fetchSemanticsNode().boundsInRoot
        val reportsBounds = reportsNode.fetchSemanticsNode().boundsInRoot
        val budgetsBounds = budgetsNode.fetchSemanticsNode().boundsInRoot

        // First row: expense and income should have same width (±1 dp)
        val expenseWidth = expenseBounds.width
        val incomeWidth = incomeBounds.width
        val tolerance = compose.density.run { 1.dp.toPx() }
        assertTrue(
            "First row buttons should have same width: expense=$expenseWidth, income=$incomeWidth",
            abs(expenseWidth - incomeWidth) <= tolerance
        )

        // Second row: reports and budgets should have same width (±1 dp)
        val reportsWidth = reportsBounds.width
        val budgetsWidth = budgetsBounds.width
        assertTrue(
            "Second row buttons should have same width: reports=$reportsWidth, budgets=$budgetsWidth",
            abs(reportsWidth - budgetsWidth) <= tolerance
        )

        // Each row should span full width (±1 dp)
        val expectedRowWidthPx = compose.density.run { 360.dp.toPx() }
        val firstRowActualSpan = incomeBounds.right - expenseBounds.left
        val secondRowActualSpan = budgetsBounds.right - reportsBounds.left
        assertTrue(
            "First row width should be ~${expectedRowWidthPx}px: actual=$firstRowActualSpan",
            abs(firstRowActualSpan - expectedRowWidthPx) <= tolerance
        )
        assertTrue(
            "Second row width should be ~${expectedRowWidthPx}px: actual=$secondRowActualSpan",
            abs(secondRowActualSpan - expectedRowWidthPx) <= tolerance
        )
    }

    @Test fun at320DpButtonsAreEqualWidthAndManageBudgetsDoesNotOverflow() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 320.dp, height = 200.dp)) {
                        HomeQuickActions(
                            expense = {},
                            income = {},
                            reports = {},
                            budgets = {}
                        )
                    }
                }
            }
        }

        // At 320dp (actual phone width after ScreenContent padding), layout should be 2×2 grid
        val expenseNode = compose.onNodeWithText("Add expense")
        val incomeNode = compose.onNodeWithText("Add income")
        val reportsNode = compose.onNodeWithText("View reports")
        val budgetsNode = compose.onNodeWithText("Manage budgets")

        val expenseBounds = expenseNode.fetchSemanticsNode().boundsInRoot
        val incomeBounds = incomeNode.fetchSemanticsNode().boundsInRoot
        val reportsBounds = reportsNode.fetchSemanticsNode().boundsInRoot
        val budgetsBounds = budgetsNode.fetchSemanticsNode().boundsInRoot

        // All buttons in each row should have equal width
        val tolerance = compose.density.run { 1.dp.toPx() }
        assertTrue(
            "First row buttons should have equal width at 320dp",
            abs(expenseBounds.width - incomeBounds.width) <= tolerance
        )
        assertTrue(
            "Second row buttons should have equal width at 320dp",
            abs(reportsBounds.width - budgetsBounds.width) <= tolerance
        )

        // "Manage budgets" should not be ellipsized (fully visible at 320dp)
        val budgetTextNode = compose.onNodeWithText("Manage budgets", useUnmergedTree = true)
        val textLayoutResults = mutableListOf<TextLayoutResult>()
        budgetTextNode.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(textLayoutResults)
        val layoutResult = textLayoutResults.firstOrNull()
        val isEllipsized = layoutResult?.isLineEllipsized(0) ?: false
        assertFalse("\"Manage budgets\" should not be ellipsized at 320dp", isEllipsized)
    }

    @Test fun at700DpAllFourButtonsSitInOneRow() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Box(Modifier.requiredSize(width = 700.dp, height = 100.dp)) {
                    HomeQuickActions(
                        expense = {},
                        income = {},
                        reports = {},
                        budgets = {}
                    )
                }
            }
        }

        val expenseBounds = compose.onNodeWithText("Add expense").fetchSemanticsNode().boundsInRoot
        val incomeBounds = compose.onNodeWithText("Add income").fetchSemanticsNode().boundsInRoot
        val reportsBounds = compose.onNodeWithText("View reports").fetchSemanticsNode().boundsInRoot
        val budgetsBounds = compose.onNodeWithText("Manage budgets").fetchSemanticsNode().boundsInRoot

        // All buttons should have roughly the same Y position (single row)
        val yPositions = listOf(expenseBounds.top, incomeBounds.top, reportsBounds.top, budgetsBounds.top)
        val minY = yPositions.minOrNull()!!
        val maxY = yPositions.maxOrNull()!!
        assertTrue(
            "All buttons should be in one row: Y positions=$yPositions",
            abs(maxY - minY) < 2f
        )
    }

    @Test fun eachButtonFiresItsCallback() {
        var expenseCalled = false
        var incomeCalled = false
        var reportsCalled = false
        var budgetsCalled = false

        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    HomeQuickActions(
                        expense = { expenseCalled = true },
                        income = { incomeCalled = true },
                        reports = { reportsCalled = true },
                        budgets = { budgetsCalled = true }
                    )
                }
            }
        }

        compose.onNodeWithText("Add expense").performClick()
        assertTrue("expense callback should be called", expenseCalled)

        compose.onNodeWithText("Add income").performClick()
        assertTrue("income callback should be called", incomeCalled)

        compose.onNodeWithText("View reports").performClick()
        assertTrue("reports callback should be called", reportsCalled)

        compose.onNodeWithText("Manage budgets").performClick()
        assertTrue("budgets callback should be called", budgetsCalled)
    }
}
