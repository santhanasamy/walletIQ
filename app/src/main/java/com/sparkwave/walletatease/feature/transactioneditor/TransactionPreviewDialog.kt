package com.sparkwave.walletatease.feature.transactioneditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.Entry
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.clip
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.ui.signedMoney
import com.sparkwave.walletatease.dollars
import com.sparkwave.walletatease.feature.categories.components.CategoryMark
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun TransactionPreviewDialog(
    entry: Entry,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    tripSplitSummary: String? = null,
    tripSplitDetails: List<Pair<String, String>>? = null
) {
    val colors = MaterialTheme.colorScheme
    val date = LocalDate.parse(entry.date).format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.getDefault()))
    val amount = signedMoney(entry.cents, entry.income)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Box(Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.preview_transaction_details),
                    Modifier.align(Alignment.CenterStart)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    AppIcon(AppGlyph.Close, description = stringResource(R.string.common_close))
                }
            }
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Category mark and amount
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CategoryMark(entry.category, Modifier.size(48.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            amount,
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (entry.income) colors.secondary else colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            entry.category,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider()

                // Type
                PreviewField(
                    label = stringResource(R.string.preview_type),
                    value = stringResource(if (entry.income) R.string.preview_type_income else R.string.preview_type_expense)
                )

                // Date
                PreviewField(
                    label = stringResource(R.string.preview_date),
                    value = date
                )

                // Description (if present)
                if (entry.description.isNotBlank()) {
                    PreviewField(
                        label = stringResource(R.string.preview_description),
                        value = entry.description
                    )
                }

                // Note (if present)
                if (entry.note.isNotBlank()) {
                    PreviewField(
                        label = stringResource(R.string.preview_note),
                        value = entry.note
                    )
                }

                // Trip split summary (if present)
                if (tripSplitSummary != null) {
                    HorizontalDivider()
                    PreviewField(
                        label = stringResource(R.string.editor_trip_split),
                        value = tripSplitSummary,
                        maxLines = integerResource(R.integer.limit_lines_summary)
                    )
                }

                // Trip split breakdown (if present)
                if (tripSplitDetails != null && tripSplitDetails.isNotEmpty()) {
                    SplitTable(tripSplitDetails)
                }
            }
        },
        confirmButton = {
            if (onEdit != null) {
                TextButton(onClick = { onDismiss(); onEdit() }) {
                    Text(stringResource(R.string.common_edit))
                }
            }
        },
        dismissButton = {
            if (onDelete != null) {
                TextButton(onClick = { onDismiss(); onDelete() }) {
                    Text(stringResource(R.string.common_delete), color = colors.error)
                }
            }
        }
    )
}

@Composable
private fun PreviewField(label: String, value: String, maxLines: Int = integerResource(R.integer.limit_lines_note)) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Tabular figures so amounts in a column line up digit for digit. */
private const val TabularNumbers = "tnum"

/**
 * Member | Share table for a trip split. The name column takes the free width and is
 * clipped to R.integer.limit_display_name (phone/tablet) on one line; the share column is right-aligned and never wraps.
 */
@Composable
private fun SplitTable(rows: List<Pair<String, String>>) {
    val colors = MaterialTheme.colorScheme
    val nameLimit = integerResource(R.integer.limit_display_name)
    val header = MaterialTheme.typography.labelMedium
    val body = MaterialTheme.typography.bodyMedium
    Column(Modifier.fillMaxWidth().testTag("split-table")) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.preview_split_member),
                Modifier.weight(1f),
                style = header,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(R.string.preview_split_share),
                style = header,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1
            )
        }
        HorizontalDivider(color = colors.outlineVariant)
        rows.forEachIndexed { index, (memberName, amount) ->
            if (index > 0) HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.5f))
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("split-row-$index"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    memberName.clip(nameLimit),
                    Modifier.weight(1f),
                    style = body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    amount,
                    style = body.copy(fontFeatureSettings = TabularNumbers),
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

private val previewMonth: YearMonth = YearMonth.of(2026, 12)

@Preview(showBackground = true, widthDp = 390, name = "Transaction Preview Dialog")
@Composable
private fun TransactionPreviewDialogPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        TransactionPreviewDialog(
            entry = Entry(
                "00000000-0000-0000-0000-000000000001",
                12580,
                "Groceries",
                "Weekly shop at the market",
                previewMonth.atDay(8).toString(),
                false,
                "Supermarket"
            ),
            onEdit = {},
            onDelete = {},
            onDismiss = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, name = "Transaction Preview Dialog · trip split, long names")
@Composable
private fun TransactionPreviewDialogTripPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        TransactionPreviewDialog(
            entry = Entry(
                "00000000-0000-0000-0000-000000000002",
                1234567,
                "Eat Out › Other",
                "",
                previewMonth.atDay(26).toString(),
                false,
                "Panda Express"
            ),
            onEdit = {},
            onDelete = {},
            onDismiss = {},
            tripSplitSummary = "Paid by Alexandria Montgomery-Wellington · Exact · 3 people",
            tripSplitDetails = listOf(
                "You" to "$ 4,115.23",
                "Alexandria Montgomery-Wellington" to "$ 4,115.22",
                "very.long.email.address@example-company.com" to "$ 4,115.22"
            )
        )
    }
}
