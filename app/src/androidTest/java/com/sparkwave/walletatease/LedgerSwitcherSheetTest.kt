package com.sparkwave.walletatease

import android.graphics.Bitmap
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.feature.main.LedgerSwitcherContent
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
    fun allThreeSectionsShowWithEducationWhenEmpty() {
        composeRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherContent(ledgers.take(1), "p", syncEnabled = true,
                        onSelect = {}, onCreateSharedLedger = {}, onCreateTrip = {})
                }
            }
        }
        // The section header and the personal ledger row both read "Personal".
        composeRule.onAllNodesWithText("Personal").assertCountEquals(2)
        composeRule.onNodeWithText("Your private ledger. It can't be shared.").assertExists()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Share a Ledger"))
        composeRule.onNodeWithText("Shared").assertExists()
        composeRule.onNodeWithText("Share a Ledger").assertExists()
        composeRule.onNodeWithText("New shared ledger").assertExists()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Track a Trip"))
        composeRule.onNodeWithText("Trips").assertExists()
        composeRule.onNodeWithText("Track a Trip").assertExists()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("New trip"))
        composeRule.onNodeWithText("New trip").assertExists()
    }

    @Test
    fun selectingALedgerAndCreateActionsWork() {
        var selected = ""
        var trips = 0
        composeRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherContent(ledgers, "p", syncEnabled = true,
                        onSelect = { selected = it }, onCreateSharedLedger = {}, onCreateTrip = { trips++ })
                }
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("New shared ledger"))
        composeRule.onNodeWithText("New shared ledger").assertIsDisplayed().assertIsEnabled()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("New trip"))
        composeRule.onNodeWithText("New trip").assertIsDisplayed().performClick()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Orlando"))
        composeRule.onNodeWithText("Orlando").performClick()
        assertEquals("t", selected)
        assertEquals(1, trips)

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.getExternalFilesDir(null), "walletatease_tests").apply { mkdirs() }
        File(dir, "ledger_switcher.png").outputStream().use {
            composeRule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun createActionsDisabledWithoutSync() {
        composeRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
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
    fun ownerMenuShowsOnlyEditAndDelete() {
        var opened: LedgerInfo? = null
        var deleted = ""
        composeRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherContent(ledgers, "p", syncEnabled = true,
                        onSelect = {}, onCreateSharedLedger = {}, onCreateTrip = {},
                        currentUid = "u",
                        onOpenDetails = { opened = it },
                        onDeleteLedger = { deleted = it })
                }
            }
        }
        composeRule.onNodeWithContentDescription("Options for Household").performClick()
        composeRule.onNodeWithText("Edit").assertExists()
        composeRule.onNodeWithText("Delete ledger").assertExists()
        composeRule.onNodeWithText("Add member").assertDoesNotExist()
        composeRule.onNodeWithText("Trip details").assertDoesNotExist()
        composeRule.onNodeWithText("Edit").performClick()
        assertEquals("s", opened?.id)

        composeRule.onNodeWithContentDescription("Options for Personal").performClick()
        composeRule.onNodeWithText("Edit").assertExists()
        composeRule.onNodeWithText("Delete ledger").assertDoesNotExist()
        composeRule.onNodeWithText("Edit").performClick()
        assertEquals("p", opened?.id)

        composeRule.onNodeWithContentDescription("Options for Household").performClick()
        composeRule.onNodeWithText("Delete ledger").performClick()
        composeRule.onNodeWithText("Delete").performClick()
        assertEquals("s", deleted)
    }

    @Test
    fun memberWhoIsNotOwnerSeesDetailsAndLeave() {
        var opened: LedgerInfo? = null
        var left = ""
        composeRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherContent(ledgers, "p", syncEnabled = true,
                        onSelect = {}, onCreateSharedLedger = {}, onCreateTrip = {},
                        currentUid = "someone-else",
                        onOpenDetails = { opened = it },
                        onLeaveLedger = { left = it })
                }
            }
        }
        composeRule.onNodeWithContentDescription("Options for Personal").assertDoesNotExist()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Options for Orlando"))
        composeRule.onNodeWithContentDescription("Options for Orlando").performClick()
        composeRule.onNodeWithText("Edit").assertDoesNotExist()
        composeRule.onNodeWithText("Delete ledger").assertDoesNotExist()
        composeRule.onNodeWithText("Details").performClick()
        assertEquals("t", opened?.id)

        composeRule.onNodeWithContentDescription("Options for Orlando").performClick()
        composeRule.onNodeWithText("Leave ledger").performClick()
        composeRule.onNodeWithText("Leave").performClick()
        assertEquals("t", left)
    }
}
