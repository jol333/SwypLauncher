package com.joyal.swyplauncher.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.joyal.swyplauncher.domain.model.LauncherMode
import com.joyal.swyplauncher.domain.repository.AppSortOrder
import com.joyal.swyplauncher.ui.components.AppSelectionBar
import com.joyal.swyplauncher.ui.components.AppSelectionState
import com.joyal.swyplauncher.ui.components.BulkActionUndoPill
import com.joyal.swyplauncher.ui.components.GlassBackdrop
import com.joyal.swyplauncher.ui.components.LocalCategoryRename
import com.joyal.swyplauncher.ui.components.MoveToCategoryDialog
import com.joyal.swyplauncher.ui.viewmodel.LauncherViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private const val UNDO_VISIBLE_MS = 5_000L

/**
 * Everything multi-select puts on top of the sheet: the action bar while selecting, the Undo pill
 * after an action (or after a rename merged two categories), and the category dialog. Kept apart
 * from AssistantScreen so the selection's state (count, sort order, hidden apps) is read here and
 * never recomposes the sheet.
 *
 * Selection ends when the mode changes (the actions differ per mode) and after every action.
 */
@Composable
fun AppSelectionHost(
    selection: AppSelectionState,
    launcherViewModel: LauncherViewModel,
    selectedMode: LauncherMode,
    isBlurEnabled: Boolean,
    // The sheet's content, recorded while selecting: shown blurred through the bar (blur on only)
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    // Open the full-screen magic word or gesture editor for the selected apps; the selection ends
    // once something is saved there
    onMagicWord: (Set<String>) -> Unit,
    onGesture: (Set<String>) -> Unit
) {
    val sortOrder by launcherViewModel.appSortOrder.collectAsState()
    // Hidden apps the grids can show (search with "show hidden apps" on): selecting only those
    // turns "Hide" into "Unhide"
    val searchableHidden by remember(launcherViewModel) {
        launcherViewModel.uiState.map { it.searchableHiddenApps }.distinctUntilChanged()
    }.collectAsState(initial = emptyList())
    val hiddenIds = remember(searchableHidden) { searchableHidden.mapTo(HashSet()) { it.getIdentifier() } }

    LaunchedEffect(selectedMode) { selection.exit() }

    // An app uninstalled while selected drops out of the selection (and its count)
    if (selection.isActive) {
        val installed by remember(launcherViewModel) {
            launcherViewModel.uiState.map { it.apps }.distinctUntilChanged()
        }.collectAsState(initial = null)
        LaunchedEffect(installed, searchableHidden) {
            val apps = installed ?: return@LaunchedEffect
            // Scanned off the main thread: the selection can hold thousands of apps
            val selected = selection.selectedIds()
            val gone = withContext(Dispatchers.Default) {
                val ids = HashSet<String>(apps.size + searchableHidden.size).apply {
                    apps.forEach { add(it.getIdentifier()) }
                    searchableHidden.forEach { add(it.getIdentifier()) }
                }
                selected.filterNot { it in ids }
            }
            if (gone.isNotEmpty()) selection.setSelected(gone, select = false)
        }
    }

    // The selection as it was when the category dialog opened, which is what it applies to; null
    // while it is closed
    var categoryIds by remember { mutableStateOf<Set<String>?>(null) }
    var undo by remember { mutableStateOf<LauncherViewModel.BulkActionResult?>(null) }
    var undoVisible by remember { mutableStateOf(false) }

    LaunchedEffect(undo) {
        if (undo != null) {
            undoVisible = true
            delay(UNDO_VISIBLE_MS)
            undoVisible = false
        }
    }
    // A new selection retires the last action's Undo (it must not come back when that ends)
    LaunchedEffect(selection.isActive) {
        if (selection.isActive) undoVisible = false
    }

    // A category renamed in the list (see CategoryRenameState). Only taking another category's name
    // needs an Undo, since the two can't be told apart again; a new name can simply be changed back
    LocalCategoryRename.current?.let { rename ->
        SideEffect {
            rename.onRename = { category, name ->
                launcherViewModel.renameCategory(category, name)?.let { result ->
                    result.merge?.let { undo = it }
                    result.name
                }
            }
        }
    }

    fun finish(result: LauncherViewModel.BulkActionResult?) {
        categoryIds = null
        selection.exit()
        if (result != null) undo = result
    }

    Box(modifier = modifier.padding(12.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = undoVisible && !selection.isActive,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 }
        ) {
            undo?.let { result ->
                BulkActionUndoPill(
                    message = result.message,
                    onUndo = {
                        result.undo()
                        undoVisible = false
                    },
                    isBlurEnabled = isBlurEnabled
                )
            }
        }

        AnimatedVisibility(
            visible = selection.isActive,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it }
        ) {
            AppSelectionBar(
                selection = selection,
                hiddenIds = hiddenIds,
                // Categories only show (and can be made) when sorting by category
                showCategoryAction = sortOrder == AppSortOrder.CATEGORY,
                showGestureAction = selectedMode == LauncherMode.HANDWRITING,
                backdrop = backdrop.takeIf { isBlurEnabled },
                onHide = { finish(launcherViewModel.hideApps(selection.selectedIds())) },
                onUnhide = { finish(launcherViewModel.unhideApps(selection.selectedIds())) },
                onCategory = { categoryIds = selection.selectedIds().ifEmpty { null } },
                onMagicWord = { onMagicWord(selection.selectedIds()) },
                onGesture = { onGesture(selection.selectedIds()) }
            )
        }
    }

    categoryIds?.let { ids ->
        val categories = remember { launcherViewModel.categoryNames() }
        val canReset = remember(ids) { launcherViewModel.hasCategoryOverride(ids) }
        MoveToCategoryDialog(
            appCount = ids.size,
            categories = categories,
            canReset = canReset,
            onConfirm = { name -> finish(launcherViewModel.moveAppsToCategory(ids, name)) },
            onReset = { finish(launcherViewModel.moveAppsToCategory(ids, null)) },
            onDismiss = { categoryIds = null }
        )
    }
}
