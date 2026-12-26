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
import com.app.walletiq.feature.main.components.LedgerBadgeArt
import com.app.walletiq.feature.main.components.SharedLedgerArt
import com.app.walletiq.feature.main.components.TripLedgerArt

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
 * Ledger switcher bottom sheet: a badge header, then Personal, Shared and Trips sections. Empty
 * Shared and Trips sections show an education card; each section carries its own create action.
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
    onOpenDetails: (LedgerInfo) -> Unit = {},
    onDeleteLedger: (ledgerId: String) -> Unit = {},
    onLeaveLedger: (ledgerId: String) -> Unit = {}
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
            onOpenDetails = { onOpenDetails(it); onDismiss() },
            onDeleteLedger = onDeleteLedger,
            onLeaveLedger = onLeaveLedger
        )
    }
}

// Task 4 moves this rule to feature/ledgers/LedgerDetailsRouting.kt.
private fun isLedgerOwner(ledger: LedgerInfo, uid: String): Boolean =
    ledger.ownerUid.isBlank() || ledger.ownerUid == uid

@Composable
internal fun LedgerSwitcherContent(
    ledgers: List<LedgerInfo>,
    activeLedgerId: String,
    syncEnabled: Boolean,
    onSelect: (String) -> Unit,
    onCreateSharedLedger: () -> Unit,
    onCreateTrip: () -> Unit,
    currentUid: String = "",
    onOpenDetails: (LedgerInfo) -> Unit = {},      // menu "Edit" (owner) and "Details" (non-owner)
    onDeleteLedger: (ledgerId: String) -> Unit = {},
    onLeaveLedger: (ledgerId: String) -> Unit = {}
) {
    var deleting by remember { mutableStateOf<LedgerInfo?>(null) }
    var leaving by remember { mutableStateOf<LedgerInfo?>(null) }
    val personal = ledgers.filter { it.type == LedgerType.PERSONAL }
    val shared = ledgers.filter { it.type == LedgerType.SHARED }
    val trips = ledgers.filter { it.type == LedgerType.TRIP }

    @Composable
    fun Rows(items: List<LedgerInfo>) {
        LedgerRowsCard(
            items = items,
            activeLedgerId = activeLedgerId,
            currentUid = currentUid,
            onSelect = onSelect,
            onOpenDetails = onOpenDetails,
            onDelete = { deleting = it },
            onLeave = { leaving = it }
        )
    }

    Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
        SwitcherHeader()

        LazyColumn(
            modifier = Modifier.weight(1f, fill = false),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item(key = "personal") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(stringResource(R.string.ledger_section_personal))
                    if (personal.isNotEmpty()) Rows(personal)
                    Text(
                        text = stringResource(R.string.ledger_personal_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }
            item(key = "shared") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(stringResource(R.string.ledger_section_shared))
                    val action: @Composable () -> Unit = {
                        CreateAction(
                            label = stringResource(R.string.ledger_create_shared),
                            glyph = AppGlyph.Person,
                            enabled = syncEnabled,
                            onClick = onCreateSharedLedger,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (shared.isEmpty()) {
                        EducationCard(
                            art = { SharedLedgerArt(it) },
                            title = stringResource(R.string.ledger_shared_edu_title),
                            body = stringResource(R.string.ledger_shared_edu_body),
                            syncEnabled = syncEnabled,
                            action = action
                        )
                    } else {
                        Rows(shared)
                        ActionWithHint(syncEnabled, action)
                    }
                }
            }
            item(key = "trips") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(stringResource(R.string.ledger_section_trips))
                    val action: @Composable () -> Unit = {
                        CreateAction(
                            label = stringResource(R.string.trip_create_new),
                            glyph = AppGlyph.Location,
                            enabled = syncEnabled,
                            onClick = onCreateTrip,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (trips.isEmpty()) {
                        EducationCard(
                            art = { TripLedgerArt(it) },
                            title = stringResource(R.string.ledger_trips_edu_title),
                            body = stringResource(R.string.ledger_trips_edu_body),
                            syncEnabled = syncEnabled,
                            action = action
                        )
                    } else {
                        Rows(trips)
                        ActionWithHint(syncEnabled, action)
                    }
                }
            }
        }
    }

    LedgerActionDialogs(
        deleting = deleting,
        leaving = leaving,
        onClose = { deleting = null; leaving = null },
        onDeleteLedger = onDeleteLedger,
        onLeaveLedger = onLeaveLedger
    )
}

@Composable
private fun SwitcherHeader() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 24.dp)
    ) {
        LedgerBadgeArt(Modifier.size(40.dp))
        Spacer(Modifier.width(16.dp))
        Column {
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
    }
}

@Composable
private fun LedgerRowsCard(
    items: List<LedgerInfo>,
    activeLedgerId: String,
    currentUid: String,
    onSelect: (String) -> Unit,
    onOpenDetails: (LedgerInfo) -> Unit,
    onDelete: (LedgerInfo) -> Unit,
    onLeave: (LedgerInfo) -> Unit
) {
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
                    isOwner = isLedgerOwner(ledger, currentUid),
                    onClick = { onSelect(ledger.id) },
                    onOpenDetails = { onOpenDetails(ledger) },
                    onDelete = { onDelete(ledger) },
                    onLeave = { onLeave(ledger) }
                )
            }
        }
    }
}

@Composable
private fun EducationCard(
    art: @Composable (Modifier) -> Unit,
    title: String,
    body: String,
    syncEnabled: Boolean,
    action: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                art(Modifier.size(72.dp))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            ActionWithHint(syncEnabled, action)
        }
    }
}

/** A create action; with sync off it is disabled and the sync hint sits under it. */
@Composable
private fun ActionWithHint(syncEnabled: Boolean, action: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        action()
        if (!syncEnabled) {
            Text(
                text = stringResource(R.string.collab_sync_required_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

@Composable
private fun LedgerActionDialogs(
    deleting: LedgerInfo?,
    leaving: LedgerInfo?,
    onClose: () -> Unit,
    onDeleteLedger: (ledgerId: String) -> Unit,
    onLeaveLedger: (ledgerId: String) -> Unit
) {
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

// Unused since the menu opens the details screen; Task 4 deletes it.
@Suppress("unused")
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
        text = text,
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
    onOpenDetails: () -> Unit,
    onDelete: () -> Unit,
    onLeave: () -> Unit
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
        // Personal: Edit, owner only. Shared or trip: the owner edits or deletes; a member views details or leaves.
        if (isOwner || shared) {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    AppIcon(AppGlyph.More, modifier = Modifier.size(20.dp), description = stringResource(R.string.ledger_menu_options, ledger.name))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (isOwner) {
                        LedgerMenuItem(R.string.ledger_menu_edit, AppGlyph.Edit) { menuOpen = false; onOpenDetails() }
                        if (shared) {
                            LedgerMenuItem(R.string.collab_delete_ledger, AppGlyph.Trash, destructive = true) { menuOpen = false; onDelete() }
                        }
                    } else {
                        LedgerMenuItem(R.string.ledger_menu_details, AppGlyph.Eye) { menuOpen = false; onOpenDetails() }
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

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, name = "Switcher empty sections, sync off", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LedgerSwitcherEmptyPreview() {
    com.app.walletiq.core.designsystem.WalletIQTheme(dark = true, palette = com.app.walletiq.core.designsystem.ExpensePalette.Emerald) {
        Surface {
            LedgerSwitcherContent(
                ledgers = listOf(LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())),
                activeLedgerId = "p",
                syncEnabled = false,
                onSelect = {}, onCreateSharedLedger = {}, onCreateTrip = {}
            )
        }
    }
}
