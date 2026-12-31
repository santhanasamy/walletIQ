package com.sparkwave.walletatease

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.MemberRole
import com.sparkwave.walletatease.core.model.MemberStatus
import com.sparkwave.walletatease.feature.ledgers.LedgerDetailsScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LedgerDetailsScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val shared = LedgerInfo(
        "s", LedgerType.SHARED, "Household", "🏠", "", "u",
        listOf(
            Member("m1", "u", "sam@example.com", "Sam", MemberRole.OWNER, MemberStatus.ACTIVE),
            Member("m2", "v", "alex@example.com", "Alex", MemberRole.EDITOR, MemberStatus.ACTIVE),
            Member("m3", "", "pat@example.com", "", MemberRole.EDITOR, MemberStatus.INVITED)
        )
    )
    private val personal = LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())

    private var saved: Pair<String, String>? = null
    private var saveSucceeds = true
    private var deleted = false
    private var left = false

    private fun show(ledger: LedgerInfo, uid: String) {
        composeRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                LedgerDetailsScreen(
                    ledger = ledger,
                    currentUserUid = uid,
                    feedback = SnackbarHostState(),
                    onBack = {},
                    onSave = { name, emoji, onSaved -> saved = name to emoji; if (saveSucceeds) onSaved() },
                    onInvite = { _, _ -> },
                    onRemoveMember = {},
                    onDelete = { deleted = true },
                    onLeave = { left = true }
                )
            }
        }
    }

    @Test
    fun ownerOfSharedCanEditInviteAndDelete() {
        show(shared, "u")
        composeRule.onNodeWithText("Household").assertExists()
        composeRule.onNodeWithContentDescription("Edit ledger").performClick()
        composeRule.onNode(hasSetTextAction() and hasText("Household")).performTextReplacement("Household 2")
        composeRule.onNodeWithText("Save").performClick()
        assertEquals("Household 2" to "🏠", saved)
        composeRule.onNode(hasSetTextAction() and hasText("Household 2")).assertDoesNotExist()

        composeRule.onNodeWithText("Invite member").assertExists()
        composeRule.onNodeWithText("Delete ledger").performScrollTo().performClick()
        composeRule.onNodeWithText("Delete").performClick()
        assertTrue(deleted)
    }

    @Test
    fun failedSaveKeepsTypedValuesInEditMode() {
        saveSucceeds = false
        show(shared, "u")
        composeRule.onNodeWithContentDescription("Edit ledger").performClick()
        composeRule.onNode(hasSetTextAction() and hasText("Household")).performTextReplacement("Household 2")
        composeRule.onNodeWithText("Save").performClick()
        assertEquals("Household 2" to "🏠", saved)
        composeRule.onNode(hasSetTextAction() and hasText("Household 2")).assertExists()
        composeRule.onNodeWithText("Save").assertExists()
    }

    @Test
    fun nonOwnerIsReadOnlyAndCanLeave() {
        show(shared, "someone-else")
        composeRule.onNodeWithContentDescription("Edit ledger").assertDoesNotExist()
        composeRule.onNodeWithText("Invite member").assertDoesNotExist()
        composeRule.onNodeWithText("Delete ledger").assertDoesNotExist()
        composeRule.onNodeWithText("Members").assertExists()
        composeRule.onNodeWithText("Leave ledger").performScrollTo().performClick()
        composeRule.onNodeWithText("Leave").performClick()
        assertTrue(left)
    }

    @Test
    fun personalShowsNoteAndNoMembers() {
        show(personal, "u")
        composeRule.onNodeWithText("Your private ledger. It can't be shared.").assertExists()
        composeRule.onNodeWithText("Members").assertDoesNotExist()
        composeRule.onNodeWithText("Leave ledger").assertDoesNotExist()
        composeRule.onNodeWithText("Delete ledger").assertDoesNotExist()
    }
}
