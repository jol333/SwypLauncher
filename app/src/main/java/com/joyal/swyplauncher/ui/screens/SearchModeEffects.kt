package com.joyal.swyplauncher.ui.screens

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.joyal.swyplauncher.domain.model.CustomGesture
import com.joyal.swyplauncher.ui.components.LocalAppSelection
import com.joyal.swyplauncher.ui.state.ModeResults
import com.joyal.swyplauncher.ui.viewmodel.LauncherViewModel
import com.joyal.swyplauncher.util.isJustNumbers
import kotlinx.coroutines.delay

/**
 * With "Auto-open app" on, opens the only result of a search (app, shortcut or target) after a
 * moment. [query] and [gesture] are what was searched for: changing one starts that moment anew.
 * Numbers alone open nothing, or an app like "2FAS" would get in the way of every calculation.
 */
@Composable
internal fun AutoOpenSingleResult(
    results: ModeResults,
    isSearching: Boolean,
    launcherViewModel: LauncherViewModel,
    onDismiss: () -> Unit,
    query: String,
    gesture: CustomGesture? = null
) {
    val autoOpenSingleResult by launcherViewModel.autoOpenSingleResult.collectAsState()
    // While picking apps, a search that narrows to one app must not open it. Read through
    // rememberUpdatedState, not as an effect key: leaving selection must not re-run the effect
    // (that would open the app the moment the user presses Done)
    val selectionActive by rememberUpdatedState(LocalAppSelection.current?.isActive == true)

    LaunchedEffect(results.filteredApps, results.shortcuts, results.targets, autoOpenSingleResult, query, gesture) {
        if (!autoOpenSingleResult || !isSearching || selectionActive) return@LaunchedEffect
        // A drawn gesture may read as a number, but was meant as the gesture
        if (!results.gestureMatched && isJustNumbers(query)) return@LaunchedEffect
        val apps = results.filteredApps
        val shortcuts = results.shortcuts
        val targets = results.targets
        // Only auto-open when the total (apps + shortcuts + targets) is exactly one result
        if (apps.size + shortcuts.size + targets.size != 1) return@LaunchedEffect
        delay(300) // Small delay to avoid accidental opens
        if (selectionActive) return@LaunchedEffect // selection started during the delay
        when {
            apps.size == 1 -> launcherViewModel.launchApp(apps[0].packageName, apps[0].activityName)
            shortcuts.size == 1 -> launcherViewModel.launchShortcut(shortcuts[0])
            // The sheet stays to show why it couldn't be opened
            !launcherViewModel.launchTarget(targets[0]) -> return@LaunchedEffect
        }
        onDismiss()
    }
}

/** Takes the list back to its start when a search is cleared. */
@Composable
internal fun ScrollToTopWhenCleared(isSearching: Boolean, gridState: LazyGridState) {
    var wasSearching by remember { mutableStateOf(false) }
    LaunchedEffect(isSearching) {
        if (wasSearching && !isSearching) {
            // Give time for the list to recompose with full app list before scrolling
            delay(50)
            gridState.scrollToItem(0)
        }
        wasSearching = isSearching
    }
}
