package com.sparkwave.walletatease

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.ui.components.SettingsRow
import com.sparkwave.walletatease.core.ui.components.SettingsSwitchRow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsRowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun clickingEnabledRowFiresOnClick() {
        var clicked = false
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    SettingsRow(
                        title = "Test Row",
                        onClick = { clicked = true }
                    )
                }
            }
        }
        compose.onNodeWithText("Test Row").performClick()
        assertTrue("onClick should be called when enabled row is clicked", clicked)
    }

    @Test fun disabledRowIgnoresClicks() {
        var clicked = false
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    SettingsRow(
                        title = "Disabled Row",
                        onClick = { clicked = true },
                        enabled = false
                    )
                }
            }
        }
        compose.onNodeWithText("Disabled Row").performClick()
        assertFalse("onClick should not be called when disabled row is clicked", clicked)
    }

    @Test fun valueTextRenders() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    SettingsRow(
                        title = "Currency",
                        onClick = {},
                        glyph = AppGlyph.Currency,
                        value = "USD"
                    )
                }
            }
        }
        compose.onNodeWithText("Currency").assertIsDisplayed()
        compose.onNodeWithText("USD").assertIsDisplayed()
    }

    @Test fun switchSlotToggles() {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    var checked by remember { mutableStateOf(false) }
                    SettingsSwitchRow(
                        title = "Biometric",
                        checked = checked,
                        onCheckedChange = { checked = it },
                        glyph = AppGlyph.Fingerprint
                    )
                }
            }
        }
        compose.onNodeWithText("Biometric").assertIsDisplayed()
        val switchNode = compose.onNode(androidx.compose.ui.test.isToggleable())
        switchNode.assertIsOff()
        compose.onNodeWithText("Biometric").performClick()
        switchNode.assertIsOn()
    }
}
