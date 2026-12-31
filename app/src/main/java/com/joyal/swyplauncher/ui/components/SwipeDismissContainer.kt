package com.joyal.swyplauncher.ui.components

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * How far a page has been dragged out of view, and where it goes when let go: always all the way
 * out or all the way back. The finger moves it directly and not through a coroutine per movement,
 * as one that ran after the finger was lifted would stop the page where it is.
 */
@Stable
private class DismissDragState(private val scope: CoroutineScope, initialOffset: Float) {
    var offset by mutableFloatStateOf(initialOffset)
        private set

    /** On its way out, and nothing stops it any more. */
    var isLeaving by mutableStateOf(false)
        private set

    /** The distance that takes the page out of view. */
    var extent = initialOffset

    private var settling: Job? = null

    /** Moves the page by [delta] and returns how much of it was used: it can't go past its place. */
    fun dragBy(delta: Float): Float {
        if (isLeaving) return delta
        settling?.cancel()
        val before = offset
        offset = (before + delta).coerceAtLeast(0f)
        return offset - before
    }

    /** The finger is off the page: [onLeave] is called if it was flicked out or dragged past [minDistance]. */
    fun release(velocity: Float, minFlingVelocity: Float, minDistance: Float, onLeave: () -> Unit) {
        when {
            isLeaving -> Unit
            velocity > minFlingVelocity || (offset > minDistance && velocity > -minFlingVelocity) -> onLeave()
            else -> settleBack()
        }
    }

    fun settleBack(spec: AnimationSpec<Float> = spring()) {
        if (!isLeaving) settle(0f, spec)
    }

    fun leave(onGone: () -> Unit) {
        if (isLeaving) return
        isLeaving = true
        settle(extent, tween(300), onGone)
    }

    private fun settle(target: Float, spec: AnimationSpec<Float>, onEnd: () -> Unit = {}) {
        settling?.cancel()
        settling = scope.launch {
            animate(offset, target, animationSpec = spec) { value, _ -> offset = value.coerceAtLeast(0f) }
            onEnd()
        }
    }
}

private val DraggedPageShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/** A drag that ends faster than this counts as a flick, however short it was. */
private val MinFlingVelocity = 380.dp

/**
 * A full-screen page that slides in from the side and can be dragged back out. [onDismiss] is called
 * once it is out of view, also after [manualDismissTrigger] sent it there.
 */
@Composable
fun SwipeDismissContainer(
    onDismiss: () -> Unit,
    manualDismissTrigger: Boolean,
    content: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val width = LocalWindowInfo.current.containerSize.width.toFloat()
    val state = remember { DismissDragState(scope, width) }
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val minFlingVelocity = with(LocalDensity.current) { MinFlingVelocity.toPx() }

    LaunchedEffect(Unit) { state.settleBack(spring(stiffness = Spring.StiffnessLow)) }

    LaunchedEffect(manualDismissTrigger) {
        if (manualDismissTrigger) state.leave { currentOnDismiss() }
    }

    Box(
        modifier = Modifier
            .onSizeChanged { state.extent = it.width.toFloat() }
            .offset { IntOffset(state.offset.roundToInt(), 0) }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { state.dragBy(it) },
                onDragStopped = { velocity ->
                    state.release(velocity, minFlingVelocity, minDistance = state.extent * 0.3f) {
                        state.leave { currentOnDismiss() }
                    }
                }
            )
    ) {
        content()
    }
}

/**
 * Lets a full-screen page be dragged down and out: from its empty areas, and from a list in it that
 * was at its top when the drag began (scrolling back up shouldn't close the page). Children that
 * use the drag themselves, such as a drawing area, keep it.
 *
 * [onDismissRequest] is asked when it is let go far or fast enough. If it returns false (there is
 * something to confirm first) the page goes back to its place, otherwise it slides out and
 * [onDismiss] is called.
 */
@Composable
fun Modifier.swipeDownToDismiss(
    enabled: Boolean,
    onDismissRequest: () -> Boolean,
    onDismiss: () -> Unit
): Modifier {
    val scope = rememberCoroutineScope()
    val state = remember { DismissDragState(scope, 0f) }
    val minFlingVelocity = with(LocalDensity.current) { MinFlingVelocity.toPx() }
    // Not a part of the height: with the keyboard open there is little room to drag in
    val minDistance = with(LocalDensity.current) { 120.dp.toPx() }
    val isEnabled by rememberUpdatedState(enabled)
    val release by rememberUpdatedState { velocity: Float ->
        state.release(velocity, minFlingVelocity, minDistance) {
            if (onDismissRequest()) state.leave(onDismiss) else state.settleBack()
        }
    }
    val connection = remember(state) {
        object : NestedScrollConnection {
            private var hasListScrolled = false

            // Once the page has moved, it goes back up before the list scrolls
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (state.isLeaving) return available
                if (source != NestedScrollSource.UserInput || state.offset <= 0f) return Offset.Zero
                return Offset(0f, state.dragBy(available.y))
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (consumed.y != 0f) hasListScrolled = true
                if (!isEnabled || hasListScrolled || available.y <= 0f) return Offset.Zero
                return Offset(0f, state.dragBy(available.y))
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                hasListScrolled = false // The drag is over
                if (state.offset <= 0f) return Velocity.Zero
                release(available.y)
                return available
            }
        }
    }
    return this
        .onSizeChanged { state.extent = it.height.toFloat() }
        // Sets the page off from what comes into view behind it, which may be the same color
        .drawBehind {
            if (state.offset > 0f) drawRect(Color.Black, alpha = 0.6f * (1f - state.offset / size.height).coerceIn(0f, 1f))
        }
        .offset { IntOffset(0, state.offset.roundToInt()) }
        .graphicsLayer {
            clip = state.offset > 0f
            if (clip) shape = DraggedPageShape
        }
        .nestedScroll(connection)
        .draggable(
            orientation = Orientation.Vertical,
            enabled = enabled,
            state = rememberDraggableState { state.dragBy(it) },
            onDragStopped = { velocity -> release(velocity) }
        )
}
