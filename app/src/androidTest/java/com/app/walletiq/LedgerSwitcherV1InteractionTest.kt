package com.app.walletiq

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.model.LedgerInfo
import com.app.walletiq.core.model.LedgerType
import com.app.walletiq.core.model.Member
import com.app.walletiq.core.model.MemberRole
import com.app.walletiq.core.model.MemberStatus
import com.app.walletiq.feature.main.ledgerswitcher.LedgerSwitcherScreenV1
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
            WalletIQTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()),
                            LedgerInfo("s1", LedgerType.SHARED, "Household Budget", "🏠", "", "u", emptyList())
                        ),
                        activeLedgerId = "p",
                        syncEnabled = true,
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
            WalletIQTheme(dark = false, palette = ExpensePalette.Emerald) {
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
            WalletIQTheme(dark = false, palette = ExpensePalette.Emerald) {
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
    fun syncOff_addButtonDisabledAndHintShown() {
        composeTestRule.setContent {
            WalletIQTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())
                        ),
                        activeLedgerId = "p",
                        syncEnabled = false,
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
        composeTestRule.onNodeWithText(addSharedButton).assertIsNotEnabled()
        composeTestRule.onNodeWithText(context.getString(R.string.collab_sync_required_hint)).assertIsDisplayed()
    }

    @Test
    fun switchingTabs_changesAddButtonLabel() {
        composeTestRule.setContent {
            WalletIQTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())
                        ),
                        activeLedgerId = "p",
                        syncEnabled = true,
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
            WalletIQTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())
                        ),
                        activeLedgerId = "p",
                        syncEnabled = true,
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

        // Personal has its own "Learn more"; the Trips tab's link is the last one in the tree.
        val learnMore = context.getString(R.string.ledger_v1_learn_more)
        composeTestRule.onAllNodesWithText(learnMore).onLast().performClick()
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
            WalletIQTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = manyLedgers,
                        activeLedgerId = "p",
                        syncEnabled = true,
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
            WalletIQTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())
                        ),
                        activeLedgerId = "p",
                        syncEnabled = true,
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
}
