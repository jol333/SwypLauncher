package com.joyal.swyplauncher.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.AppInfo
import com.joyal.swyplauncher.domain.model.LauncherMode
import com.joyal.swyplauncher.domain.model.ShortcutIcon
import com.joyal.swyplauncher.domain.model.ShortcutSearchItem
import com.joyal.swyplauncher.ui.model.TriggerTarget
import com.joyal.swyplauncher.ui.state.LauncherUiState
import com.joyal.swyplauncher.ui.targets.TargetResultItem
import com.joyal.swyplauncher.domain.repository.AppSortOrder
import com.joyal.swyplauncher.ui.components.AppIconItem
import com.joyal.swyplauncher.ui.components.AllAppsHeaderRow
import com.joyal.swyplauncher.ui.components.AppSelectionState
import com.joyal.swyplauncher.ui.components.CategoryNameField
import com.joyal.swyplauncher.ui.components.CategoryRenameState
import com.joyal.swyplauncher.ui.components.dragToSelect
import com.joyal.swyplauncher.ui.components.rememberDragSelectState
import com.joyal.swyplauncher.ui.components.LocalAppSelection
import com.joyal.swyplauncher.ui.components.LocalCategoryRename
import com.joyal.swyplauncher.ui.components.ShortcutIconItem
import com.joyal.swyplauncher.ui.components.InteractiveCurrencyConverter
import com.joyal.swyplauncher.ui.components.InteractiveTimeZoneConverter
import com.joyal.swyplauncher.ui.components.InteractiveUnitConverter
import com.joyal.swyplauncher.ui.components.ResultDisplay
import com.joyal.swyplauncher.ui.model.AppListItem
import com.joyal.swyplauncher.ui.util.combineAppListsWithHeaders
import com.joyal.swyplauncher.ui.viewmodel.LauncherViewModel
import com.joyal.swyplauncher.ui.welcome.LocalSheetDemo
import com.joyal.swyplauncher.ui.welcome.wantedFirst
import com.joyal.swyplauncher.util.CalculatorUtil
import com.joyal.swyplauncher.util.copyToClipboard
import com.joyal.swyplauncher.util.playStoreSearchIntent
import com.joyal.swyplauncher.util.safeStartActivity
import com.joyal.swyplauncher.util.shareText
import com.joyal.swyplauncher.util.webSearchIntent
import kotlinx.coroutines.launch

/**
 * Shared composables for the launcher's search-driven mode screens
 * (handwriting, keyboard, voice) and the index screen.
 *
 * Previously each screen duplicated the app grid, the converter panels and the
 * "no apps found" fallback. They now all funnel through the composables here.
 */

/**
 * The scrollable app grid shown by every mode. Renders category headers, dividers
 * and app icons from a pre-combined [items] list, plus a top fade edge when scrolled.
 *
 * The caller owns [selectedAppIndex] so the long-press context-menu state survives
 * grid recomposition. [centerItems] / [horizontalArrangement] / [contentPadding]
 * cover the small layout differences between the search modes and the index mode.
 */
@Composable
fun AppResultGrid(
    items: List<AppListItem>,
    gridSize: Int,
    cornerRadius: Float,
    gridState: LazyGridState,
    newlyInstalledAppPackage: String?,
    selectedAppIndex: Int,
    onSetSelectedIndex: (Int) -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
    onHideApp: (AppInfo) -> Unit,
    onAddShortcut: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
    // Handwriting mode only: sets a gesture for the app
    onAddGesture: ((String) -> Unit)? = null,
    // Identifiers of hidden apps among [items] (shown by search); their menu offers "Unhide"
    hiddenAppIds: Set<String> = emptySet(),
    onUnhideApp: ((AppInfo) -> Unit)? = null,
    onLaunchShortcut: ((ShortcutSearchItem) -> Unit)? = null,
    loadShortcutIcon: (suspend (ShortcutSearchItem) -> ShortcutIcon?)? = null,
    onHideShortcut: ((ShortcutSearchItem) -> Unit)? = null,
    // Links, settings screens, contacts and files that a magic word or gesture shows
    onLaunchTarget: ((TriggerTarget) -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 100.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(24.dp),
    centerItems: Boolean = false,
    // The "All Apps" header's sort action (left out when onSortOrderChange is null)
    sortOrder: AppSortOrder = AppSortOrder.NAME,
    onSortOrderChange: ((AppSortOrder) -> Unit)? = null,
    // False for a grid that is composed but not the one in view (a neighbouring Index letter
    // page): "Select all" then keeps applying to the grid the user is looking at
    isSelectionTarget: Boolean = true,
) {
    val selection = LocalAppSelection.current
    val selectionActive = selection?.isActive == true
    val haptics = LocalHapticFeedback.current
    // What is renamed in another grid (a page beside this one) is not this one's business
    val categoryRename = LocalCategoryRename.current
    val ownRename = categoryRename?.takeIf { it.grid === gridState }
    val scrollScope = rememberCoroutineScope()

    // "Select all" selects from whatever this grid is showing (the full list, or search results)
    if (selection != null && isSelectionTarget) {
        DisposableEffect(selection, items) {
            selection.registerVisible(items)
            onDispose { selection.unregisterVisible(items) }
        }
    }
    // Starting selection closes an open long-press menu
    if (selectionActive) {
        LaunchedEffect(Unit) { onSetSelectedIndex(-1) }
    }

    // A new name can move a category elsewhere in the list: follow it there if it left the screen
    val renamed = ownRename?.renamed
    if (renamed != null) {
        LaunchedEffect(renamed, items) {
            val (from, to) = renamed
            fun indexOf(name: String) = items.indexOfFirst { it is AppListItem.CategoryHeader && it.category == name }
            if (indexOf(from) >= 0) return@LaunchedEffect // The list doesn't have the new name yet
            val index = indexOf(to)
            // Not in this effect, which ends with the next line
            if (index >= 0) scrollScope.launch {
                withFrameNanos { } // Laid out with the new list
                val layout = gridState.layoutInfo
                val item = layout.visibleItemsInfo.find { it.index == index }
                if (item == null || item.offset.y < 0 || item.offset.y + item.size.height > layout.viewportEndOffset) {
                    gridState.animateScrollToItem(index, -layout.viewportSize.height / 4)
                }
            }
            ownRename.renamed = null
        }
    }

    // Room under the last row for the floating selection bar
    val layoutDirection = LocalLayoutDirection.current
    val gridPadding = if (selectionActive) {
        remember(contentPadding, layoutDirection) {
            PaddingValues(
                start = contentPadding.calculateStartPadding(layoutDirection),
                top = contentPadding.calculateTopPadding(),
                end = contentPadding.calculateEndPadding(layoutDirection),
                bottom = contentPadding.calculateBottomPadding() + SelectionBarClearance
            )
        }
    } else contentPadding

    // Long-press an app and drag to select a run of apps (selection mode only, so nothing is
    // installed on the grid otherwise)
    val dragSelect = if (selectionActive) {
        rememberDragSelectState(selection, items) { index ->
            (items.getOrNull(index) as? AppListItem.App)?.appInfo?.getIdentifier()
        }
    } else null

    Box(modifier = modifier.fillMaxSize()) {
        // derivedStateOf: the scroll offset changes on every scrolled pixel, but this only needs
        // to recompose when the answer flips.
        val showFade by remember(gridState) {
            derivedStateOf {
                gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(gridSize),
            state = gridState,
            contentPadding = gridPadding,
            horizontalArrangement = horizontalArrangement,
            verticalArrangement = verticalArrangement,
            userScrollEnabled = categoryRename?.isActive != true,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (dragSelect != null) {
                        Modifier.dragToSelect(dragSelect, gridState, gridPadding, layoutDirection)
                    } else Modifier
                )
        ) {
            items(
                count = items.size,
                key = { index ->
                    when (val item = items[index]) {
                        is AppListItem.App -> item.appInfo.getIdentifier()
                        is AppListItem.Shortcut ->
                            "shortcut_${item.shortcut.packageName}/${item.shortcut.id}"
                        is AppListItem.Target -> "target_${item.item.target.key}"
                        is AppListItem.CategoryHeader -> "header_${item.category}"
                        // Index-suffixed: the apps/shortcuts sections can each contribute one
                        is AppListItem.Divider -> "divider_$index"
                        is AppListItem.AllAppsHeader -> "all_apps_header"
                    }
                },
                span = { index ->
                    when (items[index]) {
                        is AppListItem.CategoryHeader -> GridItemSpan(gridSize)
                        is AppListItem.Divider -> GridItemSpan(gridSize)
                        is AppListItem.AllAppsHeader -> GridItemSpan(gridSize)
                        is AppListItem.App -> GridItemSpan(1)
                        is AppListItem.Shortcut -> GridItemSpan(1)
                        is AppListItem.Target -> GridItemSpan(1)
                    }
                },
                // Lets the grid recycle a scrolled-off cell only for an item of the same kind
                contentType = { index ->
                    when (items[index]) {
                        is AppListItem.App -> 0
                        is AppListItem.Shortcut -> 1
                        is AppListItem.CategoryHeader -> 2
                        is AppListItem.Divider -> 3
                        is AppListItem.AllAppsHeader -> 4
                        is AppListItem.Target -> 5
                    }
                }
            ) { index ->
                when (val item = items[index]) {
                    is AppListItem.CategoryHeader -> {
                        val afterAllApps = items.getOrNull(index - 1) is AppListItem.AllAppsHeader
                        if (selectionActive) {
                            SelectableCategoryHeaderRow(item.category, afterAllApps, items, index, selection)
                        } else {
                            CategoryHeaderRow(
                                category = item.category,
                                afterAllAppsHeader = afterAllApps,
                                rename = ownRename,
                                onRename = categoryRename?.let { { it.start(item.category, gridState) } }
                            )
                        }
                    }

                    is AppListItem.Divider -> HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                    )

                    is AppListItem.AllAppsHeader -> AllAppsHeaderRow(
                        sortOrder = sortOrder,
                        onSortOrderChange = onSortOrderChange,
                        selection = selection
                    )

                    is AppListItem.App -> {
                        val id = item.appInfo.getIdentifier()
                        val isHidden = id in hiddenAppIds
                        // Per-cell derived state: a toggle elsewhere re-evaluates this lookup
                        // but recomposes only the cell whose answer changed
                        val isSelected = if (selectionActive) {
                            val selected by remember(selection, id) {
                                derivedStateOf { selection.isSelected(id) }
                            }
                            selected
                        } else false
                        val toggle = {
                            selection?.toggle(id)
                            haptics.performHapticFeedback(
                                if (isSelected) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn
                            )
                        }
                        val appIcon: @Composable () -> Unit = {
                            AppIconItem(
                                app = item.appInfo,
                                onClick = if (selectionActive) toggle else ({ onLaunchApp(item.appInfo) }),
                                // A hidden app shown by search is dimmed, to tell it apart
                                modifier = if (isHidden) Modifier.alpha(HiddenAppAlpha) else Modifier,
                                // Not next to the selection circle: together they look like a radio button
                                showBadge = id == newlyInstalledAppPackage && !selectionActive,
                                // In selection mode a long-press starts drag to select there
                                // (and toggles the app, so a hold without a drag still toggles)
                                onLongClick = if (dragSelect != null) {
                                    { dragSelect.begin(index) }
                                } else ({ onSetSelectedIndex(index) }),
                                showContextMenu = selectedAppIndex == index,
                                onDismissMenu = { onSetSelectedIndex(-1) },
                                onHide = {
                                    onHideApp(item.appInfo)
                                    onSetSelectedIndex(-1)
                                },
                                showHideOption = !isHidden,
                                onUnhide = {
                                    onUnhideApp?.invoke(item.appInfo)
                                    onSetSelectedIndex(-1)
                                },
                                onAddShortcut = onAddShortcut?.let { callback ->
                                    { callback(id) }
                                },
                                onAddGesture = onAddGesture?.let { callback ->
                                    { callback(id) }
                                },
                                cornerRadiusPercent = cornerRadius,
                                selectionMode = selectionActive,
                                selected = isSelected
                            )
                        }
                        if (centerItems) {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) { appIcon() }
                        } else {
                            appIcon()
                        }
                    }

                    is AppListItem.Shortcut -> {
                        // App shortcuts can't be selected (the bulk actions apply to apps), so
                        // they step back and ignore taps while selecting
                        val shortcutIcon: @Composable () -> Unit = {
                            ShortcutIconItem(
                                shortcut = item.shortcut,
                                onClick = {
                                    if (!selectionActive) onLaunchShortcut?.invoke(item.shortcut)
                                },
                                loadIcon = loadShortcutIcon ?: { null },
                                cornerRadiusPercent = cornerRadius,
                                onLongClick = { if (!selectionActive) onSetSelectedIndex(index) },
                                showContextMenu = !selectionActive && selectedAppIndex == index,
                                onDismissMenu = { onSetSelectedIndex(-1) },
                                onHide = {
                                    onHideShortcut?.invoke(item.shortcut)
                                    onSetSelectedIndex(-1)
                                }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .then(if (centerItems) Modifier.fillMaxWidth() else Modifier)
                                .then(if (selectionActive) Modifier.alpha(0.3f) else Modifier),
                            contentAlignment = Alignment.Center
                        ) { shortcutIcon() }
                    }

                    // Can't be selected either, for the same reason
                    is AppListItem.Target -> Box(
                        modifier = Modifier
                            .then(if (centerItems) Modifier.fillMaxWidth() else Modifier)
                            .then(if (selectionActive) Modifier.alpha(0.3f) else Modifier),
                        contentAlignment = Alignment.Center
                    ) {
                        TargetResultItem(
                            item = item.item,
                            onClick = { if (!selectionActive) onLaunchTarget?.invoke(item.item) },
                            onLongClick = { if (!selectionActive) onSetSelectedIndex(index) },
                            cornerRadiusPercent = cornerRadius,
                            showContextMenu = !selectionActive && selectedAppIndex == index,
                            onDismissMenu = { onSetSelectedIndex(-1) }
                        )
                    }
                }
            }
        }

        // Top fade edge - only show when scrolled
        if (showFade) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black, Color.Transparent)
                        )
                    )
            )
        }
    }
}

/** Extra bottom padding a grid gets in selection mode, so its last row clears the action bar. */
private val SelectionBarClearance = 80.dp

/** How visible a hidden app is in search results (shown with "show hidden apps in search"). */
private const val HiddenAppAlpha = 0.5f

// Category titles: the row is a fixed height (the tap target in selection mode), and the grid's
// 24dp row spacing sits around it. To keep a title with the apps it heads, it hangs into the
// spacing below (~14dp from its text to the icons) and keeps clear of the group above (~36dp).
// Right under "ALL APPS" it is pulled up, so the two titles read as one heading.
private val CategoryHeaderHeight = 32.dp
private val CategoryHeaderGapAbove = 6.dp
private val CategoryHeaderOverhangBelow = 16.dp
private val CategoryHeaderPullUpUnderAllApps = 12.dp

/**
 * Places a category header: the reported height leaves out [CategoryHeaderOverhangBelow] (and,
 * under the "All Apps" header, [CategoryHeaderPullUpUnderAllApps]), so the grid spacing overlaps
 * the header. The plain and selection-mode headers both use it, so their text never moves.
 */
private fun Modifier.categoryHeaderPlacement(afterAllAppsHeader: Boolean) =
    layout { measurable, constraints ->
        val gapAbove = if (afterAllAppsHeader) 0 else CategoryHeaderGapAbove.roundToPx()
        val pullUp = if (afterAllAppsHeader) CategoryHeaderPullUpUnderAllApps.roundToPx() else 0
        val placeable = measurable.measure(constraints)
        val height = gapAbove + placeable.height - pullUp - CategoryHeaderOverhangBelow.roundToPx()
        layout(placeable.width, height.coerceAtLeast(0)) {
            placeable.place(0, gapAbove - pullUp)
        }
    }

@Composable
private fun categoryTitleStyle(color: Color): TextStyle = MaterialTheme.typography.titleSmall.copy(
    fontSize = 15.sp,
    fontWeight = FontWeight.SemiBold,
    color = color
)

@Composable
private fun CategoryTitle(category: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = category,
        style = categoryTitleStyle(color),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/**
 * A category header. With [onRename], tapping its name turns it into a text field where it stands,
 * which [rename] is the state of (null while nothing in this grid was renamed).
 */
@Composable
private fun CategoryHeaderRow(
    category: String,
    afterAllAppsHeader: Boolean,
    rename: CategoryRenameState?,
    onRename: (() -> Unit)?
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .categoryHeaderPlacement(afterAllAppsHeader)
            .fillMaxWidth()
            .height(CategoryHeaderHeight)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (rename?.category == category) {
            CategoryNameField(rename, categoryTitleStyle(accent), Modifier.weight(1f))
        } else {
            // Only the name takes the tap (the row's full height), not the empty space after it
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .then(
                        if (onRename == null) Modifier
                        else Modifier.clickable(
                            interactionSource = null,
                            indication = null,
                            onClickLabel = stringResource(R.string.rename_category),
                            onClick = onRename
                        )
                    )
                    .widthIn(min = 48.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                CategoryTitle(rename?.renamed?.takeIf { it.first == category }?.second ?: category, accent)
            }
        }
    }
}

/**
 * A category header in selection mode: tapping it selects every app in the category (or clears
 * them when all are selected). The apps under it are the ones up to the next non-app item.
 */
@Composable
private fun SelectableCategoryHeaderRow(
    category: String,
    afterAllAppsHeader: Boolean,
    items: List<AppListItem>,
    headerIndex: Int,
    selection: AppSelectionState
) {
    val haptics = LocalHapticFeedback.current
    val ids = remember(items, headerIndex) {
        buildList {
            for (i in headerIndex + 1 until items.size) {
                val item = items[i] as? AppListItem.App ?: break
                add(item.appInfo.getIdentifier())
            }
        }
    }
    val allSelected by remember(selection, ids) {
        derivedStateOf { ids.isNotEmpty() && ids.all { selection.isSelected(it) } }
    }
    val accent = MaterialTheme.colorScheme.primary
    val label = stringResource(if (allSelected) R.string.deselect_category else R.string.select_category, category)
    Row(
        modifier = Modifier
            .categoryHeaderPlacement(afterAllAppsHeader)
            .fillMaxWidth()
            .height(CategoryHeaderHeight)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = label) {
                selection.setSelected(ids, select = !allSelected)
                haptics.performHapticFeedback(
                    if (allSelected) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn
                )
            }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryTitle(category, accent, Modifier.weight(1f))
        Icon(
            imageVector = if (allSelected) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
            contentDescription = null,
            tint = if (allSelected) accent else Color.White.copy(alpha = 0.35f),
            modifier = Modifier.size(20.dp)
        )
    }
}

/** The space a converter has in place of the results: centered in it, scrolling when it has to. */
@Composable
private fun ConverterPanel(modifier: Modifier, onHeight: (Int) -> Unit, converter: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.onSizeChanged { onHeight(it.height) }) { converter() }
    }
}

/**
 * Fallback shown when a non-empty query matches no apps. Offers web/Play Store search
 * plus copy/share of the query text. Hidden-app matches suppress the action buttons
 * (the app exists, it's just hidden), matching the previous per-screen behaviour.
 */
@Composable
fun NoAppsFoundContent(
    query: String,
    isHiddenApp: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.no_apps_found),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!isHiddenApp) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SearchActionButton(
                            label = stringResource(R.string.google),
                            contentDescription = stringResource(R.string.search_google_desc),
                            painter = painterResource(id = R.drawable.google_search),
                            onClick = {
                                if (context.safeStartActivity(webSearchIntent(query))) onDismiss()
                            }
                        )
                        SearchActionButton(
                            label = stringResource(R.string.play_store),
                            contentDescription = stringResource(R.string.search_play_store_desc),
                            painter = painterResource(id = R.drawable.play_store),
                            onClick = {
                                if (context.safeStartActivity(playStoreSearchIntent(query))) onDismiss()
                            }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SearchActionButton(
                            label = stringResource(R.string.copy),
                            contentDescription = stringResource(R.string.copy_to_clipboard_desc),
                            imageVector = Icons.Default.ContentCopy,
                            iconTint = MaterialTheme.colorScheme.onSurface,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            onClick = { context.copyToClipboard(query) }
                        )
                        SearchActionButton(
                            label = stringResource(R.string.share),
                            contentDescription = stringResource(R.string.share_text_desc),
                            imageVector = Icons.Default.Share,
                            iconTint = MaterialTheme.colorScheme.onSurface,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            onClick = {
                                context.shareText(query, resources.getString(R.string.share))
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchActionButton(
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
    painter: Painter? = null,
    imageVector: ImageVector? = null,
    iconTint: Color = Color.Unspecified,
    labelColor: Color = Color.Unspecified,
) {
    OutlinedButton(onClick = onClick) {
        when {
            painter != null -> Icon(
                painter = painter,
                contentDescription = contentDescription,
                modifier = Modifier.size(20.dp),
                tint = iconTint
            )

            imageVector != null -> Icon(
                imageVector = imageVector,
                contentDescription = contentDescription,
                modifier = Modifier.size(20.dp),
                tint = iconTint
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = label, color = labelColor)
    }
}

/**
 * The full result area shared by the three search-driven modes (handwriting, keyboard,
 * voice). Picks exactly one of: calculator result, currency panel, unit panel, the app
 * grid, or the no-apps-found fallback — the same if/else ladder each screen used to
 * inline. Loading state stays with the caller (each wraps this differently).
 *
 * @param launcherState what all modes share, and with [mode] the results to show
 * @param query the text to display/search with (recognized text, search query or transcription)
 * @param appsToShow apps to render alongside the suggested ones (all apps when not searching)
 * @param loadAllAppsOnOpen user preference; when false the full list is deferred on open
 * @param allAppsRevealed whether the user has already revealed the full list this session
 * @param onAnswerHeight gets the height a calculation or conversion needs to be seen in full
 */
@Composable
fun SearchModeResults(
    mode: LauncherMode,
    query: String,
    launcherState: LauncherUiState,
    gridState: LazyGridState,
    launcherViewModel: LauncherViewModel,
    onAddShortcut: ((String) -> Unit)?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    appsToShow: List<AppInfo> = launcherState.results(mode).filteredApps,
    onAddGesture: ((String) -> Unit)? = null,
    loadAllAppsOnOpen: Boolean = true,
    allAppsRevealed: Boolean = true,
    onAnswerHeight: (Int) -> Unit = {}
) {
    val gridSize by launcherViewModel.gridSize.collectAsState()
    val cornerRadius by launcherViewModel.cornerRadius.collectAsState()
    val sortOrder by launcherViewModel.appSortOrder.collectAsState()
    val results = launcherState.results(mode)
    val smartApps = results.smartApps
    val shortcuts = results.shortcuts
    val targets = results.targets
    // Shortcut results are normally hidden when there's no text query (the plain full-app view).
    // A matched gesture has no query yet still carries assigned shortcuts.
    val showsGesture = results.gestureMatched

    // When the user has turned off "load all apps on open", defer ALL app content — including the
    // suggested apps row — until they reveal it, so the sheet opens as fast as possible. Only
    // applies while not searching (a query always shows full results).
    val deferFullList = !loadAllAppsOnOpen && !allAppsRevealed && query.isEmpty()

    // The welcome story types and speaks only what has an answer: no apps until it has been worked out
    val demo = LocalSheetDemo.current
    if (demo != null && mode == LauncherMode.VOICE && !demo.showsSpokenAnswer) return
    if (demo != null && mode != LauncherMode.HANDWRITING && results.calculator == null &&
        results.currency == null && results.unit == null && results.timeZone == null
    ) return

    when {
        results.calculator != null -> ResultDisplay(
            inputText = CalculatorUtil.normalizeForDisplay(query),
            resultText = "= ${results.calculator}",
            clipboardValue = results.calculator,
            modifier = modifier,
            onHeight = onAnswerHeight
        )

        results.currency != null -> ConverterPanel(modifier, onAnswerHeight) {
            InteractiveCurrencyConverter(
                state = results.currency,
                onConvert = { amount, from, to, isSourceChanged ->
                    launcherViewModel.updateCurrencyConversion(amount, from, to, isSourceChanged, mode)
                }
            )
        }

        results.unit != null -> ConverterPanel(modifier, onAnswerHeight) {
            InteractiveUnitConverter(
                state = results.unit,
                onConvert = { amount, from, to, isSourceChanged ->
                    launcherViewModel.updateUnitConversion(amount, from, to, isSourceChanged, mode)
                }
            )
        }

        results.timeZone != null -> ConverterPanel(modifier, onAnswerHeight) {
            InteractiveTimeZoneConverter(
                state = results.timeZone,
                onEditTime = { zoneId, hour, minute, pref ->
                    launcherViewModel.updateTimeZoneTime(zoneId, hour, minute, pref, mode)
                },
                onChangeCountry = { isPrimary, iso ->
                    launcherViewModel.changeTimeZoneCountry(isPrimary, iso, mode)
                },
                onSwap = { launcherViewModel.swapTimeZones(mode) }
            )
        }

        deferFullList -> DeferredAppsPlaceholder(
            onReveal = launcherViewModel::revealAllApps,
            modifier = modifier
        )

        smartApps.isNotEmpty() || appsToShow.isNotEmpty() || shortcuts.isNotEmpty() || targets.isNotEmpty() -> {
            val hiddenAppIds = remember(launcherState.searchableHiddenApps) {
                launcherState.searchableHiddenApps.mapTo(HashSet()) { it.getIdentifier() }
            }
            val combinedAppList = remember(
                smartApps, appsToShow, shortcuts, targets, sortOrder, query, gridSize, showsGesture
            ) {
                val apps = combineAppListsWithHeaders(
                    smartApps,
                    appsToShow,
                    sortOrder,
                    isSearching = query.isNotEmpty(),
                    gridSize = gridSize,
                    // Only the plain full list: a matched gesture filters with no text query
                    showAllAppsHeader = query.isEmpty() && !showsGesture
                )
                // Shortcut matches follow the app matches, visually separated when both exist.
                // A gesture match (showsGesture) surfaces them even with no text query.
                val results = when {
                    shortcuts.isEmpty() || (query.isEmpty() && !showsGesture) -> apps
                    apps.isEmpty() -> shortcuts.map { AppListItem.Shortcut(it) }
                    else -> apps + AppListItem.Divider +
                        shortcuts.map { AppListItem.Shortcut(it) }
                }
                // Chosen for exactly this word or gesture, so ahead of everything that merely
                // matches it
                targets.map { AppListItem.Target(it) } + results
            }
            val scope = rememberCoroutineScope()
            // Track menu state outside of LazyGrid items to prevent state loss
            var selectedAppIndex by remember { mutableIntStateOf(-1) }
            AppResultGrid(
                items = demo?.wantedFirst(combinedAppList) ?: combinedAppList,
                gridSize = gridSize,
                cornerRadius = cornerRadius,
                gridState = gridState,
                newlyInstalledAppPackage = launcherState.newlyInstalledAppPackage,
                selectedAppIndex = selectedAppIndex,
                onSetSelectedIndex = { selectedAppIndex = it },
                onLaunchApp = { app ->
                    launcherViewModel.launchApp(app.packageName, app.activityName)
                    onDismiss()
                },
                onHideApp = { app ->
                    launcherViewModel.hideApp(app.getIdentifier())
                },
                onAddShortcut = onAddShortcut,
                onAddGesture = onAddGesture,
                modifier = if (demo == null) modifier else modifier.onGloballyPositioned {
                    demo.resultsBounds = it.boundsInWindow()
                    demo.resultColumns = gridSize
                },
                hiddenAppIds = hiddenAppIds,
                onUnhideApp = { app -> launcherViewModel.unhideApp(app.getIdentifier()) },
                onLaunchShortcut = { shortcut ->
                    launcherViewModel.launchShortcut(shortcut)
                    onDismiss()
                },
                loadShortcutIcon = { launcherViewModel.loadShortcutIcon(it) },
                onHideShortcut = { launcherViewModel.hideShortcut(it) },
                onLaunchTarget = { target ->
                    // The sheet only goes once it has opened; otherwise it shows what is wrong
                    scope.launch { if (launcherViewModel.launchTarget(target)) onDismiss() }
                },
                sortOrder = sortOrder,
                onSortOrderChange = launcherViewModel::setAppSortOrder
            )
        }

        query.isNotEmpty() -> {
            val isHiddenApp = launcherState.hiddenApps.any { it.label.equals(query, ignoreCase = true) }
            NoAppsFoundContent(
                query = query,
                isHiddenApp = isHiddenApp,
                onDismiss = onDismiss,
                modifier = modifier
            )
        }
    }
}

/**
 * Placeholder shown when the app list is deferred ("load all apps on open" is off): no apps are
 * composed at all, just the "Show all apps" button. The button lives as the single item of a
 * [LazyColumn] so dragging anywhere — including on the button — scrolls (which the sheet turns
 * into an expand-and-reveal), while a tap reveals directly. Keeps the open as cheap as possible.
 *
 * With [fillArea] off it is only a strip along the bottom, for handwriting mode, where the space
 * above is for writing. The strip leaves sideways swipes to the mode pager.
 */
@Composable
fun DeferredAppsPlaceholder(
    onReveal: () -> Unit,
    modifier: Modifier = Modifier,
    fillArea: Boolean = true,
) {
    // The welcome story has a caption there instead
    if (LocalSheetDemo.current != null) return
    LazyColumn(
        modifier = if (fillArea) modifier.fillMaxSize() else modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(top = if (fillArea) 0.dp else 16.dp, bottom = 28.dp)
    ) {
        item {
            ShowAllAppsButton(onClick = onReveal)
        }
    }
}

/**
 * Subtle translucent pill shown when the full app list is deferred (the "load all apps on open"
 * preference is off). Tapping it reveals the rest of the list. Kept non-private so the Index mode
 * screen can reuse it.
 */
@Composable
fun ShowAllAppsButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(percent = 50),
        color = Color.White.copy(alpha = 0.06f),
        contentColor = Color.White.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 18.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowUp,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = Color.White.copy(alpha = 0.55f)
            )
            Text(
                text = stringResource(R.string.show_all_apps),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.8f)
            )
        }
    }
}
