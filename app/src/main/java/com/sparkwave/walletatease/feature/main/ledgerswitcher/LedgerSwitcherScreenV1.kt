package com.sparkwave.walletatease.feature.main.ledgerswitcher


import androidx.annotation.DrawableRes

import androidx.compose.foundation.Canvas

import androidx.compose.foundation.Image

import androidx.compose.foundation.background

import androidx.compose.foundation.clickable

import androidx.compose.foundation.layout.Arrangement

import androidx.compose.foundation.layout.Box

import androidx.compose.foundation.layout.Column

import androidx.compose.foundation.layout.PaddingValues

import androidx.compose.foundation.layout.Row

import androidx.compose.foundation.layout.Spacer

import androidx.compose.foundation.layout.WindowInsets

import androidx.compose.foundation.layout.fillMaxSize

import androidx.compose.foundation.layout.fillMaxWidth

import androidx.compose.foundation.layout.height

import androidx.compose.foundation.layout.navigationBars

import androidx.compose.foundation.layout.navigationBarsPadding

import androidx.compose.foundation.layout.offset

import androidx.compose.foundation.layout.padding

import androidx.compose.foundation.layout.size

import androidx.compose.foundation.layout.width

import androidx.compose.foundation.layout.widthIn

import androidx.compose.foundation.lazy.LazyColumn

import androidx.compose.foundation.shape.CircleShape

import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.material3.AlertDialog

import androidx.compose.material3.Button

import androidx.compose.material3.DropdownMenu

import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.FilledTonalButton

import androidx.compose.material3.FilledTonalIconButton

import androidx.compose.material3.HorizontalDivider

import androidx.compose.material3.IconButton

import androidx.compose.material3.LocalContentColor

import androidx.compose.material3.MaterialTheme

import androidx.compose.material3.Scaffold

import androidx.compose.material3.Surface

import androidx.compose.material3.Text

import androidx.compose.material3.TextButton

import androidx.compose.material3.TopAppBar

import androidx.compose.material3.TopAppBarDefaults

import androidx.compose.runtime.Composable

import androidx.compose.runtime.CompositionLocalProvider

import androidx.compose.runtime.getValue

import androidx.compose.runtime.mutableIntStateOf

import androidx.compose.runtime.mutableStateOf

import androidx.compose.runtime.remember

import androidx.compose.runtime.saveable.rememberSaveable

import androidx.compose.runtime.setValue

import androidx.compose.ui.Alignment

import androidx.compose.ui.Modifier

import androidx.compose.ui.draw.clip

import androidx.compose.ui.draw.drawBehind

import androidx.compose.ui.geometry.Offset

import androidx.compose.ui.graphics.Color

import androidx.compose.ui.graphics.StrokeCap

import androidx.compose.ui.graphics.drawscope.Stroke

import androidx.compose.ui.layout.layout

import androidx.compose.ui.res.painterResource

import androidx.compose.ui.res.pluralStringResource

import androidx.compose.ui.res.stringResource

import androidx.compose.ui.text.font.FontWeight

import androidx.compose.ui.text.style.TextAlign

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag

import androidx.compose.ui.tooling.preview.Preview

import androidx.compose.ui.unit.dp

import androidx.compose.ui.unit.sp

import com.sparkwave.walletatease.R

import com.sparkwave.walletatease.core.designsystem.AppGlyph

import com.sparkwave.walletatease.core.designsystem.AppIcon

import com.sparkwave.walletatease.core.designsystem.ExpensePalette

import com.sparkwave.walletatease.core.designsystem.LocalAppearance

import com.sparkwave.walletatease.core.designsystem.TopBarTitle

import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme

import com.sparkwave.walletatease.core.model.LedgerInfo

import com.sparkwave.walletatease.core.ui.components.SegmentedTab

import com.sparkwave.walletatease.core.ui.components.SegmentedTabs

import com.sparkwave.walletatease.core.model.LedgerType

import com.sparkwave.walletatease.core.model.Member

import com.sparkwave.walletatease.core.model.MemberRole

import com.sparkwave.walletatease.core.model.MemberStatus

import com.sparkwave.walletatease.feature.ledgers.isLedgerOwner

import com.sparkwave.walletatease.feature.main.LedgerActionDialogs

import com.sparkwave.walletatease.feature.main.LedgerMenuItem

import com.sparkwave.walletatease.feature.onboarding.OnboardingStyle


/**

 * Full-screen Switch Ledger V1: Personal section with explanation, tabbed Shared/Trips sections

 * with empty states, and a pinned bottom action bar for creating new ledgers.

 * Reuses the sheet's confirm dialogs and menu items.

 */

@OptIn(ExperimentalMaterial3Api::class)

@Composable

internal fun LedgerSwitcherScreenV1(

    ledgers: List<LedgerInfo>,

    activeLedgerId: String,

    syncEnabled: Boolean,

    signedIn: Boolean,

    currentUid: String,

    onBack: () -> Unit,

    onSelect: (String) -> Unit,

    onCreateSharedLedger: () -> Unit,

    onCreateTrip: () -> Unit,

    onOpenDetails: (LedgerInfo) -> Unit,

    onDeleteLedger: (String) -> Unit,

    onLeaveLedger: (String) -> Unit,

    modifier: Modifier = Modifier,

    onEnableSync: () -> Unit = {},

    syncInProgress: Boolean = false,

    onOpenSyncSettings: () -> Unit = {},

    infoStyle: OnboardingStyle = OnboardingStyle.Figma

) {

    var deleting by remember { mutableStateOf<LedgerInfo?>(null) }

    var leaving by remember { mutableStateOf<LedgerInfo?>(null) }

    var infoOpen by rememberSaveable { mutableStateOf(false) }

    var infoPage by rememberSaveable { mutableIntStateOf(0) }

    val colors = MaterialTheme.colorScheme


    val activeLedger = ledgers.firstOrNull { it.id == activeLedgerId }

    val personal = ledgers.filter { it.type == LedgerType.PERSONAL }

    val shared = ledgers.filter { it.type == LedgerType.SHARED }

    val trips = ledgers.filter { it.type == LedgerType.TRIP }


    // Default selected tab: active ledger's type if Shared/Trip, otherwise Shared (index 0)

    val defaultTab = when (activeLedger?.type) {

        LedgerType.SHARED -> 0

        LedgerType.TRIP -> 1

        else -> 0

    }

    var selectedTab by rememberSaveable { mutableIntStateOf(defaultTab) }


    // "Learn more" opens the full-screen ledger-type guide in place of the switcher.

    if (infoOpen) {

        LedgerTypeInfoScreen(

            onClose = { infoOpen = false },

            syncEnabled = syncEnabled,

            onEnableSync = onEnableSync,

            syncInProgress = syncInProgress,

            onOpenSyncSettings = {

                infoOpen = false

                onOpenSyncSettings()

            },

            initialPage = infoPage,

            signedIn = signedIn,

            style = infoStyle

        )

        return

    }



    Scaffold(

        containerColor = colors.background,

        topBar = {

            TopAppBar(

                title = { TopBarTitle(stringResource(R.string.ledger_v1_title)) },

                navigationIcon = {

                    IconButton(onClick = onBack) {

                        AppIcon(AppGlyph.Previous, description = stringResource(R.string.desc_back))

                    }

                },

                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)

            )

        },

        bottomBar = {

            CreateLedgerBottomBar(

                selectedTab = selectedTab,

                // "Learn more" sits beside the create button while the selected tab is empty.
                showLearnMore = if (selectedTab == 0) shared.isEmpty() else trips.isEmpty(),

                signedIn = signedIn,

                syncEnabled = syncEnabled,

                onCreateSharedLedger = { onCreateSharedLedger(); onBack() },

                onCreateTrip = { onCreateTrip(); onBack() },

                onEnableSync = onEnableSync,

                onLearnMore = { page ->

                    infoPage = page

                    infoOpen = true

                }

            )

        },

        modifier = modifier

    ) { padding ->

        Box(

            Modifier

                .fillMaxSize()

                .padding(padding),

            contentAlignment = Alignment.TopCenter

        ) {

            Box(
                Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
            ) {

                LazyColumn(

                    contentPadding = PaddingValues(
                        start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp
                    ),

                    verticalArrangement = Arrangement.spacedBy(12.dp)

                ) {

                    // Personal section

                    item(key = "personal") {

                        PersonalSection(

                            ledgers = personal,

                            activeLedgerId = activeLedgerId,

                            currentUid = currentUid,

                            onSelect = { onSelect(it); onBack() },

                            onOpenDetails = { onOpenDetails(it); onBack() },

                            onDelete = { deleting = it },

                            onLeave = { leaving = it },

                            onLearnMore = { infoPage = 0; infoOpen = true }

                        )

                    }

                    // Edge-to-edge divider between Personal and the Shared/Trips tabs:

                    // widened by the list's 16dp side padding so it has no inset.

                    item(key = "personal_divider") {

                        HorizontalDivider(

                            modifier = Modifier

                                .padding(vertical = 2.dp)

                                .layout { measurable, constraints ->
                                    val bleed = 16.dp.roundToPx()
                                    val width = constraints.maxWidth + bleed * 2
                                    val placeable = measurable.measure(
                                        constraints.copy(minWidth = width, maxWidth = width)
                                    )
                                    layout(constraints.maxWidth, placeable.height) {
                                        placeable.place(-bleed, 0)
                                    }
                                }

                        )

                    }

                    // Tabs for Shared and Trips

                    item(key = "tabs") {

                        SegmentedTabs(

                            tabs = listOf(

                                SegmentedTab(
                                    stringResource(
                                        R.string.ledger_v1_tab_shared, shared.size
                                    ), AppGlyph.People
                                ),

                                SegmentedTab(
                                    stringResource(
                                        R.string.ledger_v1_tab_trips, trips.size
                                    ), AppGlyph.Suitcase
                                )

                            ),

                            selectedIndex = selectedTab,

                            onSelect = { selectedTab = it }

                        )

                    }

                    // Tab content

                    item(key = "tab_content") {

                        when (selectedTab) {

                            0 -> SharedTabContent(

                                ledgers = shared,

                                activeLedgerId = activeLedgerId,

                                syncEnabled = syncEnabled,

                                currentUid = currentUid,

                                onSelect = { onSelect(it); onBack() },

                                onOpenDetails = { onOpenDetails(it); onBack() },

                                onDelete = { deleting = it },

                                onLeave = { leaving = it }

                            )

                            1 -> TripsTabContent(

                                ledgers = trips,

                                activeLedgerId = activeLedgerId,

                                syncEnabled = syncEnabled,

                                currentUid = currentUid,

                                onSelect = { onSelect(it); onBack() },

                                onOpenDetails = { onOpenDetails(it); onBack() },

                                onDelete = { deleting = it },

                                onLeave = { leaving = it }

                            )

                        }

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


/** Test tag of the bottom bar's "Learn more" button. */
internal const val LEARN_MORE_BAR_TAG = "ledger_v1_learn_more_bar"


@Composable

private fun CreateLedgerBottomBar(

    selectedTab: Int,

    showLearnMore: Boolean,

    signedIn: Boolean,

    syncEnabled: Boolean,

    onCreateSharedLedger: () -> Unit,

    onCreateTrip: () -> Unit,

    onEnableSync: () -> Unit,

    onLearnMore: (Int) -> Unit

) {

    val colors = MaterialTheme.colorScheme

    var showWarningDialog by rememberSaveable { mutableStateOf(false) }



    Surface(

        modifier = Modifier.fillMaxWidth(),

        color = colors.surfaceContainer,

        shadowElevation = 8.dp

    ) {

        Column(

            Modifier

                .fillMaxWidth()

                .navigationBarsPadding()

                .padding(horizontal = 24.dp, vertical = 12.dp),

            verticalArrangement = Arrangement.spacedBy(8.dp)

        ) {

            val createButton: @Composable (Modifier) -> Unit = { buttonModifier ->

                Button(

                    onClick = {

                        if (signedIn && syncEnabled) {

                            if (selectedTab == 0) onCreateSharedLedger() else onCreateTrip()

                        } else {

                            showWarningDialog = true

                        }

                    },

                    modifier = buttonModifier

                ) {

                    AppIcon(AppGlyph.Add, modifier = Modifier.size(18.dp), description = null)

                    Spacer(Modifier.width(8.dp))

                    Text(

                        if (selectedTab == 0)

                            stringResource(R.string.ledger_v1_add_shared_button)
                        else

                            stringResource(R.string.ledger_v1_add_trip_button),

                        maxLines = 1,

                        overflow = TextOverflow.Ellipsis

                    )

                }

            }

            if (!showLearnMore) {

                createButton(Modifier.fillMaxWidth())

            } else {

                // Both buttons on one line: Learn more 30%, the create button 70%.
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    FilledTonalButton(
                        onClick = { onLearnMore(if (selectedTab == 0) 1 else 2) },
                        modifier = Modifier.weight(0.40f).testTag(LEARN_MORE_BAR_TAG),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        AppIcon(AppGlyph.Info, modifier = Modifier.size(16.dp), description = null)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            stringResource(R.string.ledger_v1_learn_more),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    createButton(Modifier.weight(0.60f))
                }

            }

        }

    }



    if (showWarningDialog) {

        AlertDialog(

            onDismissRequest = { showWarningDialog = false },

            title = {

                Text(

                    if (!signedIn)

                        stringResource(R.string.ledger_create_needs_account_title)
                    else

                        stringResource(R.string.ledger_create_needs_sync_title)

                )

            },

            text = {

                Text(

                    if (!signedIn)

                        stringResource(R.string.ledger_create_needs_account_body)
                    else

                        stringResource(R.string.ledger_create_needs_sync_body)

                )

            },

            confirmButton = {

                TextButton(

                    onClick = {

                        showWarningDialog = false

                        // Open guide to the matching page (1 = Shared, 2 = Trips)

                        onLearnMore(if (selectedTab == 0) 1 else 2)

                    }

                ) {

                    Text(stringResource(R.string.ledger_create_learn_more))

                }

            },

            dismissButton = {

                Column {

                    if (signedIn && !syncEnabled) {

                        TextButton(

                            onClick = {

                                showWarningDialog = false

                                onEnableSync()

                            }

                        ) {

                            Text(stringResource(R.string.ledger_create_enable_sync))

                        }

                    }

                    TextButton(onClick = { showWarningDialog = false }) {

                        Text(stringResource(android.R.string.cancel))

                    }

                }

            }

        )

    }

}


@Composable

private fun PersonalSection(

    ledgers: List<LedgerInfo>,

    activeLedgerId: String,

    currentUid: String,

    onSelect: (String) -> Unit,

    onOpenDetails: (LedgerInfo) -> Unit,

    onDelete: (LedgerInfo) -> Unit,

    onLeave: (LedgerInfo) -> Unit,

    onLearnMore: () -> Unit

) {

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.ledger_section_personal),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            TextButton(onClick = onLearnMore) {
                AppIcon(AppGlyph.Info, modifier = Modifier.size(16.dp), description = null)
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.ledger_v1_learn_more))
            }
        }

        Text(
            text = stringResource(R.string.ledger_v1_personal_explanation),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        if (ledgers.isNotEmpty()) {
            LedgerCards(
                ledgers, activeLedgerId, currentUid, onSelect, onOpenDetails, onDelete, onLeave
            )
        }
    }
}


@Composable

private fun SharedTabContent(

    ledgers: List<LedgerInfo>,

    activeLedgerId: String,

    syncEnabled: Boolean,

    currentUid: String,

    onSelect: (String) -> Unit,

    onOpenDetails: (LedgerInfo) -> Unit,

    onDelete: (LedgerInfo) -> Unit,

    onLeave: (LedgerInfo) -> Unit

) {

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (ledgers.isNotEmpty()) {
            LedgerCards(
                ledgers, activeLedgerId, currentUid, onSelect, onOpenDetails, onDelete, onLeave
            )
        } else {
            SharedEmptyState()
        }
    }
}


@Composable

private fun TripsTabContent(

    ledgers: List<LedgerInfo>,

    activeLedgerId: String,

    syncEnabled: Boolean,

    currentUid: String,

    onSelect: (String) -> Unit,

    onOpenDetails: (LedgerInfo) -> Unit,

    onDelete: (LedgerInfo) -> Unit,

    onLeave: (LedgerInfo) -> Unit

) {

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {

        Text(

            text = stringResource(R.string.ledger_v1_trips_explanation),

            style = MaterialTheme.typography.bodyMedium,

            color = MaterialTheme.colorScheme.onSurfaceVariant,

            modifier = Modifier

                .fillMaxWidth()

                .padding(horizontal = 4.dp, vertical = 8.dp)

        )

        if (ledgers.isNotEmpty()) {

            LedgerCards(
                ledgers, activeLedgerId, currentUid, onSelect, onOpenDetails, onDelete, onLeave
            )

        } else {

            TripsEmptyState()

        }

    }

}


@Composable

private fun SharedEmptyState() {

    val scheme = MaterialTheme.colorScheme

    LedgerEmptyCard(

        art = R.drawable.ledger_shared_art,

        container = scheme.tertiaryContainer,

        onContainer = scheme.onTertiaryContainer,

        title = stringResource(R.string.ledger_v1_shared_empty_title),

        benefits = listOf(

            AppGlyph.Send to stringResource(R.string.ledger_v1_shared_benefit_1),

            AppGlyph.Person to stringResource(R.string.ledger_v1_shared_benefit_2),

            AppGlyph.Cloud to stringResource(R.string.ledger_v1_shared_benefit_3)

        )

    )

}


@Composable

private fun TripsEmptyState() {

    val scheme = MaterialTheme.colorScheme

    LedgerEmptyCard(

        art = R.drawable.ledger_trip_art,

        container = scheme.primaryContainer,

        onContainer = scheme.onPrimaryContainer,

        title = stringResource(R.string.ledger_v1_trips_empty_title),

        benefits = listOf(

            AppGlyph.Calendar to stringResource(R.string.ledger_v1_trips_benefit_1),

            AppGlyph.Budget to stringResource(R.string.ledger_v1_trips_benefit_2),

            AppGlyph.Cloud to stringResource(R.string.ledger_v1_trips_benefit_3)

        )

    )

}


/**

 * Empty state for the Shared and Trips tabs: the illustration on a tinted hero panel with soft

 * rings, the title, the benefits with their icons in tonal circles, and a tonal "Learn more".

 * [container] tints the panel and the icon circles; [onContainer] colours the icons and rings.

 */

@Composable

private fun LedgerEmptyCard(

    @DrawableRes art: Int,

    container: Color,

    onContainer: Color,

    title: String,

    benefits: List<Pair<AppGlyph, String>>

) {

    val dark = LocalAppearance.current.dark
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(138.dp)
                    .padding(0.dp)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(container), contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(art),
                    contentDescription = null,
                    modifier = Modifier.size(120.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.ledger_v1_shared_explanation),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp,  vertical = 0.dp),
                textAlign = TextAlign.Center
            )
            Column(
                Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                benefits.forEach { (glyph, text) ->
                    BenefitRow(glyph, text, container, onContainer)
                }
            }

        }

    }

}


@Composable

private fun BenefitRow(glyph: AppGlyph, text: String, container: Color, onContainer: Color) {

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        Box(

            modifier = Modifier

                .size(32.dp)

                .clip(CircleShape)

                .background(container),

            contentAlignment = Alignment.Center

        ) {

            CompositionLocalProvider(LocalContentColor provides onContainer) {

                AppIcon(glyph, modifier = Modifier.size(18.dp), description = null)

            }

        }

        Text(

            text = text,

            style = MaterialTheme.typography.bodyMedium,

            color = MaterialTheme.colorScheme.onSurface

        )

    }

}


@Composable

private fun LedgerCards(
    ledgers: List<LedgerInfo>,
    activeLedgerId: String,
    currentUid: String,
    onSelect: (String) -> Unit,
    onOpenDetails: (LedgerInfo) -> Unit,
    onDelete: (LedgerInfo) -> Unit,
    onLeave: (LedgerInfo) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Column {
            ledgers.forEachIndexed { index, ledger ->
                if (index > 0) {
                    HorizontalDivider(modifier = Modifier.padding(start = 64.dp))
                }

                LedgerCard(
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

private fun LedgerCard(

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

    Row(

        verticalAlignment = Alignment.CenterVertically,

        modifier = Modifier

            .fillMaxWidth()

            .clickable(onClick = onClick)

            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)

    ) {

        Box(

            contentAlignment = Alignment.Center,

            modifier = Modifier

                .size(40.dp)

                .clip(CircleShape)

                .background(colors.surfaceContainerHighest)

        ) {

            Text(text = ledger.emoji.ifBlank { "📒" }, fontSize = 20.sp)

        }

        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {

            Text(

                text = ledger.name,

                style = MaterialTheme.typography.bodyLarge,

                fontWeight = FontWeight.Medium,

                maxLines = 1,

                overflow = TextOverflow.Ellipsis

            )

            val meta = when (ledger.type) {

                LedgerType.TRIP -> tripMetaLine(ledger)

                LedgerType.PERSONAL -> stringResource(R.string.ledger_v1_personal_default)

                else -> {

                    val activeCount = activeMemberCount(ledger)

                    val role = if (isOwner)

                        stringResource(R.string.ledger_v1_role_owner)
                    else

                        stringResource(R.string.ledger_v1_role_member)

                    if (activeCount > 1) {

                        "$role · ${
                            pluralStringResource(
                                R.plurals.ledger_v1_members_short, activeCount, activeCount
                            )
                        }"

                    } else role

                }

            }

            meta?.let {

                Text(

                    text = it,

                    style = MaterialTheme.typography.bodySmall,

                    color = colors.onSurfaceVariant

                )

            }

        }

        if (ledger.archived) {

            Surface(

                shape = RoundedCornerShape(12.dp),

                color = colors.surfaceVariant

            ) {

                Text(

                    stringResource(R.string.ledger_v1_archived),

                    style = MaterialTheme.typography.labelSmall,

                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)

                )

            }

            Spacer(Modifier.width(4.dp))

        }

        if (isActive) {

            Surface(

                shape = RoundedCornerShape(12.dp),

                color = colors.primary

            ) {

                Text(

                    stringResource(R.string.ledger_v1_in_use),

                    style = MaterialTheme.typography.labelSmall,

                    color = colors.onPrimary,

                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)

                )

            }

            Spacer(Modifier.width(4.dp))

        }

        val shared = ledger.type != LedgerType.PERSONAL

        if (isOwner || shared) {

            Box {

                IconButton(onClick = { menuOpen = true }) {

                    AppIcon(

                        AppGlyph.More,

                        modifier = Modifier.size(20.dp),

                        description = stringResource(R.string.ledger_menu_options, ledger.name)

                    )

                }

                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {

                    if (isOwner) {

                        LedgerMenuItem(R.string.ledger_menu_edit, AppGlyph.Edit) {
                            menuOpen = false; onOpenDetails()
                        }

                        if (shared) {

                            LedgerMenuItem(
                                R.string.collab_delete_ledger, AppGlyph.Trash, destructive = true
                            ) { menuOpen = false; onDelete() }

                        }

                    } else {

                        LedgerMenuItem(R.string.ledger_menu_details, AppGlyph.Eye) {
                            menuOpen = false; onOpenDetails()
                        }

                        LedgerMenuItem(
                            R.string.collab_leave_ledger, AppGlyph.SignOut, destructive = true
                        ) { menuOpen = false; onLeave() }

                    }

                }

            }

        }

    }

}


@Preview(showBackground = true, name = "V1 light Shared tab")

@Composable

private fun LedgerSwitcherScreenV1LightPreview() {

    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = false) {

        LedgerSwitcherScreenV1(

            ledgers = listOf(

                LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()),

                LedgerInfo(
                    "s1", LedgerType.SHARED, "Household Budget", "🏠", "", "u", listOf(

                        Member(
                            "m1",
                            "u",
                            "you@example.com",
                            "Alex",
                            MemberRole.OWNER,
                            MemberStatus.ACTIVE
                        ),

                        Member(
                            "m2",
                            "v",
                            "partner@example.com",
                            "Sam",
                            MemberRole.EDITOR,
                            MemberStatus.ACTIVE
                        )

                    )
                ),

                LedgerInfo(
                    "s2", LedgerType.SHARED, "Project Expenses", "💼", "", "v", listOf(

                        Member(
                            "m3",
                            "v",
                            "owner@example.com",
                            "Chris",
                            MemberRole.OWNER,
                            MemberStatus.ACTIVE
                        ),

                        Member(
                            "m4",
                            "u",
                            "you@example.com",
                            "Alex",
                            MemberRole.EDITOR,
                            MemberStatus.ACTIVE
                        )

                    )
                )

            ),

            activeLedgerId = "p",

            syncEnabled = true,

            signedIn = true,

            currentUid = "u",

            onBack = {},

            onSelect = {},

            onCreateSharedLedger = {},

            onCreateTrip = {},

            onOpenDetails = {},

            onDeleteLedger = {},

            onLeaveLedger = {}

        )

    }

}


@Preview(showBackground = true, name = "V1 light Trips tab")

@Composable

private fun LedgerSwitcherScreenV1TripsPreview() {

    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = false) {

        LedgerSwitcherScreenV1(

            ledgers = listOf(

                LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()),

                LedgerInfo(
                    "t", LedgerType.TRIP, "Orlando Trip 2027", "✈️", "", "u", listOf(

                        Member(
                            "m5",
                            "u",
                            "you@example.com",
                            "Alex",
                            MemberRole.OWNER,
                            MemberStatus.ACTIVE
                        ),

                        Member(
                            "m6",
                            "w",
                            "friend@example.com",
                            "Jordan",
                            MemberRole.EDITOR,
                            MemberStatus.ACTIVE
                        ),

                        Member(
                            "m7",
                            "x",
                            "friend2@example.com",
                            "Taylor",
                            MemberRole.EDITOR,
                            MemberStatus.ACTIVE
                        )

                    ), startDate = "2027-03-12", endDate = "2027-03-18", currency = "USD"
                )

            ),

            activeLedgerId = "t",

            syncEnabled = true,

            signedIn = true,

            currentUid = "u",

            onBack = {},

            onSelect = {},

            onCreateSharedLedger = {},

            onCreateTrip = {},

            onOpenDetails = {},

            onDeleteLedger = {},

            onLeaveLedger = {}

        )

    }

}


@Preview(
    showBackground = true,
    name = "V1 dark trip active",
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES
)

@Composable

private fun LedgerSwitcherScreenV1DarkPreview() {

    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = true) {

        LedgerSwitcherScreenV1(

            ledgers = listOf(

                LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()),

                LedgerInfo(
                    "t", LedgerType.TRIP, "Orlando Trip 2027", "✈️", "", "u", listOf(

                        Member(
                            "m5",
                            "u",
                            "you@example.com",
                            "Alex",
                            MemberRole.OWNER,
                            MemberStatus.ACTIVE
                        )

                    ), startDate = "2027-03-12", endDate = "2027-03-18", currency = "USD"
                )

            ),

            activeLedgerId = "t",

            syncEnabled = true,

            signedIn = true,

            currentUid = "u",

            onBack = {},

            onSelect = {},

            onCreateSharedLedger = {},

            onCreateTrip = {},

            onOpenDetails = {},

            onDeleteLedger = {},

            onLeaveLedger = {}

        )

    }

}


@Preview(showBackground = true, name = "V1 empty Shared")

@Composable

private fun LedgerSwitcherScreenV1EmptySharedPreview() {

    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = false) {

        LedgerSwitcherScreenV1(

            ledgers = listOf(

                LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())

            ),

            activeLedgerId = "p",

            syncEnabled = true,

            signedIn = true,

            currentUid = "u",

            onBack = {},

            onSelect = {},

            onCreateSharedLedger = {},

            onCreateTrip = {},

            onOpenDetails = {},

            onDeleteLedger = {},

            onLeaveLedger = {}

        )

    }

}


@Preview(showBackground = true, name = "V1 empty, only Personal")

@Composable

private fun LedgerSwitcherScreenV1EmptyTripsPreview() {

    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = false) {

        // Start with Trips tab selected by passing a trip as active, but only Personal exists

        LedgerSwitcherScreenV1(

            ledgers = listOf(

                LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())

            ),

            activeLedgerId = "p",

            syncEnabled = true,

            signedIn = true,

            currentUid = "u",

            onBack = {},

            onSelect = {},

            onCreateSharedLedger = {},

            onCreateTrip = {},

            onOpenDetails = {},

            onDeleteLedger = {},

            onLeaveLedger = {}

        )

    }

}


@Preview(showBackground = true, name = "V1 sync off empty")

@Composable

private fun LedgerSwitcherScreenV1SyncOffPreview() {

    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = false) {

        LedgerSwitcherScreenV1(

            ledgers = listOf(

                LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList())

            ),

            activeLedgerId = "p",

            syncEnabled = false,

            signedIn = true,

            currentUid = "u",

            onBack = {},

            onSelect = {},

            onCreateSharedLedger = {},

            onCreateTrip = {},

            onOpenDetails = {},

            onDeleteLedger = {},

            onLeaveLedger = {}

        )

    }

}


@Preview(showBackground = true, name = "V1 long names, many ledgers")

@Composable

private fun LedgerSwitcherScreenV1LongNamesPreview() {

    val manyLedgers = buildList {

        add(LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "u", emptyList()))

        repeat(15) { i ->

            add(

                LedgerInfo(

                    "s$i",

                    LedgerType.SHARED,

                    "Very Long Shared Ledger Name That Should Ellipsize $i",

                    "💼",

                    "",

                    if (i % 2 == 0) "u" else "v",

                    listOf(

                        Member(
                            "m1",
                            "u",
                            "you@example.com",
                            "Alex",
                            MemberRole.OWNER,
                            MemberStatus.ACTIVE
                        ),

                        Member(
                            "m2",
                            "v",
                            "other@example.com",
                            "Sam",
                            MemberRole.EDITOR,
                            MemberStatus.ACTIVE
                        )

                    )

                )

            )

        }

        repeat(15) { i ->

            add(

                LedgerInfo(

                    "t$i",

                    LedgerType.TRIP,

                    "Extremely Long Trip Name That Definitely Needs To Ellipsize $i",

                    "✈️",

                    "",

                    "u",

                    listOf(

                        Member(
                            "m1",
                            "u",
                            "you@example.com",
                            "Alex",
                            MemberRole.OWNER,
                            MemberStatus.ACTIVE
                        )

                    ),

                    startDate = "2027-03-12",

                    endDate = "2027-03-18",

                    currency = "USD"

                )

            )

        }

    }

    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = false) {

        LedgerSwitcherScreenV1(

            ledgers = manyLedgers,

            activeLedgerId = "p",

            syncEnabled = true,

            signedIn = true,

            currentUid = "u",

            onBack = {},

            onSelect = {},

            onCreateSharedLedger = {},

            onCreateTrip = {},

            onOpenDetails = {},

            onDeleteLedger = {},

            onLeaveLedger = {}

        )

    }

}


@Preview(showBackground = true, name = "V1 signed out")
@Composable
private fun LedgerSwitcherScreenV1SignedOutPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = false) {
        LedgerSwitcherScreenV1(
            ledgers = listOf(
                LedgerInfo("p", LedgerType.PERSONAL, "Personal", "👤", "", "", emptyList())
            ),
            activeLedgerId = "p",
            syncEnabled = false,
            signedIn = false,
            currentUid = "",
            onBack = {},
            onSelect = {},
            onCreateSharedLedger = {},
            onCreateTrip = {},
            onOpenDetails = {},
            onDeleteLedger = {},
            onLeaveLedger = {})
    }
}


@Preview(showBackground = true, name = "V1 empty Trips card, light")

@Composable

private fun TripsEmptyCardLightPreview() {

    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = false) {

        Surface(color = MaterialTheme.colorScheme.background) {

            Box(Modifier.padding(16.dp)) { TripsEmptyState() }

        }

    }

}


@Preview(

    showBackground = true, name = "V1 empty Trips card, dark",

    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES

)

@Composable

private fun TripsEmptyCardDarkPreview() {

    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = true) {

        Surface(color = MaterialTheme.colorScheme.background) {

            Box(Modifier.padding(16.dp)) { TripsEmptyState() }

        }

    }

}


@Preview(

    showBackground = true, name = "V1 empty Shared card, dark",

    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES

)

@Composable

private fun SharedEmptyCardDarkPreview() {

    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = true) {

        Surface(color = MaterialTheme.colorScheme.background) {

            Box(Modifier.padding(16.dp)) { SharedEmptyState() }

        }

    }

}

