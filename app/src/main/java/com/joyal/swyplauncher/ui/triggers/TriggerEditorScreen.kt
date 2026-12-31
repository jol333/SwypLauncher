package com.joyal.swyplauncher.ui.triggers

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.InkPoint
import com.joyal.swyplauncher.domain.model.InkStroke
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.NormalizedPoint
import com.joyal.swyplauncher.domain.model.TargetProblem
import com.joyal.swyplauncher.ui.targets.PrimaryButton
import com.joyal.swyplauncher.ui.targets.TargetIcon
import com.joyal.swyplauncher.ui.targets.targetSubtitle
import com.joyal.swyplauncher.ui.targets.targetTitle
import com.joyal.swyplauncher.ui.theme.BentoColors
import com.joyal.swyplauncher.ui.settings.BentoTypography
import com.joyal.swyplauncher.ui.util.smoothPath
import kotlinx.coroutines.launch

private val PaperShape = RoundedCornerShape(24.dp)

/**
 * One sentence to fill in: "When I type ___, show ___". The second half uses the same cells the
 * assistant will show, so what is on screen here is what comes up later.
 */
@Composable
fun TriggerEditorScreen(
    viewModel: TriggersViewModel,
    kind: TriggerKind,
    draft: TriggerDraft,
    askToDelete: Boolean,
    onLeave: () -> Unit,
    onSave: (OnTaken) -> Unit
) {
    var isAskingToDelete by rememberSaveable { mutableStateOf(false) }
    fun delete() {
        viewModel.triggers.value.find { it.ref == draft.original }?.let(viewModel::delete)
        viewModel.closeEditor()
    }
    val problems by viewModel.problems.collectAsState()
    val issue by viewModel.issue.collectAsState()
    val message by viewModel.message.collectAsState()
    TriggerEditor(
        kind = kind,
        draft = draft,
        problems = problems,
        issue = issue,
        message = message?.let { stringResource(it) },
        cornerRadius = viewModel.cornerRadius,
        onLeave = onLeave,
        onSave = onSave,
        onDelete = { if (askToDelete) isAskingToDelete = true else delete() },
        onWord = viewModel::setWord,
        onStroke = viewModel::setStroke,
        onRedraw = viewModel::clearShape,
        onAdd = viewModel::openAdd,
        onItem = { viewModel.openSheet(EditorSheet.Item(it.key)) },
        onDismissIssue = viewModel::dismissIssue
    )
    if (isAskingToDelete) {
        AlertDialog(
            onDismissRequest = { isAskingToDelete = false },
            title = {
                Text(stringResource(if (kind == TriggerKind.WORD) R.string.delete_word_title else R.string.delete_gesture_title))
            },
            confirmButton = {
                TextButton(onClick = { isAskingToDelete = false; delete() }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { isAskingToDelete = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
internal fun TriggerEditor(
    kind: TriggerKind,
    draft: TriggerDraft,
    problems: Map<String, TargetProblem>,
    issue: SaveIssue?,
    message: String?,
    cornerRadius: Float,
    onLeave: () -> Unit,
    onSave: (OnTaken) -> Unit,
    onDelete: () -> Unit,
    onWord: (String) -> Unit,
    onStroke: (InkStroke) -> Boolean,
    onRedraw: () -> Unit,
    onAdd: () -> Unit,
    onItem: (LaunchTarget) -> Unit,
    onDismissIssue: () -> Unit
) {
    val isNew = draft.original == null
    val window = LocalWindowInfo.current.containerSize
    val isLandscape = window.width > window.height
    // With the keyboard open there is only room for the word itself
    val isShort = isShortWindow()
    val gridState = rememberLazyGridState()
    val heroState = rememberScrollState()
    val shrink = remember { CanvasShrink() }
    // Rejected: a short shake, on the part that needs changing
    val shake = remember { Animatable(0f) }
    val isShrinking by remember { derivedStateOf { shrink.progress < 1f } }
    val scope = rememberCoroutineScope()
    fun save() {
        onSave(OnTaken.ASK)
        scope.launch { shake.shake() }
        // What is missing is said at the top, next to where it goes
        scope.launch { heroState.animateScrollTo(0) }
        scope.launch { gridState.animateScrollToItem(0) }
    }
    val hero: @Composable () -> Unit = {
        TriggerHero(kind, draft, issue, shrink, { shake.value }, onWord, onStroke, onRedraw, onSave)
    }

    Column(
        Modifier.fillMaxSize().background(BentoColors.BackgroundDark)
            .statusBarsPadding().navigationBarsPadding().pageImePadding()
    ) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onLeave) {
                Icon(Icons.Rounded.Close, stringResource(R.string.close), tint = Color.White)
            }
            Text(
                text = stringResource(
                    when {
                        kind == TriggerKind.WORD -> if (isNew) R.string.new_shortcut else R.string.edit_shortcut
                        else -> if (isNew) R.string.new_gesture else R.string.edit_gesture
                    }
                ),
                style = BentoTypography.titleMedium, color = Color.White,
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            )
            if (!isNew) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.Delete, stringResource(R.string.delete), tint = BentoColors.TextSecondary)
                }
            }
            if (isShort) PrimaryButton(stringResource(R.string.save), ::save, Modifier.width(160.dp).padding(horizontal = 8.dp))
        }

        Box(Modifier.weight(1f)) {
            Row(Modifier.fillMaxSize()) {
                if (isLandscape) {
                    Column(
                        Modifier.weight(0.45f).fillMaxHeight().verticalScroll(heroState).padding(start = 24.dp),
                        verticalArrangement = Arrangement.Center
                    ) { hero() }
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(88.dp),
                    state = gridState,
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(0.55f).fillMaxHeight()
                ) {
                    item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            if (!isLandscape) hero()
                            SentenceLabel(stringResource(R.string.editor_show))
                            AnimatedVisibility(issue == SaveIssue.NoTargets) {
                                IssueText(stringResource(R.string.issue_no_targets))
                            }
                        }
                    }
                    // Each cell sliding on its own would trail behind the shrinking canvas
                    fun LazyGridItemScope.cellMotion() =
                        if (isShrinking) Modifier.animateItem(placementSpec = null) else Modifier.animateItem()
                    items(draft.targets, key = { it.key }) { target ->
                        EditorCell(target, target.key in problems, cornerRadius, { onItem(target) }, cellMotion())
                    }
                    if (draft.targets.isEmpty()) {
                        item(key = "add", span = { GridItemSpan(maxLineSpan) }) { AddCard(onAdd) }
                    } else {
                        item(key = "add") { AddCell(cornerRadius, onAdd, cellMotion()) }
                    }
                }
            }
            this@Column.AnimatedVisibility(
                visible = message != null, enter = fadeIn(), exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)
            ) {
                var shown by remember { mutableStateOf(message.orEmpty()) }
                if (message != null) shown = message
                NoticePill(shown, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        if (!isShort) {
            PrimaryButton(
                text = stringResource(R.string.save),
                onClick = ::save,
                modifier = Modifier.align(Alignment.CenterHorizontally).widthIn(max = 520.dp).padding(16.dp)
            )
        }
    }

    if (issue is SaveIssue.WordTaken) {
        AlertDialog(
            onDismissRequest = onDismissIssue,
            title = { Text(stringResource(R.string.word_taken_title, issue.existing.word)) },
            text = { Text(stringResource(R.string.it_shows, targetsSummary(issue.existing.targets))) },
            confirmButton = {
                TextButton(onClick = { onSave(OnTaken.MERGE) }) { Text(stringResource(R.string.add_to_that_gesture)) }
            },
            dismissButton = {
                TextButton(onClick = { onSave(OnTaken.REPLACE) }) { Text(stringResource(R.string.replace)) }
            }
        )
    }
}

@Composable
private fun SentenceLabel(text: String) {
    Text(text, style = BentoTypography.labelLarge, color = BentoColors.TextLabel, modifier = Modifier.padding(vertical = 12.dp))
}

@Composable
private fun IssueText(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = BentoTypography.bodyMedium, color = BentoColors.Attention,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )
}

@Composable
private fun TriggerHero(
    kind: TriggerKind,
    draft: TriggerDraft,
    issue: SaveIssue?,
    shrink: CanvasShrink,
    shake: () -> Float,
    onWord: (String) -> Unit,
    onStroke: (InkStroke) -> Boolean,
    onRedraw: () -> Unit,
    onSave: (OnTaken) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        SentenceLabel(stringResource(if (kind == TriggerKind.WORD) R.string.editor_when_type else R.string.editor_when_draw))
        if (kind == TriggerKind.WORD) WordField(draft, issue, onWord) else ShapeField(draft, issue, shrink, shake, onStroke, onRedraw, onSave)
        Spacer(Modifier.height(20.dp))
    }
}

private suspend fun Animatable<Float, AnimationVector1D>.shake() {
    animateTo(0f, keyframes { durationMillis = 300; 8f at 50; -8f at 130; 5f at 210 })
}

@Composable
private fun WordField(draft: TriggerDraft, issue: SaveIssue?, onWord: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    // Rejected: a short shake, on the part that needs changing
    val shake = remember { Animatable(0f) }
    val problem = when (issue) {
        SaveIssue.NoWord -> stringResource(R.string.please_type_magic_word)
        SaveIssue.WordTooShort -> stringResource(R.string.shortcut_min_chars)
        else -> null
    }
    LaunchedEffect(issue) {
        if (issue == SaveIssue.NoWord || issue == SaveIssue.WordTooShort) {
            focus.requestFocus()
            shake.shake()
        }
    }
    // Once: not each time it scrolls back into view
    var wasFocused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (draft.word.isEmpty() && !wasFocused) focus.requestFocus()
        wasFocused = true
    }

    val style = wordStyle(heroSize(draft.word.length)).copy(textAlign = TextAlign.Start)
    val fieldLabel = stringResource(R.string.magic_word)
    BasicTextField(
        value = draft.word,
        onValueChange = onWord,
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(BentoColors.AccentGreen),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = Modifier
            .fillMaxWidth()
            .offset { IntOffset(shake.value.dp.roundToPx(), 0) }
            .focusRequester(focus)
            .semantics { contentDescription = fieldLabel },
        decorationBox = { field ->
            Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.height(72.dp)) {
                if (draft.word.isEmpty()) {
                    Text(stringResource(R.string.magic_word_placeholder), style = style.copy(color = Color.White.copy(alpha = 0.2f)), maxLines = 1)
                }
                field()
            }
        }
    )
    if (problem != null) IssueText(problem)
}

@Composable
private fun ShapeField(
    draft: TriggerDraft,
    issue: SaveIssue?,
    shrink: CanvasShrink,
    shake: () -> Float,
    onStroke: (InkStroke) -> Boolean,
    onRedraw: () -> Unit,
    onSave: (OnTaken) -> Unit
) {
    val shape = draft.shape
    val maxSide = with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height * 0.4f).toDp() }
        .coerceIn(160.dp, 360.dp)
    if (shape == null) {
        var tooSmall by remember { mutableStateOf(false) }
        GestureCanvas(
            onStroke = { stroke ->
                shrink.prepare(stroke)
                onStroke(stroke).also { accepted ->
                    tooSmall = !accepted
                    if (!accepted) shrink.cancel()
                }
            },
            onTooSmall = { tooSmall = true },
            modifier = Modifier.fillMaxWidth().height(maxSide).onSizeChanged { shrink.canvas = it }
        )
        Column(Modifier.padding(top = 10.dp).onSizeChanged { shrink.hintHeight = it.height }) {
            when {
                tooSmall -> IssueText(stringResource(R.string.gesture_shape_too_small))
                issue == SaveIssue.NoShape -> IssueText(stringResource(R.string.gesture_shape_required))
                else -> Text(
                    stringResource(R.string.gesture_single_stroke_hint),
                    style = BentoTypography.bodyMedium, color = BentoColors.TextLabel
                )
            }
        }
    } else {
        LaunchedEffect(Unit) { shrink.run() }
        Box(Modifier.shrinkHint(shrink), contentAlignment = Alignment.CenterStart) {
            // Beside the preview's final place, uncovered as the canvas shrinks to it
            Column(Modifier.padding(start = PreviewSize + 16.dp).graphicsLayer { alpha = (shrink.progress * 2 - 1).coerceAtLeast(0f) }) {
                if (issue is SaveIssue.ShapeTaken) {
                    IssueText(stringResource(R.string.shape_taken_title), Modifier.offset { IntOffset(shake().dp.roundToPx(), 0) })
                    Text(
                        stringResource(R.string.it_shows, targetsSummary(issue.existing.targets)),
                        style = BentoTypography.bodyMedium, color = BentoColors.TextLabel
                    )
                    if (draft.targets.isNotEmpty()) {
                        InlineAction(stringResource(R.string.add_to_that_gesture)) { onSave(OnTaken.MERGE) }
                    }
                }
                InlineAction(stringResource(R.string.redraw), onRedraw)
            }
            ShapePaper(shape.previewStrokes, shrink)
        }
    }
}

private val PreviewSize = 128.dp
private val PreviewPadding = 22.dp
private val InkWidth = 6.dp

/** The canvas turning into the preview once something was drawn on it, ink and all. */
@Stable
private class CanvasShrink {
    /** From the canvas (0) to the preview (1), where it also is without a new drawing. */
    var progress by mutableFloatStateOf(1f)
        private set
    var canvas = IntSize.Zero

    /** The hint under the canvas goes along with it. */
    var hintHeight = 0

    /** The square around the ink on the canvas that the preview's 0..1 stands for. */
    var ink = Rect.Zero
        private set

    fun prepare(stroke: InkStroke) {
        val left = stroke.points.minOf { it.x }
        val right = stroke.points.maxOf { it.x }
        val top = stroke.points.minOf { it.y }
        val bottom = stroke.points.maxOf { it.y }
        ink = Rect(Offset((left + right) / 2, (top + bottom) / 2), maxOf(right - left, bottom - top) / 2)
        progress = 0f
    }

    fun cancel() {
        progress = 1f
    }

    suspend fun run() {
        if (progress == 1f) return
        try {
            animate(0f, 1f, animationSpec = tween(450)) { value, _ -> progress = value }
        } finally {
            progress = 1f // Also when it scrolls out of view
        }
    }
}

private fun Modifier.shrinkHint(shrink: CanvasShrink) = layout { measurable, constraints ->
    val content = measurable.measure(constraints)
    layout(content.width, content.height + lerp(shrink.hintHeight, 0, shrink.progress)) { content.place(0, 0) }
}

/** The preview of a drawn shape, or anything between the canvas and it while that shrinks. */
@Composable
private fun ShapePaper(strokes: List<List<NormalizedPoint>>, shrink: CanvasShrink) {
    Canvas(
        Modifier
            .layout { measurable, _ ->
                val end = PreviewSize.roundToPx()
                val width = lerp(shrink.canvas.width, end, shrink.progress)
                val height = lerp(shrink.canvas.height, end, shrink.progress)
                val paper = measurable.measure(Constraints.fixed(width, height))
                layout(width, height) { paper.place(0, 0) }
            }
            .clip(PaperShape)
            .background(InkPaper)
            .border(1.dp, BentoColors.BorderLight, PaperShape)
            // Keeps touches from what it still covers
            .pointerInput(Unit) {}
    ) {
        val inkWidth = InkWidth.toPx()
        val endSide = (PreviewSize - PreviewPadding * 2).toPx() - inkWidth
        val endLeft = (PreviewSize.toPx() - endSide) / 2
        val side = lerp(shrink.ink.width, endSide, shrink.progress)
        val padding = lerp(0f, PreviewPadding.toPx(), shrink.progress)
        val origin = lerp(shrink.ink.topLeft, Offset(endLeft, endLeft), shrink.progress) - Offset(padding, padding)
        // The ink's gradient spans the area inside the padding
        inset(padding) {
            strokes.forEach { stroke ->
                drawPath(
                    smoothPath(stroke.map { Offset(origin.x + it.x * side, origin.y + it.y * side) }), InkBrush,
                    style = Stroke(inkWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

/**
 * A text button that lines up with the text around it. TextButton has a minimum width and centers
 * its label in it, which pushes a short one away from the start.
 */
@Composable
private fun InlineAction(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = BentoColors.AccentGreenLight)
    }
}

/**
 * Takes one stroke: handwriting search only compares gestures with single-stroke drawings. It stays
 * on the canvas if [onStroke] returns true.
 */
@Composable
private fun GestureCanvas(onStroke: (InkStroke) -> Boolean, onTooSmall: () -> Unit, modifier: Modifier = Modifier) {
    val points = remember { mutableStateListOf<Offset>() }
    val minSize = with(LocalDensity.current) { 48.dp.toPx() }
    val description = stringResource(R.string.gesture_canvas_description)

    fun finish() {
        val recorded = points.toList()
        val isTooSmall = recorded.size < 2 || maxOf(
            recorded.maxOf { it.x } - recorded.minOf { it.x }, recorded.maxOf { it.y } - recorded.minOf { it.y }
        ) < minSize
        if (isTooSmall) {
            points.clear()
            return onTooSmall()
        }
        val now = System.currentTimeMillis()
        if (!onStroke(InkStroke(recorded.mapIndexed { i, p -> InkPoint(p.x, p.y, now + i) }))) points.clear()
    }

    Box(
        modifier = modifier
            .clip(PaperShape)
            .background(InkPaper)
            .border(1.dp, BentoColors.BorderLight, PaperShape)
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { points.clear(); points.add(it) },
                    onDrag = { change, _ -> change.consume(); points.add(change.position) },
                    onDragEnd = ::finish,
                    onDragCancel = { points.clear() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        if (points.isEmpty()) {
            Text(
                stringResource(R.string.gesture_canvas_placeholder),
                style = BentoTypography.bodyMedium, color = Color.White.copy(alpha = 0.4f),
                textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp)
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            if (points.size > 1) {
                drawPath(
                    smoothPath(points), InkBrush,
                    style = Stroke(InkWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

private val CellText = BentoTypography.labelSmall.copy(lineHeight = 17.sp)
private val CellSubtext = BentoTypography.labelSmall.copy(fontSize = 10.sp, lineHeight = 14.sp)

/** Keeps long names of neighbors apart. */
private val CellTextInset = 7.dp

@Composable
private fun EditorCell(
    target: LaunchTarget, hasProblem: Boolean, cornerRadius: Float, onClick: () -> Unit, modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TargetIcon(target, 56.dp, cornerRadius, hasProblem = hasProblem)
        Spacer(Modifier.height(8.dp))
        Text(
            targetTitle(target), style = CellText, color = Color.White, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = CellTextInset)
        )
        val detail = if (hasProblem) stringResource(R.string.needs_a_fix) else targetSubtitle(target)
        if (detail.isNotEmpty()) {
            Text(
                detail, style = CellSubtext, textAlign = TextAlign.Center,
                color = if (hasProblem) BentoColors.Attention else BentoColors.TextLabel,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = CellTextInset, end = CellTextInset, top = 2.dp)
            )
        }
    }
}

private fun Modifier.dashedBorder(radius: Dp) = drawBehind {
    val width = 1.5.dp.toPx()
    drawRoundRect(
        color = Color.White.copy(alpha = 0.25f),
        topLeft = Offset(width / 2, width / 2),
        size = Size(size.width - width, size.height - width),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
    )
}

@Composable
private fun AddCell(cornerRadius: Float, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(56.dp).dashedBorder(28.dp * cornerRadius), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = BentoColors.AccentGreenLight)
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.add), style = CellText, color = Color.White)
    }
}

@Composable
private fun AddCard(onClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick)
            .dashedBorder(24.dp).padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Rounded.Add, contentDescription = null, tint = BentoColors.AccentGreenLight, modifier = Modifier.size(28.dp))
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.add_what_it_shows), style = BentoTypography.labelButton, color = Color.White, textAlign = TextAlign.Center)
        Text(
            stringResource(R.string.add_what_it_shows_hint), style = BentoTypography.bodyMedium,
            color = BentoColors.TextLabel, textAlign = TextAlign.Center
        )
    }
}
