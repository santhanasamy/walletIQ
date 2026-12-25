package com.app.walletiq

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.platform.app.InstrumentationRegistry
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.feature.categories.LocalCategoryIcons
import com.app.walletiq.feature.settings.SettingsScreen
import com.app.walletiq.feature.settings.categories.CategoryEditState
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * Renders Settings with real system bars (edge-to-edge, 3-button navigation) and saves full-device
 * screenshots, including the status and navigation bars, for visual review.
 */
class SettingsScreenEdgeToEdgeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val categories = listOf(
        "Groceries", "Housing", "Housing › Home Mortgage", "Housing › HOA", "Housing › Lawn Care",
        "Utilities", "Utilities › Electric", "Utilities › Home Gas", "Utilities › Water",
        "Eat Out", "Eat Out › Lunch", "Eat Out › Dinner", "Transport", "Car Wash", "Shopping",
        "Health", "Entertainment", "Insurance", "Insurance › Car Insurance", "Insurance › Home Insurance",
        "Subscriptions", "Personal Care", "Pets", "Travel", "Fitness", "Other"
    )

    @Before
    fun setUp() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("cmd overlay enable com.android.internal.systemui.navbar.threebutton").close()
        Thread.sleep(1500)
        compose.activityRule.scenario.onActivity { it.enableEdgeToEdge() }
    }

    private fun show(editor: CategoryEditState?) {
        compose.setContent {
            WalletIQTheme {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    SettingsScreen(
                        page = 2,
                        onPage = {},
                        onBack = {},
                        categories = categories,
                        categoryIcons = emptyMap(),
                        iconOverrides = emptySet(),
                        rules = emptyMap(),
                        threshold = 80,
                        onThreshold = {},
                        onExport = {},
                        categoryEditorState = editor,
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
        compose.waitForIdle()
    }

    @Test
    fun manageCategories_topAndBottom() {
        show(null)
        compose.onNodeWithText("Manage Categories").assertIsDisplayed()
        shot("e2e_manage_categories_top.png")
        // Scroll all the way to the end so the last card's resting position is captured.
        repeat(6) { compose.onRoot().performTouchInput { swipeUp() } }
        compose.waitForIdle()
        shot("e2e_manage_categories_bottom.png")
    }

    @Test
    fun categoryEditor_hasSingleTopBar() {
        show(
            CategoryEditState(
                originalName = null, currentName = "", selectedIcon = "tag", isIncome = false,
                isCustom = true, focusOnIcons = false, parent = null, error = null
            )
        )
        // Only the editor's own back button: the Settings top bar must not be stacked on top of it.
        assertEquals(1, compose.onAllNodesWithContentDescription("Back").fetchSemanticsNodes().size)
        shot("e2e_category_editor.png")
    }

    private fun shot(name: String) {
        Thread.sleep(500)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)
        File(dir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
