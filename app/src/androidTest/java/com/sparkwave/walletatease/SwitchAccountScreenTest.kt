package com.sparkwave.walletatease

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.domain.account.SafetyAssessment
import com.sparkwave.walletatease.feature.authentication.ERASE_WORD
import com.sparkwave.walletatease.feature.authentication.RescueStatus
import com.sparkwave.walletatease.feature.authentication.SwitchAccountActions
import com.sparkwave.walletatease.feature.authentication.SwitchAccountScreen
import com.sparkwave.walletatease.feature.authentication.SwitchOrigin
import com.sparkwave.walletatease.feature.authentication.SwitchState
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals

class SwitchAccountScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val assessment = SafetyAssessment.BackupRequired(SafetyAssessment.BackupRequired.Reason.SyncUnavailable)

    @Test
    fun eraseDisabledUntilBackupVerified() {
        val locked = SwitchState(
            origin = SwitchOrigin.SignIn,
            fromHint = "sa•••@gmail.com",
            toHint = "jo•••@gmail.com",
            assessment = assessment
        )
        var state by mutableStateOf(locked)
        composeRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                SwitchAccountScreen(state = state, message = null, actions = SwitchAccountActions())
            }
        }

        composeRule.onNodeWithTag("switch_erase_field").performTextInput(ERASE_WORD)
        composeRule.onNodeWithTag("switch_erase_button").assertIsNotEnabled()

        state = locked.copy(ownerVerified = true, rescue = RescueStatus.Verified, confirmText = ERASE_WORD)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("switch_erase_button").assertIsEnabled()
    }

    @Test
    fun wrongWordKeepsEraseDisabled() {
        composeRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                SwitchAccountScreen(
                    state = SwitchState(
                        origin = SwitchOrigin.SignIn,
                        fromHint = "sa•••@gmail.com",
                        toHint = "jo•••@gmail.com",
                        assessment = assessment,
                        ownerVerified = true,
                        rescue = RescueStatus.Verified,
                        confirmText = "erase"
                    ),
                    message = null,
                    actions = SwitchAccountActions()
                )
            }
        }

        composeRule.onNodeWithTag("switch_erase_button").assertIsNotEnabled()
    }

    @Test
    fun cancelHiddenAfterWipeStarted() {
        composeRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                SwitchAccountScreen(
                    state = SwitchState(
                        origin = SwitchOrigin.SignIn,
                        fromHint = "sa•••@gmail.com",
                        toHint = "jo•••@gmail.com",
                        assessment = assessment,
                        rescue = RescueStatus.Verified,
                        confirmText = ERASE_WORD,
                        wipeStarted = true
                    ),
                    message = null,
                    actions = SwitchAccountActions()
                )
            }
        }

        composeRule.onNodeWithTag("switch_cancel_button").assertDoesNotExist()
    }

    @Test
    fun settingsOriginShowsContinueNotErase() {
        composeRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                SwitchAccountScreen(
                    state = SwitchState(
                        origin = SwitchOrigin.Settings,
                        fromHint = "sa•••@gmail.com",
                        toHint = null,
                        assessment = SafetyAssessment.NothingToLose
                    ),
                    message = null,
                    actions = SwitchAccountActions()
                )
            }
        }

        composeRule.onNodeWithTag("switch_continue_button").assertExists()
        composeRule.onNodeWithTag("switch_erase_button").assertDoesNotExist()
    }

    @Test
    fun rescueButtonCallsBack() {
        var clicks = 0
        composeRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                SwitchAccountScreen(
                    state = SwitchState(
                        origin = SwitchOrigin.SignIn,
                        fromHint = "sa•••@gmail.com",
                        toHint = "jo•••@gmail.com",
                        assessment = assessment,
                        ownerVerified = true
                    ),
                    message = null,
                    actions = SwitchAccountActions(onSaveBackup = { clicks++ })
                )
            }
        }

        composeRule.onNodeWithTag("switch_rescue_button").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun loginPathAsksForPasscodeBeforeRescue() {
        var entered: String? = null
        composeRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                SwitchAccountScreen(
                    state = SwitchState(
                        origin = SwitchOrigin.SignIn,
                        fromHint = "sa•••@gmail.com",
                        toHint = "jo•••@gmail.com",
                        assessment = assessment
                    ),
                    message = null,
                    actions = SwitchAccountActions(onVerifyPin = { entered = it })
                )
            }
        }

        composeRule.onNodeWithTag("switch_rescue_button").assertDoesNotExist()
        composeRule.onNodeWithTag("switch_owner_pin_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("switch_owner_pin_field").performTextInput("1234")
        composeRule.onNodeWithTag("switch_owner_pin_button").assertIsEnabled().performClick()
        assertEquals("1234", entered)
    }
}
