package com.joyal.swyplauncher.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.CustomGesture
import com.joyal.swyplauncher.domain.model.InkPoint
import com.joyal.swyplauncher.domain.model.InkStroke
import com.joyal.swyplauncher.ui.viewmodel.LauncherViewModel
import com.joyal.swyplauncher.util.GestureRecognizer

/**
 * Names a new category for the selected apps, or moves them to one that exists (its chip fills
 * the name in). [canReset] adds a way back to the apps' own categories.
 */
@Composable
fun MoveToCategoryDialog(
    appCount: Int,
    categories: List<String>,
    canReset: Boolean,
    onConfirm: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val trimmed = name.trim()
    val existing = categories.firstOrNull { it.equals(trimmed, ignoreCase = true) }
    val canConfirm = trimmed.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.CreateNewFolder, contentDescription = null) },
        title = { Text(stringResource(R.string.new_category_title)) },
        text = {
            Column {
                Text(
                    text = pluralStringResource(R.plurals.new_category_message, appCount, appCount),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(LauncherViewModel.MAX_CATEGORY_NAME_LENGTH) },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.category_name_placeholder)) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { if (canConfirm) onConfirm(trimmed) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
                FocusOnShow(focusRequester)
                if (categories.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.or_move_to),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(end = 8.dp)
                    ) {
                        items(categories, key = { it }) { category ->
                            FilterChip(
                                selected = category == existing,
                                onClick = { name = category },
                                label = { Text(category) }
                            )
                        }
                    }
                }
                if (canReset) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = onReset,
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        Icon(
                            Icons.Outlined.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.reset_to_own_categories))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = canConfirm, onClick = { onConfirm(trimmed) }) {
                Text(stringResource(if (existing != null) R.string.move else R.string.create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/**
 * Sets a magic word for the selected apps. [existingAppCount] says how many apps a word already
 * shows: the selection is then added to them, which the dialog says before saving.
 */
@Composable
fun MagicWordDialog(
    appCount: Int,
    existingAppCount: (String) -> Int,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var word by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val trimmed = word.trim()
    val canConfirm = LauncherViewModel.isValidMagicWord(trimmed)
    val alreadyShows = remember(trimmed) { existingAppCount(trimmed) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Outlined.Label, contentDescription = null) },
        title = { Text(stringResource(R.string.set_a_shortcut)) },
        text = {
            Column {
                Text(
                    text = pluralStringResource(R.plurals.magic_word_bulk_message, appCount, appCount),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = word,
                    onValueChange = { word = LauncherViewModel.sanitizeMagicWordInput(it) },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.magic_word_placeholder)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (canConfirm) onConfirm(trimmed) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
                FocusOnShow(focusRequester)
                if (alreadyShows > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = pluralStringResource(
                            R.plurals.magic_word_exists_merge, alreadyShows, trimmed, alreadyShows
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = canConfirm, onClick = { onConfirm(trimmed) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/**
 * Focuses the dialog's text field and brings up the keyboard once it is shown. Composed inside
 * the dialog's own content, after the field, so the requester is attached when this runs.
 */
@Composable
private fun FocusOnShow(focusRequester: FocusRequester) {
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }
}

private sealed interface GestureCheck {
    data object Empty : GestureCheck
    data object TooSmall : GestureCheck
    data object Ok : GestureCheck
    data class Conflict(val gesture: CustomGesture) : GestureCheck
}

/**
 * Records one stroke as a gesture for the selected apps. Single stroke on purpose: handwriting
 * search only tries gestures against a single-stroke drawing. A new stroke replaces the last.
 * A shape too close to a saved gesture can't be saved alongside it (neither would match any
 * more), so that case offers adding the apps to the existing gesture instead.
 */
@Composable
fun GestureRecorderDialog(
    appCount: Int,
    // Set when it is for a single app, which is then named instead of counted
    appName: String?,
    findConflict: (InkStroke) -> CustomGesture?,
    onSave: (InkStroke) -> Unit,
    onAddToExisting: (CustomGesture) -> Unit,
    onDismiss: () -> Unit
) {
    val points = remember { mutableStateListOf<Offset>() }
    var stroke by remember { mutableStateOf<InkStroke?>(null) }
    var check by remember { mutableStateOf<GestureCheck>(GestureCheck.Empty) }
    val density = LocalDensity.current
    val minShapePx = with(density) { 48.dp.toPx() }
    val strokeWidthPx = with(density) { 6.dp.toPx() }
    val ink = MaterialTheme.colorScheme.primary
    // The canvas is square and as wide as the dialog, but never taller than ~40% of the sheet's
    // window (read here, outside the dialog's own window), so landscape keeps the buttons on screen
    val maxCanvasSide = with(density) { (LocalWindowInfo.current.containerSize.height * 0.4f).toDp() }
        .coerceAtLeast(160.dp)

    fun finishStroke() {
        if (points.size < 2) {
            points.clear(); stroke = null; check = GestureCheck.Empty
            return
        }
        val width = points.maxOf { it.x } - points.minOf { it.x }
        val height = points.maxOf { it.y } - points.minOf { it.y }
        val now = System.currentTimeMillis()
        val recorded = InkStroke(points.mapIndexed { i, p -> InkPoint(p.x, p.y, now + i) })
        stroke = recorded
        check = when {
            maxOf(width, height) < minShapePx ||
                GestureRecognizer.normalize(listOf(recorded)).size != GestureRecognizer.N ->
                GestureCheck.TooSmall
            else -> findConflict(recorded)?.let { GestureCheck.Conflict(it) } ?: GestureCheck.Ok
        }
    }

    fun redraw() {
        points.clear(); stroke = null; check = GestureCheck.Empty
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.widthIn(max = 400.dp)
        ) {
            // Scrolls when the screen is short (landscape). Strokes still draw: the canvas
            // consumes its drags before the scroll sees them.
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp)
            ) {
                Icon(
                    Icons.Outlined.Gesture,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.new_gesture),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (appName != null) stringResource(R.string.gesture_app_message, appName)
                    else pluralStringResource(R.plurals.gesture_bulk_message, appCount, appCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val side = minOf(maxWidth, maxCanvasSide)
                    Box(
                        modifier = Modifier
                            .size(side)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF0E0E0E))
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        // One stroke per gesture: starting another replaces it
                                        points.clear()
                                        stroke = null
                                        check = GestureCheck.Empty
                                        points.add(offset)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        points.add(change.position)
                                    },
                                    onDragEnd = { finishStroke() },
                                    onDragCancel = { finishStroke() }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (points.isEmpty()) {
                            Text(
                                text = stringResource(R.string.gesture_canvas_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.35f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            if (points.size > 1) {
                                val path = Path().apply {
                                    moveTo(points[0].x, points[0].y)
                                    for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
                                }
                                drawPath(
                                    path = path,
                                    color = ink,
                                    style = Stroke(
                                        width = strokeWidthPx,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                val current = check
                Text(
                    text = when (current) {
                        GestureCheck.Empty -> stringResource(R.string.gesture_single_stroke_hint)
                        GestureCheck.TooSmall -> stringResource(R.string.gesture_shape_too_small)
                        GestureCheck.Ok -> stringResource(R.string.gesture_canvas_hint_drawn)
                        is GestureCheck.Conflict -> stringResource(R.string.gesture_conflict)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when (current) {
                        GestureCheck.TooSmall, is GestureCheck.Conflict -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                    if (stroke != null) {
                        TextButton(onClick = ::redraw) { Text(stringResource(R.string.redraw)) }
                    }
                    when (current) {
                        is GestureCheck.Conflict -> TextButton(
                            onClick = { onAddToExisting(current.gesture) }
                        ) { Text(stringResource(R.string.add_to_that_gesture)) }

                        else -> TextButton(
                            enabled = current == GestureCheck.Ok,
                            onClick = { stroke?.let(onSave) }
                        ) { Text(stringResource(R.string.save)) }
                    }
                }
            }
        }
    }
}
