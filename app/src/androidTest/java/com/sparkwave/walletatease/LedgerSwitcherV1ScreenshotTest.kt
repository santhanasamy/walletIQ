package com.sparkwave.walletatease

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.content.Context
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.featuretoggle.FeatureToggle
import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.MemberRole
import com.sparkwave.walletatease.core.model.MemberStatus
import com.sparkwave.walletatease.feature.main.ledgerswitcher.LedgerSwitcherScreenV1
import com.sparkwave.walletatease.feature.main.ledgerswitcher.LedgerTypeInfoScreen
import com.sparkwave.walletatease.feature.settings.apptoggles.AppTogglesScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * Captures screenshots of the Ledger Switcher V1 full-screen UI and the App Toggles page
 * in various states for UI review.
 */
@RunWith(AndroidJUnit4::class)
class LedgerSwitcherV1ScreenshotTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private fun captureScreenshot(filename: String, useExternalFiles: Boolean = false): File {
        composeTestRule.waitForIdle()
        Thread.sleep(300) // Allow animations to settle

        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()

        val file = if (useExternalFiles) {
            // For app toggles that fail with EACCES on /sdcard/Download
            val context = ApplicationProvider.getApplicationContext<Context>()
            File(context.getExternalFilesDir(null), filename)
        } else {
            // For ledger screenshots - Download directory survives app uninstall
            File("/sdcard/Download/$filename")
        }

        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        return file
    }

    @Test
    fun v1_light_shared_tab() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()),
                            LedgerInfo("s1", LedgerType.SHARED, "Household Budget", "🏠", "", "u", listOf(
                                Member("m1", "u", "you@example.com", "Alex", MemberRole.OWNER, MemberStatus.ACTIVE),
                                Member("m2", "v", "partner@example.com", "Sam", MemberRole.EDITOR, MemberStatus.ACTIVE)
                            )),
                            LedgerInfo("s2", LedgerType.SHARED, "Project Expenses", "💼", "", "v", listOf(
                                Member("m3", "v", "owner@example.com", "Chris", MemberRole.OWNER, MemberStatus.ACTIVE),
                                Member("m4", "u", "you@example.com", "Alex", MemberRole.EDITOR, MemberStatus.ACTIVE)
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
        captureScreenshot("v1_light_shared_tab.png")
    }

    @Test
    fun v1_light_trips_tab() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()),
                            LedgerInfo("t", LedgerType.TRIP, "Orlando Trip 2027", "✈️", "", "u", listOf(
                                Member("m5", "u", "you@example.com", "Alex", MemberRole.OWNER, MemberStatus.ACTIVE),
                                Member("m6", "w", "friend@example.com", "Jordan", MemberRole.EDITOR, MemberStatus.ACTIVE),
                                Member("m7", "x", "friend2@example.com", "Taylor", MemberRole.EDITOR, MemberStatus.ACTIVE)
                            ), startDate = "2027-03-12", endDate = "2027-03-18", currency = "USD")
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
        captureScreenshot("v1_light_trips_tab.png")
    }

    @Test
    fun v1_dark_trip_active() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerSwitcherScreenV1(
                        ledgers = listOf(
                            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()),
                            LedgerInfo("t", LedgerType.TRIP, "Orlando Trip 2027", "✈️", "", "u", listOf(
                                Member("m5", "u", "you@example.com", "Alex", MemberRole.OWNER, MemberStatus.ACTIVE),
                                Member("m6", "w", "friend@example.com", "Jordan", MemberRole.EDITOR, MemberStatus.ACTIVE)
                            ), startDate = "2027-03-12", endDate = "2027-03-18", currency = "USD")
                        ),
                        activeLedgerId = "t",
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
        captureScreenshot("v1_dark_trip_active.png")
    }

    @Test
    fun v1_empty_shared() {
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
        captureScreenshot("v1_empty_shared.png")
    }

    @Test
    fun v1_empty_trips() {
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
        // Click the Trips tab
        composeTestRule.onNodeWithText("Trips (0)").performClick()
        composeTestRule.waitForIdle()
        Thread.sleep(200)
        captureScreenshot("v1_empty_trips.png")
    }

    @Test
    fun v1_sync_off_empty() {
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
        captureScreenshot("v1_sync_off_empty.png")
    }

    @Test
    fun v1_long_names() {
        val manyLedgers = buildList {
            add(LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()))
            repeat(15) { i ->
                add(
                    LedgerInfo(
                        "s$i",
                        LedgerType.SHARED,
                        "Very Long Shared Ledger Name That Should Ellipsize Properly Number $i",
                        "💼",
                        "",
                        if (i % 2 == 0) "u" else "v",
                        listOf(
                            Member("m1", "u", "you@example.com", "Alex", MemberRole.OWNER, MemberStatus.ACTIVE),
                            Member("m2", "v", "other@example.com", "Sam", MemberRole.EDITOR, MemberStatus.ACTIVE)
                        )
                    )
                )
            }
            repeat(5) { i ->
                add(
                    LedgerInfo(
                        "t$i",
                        LedgerType.TRIP,
                        "Extremely Long Trip Name That Definitely Needs To Ellipsize Properly $i",
                        "✈️",
                        "",
                        "u",
                        listOf(
                            Member("m1", "u", "you@example.com", "Alex", MemberRole.OWNER, MemberStatus.ACTIVE)
                        ),
                        startDate = "2027-03-12",
                        endDate = "2027-03-18",
                        currency = "USD"
                    )
                )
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
        Thread.sleep(400) // Allow list to settle
        captureScreenshot("v1_long_names.png")
    }

    @Test
    fun info_p1() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerTypeInfoScreen(onClose = {}, syncEnabled = false, onEnableSync = {}, initialPage = 0)
                }
            }
        }
        Thread.sleep(400) // Wait for the pager to settle
        captureScreenshot("info_p1.png")
    }

    @Test
    fun info_p2() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerTypeInfoScreen(onClose = {}, syncEnabled = false, onEnableSync = {}, initialPage = 1)
                }
            }
        }
        Thread.sleep(400)
        captureScreenshot("info_p2.png")
    }

    @Test
    fun info_p3() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    LedgerTypeInfoScreen(onClose = {}, syncEnabled = false, onEnableSync = {}, initialPage = 2)
                }
            }
        }
        Thread.sleep(400)
        captureScreenshot("info_p3.png")
    }

    @Test
    fun app_toggles_light() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Surface {
                    AppTogglesScreen(
                        toggles = listOf(
                            FeatureToggle(
                                key = "ledger_switcher_fullscreen_v1",
                                title = "Full-screen ledger switcher (V1)",
                                description = "Open Switch Ledger as a full-screen page with ledger details and a ledger-type guide.",
                                default = false,
                                enabled = false,
                                overridden = false
                            ),
                            FeatureToggle(
                                key = "sample_feature",
                                title = "Sample Feature Toggle",
                                description = "A sample feature to demonstrate the changed state and reset functionality.",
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
        captureScreenshot("app_toggles_light.png", useExternalFiles = true)
    }

    @Test
    fun app_toggles_dark() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
                Surface {
                    AppTogglesScreen(
                        toggles = listOf(
                            FeatureToggle(
                                key = "ledger_switcher_fullscreen_v1",
                                title = "Full-screen ledger switcher (V1)",
                                description = "Open Switch Ledger as a full-screen page with ledger details and a ledger-type guide.",
                                default = false,
                                enabled = true,
                                overridden = true
                            ),
                            FeatureToggle(
                                key = "another_toggle",
                                title = "Another Feature",
                                description = "Another feature to show multiple toggles in the dark theme.",
                                default = true,
                                enabled = true,
                                overridden = false
                            )
                        ),
                        onToggle = { _, _ -> },
                        onResetAll = {}
                    )
                }
            }
        }
        captureScreenshot("app_toggles_dark.png", useExternalFiles = true)
    }
}
