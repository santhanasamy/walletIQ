package com.sparkwave.walletatease.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.dollars
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun ledgerContentPadding(insets: PaddingValues, topSpacing: Dp = 0.dp, bottomSpacing: Dp = 96.dp): PaddingValues {
    val direction = LocalLayoutDirection.current
    return PaddingValues(
        start = insets.calculateStartPadding(direction) + 20.dp,
        top = insets.calculateTopPadding() + topSpacing,
        end = insets.calculateEndPadding(direction) + 20.dp,
        bottom = insets.calculateBottomPadding() + bottomSpacing
    )
}

@Composable
internal fun ScreenContent(insets: PaddingValues, bottomSpacing: Dp = 96.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ledgerContentPadding(insets, bottomSpacing = bottomSpacing)),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content
    )
}

internal val PanelCardPadding = 16.dp

/** Widens the element past its parent's horizontal padding, e.g. a full-width divider inside [PanelCard]. */
internal fun Modifier.bleed(start: Dp = 0.dp, end: Dp = 0.dp): Modifier = this.layout { measurable, constraints ->
    // Guard against unbounded width
    if (!constraints.hasBoundedWidth) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) {
            placeable.placeRelative(0, 0)
        }
    }

    val startPx = start.roundToPx()
    val endPx = end.roundToPx()
    val newMaxWidth = constraints.maxWidth + startPx + endPx
    val childConstraints = constraints.copy(minWidth = newMaxWidth, maxWidth = newMaxWidth)
    val placeable = measurable.measure(childConstraints)
    layout(constraints.maxWidth, placeable.height) {
        placeable.placeRelative(-startPx, 0)
    }
}

@Composable
internal fun PanelCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(Modifier.padding(PanelCardPadding), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
internal fun SectionTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleLarge)
}

/** Heading for a top action bar; same title style as [SectionTitle], kept to one line. */
@Composable
internal fun TopBarTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun MonthSwitcher(month: YearMonth, onMonthChange: (YearMonth) -> Unit, trailing: (@Composable () -> Unit)? = null) {
    val formatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(month.format(formatter), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        IconButton(onClick = { onMonthChange(month.minusMonths(1)) }) {
            AppIcon(AppGlyph.Previous, description = stringResource(R.string.desc_previous_month))
        }
        IconButton(onClick = { onMonthChange(month.plusMonths(1)) }, enabled = month < YearMonth.now()) {
            AppIcon(AppGlyph.Next, description = stringResource(R.string.desc_next_month))
        }
        trailing?.invoke()
    }
}

/**
 * Caps app content at R.dimen.content_max_width and centers it, so tablets and landscape
 * windows get background-colored gutters instead of edge-to-edge stretched layouts.
 * Windows narrower than the cap (phones in portrait) are unchanged. Used once at the
 * root (MainActivity) and inside each full-screen Dialog window, which the root can't reach.
 */
@Composable
internal fun ContentWidthLimit(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(Modifier.widthIn(max = dimensionResource(R.dimen.content_max_width)).fillMaxSize()) {
            content()
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Ledger panel")
@Composable
private fun PanelCardPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Box(Modifier.padding(16.dp)) {
            PanelCard {
                SectionTitle(stringResource(R.string.ledger_recent_transactions))
                Text("Groceries  " + dollars(12580), style = MaterialTheme.typography.bodyMedium)
                Text("Dining  " + dollars(3875), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Month switcher")
@Composable
private fun MonthSwitcherPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Box(Modifier.padding(16.dp)) {
            MonthSwitcher(YearMonth.now().minusMonths(1), {})
        }
    }
}

@Preview(showBackground = true, widthDp = 1280, heightDp = 800, name = "Content width limit · tablet landscape")
@Composable
private fun ContentWidthLimitPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        ContentWidthLimit {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle(stringResource(R.string.ledger_recent_transactions))
                PanelCard { Text("Groceries  " + dollars(12580), style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}
