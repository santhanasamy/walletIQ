package com.sparkwave.walletatease.feature.transactioneditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.clip
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.trip.SplitMode
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.core.ui.asString
import com.sparkwave.walletatease.core.ui.activeCurrency
import com.sparkwave.walletatease.core.ui.amountPrefix

/**
 * "Paid by" section for trip entries.
 */
@Composable
internal fun PaidBySection(
    paidByMemberId: String,
    members: List<Member>,
    currentMemberId: String,
    onSelectPayer: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val nameLimit = integerResource(R.integer.limit_display_name)
    Column(modifier = modifier) {
        Text(
            stringResource(R.string.editor_trip_paid_by),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(8.dp))
        // Scrolls sideways so a long member list never pushes chips off screen
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            members.forEach { member ->
                FilterChip(
                    selected = paidByMemberId == member.id,
                    onClick = { onSelectPayer(member.id) },
                    label = {
                        Text(
                            (if (member.id == currentMemberId) stringResource(R.string.editor_trip_you)
                            else member.displayName).clip(nameLimit),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
    }
}

/**
 * "Split" section for trip entries.
 */
@Composable
internal fun SplitSection(
    splitMode: SplitMode,
    splitParticipants: Set<String>,
    splitValues: Map<String, String>,
    members: List<Member>,
    currentMemberId: String,
    totalCents: Long?,
    splitError: UiText?,
    computedAmounts: Map<String, Long>,
    onChangeSplitMode: (SplitMode) -> Unit,
    onToggleParticipant: (String, Boolean) -> Unit,
    onChangeSplitValue: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            stringResource(R.string.editor_trip_split),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(8.dp))

        // Split mode selector
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SplitMode.entries.filter { it != SplitMode.NONE }.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = splitMode == mode,
                    onClick = { onChangeSplitMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = 4
                    )
                ) {
                    Text(
                        when (mode) {
                            SplitMode.EQUAL -> stringResource(R.string.editor_trip_split_equal)
                            SplitMode.EXACT -> stringResource(R.string.editor_trip_split_exact)
                            SplitMode.PERCENT -> stringResource(R.string.editor_trip_split_percent)
                            SplitMode.SHARES -> stringResource(R.string.editor_trip_split_shares)
                            SplitMode.NONE -> ""
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider()
        Spacer(Modifier.height(12.dp))

        // Participant list
        members.forEach { member ->
            SplitParticipantRow(
                member = member,
                isCurrentUser = member.id == currentMemberId,
                isSelected = member.id in splitParticipants,
                splitMode = splitMode,
                value = splitValues[member.id] ?: "",
                computedAmount = computedAmounts[member.id],
                onToggle = { onToggleParticipant(member.id, it) },
                onChangeValue = { onChangeSplitValue(member.id, it) }
            )
            Spacer(Modifier.height(8.dp))
        }

        // Validation message
        if (splitError != null) {
            Text(
                splitError.resolve(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        } else if (totalCents != null && splitMode == SplitMode.EXACT && splitParticipants.isNotEmpty()) {
            // Show "balanced" message when exact split is correct
            val sum = splitParticipants.sumOf { parseCents(splitValues[it] ?: "0") ?: 0L }
            if (sum == totalCents) {
                Text(
                    stringResource(R.string.editor_trip_split_exact_balanced),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun SplitParticipantRow(
    member: Member,
    isCurrentUser: Boolean,
    isSelected: Boolean,
    splitMode: SplitMode,
    value: String,
    computedAmount: Long?,
    onToggle: (Boolean) -> Unit,
    onChangeValue: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val nameLimit = integerResource(R.integer.limit_display_name)
    // Fixed column weights on every row (cells are reserved even when a row is unselected),
    // so names, inputs and amounts line up as a table.
    val inputWeight = 0.65f
    val amountWeight = 0.65f
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // The whole checkbox + name area toggles, so the checkbox drops its own touch padding
        // and lines up with the left edge of the fields above
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .toggleable(value = isSelected, role = Role.Checkbox, onValueChange = onToggle),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Checkbox(checked = isSelected, onCheckedChange = null)
            Text(
                (if (isCurrentUser) stringResource(R.string.editor_trip_you) else member.displayName).clip(nameLimit),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Show input field for non-EQUAL modes when selected
        if (isSelected && splitMode != SplitMode.EQUAL) {
            OutlinedTextField(
                value = value,
                onValueChange = onChangeValue,
                modifier = Modifier.weight(inputWeight),
                singleLine = true,
                prefix = if (splitMode == SplitMode.EXACT) amountPrefix(value)?.let { p -> { Text(p) } } else null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (splitMode == SplitMode.EXACT) KeyboardType.Decimal else KeyboardType.Number
                ),
                label = {
                    Text(
                        when (splitMode) {
                            SplitMode.EXACT -> ""
                            SplitMode.PERCENT -> "%"
                            SplitMode.SHARES -> stringResource(R.string.editor_trip_split_shares_label)
                            else -> ""
                        }
                    )
                }
            )
        } else if (splitMode != SplitMode.EQUAL) {
            Spacer(Modifier.weight(inputWeight))
        }

        // Always show computed amount when selected; keep the column when not
        if (isSelected && computedAmount != null) {
            Text(
                com.sparkwave.walletatease.dollars(computedAmount),
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(amountWeight)
            )
        } else {
            Spacer(Modifier.weight(amountWeight))
        }
    }
}

@Composable
private fun UiText.resolve(): String = when (this) {
    is UiText.Res -> if (args.isEmpty()) {
        stringResource(id)
    } else {
        stringResource(id, *args.toTypedArray())
    }
    is UiText.Raw -> text
    is UiText.Plural -> asString()
}
