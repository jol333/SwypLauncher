package com.joyal.swyplauncher.ui.components

import android.app.AlertDialog
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Process
import android.view.ContextThemeWrapper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocalMall
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.AppInfo
import com.joyal.swyplauncher.util.appDetailsIntent
import com.joyal.swyplauncher.util.isBitmapDark
import com.joyal.swyplauncher.util.isPlayStoreAvailable
import com.joyal.swyplauncher.util.openStorePage
import com.joyal.swyplauncher.util.uninstallIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Long-press menu of an app: its own shortcuts, what can be set up for it here, and the usual
 * app actions. See [GenieContextMenu] for the layout.
 */
@Composable
fun AppContextMenu(
    app: AppInfo,
    onDismiss: () -> Unit,
    onHide: () -> Unit = {},
    onUnhide: () -> Unit = {},
    showHideOption: Boolean = true,
    onAddShortcut: (() -> Unit)? = null,
    // Null outside handwriting mode, the only place a gesture can be drawn
    onAddGesture: (() -> Unit)? = null,
    // Null when no icon pack is installed: the option is then left out altogether
    onChangeIcon: (() -> Unit)? = null,
    cornerRadiusPercent: Float = 0.85f
) {
    val context = LocalContext.current
    val genie = rememberGenieMenuAnimation(onDismiss)

    val shortcuts by produceState<List<MenuShortcut>?>(null, app.packageName) {
        value = withContext(Dispatchers.IO) { loadShortcuts(context, app.packageName) }
    }
    val storeAction = rememberStoreAction(app.packageName, genie)

    val actions = buildList {
        if (onAddShortcut != null) {
            add(ContextMenuAction(stringResource(R.string.action_magic_word), Icons.AutoMirrored.Outlined.Label) {
                onAddShortcut()
                genie.dismiss()
            })
        }
        if (onAddGesture != null) {
            add(ContextMenuAction(stringResource(R.string.action_gesture), Icons.Outlined.Gesture) {
                onAddGesture()
                genie.dismiss()
            })
        }
        // Pick another icon for this app from an installed icon pack
        if (onChangeIcon != null) {
            add(ContextMenuAction(stringResource(R.string.change_icon), Icons.Outlined.Category) {
                onChangeIcon()
                genie.dismiss()
            })
        }
        storeAction?.let(::add)
    }

    // Read here for the uninstall action's AlertDialog, which can't use stringResource
    val cannotUninstallTitle = stringResource(R.string.cannot_uninstall)
    val cannotUninstallMessage = stringResource(R.string.cannot_uninstall_message)
    val hideLabel = stringResource(R.string.hide)
    val cancelLabel = stringResource(R.string.cancel)
    val iconActions = listOf(
        appInfoAction(app.packageName, genie),
        ContextMenuAction(
            label = stringResource(if (showHideOption) R.string.hide_app else R.string.unhide_app),
            icon = if (showHideOption) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility
        ) {
            if (showHideOption) onHide() else onUnhide()
            genie.dismiss()
        },
        ContextMenuAction(
            label = stringResource(R.string.uninstall),
            icon = Icons.Outlined.Delete,
            isDestructive = true
        ) {
            runCatching {
                val isSystemApp = isSystemApp(context, app.packageName)
                when {
                    isSystemApp && !showHideOption -> {
                        context.startActivity(appDetailsIntent(app.packageName))
                        genie.dismiss()
                    }
                    isSystemApp -> {
                        AlertDialog.Builder(ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault_Dialog_Alert))
                            .setTitle(cannotUninstallTitle)
                            .setMessage(cannotUninstallMessage)
                            .setPositiveButton(hideLabel) { dialog, _ ->
                                onHide()
                                dialog.dismiss()
                                genie.dismiss()
                            }
                            .setNegativeButton(cancelLabel) { dialog, _ ->
                                dialog.dismiss()
                                genie.dismiss()
                            }
                            .show()
                    }
                    else -> {
                        context.startActivity(uninstallIntent(app.packageName))
                        genie.dismiss()
                    }
                }
            }.onFailure { genie.dismiss() }
        }
    )

    val loaded = shortcuts
    GenieContextMenu(
        genie = genie,
        actions = actions,
        iconActions = iconActions,
        ready = loaded != null && storeAction != null,
        shortcuts = if (loaded.isNullOrEmpty()) null else {
            {
                var showAll by remember { mutableStateOf(false) }
                val shown = if (showAll || loaded.size <= COLLAPSED_SHORTCUTS + 1) loaded
                else loaded.take(COLLAPSED_SHORTCUTS)
                shown.forEach { shortcut ->
                    ShortcutRow(shortcut, cornerRadiusPercent) {
                        runCatching {
                            context.getSystemService(LauncherApps::class.java).startShortcut(
                                app.packageName, shortcut.id, null, null, Process.myUserHandle()
                            )
                        }
                        genie.dismiss()
                    }
                }
                if (shown.size < loaded.size) {
                    MoreShortcutsRow(loaded.size - shown.size) { showAll = true }
                }
            }
        }
    )
}

/** The "App info" action, the same for an app and an app shortcut's parent app. */
@Composable
internal fun appInfoAction(packageName: String, genie: GenieMenuAnimation): ContextMenuAction {
    val context = LocalContext.current
    return ContextMenuAction(stringResource(R.string.app_info), Icons.Outlined.Info) {
        runCatching { context.startActivity(appDetailsIntent(packageName)) }
        genie.dismiss()
    }
}

/**
 * Opens the app's store page: "Play Store" where that is installed, a generic
 * app store otherwise. Null until it is known which (checked off the main thread).
 */
@Composable
internal fun rememberStoreAction(packageName: String, genie: GenieMenuAnimation): ContextMenuAction? {
    val context = LocalContext.current
    val hasPlayStore by produceState<Boolean?>(null) {
        value = withContext(Dispatchers.IO) { context.isPlayStoreAvailable() }
    }
    val inPlayStore = hasPlayStore ?: return null
    return ContextMenuAction(
        label = stringResource(if (inPlayStore) R.string.play_store else R.string.app_store),
        icon = if (inPlayStore) ImageVector.vectorResource(R.drawable.ic_play_store_line)
        else Icons.Outlined.LocalMall
    ) {
        context.openStorePage(packageName, inPlayStore)
        genie.dismiss()
    }
}

internal fun isSystemApp(context: Context, packageName: String): Boolean =
    (context.packageManager.getApplicationInfo(packageName, 0).flags and ApplicationInfo.FLAG_SYSTEM) != 0

private class MenuShortcut(
    val id: String,
    val label: String,
    val icon: ImageBitmap?,
    val isIconDark: Boolean
)

/** Shortcut rows shown before "more" is tapped. */
private const val COLLAPSED_SHORTCUTS = 5
private const val MAX_SHORTCUTS = 12

/**
 * The app's shortcuts with their icons: dynamic ones first, then those declared in its manifest,
 * then pinned ones. When there are more than [MAX_SHORTCUTS], dynamic ones give way. Empty without
 * the assistant role, which grants access to them. Blocks (IPC, decoding).
 */
private fun loadShortcuts(context: Context, packageName: String): List<MenuShortcut> = runCatching {
    val launcherApps = context.getSystemService(LauncherApps::class.java)
    val query = LauncherApps.ShortcutQuery()
        .setPackage(packageName)
        .setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
        )
    val (dynamic, others) = launcherApps.getShortcuts(query, Process.myUserHandle()).orEmpty()
        .partition { it.isDynamic }
    val ordered = dynamic.sortedBy { it.rank }.take((MAX_SHORTCUTS - others.size).coerceAtLeast(0)) +
        others.sortedByDescending { it.isDeclaredInManifest }
    ordered.map { it.toMenuShortcut(launcherApps) }
}.getOrDefault(emptyList())

private fun ShortcutInfo.toMenuShortcut(launcherApps: LauncherApps): MenuShortcut {
    val bitmap = runCatching { launcherApps.getShortcutIconDrawable(this, 0)?.toBitmap() }.getOrNull()
    return MenuShortcut(
        id = id,
        label = shortLabel?.toString().orEmpty(),
        icon = bitmap?.asImageBitmap(),
        isIconDark = bitmap != null && isBitmapDark(bitmap)
    )
}

private val ShortcutIconSize = 30.dp

@Composable
private fun ShortcutRow(shortcut: MenuShortcut, cornerRadiusPercent: Float, onClick: () -> Unit) {
    MenuRow(onClick) {
        // Dark icons get a white backing
        ShortcutIconGlyph(
            bitmap = shortcut.icon,
            isDark = shortcut.isIconDark,
            contentDescription = null,
            shape = RoundedCornerShape(ShortcutIconSize / 2 * cornerRadiusPercent),
            size = ShortcutIconSize,
            darkInsetSize = 24.dp
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = shortcut.label,
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MoreShortcutsRow(count: Int, onClick: () -> Unit) {
    val color = Color.White.copy(alpha = 0.7f)
    MenuRow(onClick) {
        Icon(
            Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(ShortcutIconSize).padding(4.dp)
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = pluralStringResource(R.plurals.more_shortcuts, count, count),
            style = MaterialTheme.typography.bodyLarge,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MenuRow(onClick: () -> Unit, content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) { content() }
}
