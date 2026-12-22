package com.joyal.swyplauncher.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.joyal.swyplauncher.ui.components.AppContextMenu
import com.joyal.swyplauncher.ui.components.AppIconItem
import com.joyal.swyplauncher.ui.components.AppSelectionState
import com.joyal.swyplauncher.ui.components.dragToSelect
import com.joyal.swyplauncher.ui.components.rememberDragSelectState
import com.joyal.swyplauncher.ui.components.BulkActionUndoPill
import com.joyal.swyplauncher.ui.components.SelectionBarAction
import com.joyal.swyplauncher.ui.components.SelectionBarScaffold
import com.joyal.swyplauncher.ui.model.AppListItem
import com.joyal.swyplauncher.ui.components.LocalAppIconPicker
import com.joyal.swyplauncher.ui.components.ShortcutIconItem
import com.joyal.swyplauncher.ui.viewmodel.LauncherViewModel
import com.joyal.swyplauncher.R
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay

@Composable
fun HiddenAppsScreen(
    onDismiss: () -> Unit,
    launcherViewModel: LauncherViewModel
) {
    val launcherState by launcherViewModel.uiState.collectAsState()
    val gridSize by launcherViewModel.gridSize.collectAsState()
    val cornerRadius by launcherViewModel.cornerRadius.collectAsState()
    var selectedAppIdentifier by remember { mutableStateOf<String?>(null) }
    var selectedShortcutIdentifier by remember { mutableStateOf<String?>(null) }
    var isInitialLoad by remember { mutableStateOf(true) }
    // Multi-select here is for unhiding several apps at once; its own state, apart from the sheet's
    val selection = remember { AppSelectionState() }
    var undo by remember { mutableStateOf<LauncherViewModel.BulkActionResult?>(null) }
    var undoVisible by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val layoutDirection = LocalLayoutDirection.current
    val gridState = rememberLazyGridState()
    LaunchedEffect(undo) {
        if (undo != null) {
            undoVisible = true
            delay(5_000)
            undoVisible = false
        }
    }
    LaunchedEffect(selection.isActive) {
        if (selection.isActive) undoVisible = false
    }

    LaunchedEffect(Unit) {
        launcherViewModel.getHiddenApps()
        launcherViewModel.getHiddenShortcuts()
    }

    // Track when the initial load completes
    LaunchedEffect(launcherState.hiddenApps) {
        if (isInitialLoad) {
            isInitialLoad = false
        }
    }

    // Handle back press to dismiss hidden apps screen
    BackHandler(onBack = onDismiss)

    val hasHiddenApps = launcherState.hiddenApps.isNotEmpty()
    val hasHiddenShortcuts = launcherState.hiddenShortcuts.isNotEmpty()

    // "Select all" covers the hidden apps (hidden shortcuts aren't selectable)
    val selectableItems = remember(launcherState.hiddenApps) {
        launcherState.hiddenApps.map { AppListItem.App(it) }
    }
    DisposableEffect(selection, selectableItems) {
        selection.registerVisible(selectableItems)
        onDispose { selection.unregisterVisible(selectableItems) }
    }
    // Nothing left to select (all unhidden): leave selection
    LaunchedEffect(hasHiddenApps) {
        if (!hasHiddenApps) selection.exit()
    }
    val selectionActive = selection.isActive

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.hidden_apps)) },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    if (hasHiddenApps) {
                        IconButton(onClick = { if (selectionActive) selection.exit() else selection.start() }) {
                            Icon(
                                Icons.Outlined.Checklist,
                                contentDescription = stringResource(
                                    if (selectionActive) R.string.done_selecting else R.string.select_apps
                                ),
                                tint = if (selectionActive) MaterialTheme.colorScheme.primary else Color.White
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                ),
                windowInsets = WindowInsets(0, 0, 0, 0)
            )
        },
        containerColor = Color.Black
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                isInitialLoad -> {
                    // Show loading indicator during initial load
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                !hasHiddenApps && !hasHiddenShortcuts -> {
                    // Show "No hidden apps" message when nothing is hidden after loading
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.no_hidden_apps),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    }
                }

                else -> {
                    // Room for the selection bar under the last row while selecting
                    val gridPadding = remember(selectionActive) {
                        PaddingValues(
                            start = 16.dp, top = 16.dp, end = 16.dp,
                            bottom = if (selectionActive) 144.dp else 16.dp
                        )
                    }
                    // Drag to select: the apps come first, after their header when the
                    // shortcuts section is shown too
                    val dragSelect = if (selectionActive) {
                        val hiddenApps = launcherState.hiddenApps
                        val firstAppIndex = if (hasHiddenShortcuts) 1 else 0
                        rememberDragSelectState(selection, hiddenApps) { index ->
                            hiddenApps.getOrNull(index - firstAppIndex)?.getIdentifier()
                        }
                    } else null
                    // Show the grid of hidden apps and hidden shortcuts, each under its own header
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(gridSize),
                        state = gridState,
                        contentPadding = gridPadding,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (dragSelect != null) {
                                    Modifier.dragToSelect(dragSelect, gridState, gridPadding, layoutDirection)
                                } else Modifier
                            )
                    ) {
                        if (hasHiddenApps) {
                            // Only show the section header when both sections are present
                            if (hasHiddenShortcuts) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    SectionHeader(stringResource(R.string.hidden_apps))
                                }
                            }
                            itemsIndexed(
                                items = launcherState.hiddenApps,
                                key = { _, app -> "app:${app.getIdentifier()}" }
                            ) { appIndex, app ->
                                val id = app.getIdentifier()
                                val isSelected = if (selectionActive) {
                                    val selected by remember(selection, id) {
                                        derivedStateOf { selection.isSelected(id) }
                                    }
                                    selected
                                } else false
                                val toggle = {
                                    selection.toggle(id)
                                    haptics.performHapticFeedback(
                                        if (isSelected) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn
                                    )
                                }
                                Box {
                                    AppIconItem(
                                        app = app,
                                        onClick = if (selectionActive) toggle else ({
                                            launcherViewModel.launchApp(
                                                app.packageName,
                                                app.activityName
                                            )
                                            onDismiss()
                                        }),
                                        // Starts drag to select (and toggles the app)
                                        onLongClick = if (dragSelect != null) {
                                            { dragSelect.begin(appIndex + if (hasHiddenShortcuts) 1 else 0) }
                                        } else ({
                                            selectedAppIdentifier = id
                                        }),
                                        cornerRadiusPercent = cornerRadius,
                                        selectionMode = selectionActive,
                                        selected = isSelected
                                    )

                                    if (!selectionActive && selectedAppIdentifier == id) {
                                        val iconPicker = LocalAppIconPicker.current?.takeIf { it.isAvailable }
                                        AppContextMenu(
                                            app = app,
                                            onDismiss = { selectedAppIdentifier = null },
                                            onChangeIcon = iconPicker?.let { picker -> { picker.open(app) } },
                                            onUnhide = {
                                                launcherViewModel.unhideApp(app.getIdentifier())
                                                launcherViewModel.getHiddenApps()
                                                selectedAppIdentifier = null
                                            },
                                            showHideOption = false
                                        )
                                    }
                                }
                            }
                        }

                        if (hasHiddenShortcuts) {
                            if (hasHiddenApps) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    SectionHeader(stringResource(R.string.hidden_shortcuts))
                                }
                            }
                            itemsIndexed(
                                items = launcherState.hiddenShortcuts,
                                key = { _, shortcut -> "shortcut:${shortcut.identifier()}" }
                            ) { _, shortcut ->
                                // Not selectable: steps back and ignores taps while selecting apps
                                ShortcutIconItem(
                                    modifier = if (selectionActive) Modifier.alpha(0.3f) else Modifier,
                                    shortcut = shortcut,
                                    onClick = {
                                        if (!selectionActive) {
                                            launcherViewModel.launchShortcut(shortcut)
                                            onDismiss()
                                        }
                                    },
                                    loadIcon = { launcherViewModel.loadShortcutIcon(it) },
                                    cornerRadiusPercent = cornerRadius,
                                    onLongClick = {
                                        if (!selectionActive) selectedShortcutIdentifier = shortcut.identifier()
                                    },
                                    showContextMenu = !selectionActive &&
                                        selectedShortcutIdentifier == shortcut.identifier(),
                                    onDismissMenu = { selectedShortcutIdentifier = null },
                                    onUnhide = {
                                        launcherViewModel.unhideShortcut(shortcut.identifier())
                                        selectedShortcutIdentifier = null
                                    },
                                    showHideOption = false
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                AnimatedVisibility(
                    visible = undoVisible && !selectionActive,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 }
                ) {
                    undo?.let { result ->
                        BulkActionUndoPill(
                            message = result.message,
                            onUndo = {
                                result.undo()
                                launcherViewModel.getHiddenApps()
                                undoVisible = false
                            },
                            isBlurEnabled = false
                        )
                    }
                }
                AnimatedVisibility(
                    visible = selectionActive,
                    enter = fadeIn() + slideInVertically { it },
                    exit = fadeOut() + slideOutVertically { it }
                ) {
                    SelectionBarScaffold(selection = selection, backdrop = null) { hasSelection ->
                        SelectionBarAction(
                            Icons.Outlined.Visibility,
                            stringResource(R.string.action_unhide),
                            hasSelection
                        ) {
                            val result = launcherViewModel.unhideApps(selection.selectedIds())
                            launcherViewModel.getHiddenApps()
                            selection.exit()
                            if (result != null) undo = result
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = Color.White.copy(alpha = 0.7f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    )
}
