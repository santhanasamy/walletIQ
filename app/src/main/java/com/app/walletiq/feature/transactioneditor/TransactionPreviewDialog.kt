package com.app.walletiq.feature.transactioneditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.app.walletiq.Entry
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.AppIcon
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.ui.signedMoney
import com.app.walletiq.dollars
import com.app.walletiq.feature.categories.components.CategoryMark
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
                            color = if (entry.income) colors.secondary else colors.onSurface
                        )
                        Text(
                            entry.category,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurfaceVariant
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
                        value = tripSplitSummary
                    )
                }

                // Trip split breakdown (if present)
                if (tripSplitDetails != null && tripSplitDetails.isNotEmpty()) {
                    tripSplitDetails.forEach { (memberName, amount) ->
                        Row(
                            Modifier.fillMaxWidth().padding(start = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                memberName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant
                            )
                            Text(
                                amount,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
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
private fun PreviewField(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

private val previewMonth: YearMonth = YearMonth.of(2026, 12)

@Preview(showBackground = true, widthDp = 390, name = "Transaction Preview Dialog")
@Composable
private fun TransactionPreviewDialogPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald) {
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
