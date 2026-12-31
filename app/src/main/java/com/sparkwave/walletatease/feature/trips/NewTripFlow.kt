package com.sparkwave.walletatease.feature.trips

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.sparkwave.walletatease.core.designsystem.limitInput
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Phase 3: Dialog for creating a new trip.
 * Step 1: Name, emoji, dates, currency.
 * Step 2 (optional): Add participants by email, each with a display name.
 */
@Composable
internal fun NewTripDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, emoji: String, startDate: String, endDate: String, currency: String, participants: List<Pair<String, String>>) -> Unit
) {
    var step by rememberSaveable { mutableStateOf(1) }
    var name by rememberSaveable { mutableStateOf("") }
    var emoji by rememberSaveable { mutableStateOf(randomTripEmoji()) }
    var startDate by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var endDate by rememberSaveable { mutableStateOf(LocalDate.now().plusDays(7).toString()) }
    var currency by rememberSaveable { mutableStateOf("USD") }
    // email to display name
    var participants by rememberSaveable { mutableStateOf(listOf<Pair<String, String>>()) }
    var emailInput by rememberSaveable { mutableStateOf("") }
    var nameInput by rememberSaveable { mutableStateOf("") }
    var nameEdited by rememberSaveable { mutableStateOf(false) }
    val nameCap = integerResource(R.integer.limit_input_name)
    val currencyCap = integerResource(R.integer.limit_input_currency)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (step == 1) R.string.trip_create_title else R.string.trip_add_participants_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                when (step) {
                    1 -> {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.limitInput(nameCap) },
                            label = { Text(stringResource(R.string.trip_name_label)) },
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.trip_name_placeholder)) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(16.dp))
                        TripIconPicker(
                            tripName = name,
                            emoji = emoji,
                            onEmojiChange = { emoji = it }
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = startDate,
                                onValueChange = { startDate = it },
                                label = { Text(stringResource(R.string.trip_start_date_label)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = endDate,
                                onValueChange = { endDate = it },
                                label = { Text(stringResource(R.string.trip_end_date_label)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        OutlinedTextField(
                            value = currency,
                            onValueChange = { value -> currency = value.filter(Char::isLetter).uppercase().take(currencyCap) },
                            label = { Text(stringResource(R.string.trip_currency_label)) },
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.trip_currency_placeholder)) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    2 -> {
                        Text(stringResource(R.string.trip_add_participants_hint))
                        Spacer(Modifier.height(16.dp))
                        ParticipantFields(
                            email = emailInput,
                            onEmailChange = { emailInput = it },
                            name = nameInput,
                            onNameChange = { nameInput = it },
                            nameEdited = nameEdited,
                            onNameEdited = { nameEdited = true }
                        )
                        TextButton(
                            enabled = isInvitableEmail(emailInput),
                            onClick = {
                                val email = emailInput.trim().lowercase()
                                if (participants.none { it.first == email }) {
                                    participants = participants + (email to com.sparkwave.walletatease.core.domain.collab.memberDisplayName(nameInput, email))
                                }
                                emailInput = ""
                                nameInput = ""
                                nameEdited = false
                            },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text(stringResource(R.string.trip_add_button))
                        }
                        Spacer(Modifier.height(8.dp))
                        participants.forEach { participant ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        participant.second,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        participant.first,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(
                                    onClick = { participants = participants - participant }
                                ) {
                                    Text(stringResource(R.string.trip_remove_button))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when (step) {
                        1 -> {
                            if (name.isNotBlank() && startDate.isNotBlank() && endDate.isNotBlank()) {
                                step = 2
                            }
                        }
                        2 -> {
                            val finalEmoji = emoji.trim().ifBlank { tripDefaultIcon(name) }
                            onCreate(name, finalEmoji, startDate, endDate, currency, participants)
                        }
                    }
                },
                enabled = when (step) {
                    1 -> name.isNotBlank() && startDate.isNotBlank() && endDate.isNotBlank()
                    2 -> true
                    else -> false
                }
            ) {
                Text(stringResource(if (step == 1) R.string.trip_next_button else R.string.trip_create_button))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    if (step == 2) {
                        step = 1
                    } else {
                        onDismiss()
                    }
                }
            ) {
                Text(stringResource(if (step == 2) R.string.trip_back_button else android.R.string.cancel))
            }
        }
    )
}
