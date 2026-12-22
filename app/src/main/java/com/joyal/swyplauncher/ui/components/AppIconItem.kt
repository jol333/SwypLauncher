package com.joyal.swyplauncher.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.AppInfo
import com.joyal.swyplauncher.ui.util.AppIconFetcher
import kotlinx.coroutines.launch

@Composable
fun AppIconItem(
    app: AppInfo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showBadge: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    showContextMenu: Boolean = false,
    onDismissMenu: () -> Unit = {},
    onHide: () -> Unit = {},
    // False for a hidden app shown in search results: the menu then offers "Unhide" instead
    showHideOption: Boolean = true,
    onUnhide: () -> Unit = {},
    onAddShortcut: (() -> Unit)? = null,
    onAddGesture: (() -> Unit)? = null,
    cornerRadiusPercent: Float = 0.85f,
    // Multi-select: the caller routes taps to selection; this only draws the selected state
    selectionMode: Boolean = false,
    selected: Boolean = false
) {
    val context = LocalContext.current
    // Calculate corner radius: 0% = 0dp (square), 100% = 28dp (circle, half of icon size)
    val maxRadius = 28.dp
    val cornerRadius = maxRadius * cornerRadiusPercent

    // Built once per app rather than on every recomposition of the grid cell. The key changes
    // (and the icon reloads) when an icon pack is applied or an icon is picked for an app.
    val iconKey = AppIconFetcher.memoryCacheKey(app)
    val iconRequest = remember(app, context, iconKey) {
        ImageRequest.Builder(context)
            .data(app) // Pass the AppInfo object directly
            .size(168) // 3x size for high-DPI screens (56dp * 3)
            .memoryCacheKey(iconKey) // Stable cache key
            .build()
    }

    // Icon scale animation state
    val iconScale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()

    // 0 = not selected, 1 = selected. Only exists in selection mode, and is read in the draw
    // phase, so animating it never recomposes the cell.
    val selectionProgress = if (selectionMode) {
        animateFloatAsState(
            targetValue = if (selected) 1f else 0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "selection"
        )
    } else null
    
    // Animate icon scale when menu appears/disappears
    LaunchedEffect(showContextMenu) {
        if (showContextMenu) {
            // Dramatic bounce back with slower, more expressive spring
            iconScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow // Slower, more dramatic
                )
            )
        } else {
            // Reset to normal when menu is dismissed
            iconScale.snapTo(1f)
        }
    }

    val selectedStateLabel = if (selected) stringResource(R.string.selected) else null
    // The gesture detector below is installed once per cell; read the latest callbacks so a
    // cell composed before selection mode started selects instead of launching.
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val currentSelectionMode by rememberUpdatedState(selectionMode)

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(72.dp)
                .then(
                    if (selectionMode) {
                        Modifier.semantics {
                            this.selected = selected
                            selectedStateLabel?.let { stateDescription = it }
                        }
                    } else Modifier
                )
                .pointerInput(Unit) {
                    var wasLongPress = false
                    
                    detectTapGestures(
                        onPress = {
                            wasLongPress = false
                            
                            // Shrink icon on press
                            scope.launch {
                                iconScale.animateTo(
                                    targetValue = 0.85f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                            
                            val released = tryAwaitRelease()
                            if (released && !wasLongPress) {
                                // Quick tap - restore scale and trigger onClick
                                scope.launch {
                                    iconScale.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                                currentOnClick()
                            }
                        },
                        onLongPress = {
                            wasLongPress = true
                            // Long press triggers context menu
                            // Icon will bounce back when showContextMenu becomes true
                            currentOnLongClick?.invoke()
                            // No menu opens in selection mode, so nothing else restores the scale
                            if (currentSelectionMode) scope.launch { iconScale.animateTo(1f) }
                        }
                    )
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // App icon with optional badge
            BadgedBox(
                badge = {
                    if (showBadge) {
                        Badge(
                            containerColor = Color.Red,
                            contentColor = Color.Red
                        )
                    }
                }
            ) {
                Box {
                    AsyncImage(
                        model = iconRequest,
                        contentDescription = app.label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(56.dp)
                            .contextMenuIcon(showContextMenu && !selectionMode, cornerRadius)
                            .graphicsLayer {
                                // A selected icon eases back a little to make room for its check
                                val selectionScale = 1f - 0.14f * (selectionProgress?.value ?: 0f)
                                scaleX = iconScale.value * selectionScale
                                scaleY = iconScale.value * selectionScale
                            }
                            .clip(RoundedCornerShape(cornerRadius))
                    )
                    if (selectionProgress != null) {
                        SelectionCheck(
                            progress = { selectionProgress.value },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 4.dp, y = (-4).dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // App label
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(72.dp)
            )
        }

        if (showContextMenu && !selectionMode) {
            val iconPicker = LocalAppIconPicker.current?.takeIf { it.isAvailable }
            AppContextMenu(
                app = app,
                onDismiss = onDismissMenu,
                onHide = onHide,
                onUnhide = onUnhide,
                showHideOption = showHideOption,
                onAddShortcut = onAddShortcut,
                onAddGesture = onAddGesture,
                onChangeIcon = iconPicker?.let { picker -> { picker.open(app) } },
                cornerRadiusPercent = cornerRadiusPercent
            )
        }
    }
}

/**
 * The round check on an app icon in selection mode: an empty ring when not selected, a filled
 * check when selected. [progress] (0..1) is read only while drawing, so the toggle animation
 * runs without recomposing the cell.
 */
@Composable
private fun SelectionCheck(progress: () -> Float, modifier: Modifier = Modifier) {
    val fill = MaterialTheme.colorScheme.primary
    val checkTint = MaterialTheme.colorScheme.onPrimary
    Box(
        modifier = modifier
            .size(22.dp)
            .drawBehind {
                val raw = progress()
                val p = raw.coerceIn(0f, 1f)
                val radius = size.minDimension / 2f
                // Ring: a dark disc behind it keeps it visible on light icons
                drawCircle(Color.Black.copy(alpha = 0.45f * (1f - p)), radius)
                drawCircle(
                    Color.White.copy(alpha = 0.85f * (1f - p)),
                    radius - 1.dp.toPx(),
                    style = Stroke(width = 1.5.dp.toPx())
                )
                // Selected: the fill grows out of the centre, overshooting a touch with the spring
                drawCircle(fill, radius * raw.coerceAtLeast(0f))
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = checkTint,
            modifier = Modifier
                .size(15.dp)
                .graphicsLayer {
                    val p = progress()
                    alpha = p.coerceIn(0f, 1f)
                    scaleX = p
                    scaleY = p
                }
        )
    }
}
