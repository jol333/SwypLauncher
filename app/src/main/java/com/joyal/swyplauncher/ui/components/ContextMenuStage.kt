package com.joyal.swyplauncher.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntSize
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * What the assistant's window shows for an open long-press menu ([GenieContextMenu]): everything
 * but the pressed icon steps back behind a scrim, and with blur on the menu's glass.
 *
 * The glass has to be drawn here and not in the menu's own popup window. The home screen behind
 * the assistant is already blurred by the system, so what is missing is the assistant's own
 * content: this draws it blurred under the menu instead of sharp, which the popup couldn't undo.
 *
 * One instance per assistant, reached through [LocalContextMenuStage].
 */
@Stable
class ContextMenuStage {
    /** Glass menus (blur on and supported right now) instead of solid ones. */
    var isGlass by mutableStateOf(false)

    internal var menu by mutableStateOf<OpenContextMenu?>(null)
    internal var icon by mutableStateOf<PressedIcon?>(null)

    /** Ignored when another menu has been opened since. */
    internal fun close(menu: OpenContextMenu) {
        if (this.menu === menu) {
            this.menu = null
            icon = null
        }
    }
}

internal class OpenContextMenu(val genie: GenieMenuAnimation, val geometry: ContextMenuGeometry)

/** The long-pressed icon, in window coordinates. */
internal data class PressedIcon(val bounds: Rect, val cornerRadius: Dp)

val LocalContextMenuStage = staticCompositionLocalOf<ContextMenuStage?> { null }

/** Put on an icon: while its menu [isOpen], the scrim leaves the icon out. */
@Composable
internal fun Modifier.contextMenuIcon(isOpen: Boolean, cornerRadius: Dp): Modifier {
    val stage = LocalContextMenuStage.current
    if (stage == null || !isOpen) return this
    return onGloballyPositioned { stage.icon = PressedIcon(it.boundsInWindow(), cornerRadius) }
}

/**
 * Draws [stage]'s scrim and glass over this content, which must be all of the window's content.
 * Costs nothing while no menu is open: the menu's state is read in the draw phase only, and the
 * layers are created the first time glass is drawn.
 */
fun Modifier.contextMenuStage(stage: ContextMenuStage): Modifier = this then StageElement(stage)

private data class StageElement(val stage: ContextMenuStage) : ModifierNodeElement<StageNode>() {
    override fun create() = StageNode(stage)
    override fun update(node: StageNode) {
        node.stage = stage
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "contextMenuStage"
    }
}

private class StageNode(var stage: ContextMenuStage) : Modifier.Node(), DrawModifierNode {
    private var contentLayer: GraphicsLayer? = null
    private var blurLayer: GraphicsLayer? = null
    private val panel = Path()
    private val iconHole = Path()

    override fun onDetach() {
        val context = requireGraphicsContext()
        contentLayer?.let(context::releaseGraphicsLayer)
        blurLayer?.let(context::releaseGraphicsLayer)
        contentLayer = null
        blurLayer = null
    }

    override fun ContentDrawScope.draw() {
        val menu = stage.menu
        if (menu == null) {
            drawContent()
            return
        }
        val shown = menu.genie.alpha.value.coerceIn(0f, 1f)
        val origin = requireLayoutCoordinates().positionInWindow()

        iconHole.rewind()
        stage.icon?.let { icon ->
            val radius = CornerRadius(icon.cornerRadius.toPx())
            iconHole.addRoundRect(RoundRect(icon.bounds.translate(-origin), radius))
        }

        val bounds = menu.geometry.bounds.translate(-origin)
        if (!stage.isGlass || bounds.isEmpty) {
            drawContent()
            drawScrim(SOLID_SCRIM * shown)
            return
        }

        val context = requireGraphicsContext()
        val content = contentLayer ?: context.createGraphicsLayer().also { contentLayer = it }
        val blurred = blurLayer ?: context.createGraphicsLayer().also { blurLayer = it }
        content.record { this@draw.drawContent() }

        val glass = menu.genie.transform(bounds, menu.geometry)
        val corner = ContextMenuCornerRadius.toPx()
        panel.rewind()
        panel.addRoundRect(
            RoundRect(glass, CornerRadius(corner * menu.genie.scaleX.value, corner * menu.genie.scaleY.value))
        )

        clipPath(panel, ClipOp.Difference) {
            drawLayer(content)
            drawScrim(GLASS_SCRIM * shown)
        }

        // Only the part under the menu is blurred. The radius follows the fade, so the content
        // comes back into focus as the menu goes instead of snapping back at the end.
        val radius = GlassBlurRadius.toPx() * shown
        blurred.clip = true
        blurred.renderEffect =
            if (radius >= 1f) BlurEffect(radius, radius, TileMode.Clamp) else null
        // The animation slides and overshoots past the menu's resting place, and any part of the
        // panel this left out would show the bare window background
        val area = Rect(
            left = floor(min(bounds.left, glass.left)),
            top = floor(min(bounds.top, glass.top)),
            right = ceil(max(bounds.right, glass.right)),
            bottom = ceil(max(bounds.bottom, glass.bottom))
        )
        blurred.record(size = area.size.roundToIntSize()) {
            translate(-area.left, -area.top) { drawLayer(content) }
        }
        clipPath(panel) {
            translate(area.left, area.top) { drawLayer(blurred) }
            drawRect(Color.Black, alpha = GLASS_SCRIM * shown)
            drawRect(
                brush = Brush.verticalGradient(GlassTint, startY = glass.top, endY = glass.bottom),
                topLeft = glass.topLeft,
                size = glass.size,
                alpha = shown
            )
            // Stroked on the clip's edge, so half of it shows: a 1dp rim
            drawPath(
                path = panel,
                brush = Brush.verticalGradient(GlassRim, startY = glass.top, endY = glass.bottom),
                alpha = shown,
                style = Stroke(2.dp.toPx())
            )
        }
    }

    private fun DrawScope.drawScrim(alpha: Float) {
        clipPath(iconHole, ClipOp.Difference) { drawRect(Color.Black, alpha = alpha) }
    }
}

/** [bounds] as the genie animation currently shows them; mirrors the menu's graphicsLayer. */
private fun GenieMenuAnimation.transform(bounds: Rect, geometry: ContextMenuGeometry): Rect {
    val pivot = geometry.pivot
    val x = bounds.left + bounds.width * pivot.pivotFractionX
    val y = bounds.top + bounds.height * pivot.pivotFractionY
    val slideY = slide.value * pivot.slideDirection
    return Rect(
        left = x + (bounds.left - x) * scaleX.value,
        top = y + (bounds.top - y) * scaleY.value + slideY,
        right = x + (bounds.right - x) * scaleX.value,
        bottom = y + (bounds.bottom - y) * scaleY.value + slideY
    )
}

private val GlassBlurRadius = 28.dp
private const val SOLID_SCRIM = 0.5f
private const val GLASS_SCRIM = 0.3f

// Dense enough for white text over a white wallpaper, lighter at the top like light on glass
private val GlassTint = listOf(Color(0xFF444654).copy(alpha = 0.55f), Color(0xFF30313A).copy(alpha = 0.6f))
private val GlassRim = listOf(Color.White.copy(alpha = 0.2f), Color.White.copy(alpha = 0.07f))
