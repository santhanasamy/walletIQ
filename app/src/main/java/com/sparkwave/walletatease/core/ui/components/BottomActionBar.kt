package com.sparkwave.walletatease.core.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme

/** One button in a [BottomActionBar]. */
internal data class BottomAction(
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val tag: String? = null
)

/**
 * The app's bottom Save / Cancel bar, matching the category editor: a full-width
 * elevated surface docked at the bottom, above the navigation bar and the keyboard.
 * Put it in a Scaffold `bottomBar` slot (the Scaffold then pads the content above it).
 *
 * Order, left to right: [cancel] (outlined), [secondary] (outlined), [primary] (filled).
 */
@Composable
internal fun BottomActionBar(
    primary: BottomAction,
    modifier: Modifier = Modifier,
    secondary: BottomAction? = null,
    cancel: BottomAction? = null,
    // Match the screen's content inset so the buttons line up with the fields above
    horizontalPadding: Dp = 24.dp
) {
    Surface(
        modifier = modifier.fillMaxWidth().testTag("bottom-action-bar"),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 8.dp
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = horizontalPadding, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            cancel?.let { action ->
                OutlinedButton(
                    onClick = action.onClick,
                    enabled = action.enabled,
                    modifier = Modifier.weight(1f).tagged(action.tag)
                ) { ActionLabel(action.label) }
            }
            secondary?.let { action ->
                OutlinedButton(
                    onClick = action.onClick,
                    enabled = action.enabled,
                    modifier = Modifier.weight(1f).tagged(action.tag)
                ) { ActionLabel(action.label) }
            }
            Button(
                onClick = primary.onClick,
                enabled = primary.enabled,
                modifier = Modifier.weight(1f).tagged(primary.tag)
            ) { ActionLabel(primary.label) }
        }
    }
}

@Composable
private fun ActionLabel(label: String) {
    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
}

private fun Modifier.tagged(tag: String?): Modifier = if (tag == null) this else testTag(tag)

@Preview(showBackground = true, widthDp = 390, name = "Bottom actions (light)")
@Composable
private fun BottomActionBarPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Column {
            BottomActionBar(
                primary = BottomAction("Save", {}),
                secondary = BottomAction("Add another", {}),
                cancel = BottomAction("Cancel", {})
            )
            BottomActionBar(primary = BottomAction("Save", {}), cancel = BottomAction("Cancel", {}))
        }
    }
}

@Preview(showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Bottom actions (dark)")
@Composable
private fun BottomActionBarDarkPreview() {
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
        BottomActionBar(
            primary = BottomAction("Save", {}),
            secondary = BottomAction("Add another", {}),
            cancel = BottomAction("Cancel", {})
        )
    }
}
