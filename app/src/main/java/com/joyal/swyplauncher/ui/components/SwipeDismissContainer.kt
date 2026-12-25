package com.joyal.swyplauncher.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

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
    val configuration = LocalConfiguration.current
    val width = with(LocalDensity.current) { configuration.screenWidthDp.dp.toPx() }
    val offset = remember { Animatable(width) }

    LaunchedEffect(Unit) { offset.animateTo(0f, spring(stiffness = Spring.StiffnessLow)) }

    LaunchedEffect(manualDismissTrigger) {
        if (manualDismissTrigger) {
            offset.animateTo(width, tween(300))
            onDismiss()
        }
    }

    Box(
        modifier = Modifier
            .offset { IntOffset(offset.value.roundToInt(), 0) }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta ->
                    val newOffset = (offset.value + delta).coerceAtLeast(0f)
                    scope.launch { offset.snapTo(newOffset) }
                },
                onDragStopped = { velocity ->
                    if (offset.value > width * 0.3f || velocity > 1000f) {
                        offset.animateTo(width, tween(300))
                        onDismiss()
                    } else {
                        offset.animateTo(0f, spring())
                    }
                }
            )
    ) {
        content()
    }
}
