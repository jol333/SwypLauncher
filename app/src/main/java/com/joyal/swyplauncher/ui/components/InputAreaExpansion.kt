package com.joyal.swyplauncher.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/**
 * Height at the bottom of the sheet taken by the "Show all apps" button and the space under it.
 * Handwriting mode's "Recognized / Undo / Clear" row is as tall, so the two swap in place.
 */
val ShowAllAppsClearance: Dp = 64.dp

/**
 * How far a mode's input area (the handwriting canvas, the voice controls) has grown into the
 * space the app list would take: 1 while the list is deferred ("load entire app list on open" is
 * off) and there are no results to show, 0 otherwise. It changes on every frame of the
 * animation, so read it in the layout or draw phase only.
 */
@Composable
fun animateInputAreaExpansion(expanded: Boolean): State<Float> = animateFloatAsState(
    targetValue = if (expanded) 1f else 0f,
    // No bounce: the area must never outgrow the sheet
    animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow),
    label = "inputAreaExpansion"
)

/**
 * For a first child of a Column: at an [expansion] of 1 it takes the whole height left and
 * centers its content in it, above [bottomClearance]; at 0 it wraps its content.
 */
fun Modifier.expandAndCenter(expansion: State<Float>, bottomClearance: Dp): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minHeight = 0))
        val fullHeight =
            if (constraints.hasBoundedHeight) constraints.maxHeight else placeable.height
        val centeredY = ((fullHeight - bottomClearance.roundToPx() - placeable.height) / 2)
            .coerceAtLeast(0)
        val fraction = expansion.value
        layout(placeable.width, lerp(placeable.height, fullHeight, fraction)) {
            placeable.place(0, lerp(0, centeredY, fraction))
        }
    }
