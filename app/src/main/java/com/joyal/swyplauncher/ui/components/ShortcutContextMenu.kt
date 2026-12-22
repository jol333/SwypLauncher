package com.joyal.swyplauncher.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.ShortcutSearchItem
import com.joyal.swyplauncher.util.appDetailsIntent
import com.joyal.swyplauncher.util.uninstallIntent

/**
 * Long-press menu for an app-shortcut search result: the same menu as [AppContextMenu], with
 * shortcut-specific actions: a search magic word and hiding for the shortcut, and app info /
 * store / uninstall for its parent app. None of these touch the shortcut binder, so the menu
 * works even without the assistant role.
 */
@Composable
fun ShortcutContextMenu(
    shortcut: ShortcutSearchItem,
    onDismiss: () -> Unit,
    onHide: () -> Unit,
    onSaveAlias: (String) -> Unit,
    onUnhide: () -> Unit = {},
    showHideOption: Boolean = true
) {
    val context = LocalContext.current

    var showAliasDialog by remember { mutableStateOf(false) }

    val genie = rememberGenieMenuAnimation(onDismiss)

    val storeAction = rememberStoreAction(shortcut.packageName, genie)

    GenieContextMenu(
        genie = genie,
        actions = listOfNotNull(
            // A search magic word for this app shortcut
            ContextMenuAction(
                stringResource(R.string.action_magic_word),
                Icons.AutoMirrored.Outlined.Label
            ) { showAliasDialog = true },
            storeAction
        ),
        iconActions = listOf(
            appInfoAction(shortcut.packageName, genie),
            ContextMenuAction(
                label = stringResource(if (showHideOption) R.string.hide_shortcut else R.string.unhide_shortcut),
                icon = if (showHideOption) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility
            ) {
                if (showHideOption) onHide() else onUnhide()
                genie.dismiss()
            },
            // The parent app (a system app can't be uninstalled: its details open instead)
            ContextMenuAction(
                label = stringResource(R.string.uninstall),
                icon = Icons.Outlined.Delete,
                isDestructive = true
            ) {
                runCatching {
                    context.startActivity(
                        if (isSystemApp(context, shortcut.packageName)) appDetailsIntent(shortcut.packageName)
                        else uninstallIntent(shortcut.packageName)
                    )
                }
                genie.dismiss()
            }
        ),
        ready = storeAction != null
    )

    if (showAliasDialog) {
        var word by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAliasDialog = false },
            title = { Text(stringResource(R.string.set_a_shortcut)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.shortcut_alias_hint, shortcut.label),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = word,
                        onValueChange = { word = it },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.magic_word_placeholder)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = word.trim().isNotEmpty(),
                    onClick = {
                        onSaveAlias(word.trim())
                        showAliasDialog = false
                        genie.dismiss()
                    }
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showAliasDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
