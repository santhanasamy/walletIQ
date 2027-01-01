package com.sparkwave.walletatease

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sparkwave.walletatease.core.datareset.FailReason
import com.sparkwave.walletatease.core.datareset.HardAction
import com.sparkwave.walletatease.core.datareset.HardTarget
import com.sparkwave.walletatease.core.datareset.LedgerResetOutcome
import com.sparkwave.walletatease.core.datareset.PersonScope
import com.sparkwave.walletatease.core.datareset.ResetCount
import com.sparkwave.walletatease.core.datareset.ResetPerson
import com.sparkwave.walletatease.core.datareset.ResetProgress
import com.sparkwave.walletatease.core.datareset.ResetUiState
import com.sparkwave.walletatease.core.datareset.SoftTarget
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.MemberRole
import com.sparkwave.walletatease.core.model.MemberStatus
import com.sparkwave.walletatease.feature.settings.reset.ResetDataScreen
import com.sparkwave.walletatease.feature.settings.reset.ResetProgressDialog
import com.sparkwave.walletatease.feature.settings.reset.ResetResultDialog
import com.sparkwave.walletatease.feature.settings.reset.ResetWarningDialog
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * Screenshot captures for the Reset Data feature: tabbed interface (soft/hard),
 * selected people, checklist, warning, progress and result dialogs.
 */
@RunWith(AndroidJUnit4::class)
class ResetDataScreenshotTest {
	@get:Rule
	val composeTestRule = createAndroidComposeRule<ComponentActivity>()

	private fun captureScreenshot(filename: String) {
		composeTestRule.waitForIdle()
		Thread.sleep(300)

		val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
		val outputDir = File("/sdcard/Download")
		if (!outputDir.exists()) {
			outputDir.mkdirs()
		}
		val file = File(outputDir, filename)

		FileOutputStream(file).use { out ->
			bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
		}
	}

	private val personal = LedgerInfo(
		"p", LedgerType.PERSONAL, "Personal", "👤", "", "u1", emptyList()
	)

	private val household = LedgerInfo(
		"s1", LedgerType.SHARED, "Household", "🏠", "", "u1",
		listOf(
			Member("m1", "u1", "you@example.com", "You", MemberRole.OWNER, MemberStatus.ACTIVE),
			Member("m2", "u2", "partner@example.com", "Partner", MemberRole.EDITOR, MemberStatus.ACTIVE)
		)
	)

	private val orlando = LedgerInfo(
		"t1", LedgerType.TRIP, "Orlando", "✈️", "", "u1",
		listOf(
			Member("m1", "u1", "you@example.com", "You", MemberRole.OWNER, MemberStatus.ACTIVE),
			Member("m2", "u2", "jane@example.com", "Jane", MemberRole.EDITOR, MemberStatus.ACTIVE),
			Member("m3", "u3", "tom@example.com", "Tom", MemberRole.EDITOR, MemberStatus.ACTIVE)
		)
	)

	private val workViewer = LedgerInfo(
		"v1", LedgerType.SHARED, "Work Expenses", "💼", "", "u2",
		listOf(
			Member("m1", "u2", "owner@work.com", "Manager", MemberRole.OWNER, MemberStatus.ACTIVE),
			Member("m2", "u1", "you@work.com", "You", MemberRole.VIEWER, MemberStatus.ACTIVE)
		)
	)

	@Test
	fun resetSoftTab_light() {
		val state = ResetUiState(
			soft = listOf(
				SoftTarget(personal, emptyList(), PersonScope.EVERYONE, emptySet(), false),
				SoftTarget(
					household,
					listOf(
						ResetPerson("m1", "u1", "You", true),
						ResetPerson("m2", "u2", "Partner", false)
					),
					PersonScope.ONLY_ME,
					emptySet(),
					matchByLastEditor = true
				),
				SoftTarget(
					orlando,
					listOf(
						ResetPerson("m1", "u1", "You", true),
						ResetPerson("m2", "u2", "Jane", false),
						ResetPerson("m3", "u3", "Tom", false)
					),
					PersonScope.EVERYONE,
					emptySet(),
					matchByLastEditor = false
				)
			),
			hard = emptyList(),
			syncEnabled = true
		)

		composeTestRule.setContent {
			WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
				Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
					ResetDataScreen(state, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})
				}
			}
		}

		captureScreenshot("reset_soft_tab.png")
	}

	@Test
	fun resetHardTab_dark() {
		val state = ResetUiState(
			soft = emptyList(),
			hard = listOf(
				HardTarget(personal, HardAction.EMPTY, true, 0, false),
				HardTarget(household, HardAction.DELETE, true, 1, true),
				HardTarget(orlando, HardAction.LEAVE, false, 2, false),
				HardTarget(workViewer, HardAction.SKIP_VIEWER, false, 0, false)
			),
			syncEnabled = true
		)

		composeTestRule.setContent {
			WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
				Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
					ResetDataScreen(state, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})
				}
			}
		}

		composeTestRule.onNodeWithText("Hard Reset").performClick()
		composeTestRule.waitForIdle()
		captureScreenshot("reset_hard_tab.png")
	}

	@Test
	fun resetSoftSelectedPeople() {
		val state = ResetUiState(
			soft = listOf(
				SoftTarget(
					household,
					listOf(
						ResetPerson("m1", "u1", "You", true),
						ResetPerson("m2", "u2", "Partner", false)
					),
					PersonScope.SELECTED,
					setOf("m1"),
					matchByLastEditor = true
				),
				SoftTarget(
					orlando,
					listOf(
						ResetPerson("m1", "u1", "You", true),
						ResetPerson("m2", "u2", "Jane", false),
						ResetPerson("m3", "u3", "Tom", false)
					),
					PersonScope.SELECTED,
					setOf("m2", "m3"),
					matchByLastEditor = false
				)
			),
			hard = emptyList(),
			syncEnabled = true
		)

		composeTestRule.setContent {
			WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
				Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
					ResetDataScreen(state, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})
				}
			}
		}

		captureScreenshot("reset_soft_selected_people.png")
	}

	@Test
	fun resetHardSelected() {
		val state = ResetUiState(
			soft = emptyList(),
			hard = listOf(
				HardTarget(personal, HardAction.EMPTY, true, 0, false),
				HardTarget(household, HardAction.DELETE, true, 1, true),
				HardTarget(orlando, HardAction.LEAVE, false, 2, false),
				HardTarget(workViewer, HardAction.SKIP_VIEWER, false, 0, false)
			),
			syncEnabled = true
		)

		composeTestRule.setContent {
			WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
				Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
					ResetDataScreen(state, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})
				}
			}
		}

		composeTestRule.onNodeWithText("Hard Reset").performClick()
		composeTestRule.waitForIdle()
		captureScreenshot("reset_hard_selected.png")
	}

	@Test
	fun resetWarning() {
		val counts = listOf(
			ResetCount("Personal", emptyList(), 45, 0),
			ResetCount(
				"Household",
				listOf(
					ResetPerson("m1", "u1", "You", true),
					ResetPerson("m2", "u2", "Partner", false)
				),
				23, 5, othersAffected = 1, unsynced = false
			),
			ResetCount(
				"Orlando",
				listOf(
					ResetPerson("m2", "u2", "Jane", false),
					ResetPerson("m3", "u3", "Tom", false)
				),
				12, 2, othersAffected = 2, unsynced = true
			)
		)

		composeTestRule.setContent {
			WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
				var showDialog by remember { mutableStateOf(true) }
				if (showDialog) {
					ResetWarningDialog(counts, false, "Personal", {}, {}, { showDialog = false })
				}
			}
		}

		captureScreenshot("reset_warning.png")
	}

	@Test
	fun resetProgress() {
		composeTestRule.setContent {
			WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
				ResetProgressDialog(ResetProgress(2, 4))
			}
		}

		captureScreenshot("reset_progress.png")
	}

	@Test
	fun resetResult() {
		val results = listOf(
			LedgerResetOutcome.Done("Personal", 45, 0, action = HardAction.EMPTY),
			LedgerResetOutcome.Done("Household", 23, 5, action = null),
			LedgerResetOutcome.Failed("Orlando", FailReason.OFFLINE)
		)

		composeTestRule.setContent {
			WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
				var showDialog by remember { mutableStateOf(true) }
				if (showDialog) {
					ResetResultDialog(results, { showDialog = false })
				}
			}
		}

		captureScreenshot("reset_result.png")
	}
}
