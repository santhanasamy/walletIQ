package com.sparkwave.walletatease

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.categories.LocalCategoryIcons
import com.sparkwave.walletatease.feature.settings.categories.ManageCategoriesScreen
import org.junit.Rule
import org.junit.Test

class ManageCategoriesScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun manageCategoriesScreen_showsExpenseCategories() {
        val categories = listOf(
            "Groceries",
            "Groceries › Produce",
            "Groceries › Household",
            "Housing",
            "Eat Out",
            "Eat Out › Breakfast"
        )

        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    ManageCategoriesScreen(
                        categories = categories,
                        categoryIcons = emptyMap(),
                        onOpenEditor = {},
                        onReorder = { _, _, _ -> }
                    )
                }
            }
        }

        // Verify top-level categories are displayed
        composeTestRule.onNodeWithText("Groceries").assertIsDisplayed()
        composeTestRule.onNodeWithText("Housing").assertIsDisplayed()
        composeTestRule.onNodeWithText("Eat Out").assertIsDisplayed()

        // Verify sub-categories are displayed as pills
        composeTestRule.onNodeWithText("Produce").assertIsDisplayed()
        composeTestRule.onNodeWithText("Household").assertIsDisplayed()
        composeTestRule.onNodeWithText("Breakfast").assertIsDisplayed()
    }

    @Test
    fun manageCategoriesScreen_showsCustomCategory() {
        val categories = listOf(
            "Groceries",
            "CustomCategory"
        )

        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    ManageCategoriesScreen(
                        categories = categories,
                        categoryIcons = emptyMap(),
                        onOpenEditor = {},
                        onReorder = { _, _, _ -> }
                    )
                }
            }
        }

        // Verify custom category is displayed with "Custom" tag
        composeTestRule.onNodeWithText("CustomCategory").assertIsDisplayed()
        composeTestRule.onNodeWithText("Custom").assertIsDisplayed()
    }

    @Test
    fun manageCategoriesScreen_showsCustomSubcategoryUnderBuiltInParent() {
        val categories = listOf(
            "Groceries",
            "Groceries › Produce",
            "Groceries › CustomSub"
        )

        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    ManageCategoriesScreen(
                        categories = categories,
                        categoryIcons = emptyMap(),
                        onOpenEditor = {},
                        onReorder = { _, _, _ -> }
                    )
                }
            }
        }

        // Verify built-in sub-category and custom sub-category both appear
        composeTestRule.onNodeWithText("Produce").assertIsDisplayed()
        composeTestRule.onNodeWithText("CustomSub").assertIsDisplayed()
    }

    @Test
    fun manageCategoriesScreen_searchFiltersCategories() {
        val categories = listOf(
            "Groceries",
            "Groceries › Produce",
            "Housing",
            "Eat Out"
        )

        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    ManageCategoriesScreen(
                        categories = categories,
                        categoryIcons = emptyMap(),
                        onOpenEditor = {},
                        onReorder = { _, _, _ -> }
                    )
                }
            }
        }

        // Click search icon to expand search field
        composeTestRule.onNodeWithContentDescription("Search").performClick()

        // Enter search text
        composeTestRule.onNodeWithText("Search categories").performTextInput("Grocer")

        // Verify only matching categories are shown
        composeTestRule.onNodeWithText("Groceries").assertIsDisplayed()
    }

    @Test
    fun manageCategoriesScreen_toggleToIncomeShowsIncomeTypes() {
        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    ManageCategoriesScreen(
                        categories = emptyList(),
                        categoryIcons = emptyMap(),
                        onOpenEditor = {},
                        onReorder = { _, _, _ -> }
                    )
                }
            }
        }

        // Click on the Income toggle
        composeTestRule.onNodeWithText("Income").performClick()

        // Verify income types are displayed
        composeTestRule.onNodeWithText("Salary").assertIsDisplayed()
    }

    @Test
    fun manageCategoriesScreen_reorderMode_togglesVisibility() {
        val categories = listOf(
            "Groceries",
            "Housing",
            "Eat Out"
        )

        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    ManageCategoriesScreen(
                        categories = categories,
                        categoryIcons = emptyMap(),
                        onOpenEditor = {},
                        onReorder = { _, _, _ -> }
                    )
                }
            }
        }

        // Verify reorder button is present
        composeTestRule.onNodeWithText("Reorder").assertIsDisplayed()

        // Click reorder
        composeTestRule.onNodeWithText("Reorder").performClick()

        // Verify done button appears
        composeTestRule.onNodeWithText("Done").assertIsDisplayed()
    }

    @Test
    fun manageCategoriesScreen_actionRow_displaysAllComponents() {
        val categories = listOf(
            "Groceries",
            "Housing",
            "Eat Out"
        )

        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    ManageCategoriesScreen(
                        categories = categories,
                        categoryIcons = emptyMap(),
                        onOpenEditor = {},
                        onReorder = { _, _, _ -> }
                    )
                }
            }
        }

        // Verify Reorder chip is displayed
        composeTestRule.onNodeWithText("Reorder").assertIsDisplayed()

        // Verify "Add New Category" chip with full text is displayed
        composeTestRule.onNodeWithText("Add New Category").assertIsDisplayed()

        // Verify Search button is displayed (by contentDescription)
        composeTestRule.onNodeWithContentDescription("Search").assertIsDisplayed()
    }

    @Test
    fun manageCategoriesScreen_actionRow_notClippedAt360dp() {
        val categories = listOf(
            "Groceries",
            "Housing"
        )

        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier.size(width = 360.dp, height = 800.dp)
                    ) {
                        ManageCategoriesScreen(
                            categories = categories,
                            categoryIcons = emptyMap(),
                            onOpenEditor = {},
                            onReorder = { _, _, _ -> }
                        )
                    }
                }
            }
        }

        // All action row components should still be visible at 360dp width
        composeTestRule.onNodeWithText("Reorder").assertIsDisplayed()
        composeTestRule.onNodeWithText("Add New Category").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Search").assertIsDisplayed()
    }
}
