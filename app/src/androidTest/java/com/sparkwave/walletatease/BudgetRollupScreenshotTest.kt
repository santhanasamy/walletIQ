package com.sparkwave.walletatease

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.BudgetChild
import com.sparkwave.walletatease.core.model.BudgetGroup
import com.sparkwave.walletatease.core.model.budgetGroups
import com.sparkwave.walletatease.core.ui.components.BudgetGroupRow
import com.sparkwave.walletatease.feature.budget.components.BudgetCategoryList
import com.sparkwave.walletatease.feature.categories.LocalCategoryIcons
import com.sparkwave.walletatease.feature.settings.categories.ManageCategoriesScreen
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.io.FileOutputStream

class BudgetRollupScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun saveBitmap(bitmap: Bitmap, filename: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.getExternalFilesDir(null), filename)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    // Test data with realistic budgets and spending
    private val categories = listOf(
        "Groceries",
        "Housing",
        "Housing › Mortgage",
        "Housing › HOA",
        "Housing › Lawn Care",
        "Eat Out",
        "Eat Out › Breakfast",
        "Eat Out › Lunch",
        "Eat Out › Dinner"
    )

    private val budgets = mapOf(
        "Groceries" to 45000L,
        "Housing › Mortgage" to 150000L,
        "Housing › HOA" to 30000L,
        "Eat Out › Breakfast" to 10000L,
        "Eat Out › Lunch" to 15000L
    )

    private val spending = mapOf(
        "Groceries" to 38500L,
        "Housing › Mortgage" to 150000L,
        "Housing › HOA" to 35000L, // Over budget
        "Housing › Lawn Care" to 5000L, // Unbudgeted
        "Eat Out › Breakfast" to 9500L,
        "Eat Out › Lunch" to 12000L,
        "Eat Out › Dinner" to 8000L // Unbudgeted
    )

    @Test
    fun homeBudgetProgress_light_collapsed() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 600.dp).padding(16.dp)) {
                        PanelCard {
                            SectionTitle("Budget Progress")

                            val groups = budgetGroups(budgets, spending, categories, 1)
                                .filter { it.limit > 0 }

                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                groups.forEach { group ->
                                    BudgetGroupRow(
                                        group = group,
                                        threshold = 80
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "home_budget_progress_light_collapsed.png")
    }

    @Test
    fun homeBudgetProgress_dark_collapsed() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 600.dp).padding(16.dp)) {
                        PanelCard {
                            SectionTitle("Budget Progress")

                            val groups = budgetGroups(budgets, spending, categories, 1)
                                .filter { it.limit > 0 }

                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                groups.forEach { group ->
                                    BudgetGroupRow(
                                        group = group,
                                        threshold = 80
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "home_budget_progress_dark_collapsed.png")
    }

    @Test
    fun homeBudgetProgress_light_expanded() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 800.dp).padding(16.dp)) {
                        PanelCard {
                            SectionTitle("Budget Progress")

                            val groups = budgetGroups(budgets, spending, categories, 1)
                                .filter { it.limit > 0 }

                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                groups.forEach { group ->
                                    BudgetGroupRow(
                                        group = group,
                                        threshold = 80
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Expand Housing
        composeTestRule.onNodeWithText("Housing").performClick()
        composeTestRule.waitForIdle()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "home_budget_progress_light_expanded.png")
    }

    @Test
    fun homeBudgetProgress_dark_expanded() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 800.dp).padding(16.dp)) {
                        PanelCard {
                            SectionTitle("Budget Progress")

                            val groups = budgetGroups(budgets, spending, categories, 1)
                                .filter { it.limit > 0 }

                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                groups.forEach { group ->
                                    BudgetGroupRow(
                                        group = group,
                                        threshold = 80
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Expand Housing
        composeTestRule.onNodeWithText("Housing").performClick()
        composeTestRule.waitForIdle()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "home_budget_progress_dark_expanded.png")
    }

    @Test
    fun reportsBudgetVsActual_light() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 800.dp).padding(16.dp)) {
                        PanelCard {
                            SectionTitle("Budget vs Actual (3 months)")

                            val groups = budgetGroups(budgets, spending, categories, 3)
                                .filter { it.limit > 0 }

                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                groups.forEach { group ->
                                    BudgetGroupRow(
                                        group = group,
                                        threshold = 80
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "reports_budget_vs_actual_light.png")
    }

    @Test
    fun reportsBudgetVsActual_dark() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 800.dp).padding(16.dp)) {
                        PanelCard {
                            SectionTitle("Budget vs Actual (3 months)")

                            val groups = budgetGroups(budgets, spending, categories, 3)
                                .filter { it.limit > 0 }

                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                groups.forEach { group ->
                                    BudgetGroupRow(
                                        group = group,
                                        threshold = 80
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "reports_budget_vs_actual_dark.png")
    }

    @Test
    fun budgetTab_light_collapsed() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 800.dp).padding(16.dp)) {
                        PanelCard {
                            BudgetCategoryList(
                                categories = categories,
                                budgets = budgets,
                                spending = spending,
                                threshold = 80,
                                onEditBudget = { _, _ -> }
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "budget_tab_light_collapsed.png")
    }

    @Test
    fun budgetTab_dark_collapsed() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 800.dp).padding(16.dp)) {
                        PanelCard {
                            BudgetCategoryList(
                                categories = categories,
                                budgets = budgets,
                                spending = spending,
                                threshold = 80,
                                onEditBudget = { _, _ -> }
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "budget_tab_dark_collapsed.png")
    }

    @Test
    fun budgetTab_light_expanded() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 1000.dp).padding(16.dp)) {
                        PanelCard {
                            BudgetCategoryList(
                                categories = categories,
                                budgets = budgets,
                                spending = spending,
                                threshold = 80,
                                onEditBudget = { _, _ -> }
                            )
                        }
                    }
                }
            }
        }

        // Expand Housing and Eat Out
        composeTestRule.onNodeWithText("Housing").performClick()
        composeTestRule.onNodeWithText("Eat Out").performClick()
        composeTestRule.waitForIdle()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "budget_tab_light_expanded.png")
    }

    @Test
    fun budgetTab_dark_expanded() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.size(width = 390.dp, height = 1000.dp).padding(16.dp)) {
                        PanelCard {
                            BudgetCategoryList(
                                categories = categories,
                                budgets = budgets,
                                spending = spending,
                                threshold = 80,
                                onEditBudget = { _, _ -> }
                            )
                        }
                    }
                }
            }
        }

        // Expand Housing and Eat Out
        composeTestRule.onNodeWithText("Housing").performClick()
        composeTestRule.onNodeWithText("Eat Out").performClick()
        composeTestRule.waitForIdle()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "budget_tab_dark_expanded.png")
    }
}
