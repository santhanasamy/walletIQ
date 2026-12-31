package com.app.walletiq

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.feature.main.ledgerswitcher.LedgerTypeInfoScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LedgerTypeInfoScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private var closed = 0
    private var enableSyncClicks = 0
    private var syncSettingsOpened = 0
    private val syncLink = "Settings › Data Management › Online sync"

    private fun show(
        initialPage: Int,
        syncEnabled: Boolean = false,
        syncInProgress: Boolean = false,
        signedIn: Boolean = false
    ) {
        composeRule.setContent {
            WalletIQTheme(palette = ExpensePalette.Emerald) {
                LedgerTypeInfoScreen(
                    onClose = { closed++ },
                    syncEnabled = syncEnabled,
                    onEnableSync = { enableSyncClicks++ },
                    initialPage = initialPage,
                    syncInProgress = syncInProgress,
                    onOpenSyncSettings = { syncSettingsOpened++ },
                    signedIn = signedIn
                )
            }
        }
    }

    @Test
    fun opensOnTheRequestedPage() {
        show(initialPage = 2)
        composeRule.onNodeWithText("Trip").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Page 3 of 3").assertIsDisplayed()
    }

    @Test
    fun personalPageHasNoSyncButton() {
        show(initialPage = 0)
        composeRule.onNodeWithText("Personal Ledger").assertIsDisplayed()
        composeRule.onNodeWithText("Enable sync").assertDoesNotExist()
    }

    @Test
    fun sharedPageEnablesSyncWhileOff() {
        show(initialPage = 1)
        composeRule.onNodeWithText("Shared Ledger").assertIsDisplayed()
        composeRule.onNodeWithText("Enable sync").performClick()
        assertEquals(1, enableSyncClicks)
        assertEquals(0, closed)
    }

    @Test
    fun sharedPageLinksToSyncSettingsAndSaysSignInIsNeeded() {
        show(initialPage = 1)
        composeRule.onNodeWithText("Shared ledgers need online sync").assertIsDisplayed()
        composeRule.onNodeWithText("Sign in with Google, or sign up with an email and password.").assertIsDisplayed()
        composeRule.onNodeWithText("Turn on Online sync in Settings.").assertIsDisplayed()
        composeRule.onNodeWithText(syncLink).performClick()
        assertEquals(1, syncSettingsOpened)
    }

    @Test
    fun syncOnHidesTheSettingsLink() {
        show(initialPage = 1, syncEnabled = true)
        composeRule.onNodeWithText(syncLink).assertDoesNotExist()
    }

    @Test
    fun enableSyncIsDisabledWhileTurningOn() {
        show(initialPage = 1, syncInProgress = true)
        composeRule.onNodeWithText("Turning on sync…").assertIsNotEnabled().performClick()
        assertEquals(0, enableSyncClicks)
    }

    @Test
    fun syncOnShowsConfirmationInsteadOfButton() {
        show(initialPage = 2, syncEnabled = true)
        composeRule.onNodeWithText("Enable sync").assertDoesNotExist()
        composeRule.onNodeWithText("Online sync is on").assertIsDisplayed()
    }

    @Test
    fun tripPageHasItsOwnTitle() {
        show(initialPage = 2)
        composeRule.onNodeWithText("Trips need online sync").assertIsDisplayed()
    }

    @Test
    fun signedInMarksTheAccountStepDone() {
        show(initialPage = 1, signedIn = true)
        composeRule.onNodeWithText("You're signed in with an account.").assertIsDisplayed()
        composeRule.onNodeWithText("Sign in with Google, or sign up with an email and password.").assertDoesNotExist()
    }

    @Test
    fun closeButtonCloses() {
        show(initialPage = 1)
        composeRule.onNodeWithContentDescription("Close").performClick()
        assertEquals(1, closed)
    }

    @Test
    fun doneOnLastPageCloses() {
        show(initialPage = 1)
        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.onNodeWithText("Trip").assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()
        assertEquals(1, closed)
    }
}
