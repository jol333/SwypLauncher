package com.joyal.swyplauncher.ui.components

import androidx.annotation.StringRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joyal.swyplauncher.R

/** Asks for usage access: by default to sort by usage, or in the words of the place that needs it. */
@Composable
fun UsageAccessDialog(
    onDismiss: () -> Unit,
    onGrantPermission: () -> Unit,
    @StringRes title: Int = R.string.usage_access_required,
    @StringRes message: Int = R.string.usage_access_message,
    @StringRes grantLabel: Int = R.string.grant_permission,
    @StringRes dismissLabel: Int = R.string.cancel
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(message)) },
        confirmButton = {
            TextButton(onClick = onGrantPermission) { Text(stringResource(grantLabel)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(dismissLabel)) }
        }
    )
}
