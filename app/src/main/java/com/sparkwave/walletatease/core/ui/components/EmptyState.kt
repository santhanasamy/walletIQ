package com.sparkwave.walletatease.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme

/** How an [EmptyState] reads: a calm "nothing here yet", or a problem the user can retry. */
internal enum class EmptyStateTone { Neutral, Error }

/** How much room an [EmptyState] takes. */
internal enum class EmptyStateSize {
    /** Inside a card or dialog, next to other content. */
    Compact,
    /** The whole list is empty: sits in the middle of the remaining screen. */
    Page
}

/**
 * The one way Wallet@Ease says a list is empty or failed to load: an icon in a tinted circle,
 * a short title, an optional hint and an optional action.
 */
@Composable
internal fun EmptyState(
    glyph: AppGlyph,
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    size: EmptyStateSize = EmptyStateSize.Compact,
    tone: EmptyStateTone = EmptyStateTone.Neutral,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val page = size == EmptyStateSize.Page
    val circle = if (page) 76.dp else 52.dp
    val icon = if (page) 34.dp else 24.dp
    val (container, content) = when (tone) {
        EmptyStateTone.Neutral -> colors.primaryContainer to colors.onPrimaryContainer
        EmptyStateTone.Error -> colors.errorContainer to colors.onErrorContainer
    }
    // A scrolling page has no fixed height, so "middle of the screen" means a share of the window height.
    val pageHeight = (LocalConfiguration.current.screenHeightDp * 0.55f).dp
    Box(
        modifier
            .fillMaxWidth()
            .then(if (page) Modifier.heightIn(min = pageHeight) else Modifier)
            .padding(vertical = if (page) 32.dp else 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.widthIn(max = 320.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (page) 8.dp else 4.dp)
        ) {
            Surface(shape = CircleShape, color = container, contentColor = content, modifier = Modifier.size(circle)) {
                Box(contentAlignment = Alignment.Center) { AppIcon(glyph, Modifier.size(icon)) }
            }
            Spacer(Modifier.height(if (page) 8.dp else 4.dp))
            Text(
                title,
                modifier = Modifier.semantics { heading() },
                style = if (page) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                textAlign = TextAlign.Center
            )
            if (message != null) {
                Text(
                    message,
                    style = if (page) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(8.dp))
                if (tone == EmptyStateTone.Error) {
                    Button(onClick = onAction) { Text(actionLabel) }
                } else {
                    FilledTonalButton(onClick = onAction) { Text(actionLabel) }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 700, name = "Empty state - page")
@Composable
private fun EmptyStatePagePreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        EmptyState(
            glyph = AppGlyph.Repeat,
            title = stringResource(R.string.recurring_expense_empty),
            message = stringResource(R.string.recurring_expense_empty_hint),
            size = EmptyStateSize.Page,
            actionLabel = stringResource(R.string.ledger_add_recurring_expense),
            onAction = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Empty state - compact in card")
@Composable
private fun EmptyStateCompactPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        PanelCard {
            EmptyState(glyph = AppGlyph.History, title = stringResource(R.string.ledger_no_transactions), message = stringResource(R.string.ledger_no_transactions_hint))
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 700, name = "Empty state - error")
@Composable
private fun EmptyStateErrorPreview() {
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
        EmptyState(
            glyph = AppGlyph.Alerts,
            title = stringResource(R.string.ledger_error_load_title),
            message = stringResource(R.string.ledger_error_load_message),
            size = EmptyStateSize.Page,
            tone = EmptyStateTone.Error,
            actionLabel = stringResource(R.string.ledger_error_retry),
            onAction = {}
        )
    }
}
