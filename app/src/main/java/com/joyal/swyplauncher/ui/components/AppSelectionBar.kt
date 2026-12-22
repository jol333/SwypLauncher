package com.joyal.swyplauncher.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joyal.swyplauncher.R

/**
 * The floating bar shown while selecting apps: the count with "Select all" above, the actions
 * that apply to the selection below. Only this bar reads the selection count, so selecting an
 * app recomposes the bar and that app's cell, nothing else.
 *
 * @param backdrop what shows blurred through the bar (see [SelectionBarScaffold])
 * @param hiddenIds hidden apps the grids can show (search with "show hidden apps"): when every
 *   selected app is one of them, the hide action becomes "Unhide"
 */
@Composable
fun AppSelectionBar(
    selection: AppSelectionState,
    hiddenIds: Set<String>,
    showCategoryAction: Boolean,
    showGestureAction: Boolean,
    backdrop: GlassBackdrop?,
    onHide: () -> Unit,
    onUnhide: () -> Unit,
    onCategory: () -> Unit,
    onMagicWord: () -> Unit,
    onGesture: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hiddenSelected by remember(selection, hiddenIds) {
        derivedStateOf { if (hiddenIds.isEmpty()) 0 else hiddenIds.count { selection.isSelected(it) } }
    }
    SelectionBarScaffold(selection = selection, backdrop = backdrop, modifier = modifier) { hasSelection ->
        if (hasSelection && hiddenSelected == selection.count) {
            SelectionBarAction(Icons.Outlined.Visibility, stringResource(R.string.action_unhide), hasSelection, onUnhide)
        } else {
            SelectionBarAction(Icons.Outlined.VisibilityOff, stringResource(R.string.action_hide), hasSelection, onHide)
        }
        if (showCategoryAction) {
            SelectionBarAction(Icons.Outlined.CreateNewFolder, stringResource(R.string.action_category), hasSelection, onCategory)
        }
        SelectionBarAction(Icons.AutoMirrored.Outlined.Label, stringResource(R.string.action_magic_word), hasSelection, onMagicWord)
        if (showGestureAction) {
            SelectionBarAction(Icons.Outlined.Gesture, stringResource(R.string.action_gesture), hasSelection, onGesture)
        }
    }
}

/**
 * The selection bar's frame, shared by the sheet and the hidden-apps screen: count and "Select
 * all" on top, the caller's [actions] (given whether anything is selected) below.
 *
 * @param backdrop the content under the bar, shown through it blurred ("glass"); null gives an
 *   opaque bar (blur off, or nothing recorded to show)
 */
@Composable
internal fun SelectionBarScaffold(
    selection: AppSelectionState,
    backdrop: GlassBackdrop?,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.(hasSelection: Boolean) -> Unit
) {
    // Back leaves selection before anything else (composed only while selecting, so it is the
    // most recently added handler and wins over the screens' own)
    BackHandler(enabled = selection.isActive) { selection.exit() }

    val count = selection.count

    Box(
        modifier = modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .onPlaced { selection.barCoordinates = it }
            .shadow(10.dp, SelectionBarShape)
            .clip(SelectionBarShape)
            // Opaque underneath: the sharp content right under the bar must not show through
            .background(SelectionBarBase)
            .border(1.dp, SelectionBarRim, SelectionBarShape)
    ) {
        if (backdrop != null) {
            GlassBackdropLayer(backdrop)
            Box(Modifier.matchParentSize().background(SelectionBarGlassTint))
        }

        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column {
                // 48dp tall: the touch targets' minimum. The compacting is in the actions row.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = selection::exit, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.done_selecting),
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    AnimatedContent(
                        targetState = count,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        modifier = Modifier.weight(1f),
                        label = "selectionCount"
                    ) { shown ->
                        Text(
                            text = if (shown == 0) stringResource(R.string.select_apps_hint)
                            else pluralStringResource(R.plurals.apps_selected_count, shown, shown),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (shown == 0) Color.White.copy(alpha = 0.6f) else Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = selection::toggleAllVisible,
                        enabled = selection.hasVisibleApps,
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Text(
                            stringResource(
                                if (selection.allVisibleSelected) R.string.deselect_all else R.string.select_all
                            )
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    color = Color.White.copy(alpha = 0.07f)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    actions(count > 0)
                }
            }
        }
    }
}

private val SelectionBarShape = RoundedCornerShape(24.dp)
private val SelectionBarBase = Color(0xFF161616)
// Over the blurred backdrop: dense enough that what's behind only just shows through, lighter
// at the top edge like light catching glass
private val SelectionBarGlassTint = Brush.verticalGradient(
    listOf(Color(0xFF2A2A2A).copy(alpha = 0.72f), Color(0xFF1A1A1A).copy(alpha = 0.8f))
)
private val SelectionBarRim = Brush.verticalGradient(
    listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.04f))
)

/** One action in the selection bar: an icon over a short label, dimmed while [enabled] is false. */
@Composable
internal fun RowScope.SelectionBarAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.38f)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/** A short-lived confirmation of a bulk action, with Undo, shown where the bar was. */
@Composable
fun BulkActionUndoPill(
    message: String,
    onUndo: () -> Unit,
    isBlurEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.widthIn(max = 520.dp),
        shape = RoundedCornerShape(50),
        color = if (isBlurEnabled) Color(0xEB1C1C1C) else Color(0xFF1C1C1C),
        contentColor = Color.White,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        shadowElevation = 12.dp
    ) {
        Row(
            modifier = Modifier.padding(start = 20.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.size(8.dp))
            TextButton(onClick = onUndo) { Text(stringResource(R.string.undo)) }
        }
    }
}
