package com.sparkwave.walletatease.feature.settings.connectedaccounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.MemberRole
import com.sparkwave.walletatease.core.model.MemberStatus
import androidx.compose.ui.res.integerResource
import com.sparkwave.walletatease.core.designsystem.limitInput

/**
 * Phase 5: Connected accounts page.
 * Shows shared ledgers with their members, invite by email, remove/leave.
 * Page 5 in Settings navigation.
 */
@Composable
internal fun ConnectedAccountsScreen(
    insets: PaddingValues,
    ledgers: List<LedgerInfo>,
    currentUserUid: String,
    onInvite: (ledgerId: String, email: String, role: MemberRole) -> Unit,
    onRemoveMember: (ledgerId: String, memberId: String) -> Unit,
    onLeave: (ledgerId: String) -> Unit,
    onRenameLedger: (ledgerId: String, newName: String) -> Unit,
    onDeleteLedger: (ledgerId: String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(stringResource(R.string.collab_title))

        val sharedLedgers = ledgers.filter { it.type == LedgerType.SHARED && !it.archived }

        if (sharedLedgers.isEmpty()) {
            Text(
                text = stringResource(R.string.collab_no_shared_ledgers),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
            )
        } else {
            sharedLedgers.forEach { ledger ->
                LedgerCard(
                    ledger = ledger,
                    currentUserUid = currentUserUid,
                    onInvite = onInvite,
                    onRemoveMember = onRemoveMember,
                    onLeave = onLeave,
                    onRename = onRenameLedger,
                    onDelete = onDeleteLedger
                )
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun LedgerCard(
    ledger: LedgerInfo,
    currentUserUid: String,
    onInvite: (ledgerId: String, email: String, role: MemberRole) -> Unit,
    onRemoveMember: (ledgerId: String, memberId: String) -> Unit,
    onLeave: (ledgerId: String) -> Unit,
    onRename: (ledgerId: String, newName: String) -> Unit,
    onDelete: (ledgerId: String) -> Unit
) {
    val isOwner = ledger.ownerUid == currentUserUid
    var showInviteDialog by rememberSaveable { mutableStateOf(false) }
    var showLeaveDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var showRenameDialog by rememberSaveable { mutableStateOf(false) }

    PanelCard {
        // Ledger header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        ) {
            Text(
                text = ledger.emoji,
                fontSize = 24.sp,
                modifier = Modifier.padding(end = 12.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = ledger.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${ledger.members.size} ${stringResource(R.string.collab_members_count)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isOwner) {
                IconButton(onClick = { showRenameDialog = true }) {
                    AppIcon(AppGlyph.Edit, modifier = Modifier.size(20.dp))
                }
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        // Members list
        SectionTitle(stringResource(R.string.collab_members))
        ledger.members.filter { it.status == MemberStatus.ACTIVE }.forEach { member ->
            MemberRow(
                member = member,
                isCurrentUser = member.uid == currentUserUid,
                canRemove = isOwner && member.role != MemberRole.OWNER,
                onRemove = { onRemoveMember(ledger.id, member.id) }
            )
        }

        // Invited members
        val invitedMembers = ledger.members.filter { it.status == MemberStatus.INVITED }
        if (invitedMembers.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            SectionTitle(stringResource(R.string.collab_pending_invites))
            invitedMembers.forEach { member ->
                InvitedMemberRow(
                    email = member.emailLower,
                    role = member.role,
                    canRemove = isOwner,
                    onRemove = { onRemoveMember(ledger.id, member.id) }
                )
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        // Actions
        if (isOwner) {
            Button(
                onClick = { showInviteDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.collab_invite_member))
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showDeleteDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.collab_delete_ledger))
            }
        } else {
            OutlinedButton(
                onClick = { showLeaveDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.collab_leave_ledger))
            }
        }
    }

    // Dialogs
    if (showInviteDialog) {
        InviteDialog(
            ledgerName = ledger.name,
            onDismiss = { showInviteDialog = false },
            onInvite = { email, role ->
                onInvite(ledger.id, email, role)
                showInviteDialog = false
            }
        )
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text(stringResource(R.string.collab_leave_confirm_title)) },
            text = { Text(stringResource(R.string.collab_leave_confirm_message, ledger.name)) },
            confirmButton = {
                TextButton(onClick = {
                    onLeave(ledger.id)
                    showLeaveDialog = false
                }) {
                    Text(stringResource(R.string.collab_leave))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.collab_delete_confirm_title)) },
            text = { Text(stringResource(R.string.collab_delete_confirm_message, ledger.name)) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(ledger.id)
                    showDeleteDialog = false
                }) {
                    Text(stringResource(R.string.collab_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    if (showRenameDialog) {
        RenameDialog(
            currentName = ledger.name,
            onDismiss = { showRenameDialog = false },
            onRename = { newName ->
                onRename(ledger.id, newName)
                showRenameDialog = false
            }
        )
    }
}

@Composable
internal fun MemberRow(
    member: Member,
    isCurrentUser: Boolean,
    canRemove: Boolean,
    onRemove: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        // Avatar placeholder
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(40.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Text(
                    text = member.displayName.take(1).uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = member.displayName,
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isCurrentUser) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.collab_you),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text = member.emailLower,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = member.role.name.lowercase().replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (canRemove) {
            IconButton(onClick = onRemove) {
                AppIcon(AppGlyph.Delete, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
internal fun InvitedMemberRow(
    email: String,
    role: MemberRole,
    canRemove: Boolean,
    onRemove: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(40.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                AppIcon(AppGlyph.Send, modifier = Modifier.size(20.dp))
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = email,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.collab_invited),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = role.name.lowercase().replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (canRemove) {
            IconButton(onClick = onRemove) {
                AppIcon(AppGlyph.Delete, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun InviteDialog(
    ledgerName: String,
    onDismiss: () -> Unit,
    onInvite: (email: String, role: MemberRole) -> Unit
) {
    var email by rememberSaveable { mutableStateOf("") }
    var selectedRole by rememberSaveable { mutableStateOf(MemberRole.EDITOR) }
    val emailLimit = integerResource(R.integer.limit_input_email)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.collab_invite_to, ledgerName)) },
        text = {
            Column {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it.limitInput(emailLimit) },
                    label = { Text(stringResource(R.string.collab_email)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.collab_role),
                    style = MaterialTheme.typography.labelMedium
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                ) {
                    OutlinedButton(
                        onClick = { selectedRole = MemberRole.EDITOR },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = stringResource(R.string.collab_role_editor),
                            fontWeight = if (selectedRole == MemberRole.EDITOR) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                    OutlinedButton(
                        onClick = { selectedRole = MemberRole.VIEWER },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = stringResource(R.string.collab_role_viewer),
                            fontWeight = if (selectedRole == MemberRole.VIEWER) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onInvite(email, selectedRole) },
                enabled = email.isNotBlank()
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

@Composable
private fun RenameDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(currentName) }
    val nameLimit = integerResource(R.integer.limit_input_name)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.collab_rename_ledger)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.limitInput(nameLimit) },
                label = { Text(stringResource(R.string.collab_ledger_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onRename(name) },
                enabled = name.isNotBlank() && name != currentName
            ) {
                Text(stringResource(R.string.collab_rename))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
}
