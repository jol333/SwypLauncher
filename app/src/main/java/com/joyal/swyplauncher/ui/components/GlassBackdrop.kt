package com.joyal.swyplauncher.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp

/**
 * What a floating glass panel (the selection bar) shows blurred through it: the content under
 * it, recorded into [layer] by [glassBackdropSource] while [GlassBackdrop.isRecording] says so.
 *
 * The source's draw is re-recorded only when it is invalidated itself; the scrolling grids and
 * their cells have layers of their own, which the recording only references, so it stays live
 * for the cost of re-issuing a few draw calls. The blur runs on the panel's own small layer.
 */
@Stable
class GlassBackdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var sourceCoordinates: LayoutCoordinates? = null
}

@Composable
fun rememberGlassBackdrop(): GlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdrop(layer) }
}

/**
 * Records this content into [backdrop] while [isRecording] returns true (read in the draw phase,
 * so turning it on or off redraws this node only). Must not contain the glass panel itself.
 */
fun Modifier.glassBackdropSource(backdrop: GlassBackdrop, isRecording: () -> Boolean): Modifier =
    this
        .onGloballyPositioned { backdrop.sourceCoordinates = it }
        .drawWithContent {
            if (isRecording()) {
                backdrop.layer.record { this@drawWithContent.drawContent() }
                drawLayer(backdrop.layer)
            } else {
                drawContent()
            }
        }

private val GlassBlurRadius = 28.dp

/**
 * The blurred backdrop, filling the panel it is placed in (put it first, under the panel's tint
 * and content, inside the panel's clip). Draws nothing until the source has recorded.
 */
@Composable
internal fun BoxScope.GlassBackdropLayer(backdrop: GlassBackdrop, modifier: Modifier = Modifier) {
    // Where this panel sits in the source: state, so the blurred image follows the panel while
    // it slides in (one draw per moved frame, only while it moves)
    var offset by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = modifier
            .matchParentSize()
            .onGloballyPositioned { coordinates ->
                val source = backdrop.sourceCoordinates
                if (source != null && source.isAttached && coordinates.isAttached) {
                    offset = source.localPositionOf(coordinates, Offset.Zero)
                }
            }
            .graphicsLayer {
                val radius = GlassBlurRadius.toPx()
                renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
                clip = true
            }
            .drawBehind {
                translate(-offset.x, -offset.y) { drawLayer(backdrop.layer) }
            }
    )
}
