package com.joyal.swyplauncher.ui.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.layout.LayoutCoordinates
import com.joyal.swyplauncher.ui.model.AppListItem

/**
 * Multi-select state for the assistant's app grids ("All Apps" header → select).
 *
 * One instance lives for the whole sheet and is reached through [LocalAppSelection], so every
 * mode's grid, the "All Apps" header and the action bar share it. Selection is by app identifier
 * and survives filtering: search, pick, search again, pick more.
 *
 * Built for large app lists. The set is a snapshot set (a persistent set underneath), so toggling
 * one app is O(log n) and doesn't copy the selection. Grid cells read their own state through
 * `derivedStateOf`, so a toggle recomposes only the cell that changed, and only [count] readers
 * (the action bar) see every change.
 */
@Stable
class AppSelectionState {
    /** True while the grids are in selection mode (taps select instead of launching). */
    var isActive by mutableStateOf(false)
        private set

    private val selected = mutableStateSetOf<String>()

    /** The list shown by the grid that "Select all" applies to; registered by that grid. */
    private var visibleItems by mutableStateOf<List<AppListItem>>(emptyList())

    val count: Int get() = selected.size

    /**
     * The action bar's coordinates while it is shown (not state: written on placement, read when
     * a drag-to-select starts, to stop the bottom auto-scroll band above the bar).
     */
    internal var barCoordinates: LayoutCoordinates? = null

    fun isSelected(id: String): Boolean = id in selected

    /** Whether every app in the visible grid is selected (false when it shows none). */
    val allVisibleSelected: Boolean by derivedStateOf {
        var any = false
        for (item in visibleItems) {
            if (item is AppListItem.App) {
                if (item.appInfo.getIdentifier() !in selected) return@derivedStateOf false
                any = true
            }
        }
        any
    }

    /** Whether the visible grid shows any app that can be selected. */
    val hasVisibleApps: Boolean by derivedStateOf { visibleItems.any { it is AppListItem.App } }

    fun start() {
        isActive = true
    }

    fun exit() {
        isActive = false
        selected.clear()
    }

    fun toggle(id: String) {
        if (!selected.remove(id)) selected.add(id)
    }

    /** Selects (or deselects) [ids] in one change. */
    fun setSelected(ids: Collection<String>, select: Boolean) {
        if (select) selected.addAll(ids) else selected.removeAll(ids.toSet())
    }

    /** Selects every app in the visible grid, or clears them all if they're all selected. */
    fun toggleAllVisible() {
        val ids = visibleItems.mapNotNull { (it as? AppListItem.App)?.appInfo?.getIdentifier() }
        setSelected(ids, select = !allVisibleSelected)
    }

    /**
     * The selection as an immutable set, for handing to an action or scanning off the main
     * thread. Cheap: the snapshot set hands out its persistent set, nothing is copied.
     */
    fun selectedIds(): Set<String> = selected.toSet()

    internal fun registerVisible(items: List<AppListItem>) {
        visibleItems = items
    }

    /** Only clears the registration if [items] is still the registered list (a newer grid may own it). */
    internal fun unregisterVisible(items: List<AppListItem>) {
        if (visibleItems === items) visibleItems = emptyList()
    }
}

/** The sheet's selection state; null outside the assistant (grids then never enter selection). */
val LocalAppSelection = staticCompositionLocalOf<AppSelectionState?> { null }
