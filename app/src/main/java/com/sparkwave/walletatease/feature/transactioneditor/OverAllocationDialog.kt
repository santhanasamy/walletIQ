package com.sparkwave.walletatease.feature.transactioneditor

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.dollars

/**
 * Warning dialog shown when a budget change creates or increases over-allocation.
 *
 * @param warning The over-allocation details
 * @param onSaveAnyway Called when user confirms to save despite over-allocation
 * @param onCancel Called when user cancels, returning to the budget dialog
 */
@Composable
internal fun OverAllocationDialog(
    warning: OverAllocationWarning,
    onSaveAnyway: () -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.plan_overallocation_title)) },
        text = {
            Text(
                stringResource(
                    R.string.plan_overallocation_message,
                    warning.parentCategory,
                    dollars(warning.overBy),
                    dollars(warning.allocated),
                    dollars(warning.parentBudget)
                )
            )
        },
        confirmButton = {
            TextButton(onClick = onSaveAnyway) {
                Text(stringResource(R.string.plan_overallocation_save_anyway))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.plan_overallocation_cancel))
            }
        }
    )
}
