package com.sparkwave.walletatease

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.feature.main.MainScaffold
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented Compose tests for MainScaffold.
 */
@RunWith(AndroidJUnit4::class)
class MainScaffoldTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun activeLedgerNull_showsPillPlaceholder() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    MainScaffold(
                        tab = 0,
                        onTabChange = {},
                        onAdd = {},
                        activeLedger = null
                    ) { _, _ -> }
                }
            }
        }

        // Placeholder with testTag should be visible
        composeTestRule.onNodeWithTag("ledger_pill_placeholder").assertIsDisplayed()

        // App name should not be shown
        composeTestRule.onNodeWithText("Wallet@Ease").assertDoesNotExist()
    }

    @Test
    fun activeLedgerPresent_showsLedgerPill() {
        val ledger = LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    MainScaffold(
                        tab = 0,
                        onTabChange = {},
                        onAdd = {},
                        activeLedger = ledger
                    ) { _, _ -> }
                }
            }
        }

        // Ledger pill with name should be visible
        composeTestRule.onNodeWithText("Personal").assertIsDisplayed()

        // Placeholder should not exist
        composeTestRule.onNodeWithTag("ledger_pill_placeholder").assertDoesNotExist()
    }
}
