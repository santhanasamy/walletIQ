package com.app.walletiq.feature.main

import androidx.compose.foundation.clickable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.AppIcon
import com.app.walletiq.core.model.LedgerInfo
import com.app.walletiq.core.model.LedgerType

/**
 * Phase 2: Ledger switcher pill for the top bar.
 * Shows active ledger emoji + name + chevron, only when multiple ledgers exist.
 */
@Composable
internal fun LedgerSwitcherPill(
    activeLedger: LedgerInfo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = activeLedger.emoji,
                fontSize = 16.sp,
                modifier = Modifier.padding(end = 6.dp)
            )
            Text(
                text = activeLedger.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Spacer(Modifier.width(4.dp))
            AppIcon(AppGlyph.Options, modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * Ledger switcher bottom sheet: ledgers grouped by type in rounded cards, with a pinned footer
 * for creating a shared ledger or trip. The footer sits above the system navigation bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LedgerSwitcherSheet(
    ledgers: List<LedgerInfo>,
    activeLedgerId: String,
    syncEnabled: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    onCreateSharedLedger: () -> Unit,
    onCreateTrip: () -> Unit,
    sheetState: SheetState,
    currentUid: String = "",
    onEditLedger: (ledgerId: String, name: String, emoji: String) -> Unit = { _, _, _ -> },
    onAddMember: (ledgerId: String, email: String, name: String) -> Unit = { _, _, _ -> },
    onDeleteLedger: (ledgerId: String) -> Unit = {},
    onLeaveLedger: (ledgerId: String) -> Unit = {},
    onOpenTripDetails: (ledgerId: String) -> Unit = {}
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        LedgerSwitcherContent(
            ledgers = ledgers,
            activeLedgerId = activeLedgerId,
            syncEnabled = syncEnabled,
            onSelect = { onSelect(it); onDismiss() },
            onCreateSharedLedger = { onCreateSharedLedger(); onDismiss() },
            onCreateTrip = { onCreateTrip(); onDismiss() },
            currentUid = currentUid,
            onEditLedger = onEditLedger,
            onAddMember = onAddMember,
            onDeleteLedger = onDeleteLedger,
            onLeaveLedger = onLeaveLedger,
            onOpenTripDetails = { onOpenTripDetails(it); onDismiss() }
        )
    }
}

@Composable
internal fun LedgerSwitcherContent(
    ledgers: List<LedgerInfo>,
    activeLedgerId: String,
    syncEnabled: Boolean,
    onSelect: (String) -> Unit,
    onCreateSharedLedger: () -> Unit,
    onCreateTrip: () -> Unit,
    currentUid: String = "",
    onEditLedger: (ledgerId: String, name: String, emoji: String) -> Unit = { _, _, _ -> },
    onAddMember: (ledgerId: String, email: String, name: String) -> Unit = { _, _, _ -> },
    onDeleteLedger: (ledgerId: String) -> Unit = {},
    onLeaveLedger: (ledgerId: String) -> Unit = {},
    onOpenTripDetails: (ledgerId: String) -> Unit = {}
) {
    var editing by remember { mutableStateOf<LedgerInfo?>(null) }
    var addingTo by remember { mutableStateOf<LedgerInfo?>(null) }
    var deleting by remember { mutableStateOf<LedgerInfo?>(null) }
    var leaving by remember { mutableStateOf<LedgerInfo?>(null) }
    val groups = listOf(
        R.string.ledger_section_personal to ledgers.filter { it.type == LedgerType.PERSONAL },
        R.string.ledger_section_shared to ledgers.filter { it.type == LedgerType.SHARED },
        R.string.ledger_section_trips to ledgers.filter { it.type == LedgerType.TRIP }
    ).filter { it.second.isNotEmpty() }

    Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Text(
                text = stringResource(R.string.ledger_switcher_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.ledger_switcher_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f, fill = false),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            groups.forEach { (title, items) ->
                item(key = title) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(stringResource(title))
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column {
                                items.forEachIndexed { index, ledger ->
                                    if (index > 0) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(start = 72.dp),
                                            color = MaterialTheme.colorScheme.outlineVariant
                                        )
                                    }
                                    LedgerRow(
                                        ledger = ledger,
                                        isActive = ledger.id == activeLedgerId,
                                        isOwner = ledger.ownerUid.isBlank() || ledger.ownerUid == currentUid,
                                        onClick = { onSelect(ledger.id) },
                                        onEdit = { editing = ledger },
                                        onAddMember = { addingTo = ledger },
                                        onDelete = { deleting = ledger },
                                        onLeave = { leaving = ledger },
                                        onOpenTripDetails = { onOpenTripDetails(ledger.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CreateAction(
                    label = stringResource(R.string.ledger_create_shared),
                    glyph = AppGlyph.Person,
                    enabled = syncEnabled,
                    onClick = onCreateSharedLedger,
                    modifier = Modifier.weight(1f)
                )
                CreateAction(
                    label = stringResource(R.string.trip_create_new),
                    glyph = AppGlyph.Location,
                    enabled = syncEnabled,
                    onClick = onCreateTrip,
                    modifier = Modifier.weight(1f)
                )
            }
            if (!syncEnabled) {
                Text(
                    text = stringResource(R.string.collab_sync_required_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }

    LedgerActionDialogs(
        editing = editing,
        addingTo = addingTo,
        deleting = deleting,
        leaving = leaving,
        onClose = { editing = null; addingTo = null; deleting = null; leaving = null },
        onEditLedger = onEditLedger,
        onAddMember = onAddMember,
        onDeleteLedger = onDeleteLedger,
        onLeaveLedger = onLeaveLedger
    )
}

@Composable
private fun LedgerActionDialogs(
    editing: LedgerInfo?,
    addingTo: LedgerInfo?,
    deleting: LedgerInfo?,
    leaving: LedgerInfo?,
    onClose: () -> Unit,
    onEditLedger: (ledgerId: String, name: String, emoji: String) -> Unit,
    onAddMember: (ledgerId: String, email: String, name: String) -> Unit,
    onDeleteLedger: (ledgerId: String) -> Unit,
    onLeaveLedger: (ledgerId: String) -> Unit
) {
    editing?.let { ledger ->
        EditLedgerDialog(
            ledger = ledger,
            onDismiss = onClose,
            onSave = { name, emoji -> onEditLedger(ledger.id, name, emoji); onClose() }
        )
    }
    addingTo?.let { ledger ->
        com.app.walletiq.feature.trips.AddParticipantDialog(
            ledgerName = ledger.name,
            onDismiss = onClose,
            onAdd = { email, name -> onAddMember(ledger.id, email, name); onClose() }
        )
    }
    deleting?.let { ledger ->
        ConfirmLedgerDialog(
            title = stringResource(R.string.collab_delete_confirm_title),
            message = stringResource(R.string.collab_delete_confirm_message, ledger.name),
            confirm = stringResource(R.string.collab_delete),
            onDismiss = onClose,
            onConfirm = { onDeleteLedger(ledger.id); onClose() }
        )
    }
    leaving?.let { ledger ->
        ConfirmLedgerDialog(
            title = stringResource(R.string.collab_leave_confirm_title),
            message = stringResource(R.string.collab_leave_confirm_message, ledger.name),
            confirm = stringResource(R.string.collab_leave),
            onDismiss = onClose,
            onConfirm = { onLeaveLedger(ledger.id); onClose() }
        )
    }
}

@Composable
private fun EditLedgerDialog(
    ledger: LedgerInfo,
    onDismiss: () -> Unit,
    onSave: (name: String, emoji: String) -> Unit
) {
    var name by rememberSaveable(ledger.id) { mutableStateOf(ledger.name) }
    var emoji by rememberSaveable(ledger.id) { mutableStateOf(ledger.emoji) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ledger_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.collab_create_ledger_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = emoji,
                    onValueChange = { emoji = it },
                    label = { Text(stringResource(R.string.collab_create_ledger_emoji)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim(), emoji.trim()) },
                enabled = name.isNotBlank() && emoji.isNotBlank()
            ) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        }
    )
}

@Composable
private fun ConfirmLedgerDialog(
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
            TextButton(onClick = onConfirm) {
                Text(confirm, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        }
    )
}

@Composable
private fun CreateAction(
    label: String,
    glyph: AppGlyph,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        modifier = modifier
    ) {
        AppIcon(glyph, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 8.dp)
    )
}

@Composable
private fun LedgerRow(
    ledger: LedgerInfo,
    isActive: Boolean,
    isOwner: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onAddMember: () -> Unit,
    onDelete: () -> Unit,
    onLeave: () -> Unit,
    onOpenTripDetails: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val activeMembers = ledger.members.count { it.status == com.app.walletiq.core.model.MemberStatus.ACTIVE }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .background(if (isActive) colors.primaryContainer.copy(alpha = 0.45f) else Color.Transparent)
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (isActive) colors.primaryContainer else colors.surfaceContainerHighest)
        ) {
            Text(text = ledger.emoji.ifBlank { "📒" }, fontSize = 20.sp)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = ledger.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1
            )
            Text(
                text = if (ledger.type == LedgerType.PERSONAL || activeMembers <= 1) {
                    stringResource(R.string.ledger_switcher_only_you)
                } else {
                    pluralStringResource(R.plurals.ledger_switcher_members, activeMembers, activeMembers)
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
        if (isActive) {
            CompositionLocalProvider(LocalContentColor provides colors.primary) {
                AppIcon(AppGlyph.Check, modifier = Modifier.size(22.dp), description = stringResource(R.string.ledger_switcher_active))
            }
        }
        val shared = ledger.type != LedgerType.PERSONAL
        // A personal ledger can only be edited by its owner; a member who isn't the owner can only leave.
        if (isOwner || shared) {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    AppIcon(AppGlyph.More, modifier = Modifier.size(20.dp), description = stringResource(R.string.ledger_menu_options, ledger.name))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (isOwner) {
                        LedgerMenuItem(R.string.ledger_menu_edit, AppGlyph.Edit) { menuOpen = false; onEdit() }
                    }
                    // Trips manage participants on their details page; shared ledgers add members here.
                    if (ledger.type == LedgerType.TRIP) {
                        LedgerMenuItem(R.string.trip_details_menu, AppGlyph.Location) { menuOpen = false; onOpenTripDetails() }
                    } else if (isOwner && shared) {
                        LedgerMenuItem(R.string.ledger_menu_add_member, AppGlyph.Person) { menuOpen = false; onAddMember() }
                    }
                    if (isOwner && shared) {
                        LedgerMenuItem(R.string.collab_delete_ledger, AppGlyph.Trash, destructive = true) { menuOpen = false; onDelete() }
                    }
                    if (!isOwner && shared) {
                        LedgerMenuItem(R.string.collab_leave_ledger, AppGlyph.SignOut, destructive = true) { menuOpen = false; onLeave() }
                    }
                }
            }
        }
    }
}

@Composable
private fun LedgerMenuItem(label: Int, glyph: AppGlyph, destructive: Boolean = false, onClick: () -> Unit) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    DropdownMenuItem(
        text = { Text(stringResource(label), color = color) },
        leadingIcon = {
            CompositionLocalProvider(LocalContentColor provides color) {
                AppIcon(glyph, modifier = Modifier.size(20.dp))
            }
        },
        onClick = onClick
    )
}

/**
 * Phase 5: Dialog for creating a new shared ledger.
 */
@Composable
internal fun CreateSharedLedgerDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, emoji: String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var emoji by rememberSaveable { mutableStateOf("🏠") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.collab_create_ledger_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.collab_create_ledger_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = emoji,
                    onValueChange = { emoji = it },
                    label = { Text(stringResource(R.string.collab_create_ledger_emoji)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, emoji) },
                enabled = name.isNotBlank() && emoji.isNotBlank()
            ) {
                Text(stringResource(R.string.collab_create))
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
private fun LedgerSwitcherContentPreview() {
    com.app.walletiq.core.designsystem.WalletIQTheme(palette = com.app.walletiq.core.designsystem.ExpensePalette.Emerald) {
        Surface {
            LedgerSwitcherContent(
                ledgers = listOf(
                    LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()),
                    LedgerInfo("s", LedgerType.SHARED, "Household", "🏠", "", "u", emptyList()),
                    LedgerInfo("t", LedgerType.TRIP, "Orlando", "✈️", "", "u", emptyList())
                ),
                activeLedgerId = "t",
                syncEnabled = true,
                onSelect = {}, onCreateSharedLedger = {}, onCreateTrip = {}
            )
        }
    }
}
