package com.sparkwave.walletatease

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.sparkwave.walletatease.core.data.account.LinkNoticeKind
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.accountlink.AccountLinkNoticeScreen
import com.sparkwave.walletatease.feature.accountlink.AccountLinkNoticeTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** S1: which buttons and hints show for sync off, sync on, no Firebase user and rebind. */
class AccountLinkNoticeScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val email = "sa•••@gmail.com"
    private var gotIt = 0
    private var turnOn = 0

    private fun show(kind: LinkNoticeKind = LinkNoticeKind.Bind, syncEnabled: Boolean, signedIn: Boolean) {
        composeRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                AccountLinkNoticeScreen(
                    account = email,
                    kind = kind,
                    syncEnabled = syncEnabled,
                    signedIn = signedIn,
                    onGotIt = { gotIt++ },
                    onTurnOnSync = { turnOn++ }
                )
            }
        }
    }

    @Test
    fun syncOffSignedInOffersTurnOnSync() {
        show(syncEnabled = false, signedIn = true)
        composeRule.onNodeWithText("Your Personal ledger is linked to $email").assertIsDisplayed()
        composeRule.onNodeWithText("Online sync is off, so your data is only on this phone for now.").performScrollTo()
        composeRule.onNodeWithTag(AccountLinkNoticeTags.TURN_ON).performScrollTo().performClick()
        assertEquals(1, turnOn)
        assertEquals(0, gotIt)
        composeRule.onNodeWithTag(AccountLinkNoticeTags.SIGNED_OUT).assertDoesNotExist()
    }

    @Test
    fun syncOnShowsNoTurnOnButton() {
        show(syncEnabled = true, signedIn = true)
        composeRule.onNodeWithText("Online sync is on. Your Personal ledger syncs to this account.").performScrollTo()
        composeRule.onNodeWithTag(AccountLinkNoticeTags.TURN_ON).assertDoesNotExist()
        composeRule.onNodeWithTag(AccountLinkNoticeTags.GOT_IT).performScrollTo().performClick()
        assertEquals(1, gotIt)
    }

    @Test
    fun noFirebaseUserHidesTurnOnAndShowsSignedOutHint() {
        show(syncEnabled = false, signedIn = false)
        composeRule.onNodeWithTag(AccountLinkNoticeTags.TURN_ON).assertDoesNotExist()
        composeRule.onNodeWithTag(AccountLinkNoticeTags.SIGNED_OUT).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Linked to $email · Sign in to sync").performScrollTo()
        composeRule.onNodeWithTag(AccountLinkNoticeTags.GOT_IT).performScrollTo().performClick()
        assertEquals(1, gotIt)
        assertEquals(0, turnOn)
    }

    @Test
    fun rebindUsesRebindTitleAndInviteNote() {
        show(kind = LinkNoticeKind.Rebind, syncEnabled = true, signedIn = true)
        composeRule.onNodeWithText("Your Personal ledger moved to the new $email account").assertIsDisplayed()
        composeRule.onNodeWithText("Shared ledgers and trips from the old account need a new invite.").performScrollTo().assertIsDisplayed()
        assertFalse(turnOn > 0)
        assertTrue(gotIt == 0)
    }
}
