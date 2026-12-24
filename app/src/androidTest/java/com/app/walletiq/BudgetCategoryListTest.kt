package com.app.walletiq

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.feature.budget.components.BudgetCategoryList
import com.app.walletiq.feature.budget.components.BudgetSection
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BudgetCategoryListTest {
    @get:Rule val compose = createComposeRule()

    @Test fun utilitiesChildrenRenderWithShortLabels() {
        compose.setContent {
            WalletIQTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 400.dp).padding(16.dp)) {
                        BudgetCategoryList(
                            sections = listOf(
                                BudgetSection(
                                    "Utilities",
                                    listOf("Utilities › Electric", "Utilities › Gas", "Utilities › Water")
                                )
                            ),
                            budgets = mapOf(
                                "Utilities" to 30000L,
                                "Utilities › Electric" to 12000L,
                                "Utilities › Gas" to 8000L,
                                "Utilities › Water" to 5000L
                            ),
                            used = mapOf(
                                "Utilities" to 25000L,
                                "Utilities › Electric" to 11000L,
                                "Utilities › Gas" to 9000L,
                                "Utilities › Water" to 5000L
                            ),
                            threshold = 80
                        )
                    }
                }
            }
        }

        // Parent should show full "Utilities" name
        compose.onNodeWithText("Utilities").assertExists()

        // Children should show short labels without "Utilities › " prefix
        compose.onNodeWithText("Electric").assertExists()
        compose.onNodeWithText("Gas").assertExists()
        compose.onNodeWithText("Water").assertExists()

        // Full labels should not exist
        compose.onNodeWithText("Utilities › Electric").assertDoesNotExist()

        // Verify vertical ordering: Utilities < Electric < Gas < Water
        val utilitiesBounds = compose.onNodeWithText("Utilities").fetchSemanticsNode().boundsInRoot
        val electricBounds = compose.onNodeWithText("Electric").fetchSemanticsNode().boundsInRoot
        val gasBounds = compose.onNodeWithText("Gas").fetchSemanticsNode().boundsInRoot
        val waterBounds = compose.onNodeWithText("Water").fetchSemanticsNode().boundsInRoot

        assertTrue(
            "Utilities should appear before Electric",
            utilitiesBounds.top < electricBounds.top
        )
        assertTrue(
            "Electric should appear before Gas",
            electricBounds.top < gasBounds.top
        )
        assertTrue(
            "Gas should appear before Water",
            gasBounds.top < waterBounds.top
        )
    }

    @Test fun eachUtilityRowShowsItsIconBadge() {
        compose.setContent {
            WalletIQTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 400.dp).padding(16.dp)) {
                        BudgetCategoryList(
                            sections = listOf(
                                BudgetSection(
                                    "Utilities",
                                    listOf("Utilities › Electric", "Utilities › Gas")
                                )
                            ),
                            budgets = mapOf(
                                "Utilities" to 20000L,
                                "Utilities › Electric" to 10000L,
                                "Utilities › Gas" to 8000L
                            ),
                            used = mapOf(
                                "Utilities" to 18000L,
                                "Utilities › Electric" to 10000L,
                                "Utilities › Gas" to 8000L
                            ),
                            threshold = 80
                        )
                    }
                }
            }
        }

        // Each utility row should have its icon badge (tagged for testability)
        compose.onNodeWithTag("utility-badge-Utilities").assertExists()
        compose.onNodeWithTag("utility-badge-Utilities › Electric").assertExists()
        compose.onNodeWithTag("utility-badge-Utilities › Gas").assertExists()
    }
}
