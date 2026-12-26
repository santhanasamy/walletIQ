package com.app.walletiq

import android.graphics.Bitmap
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.model.LedgerInfo
import com.app.walletiq.core.model.LedgerType
import com.app.walletiq.feature.main.LedgerSwitcherContent
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LedgerSwitcherSheetTest {
    @get:Rule val composeRule = createComposeRule()

    private val ledgers = listOf(
        LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()),
        LedgerInfo("s", LedgerType.SHARED, "Household", "🏠", "", "u", emptyList()),
        LedgerInfo("t", LedgerType.TRIP, "Orlando", "✈️", "", "u", emptyList())
    )

    @Test
    fun selectingALedgerAndCreateActionsWork() {
        var selected = ""
        var trips = 0
        composeRule.setContent {
            WalletIQTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherContent(ledgers, "p", syncEnabled = true,
                        onSelect = { selected = it }, onCreateSharedLedger = {}, onCreateTrip = { trips++ })
                }
            }
        }
        composeRule.onNodeWithText("New shared ledger").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText("New trip").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Orlando").performClick()
        assertEquals("t", selected)
        assertEquals(1, trips)

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.getExternalFilesDir(null), "walletiq_tests").apply { mkdirs() }
        File(dir, "ledger_switcher.png").outputStream().use {
            composeRule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun createActionsDisabledWithoutSync() {
        composeRule.setContent {
            WalletIQTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherContent(ledgers, "p", syncEnabled = false,
                        onSelect = {}, onCreateSharedLedger = {}, onCreateTrip = {})
                }
            }
        }
        composeRule.onNodeWithText("New shared ledger").assertIsNotEnabled()
        composeRule.onNodeWithText("New trip").assertIsNotEnabled()
    }

    @Test
    fun ownerMenuEditsAddsMemberAndDeletes() {
        var edited: Triple<String, String, String>? = null
        var added: Triple<String, String, String>? = null
        var deleted = ""
        composeRule.setContent {
            WalletIQTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherContent(ledgers, "p", syncEnabled = true,
                        onSelect = {}, onCreateSharedLedger = {}, onCreateTrip = {},
                        currentUid = "u",
                        onEditLedger = { id, name, emoji -> edited = Triple(id, name, emoji) },
                        onAddMember = { id, email, name -> added = Triple(id, email, name) },
                        onDeleteLedger = { deleted = it })
                }
            }
        }
        composeRule.onNodeWithContentDescription("Options for Orlando").performClick()
        composeRule.onNodeWithText("Edit").performClick()
        composeRule.onNode(hasSetTextAction() and hasText("Orlando")).performTextReplacement("Orlando 2027")
        composeRule.onNodeWithText("Save").performClick()
        assertEquals(Triple("t", "Orlando 2027", "✈️"), edited)

        composeRule.onNodeWithContentDescription("Options for Orlando").performClick()
        composeRule.onNodeWithText("Add member").performClick()
        composeRule.onNode(hasSetTextAction() and hasText("Email")).performTextInput("Sam.Lee@example.com")
        // The name defaults to the email prefix.
        composeRule.onNode(hasSetTextAction() and hasText("Sam.Lee")).assertExists()
        composeRule.onNodeWithText("Send invite").performClick()
        assertEquals(Triple("t", "sam.lee@example.com", "Sam.Lee"), added)

        composeRule.onNodeWithContentDescription("Options for Household").performClick()
        composeRule.onNodeWithText("Delete ledger").performClick()
        composeRule.onNodeWithText("Delete").performClick()
        assertEquals("s", deleted)
    }

    @Test
    fun memberWhoIsNotOwnerCanOnlyLeave() {
        var left = ""
        composeRule.setContent {
            WalletIQTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherContent(ledgers, "p", syncEnabled = true,
                        onSelect = {}, onCreateSharedLedger = {}, onCreateTrip = {},
                        currentUid = "someone-else",
                        onLeaveLedger = { left = it })
                }
            }
        }
        composeRule.onNodeWithContentDescription("Options for Personal").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Options for Orlando").performClick()
        composeRule.onNodeWithText("Edit").assertDoesNotExist()
        composeRule.onNodeWithText("Delete ledger").assertDoesNotExist()
        composeRule.onNodeWithText("Leave ledger").performClick()
        composeRule.onNodeWithText("Leave").performClick()
        assertEquals("t", left)
    }
}
