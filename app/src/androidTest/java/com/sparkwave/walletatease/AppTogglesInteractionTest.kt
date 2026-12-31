package com.sparkwave.walletatease

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.featuretoggle.FeatureToggle
import com.sparkwave.walletatease.feature.settings.apptoggles.AppTogglesScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented Compose interaction tests for AppTogglesScreen.
 */
@RunWith(AndroidJUnit4::class)
class AppTogglesInteractionTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun flippingSwitch_callsOnToggleWithKeyAndNewValue() {
        var toggledKey: String? = null
        var toggledValue: Boolean? = null

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    AppTogglesScreen(
                        toggles = listOf(
                            FeatureToggle(
                                key = "sample_feature",
                                title = "Sample Feature",
                                description = "A sample toggle",
                                default = false,
                                enabled = false,
                                overridden = false
                            )
                        ),
                        onToggle = { key, value ->
                            toggledKey = key
                            toggledValue = value
                        },
                        onResetAll = {}
                    )
                }
            }
        }

        // Click the toggle row to flip the switch
        composeTestRule.onNodeWithText("Sample Feature").performClick()
        composeTestRule.waitForIdle()

        assertEquals("sample_feature", toggledKey)
        assertEquals(true, toggledValue)
    }

    @Test
    fun resetAllEnabled_onlyWhenToggleIsOverridden() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    AppTogglesScreen(
                        toggles = listOf(
                            FeatureToggle(
                                key = "feature_1",
                                title = "Feature 1",
                                description = "Not overridden",
                                default = false,
                                enabled = false,
                                overridden = false
                            )
                        ),
                        onToggle = { _, _ -> },
                        onResetAll = {}
                    )
                }
            }
        }

        // Reset all should not be present when no toggle is overridden
        val resetAllButton = context.getString(R.string.settings_app_toggles_reset_all)
        composeTestRule.onNodeWithText(resetAllButton).assertDoesNotExist()
    }

    @Test
    fun resetAllDisplayed_whenToggleIsOverridden() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    AppTogglesScreen(
                        toggles = listOf(
                            FeatureToggle(
                                key = "feature_1",
                                title = "Feature 1",
                                description = "Overridden",
                                default = false,
                                enabled = true,
                                overridden = true
                            )
                        ),
                        onToggle = { _, _ -> },
                        onResetAll = {}
                    )
                }
            }
        }

        val resetAllButton = context.getString(R.string.settings_app_toggles_reset_all)
        composeTestRule.onNodeWithText(resetAllButton).assertIsEnabled()
    }

    @Test
    fun resetAllButton_callsOnResetAll() {
        var resetAllCalled = false

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    AppTogglesScreen(
                        toggles = listOf(
                            FeatureToggle(
                                key = "feature_1",
                                title = "Feature 1",
                                description = "Overridden",
                                default = false,
                                enabled = true,
                                overridden = true
                            )
                        ),
                        onToggle = { _, _ -> },
                        onResetAll = { resetAllCalled = true }
                    )
                }
            }
        }

        val resetAllButton = context.getString(R.string.settings_app_toggles_reset_all)
        composeTestRule.onNodeWithText(resetAllButton).performClick()
        composeTestRule.waitForIdle()

        assertTrue(resetAllCalled)
    }
}
