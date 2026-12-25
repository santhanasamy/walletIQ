package com.app.walletiq

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.feature.categories.LocalCategoryIcons
import com.app.walletiq.feature.settings.SettingsScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsScreenNavigationTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun settingsScreen_showsTopBarWithBackButton() {
        var backClicked = false

        composeTestRule.setContent {
            WalletIQTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    SettingsScreen(
                        page = 0,
                        onPage = {},
                        onBack = { backClicked = true },
                        categories = emptyList(),
                        categoryIcons = emptyMap(),
                        iconOverrides = emptySet(),
                        rules = emptyMap(),
                        threshold = 80,
                        onThreshold = {},
                        onExport = {},
                        categoryEditorState = null,
                        onOpenCategoryEditor = {},
                        onCloseCategoryEditor = {},
                        onSaveCategory = { _, _, _, _, callback -> callback(null) },
                        onDeleteCategory = {},
                        onChangeIcon = { _, _, callback -> callback(null) },
                        onResetIcon = {},
                        onAddRule = {},
                        onToggleRule = { _, _ -> },
                        onEditRule = {},
                        onDeleteRule = {},
                        onBackup = {},
                        onRestore = {},
                        onBudgets = {},
                        onReorder = { _, _, _ -> },
                        feedback = SnackbarHostState()
                    )
                }
            }
        }

        // Verify top bar title is displayed
        composeTestRule.onNodeWithText("Settings").assertIsDisplayed()

        // Verify back button is present
        composeTestRule.onNodeWithContentDescription("Back").assertIsDisplayed()

        // Click back button
        composeTestRule.onNodeWithContentDescription("Back").performClick()

        // Verify callback was invoked
        assertTrue(backClicked)
    }

    @Test
    fun settingsScreen_subPageShowsTopBarWithBackButton() {
        var backClicked = false

        composeTestRule.setContent {
            WalletIQTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    SettingsScreen(
                        page = 2, // PAGE_CATEGORIES
                        onPage = {},
                        onBack = { backClicked = true },
                        categories = emptyList(),
                        categoryIcons = emptyMap(),
                        iconOverrides = emptySet(),
                        rules = emptyMap(),
                        threshold = 80,
                        onThreshold = {},
                        onExport = {},
                        categoryEditorState = null,
                        onOpenCategoryEditor = {},
                        onCloseCategoryEditor = {},
                        onSaveCategory = { _, _, _, _, callback -> callback(null) },
                        onDeleteCategory = {},
                        onChangeIcon = { _, _, callback -> callback(null) },
                        onResetIcon = {},
                        onAddRule = {},
                        onToggleRule = { _, _ -> },
                        onEditRule = {},
                        onDeleteRule = {},
                        onBackup = {},
                        onRestore = {},
                        onBudgets = {},
                        onReorder = { _, _, _ -> },
                        feedback = SnackbarHostState()
                    )
                }
            }
        }

        // Verify top bar title is displayed
        composeTestRule.onNodeWithText("Manage Categories").assertIsDisplayed()

        // Verify back button is present (not "Back to Settings" text button)
        composeTestRule.onNodeWithContentDescription("Back").assertIsDisplayed()

        // Click back button
        composeTestRule.onNodeWithContentDescription("Back").performClick()

        // Verify callback was invoked
        assertTrue(backClicked)
    }
}
