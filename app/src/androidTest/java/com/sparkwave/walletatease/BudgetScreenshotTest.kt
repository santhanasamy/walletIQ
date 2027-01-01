package com.sparkwave.walletatease

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.BudgetChild
import com.sparkwave.walletatease.core.model.BudgetGroup
import com.sparkwave.walletatease.core.model.budgetGroups
import com.sparkwave.walletatease.core.model.budgetSpending
import com.sparkwave.walletatease.feature.budget.BudgetScreen
import com.sparkwave.walletatease.feature.budget.components.BudgetCategoryList
import com.sparkwave.walletatease.feature.transactioneditor.OverAllocationDialog
import com.sparkwave.walletatease.feature.transactioneditor.OverAllocationWarning
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * Captures budget screenshots with real data showing over-allocation, expanded views,
 * and various budget states in both light and dark modes.
 */
@RunWith(AndroidJUnit4::class)
class BudgetScreenshotTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private fun captureScreenshot(filename: String): File {
        composeTestRule.waitForIdle()
        Thread.sleep(200) // Allow animations to settle

        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val outputDir = context.getExternalFilesDir(null)
        val file = File(outputDir, filename)

        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        return file
    }

    @Test
    fun budgetTab_overAllocated_expanded_light() {
        val categories = listOf(
            "Eat Out",
            "Eat Out › Lunch",
            "Eat Out › Dinner",
            "Groceries"
        )

        val budgets = mapOf(
            "Eat Out" to 30000L,  // Parent budget $300
            "Eat Out › Lunch" to 50000L,  // Over-allocated: $500 > $300
            "Eat Out › Dinner" to 15000L,
            "Groceries" to 45000L
        )

        val spending = mapOf(
            "Eat Out › Lunch" to 48000L,
            "Eat Out › Dinner" to 12000L,
            "Groceries" to 40000L
        )

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.padding(16.dp)) {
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

        // Expand Eat Out to show over-allocation
        composeTestRule.onNodeWithText("Eat Out").performClick()
        composeTestRule.waitForIdle()

        captureScreenshot("budget_over_allocated_expanded_light.png")
    }

    @Test
    fun budgetTab_overAllocated_expanded_dark() {
        val categories = listOf(
            "Eat Out",
            "Eat Out › Lunch",
            "Eat Out › Dinner",
            "Groceries"
        )

        val budgets = mapOf(
            "Eat Out" to 30000L,
            "Eat Out › Lunch" to 50000L,
            "Eat Out › Dinner" to 15000L,
            "Groceries" to 45000L
        )

        val spending = mapOf(
            "Eat Out › Lunch" to 48000L,
            "Eat Out › Dinner" to 12000L,
            "Groceries" to 40000L
        )

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
                Surface {
                    Box(Modifier.padding(16.dp)) {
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

        // Expand Eat Out to show over-allocation
        composeTestRule.onNodeWithText("Eat Out").performClick()
        composeTestRule.waitForIdle()

        captureScreenshot("budget_over_allocated_expanded_dark.png")
    }

    @Test
    fun overAllocationDialog_light() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                OverAllocationDialog(
                    warning = OverAllocationWarning(
                        parentCategory = "Eat Out",
                        overBy = 20000L,  // $200
                        allocated = 65000L,  // $650
                        parentBudget = 30000L  // $300
                    ),
                    onSaveAnyway = {},
                    onCancel = {}
                )
            }
        }

        captureScreenshot("over_allocation_dialog_light.png")
    }

    @Test
    fun overAllocationDialog_dark() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
                OverAllocationDialog(
                    warning = OverAllocationWarning(
                        parentCategory = "Eat Out",
                        overBy = 20000L,
                        allocated = 65000L,
                        parentBudget = 30000L
                    ),
                    onSaveAnyway = {},
                    onCancel = {}
                )
            }
        }

        captureScreenshot("over_allocation_dialog_dark.png")
    }
}
