package com.sparkwave.walletatease

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.ScreenContent
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.categories.LocalCategoryIcons
import com.sparkwave.walletatease.feature.settings.categories.CategoryEditState
import com.sparkwave.walletatease.feature.settings.categories.CategoryEditorScreen
import com.sparkwave.walletatease.feature.settings.categories.ManageCategoriesScreen
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.io.FileOutputStream

class ManageCategoriesScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun saveBitmap(bitmap: Bitmap, filename: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.getExternalFilesDir(null), filename)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    @Test
    fun manageCategoriesScreen_light_normal() {
        val categories = listOf(
            "Groceries",
            "Groceries › Produce",
            "Groceries › Household",
            "Housing",
            "Eat Out",
            "Eat Out › Breakfast",
            "CustomCategory"
        )

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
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

        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "manage_categories_light_normal.png")
    }

    @Test
    fun manageCategoriesScreen_dark_normal() {
        val categories = listOf(
            "Groceries",
            "Groceries › Produce",
            "Groceries › Household",
            "Housing",
            "Eat Out",
            "Eat Out › Breakfast"
        )

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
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

        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "manage_categories_dark_normal.png")
    }

    @Test
    fun manageCategoriesScreen_light_reorder() {
        val categories = listOf(
            "Groceries",
            "Groceries › Produce",
            "Groceries › Household",
            "Housing",
            "Eat Out"
        )

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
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

        // Enter reorder mode
        composeTestRule.onNodeWithText("Reorder").performClick()
        composeTestRule.waitForIdle()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "manage_categories_light_reorder.png")
    }

    @Test
    fun manageCategoriesScreen_dark_reorder() {
        val categories = listOf(
            "Groceries",
            "Groceries › Produce",
            "Groceries › Household",
            "Housing",
            "Eat Out"
        )

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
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

        // Enter reorder mode
        composeTestRule.onNodeWithText("Reorder").performClick()
        composeTestRule.waitForIdle()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "manage_categories_dark_reorder.png")
    }

    @Test
    fun categoryEditorScreen_light_newSubcategory() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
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

        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "category_editor_light_new_sub.png")
    }

    @Test
    fun categoryEditorScreen_dark_newSubcategory() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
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

        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "category_editor_dark_new_sub.png")
    }

    @Test
    fun categoryEditorScreen_light_builtinIconOnly() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    CategoryEditorScreen(
                        state = CategoryEditState(
                            originalName = "Groceries",
                            currentName = "Groceries",
                            selectedIcon = "shopping-cart",
                            isIncome = false,
                            isCustom = false,
                            focusOnIcons = true,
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

        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "category_editor_light_builtin.png")
    }

    @Test
    fun categoryEditorScreen_dark_builtinIconOnly() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    CategoryEditorScreen(
                        state = CategoryEditState(
                            originalName = "Groceries",
                            currentName = "Groceries",
                            selectedIcon = "shopping-cart",
                            isIncome = false,
                            isCustom = false,
                            focusOnIcons = true,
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

        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "category_editor_dark_builtin.png")
    }

    @Test
    fun manageCategoriesScreen_withNavBarInset() {
        val categories = listOf(
            "Groceries",
            "Groceries › Produce",
            "Housing",
            "Eat Out",
            "Eat Out › Breakfast",
            "Transport",
            "Shopping",
            "Entertainment",
            "Bills",
            "CustomCategory"
        )

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    Surface(Modifier.fillMaxSize()) {
                        // Simulate Scaffold with 48dp nav bar inset (3-button navigation)
                        Box(Modifier.fillMaxSize()) {
                            ScreenContent(
                                insets = PaddingValues(top = 24.dp, bottom = 48.dp),
                                bottomSpacing = 16.dp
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
            }
        }

        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "manage_categories_with_navbar.png")
    }

    @Test
    fun categoryEditorScreen_withNavBarInset() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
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

        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "category_editor_with_navbar.png")
    }
}
