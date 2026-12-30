package com.joyal.swyplauncher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SortByAlpha
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.UsageAccessPermissionDialog
import com.joyal.swyplauncher.domain.repository.AppSortOrder
import com.joyal.swyplauncher.util.UsageStatsHelper

/**
 * The "All Apps" row between the first row of apps and the full list. Deliberately quiet: a dim
 * all-caps title on the left (no count: the apps of the first row aren't repeated below it), two
 * small actions on the right — select (multi-select mode) and sort (the same choices as the
 * settings' "Sort apps by", applied right away).
 *
 * @param onSortOrderChange null hides the sort action (callers that can't re-sort)
 */
@Composable
fun AllAppsHeaderRow(
    sortOrder: AppSortOrder,
    onSortOrderChange: ((AppSortOrder) -> Unit)?,
    selection: AppSelectionState?,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    Row(
        // 40dp tall (the actions' touch targets): close to the divider it replaces, given the
        // grid's spacing above and below
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.all_apps).uppercase(LocalLocale.current.platformLocale),
            style = MaterialTheme.typography.labelLarge,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            // Caps read better with some tracking
            letterSpacing = 1.2.sp,
            color = Color.White.copy(alpha = 0.7f)
        )
        Spacer(Modifier.weight(1f))

        if (selection != null) {
            val active = selection.isActive
            val selectLabel = stringResource(
                if (active) R.string.done_selecting else R.string.select_apps
            )
            HeaderAction(
                icon = Icons.Outlined.Checklist,
                contentDescription = selectLabel,
                active = active,
                onClick = {
                    haptics.performHapticFeedback(
                        if (active) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn
                    )
                    if (active) selection.exit() else selection.start()
                }
            )
        }

        if (onSortOrderChange != null) {
            SortAction(sortOrder = sortOrder, onSortOrderChange = onSortOrderChange)
        }
    }
}

/** A small round icon action: quiet by default, tinted with the accent while [active]. */
@Composable
private fun HeaderAction(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            // 40dp touch target around a 34dp visual
            .size(40.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
            .padding(3.dp)
            .background(if (active) accent.copy(alpha = 0.18f) else Color.Transparent, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) accent else Color.White.copy(alpha = 0.55f),
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun SortAction(
    sortOrder: AppSortOrder,
    onSortOrderChange: (AppSortOrder) -> Unit
) {
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }
    var showUsagePrompt by remember { mutableStateOf(false) }

    // The popup anchors to this box: it opens just above the sort button
    Box {
        HeaderAction(
            icon = Icons.AutoMirrored.Outlined.Sort,
            contentDescription = stringResource(R.string.app_sort_order),
            active = showMenu,
            onClick = { showMenu = true },
            modifier = Modifier.contextMenuIcon(showMenu, 20.dp)
        )
        if (showMenu) {
            SortMenu(
                current = sortOrder,
                onSelect = { order ->
                    // Usage sort needs usage access: until it is granted the order stays as it
                    // is, as in settings
                    if (order == AppSortOrder.USAGE &&
                        !UsageStatsHelper.hasUsageStatsPermission(context)
                    ) {
                        showUsagePrompt = true
                    } else if (order != sortOrder) {
                        onSortOrderChange(order)
                    }
                },
                onDismiss = { showMenu = false }
            )
        }
    }

    if (showUsagePrompt) {
        UsageAccessPermissionDialog(
            onDismiss = { showUsagePrompt = false },
            onGrantPermission = {
                // Not granted yet: this only remembers the choice, for the return from settings
                onSortOrderChange(AppSortOrder.USAGE)
                UsageStatsHelper.openUsageAccessSettings(context)
                showUsagePrompt = false
            }
        )
    }
}

@Composable
private fun SortMenu(
    current: AppSortOrder,
    onSelect: (AppSortOrder) -> Unit,
    onDismiss: () -> Unit
) {
    val genie = rememberGenieMenuAnimation(onDismiss)
    GenieMenuPopup(genie, menuWidth = 236.dp) {
        Text(
            text = stringResource(R.string.sort_apps_by_title),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.5f),
            modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp)
        )
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
        ) {
            AppSortOrder.entries.forEach { order ->
                val (icon, label) = when (order) {
                    AppSortOrder.NAME -> Icons.Outlined.SortByAlpha to R.string.sort_name
                    AppSortOrder.USAGE -> Icons.AutoMirrored.Outlined.TrendingUp to R.string.sort_usage
                    AppSortOrder.CATEGORY -> Icons.Outlined.Category to R.string.sort_category
                    AppSortOrder.INSTALL_DATE -> Icons.Outlined.Schedule to R.string.sort_install_date
                }
                SortMenuOption(
                    icon = icon,
                    text = stringResource(label),
                    selected = order == current,
                    onClick = {
                        onSelect(order)
                        genie.dismiss()
                    }
                )
            }
        }
    }
}

/** One sort order in the menu, with a trailing check on the current choice. */
@Composable
private fun SortMenuOption(
    icon: ImageVector,
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) accent else Color.White,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) accent else Color.White,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = stringResource(R.string.selected),
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
