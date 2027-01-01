package com.sparkwave.walletatease.feature.trips

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.limitInput
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.trip.Settlement
import com.sparkwave.walletatease.core.model.trip.Transfer
import java.time.LocalDate
import java.util.UUID

/**
 * Dialog for recording a settlement payment between two trip participants.
 * Pre-fills from suggested transfers or allows custom selection.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettleUpDialog(
    members: List<Member>,
    suggestedTransfers: List<Transfer>,
    onDismiss: () -> Unit,
    onSave: (Settlement) -> Unit
) {
    var fromMemberId by rememberSaveable {
        mutableStateOf(suggestedTransfers.firstOrNull()?.fromMemberId ?: members.firstOrNull()?.id ?: "")
    }
    var toMemberId by rememberSaveable {
        mutableStateOf(suggestedTransfers.firstOrNull()?.toMemberId ?: members.lastOrNull()?.id ?: "")
    }
    var amountText by rememberSaveable {
        val suggestedCents = suggestedTransfers.firstOrNull()?.cents ?: 0L
        mutableStateOf(if (suggestedCents > 0) String.format("%.2f", suggestedCents / 100.0) else "")
    }
    var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var note by rememberSaveable { mutableStateOf("") }
    val noteCap = integerResource(R.integer.limit_input_note)

    var fromExpanded by remember { mutableStateOf(false) }
    var toExpanded by remember { mutableStateOf(false) }

    val fromMember = members.find { it.id == fromMemberId }
    val toMember = members.find { it.id == toMemberId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_settle_up)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.trip_settle_up_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // From member dropdown
                ExposedDropdownMenuBox(
                    expanded = fromExpanded,
                    onExpandedChange = { fromExpanded = !fromExpanded }
                ) {
                    OutlinedTextField(
                        value = fromMember?.displayName ?: fromMember?.emailLower?.substringBefore("@") ?: "",
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text(stringResource(R.string.trip_settle_from_label)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = fromExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = fromExpanded,
                        onDismissRequest = { fromExpanded = false }
                    ) {
                        members.forEach { member ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        member.displayName.ifBlank { member.emailLower.substringBefore("@") },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                onClick = {
                                    fromMemberId = member.id
                                    fromExpanded = false
                                }
                            )
                        }
                    }
                }

                // To member dropdown
                ExposedDropdownMenuBox(
                    expanded = toExpanded,
                    onExpandedChange = { toExpanded = !toExpanded }
                ) {
                    OutlinedTextField(
                        value = toMember?.displayName ?: toMember?.emailLower?.substringBefore("@") ?: "",
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text(stringResource(R.string.trip_settle_to_label)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = toExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = toExpanded,
                        onDismissRequest = { toExpanded = false }
                    ) {
                        members.forEach { member ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        member.displayName.ifBlank { member.emailLower.substringBefore("@") },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                onClick = {
                                    toMemberId = member.id
                                    toExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(stringResource(R.string.trip_settle_amount_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text(stringResource(R.string.trip_settle_date_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.limitInput(noteCap) },
                    label = { Text(stringResource(R.string.trip_settle_note_label)) },
                    singleLine = false,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cents = runCatching { (amountText.toDouble() * 100).toLong() }.getOrNull()
                    if (cents != null && cents > 0 && fromMemberId.isNotBlank() && toMemberId.isNotBlank()) {
                        onSave(
                            Settlement(
                                id = UUID.randomUUID().toString(),
                                fromMemberId = fromMemberId,
                                toMemberId = toMemberId,
                                cents = cents,
                                date = date,
                                note = note
                            )
                        )
                    }
                },
                enabled = fromMemberId.isNotBlank() && toMemberId.isNotBlank() &&
                        amountText.isNotBlank() && runCatching { amountText.toDouble() }.isSuccess
            ) {
                Text(stringResource(R.string.trip_settle_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
}
