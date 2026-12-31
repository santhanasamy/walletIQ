package com.sparkwave.walletatease

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import com.sparkwave.walletatease.feature.main.ledgerswitcher.LEARN_MORE_BAR_TAG
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.MemberRole
import com.sparkwave.walletatease.core.model.MemberStatus
import com.sparkwave.walletatease.feature.main.ledgerswitcher.LedgerSwitcherScreenV1
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented Compose interaction tests for LedgerSwitcherScreenV1.
 */
@RunWith(AndroidJUnit4::class)
class LedgerSwitcherV1InteractionTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun tappingLedgerRow_callsOnSelectWithId() {
        var selectedId: String? = null

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()),
                            LedgerInfo("s1", LedgerType.SHARED, "Household Budget", "🏠", "", "u", emptyList())
                        ),
                        activeLedgerId = "p",
                        syncEnabled = true,
                        signedIn = true,
                        currentUid = "u",
                        onBack = {},
                        onSelect = { selectedId = it },
                        onCreateSharedLedger = {},
                        onCreateTrip = {},
                        onOpenDetails = {},
                        onDeleteLedger = {},
                        onLeaveLedger = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Household Budget").performClick()
        composeTestRule.waitForIdle()

        assertEquals("s1", selectedId)
    }

    @Test
    fun overflowMenu_showsEditDeleteForOwned() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()),
                            LedgerInfo("s1", LedgerType.SHARED, "My Ledger", "🏠", "", "u", listOf(
                                Member("m1", "u", "you@example.com", "You", MemberRole.OWNER, MemberStatus.ACTIVE)
                            ))
                        ),
                        activeLedgerId = "p",
                        syncEnabled = true,
                        signedIn = true,
                        currentUid = "u",
                        onBack = {},
                        onSelect = {},
                        onCreateSharedLedger = {},
                        onCreateTrip = {},
                        onOpenDetails = {},
                        onDeleteLedger = {},
                        onLeaveLedger = {}
                    )
                }
            }
        }

        val menuDesc = context.getString(R.string.ledger_menu_options, "My Ledger")
        composeTestRule.onNodeWithContentDescription(menuDesc).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(context.getString(R.string.ledger_menu_edit)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.collab_delete_ledger)).assertIsDisplayed()
    }

    @Test
    fun overflowMenu_showsDetailsLeaveForJoined() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()),
                            LedgerInfo("s2", LedgerType.SHARED, "Project", "💼", "", "v", listOf(
                                Member("m1", "v", "owner@example.com", "Owner", MemberRole.OWNER, MemberStatus.ACTIVE),
                                Member("m2", "u", "you@example.com", "You", MemberRole.EDITOR, MemberStatus.ACTIVE)
                            ))
                        ),
                        activeLedgerId = "p",
                        syncEnabled = true,
                        signedIn = true,
                        currentUid = "u",
                        onBack = {},
                        onSelect = {},
                        onCreateSharedLedger = {},
                        onCreateTrip = {},
                        onOpenDetails = {},
                        onDeleteLedger = {},
                        onLeaveLedger = {}
                    )
                }
            }
        }

        val menuDesc = context.getString(R.string.ledger_menu_options, "Project")
        composeTestRule.onNodeWithContentDescription(menuDesc).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(context.getString(R.string.ledger_menu_details)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.collab_leave_ledger)).assertIsDisplayed()
    }

    @Test
    fun syncOff_addButtonEnabled_showsDialogOnTap() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())
                        ),
                        activeLedgerId = "p",
                        syncEnabled = false,
                        signedIn = true,
                        currentUid = "u",
                        onBack = {},
                        onSelect = {},
                        onCreateSharedLedger = {},
                        onCreateTrip = {},
                        onOpenDetails = {},
                        onDeleteLedger = {},
                        onLeaveLedger = {}
                    )
                }
            }
        }

        // Button is enabled (new behavior)
        val addSharedButton = context.getString(R.string.ledger_v1_add_shared_button)
        composeTestRule.onNodeWithText(addSharedButton).assertIsDisplayed()

        // Tapping shows dialog
        composeTestRule.onNodeWithText(addSharedButton).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Shared ledgers and trips need Online sync").assertIsDisplayed()
    }

    @Test
    fun switchingTabs_changesAddButtonLabel() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())
                        ),
                        activeLedgerId = "p",
                        syncEnabled = true,
                        signedIn = true,
                        currentUid = "u",
                        onBack = {},
                        onSelect = {},
                        onCreateSharedLedger = {},
                        onCreateTrip = {},
                        onOpenDetails = {},
                        onDeleteLedger = {},
                        onLeaveLedger = {}
                    )
                }
            }
        }

        // Initially on Shared tab (index 0)
        val addSharedButton = context.getString(R.string.ledger_v1_add_shared_button)
        composeTestRule.onNodeWithText(addSharedButton).assertIsDisplayed()

        // Switch to Trips tab
        val tripsTab = context.getString(R.string.ledger_v1_tab_trips, 0)
        composeTestRule.onNodeWithText(tripsTab).performClick()
        composeTestRule.waitForIdle()

        val addTripButton = context.getString(R.string.ledger_v1_add_trip_button)
        composeTestRule.onNodeWithText(addTripButton).assertIsDisplayed()
    }

    @Test
    fun learnMoreOnTrips_opensInfoPagerOnTripPage() {
        var infoOpened = false

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())
                        ),
                        activeLedgerId = "p",
                        syncEnabled = true,
                        signedIn = true,
                        currentUid = "u",
                        onBack = {},
                        onSelect = {},
                        onCreateSharedLedger = {},
                        onCreateTrip = {},
                        onOpenDetails = {},
                        onDeleteLedger = {},
                        onLeaveLedger = {}
                    )
                }
            }
        }

        // Switch to Trips tab
        val tripsTab = context.getString(R.string.ledger_v1_tab_trips, 0)
        composeTestRule.onNodeWithText(tripsTab).performClick()
        composeTestRule.waitForIdle()

        // The empty Trips tab shows "Learn more" in the bottom bar, next to New trip.
        composeTestRule.onNodeWithTag(LEARN_MORE_BAR_TAG).performClick()
        composeTestRule.waitForIdle()

        // The info pager opens on the Trip page.
        composeTestRule.onNodeWithText(context.getString(R.string.ledger_info_trip_title)).assertIsDisplayed()
    }

    @Test
    fun manySharedLedgers_addButtonStillDisplayed() {
        val manyLedgers = buildList {
            add(LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()))
            repeat(30) { i ->
                add(LedgerInfo("s$i", LedgerType.SHARED, "Ledger $i", "💼", "", "u", emptyList()))
            }
        }

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = manyLedgers,
                        activeLedgerId = "p",
                        syncEnabled = true,
                        signedIn = true,
                        currentUid = "u",
                        onBack = {},
                        onSelect = {},
                        onCreateSharedLedger = {},
                        onCreateTrip = {},
                        onOpenDetails = {},
                        onDeleteLedger = {},
                        onLeaveLedger = {}
                    )
                }
            }
        }

        val addSharedButton = context.getString(R.string.ledger_v1_add_shared_button)
        composeTestRule.onNodeWithText(addSharedButton).assertIsDisplayed()
    }

    @Test
    fun backArrow_callsOnBackExactlyOnce() {
        var backCount = 0

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())
                        ),
                        activeLedgerId = "p",
                        syncEnabled = true,
                        signedIn = true,
                        currentUid = "u",
                        onBack = { backCount++ },
                        onSelect = {},
                        onCreateSharedLedger = {},
                        onCreateTrip = {},
                        onOpenDetails = {},
                        onDeleteLedger = {},
                        onLeaveLedger = {}
                    )
                }
            }
        }

        val backDesc = context.getString(R.string.desc_back)
        composeTestRule.onNodeWithContentDescription(backDesc).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, backCount)
    }

    @Test
    fun signedOut_createShared_showsNeedsAccountDialog() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "", emptyList())
                        ),
                        activeLedgerId = "p",
                        syncEnabled = false,
                        signedIn = false,
                        currentUid = "",
                        onBack = {},
                        onSelect = {},
                        onCreateSharedLedger = {},
                        onCreateTrip = {},
                        onOpenDetails = {},
                        onDeleteLedger = {},
                        onLeaveLedger = {}
                    )
                }
            }
        }

        // On Shared tab (default), tap Create button
        composeTestRule.onNodeWithText("New shared ledger").performClick()
        composeTestRule.waitForIdle()

        // Dialog shows needs-account title and body
        composeTestRule.onNodeWithText("Shared ledgers and trips need an online account").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign in with your account and turn on Online sync to share ledgers and plan trips.").assertIsDisplayed()

        // Has Learn more and Cancel, no Enable sync (use onLast for Learn more as there are multiple)
        composeTestRule.onAllNodesWithText("Learn more").onLast().assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").assertIsDisplayed()
        composeTestRule.onNodeWithText("Enable sync").assertDoesNotExist()
    }

    @Test
    fun signedIn_syncOff_createShared_showsNeedsSyncDialogWithEnableSync() {
        var enableSyncCalled = false

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())
                        ),
                        activeLedgerId = "p",
                        syncEnabled = false,
                        signedIn = true,
                        currentUid = "u",
                        onBack = {},
                        onSelect = {},
                        onCreateSharedLedger = {},
                        onCreateTrip = {},
                        onOpenDetails = {},
                        onDeleteLedger = {},
                        onLeaveLedger = {},
                        onEnableSync = { enableSyncCalled = true }
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("New shared ledger").performClick()
        composeTestRule.waitForIdle()

        // Dialog shows needs-sync title
        composeTestRule.onNodeWithText("Shared ledgers and trips need Online sync").assertIsDisplayed()
        composeTestRule.onNodeWithText("Turn on Online sync so members can see the same ledger.").assertIsDisplayed()

        // Has Enable sync button
        composeTestRule.onNodeWithText("Enable sync").assertIsDisplayed()

        // Tap Enable sync fires callback
        composeTestRule.onNodeWithText("Enable sync").performClick()
        composeTestRule.waitForIdle()
        assertEquals(true, enableSyncCalled)
    }

    @Test
    fun learnMoreFromSharedTab_opensGuidePage1() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "", emptyList())
                        ),
                        activeLedgerId = "p",
                        syncEnabled = false,
                        signedIn = false,
                        currentUid = "",
                        onBack = {},
                        onSelect = {},
                        onCreateSharedLedger = {},
                        onCreateTrip = {},
                        onOpenDetails = {},
                        onDeleteLedger = {},
                        onLeaveLedger = {}
                    )
                }
            }
        }

        // Tap Create on Shared tab (default tab 0)
        composeTestRule.onNodeWithText("New shared ledger").performClick()
        composeTestRule.waitForIdle()

        // Dialog should be showing, tap Learn more (use onLast since there are multiple Learn more buttons)
        composeTestRule.onAllNodesWithText("Learn more").onLast().performClick()
        composeTestRule.waitForIdle()

        // Should show Shared Ledger page (page 1)
        composeTestRule.onNodeWithText("Shared Ledger").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Page 2 of 3").assertIsDisplayed()
    }

    @Test
    fun learnMoreFromTripsTab_opensGuidePage2() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "", emptyList())
                        ),
                        activeLedgerId = "p",
                        syncEnabled = false,
                        signedIn = false,
                        currentUid = "",
                        onBack = {},
                        onSelect = {},
                        onCreateSharedLedger = {},
                        onCreateTrip = {},
                        onOpenDetails = {},
                        onDeleteLedger = {},
                        onLeaveLedger = {}
                    )
                }
            }
        }

        // Switch to Trips tab
        composeTestRule.onNodeWithText("Trips (0)").performClick()
        composeTestRule.waitForIdle()

        // Tap Create on Trips tab
        composeTestRule.onNodeWithText("New trip").performClick()
        composeTestRule.waitForIdle()

        // Tap Learn more in dialog (use onLast since there are multiple Learn more buttons)
        composeTestRule.onAllNodesWithText("Learn more").onLast().performClick()
        composeTestRule.waitForIdle()

        // Should show Trip page (page 2)
        composeTestRule.onNodeWithText("Trip").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Page 3 of 3").assertIsDisplayed()
    }

    @Test
    fun signedIn_syncOn_createShared_callsCreateDirectly() {
        var createSharedCalled = false

        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())
                        ),
                        activeLedgerId = "p",
                        syncEnabled = true,
                        signedIn = true,
                        currentUid = "u",
                        onBack = {},
                        onSelect = {},
                        onCreateSharedLedger = { createSharedCalled = true },
                        onCreateTrip = {},
                        onOpenDetails = {},
                        onDeleteLedger = {},
                        onLeaveLedger = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("New shared ledger").performClick()
        composeTestRule.waitForIdle()

        // No dialog should appear
        composeTestRule.onNodeWithText("Shared ledgers and trips need an online account").assertDoesNotExist()
        composeTestRule.onNodeWithText("Shared ledgers and trips need Online sync").assertDoesNotExist()

        // Create callback was called
        assertEquals(true, createSharedCalled)
    }
}
