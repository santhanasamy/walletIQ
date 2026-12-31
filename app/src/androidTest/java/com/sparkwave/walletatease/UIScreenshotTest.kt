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
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sparkwave.walletatease.core.designsystem.*
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.core.ui.components.*
import com.sparkwave.walletatease.feature.authentication.SignInActions
import com.sparkwave.walletatease.feature.authentication.SignInMode
import com.sparkwave.walletatease.feature.authentication.SignInScreen
import com.sparkwave.walletatease.feature.authentication.SignInState
import com.sparkwave.walletatease.feature.budget.BudgetScreen
import com.sparkwave.walletatease.feature.categories.LocalCategoryIcons
import com.sparkwave.walletatease.feature.main.Schedule
import com.sparkwave.walletatease.feature.settings.recurring.RecurringPaymentsScreen
import com.sparkwave.walletatease.feature.transactions.TransactionsScreen
import com.sparkwave.walletatease.feature.transactions.TxFilter
import com.sparkwave.walletatease.feature.transactions.TxRange
import com.sparkwave.walletatease.feature.categories.orderedCategories
import junit.framework.TestCase.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.YearMonth

/**
 * Compose UI screenshot tests for uncommitted UI changes:
 * - RecurringPaymentsScreen (with rules and empty states)
 * - TransactionsScreen empty states
 * - EmptyState component
 * - SignInScreen (Choice mode with email form and quick options)
 * - BudgetScreen (action chips row at top)
 */
@RunWith(AndroidJUnit4::class)
class UIScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun saveBitmap(bitmap: Bitmap, filename: String): File {
        // App-specific external storage, like the other screenshot tests (shared /sdcard is not writable on API 30+).
        val dir = File(context.getExternalFilesDir(null), "walletatease_tests")
        dir.mkdirs()
        val file = File(dir, filename)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }

    @Test
    fun recurringPaymentsScreen_withRules_expense() {
        val previewMonth = YearMonth.of(2026, 12)
        val rent = RecurringRule("10", 145000, "Housing", "Rent", previewMonth.atDay(1).toString(), "Monthly", true, null, false)
        val gym = RecurringRule("11", 4500, "Health", "", previewMonth.atDay(5).toString(), "Monthly", false, null, false)

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    Scaffold { insets ->
                        ScreenContent(insets = insets) {
                            RecurringPaymentsScreen(
                                rules = mapOf(
                                    false to listOf(
                                        Schedule(rent, previewMonth.plusMonths(1).atDay(1), 12),
                                        Schedule(gym, null, 0)
                                    ),
                                    true to emptyList()
                                ),
                                selectedTab = 0,
                                onTabChange = {},
                                onToggleRule = { _, _ -> },
                                onEditRule = {},
                                onDeleteRule = {}
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        // Verify the tab is displayed
        composeTestRule.onNodeWithText(context.getString(R.string.ledger_recurring_expenses)).assertIsDisplayed()

        // Verify rules are displayed
        composeTestRule.onNodeWithText("Housing").assertIsDisplayed()
        composeTestRule.onNodeWithText("Health", substring = true).assertExists()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "recurring_expense_with_rules_light.png")
    }

    @Test
    fun recurringPaymentsScreen_withRules_income() {
        val previewMonth = YearMonth.of(2026, 12)
        val salary = RecurringRule("12", 240000, "Salary", "Bi-weekly paycheck", previewMonth.atDay(1).toString(), "Biweekly", true, null, true)

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    Scaffold { insets ->
                        ScreenContent(insets = insets) {
                            RecurringPaymentsScreen(
                                rules = mapOf(
                                    false to emptyList(),
                                    true to listOf(Schedule(salary, previewMonth.atDay(15), 24))
                                ),
                                selectedTab = 1,
                                onTabChange = {},
                                onToggleRule = { _, _ -> },
                                onEditRule = {},
                                onDeleteRule = {}
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        // Verify income tab is displayed
        composeTestRule.onNodeWithText(context.getString(R.string.ledger_recurring_income)).assertIsDisplayed()

        // Verify income rule is displayed
        composeTestRule.onNodeWithText("Bi-weekly paycheck", substring = true).assertExists()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "recurring_income_with_rules_light.png")
    }

    @Test
    fun recurringPaymentsScreen_empty_expense() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    Scaffold { insets ->
                        ScreenContent(insets = insets) {
                            RecurringPaymentsScreen(
                                rules = mapOf(false to emptyList(), true to emptyList()),
                                selectedTab = 0,
                                onTabChange = {},
                                onToggleRule = { _, _ -> },
                                onEditRule = {},
                                onDeleteRule = {}
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        // Verify empty state is displayed with icon, title, and hint (no button - it's in the bottom bar)
        composeTestRule.onNodeWithText(context.getString(R.string.recurring_expense_empty)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.recurring_expense_empty_hint)).assertIsDisplayed()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "recurring_expense_empty_light.png")
    }

    @Test
    fun recurringPaymentsScreen_empty_income() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    Scaffold { insets ->
                        ScreenContent(insets = insets) {
                            RecurringPaymentsScreen(
                                rules = mapOf(false to emptyList(), true to emptyList()),
                                selectedTab = 1,
                                onTabChange = {},
                                onToggleRule = { _, _ -> },
                                onEditRule = {},
                                onDeleteRule = {}
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        // Verify empty state is displayed with icon, title, and hint (no button - it's in the bottom bar)
        composeTestRule.onNodeWithText(context.getString(R.string.recurring_income_empty)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.recurring_income_empty_hint)).assertIsDisplayed()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "recurring_income_empty_dark.png")
    }

    @Test
    fun transactionsScreen_empty_noSearch() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    TransactionsScreen(
                        insets = PaddingValues(0.dp),
                        entries = emptyList(),
                        search = "",
                        onSearch = {},
                        filter = TxFilter(TxRange.ALL_TIME),
                        onFilterChange = {},
                        exportEnabled = false,
                        today = LocalDate.of(2026, 12, 26),
                        onExport = {},
                        onPreview = {},
                        onEdit = {},
                        onDelete = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // Verify empty state is displayed with correct text
        composeTestRule.onNodeWithText(context.getString(R.string.ledger_no_transactions_yet)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.ledger_no_transactions_yet_hint)).assertIsDisplayed()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "transactions_empty_no_search_light.png")
    }

    @Test
    fun transactionsScreen_empty_withSearch() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
                Surface {
                    TransactionsScreen(
                        insets = PaddingValues(0.dp),
                        entries = emptyList(),
                        search = "coffee",
                        onSearch = {},
                        filter = TxFilter(TxRange.ALL_TIME),
                        onFilterChange = {},
                        exportEnabled = false,
                        today = LocalDate.of(2026, 12, 26),
                        onExport = {},
                        onPreview = {},
                        onEdit = {},
                        onDelete = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // Verify empty state is displayed with correct text for search
        composeTestRule.onNodeWithText(context.getString(R.string.ledger_no_matching)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.ledger_no_matching_hint)).assertIsDisplayed()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "transactions_empty_with_search_dark.png")
    }

    @Test
    fun emptyState_compact_inCard() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.padding(16.dp)) {
                        PanelCard {
                            EmptyState(
                                glyph = AppGlyph.History,
                                title = context.getString(R.string.ledger_no_transactions),
                                message = context.getString(R.string.ledger_no_transactions_yet_hint),
                                size = EmptyStateSize.Compact
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        // Verify empty state text
        composeTestRule.onNodeWithText(context.getString(R.string.ledger_no_transactions)).assertIsDisplayed()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "empty_state_compact_light.png")
    }

    @Test
    fun emptyState_error_withRetry() {
        var retryCalled = false

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
                Surface(Modifier.fillMaxSize()) {
                    EmptyState(
                        glyph = AppGlyph.Alerts,
                        title = context.getString(R.string.ledger_error_load_title),
                        message = context.getString(R.string.ledger_error_load_message),
                        size = EmptyStateSize.Page,
                        tone = EmptyStateTone.Error,
                        actionLabel = context.getString(R.string.ledger_error_retry),
                        onAction = { retryCalled = true }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // Verify error state text
        composeTestRule.onNodeWithText(context.getString(R.string.ledger_error_load_title)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.ledger_error_load_message)).assertIsDisplayed()

        // Verify retry button and click it
        val retryText = context.getString(R.string.ledger_error_retry)
        composeTestRule.onNodeWithText(retryText).assertIsDisplayed()
        composeTestRule.onNodeWithText(retryText).performClick()

        assertTrue(retryCalled)

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "empty_state_error_dark.png")
    }

    @Test
    fun signInScreen_choice_emailForm() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    SignInScreen(
                        state = SignInState(
                            configured = true,
                            mode = SignInMode.Choice,
                            googleAvailable = true,
                            emailAvailable = true,
                            email = "user@example.com"
                        ),
                        showBiometrics = true,
                        actions = SignInActions()
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // Verify email form is displayed
        composeTestRule.onNodeWithText(context.getString(R.string.signin_welcome_back)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.signin_email_label)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.signin_password_label)).assertIsDisplayed()

        // Verify quick options are displayed
        composeTestRule.onNodeWithText(context.getString(R.string.signin_or_continue)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.signin_option_passcode)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.signin_option_google)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.signin_option_biometric)).assertIsDisplayed()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "signin_choice_email_light.png")
    }

    @Test
    fun signInScreen_choice_quickOptions_callbacks() {
        var passcodeCalled = false
        var googleCalled = false
        var biometricCalled = false

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    SignInScreen(
                        state = SignInState(
                            configured = true,
                            mode = SignInMode.Choice,
                            googleAvailable = true,
                            emailAvailable = true
                        ),
                        showBiometrics = true,
                        actions = SignInActions(
                            onPasscode = { passcodeCalled = true },
                            onGoogle = { googleCalled = true },
                            onBiometrics = { biometricCalled = true }
                        )
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // Click Passcode
        composeTestRule.onNodeWithText(context.getString(R.string.signin_option_passcode)).performClick()
        assertTrue(passcodeCalled)

        // Click Google
        composeTestRule.onNodeWithText(context.getString(R.string.signin_option_google)).performClick()
        assertTrue(googleCalled)

        // Click Biometric
        composeTestRule.onNodeWithText(context.getString(R.string.signin_option_biometric)).performClick()
        assertTrue(biometricCalled)
    }

    @Test
    fun signInScreen_signUp_confirmPassword() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
                Surface {
                    SignInScreen(
                        state = SignInState(
                            configured = false,
                            mode = SignInMode.Choice,
                            googleAvailable = true,
                            emailAvailable = true,
                            signUp = true
                        ),
                        showBiometrics = false,
                        actions = SignInActions()
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // Verify sign-up form is displayed
        composeTestRule.onNodeWithText(context.getString(R.string.signin_create_account_title)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.signin_email_label)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.signin_password_label)).assertIsDisplayed()

        // Verify confirm password field is displayed in sign-up mode
        composeTestRule.onNodeWithText(context.getString(R.string.signin_password_confirm_label)).assertIsDisplayed()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "signin_signup_dark.png")
    }

    @Test
    fun budgetScreen_actionChipsAtTop() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    Surface {
                        BudgetScreen(
                            insets = PaddingValues(),
                            month = YearMonth.of(2026, 12),
                            categories = listOf(
                                "Groceries",
                                "Housing",
                                "Eat Out",
                                "Utilities",
                                "Utilities › Electric"
                            ),
                            categoryIcons = emptyMap(),
                            budgets = mapOf(
                                "Groceries" to 45000L,
                                "Eat Out" to 20000L,
                                "Utilities › Electric" to 12000L
                            ),
                            spending = mapOf(
                                "Groceries" to 12580L,
                                "Eat Out" to 17200L,
                                "Utilities › Electric" to 11000L
                            ),
                            threshold = 80,
                            onMonthChange = {},
                            onEditBudget = { _, _ -> },
                            onAddCategory = {},
                            onAddSubcategory = {},
                            onReorder = { _, _, _ -> }
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        // Verify action chips are displayed
        composeTestRule.onNodeWithText(context.getString(R.string.category_reorder)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.category_add_new)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.category_add_subcategory)).assertIsDisplayed()

        // Verify budget card is displayed below action chips
        composeTestRule.onNodeWithText(context.getString(R.string.ledger_category_budgets)).assertIsDisplayed()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "budget_action_chips_top_light.png")
    }

    @Test
    fun budgetScreen_actionChipsAtTop_dark() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
                CompositionLocalProvider(LocalCategoryIcons provides emptyMap()) {
                    Surface {
                        BudgetScreen(
                            insets = PaddingValues(),
                            month = YearMonth.of(2026, 12),
                            categories = listOf("Groceries", "Housing", "Eat Out"),
                            categoryIcons = emptyMap(),
                            budgets = mapOf("Groceries" to 45000L),
                            spending = mapOf("Groceries" to 12580L),
                            threshold = 80,
                            onMonthChange = {},
                            onEditBudget = { _, _ -> },
                            onAddCategory = {},
                            onAddSubcategory = {},
                            onReorder = { _, _, _ -> }
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        // Verify action chips are displayed
        composeTestRule.onNodeWithText(context.getString(R.string.category_reorder)).assertIsDisplayed()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "budget_action_chips_top_dark.png")
    }
}
