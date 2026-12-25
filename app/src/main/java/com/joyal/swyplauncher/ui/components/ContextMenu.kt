package com.joyal.swyplauncher.ui.components

import android.graphics.Rect as AndroidRect
import android.view.View
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One action of a long-press menu.
 */
internal class ContextMenuAction(
    val label: String,
    val icon: ImageVector,
    val isDestructive: Boolean = false,
    val onClick: () -> Unit
)

/**
 * The "genie" animation of the long-press menus: the menu grows out of its icon on show and
 * collapses back into it on [dismiss], which calls the menu's onDismiss when it is done.
 *
 * The values are read while drawing: by the menu, and by [contextMenuStage] for its glass.
 */
@Stable
internal class GenieMenuAnimation(
    private val scope: CoroutineScope,
    private val onDismiss: () -> Unit
) {
    /** Distance still to travel away from the icon, in px. */
    val slide = Animatable(60f)
    val alpha = Animatable(0f)
    val scaleX = Animatable(0.3f)
    val scaleY = Animatable(0.1f)

    var isDismissing by mutableStateOf(false)
        private set

    suspend fun enter() = coroutineScope {
        val bouncy = spring<Float>(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)
        launch { slide.animateTo(0f, bouncy) }
        launch { alpha.animateTo(1f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)) }
        launch { scaleY.animateTo(1f, bouncy) }
        launch { scaleX.animateTo(1f, bouncy) }
    }

    fun dismiss() {
        if (isDismissing) return
        isDismissing = true
        val exit = spring<Float>(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
        scope.launch {
            launch { slide.animateTo(50f, exit) }
            launch { alpha.animateTo(0f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)) }
            launch { scaleY.animateTo(0.1f, exit) }
            launch { scaleX.animateTo(0.3f, exit) }
            delay(150)
            onDismiss()
        }
    }
}

@Composable
internal fun rememberGenieMenuAnimation(onDismiss: () -> Unit): GenieMenuAnimation {
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    return remember(scope) { GenieMenuAnimation(scope) { currentOnDismiss() } }
}

/** Where the menu is, in the coordinates of the window it was opened from. */
@Stable
internal class ContextMenuGeometry {
    /** The long-pressed grid cell; null until the popup has been positioned once. */
    var anchor by mutableStateOf<IntRect?>(null)

    /** Top left of the popup, which covers the whole visible frame. */
    var origin by mutableStateOf(IntOffset.Zero)

    /** The menu itself, before the genie animation's transform. */
    var bounds by mutableStateOf(Rect.Zero)

    /** The point of [bounds] the genie animation grows out of: the edge facing the icon. */
    var pivot by mutableStateOf(TransformOrigin(0.5f, 1f))

    /** Decided once: a menu that grows later doesn't jump to the icon's other side. */
    var opensAbove: Boolean? = null
}

internal val ContextMenuCornerRadius = 28.dp
private val MenuShape = RoundedCornerShape(ContextMenuCornerRadius)
private val MenuWidth = 316.dp

/** Gap kept between the menu and the edges of the visible screen area. */
private val MenuEdgeMargin = 12.dp

/** Gap between the menu and the grid cell it belongs to. */
private val MenuAnchorGap = 8.dp

// The solid card (blur off): dark, but a step off the pure black sheet so its edge still reads
private val CardColor = Color(0xFF151517)
private val CardRim = Color.White.copy(alpha = 0.09f)

private val ButtonColor = Color.White.copy(alpha = 0.12f)
private val DestructiveButtonColor = Color(0x33FF786E)
private val DestructiveTint = Color(0xFFFF9C93)

/** Actions that share the strip's width evenly; with more, the strip scrolls sideways. */
private const val MAX_EVEN_ACTIONS = 4

/** In a scrolling strip: narrow enough that the fifth action peeks in at the edge. */
private val ScrollingActionWidth = 68.dp

/** In a menu of nothing but a few actions, which is only as wide as they are. */
private val CompactActionWidth = 76.dp
private val StripPadding = 6.dp

/**
 * The long-press menu of an app or app shortcut: [shortcuts] on top (scrolls when the screen is
 * short), a strip of labelled [actions], and the well-known [iconActions] as icons only (a long
 * press shows their name). With only a few [actions] the menu is just as wide as they need. See
 * [GenieMenuPopup] for how it opens.
 */
@Composable
internal fun GenieContextMenu(
    genie: GenieMenuAnimation,
    actions: List<ContextMenuAction>,
    iconActions: List<ContextMenuAction>,
    ready: Boolean = true,
    shortcuts: (@Composable ColumnScope.() -> Unit)? = null
) {
    val isCompact = shortcuts == null && iconActions.isEmpty() && actions.size <= MAX_EVEN_ACTIONS
    // The labels grow with the font size
    val actionWidth = CompactActionWidth * LocalDensity.current.fontScale.coerceAtLeast(1f)
    val menuWidth = if (isCompact) minOf(actionWidth * actions.size + StripPadding * 2, MenuWidth) else MenuWidth
    GenieMenuPopup(genie, menuWidth = menuWidth, ready = ready) {
        if (shortcuts != null) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .animateContentSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 8.dp),
                content = shortcuts
            )
        }
        ActionStrip(actions)
        if (iconActions.isNotEmpty()) IconActionRow(iconActions)
    }
}

/**
 * The frame of the assistant's menus: a popup that grows out of the cell or button it is composed
 * in, above it where there is room.
 *
 * With blur on it is glass, which [contextMenuStage] draws in the window underneath; this then
 * only draws the content. Otherwise it is a solid card; the content is the same on both.
 *
 * @param ready false while the content is still loading: the menu opens once it is true, so it
 *   doesn't grow right after appearing (but it never waits long)
 */
@Composable
internal fun GenieMenuPopup(
    genie: GenieMenuAnimation,
    menuWidth: Dp = MenuWidth,
    ready: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val view = LocalView.current
    val stage = LocalContextMenuStage.current
    val isGlass = stage?.isGlass == true
    val geometry = remember { ContextMenuGeometry() }
    val positionProvider = remember(view, geometry) { VisibleFramePositionProvider(view, geometry) }

    if (stage != null) {
        DisposableEffect(stage, genie, geometry) {
            val menu = OpenContextMenu(genie, geometry)
            stage.menu = menu
            onDispose { stage.close(menu) }
        }
    }

    LaunchedEffect(genie, ready) {
        if (!ready) delay(MAX_CONTENT_WAIT_MS)
        genie.enter()
    }

    // The popup covers the visible frame and the menu is laid out inside it, so growing the menu
    // ("more shortcuts") animates as plain layout instead of resizing a window every frame.
    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = genie::dismiss,
        properties = PopupProperties(
            focusable = !genie.isDismissing, // Release focus when dismissing
            dismissOnBackPress = !genie.isDismissing,
            dismissOnClickOutside = !genie.isDismissing
        )
    ) {
        Layout(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(genie) { detectTapGestures { genie.dismiss() } },
            content = {
                Column(
                    modifier = Modifier
                        .graphicsLayer {
                            alpha = genie.alpha.value.coerceIn(0f, 1f)
                            scaleX = genie.scaleX.value
                            scaleY = genie.scaleY.value
                            transformOrigin = geometry.pivot
                            translationY = genie.slide.value * geometry.pivot.slideDirection
                        }
                        .then(
                            if (isGlass) Modifier else Modifier
                                .shadow(16.dp, MenuShape)
                                .background(CardColor, MenuShape)
                                .border(1.dp, CardRim, MenuShape)
                        )
                        .clip(MenuShape)
                        // Taps between the buttons must not reach the dismissing background
                        .pointerInput(Unit) { detectTapGestures { } }
                ) { content() }
            }
        ) { measurables, constraints ->
            val margin = MenuEdgeMargin.roundToPx()
            val width = menuWidth.roundToPx()
                .coerceAtMost(constraints.maxWidth - 2 * margin).coerceAtLeast(0)
            val menu = measurables.first().measure(
                Constraints(
                    minWidth = width,
                    maxWidth = width,
                    maxHeight = (constraints.maxHeight - 2 * margin).coerceAtLeast(0)
                )
            )
            layout(constraints.maxWidth, constraints.maxHeight) {
                val origin = geometry.origin
                val anchor = geometry.anchor?.translate(-origin) ?: return@layout
                val preferredX = when {
                    // In the middle of something wider than itself, like a card
                    width < anchor.width -> anchor.center.x - width / 2
                    layoutDirection == LayoutDirection.Ltr -> anchor.left
                    else -> anchor.right - width
                }
                val x = preferredX
                    .coerceIn(margin, (constraints.maxWidth - margin - width).coerceAtLeast(margin))

                // Above the icon, within reach of the thumb; below it only when it fits just there
                val gap = MenuAnchorGap.roundToPx()
                val roomAbove = anchor.top - gap - margin
                val roomBelow = constraints.maxHeight - anchor.bottom - gap - margin
                val above = geometry.opensAbove
                    ?: (menu.height <= roomAbove || roomAbove >= roomBelow)
                        .also { if (ready) geometry.opensAbove = it }
                val y = (if (above) anchor.top - gap - menu.height else anchor.bottom + gap)
                    .coerceIn(
                        margin,
                        (constraints.maxHeight - margin - menu.height).coerceAtLeast(margin)
                    )

                geometry.pivot = TransformOrigin(
                    ((anchor.center.x - x).toFloat() / width.coerceAtLeast(1)).coerceIn(0f, 1f),
                    if (above) 1f else 0f
                )
                geometry.bounds = Rect(
                    (origin + IntOffset(x, y)).toOffset(),
                    IntSize(menu.width, menu.height).toSize()
                )
                menu.place(x, y)
            }
        }
    }
}

private const val MAX_CONTENT_WAIT_MS = 150L

/** The menu slides away from its icon: up when it opens above it, down when below. */
internal val TransformOrigin.slideDirection: Float get() = if (pivotFractionY > 0.5f) 1f else -1f

/** Places the popup over the visible frame and notes where that and the anchor are. */
private class VisibleFramePositionProvider(
    private val view: View,
    private val geometry: ContextMenuGeometry
) : PopupPositionProvider {
    private val frame = AndroidRect()
    private val windowOrigin = IntArray(2)

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        // Visible frame (screen coordinates) → this window's coordinates, which both
        // anchorBounds and the popup's position use.
        view.getWindowVisibleDisplayFrame(frame)
        view.rootView.getLocationOnScreen(windowOrigin)
        val origin = IntOffset(frame.left - windowOrigin[0], frame.top - windowOrigin[1])
        geometry.anchor = anchorBounds
        geometry.origin = origin
        return origin
    }
}

/** The labelled actions: spread evenly while they fit, scrolling sideways once they don't. */
@Composable
private fun ActionStrip(actions: List<ContextMenuAction>) {
    val scrolls = actions.size > MAX_EVEN_ACTIONS
    val scrollState = rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (scrolls) Modifier.sideFade(scrollState).horizontalScroll(scrollState) else Modifier
            )
            .padding(horizontal = StripPadding, vertical = 4.dp)
    ) {
        actions.forEach { action ->
            Column(
                modifier = Modifier
                    .then(if (scrolls) Modifier.width(ScrollingActionWidth) else Modifier.weight(1f))
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(role = Role.Button, onClick = action.onClick)
                    .heightIn(min = 74.dp)
                    .padding(horizontal = 2.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.size(44.dp).background(ButtonColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    ActionIcon(action, contentDescription = null)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = action.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.95f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** The actions everyone knows by their icon. */
@Composable
private fun IconActionRow(actions: List<ContextMenuAction>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        actions.forEach { action ->
            // The tooltip doesn't pass a weight on to the row, so its own box carries it
            Box(Modifier.weight(1f)) {
                TooltipAbove(text = action.label) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(if (action.isDestructive) DestructiveButtonColor else ButtonColor)
                            .clickable(role = Role.Button, onClick = action.onClick),
                        contentAlignment = Alignment.Center
                    ) {
                        ActionIcon(action, contentDescription = action.label)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionIcon(action: ContextMenuAction, contentDescription: String?) {
    Icon(
        imageVector = action.icon,
        contentDescription = contentDescription,
        tint = if (action.isDestructive) DestructiveTint else Color.White,
        modifier = Modifier.size(22.dp)
    )
}

/** Fades the content out at a side it can still be scrolled towards. */
private fun Modifier.sideFade(state: ScrollState): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val fade = 36.dp.toPx() / size.width
        // How far each end is scrolled away from, 0..1: the fade eases in over its own width
        val left = (state.value / (fade * size.width)).coerceIn(0f, 1f)
        val right = ((state.maxValue - state.value) / (fade * size.width)).coerceIn(0f, 1f)
        val (before, after) = if (layoutDirection == LayoutDirection.Ltr) left to right else right to left
        drawRect(
            brush = Brush.horizontalGradient(
                0f to Color.Black.copy(alpha = 1f - before),
                fade to Color.Black,
                1f - fade to Color.Black,
                1f to Color.Black.copy(alpha = 1f - after)
            ),
            blendMode = BlendMode.DstIn
        )
    }
