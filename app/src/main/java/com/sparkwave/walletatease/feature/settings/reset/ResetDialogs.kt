package com.sparkwave.walletatease.feature.settings.reset

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.datareset.FailReason
import com.sparkwave.walletatease.core.datareset.HardAction
import com.sparkwave.walletatease.core.datareset.LedgerResetOutcome
import com.sparkwave.walletatease.core.datareset.ResetCount
import com.sparkwave.walletatease.core.datareset.ResetPerson
import com.sparkwave.walletatease.core.datareset.ResetProgress
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme

/**
 * Warning dialog for soft or hard reset: shows exact counts, others affected, unsynced note,
 * backup option and RESET text field gate. Confirm stays disabled until "RESET" is typed exactly.
 */
@Composable
internal fun ResetWarningDialog(
	counts: List<ResetCount>,
	hard: Boolean,
	activeLedgerName: String,
	onBackupFirst: () -> Unit,
	onConfirm: () -> Unit,
	onDismiss: () -> Unit
) {
	var resetText by rememberSaveable { mutableStateOf("") }
	val colors = MaterialTheme.colorScheme
	val confirmEnabled = resetText.trim().equals("RESET", ignoreCase = false)

	AlertDialog(
		onDismissRequest = onDismiss,
		title = {
			Text(
				stringResource(if (hard) R.string.reset_warning_hard_title else R.string.reset_warning_soft_title),
				fontWeight = FontWeight.SemiBold
			)
		},
		text = {
			Column(
				verticalArrangement = Arrangement.spacedBy(12.dp),
				modifier = Modifier.verticalScroll(rememberScrollState())
			) {
				Text(
					stringResource(R.string.reset_warning_will_remove),
					style = MaterialTheme.typography.bodyMedium,
					fontWeight = FontWeight.Medium
				)

				// Per-ledger counts
				counts.forEach { count ->
					Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
						// Ledger name
						Text(
							count.ledgerName,
							style = MaterialTheme.typography.labelLarge,
							fontWeight = FontWeight.SemiBold
						)

						// Counts and people
						if (count.action != null) {
							// Hard reset action
							Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
								val actionMsg = when (count.action) {
									HardAction.EMPTY -> stringResource(R.string.reset_warning_action_empty, count.ledgerName)
									HardAction.DELETE -> if (count.othersAffected == 0) {
										stringResource(R.string.reset_warning_action_delete_one, count.ledgerName)
									} else {
										stringResource(
											R.string.reset_warning_action_delete,
											count.ledgerName,
											count.othersAffected + 1
										)
									}
									HardAction.LEAVE -> stringResource(R.string.reset_warning_action_leave, count.ledgerName)
									HardAction.SKIP_VIEWER -> ""
								}
								val detailMsg = when (count.action) {
									HardAction.EMPTY -> stringResource(R.string.reset_warning_action_empty_detail)
									HardAction.DELETE -> stringResource(R.string.reset_warning_action_delete_detail)
									HardAction.LEAVE -> stringResource(R.string.reset_warning_action_leave_detail)
									HardAction.SKIP_VIEWER -> ""
								}
								Text(
									actionMsg,
									style = MaterialTheme.typography.bodySmall,
									color = colors.onSurfaceVariant
								)
								if (detailMsg.isNotBlank()) {
									Text(
										detailMsg,
										style = MaterialTheme.typography.bodySmall,
										color = colors.onSurfaceVariant.copy(alpha = 0.7f)
									)
								}
							}
						} else {
							// Soft reset counts
							val countMsg = when {
								count.entries > 0 && count.settlements > 0 -> {
									val entriesStr = pluralStringResource(
										R.plurals.reset_warning_entries,
										count.entries,
										count.entries
									)
									val settlementsStr = pluralStringResource(
										R.plurals.reset_warning_settlements,
										count.settlements,
										count.settlements
									)
									stringResource(R.string.reset_warning_entries_and_settlements, entriesStr, settlementsStr)
								}
								count.entries > 0 -> pluralStringResource(
									R.plurals.reset_warning_entries_only,
									count.entries,
									count.entries
								)
								count.settlements > 0 -> pluralStringResource(
									R.plurals.reset_warning_settlements_only,
									count.settlements,
									count.settlements
								)
								else -> ""
							}

							if (countMsg.isNotBlank()) {
								val peopleText = if (count.people.isNotEmpty()) {
									val names = count.people.map { person ->
										if (person.isMe) stringResource(R.string.editor_trip_you) else person.name
									}
									stringResource(R.string.reset_warning_people_from, names.joinToString(", "))
								} else {
									""
								}
								Text(
									if (peopleText.isNotBlank()) "$countMsg $peopleText" else countMsg,
									style = MaterialTheme.typography.bodySmall,
									color = colors.onSurfaceVariant
								)
							}
						}

						// Others affected
						if (count.othersAffected > 0 && count.action == null) {
							Text(
								pluralStringResource(
									R.plurals.reset_warning_others_affected,
									count.othersAffected,
									count.othersAffected
								),
								style = MaterialTheme.typography.bodySmall,
								color = colors.error
							)
						}

						// Unsynced
						if (count.unsynced) {
							Text(
								stringResource(R.string.reset_warning_unsynced),
								style = MaterialTheme.typography.bodySmall,
								color = colors.error
							)
						}
					}
				}

				HorizontalDivider()

				// Backup first
				Text(
					stringResource(R.string.reset_warning_backup_first),
					style = MaterialTheme.typography.labelMedium,
					fontWeight = FontWeight.SemiBold
				)
				Text(
					stringResource(R.string.reset_warning_backup_note, activeLedgerName),
					style = MaterialTheme.typography.bodySmall,
					color = colors.onSurfaceVariant
				)
				TextButton(onClick = onBackupFirst, modifier = Modifier.fillMaxWidth()) {
					Text(stringResource(R.string.reset_warning_backup_first))
				}

				HorizontalDivider()

				// RESET text field
				Text(
					stringResource(R.string.reset_warning_type_reset),
					style = MaterialTheme.typography.labelMedium,
					fontWeight = FontWeight.SemiBold
				)
				OutlinedTextField(
					value = resetText,
					onValueChange = { resetText = it },
					placeholder = { Text("RESET") },
					singleLine = true,
					modifier = Modifier.fillMaxWidth()
				)
			}
		},
		confirmButton = {
			Button(onClick = onConfirm, enabled = confirmEnabled) {
				Text(stringResource(R.string.reset_warning_confirm))
			}
		},
		dismissButton = {
			TextButton(onClick = onDismiss) {
				Text(stringResource(R.string.common_cancel))
			}
		}
	)
}

/**
 * Progress dialog: non-dismissable, back blocked, shows "Resetting… (2 of 4)".
 */
@Composable
internal fun ResetProgressDialog(progress: ResetProgress) {
	BackHandler(enabled = true) { /* block back */ }

	AlertDialog(
		onDismissRequest = { /* non-dismissable */ },
		properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
		title = {
			Text(
				stringResource(R.string.reset_progress_title),
				fontWeight = FontWeight.SemiBold
			)
		},
		text = {
			Row(
				verticalAlignment = Alignment.CenterVertically,
				modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
			) {
				CircularProgressIndicator(modifier = Modifier.size(32.dp))
				Spacer(Modifier.width(16.dp))
				Text(
					stringResource(R.string.reset_progress_status, progress.done, progress.total),
					style = MaterialTheme.typography.bodyLarge
				)
			}
		},
		confirmButton = { /* no buttons */ }
	)
}

/**
 * Result dialog: lists each ledger's outcome with ✓ Done or ✕ Failed(reason).
 */
@Composable
internal fun ResetResultDialog(
	results: List<LedgerResetOutcome>,
	onDismiss: () -> Unit
) {
	val colors = MaterialTheme.colorScheme

	AlertDialog(
		onDismissRequest = onDismiss,
		title = {
			Text(
				stringResource(R.string.reset_result_title),
				fontWeight = FontWeight.SemiBold
			)
		},
		text = {
			Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
				results.forEach { outcome ->
					Row(verticalAlignment = Alignment.Top) {
						Text(
							if (outcome is LedgerResetOutcome.Done) "✓" else "✕",
							style = MaterialTheme.typography.titleMedium,
							color = if (outcome is LedgerResetOutcome.Done) colors.primary else colors.error,
							modifier = Modifier.width(28.dp)
						)
						Column(Modifier.weight(1f)) {
							when (outcome) {
								is LedgerResetOutcome.Done -> {
									val msg = when (outcome.action) {
										HardAction.EMPTY -> stringResource(R.string.reset_result_done_empty, outcome.ledgerName)
										HardAction.DELETE -> stringResource(R.string.reset_result_done_delete, outcome.ledgerName)
										HardAction.LEAVE -> stringResource(R.string.reset_result_done_leave, outcome.ledgerName)
										null -> {
											val counts = if (outcome.entries > 0 && outcome.settlements > 0) {
												val entriesStr = pluralStringResource(
													R.plurals.reset_result_entries,
													outcome.entries,
													outcome.entries
												)
												val settlementsStr = pluralStringResource(
													R.plurals.reset_result_settlements,
													outcome.settlements,
													outcome.settlements
												)
												stringResource(R.string.reset_result_entries_and_settlements, entriesStr, settlementsStr)
											} else if (outcome.entries > 0) {
												pluralStringResource(
													R.plurals.reset_warning_entries_only,
													outcome.entries,
													outcome.entries
												)
											} else if (outcome.settlements > 0) {
												pluralStringResource(
													R.plurals.reset_warning_settlements_only,
													outcome.settlements,
													outcome.settlements
												)
											} else {
												""
											}
											stringResource(R.string.reset_result_ledger_counts, outcome.ledgerName, counts)
										}
										else -> ""
									}
									Text(
										msg,
										style = MaterialTheme.typography.bodyMedium
									)
								}
								is LedgerResetOutcome.Failed -> {
									val reason = when (outcome.reason) {
										FailReason.OFFLINE -> stringResource(R.string.reset_result_failed_offline)
										FailReason.NOT_CONFIRMED -> stringResource(R.string.reset_result_failed_not_confirmed)
										FailReason.PERMISSION -> stringResource(R.string.reset_result_failed_permission)
										FailReason.UNKNOWN -> stringResource(R.string.reset_result_failed_unknown)
									}
									Text(
										stringResource(R.string.reset_result_failed, outcome.ledgerName, reason),
										style = MaterialTheme.typography.bodyMedium,
										color = colors.error
									)
								}
							}
						}
					}
				}
			}
		},
		confirmButton = {
			Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
				Text(stringResource(R.string.reset_result_dismiss))
			}
		}
	)
}

// Previews
private val previewCounts = listOf(
	ResetCount("Personal", emptyList(), 45, 0),
	ResetCount("Household", listOf(ResetPerson("m1", "u1", "You", true), ResetPerson("m2", "u2", "Partner", false)), 23, 5, othersAffected = 1),
	ResetCount("Orlando", listOf(ResetPerson("m3", "u3", "Jane", false), ResetPerson("m4", "u4", "Tom", false)), 12, 2, othersAffected = 2, unsynced = true)
)

private val previewHardCounts = listOf(
	ResetCount("Personal", emptyList(), 0, 0, action = HardAction.EMPTY),
	ResetCount("Household", emptyList(), 0, 0, action = HardAction.DELETE, othersAffected = 1, unsynced = true),
	ResetCount("Orlando", emptyList(), 0, 0, action = HardAction.LEAVE)
)

private val previewResults = listOf(
	LedgerResetOutcome.Done("Personal", 45, 0, action = HardAction.EMPTY),
	LedgerResetOutcome.Done("Household", 23, 5),
	LedgerResetOutcome.Failed("Orlando", FailReason.OFFLINE)
)

@Preview(showBackground = true, widthDp = 390, name = "Warning dialog, soft (light)")
@Composable
private fun ResetWarningDialogSoftPreview() {
	WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
		ResetWarningDialog(previewCounts, false, "Personal", {}, {}, {})
	}
}

@Preview(
	showBackground = true,
	widthDp = 390,
	uiMode = Configuration.UI_MODE_NIGHT_YES,
	name = "Warning dialog, hard (dark)"
)
@Composable
private fun ResetWarningDialogHardPreview() {
	WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
		ResetWarningDialog(previewHardCounts, true, "Personal", {}, {}, {})
	}
}

@Preview(showBackground = true, widthDp = 390, name = "Progress dialog")
@Composable
private fun ResetProgressDialogPreview() {
	WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
		ResetProgressDialog(ResetProgress(2, 4))
	}
}

@Preview(showBackground = true, widthDp = 390, name = "Result dialog")
@Composable
private fun ResetResultDialogPreview() {
	WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
		ResetResultDialog(previewResults, {})
	}
}
