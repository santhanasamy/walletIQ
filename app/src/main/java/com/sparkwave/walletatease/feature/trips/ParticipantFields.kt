package com.sparkwave.walletatease.feature.trips

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.limitInput
import com.sparkwave.walletatease.core.domain.collab.memberDisplayName

/** True when [email] looks like an address we can send an invite to. */
internal fun isInvitableEmail(email: String): Boolean {
    val trimmed = email.trim()
    val at = trimmed.indexOf('@')
    return at > 0 && at < trimmed.lastIndex && ' ' !in trimmed
}

/**
 * Email and name inputs for adding a participant. The name follows the email prefix
 * (the part before `@`) until the user types their own name.
 */
@Composable
internal fun ParticipantFields(
    email: String,
    onEmailChange: (String) -> Unit,
    name: String,
    onNameChange: (String) -> Unit,
    nameEdited: Boolean,
    onNameEdited: () -> Unit,
    modifier: Modifier = Modifier
) {
    val emailCap = integerResource(R.integer.limit_input_email)
    val nameCap = integerResource(R.integer.limit_input_name)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = email,
            onValueChange = { raw ->
                val value = raw.limitInput(emailCap)
                onEmailChange(value)
                if (!nameEdited) onNameChange(memberDisplayName("", value).limitInput(nameCap))
            },
            label = { Text(stringResource(R.string.trip_participant_email_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = name,
            onValueChange = { onNameEdited(); onNameChange(it.limitInput(nameCap)) },
            label = { Text(stringResource(R.string.trip_participant_name_label)) },
            supportingText = { Text(stringResource(R.string.trip_participant_name_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Dialog that adds one participant (email plus display name) to a shared ledger or trip. */
@Composable
internal fun AddParticipantDialog(
    ledgerName: String,
    onDismiss: () -> Unit,
    onAdd: (email: String, name: String) -> Unit
) {
    var email by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var nameEdited by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.collab_invite_to, ledgerName)) },
        text = {
            ParticipantFields(
                email = email,
                onEmailChange = { email = it },
                name = name,
                onNameChange = { name = it },
                nameEdited = nameEdited,
                onNameEdited = { nameEdited = true }
            )
        },
        confirmButton = {
            Button(
                onClick = { onAdd(email.trim().lowercase(), memberDisplayName(name, email)) },
                enabled = isInvitableEmail(email)
            ) {
                Text(stringResource(R.string.collab_send_invite))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
private fun ParticipantFieldsPreview() {
    com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme(palette = com.sparkwave.walletatease.core.designsystem.ExpensePalette.Emerald) {
        Surface {
            ParticipantFields(
                email = "sam.lee@example.com",
                onEmailChange = {},
                name = "sam.lee",
                onNameChange = {},
                nameEdited = false,
                onNameEdited = {}
            )
        }
    }
}
