package com.joyal.swyplauncher.ui.targets

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.ui.components.ContextMenuAction
import com.joyal.swyplauncher.ui.components.GenieContextMenu
import com.joyal.swyplauncher.ui.components.contextMenuIcon
import com.joyal.swyplauncher.ui.components.rememberGenieMenuAnimation
import com.joyal.swyplauncher.ui.model.TriggerTarget
import com.joyal.swyplauncher.ui.theme.BentoColors
import com.joyal.swyplauncher.util.copyToClipboard

/**
 * A link, settings screen, contact or file in the assistant's results. Same size as an app or app
 * shortcut cell, so they line up in one grid.
 */
@Composable
fun TargetResultItem(
    item: TriggerTarget,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadiusPercent: Float = 0.85f,
    showContextMenu: Boolean = false,
    onDismissMenu: () -> Unit = {}
) {
    val hasProblem = rememberTargetProblem(item.target) != null
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.width(72.dp).combinedClickable(onClick = onClick, onLongClick = onLongClick),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TargetIcon(
                target = item.target,
                size = 56.dp,
                cornerRadiusPercent = cornerRadiusPercent,
                hasProblem = hasProblem,
                modifier = Modifier.contextMenuIcon(showContextMenu, 28.dp * cornerRadiusPercent)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = targetTitle(item.target),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(72.dp)
            )
            Text(
                text = if (hasProblem) stringResource(R.string.needs_a_fix) else targetSubtitle(item.target),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                color = if (hasProblem) BentoColors.Attention else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(72.dp)
            )
        }
        if (showContextMenu) TargetContextMenu(item, onDismissMenu)
    }
}

@Composable
private fun TargetContextMenu(item: TriggerTarget, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val openEditor = LocalTriggerEditor.current
    val genie = rememberGenieMenuAnimation(onDismiss)
    GenieContextMenu(
        genie = genie,
        actions = listOfNotNull(
            openEditor?.let {
                ContextMenuAction(stringResource(R.string.edit), Icons.Outlined.Edit) {
                    it(item.trigger, null)
                    genie.dismiss()
                }
            },
            (item.target as? LaunchTarget.Link)?.let { link ->
                ContextMenuAction(stringResource(R.string.copy_link), Icons.Outlined.ContentCopy) {
                    context.copyToClipboard(link.uri, link.name)
                    genie.dismiss()
                }
            }
        ),
        iconActions = emptyList()
    )
}
