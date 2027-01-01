package com.sparkwave.walletatease.feature.settings.reset

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.datareset.HardAction
import com.sparkwave.walletatease.core.datareset.HardTarget
import com.sparkwave.walletatease.core.datareset.PersonScope
import com.sparkwave.walletatease.core.datareset.ResetPerson
import com.sparkwave.walletatease.core.datareset.ResetUiState
import com.sparkwave.walletatease.core.datareset.SoftTarget
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.TopBarTitle
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.MemberRole
import com.sparkwave.walletatease.core.model.MemberStatus

/**
 * Reset Data screen (Settings page 10): Tabbed interface (Soft reset | Hard reset) with compact
 * What's removed/stays sections and pinned bottom action bar. Takes plain state and callbacks.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ResetDataScreen(
	state: ResetUiState,
	onSoftScope: (ledgerId: String, PersonScope) -> Unit,
	onTogglePerson: (ledgerId: String, memberId: String) -> Unit,
	onSoftReset: () -> Unit,
	onToggleHard: (ledgerId: String) -> Unit,
	onSelectAllHard: () -> Unit,
	onHardReset: () -> Unit,
	onBack: () -> Unit = {}
) {
	var selectedTab by rememberSaveable { mutableIntStateOf(0) }
	val colors = MaterialTheme.colorScheme

	Scaffold(
		containerColor = colors.background,
		topBar = {
			TopAppBar(
				title = { TopBarTitle(stringResource(R.string.reset_data_title)) },
				navigationIcon = {
					IconButton(onClick = onBack) {
						AppIcon(AppGlyph.Previous, description = stringResource(R.string.desc_back))
					}
				},
				colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
			)
		},
		bottomBar = {
			ResetBottomBar(
				selectedTab = selectedTab,
				softEnabled = state.soft.isNotEmpty(),
				hardEnabled = state.hard.any { it.selected },
				onSoftReset = onSoftReset,
				onHardReset = onHardReset
			)
		}
	) { padding ->
		Box(
			Modifier
				.fillMaxSize()
				.padding(padding),
			contentAlignment = Alignment.TopCenter
		) {
			Box(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
				LazyColumn(
					contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
					verticalArrangement = Arrangement.spacedBy(12.dp)
				) {
					item(key = "tabs") {
						PrimaryTabRow(
							selectedTabIndex = selectedTab,
							containerColor = colors.background,
							divider = {}
						) {
							Tab(
								selected = selectedTab == 0,
								onClick = { selectedTab = 0 },
								selectedContentColor = colors.primary,
								unselectedContentColor = colors.onSurfaceVariant,
								text = { Text(stringResource(R.string.reset_soft_title)) }
							)
							Tab(
								selected = selectedTab == 1,
								onClick = { selectedTab = 1 },
								selectedContentColor = colors.primary,
								unselectedContentColor = colors.onSurfaceVariant,
								text = { Text(stringResource(R.string.reset_hard_title)) }
							)
						}
					}

					item(key = "tab_content") {
						when (selectedTab) {
							0 -> SoftResetTab(
								targets = state.soft,
								onScopeChange = onSoftScope,
								onTogglePerson = onTogglePerson
							)
							1 -> HardResetTab(
								targets = state.hard,
								onToggle = onToggleHard,
								onSelectAll = onSelectAllHard
							)
						}
					}
				}
			}
		}
	}
}

@Composable
private fun ResetBottomBar(
	selectedTab: Int,
	softEnabled: Boolean,
	hardEnabled: Boolean,
	onSoftReset: () -> Unit,
	onHardReset: () -> Unit
) {
	val colors = MaterialTheme.colorScheme
	Surface(
		modifier = Modifier.fillMaxWidth(),
		color = colors.surfaceContainer,
		shadowElevation = 8.dp
	) {
		Column(
			Modifier
				.fillMaxWidth()
				.navigationBarsPadding()
				.padding(horizontal = 24.dp, vertical = 12.dp)
		) {
			Button(
				onClick = if (selectedTab == 0) onSoftReset else onHardReset,
				enabled = if (selectedTab == 0) softEnabled else hardEnabled,
				colors = ButtonDefaults.buttonColors(
					containerColor = colors.error,
					contentColor = colors.onError
				),
				modifier = Modifier.fillMaxWidth()
			) {
				Text(
					if (selectedTab == 0) stringResource(R.string.reset_soft_button)
					else stringResource(R.string.reset_hard_button)
				)
			}
		}
	}
}

@Composable
private fun SoftResetTab(
	targets: List<SoftTarget>,
	onScopeChange: (ledgerId: String, PersonScope) -> Unit,
	onTogglePerson: (ledgerId: String, memberId: String) -> Unit
) {
	val colors = MaterialTheme.colorScheme

	Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
		Text(
			stringResource(R.string.reset_soft_summary),
			style = MaterialTheme.typography.bodyMedium,
			color = colors.onSurfaceVariant
		)

		// Compact What's removed / What stays
		Row(
			Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.spacedBy(12.dp)
		) {
			Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
				Text(
					stringResource(R.string.reset_soft_removed),
					style = MaterialTheme.typography.labelMedium,
					fontWeight = FontWeight.SemiBold
				)
				Text(
					stringResource(R.string.reset_soft_removed_list),
					style = MaterialTheme.typography.bodySmall,
					color = colors.onSurfaceVariant
				)
			}
			Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
				Text(
					stringResource(R.string.reset_soft_stays),
					style = MaterialTheme.typography.labelMedium,
					fontWeight = FontWeight.SemiBold
				)
				Text(
					stringResource(R.string.reset_soft_stays_list),
					style = MaterialTheme.typography.bodySmall,
					color = colors.onSurfaceVariant
				)
			}
		}

		if (targets.isNotEmpty()) {
			HorizontalDivider()

			targets.forEach { target ->
				SoftLedgerRow(
					target = target,
					onScopeChange = onScopeChange,
					onTogglePerson = onTogglePerson
				)
			}
		}
	}
}

@Composable
private fun SoftLedgerRow(
	target: SoftTarget,
	onScopeChange: (ledgerId: String, PersonScope) -> Unit,
	onTogglePerson: (ledgerId: String, memberId: String) -> Unit
) {
	val colors = MaterialTheme.colorScheme
	Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Box(
				contentAlignment = Alignment.Center,
				modifier = Modifier.size(36.dp).clip(CircleShape).background(colors.primaryContainer)
			) {
				Text(target.ledger.emoji.ifBlank { "📒" }, fontSize = 20.sp)
			}
			Spacer(Modifier.width(12.dp))
			Column(Modifier.weight(1f)) {
				Text(
					target.ledger.name,
					style = MaterialTheme.typography.bodyMedium,
					fontWeight = FontWeight.Medium,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis
				)
				if (target.ledger.type == LedgerType.PERSONAL) {
					Text(
						stringResource(R.string.reset_soft_all_transactions),
						style = MaterialTheme.typography.bodySmall,
						color = colors.onSurfaceVariant
					)
				}
			}
		}

		// Scope chooser for shared/trip
		if (target.people.isNotEmpty()) {
			SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
				SegmentedButton(
					selected = target.scope == PersonScope.EVERYONE,
					onClick = { onScopeChange(target.ledger.id, PersonScope.EVERYONE) },
					shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3)
				) {
					Text(stringResource(R.string.reset_soft_everyone), style = MaterialTheme.typography.labelMedium)
				}
				SegmentedButton(
					selected = target.scope == PersonScope.ONLY_ME,
					onClick = { onScopeChange(target.ledger.id, PersonScope.ONLY_ME) },
					shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3)
				) {
					Text(stringResource(R.string.reset_soft_only_me), style = MaterialTheme.typography.labelMedium)
				}
				SegmentedButton(
					selected = target.scope == PersonScope.SELECTED,
					onClick = { onScopeChange(target.ledger.id, PersonScope.SELECTED) },
					shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3)
				) {
					Text(stringResource(R.string.reset_soft_choose), style = MaterialTheme.typography.labelMedium)
				}
			}

			// Caption for shared ledgers
			if (target.matchByLastEditor && target.scope != PersonScope.EVERYONE) {
				Text(
					stringResource(R.string.reset_soft_editor_note),
					style = MaterialTheme.typography.labelSmall,
					color = colors.onSurfaceVariant
				)
			}

			// Selected people checkboxes
			if (target.scope == PersonScope.SELECTED) {
				target.people.forEach { person ->
					PersonCheckbox(
						person = person,
						checked = person.memberId in target.selected,
						onToggle = { onTogglePerson(target.ledger.id, person.memberId) }
					)
				}
			}
		}
	}
}

@Composable
private fun PersonCheckbox(
	person: ResetPerson,
	checked: Boolean,
	onToggle: () -> Unit
) {
	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier
			.fillMaxWidth()
			.clickable(onClick = onToggle)
			.padding(vertical = 6.dp)
	) {
		Checkbox(
			checked = checked,
			onCheckedChange = { onToggle() }
		)
		Spacer(Modifier.width(8.dp))
		Text(
			if (person.isMe) stringResource(R.string.editor_trip_you) else person.name,
			style = MaterialTheme.typography.bodyMedium,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis
		)
	}
}

@Composable
private fun HardResetTab(
	targets: List<HardTarget>,
	onToggle: (ledgerId: String) -> Unit,
	onSelectAll: () -> Unit
) {
	val colors = MaterialTheme.colorScheme

	Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
		Text(
			stringResource(R.string.reset_hard_summary),
			style = MaterialTheme.typography.bodyMedium,
			color = colors.onSurfaceVariant
		)

		// Compact What's removed / What stays
		Row(
			Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.spacedBy(12.dp)
		) {
			Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
				Text(
					stringResource(R.string.reset_hard_removed),
					style = MaterialTheme.typography.labelMedium,
					fontWeight = FontWeight.SemiBold
				)
				Text(
					stringResource(R.string.reset_hard_removed_list),
					style = MaterialTheme.typography.bodySmall,
					color = colors.onSurfaceVariant
				)
			}
			Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
				Text(
					stringResource(R.string.reset_hard_stays),
					style = MaterialTheme.typography.labelMedium,
					fontWeight = FontWeight.SemiBold
				)
				Text(
					stringResource(R.string.reset_hard_stays_list),
					style = MaterialTheme.typography.bodySmall,
					color = colors.onSurfaceVariant
				)
			}
		}

		if (targets.isNotEmpty()) {
			HorizontalDivider()

			// Select all
			Row(
				verticalAlignment = Alignment.CenterVertically,
				modifier = Modifier.fillMaxWidth().clickable(onClick = onSelectAll).padding(vertical = 4.dp)
			) {
				Checkbox(
					checked = targets.isNotEmpty() && targets.all { it.selected || it.action == HardAction.SKIP_VIEWER },
					onCheckedChange = { onSelectAll() }
				)
				Spacer(Modifier.width(8.dp))
				Text(
					stringResource(R.string.reset_hard_select_all),
					style = MaterialTheme.typography.bodyMedium,
					fontWeight = FontWeight.Medium
				)
			}

			targets.forEach { target ->
				HardLedgerRow(target = target, onToggle = onToggle)
			}
		}
	}
}

@Composable
private fun HardLedgerRow(
	target: HardTarget,
	onToggle: (ledgerId: String) -> Unit
) {
	val colors = MaterialTheme.colorScheme
	val enabled = target.action != HardAction.SKIP_VIEWER

	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier
			.fillMaxWidth()
			.clickable(enabled = enabled) { if (enabled) onToggle(target.ledger.id) }
			.padding(vertical = 8.dp)
	) {
		Checkbox(
			checked = target.selected,
			onCheckedChange = { if (enabled) onToggle(target.ledger.id) },
			enabled = enabled
		)
		Spacer(Modifier.width(8.dp))

		Box(
			contentAlignment = Alignment.Center,
			modifier = Modifier.size(32.dp).clip(CircleShape).background(colors.primaryContainer)
		) {
			Text(target.ledger.emoji.ifBlank { "📒" }, fontSize = 18.sp)
		}
		Spacer(Modifier.width(12.dp))

		Column(Modifier.weight(1f)) {
			Text(
				target.ledger.name,
				style = MaterialTheme.typography.bodyMedium,
				fontWeight = FontWeight.Medium,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
				color = if (enabled) colors.onSurface else colors.onSurfaceVariant
			)
			// Meaningful subtitle
			val subtitle = when (target.action) {
				HardAction.EMPTY -> stringResource(R.string.reset_hard_subtitle_empty)
				HardAction.DELETE -> pluralStringResource(
					R.plurals.reset_hard_subtitle_delete,
					target.membersAffected + 1,
					target.membersAffected + 1
				)
				HardAction.LEAVE -> stringResource(R.string.reset_hard_subtitle_leave)
				HardAction.SKIP_VIEWER -> stringResource(R.string.reset_hard_subtitle_viewer)
			}
			Text(
				subtitle,
				style = MaterialTheme.typography.bodySmall,
				color = colors.onSurfaceVariant,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis
			)
		}

		// Action chip
		val actionColor = when (target.action) {
			HardAction.DELETE -> colors.error
			else -> colors.onSurfaceVariant
		}
		val actionBg = when (target.action) {
			HardAction.DELETE -> colors.errorContainer
			else -> colors.surfaceVariant
		}
		val actionText = when (target.action) {
			HardAction.EMPTY -> stringResource(R.string.reset_hard_action_empty)
			HardAction.DELETE -> stringResource(R.string.reset_hard_action_delete)
			HardAction.LEAVE -> stringResource(R.string.reset_hard_action_leave)
			HardAction.SKIP_VIEWER -> stringResource(R.string.reset_hard_view_only)
		}

		Surface(
			shape = RoundedCornerShape(4.dp),
			color = actionBg,
			modifier = Modifier.border(1.dp, actionColor.copy(alpha = 0.3f), RoundedCornerShape(4.dp))
		) {
			Text(
				actionText,
				style = MaterialTheme.typography.labelMedium,
				fontWeight = FontWeight.SemiBold,
				color = actionColor,
				modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
			)
		}
	}
}

// Preview helpers
private val previewPersonal = LedgerInfo(
	"p", LedgerType.PERSONAL, "Personal", "👤", "", "u1", emptyList()
)

private val previewHousehold = LedgerInfo(
	"s1", LedgerType.SHARED, "Household", "🏠", "", "u1",
	listOf(
		Member("m1", "u1", "you@example.com", "You", MemberRole.OWNER, MemberStatus.ACTIVE),
		Member("m2", "u2", "partner@example.com", "Partner", MemberRole.EDITOR, MemberStatus.ACTIVE)
	)
)

private val previewOrlando = LedgerInfo(
	"t1", LedgerType.TRIP, "Orlando", "✈️", "", "u1",
	listOf(
		Member("m1", "u1", "you@example.com", "You", MemberRole.OWNER, MemberStatus.ACTIVE),
		Member("m2", "u2", "jane@example.com", "Jane", MemberRole.EDITOR, MemberStatus.ACTIVE),
		Member("m3", "u3", "tom@example.com", "Tom", MemberRole.EDITOR, MemberStatus.ACTIVE)
	)
)

@Preview(showBackground = true, widthDp = 390, name = "Reset page, soft tab (light)")
@Composable
private fun ResetDataScreenSoftPreview() {
	WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
		Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
			ResetDataScreen(
				ResetUiState(
					soft = listOf(
						SoftTarget(previewPersonal, emptyList(), PersonScope.EVERYONE, emptySet(), false),
						SoftTarget(
							previewHousehold,
							listOf(
								ResetPerson("m1", "u1", "You", true),
								ResetPerson("m2", "u2", "Partner", false)
							),
							PersonScope.SELECTED,
							setOf("m1"),
							matchByLastEditor = true
						),
						SoftTarget(
							previewOrlando,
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
				),
				{ _, _ -> }, { _, _ -> }, {}, {}, {}, {}
			)
		}
	}
}

@Preview(
	showBackground = true,
	widthDp = 390,
	uiMode = Configuration.UI_MODE_NIGHT_YES,
	name = "Reset page, hard tab (dark)"
)
@Composable
private fun ResetDataScreenHardPreview() {
	WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
		Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
			ResetDataScreen(
				ResetUiState(
					soft = emptyList(),
					hard = listOf(
						HardTarget(previewPersonal, HardAction.EMPTY, true, 0, false),
						HardTarget(previewHousehold, HardAction.DELETE, true, 1, true),
						HardTarget(previewOrlando, HardAction.LEAVE, false, 2, false),
						HardTarget(
							LedgerInfo("v1", LedgerType.SHARED, "Work", "💼", "", "u2", emptyList()),
							HardAction.SKIP_VIEWER,
							false,
							0,
							false
						)
					),
					syncEnabled = true
				),
				{ _, _ -> }, { _, _ -> }, {}, {}, {}, {}
			)
		}
	}
}
