package com.sparkwave.walletatease.feature.ledgers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.limitInput
import com.sparkwave.walletatease.core.designsystem.TopBarTitle
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.ScreenContent
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.domain.collab.memberDisplayName
import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.MemberRole
import com.sparkwave.walletatease.core.model.MemberStatus
import com.sparkwave.walletatease.feature.settings.connectedaccounts.InvitedMemberRow
import com.sparkwave.walletatease.feature.settings.connectedaccounts.MemberRow
import com.sparkwave.walletatease.feature.trips.AddParticipantDialog
import com.sparkwave.walletatease.feature.trips.tripDefaultIcon
import com.sparkwave.walletatease.feature.trips.LedgerIconPicker

/** Confirmations the Manage card can ask for. Saved by name so they survive rotation. */
private enum class LedgerConfirm { Delete, Leave }

/**
 * Full-screen Ledger Details for a personal or shared ledger: details (with inline edit for the
 * owner), members and invites (shared only) and Delete or Leave (shared only). Non-owners get a
 * read-only view with Leave. Takes plain values and callbacks; MainRoute wires them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LedgerDetailsScreen(
    ledger: LedgerInfo,
    currentUserUid: String,
    feedback: SnackbarHostState,
    onBack: () -> Unit,
    onSave: (name: String, emoji: String, onSaved: () -> Unit) -> Unit,  // call onSaved on success
    onInvite: (email: String, name: String) -> Unit,
    onRemoveMember: (memberId: String) -> Unit,
    onDelete: () -> Unit,
    onLeave: () -> Unit,
    // Personal only: the bound account's label (masked email) and its sync state; null hides the row.
    linkedAccount: String? = null,
    linkedAccountSync: String? = null
) {
    val isOwner = isLedgerOwner(ledger, currentUserUid)
    val isShared = ledger.type == LedgerType.SHARED
    var editing by rememberSaveable(ledger.id) { mutableStateOf(false) }
    var inviting by rememberSaveable(ledger.id) { mutableStateOf(false) }
    var confirmName by rememberSaveable(ledger.id) { mutableStateOf<String?>(null) }
    val confirm = confirmName?.let { name -> LedgerConfirm.entries.firstOrNull { it.name == name } }
    val colors = MaterialTheme.colorScheme

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(feedback) },
        topBar = {
            TopAppBar(
                title = { TopBarTitle(stringResource(R.string.ledger_details_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        AppIcon(AppGlyph.Previous, description = stringResource(R.string.desc_back))
                    }
                },
                actions = {
                    if (isOwner && !editing) {
                        IconButton(onClick = { editing = true }) {
                            AppIcon(AppGlyph.Edit, description = stringResource(R.string.ledger_details_edit))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
            )
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize().consumeWindowInsets(padding).imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(Modifier.widthIn(max = 960.dp).fillMaxWidth()) {
                ScreenContent(padding, bottomSpacing = 32.dp) {
                    LedgerDetailsCard(
                        ledger = ledger,
                        linkedAccount = linkedAccount,
                        linkedAccountSync = linkedAccountSync,
                        editing = editing && isOwner,
                        onCancelEdit = { editing = false },
                        // Edit mode (and the typed values) stays open until the save succeeds.
                        onSave = { name, emoji -> onSave(name, emoji) { editing = false } }
                    )
                    if (isShared) {
                        LedgerMembersCard(
                            members = ledger.members,
                            currentUserUid = currentUserUid,
                            isOwner = isOwner,
                            onInvite = { inviting = true },
                            onRemove = onRemoveMember
                        )
                        LedgerManageCard(
                            isOwner = isOwner,
                            onConfirm = { confirmName = it.name }
                        )
                    }
                }
            }
        }
    }

    if (inviting && isOwner && isShared) {
        AddParticipantDialog(
            ledgerName = ledger.name,
            onDismiss = { inviting = false },
            onAdd = { email, name -> inviting = false; onInvite(email, name) }
        )
    }
    when (confirm) {
        LedgerConfirm.Delete -> LedgerConfirmDialog(
            title = stringResource(R.string.collab_delete_confirm_title),
            message = stringResource(R.string.collab_delete_confirm_message, ledger.name),
            confirm = stringResource(R.string.collab_delete),
            onDismiss = { confirmName = null },
            onConfirm = { confirmName = null; onDelete() }
        )
        LedgerConfirm.Leave -> LedgerConfirmDialog(
            title = stringResource(R.string.collab_leave_confirm_title),
            message = stringResource(R.string.collab_leave_confirm_message, ledger.name),
            confirm = stringResource(R.string.collab_leave),
            onDismiss = { confirmName = null },
            onConfirm = { confirmName = null; onLeave() }
        )
        null -> Unit
    }
}

/** The owner's name: the member whose uid is the ledger owner, else the OWNER member, else null. */
private fun ownerName(ledger: LedgerInfo): String? {
    val owner = ledger.members.firstOrNull { ledger.ownerUid.isNotBlank() && it.uid == ledger.ownerUid }
        ?: ledger.members.firstOrNull { it.role == MemberRole.OWNER }
    return owner?.let { memberDisplayName(it.displayName, it.emailLower) }?.takeIf { it.isNotBlank() }
}

@Composable
private fun LedgerDetailsCard(
    ledger: LedgerInfo,
    linkedAccount: String?,
    linkedAccountSync: String?,
    editing: Boolean,
    onCancelEdit: () -> Unit,
    onSave: (name: String, emoji: String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    PanelCard {
        SectionTitle(stringResource(R.string.ledger_details_section_details))
        if (editing) {
            var name by rememberSaveable(ledger.id) { mutableStateOf(ledger.name) }
            var emoji by rememberSaveable(ledger.id) { mutableStateOf(ledger.emoji) }
            val nameCap = integerResource(R.integer.limit_input_name)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.limitInput(nameCap) },
                label = { Text(stringResource(R.string.collab_create_ledger_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            LedgerIconPicker(
                ledgerName = name,
                emoji = emoji,
                onEmojiChange = { emoji = it }
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onClick = onCancelEdit) { Text(stringResource(R.string.common_cancel)) }
                Button(
                    onClick = { onSave(name.trim(), emoji.trim().ifBlank { tripDefaultIcon(name) }) },
                    enabled = name.isNotBlank()
                ) { Text(stringResource(R.string.common_save)) }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(colors.primaryContainer)
                ) {
                    Text(ledger.emoji.ifBlank { "📒" }, fontSize = 24.sp)
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    ledger.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        DetailLine(
            stringResource(R.string.ledger_details_type_label),
            stringResource(if (ledger.type == LedgerType.PERSONAL) R.string.ledger_details_type_personal else R.string.ledger_details_type_shared)
        )
        ownerName(ledger)?.let { DetailLine(stringResource(R.string.ledger_details_owner_label), it) }
        if (ledger.type == LedgerType.PERSONAL && linkedAccount != null) {
            LinkedAccountLine(linkedAccount, linkedAccountSync)
        }
        if (ledger.type == LedgerType.PERSONAL) {
            Text(
                stringResource(R.string.ledger_personal_note),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LedgerMembersCard(
    members: List<Member>,
    currentUserUid: String,
    isOwner: Boolean,
    onInvite: () -> Unit,
    onRemove: (memberId: String) -> Unit
) {
    val active = members.filter { it.status == MemberStatus.ACTIVE }
    val invited = members.filter { it.status == MemberStatus.INVITED }
    PanelCard {
        SectionTitle(stringResource(R.string.collab_members))
        active.forEach { member ->
            MemberRow(
                member = member,
                isCurrentUser = currentUserUid.isNotBlank() && member.uid == currentUserUid,
                canRemove = isOwner && member.role != MemberRole.OWNER,
                onRemove = { onRemove(member.id) }
            )
        }
        if (invited.isNotEmpty()) {
            Text(
                stringResource(R.string.collab_pending_invites),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            invited.forEach { member ->
                InvitedMemberRow(
                    email = member.emailLower,
                    role = member.role,
                    canRemove = isOwner,
                    onRemove = { onRemove(member.id) }
                )
            }
        }
        if (isOwner) {
            OutlinedButton(onClick = onInvite, modifier = Modifier.fillMaxWidth()) {
                AppIcon(AppGlyph.Person, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ledger_details_invite))
            }
        }
    }
}

@Composable
private fun LedgerManageCard(isOwner: Boolean, onConfirm: (LedgerConfirm) -> Unit) {
    val error = MaterialTheme.colorScheme.error
    PanelCard {
        SectionTitle(stringResource(R.string.ledger_details_section_manage))
        if (isOwner) {
            TextButton(onClick = { onConfirm(LedgerConfirm.Delete) }) {
                Text(stringResource(R.string.collab_delete_ledger), color = error)
            }
        } else {
            TextButton(onClick = { onConfirm(LedgerConfirm.Leave) }) {
                Text(stringResource(R.string.collab_leave_ledger), color = error)
            }
        }
    }
}

/** "Linked account" with the masked email, and the Online sync state below it (S3). */
@Composable
private fun LinkedAccountLine(account: String, sync: String?) {
    Column(Modifier.fillMaxWidth().testTag(LEDGER_DETAILS_ACCOUNT_TAG)) {
        DetailLine(stringResource(R.string.ledger_details_account), account)
        if (sync != null) {
            Text(
                sync,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

internal const val LEDGER_DETAILS_ACCOUNT_TAG = "ledger_details_account"

@Composable
private fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun LedgerConfirmDialog(
    title: String,
    message: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirm, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        }
    )
}

private val previewShared = LedgerInfo(
    "s", LedgerType.SHARED, "Household", "🏠", "", "u",
    listOf(
        Member("m1", "u", "sam@example.com", "Sam", MemberRole.OWNER, MemberStatus.ACTIVE),
        Member("m2", "v", "alex@example.com", "Alex", MemberRole.EDITOR, MemberStatus.ACTIVE),
        Member("m3", "", "pat@example.com", "", MemberRole.EDITOR, MemberStatus.INVITED)
    )
)

@Preview(showBackground = true, name = "Ledger details, shared owner")
@Composable
private fun LedgerDetailsOwnerPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        LedgerDetailsScreen(previewShared, "u", remember { SnackbarHostState() }, {}, { _, _, _ -> }, { _, _ -> }, {}, {}, {})
    }
}

@Preview(showBackground = true, name = "Ledger details, shared member", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LedgerDetailsMemberPreview() {
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
        LedgerDetailsScreen(previewShared, "v", remember { SnackbarHostState() }, {}, { _, _, _ -> }, { _, _ -> }, {}, {}, {})
    }
}

@Preview(showBackground = true, name = "Ledger details, personal")
@Composable
private fun LedgerDetailsPersonalPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        LedgerDetailsScreen(
            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()),
            "u", remember { SnackbarHostState() }, {}, { _, _, _ -> }, { _, _ -> }, {}, {}, {},
            linkedAccount = "sa•••@gmail.com",
            linkedAccountSync = "Synced 2 minutes ago"
        )
    }
}

@Preview(showBackground = true, name = "Ledger details, personal, sync off")
@Composable
private fun LedgerDetailsPersonalSyncOffPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        LedgerDetailsScreen(
            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()),
            "u", remember { SnackbarHostState() }, {}, { _, _, _ -> }, { _, _ -> }, {}, {}, {},
            linkedAccount = "sa•••@gmail.com",
            linkedAccountSync = "Online sync is off"
        )
    }
}

@Preview(showBackground = true, name = "Ledger details, personal, signed out")
@Composable
private fun LedgerDetailsPersonalSignedOutPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        LedgerDetailsScreen(
            LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()),
            "u", remember { SnackbarHostState() }, {}, { _, _, _ -> }, { _, _ -> }, {}, {}, {},
            linkedAccount = "your Google account",
            linkedAccountSync = "Sign in to sync"
        )
    }
}
