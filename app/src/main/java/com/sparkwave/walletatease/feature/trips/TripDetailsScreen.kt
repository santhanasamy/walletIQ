package com.sparkwave.walletatease.feature.trips

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.TopBarTitle
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.PanelCardPadding
import com.sparkwave.walletatease.core.designsystem.ScreenContent
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.bleed
import com.sparkwave.walletatease.core.designsystem.limitInput
import com.sparkwave.walletatease.core.domain.collab.TripEditError
import com.sparkwave.walletatease.core.domain.collab.memberDisplayName
import com.sparkwave.walletatease.core.domain.collab.validateTripEdit
import com.sparkwave.walletatease.core.domain.repository.TripBalances
import com.sparkwave.walletatease.core.domain.repository.TripSummary
import com.sparkwave.walletatease.core.model.LedgerInfo
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.MemberRole
import com.sparkwave.walletatease.core.model.MemberStatus
import com.sparkwave.walletatease.core.model.trip.Transfer
import com.sparkwave.walletatease.core.ui.components.EmptyState
import com.sparkwave.walletatease.core.ui.components.SettingsRow
import com.sparkwave.walletatease.core.ui.components.SettingsRowGroup
import com.sparkwave.walletatease.dollars
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Confirmations the Actions card can ask for. Saved by name so they survive rotation. */
private enum class TripConfirm { Archive, Unarchive, Delete, Leave }

/**
 * Full-screen Trip details: details, whole-trip summary, budget, participants, balances and
 * trip actions. Takes plain values and callbacks; MainRoute wires them to the ViewModels.
 *
 * An archived trip is read-only here: only Unarchive and Delete (owner) or Leave (member) remain.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TripDetailsScreen(
    trip: LedgerInfo,
    members: List<Member>,
    currentUserUid: String,
    summary: TripSummary,
    tripBudget: Long?,
    balances: TripBalances?,
    isOwner: Boolean,
    feedback: SnackbarHostState,
    onBack: () -> Unit,
    onEditTrip: (name: String, emoji: String, startDate: String, endDate: String, currency: String) -> Unit,
    onSetBudget: (current: Long?) -> Unit,
    onAddParticipant: (email: String, name: String) -> Unit,
    onRenameParticipant: (memberId: String, name: String) -> Unit,
    onRemoveParticipant: (memberId: String) -> Unit,
    onSettleUp: () -> Unit,
    onArchive: (archived: Boolean) -> Unit,
    onDelete: () -> Unit,
    onLeave: () -> Unit
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var renamingId by rememberSaveable { mutableStateOf<String?>(null) }
    var removingId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmName by rememberSaveable { mutableStateOf<String?>(null) }
    val confirm = confirmName?.let { name -> TripConfirm.entries.firstOrNull { it.name == name } }

    val colors = MaterialTheme.colorScheme
    val archived = trip.archived
    val me = members.firstOrNull { currentUserUid.isNotBlank() && it.uid == currentUserUid }
    val myMemberId = me?.id
    val canEdit = isOwner && !archived
    val canSetBudget = !archived && (isOwner || me?.role == MemberRole.EDITOR)
    val visible = members.filter { it.status != MemberStatus.REMOVED }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(feedback) },
        topBar = {
            TopAppBar(
                title = {
                    TopBarTitle("${trip.emoji} ${trip.name}".trim())
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        AppIcon(AppGlyph.Previous, description = stringResource(R.string.desc_back))
                    }
                },
                actions = {
                    if (canEdit) {
                        IconButton(onClick = { editing = true }) {
                            AppIcon(AppGlyph.Edit, description = stringResource(R.string.trip_details_edit))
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
                    TripDetailsCard(trip = trip, onEdit = if (canEdit) ({ editing = true }) else null)
                    TripSummaryCard(
                        summary = summary,
                        members = members,
                        currentUserUid = currentUserUid,
                        myMemberId = myMemberId,
                        myBalance = myMemberId?.let { balances?.netBalances?.get(it) ?: 0L }
                    )
                    TripBudgetCard(
                        budget = tripBudget,
                        spent = summary.totalSpent,
                        onSetBudget = if (canSetBudget) onSetBudget else null
                    )
                    TripParticipantsCard(
                        members = visible,
                        currentUserUid = currentUserUid,
                        ownerUid = trip.ownerUid,
                        isOwner = isOwner,
                        readOnly = archived,
                        onAdd = { adding = true },
                        onRename = { renamingId = it.id },
                        onRemove = { removingId = it.id }
                    )
                    TripBalancesCard(
                        transfers = balances?.suggestedTransfers.orEmpty(),
                        members = visible,
                        onSettleUp = onSettleUp,
                        isArchived = archived,
                        netBalances = balances?.netBalances.orEmpty(),
                        currentUserMemberId = myMemberId
                    )
                    TripActionsCard(
                        isOwner = isOwner,
                        archived = archived,
                        onConfirm = { confirmName = it.name }
                    )
                }
            }
        }
    }

    if (editing && canEdit) {
        TripEditDialog(
            trip = trip,
            onDismiss = { editing = false },
            onSave = { name, emoji, start, end, currency ->
                editing = false
                onEditTrip(name, emoji, start, end, currency)
            }
        )
    }
    if (adding && canEdit) {
        AddParticipantDialog(
            ledgerName = trip.name,
            onDismiss = { adding = false },
            onAdd = { email, name -> adding = false; onAddParticipant(email, name) }
        )
    }
    renamingId?.let { id -> members.firstOrNull { it.id == id } }?.let { member ->
        RenameParticipantDialog(
            member = member,
            onDismiss = { renamingId = null },
            onSave = { name -> renamingId = null; onRenameParticipant(member.id, name) }
        )
    }
    removingId?.let { id -> members.firstOrNull { it.id == id } }?.let { member ->
        TripConfirmDialog(
            title = stringResource(R.string.trip_details_remove_title, participantName(member, "")),
            message = stringResource(R.string.trip_details_remove_message),
            confirm = stringResource(R.string.trip_details_remove),
            destructive = true,
            onDismiss = { removingId = null },
            onConfirm = { removingId = null; onRemoveParticipant(member.id) }
        )
    }
    when (confirm) {
        TripConfirm.Archive, TripConfirm.Unarchive -> {
            val archiving = confirm == TripConfirm.Archive
            TripConfirmDialog(
                title = stringResource(if (archiving) R.string.trip_details_archive_title else R.string.trip_details_unarchive_title),
                message = stringResource(if (archiving) R.string.trip_details_archive_message else R.string.trip_details_unarchive_message, trip.name),
                confirm = stringResource(if (archiving) R.string.trip_details_archive_confirm else R.string.trip_details_unarchive_confirm),
                destructive = false,
                onDismiss = { confirmName = null },
                onConfirm = { confirmName = null; onArchive(archiving) }
            )
        }
        TripConfirm.Delete -> TripConfirmDialog(
            title = stringResource(R.string.trip_details_delete_title),
            message = stringResource(R.string.collab_delete_confirm_message, trip.name),
            confirm = stringResource(R.string.collab_delete),
            destructive = true,
            onDismiss = { confirmName = null },
            onConfirm = { confirmName = null; onDelete() }
        )
        TripConfirm.Leave -> TripConfirmDialog(
            title = stringResource(R.string.trip_details_leave_title),
            message = stringResource(R.string.collab_leave_confirm_message, trip.name),
            confirm = stringResource(R.string.collab_leave),
            destructive = true,
            onDismiss = { confirmName = null },
            onConfirm = { confirmName = null; onLeave() }
        )
        null -> Unit
    }
}

/**
 * Locale-aware trip dates, e.g. "Dec 20 – Dec 27, 2026". The start drops its year when both dates
 * share one. Returns the single date when only one is set, and null when neither parses.
 */
@Composable
internal fun tripDateRange(startDate: String?, endDate: String?): String? {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val start = parseTripDate(startDate)
    val end = parseTripDate(endDate)
    return when {
        start != null && end != null -> stringResource(
            R.string.trip_details_date_range,
            formatTripDate(start, locale, withYear = start.year != end.year),
            formatTripDate(end, locale, withYear = true)
        )
        start != null -> formatTripDate(start, locale, withYear = true)
        end != null -> formatTripDate(end, locale, withYear = true)
        else -> null
    }
}

private fun parseTripDate(value: String?): LocalDate? =
    value?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

private fun formatTripDate(date: LocalDate, locale: Locale, withYear: Boolean): String {
    val pattern = DateFormat.getBestDateTimePattern(locale, if (withYear) "yMMMd" else "MMMd")
    return date.format(DateTimeFormatter.ofPattern(pattern, locale))
}

/** "You" for the signed-in user, else the display name, else the email prefix, else "Unknown". */
@Composable
private fun participantName(member: Member, currentUserUid: String): String = when {
    currentUserUid.isNotBlank() && member.uid == currentUserUid -> stringResource(R.string.editor_trip_you)
    else -> memberDisplayName(member.displayName, member.emailLower)
        .ifBlank { stringResource(R.string.trip_unknown_member) }
}

@Composable
private fun TripDetailsCard(trip: LedgerInfo, onEdit: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    val clickable = if (onEdit == null) Modifier else Modifier
        .clip(RoundedCornerShape(18.dp))
        .clickable(role = Role.Button, onClickLabel = stringResource(R.string.trip_details_edit), onClick = onEdit)
    PanelCard(modifier = clickable) {
        SectionTitle(stringResource(R.string.trip_details_section_details))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(48.dp).clip(CircleShape).background(colors.primaryContainer)
            ) {
                Text(trip.emoji.ifBlank { "✈️" }, fontSize = 24.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    trip.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (trip.archived) {
                    StatusChip(stringResource(R.string.trip_details_archived), colors.surfaceContainerHighest, colors.onSurfaceVariant)
                }
            }
        }
        val start = parseTripDate(trip.startDate)
        val end = parseTripDate(trip.endDate)
        val range = tripDateRange(trip.startDate, trip.endDate)
        val dates = when {
            range == null -> stringResource(R.string.trip_details_not_set)
            start != null && end != null && !end.isBefore(start) -> {
                val days = (ChronoUnit.DAYS.between(start, end) + 1).toInt()
                stringResource(R.string.trip_details_dates_with_days, range, pluralStringResource(R.plurals.trip_details_days, days, days))
            }
            else -> range
        }
        DetailLine(stringResource(R.string.trip_details_dates_label), dates)
        DetailLine(
            stringResource(R.string.trip_details_currency_label),
            trip.currency.ifBlank { stringResource(R.string.trip_details_not_set) }
        )
    }
}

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
private fun StatusChip(label: String, container: Color, content: Color) {
    Surface(shape = RoundedCornerShape(50), color = container) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun TripSummaryCard(
    summary: TripSummary,
    members: List<Member>,
    currentUserUid: String,
    myMemberId: String?,
    myBalance: Long?
) {
    val colors = MaterialTheme.colorScheme
    PanelCard {
        SectionTitle(stringResource(R.string.trip_details_section_summary))
        Row(Modifier.fillMaxWidth()) {
            Metric(stringResource(R.string.trip_total_spent), dollars(summary.totalSpent), Modifier.weight(1f))
            if (myMemberId != null) {
                Metric(
                    stringResource(R.string.trip_details_your_share),
                    dollars(summary.shareByMember[myMemberId] ?: 0L),
                    Modifier.weight(1f),
                    end = true
                )
            }
        }
        if (myBalance != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.trip_my_balance),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = when {
                        myBalance > 0 -> stringResource(R.string.trip_balance_owed_to_you, dollars(myBalance))
                        myBalance < 0 -> stringResource(R.string.trip_balance_you_owe, dollars(-myBalance))
                        else -> stringResource(R.string.trip_balance_settled)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        myBalance > 0 -> colors.primary
                        myBalance < 0 -> colors.error
                        else -> colors.onSurface
                    }
                )
            }
        }
        val people = members.filter {
            it.status == MemberStatus.ACTIVE || it.id in summary.paidByMember || it.id in summary.shareByMember
        }
        if (people.isNotEmpty()) {
            HorizontalDivider(color = colors.outlineVariant)
            Text(
                stringResource(R.string.trip_details_per_person),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant
            )
            people.forEach { member ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        participantName(member, currentUserUid),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        stringResource(
                            R.string.trip_details_paid_share,
                            dollars(summary.paidByMember[member.id] ?: 0L),
                            dollars(summary.shareByMember[member.id] ?: 0L)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: String, modifier: Modifier = Modifier, end: Boolean = false) {
    Column(modifier, horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TripBudgetCard(budget: Long?, spent: Long, onSetBudget: ((Long?) -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    PanelCard {
        SectionTitle(stringResource(R.string.trip_budget_title))
        if (budget != null && budget > 0) {
            val over = spent > budget
            DetailLine(stringResource(R.string.trip_details_budget_label), dollars(budget))
            DetailLine(stringResource(R.string.trip_details_spent_label), dollars(spent))
            LinearProgressIndicator(
                progress = { (spent.toFloat() / budget.toFloat()).coerceIn(0f, 1f) },
                color = if (over) colors.error else colors.primary,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                if (over) stringResource(R.string.trip_details_over_by, dollars(spent - budget))
                else stringResource(R.string.trip_details_remaining, dollars(budget - spent)),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (over) colors.error else colors.onSurfaceVariant
            )
            if (onSetBudget != null) {
                OutlinedButton(onClick = { onSetBudget(budget) }) { Text(stringResource(R.string.budget_edit)) }
            }
        } else {
            EmptyState(
                glyph = AppGlyph.Budget,
                title = stringResource(R.string.trip_budget_none),
                message = stringResource(R.string.trip_budget_hint),
                actionLabel = if (onSetBudget != null) stringResource(R.string.trip_budget_set) else null,
                onAction = onSetBudget?.let { set -> { set(null) } }
            )
        }
    }
}

@Composable
private fun TripParticipantsCard(
    members: List<Member>,
    currentUserUid: String,
    ownerUid: String,
    isOwner: Boolean,
    readOnly: Boolean,
    onAdd: () -> Unit,
    onRename: (Member) -> Unit,
    onRemove: (Member) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    PanelCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                SectionTitle(pluralStringResource(R.plurals.trip_participants_count, members.size, members.size))
            }
            if (isOwner && !readOnly) {
                TextButton(onClick = onAdd) {
                    AppIcon(AppGlyph.Add, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.trip_details_add_participant))
                }
            }
        }
        members.forEachIndexed { index, member ->
            if (index > 0) HorizontalDivider(color = colors.outlineVariant)
            val mine = currentUserUid.isNotBlank() && member.uid == currentUserUid
            val ownerRow = member.role == MemberRole.OWNER || (ownerUid.isNotBlank() && member.uid == ownerUid)
            // Owner renames any row; a member renames only their own. Nobody removes the owner's row.
            val canRename = !readOnly && (isOwner || mine)
            val canRemove = !readOnly && isOwner && !ownerRow && !mine
            ParticipantRow(
                member = member,
                name = participantName(member, currentUserUid),
                canRename = canRename,
                canRemove = canRemove,
                onRename = { onRename(member) },
                onRemove = { onRemove(member) }
            )
        }
    }
}

@Composable
private fun ParticipantRow(
    member: Member,
    name: String,
    canRename: Boolean,
    canRemove: Boolean,
    onRename: () -> Unit,
    onRemove: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    val initial = memberDisplayName(member.displayName, member.emailLower).take(1).uppercase().ifBlank { "?" }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(40.dp).clip(CircleShape).background(colors.secondaryContainer)
        ) {
            Text(initial, style = MaterialTheme.typography.titleMedium, color = colors.onSecondaryContainer)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (member.emailLower.isNotBlank()) {
                Text(
                    member.emailLower,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        val (label, container, content) = when (member.status) {
            MemberStatus.ACTIVE -> Triple(R.string.trip_participant_active, colors.primaryContainer, colors.onPrimaryContainer)
            MemberStatus.INVITED -> Triple(R.string.trip_participant_invited, colors.tertiaryContainer, colors.onTertiaryContainer)
            MemberStatus.REMOVED -> Triple(R.string.trip_participant_left, colors.surfaceContainerHighest, colors.onSurfaceVariant)
        }
        StatusChip(stringResource(label), container, content)
        if (canRename || canRemove) {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    AppIcon(
                        AppGlyph.More,
                        modifier = Modifier.size(20.dp),
                        description = stringResource(R.string.trip_details_participant_options, name)
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (canRename) {
                        ParticipantMenuItem(R.string.trip_details_rename, AppGlyph.Edit) { menuOpen = false; onRename() }
                    }
                    if (canRemove) {
                        ParticipantMenuItem(R.string.trip_details_remove, AppGlyph.Trash, destructive = true) { menuOpen = false; onRemove() }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParticipantMenuItem(label: Int, glyph: AppGlyph, destructive: Boolean = false, onClick: () -> Unit) {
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

@Composable
private fun TripActionsCard(isOwner: Boolean, archived: Boolean, onConfirm: (TripConfirm) -> Unit) {
    PanelCard {
        SectionTitle(stringResource(R.string.trip_details_section_actions))
        // The rows bring their own padding, so let them run to the card's edges.
        Column(Modifier.bleed(start = PanelCardPadding, end = PanelCardPadding)) {
            if (isOwner) {
                SettingsRowGroup(
                    rows = listOf(
                        {
                            SettingsRow(
                                title = stringResource(if (archived) R.string.trip_details_unarchive else R.string.trip_details_archive),
                                onClick = { onConfirm(if (archived) TripConfirm.Unarchive else TripConfirm.Archive) },
                                glyph = if (archived) AppGlyph.Refresh else AppGlyph.Lock,
                                showChevron = false
                            )
                        },
                        {
                            SettingsRow(
                                title = stringResource(R.string.trip_details_delete),
                                onClick = { onConfirm(TripConfirm.Delete) },
                                glyph = AppGlyph.Trash,
                                destructive = true,
                                showChevron = false
                            )
                        }
                    )
                )
            } else {
                SettingsRow(
                    title = stringResource(R.string.trip_details_leave),
                    onClick = { onConfirm(TripConfirm.Leave) },
                    glyph = AppGlyph.SignOut,
                    destructive = true,
                    showChevron = false
                )
            }
        }
    }
}

@Composable
private fun TripConfirmDialog(
    title: String,
    message: String,
    confirm: String,
    destructive: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirm, color = if (destructive) MaterialTheme.colorScheme.error else Color.Unspecified)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        }
    )
}

@Composable
private fun RenameParticipantDialog(member: Member, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable(member.id) {
        mutableStateOf(memberDisplayName(member.displayName, member.emailLower))
    }
    val nameCap = integerResource(R.integer.limit_input_name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_details_rename_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.limitInput(nameCap) },
                label = { Text(stringResource(R.string.trip_participant_name_label)) },
                supportingText = { Text(stringResource(R.string.trip_participant_name_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { onSave(name.trim()) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        }
    )
}

private fun TripEditError.message(): Int = when (this) {
    TripEditError.NAME_REQUIRED -> R.string.trip_details_error_name
    TripEditError.INVALID_START_DATE -> R.string.trip_details_error_start
    TripEditError.INVALID_END_DATE -> R.string.trip_details_error_end
    TripEditError.END_BEFORE_START -> R.string.trip_details_error_end_before_start
    TripEditError.INVALID_CURRENCY -> R.string.trip_details_error_currency
}

/** Edit name, emoji, dates (ISO yyyy-MM-dd, picked with a DatePickerDialog) and a 3-letter currency. */
@Composable
private fun TripEditDialog(
    trip: LedgerInfo,
    onDismiss: () -> Unit,
    onSave: (name: String, emoji: String, startDate: String, endDate: String, currency: String) -> Unit
) {
    var name by rememberSaveable(trip.id) { mutableStateOf(trip.name) }
    var emoji by rememberSaveable(trip.id) { mutableStateOf(trip.emoji) }
    var startDate by rememberSaveable(trip.id) { mutableStateOf(trip.startDate.orEmpty()) }
    var endDate by rememberSaveable(trip.id) { mutableStateOf(trip.endDate.orEmpty()) }
    var currency by rememberSaveable(trip.id) { mutableStateOf(trip.currency) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val error = validateTripEdit(name, emoji, startDate, endDate, currency)
    val notSet = stringResource(R.string.trip_details_not_set)
    val nameCap = integerResource(R.integer.limit_input_name)
    val currencyCap = integerResource(R.integer.limit_input_currency)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_details_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.limitInput(nameCap) },
                    label = { Text(stringResource(R.string.trip_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                TripIconPicker(
                    tripName = name,
                    emoji = emoji,
                    onEmojiChange = { emoji = it }
                )
                DateField(
                    label = stringResource(R.string.trip_start_date_label),
                    value = tripDateRange(startDate, null) ?: notSet,
                    pickDescription = stringResource(R.string.trip_details_pick_start),
                    onPick = { picking = "start" }
                )
                DateField(
                    label = stringResource(R.string.trip_end_date_label),
                    value = tripDateRange(null, endDate) ?: notSet,
                    pickDescription = stringResource(R.string.trip_details_pick_end),
                    onPick = { picking = "end" }
                )
                OutlinedTextField(
                    value = currency,
                    onValueChange = { value -> currency = value.filter(Char::isLetter).uppercase().take(currencyCap) },
                    label = { Text(stringResource(R.string.trip_currency_label)) },
                    placeholder = { Text(stringResource(R.string.trip_currency_placeholder)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(
                        stringResource(error.message()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalEmoji = emoji.trim().ifBlank { tripDefaultIcon(name) }
                    onSave(name.trim(), finalEmoji, startDate, endDate, currency.trim().uppercase())
                },
                enabled = error == null
            ) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        }
    )

    picking?.let { which ->
        TripDatePickerDialog(
            initial = parseTripDate(if (which == "start") startDate else endDate)
                ?: parseTripDate(if (which == "start") endDate else startDate)
                ?: LocalDate.now(),
            onDismiss = { picking = null },
            onPicked = { date ->
                if (which == "start") startDate = date.toString() else endDate = date.toString()
                picking = null
            }
        )
    }
}

@Composable
private fun DateField(label: String, value: String, pickDescription: String, onPick: () -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = {},
        readOnly = true,
        label = { Text(label) },
        singleLine = true,
        trailingIcon = {
            IconButton(onClick = onPick) {
                AppIcon(AppGlyph.Calendar, modifier = Modifier.size(20.dp), description = pickDescription)
            }
        },
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripDatePickerDialog(initial: LocalDate, onDismiss: () -> Unit, onPicked: (LocalDate) -> Unit) {
    // The Material date picker works in UTC milliseconds at midnight.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { onPicked(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                        ?: onDismiss()
                }
            ) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        }
    ) {
        DatePicker(state = state)
    }
}

private val previewMembers = listOf(
    Member("m1", "u1", "alex@example.com", "Alex", MemberRole.OWNER, MemberStatus.ACTIVE),
    Member("m2", "u2", "sam.lee@example.com", "Sam", MemberRole.EDITOR, MemberStatus.ACTIVE),
    Member("m3", "", "jo@example.com", "", MemberRole.EDITOR, MemberStatus.INVITED)
)

private val previewTrip = LedgerInfo(
    "t", LedgerType.TRIP, "Orlando", "✈️", "", "u1", previewMembers,
    startDate = "2026-12-20", endDate = "2026-12-27", currency = "USD"
)

private val previewSummary = TripSummary(
    totalSpent = 64_000,
    paidByMember = mapOf("m1" to 48_000L, "m2" to 16_000L),
    shareByMember = mapOf("m1" to 32_000L, "m2" to 32_000L)
)

private val previewBalances = TripBalances(
    netBalances = mapOf("m1" to 16_000L, "m2" to -16_000L),
    suggestedTransfers = listOf(Transfer("m2", "m1", 16_000L))
)

@Preview(showBackground = true, widthDp = 390, heightDp = 1800, name = "Trip details - owner")
@Composable
private fun TripDetailsOwnerPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        TripDetailsScreen(
            trip = previewTrip, members = previewMembers, currentUserUid = "u1", summary = previewSummary,
            tripBudget = 100_000, balances = previewBalances, isOwner = true, feedback = remember { SnackbarHostState() },
            onBack = {}, onEditTrip = { _, _, _, _, _ -> }, onSetBudget = {}, onAddParticipant = { _, _ -> },
            onRenameParticipant = { _, _ -> }, onRemoveParticipant = {}, onSettleUp = {}, onArchive = {}, onDelete = {}, onLeave = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 1600, name = "Trip details - member")
@Composable
private fun TripDetailsMemberPreview() {
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
        TripDetailsScreen(
            trip = previewTrip.copy(startDate = null, endDate = null), members = previewMembers, currentUserUid = "u2",
            summary = previewSummary, tripBudget = null, balances = previewBalances, isOwner = false,
            feedback = remember { SnackbarHostState() },
            onBack = {}, onEditTrip = { _, _, _, _, _ -> }, onSetBudget = {}, onAddParticipant = { _, _ -> },
            onRenameParticipant = { _, _ -> }, onRemoveParticipant = {}, onSettleUp = {}, onArchive = {}, onDelete = {}, onLeave = {}
        )
    }
}
