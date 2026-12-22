package com.joyal.swyplauncher.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/**
 * Drag to select, for an app grid in selection mode: long-press an app, then drag across the grid
 * to select (or, starting on a selected app, deselect) the run of apps between it and the finger.
 * Dragging back gives the apps that leave the run their earlier state again. Near the grid's top
 * or bottom edge it scrolls slowly and keeps extending the run.
 *
 * The long-press itself is the cell's own (its `onLongClick` calls [begin]), so there is one
 * long-press timer per touch and a hold without a drag still toggles exactly once.
 * [dragToSelect] watches the touch without consuming it until [begin] has run, so taps, scrolls
 * and flings in selection mode behave as before.
 *
 * Nothing here is snapshot state: the finger position, the run and the scroll speed are plain
 * fields, and the only state writes are the selection changes themselves (which recompose just
 * the cells that changed, see [AppSelectionState]).
 */
@Stable
class DragSelectState internal constructor(
    internal val selection: AppSelectionState,
    private val haptics: HapticFeedback
) {
    /** The selectable app id at a grid index, or null for anything else (headers, shortcuts). */
    internal var idAt: (Int) -> String? = { null }

    /** Called by [dragToSelect]'s gesture when [begin] starts a run during it. */
    internal var onBegin: (() -> Unit)? = null

    /** The grid's coordinates, written on placement and read only when a run starts. */
    internal var gridCoordinates: LayoutCoordinates? = null

    private var anchor = -1
    private var current = -1
    private var selecting = true
    private var before: Set<String> = emptySet()

    internal val isDragging: Boolean get() = anchor >= 0

    /**
     * Starts a run at [index] (the long-pressed cell) and toggles it. Returns false (and does
     * nothing) if that cell isn't a selectable app.
     */
    fun begin(index: Int): Boolean {
        val id = idAt(index) ?: return false
        before = selection.selectedIds()
        selecting = !selection.isSelected(id)
        anchor = index
        current = index
        selection.setSelected(listOf(id), selecting)
        haptics.performHapticFeedback(
            if (selecting) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
        )
        onBegin?.invoke()
        return true
    }

    /** Moves the run's free end to [index], updating only the cells between the old and new end. */
    internal fun extendTo(index: Int) {
        if (anchor < 0 || index == current) return
        val oldLo = min(anchor, current)
        val oldHi = max(anchor, current)
        val newLo = min(anchor, index)
        val newHi = max(anchor, index)
        var add: ArrayList<String>? = null
        var remove: ArrayList<String>? = null
        // Both runs contain the anchor, so they only differ between the old and the new end
        for (i in min(current, index)..max(current, index)) {
            val inOld = i in oldLo..oldHi
            val inNew = i in newLo..newHi
            if (inOld == inNew) continue
            val id = idAt(i) ?: continue
            val target = if (inNew) selecting else id in before
            if (target) (add ?: ArrayList<String>().also { add = it }).add(id)
            else (remove ?: ArrayList<String>().also { remove = it }).add(id)
        }
        current = index
        add?.let { selection.setSelected(it, select = true) }
        remove?.let { selection.setSelected(it, select = false) }
        if (add != null || remove != null) {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }

    /** Ends the run; the selection keeps what it has. */
    internal fun end() {
        anchor = -1
        current = -1
        before = emptySet()
    }
}

/**
 * A [DragSelectState] for one grid. [idAt] maps a grid index to its selectable app id; [items] is
 * the list it reads from: when that list is replaced mid-drag the run's indices no longer mean
 * anything, so the run ends there.
 */
@Composable
fun rememberDragSelectState(
    selection: AppSelectionState,
    items: Any,
    idAt: (Int) -> String?
): DragSelectState {
    val haptics = LocalHapticFeedback.current
    val state = remember(selection, haptics) { DragSelectState(selection, haptics) }
    SideEffect { state.idAt = idAt }
    DisposableEffect(state, items) { onDispose { state.end() } }
    return state
}

/** Height of the band at the grid's top and bottom edge where dragging auto-scrolls. */
private val AutoScrollEdge = 64.dp

/** Auto-scroll speed with the finger at (or past) the edge; it eases up from a fifth of this. */
private val AutoScrollMaxSpeedPerSecond = 420.dp

/**
 * Installs drag to select on a lazy grid (put it on the grid itself: hit-testing uses the grid's
 * own coordinates). [contentPadding] must be the grid's. The selection's action bar, when shown,
 * is where the bottom auto-scroll band ends: the cells under the bar can't be seen.
 */
fun Modifier.dragToSelect(
    state: DragSelectState,
    gridState: LazyGridState,
    contentPadding: PaddingValues,
    layoutDirection: LayoutDirection
): Modifier = this
        .onPlaced { state.gridCoordinates = it }
        .pointerInput(state, gridState, contentPadding, layoutDirection) {
            val leftPadding = contentPadding.calculateLeftPadding(layoutDirection).roundToPx()
            val maxEdge = AutoScrollEdge.toPx()
            val maxSpeed = AutoScrollMaxSpeedPerSecond.toPx()

            coroutineScope {
                var pointer = Offset.Zero
                // Where the visible part of the grid ends (above the action bar), and the edge
                // bands' height: at most a third of what is visible each, so a short grid keeps
                // a still middle and a downward drag never lands in the top band. Set per run.
                var bottomLimit = size.height.toFloat()
                var edge = maxEdge
                var scrollJob: Job? = null

                fun scrollSpeed(): Float {
                    val y = pointer.y
                    val speed = when {
                        y < edge -> -maxSpeed * (0.2f + 0.8f * ((edge - y) / edge).coerceAtMost(1f))
                        y > bottomLimit - edge ->
                            maxSpeed * (0.2f + 0.8f * ((y - (bottomLimit - edge)) / edge).coerceAtMost(1f))
                        else -> 0f
                    }
                    // Nothing to scroll that way (the list's end): no frames asked for
                    return when {
                        speed > 0f && !gridState.canScrollForward -> 0f
                        speed < 0f && !gridState.canScrollBackward -> 0f
                        else -> speed
                    }
                }

                // Extends the run to the cell in the finger's row nearest to it, so a finger in
                // a column gap or the side padding still counts. Between rows, and below the
                // last row, the run stays where it is.
                fun track() {
                    val info = gridState.layoutInfo
                    val x = pointer.x.toInt() - leftPadding
                    // Past the visible edges: the row at that edge (it is what scrolls in)
                    val y = pointer.y.coerceIn(0f, bottomLimit - 1f).toInt() - info.beforeContentPadding
                    var nearest = -1
                    var nearestDistance = Int.MAX_VALUE
                    info.visibleItemsInfo.fastForEach { item ->
                        if (y >= item.offset.y && y < item.offset.y + item.size.height) {
                            val distance = when {
                                x < item.offset.x -> item.offset.x - x
                                x >= item.offset.x + item.size.width -> x - (item.offset.x + item.size.width - 1)
                                else -> 0
                            }
                            if (distance < nearestDistance) {
                                nearest = item.index
                                nearestDistance = distance
                            }
                        }
                    }
                    if (nearest >= 0) state.extendTo(nearest)
                }

                // Frame-paced scrolling while the finger rests in an edge band; it stops (and
                // stops asking for frames) once the finger leaves it or the grid can't scroll on
                fun autoScroll() {
                    if (scrollJob?.isActive == true || scrollSpeed() == 0f) return
                    scrollJob = launch {
                        var last = withFrameNanos { it }
                        while (state.isDragging) {
                            val now = withFrameNanos { it }
                            val speed = scrollSpeed()
                            if (speed == 0f) break
                            gridState.scrollBy(speed * ((now - last) / 1_000_000_000f))
                            last = now
                            track()
                        }
                    }
                }

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    pointer = down.position
                    var dragged = false
                    state.onBegin = {
                        dragged = true
                        bottomLimit = size.height.toFloat()
                        val grid = state.gridCoordinates
                        val bar = state.selection.barCoordinates
                        if (grid != null && grid.isAttached && bar != null && bar.isAttached) {
                            val barTop = grid.localPositionOf(bar, Offset.Zero).y
                            if (barTop > maxEdge && barTop < bottomLimit) bottomLimit = barTop
                        }
                        edge = min(maxEdge, bottomLimit / 3f)
                        track()
                        autoScroll()
                    }
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            // Once a run starts this gesture is ours: the grid, the pagers and
                            // the sheet never see it move (even if the run ends early)
                            if (dragged) event.changes.fastForEach { it.consume() }
                            if (!change.pressed) break
                            pointer = change.position
                            if (state.isDragging) {
                                track()
                                autoScroll()
                            }
                        }
                    } finally {
                        state.onBegin = null
                        state.end()
                        scrollJob?.cancel()
                    }
                }
            }
        }
