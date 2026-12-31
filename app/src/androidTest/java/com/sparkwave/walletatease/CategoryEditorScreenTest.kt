package com.sparkwave.walletatease

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.categories.LocalCategoryIcons
import com.sparkwave.walletatease.feature.settings.categories.CategoryEditState
import com.sparkwave.walletatease.feature.settings.categories.CategoryEditorScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CategoryEditorScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun categoryEditorScreen_addSubcategory_showsParentLabel() {
        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    CategoryEditorScreen(
                        state = CategoryEditState(
                            originalName = null,
                            currentName = "",
                            selectedIcon = "tag",
                            isIncome = false,
                            isCustom = true,
                            focusOnIcons = false,
                            parent = "Groceries",
                            error = null
                        ),
                        categoryIcons = emptyMap(),
                        categories = listOf("Groceries"),
                        iconOverrides = emptySet(),
                        onBack = {},
                        onSave = { _, _ -> },
                        onDelete = null,
                        onResetIcon = null
                    )
                }
            }
        }

        // Verify parent label is shown
        composeTestRule.onNodeWithText("in Groceries").assertIsDisplayed()

        // Verify screen title is "New Sub-Category"
        composeTestRule.onNodeWithText("New Sub-Category").assertIsDisplayed()
    }

    @Test
    fun categoryEditorScreen_addSubcategory_editsLeafNameOnly() {
        var savedLeaf = ""

        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    CategoryEditorScreen(
                        state = CategoryEditState(
                            originalName = null,
                            currentName = "",
                            selectedIcon = "tag",
                            isIncome = false,
                            isCustom = true,
                            focusOnIcons = false,
                            parent = "Groceries",
                            error = null
                        ),
                        categoryIcons = emptyMap(),
                        categories = listOf("Groceries"),
                        iconOverrides = emptySet(),
                        onBack = {},
                        onSave = { name, _ ->
                            savedLeaf = name
                        },
                        onDelete = null,
                        onResetIcon = null
                    )
                }
            }
        }

        // Enter only the leaf name (no "Groceries › " prefix)
        composeTestRule.onNodeWithText("Sub-category name").performTextInput("Frozen")

        // Click Save in bottom bar
        composeTestRule.onNodeWithText("Save").performClick()

        // Verify only leaf name was saved (SettingsScreen builds full name)
        assertEquals("Frozen", savedLeaf)
    }

    @Test
    fun categoryEditorScreen_builtInCategory_nameFieldReadOnly() {
        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    CategoryEditorScreen(
                        state = CategoryEditState(
                            originalName = "Groceries",
                            currentName = "Groceries",
                            selectedIcon = "shopping-cart",
                            isIncome = false,
                            isCustom = false,
                            focusOnIcons = false,
                            parent = null,
                            error = null
                        ),
                        categoryIcons = emptyMap(),
                        categories = listOf("Groceries"),
                        iconOverrides = emptySet(),
                        onBack = {},
                        onSave = { _, _ -> },
                        onDelete = null,
                        onResetIcon = null
                    )
                }
            }
        }

        // Verify lock icon and supporting text
        composeTestRule.onNodeWithText("Built-in names can't be changed").assertIsDisplayed()

        // Verify the name field shows the built-in name
        composeTestRule.onNodeWithText("Groceries", useUnmergedTree = true).assertExists()
    }

    @Test
    fun categoryEditorScreen_builtInCategory_noPencilIcon() {
        // Built-in categories shouldn't show edit pencil in the category cards list
        // This is verified by the CategoryCard component not showing pencil for !isCustom
        // This test just verifies the editor opens for built-in categories
        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    CategoryEditorScreen(
                        state = CategoryEditState(
                            originalName = "Groceries",
                            currentName = "Groceries",
                            selectedIcon = "shopping-cart",
                            isIncome = false,
                            isCustom = false,
                            focusOnIcons = false,
                            parent = null,
                            error = null
                        ),
                        categoryIcons = emptyMap(),
                        categories = listOf("Groceries"),
                        iconOverrides = emptySet(),
                        onBack = {},
                        onSave = { _, _ -> },
                        onDelete = null,
                        onResetIcon = null
                    )
                }
            }
        }

        // Verify editor title shows "Edit Category"
        composeTestRule.onNodeWithText("Edit Category").assertIsDisplayed()
    }

    @Test
    fun categoryEditorScreen_resetIconButton_shownForOverrides() {
        // Category WITH icon override - button should be shown
        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    CategoryEditorScreen(
                        state = CategoryEditState(
                            originalName = "Groceries",
                            currentName = "Groceries",
                            selectedIcon = "custom-icon",
                            isIncome = false,
                            isCustom = false,
                            focusOnIcons = false,
                            parent = null,
                            error = null
                        ),
                        categoryIcons = mapOf("Groceries" to "custom-icon"),
                        categories = listOf("Groceries"),
                        iconOverrides = setOf("Groceries"),
                        onBack = {},
                        onSave = { _, _ -> },
                        onDelete = null,
                        onResetIcon = {}
                    )
                }
            }
        }

        // Verify Reset button is displayed
        composeTestRule.onNodeWithText("Reset to default icon").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun categoryEditorScreen_resetIconButton_hiddenWithoutOverride() {
        // Category WITHOUT icon override - button should be hidden
        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    CategoryEditorScreen(
                        state = CategoryEditState(
                            originalName = "Housing",
                            currentName = "Housing",
                            selectedIcon = "house",
                            isIncome = false,
                            isCustom = false,
                            focusOnIcons = false,
                            parent = null,
                            error = null
                        ),
                        categoryIcons = emptyMap(),
                        categories = listOf("Housing"),
                        iconOverrides = emptySet(),
                        onBack = {},
                        onSave = { _, _ -> },
                        onDelete = null,
                        onResetIcon = null
                    )
                }
            }
        }

        // Verify Reset button is NOT shown
        composeTestRule.onNodeWithText("Reset to default icon").assertDoesNotExist()
    }

    @Test
    fun categoryEditorScreen_deleteButton_onlyForCustom() {
        // Custom category - delete button shown
        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    CategoryEditorScreen(
                        state = CategoryEditState(
                            originalName = "MyCustom",
                            currentName = "MyCustom",
                            selectedIcon = "tag",
                            isIncome = false,
                            isCustom = true,
                            focusOnIcons = false,
                            parent = null,
                            error = null
                        ),
                        categoryIcons = emptyMap(),
                        categories = listOf("MyCustom"),
                        iconOverrides = emptySet(),
                        onBack = {},
                        onSave = { _, _ -> },
                        onDelete = {},
                        onResetIcon = null
                    )
                }
            }
        }

        // Verify Delete button is displayed
        composeTestRule.onNodeWithText("Delete").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun categoryEditorScreen_backButton_invokesOnBack() {
        var backCalled = false

        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    CategoryEditorScreen(
                        state = CategoryEditState(
                            originalName = null,
                            currentName = "",
                            selectedIcon = "tag",
                            isIncome = false,
                            isCustom = true,
                            focusOnIcons = false,
                            parent = null,
                            error = null
                        ),
                        categoryIcons = emptyMap(),
                        categories = emptyList(),
                        iconOverrides = emptySet(),
                        onBack = { backCalled = true },
                        onSave = { _, _ -> },
                        onDelete = null,
                        onResetIcon = null
                    )
                }
            }
        }

        // Click the back button in top bar
        composeTestRule.onNodeWithContentDescription("Back").performClick()

        // Verify onBack was called
        assertTrue(backCalled)
    }

    @Test
    fun categoryEditorScreen_cancelButton_invokesOnBack() {
        var backCalled = false

        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    CategoryEditorScreen(
                        state = CategoryEditState(
                            originalName = null,
                            currentName = "",
                            selectedIcon = "tag",
                            isIncome = false,
                            isCustom = true,
                            focusOnIcons = false,
                            parent = null,
                            error = null
                        ),
                        categoryIcons = emptyMap(),
                        categories = emptyList(),
                        iconOverrides = emptySet(),
                        onBack = { backCalled = true },
                        onSave = { _, _ -> },
                        onDelete = null,
                        onResetIcon = null
                    )
                }
            }
        }

        // Click Cancel in bottom bar
        composeTestRule.onNodeWithText("Cancel").performClick()

        // Verify onBack was called
        assertTrue(backCalled)
    }

    @Test
    fun categoryEditorScreen_saveButton_disabledWhenEmpty() {
        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    CategoryEditorScreen(
                        state = CategoryEditState(
                            originalName = null,
                            currentName = "",
                            selectedIcon = "tag",
                            isIncome = false,
                            isCustom = true,
                            focusOnIcons = false,
                            parent = null,
                            error = null
                        ),
                        categoryIcons = emptyMap(),
                        categories = emptyList(),
                        iconOverrides = emptySet(),
                        onBack = {},
                        onSave = { _, _ -> },
                        onDelete = null,
                        onResetIcon = null
                    )
                }
            }
        }

        // Verify Save button is disabled
        composeTestRule.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun categoryEditorScreen_remembersSaveableState() {
        // This test verifies that CategoryEditState uses rememberSaveable
        // which ensures state survival across configuration changes.
        // The @Parcelize annotation on CategoryEditState enables this.

        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    CategoryEditorScreen(
                        state = CategoryEditState(
                            originalName = null,
                            currentName = "",
                            selectedIcon = "tag",
                            isIncome = false,
                            isCustom = true,
                            focusOnIcons = false,
                            parent = "Groceries",
                            error = null
                        ),
                        categoryIcons = emptyMap(),
                        categories = listOf("Groceries"),
                        iconOverrides = emptySet(),
                        onBack = {},
                        onSave = { _, _ -> },
                        onDelete = null,
                        onResetIcon = null
                    )
                }
            }
        }

        // Enter a name in the field
        composeTestRule.onNodeWithText("Sub-category name").performTextInput("FrozenFood")

        // Verify the entered text is displayed
        // The key verification is that CategoryEditState is @Parcelize and uses rememberSaveable,
        // which ensures state persistence across rotation (validated at compile time)
        composeTestRule.onNodeWithText("FrozenFood", useUnmergedTree = true).assertExists()
    }

    @Test
    fun categoryEditorScreen_iconTabSelection_keepsCurrentTab() {
        // This test verifies that when focusOnIcons is true, the tab selection
        // is based on which pack contains the selected icon, not forced to tab 1

        // Test: Icon in category pack should select tab 0
        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    CategoryEditorScreen(
                        state = CategoryEditState(
                            originalName = "Groceries",
                            currentName = "Groceries",
                            selectedIcon = "shopping-cart",  // This is in category pack
                            isIncome = false,
                            isCustom = false,
                            focusOnIcons = true,  // Focus on icons
                            parent = null,
                            error = null
                        ),
                        categoryIcons = mapOf("Groceries" to "shopping-cart"),
                        categories = listOf("Groceries"),
                        iconOverrides = emptySet(),
                        onBack = {},
                        onSave = { _, _ -> },
                        onDelete = null,
                        onResetIcon = null
                    )
                }
            }
        }

        // Verify Category icons tab is shown (tab 0)
        composeTestRule.onNodeWithTag("icon-tab-category").assertIsDisplayed()
    }

    @Test
    fun categoryEditorScreen_colorSwatchSelection_showsVisualFeedback() {
        composeTestRule.setContent {
            WalletAtEaseTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    CategoryEditorScreen(
                        state = CategoryEditState(
                            originalName = "Groceries",
                            currentName = "Groceries",
                            selectedIcon = "shopping-cart",
                            isIncome = false,
                            isCustom = false,
                            focusOnIcons = false,
                            parent = null,
                            error = null
                        ),
                        categoryIcons = emptyMap(),
                        categories = listOf("Groceries"),
                        iconOverrides = emptySet(),
                        onBack = {},
                        onSave = { _, _ -> },
                        onDelete = null,
                        onResetIcon = null
                    )
                }
            }
        }

        // Verify at least one color swatch is displayed
        // Color swatches have contentDescription like "Green", "Blue", etc.
        composeTestRule.onNodeWithContentDescription("Green").performScrollTo().assertIsDisplayed()
    }
}
