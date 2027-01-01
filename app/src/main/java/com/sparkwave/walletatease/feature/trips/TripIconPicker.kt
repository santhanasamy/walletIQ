package com.sparkwave.walletatease.feature.trips

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import java.text.BreakIterator
import java.util.Locale

/**
 * Curated travel emoji for trip icon selection.
 */
private val TRAVEL_EMOJI = listOf(
    "✈️", "🏖️", "🏔️", "🚗", "🏕️",
    "🚆", "🚢", "🗺️", "🏙️", "🎒",
    "🍽️", "🎉", "🌴", "🏝️", "⛰️",
    "🚁", "🛳️", "🌍", "🗼", "🎭",
    "🏰", "🗽", "🎡", "🎢", "⛷️",
    "🏄", "🤿", "🚴", "🥾", "🧳",
    "🏨", "🛫", "🚌", "🚙", "🛶",
    "🌋", "🏜️", "🌅", "🌃", "❄️",
    "🍷", "🍜", "🎵", "📸", "🕌",
    "⛩️", "🎿", "🐘", "🦁", "🐠"
)

/** A random travel emoji, used as the starting icon for a new trip. */
internal fun randomTripEmoji(): String = TRAVEL_EMOJI.random()

/**
 * Curated emoji for shared ledger icon selection.
 */
private val LEDGER_EMOJI = listOf(
    "🏠", "👪", "💑", "💼", "🎉",
    "🛒", "🍽️", "🚗", "🎓", "🐾",
    "💰", "🏦", "📒", "🎁", "🏥",
    "🏋️", "🎮", "🌱", "🛠️", "⭐",
    "🏡", "🏢", "👨‍👩‍👧", "👫", "🧑‍🤝‍🧑",
    "🍳", "🥗", "☕", "🍕", "🧺",
    "🚙", "⛽", "🚲", "✈️", "🏖️",
    "💳", "💵", "🪙", "📈", "🧾",
    "👶", "🧸", "📚", "🎨", "⚽",
    "🐶", "🐱", "💡", "🔑", "❤️"
)

/** A random household emoji, used as the starting icon for a new shared ledger. */
internal fun randomLedgerEmoji(): String = LEDGER_EMOJI.random()

/**
 * Shared ledger icon picker: same avatar + emoji grid as [TripIconPicker], with a household emoji set.
 */
@Composable
internal fun LedgerIconPicker(
    ledgerName: String,
    emoji: String,
    onEmojiChange: (String) -> Unit
) {
    IconPicker(
        name = ledgerName,
        emoji = emoji,
        options = LEDGER_EMOJI,
        pickLabel = stringResource(R.string.ledger_icon_pick),
        dialogTitle = stringResource(R.string.ledger_icon_picker_title),
        onEmojiChange = onEmojiChange
    )
}

/**
 * Derives a default trip icon from the trip name.
 * Takes the first grapheme cluster (handles emoji correctly).
 * - If it's a letter or digit, uppercase it.
 * - If it's an emoji, use it.
 * - If name is blank, default to "T".
 *
 * @param name Trip name
 * @return Default icon string (single grapheme or "T")
 */
internal fun tripDefaultIcon(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return "T"

    val iterator = BreakIterator.getCharacterInstance(Locale.getDefault())
    iterator.setText(trimmed)
    val end = iterator.next()
    if (end == BreakIterator.DONE) return "T"

    val firstGrapheme = trimmed.substring(0, end)

    // If it's a single letter or digit, uppercase it
    if (firstGrapheme.length == 1) {
        val char = firstGrapheme[0]
        if (char.isLetterOrDigit()) {
            return firstGrapheme.uppercase(Locale.getDefault())
        }
    }

    // Otherwise (emoji or other), use it as-is
    return firstGrapheme
}

/**
 * Trip icon picker: displays current emoji/letter avatar, opens picker dialog on tap.
 * When no emoji is selected (blank), shows the derived icon from trip name.
 *
 * @param tripName Current trip name, used to derive the default icon
 * @param emoji Current emoji value (blank = auto-derive from name, or explicit emoji/letter)
 * @param onEmojiChange Callback when user selects an emoji or clears to auto (blank)
 */
@Composable
internal fun TripIconPicker(
    tripName: String,
    emoji: String,
    onEmojiChange: (String) -> Unit
) {
    IconPicker(
        name = tripName,
        emoji = emoji,
        options = TRAVEL_EMOJI,
        pickLabel = stringResource(R.string.trip_icon_pick),
        dialogTitle = stringResource(R.string.trip_icon_picker_title),
        onEmojiChange = onEmojiChange
    )
}

@Composable
private fun IconPicker(
    name: String,
    emoji: String,
    options: List<String>,
    pickLabel: String,
    dialogTitle: String,
    onEmojiChange: (String) -> Unit
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val displayIcon = emoji.ifBlank { tripDefaultIcon(name) }

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(R.string.trip_icon_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(
            Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .clickable(
                    role = Role.Button,
                    onClickLabel = pickLabel
                ) { showPicker = true },
            contentAlignment = Alignment.Center
        ) {
            Text(
                displayIcon,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                textAlign = TextAlign.Center
            )
        }
    }

    if (showPicker) {
        TripIconPickerDialog(
            currentIcon = displayIcon,
            defaultIcon = tripDefaultIcon(name),
            options = options,
            title = dialogTitle,
            isAutoMode = emoji.isBlank(),
            onDismiss = { showPicker = false },
            onSelect = { selected ->
                onEmojiChange(selected)
                showPicker = false
            }
        )
    }
}

/**
 * Dialog showing emoji grid + "Use derived icon" option.
 *
 * @param currentIcon Currently displayed icon (after derivation if auto)
 * @param defaultIcon The derived icon from trip name
 * @param isAutoMode True if emoji is blank (auto-derive mode)
 * @param onDismiss Callback to dismiss dialog
 * @param onSelect Callback with selected emoji, or blank string for auto mode
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TripIconPickerDialog(
    currentIcon: String,
    defaultIcon: String,
    options: List<String>,
    title: String,
    isAutoMode: Boolean,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 5
                ) {
                    options.forEach { emoji ->
                        EmojiOption(
                            emoji = emoji,
                            selected = emoji == currentIcon && !isAutoMode,
                            onClick = { onSelect(emoji) }
                        )
                    }
                }

                Surface(
                    onClick = { onSelect("") },  // Blank = auto mode
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = if (isAutoMode) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                defaultIcon,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Text(
                            stringResource(R.string.trip_icon_use_letter),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.trip_icon_picker_close))
            }
        }
    )
}

@Composable
private fun EmojiOption(
    emoji: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            emoji,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Trip icon picker")
@Composable
private fun TripIconPickerPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Box(Modifier.padding(24.dp)) {
            TripIconPicker(
                tripName = "Summer Vacation",
                emoji = "",
                onEmojiChange = {}
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Trip icon picker with emoji")
@Composable
private fun TripIconPickerWithEmojiPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Box(Modifier.padding(24.dp)) {
            TripIconPicker(
                tripName = "Summer Vacation",
                emoji = "🏖️",
                onEmojiChange = {}
            )
        }
    }
}
