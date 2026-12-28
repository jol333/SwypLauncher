package com.joyal.swyplauncher.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.InkPoint
import com.joyal.swyplauncher.domain.model.InkStroke
import com.joyal.swyplauncher.domain.model.LauncherMode
import com.joyal.swyplauncher.domain.model.RecognitionResult
import com.joyal.swyplauncher.ui.components.LocalAppSelection
import com.joyal.swyplauncher.ui.components.TooltipAbove
import com.joyal.swyplauncher.ui.components.animateInputAreaExpansion
import com.joyal.swyplauncher.ui.viewmodel.HandwritingViewModel
import com.joyal.swyplauncher.ui.viewmodel.LauncherViewModel
import com.joyal.swyplauncher.ui.welcome.InkPen
import com.joyal.swyplauncher.ui.welcome.LocalSheetDemo
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// Particle sparkle system
data class Particle(
    var position: Offset,
    var velocity: Offset,
    var life: Float,
    var maxLife: Float,
    var color: Color,
    var size: Float
)

@Composable
fun HandwritingModeScreen(
    onDismiss: () -> Unit,
    launcherViewModel: LauncherViewModel,
    handwritingViewModel: HandwritingViewModel = hiltViewModel(),
    onAddShortcut: ((String) -> Unit)? = null,
    onAddGesture: ((String) -> Unit)? = null
) {
    val handwritingState by handwritingViewModel.uiState.collectAsState()
    val matchedGesture by handwritingViewModel.matchedGesture.collectAsState()
    val launcherState by launcherViewModel.uiState.collectAsState()
    val gridSize by launcherViewModel.gridSize.collectAsState()
    val cornerRadius by launcherViewModel.cornerRadius.collectAsState()
    val autoOpenSingleResult by launcherViewModel.autoOpenSingleResult.collectAsState()
    val loadAllAppsOnOpen by launcherViewModel.loadAllAppsOnOpen.collectAsState()
    val allAppsRevealed by launcherViewModel.allAppsRevealed.collectAsState()
    val sortOrder by launcherViewModel.appSortOrder.collectAsState()
    // While picking apps, a search that narrows to one app must not open it. Read through
    // rememberUpdatedState, not as an effect key: leaving selection must not re-run the effect
    // (that would open the app the moment the user presses Done)
    val selectionActive by rememberUpdatedState(LocalAppSelection.current?.isActive == true)
    val context = LocalContext.current

    // Track menu state outside of LazyGrid items to prevent state loss
    var selectedAppIndex by remember { mutableIntStateOf(-1) }

    val currentPath = remember { mutableStateListOf<Offset>() }

    // Remember scroll state for the app grid
    val gridScrollState = rememberLazyGridState()

    // Use regular mutable list instead of mutableStateListOf to avoid triggering recomposition
    val particles = remember { mutableListOf<Particle>() }
    var particleUpdateTrigger by remember { mutableIntStateOf(0) }

    // True while a stroke is being drawn. Derived so the screen recomposes when drawing starts
    // or stops, not for every point added to the path.
    val isDrawing by remember { derivedStateOf { currentPath.isNotEmpty() } }
    // Ink (finished strokes or the one in progress) is on screen. Nothing animates otherwise.
    val inkVisible by remember {
        derivedStateOf { currentPath.isNotEmpty() || handwritingState.strokes.isNotEmpty() }
    }

    // Animation: slowly rotate ink hue for a magical shimmer. Advanced by the frame loop below
    // only while there is ink to shimmer, so an idle canvas isn't redrawn on every frame.
    var hue by remember { mutableFloatStateOf(inkHueAt(System.nanoTime())) }

    val density = LocalDensity.current
    val baseStrokeWidth = with(density) { 8.dp.toPx() } // base stroke width

    // Cache smoothed paths for completed strokes — the shimmer animation redraws the
    // canvas every frame, so rebuilding Bézier paths per frame would waste main-thread
    // time while the user is drawing
    val completedStrokePaths = remember(handwritingState.strokes) {
        handwritingState.strokes
            .filter { it.points.size > 1 }
            .map { stroke -> createSmoothPath(stroke.points.map { Offset(it.x, it.y) }) }
    }

    // Show toast only once when initialization completes for the first time
    LaunchedEffect(handwritingState.isInitialized, handwritingState.hasShownInitToast) {
        if (handwritingState.isInitialized && !handwritingState.hasShownInitToast) {
            Toast.makeText(context, R.string.handwriting_ready, Toast.LENGTH_SHORT).show()
            handwritingViewModel.onInitializationToastShown()
        }
    }

    // Track if we were searching, to detect clear events and reset scroll
    var wasSearching by remember { mutableStateOf(false) }

    // Filter apps based on matched custom gesture (priority) or recognized text
    LaunchedEffect(matchedGesture, handwritingState.recognizedText) {
        val gesture = matchedGesture
        when {
            gesture != null ->
                launcherViewModel.filterAppsByCustomGestureHandwriting(gesture.id, handwritingState.recognizedText)

            handwritingState.recognizedText.isNotEmpty() ->
                launcherViewModel.filterAppsByPrefixHandwriting(handwritingState.recognizedText)

            else -> launcherViewModel.resetFilterHandwriting()
        }
    }

    // Re-apply filter when loading completes if there's an active search term
    // This handles the case where user searches while apps are still loading
    var wasLoading by remember { mutableStateOf(launcherState.isLoading) }
    LaunchedEffect(launcherState.isLoading, handwritingState.recognizedText, matchedGesture) {
        if (wasLoading && !launcherState.isLoading) {
            val gesture = matchedGesture
            when {
                gesture != null ->
                    launcherViewModel.filterAppsByCustomGestureHandwriting(gesture.id, handwritingState.recognizedText)

                handwritingState.recognizedText.isNotEmpty() ->
                    launcherViewModel.filterAppsByPrefixHandwriting(handwritingState.recognizedText)

                else -> {}
            }
        }
        wasLoading = launcherState.isLoading
    }

    // When recognized text/gesture is cleared (transition from active -> empty), reset scroll to top
    LaunchedEffect(handwritingState.recognizedText, matchedGesture) {
        val nowSearching =
            handwritingState.recognizedText.isNotEmpty() || matchedGesture != null
        if (wasSearching && !nowSearching) {
            // Give time for the list to recompose with full app list before scrolling
            kotlinx.coroutines.delay(50)
            gridScrollState.scrollToItem(0)
        }
        wasSearching = nowSearching
    }

    // Auto-open single result if enabled (treats gesture match as an active query)
    LaunchedEffect(
        launcherState.handwritingFilteredApps,
        launcherState.handwritingShortcutResults,
        launcherState.handwritingTargets,
        autoOpenSingleResult,
        handwritingState.recognizedText,
        matchedGesture
    ) {
        val hasActiveQuery =
            handwritingState.recognizedText.isNotEmpty() || matchedGesture != null
        
        if (!autoOpenSingleResult || !hasActiveQuery || selectionActive) return@LaunchedEffect
        
        val apps = launcherState.handwritingFilteredApps
        val shortcuts = launcherState.handwritingShortcutResults
        val targets = launcherState.handwritingTargets
        
        // Only auto-open when the total (apps + shortcuts + targets) is exactly one result
        if (apps.size + shortcuts.size + targets.size != 1) return@LaunchedEffect
        
        kotlinx.coroutines.delay(300) // Small delay to avoid accidental opens
        if (selectionActive) return@LaunchedEffect // selection started during the delay
        when {
            apps.size == 1 -> launcherViewModel.launchApp(apps[0].packageName, apps[0].activityName)
            shortcuts.size == 1 -> launcherViewModel.launchShortcut(shortcuts[0])
            // The sheet stays to show why it couldn't be opened
            !launcherViewModel.launchTarget(targets[0]) -> return@LaunchedEffect
        }
        onDismiss()
    }

    // Frame loop for the ink effects. It sleeps until ink appears, then runs while ink is visible
    // (and until the last sparkle has faded): the hue advances every frame, particles update at
    // 30 FPS instead of screen refresh rate to reduce CPU usage.
    LaunchedEffect(Unit) {
        val targetFrameTime = 1_000_000_000L / 30 // 30 FPS = ~33ms per frame
        while (true) {
            snapshotFlow { inkVisible }.first { it }
            var lastTime = 0L
            while (inkVisible || particles.isNotEmpty()) {
                withFrameNanos { now ->
                    hue = inkHueAt(now)

                    val elapsed = now - lastTime
                    // Only update if enough time has passed (throttle to 30 FPS)
                    if (lastTime == 0L || elapsed >= targetFrameTime) {
                        val dt = if (lastTime == 0L) 0f else elapsed / 1_000_000_000f
                        lastTime = now

                        if (dt > 0f && particles.isNotEmpty()) {
                            // Simple physics + fade - use iterator for safe removal
                            val iterator = particles.iterator()
                            while (iterator.hasNext()) {
                                val p = iterator.next()
                                p.life += dt
                                if (p.life >= p.maxLife) {
                                    iterator.remove()
                                } else {
                                    // Update velocity and position
                                    p.velocity = Offset(p.velocity.x * 0.985f, p.velocity.y + 900f * dt)
                                    p.position += p.velocity * dt
                                }
                            }
                            // Trigger recomposition only when particles exist
                            particleUpdateTrigger++
                        }
                    }
                }
            }
        }
    }

    // Handle back button: clear strokes if any exist, otherwise close bottom sheet
    BackHandler(enabled = handwritingState.strokes.isNotEmpty()) {
        handwritingViewModel.clearStrokes()
        launcherViewModel.resetFilterHandwriting()
        particles.clear()
        currentPath.clear()
    }

    // Orientation detection for responsive layout
    val configuration = LocalConfiguration.current
    val isLandscape =
        configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    // Set while the welcome story plays this screen; null in the assistant
    val demo = LocalSheetDemo.current
    val canvasHeight = demo?.canvasHeight ?: if (isLandscape) 160.dp else 260.dp

    // With the app list deferred and nothing recognized yet, there is nothing to show below the
    // canvas, so the whole space is for writing. It shrinks to its usual height for the results.
    val listDeferred = !loadAllAppsOnOpen && !allAppsRevealed
    val canvasOnly = listDeferred &&
            handwritingState.recognizedText.isEmpty() && !launcherState.handwritingGestureMatched
    val expansion = animateInputAreaExpansion(canvasOnly)

    // Ink written on the expanded canvas shrinks along with it, so it doesn't end up under the
    // results. Strokes are stored in the expanded canvas's coordinates ("ink space"), which are
    // the same as the screen's unless ink has been shrunk.
    var shrunkInkScale by remember { mutableFloatStateOf(1f) }
    val expandedCanvasHeight = remember { intArrayOf(0) }
    val inkScale = { lerp(shrunkInkScale, 1f, expansion.value) }
    LaunchedEffect(canvasOnly) {
        if (!canvasOnly && handwritingState.strokes.isNotEmpty() && expandedCanvasHeight[0] > 0) {
            shrunkInkScale = (with(density) { canvasHeight.toPx() } / expandedCanvasHeight[0])
                .coerceAtMost(1f)
        }
    }
    LaunchedEffect(handwritingState.strokes.isEmpty()) {
        if (handwritingState.strokes.isEmpty()) shrunkInkScale = 1f
    }

    // The inverse of the scale the ink is drawn with
    fun toInkSpace(position: Offset, canvasWidth: Int): Offset {
        val scale = inkScale()
        val centerX = canvasWidth / 2f
        return Offset(centerX + (position.x - centerX) / scale, position.y / scale)
    }

    fun startStroke(at: Offset, canvasWidth: Int) {
        // Cancel pending recognition so its result doesn't
        // recompose the grid while this stroke is drawn
        handwritingViewModel.onStrokeDrawingStarted()
        currentPath.clear()
        currentPath.add(toInkSpace(at, canvasWidth))
        // Burst of particles on start
        emitSparkles(
            particles = particles,
            at = at,
            baseStrokeWidth = baseStrokeWidth,
            // From the clock: the frame loop is still asleep at this point
            hue = inkHueAt(System.nanoTime())
        )
    }

    fun extendStroke(to: Offset, canvasWidth: Int) {
        currentPath.add(toInkSpace(to, canvasWidth))
        // Emit sparkles along the stroke
        emitSparkles(
            particles = particles,
            at = to,
            baseStrokeWidth = baseStrokeWidth,
            hue = hue
        )
    }

    fun finishStroke() {
        if (currentPath.isNotEmpty()) {
            val now = System.currentTimeMillis()
            val points = currentPath.mapIndexed { index, offset ->
                InkPoint(
                    x = offset.x,
                    y = offset.y,
                    timestamp = now + index
                )
            }
            handwritingViewModel.addStroke(InkStroke(points))
            currentPath.clear()
        }
    }

    if (demo != null) {
        DisposableEffect(demo) {
            val pen = object : InkPen {
                private val width get() = demo.canvasBounds.width.roundToInt()
                override fun down(at: Offset) = startStroke(at, width)
                override fun move(to: Offset) = extendStroke(to, width)
                override fun up() = finishStroke()
            }
            demo.pen = pen
            onDispose { if (demo.pen === pen) demo.pen = null }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    // Magical ink layer
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { clip = true }
    ) {
        // Read the trigger to ensure recomposition while particles are animating
        @Suppress("UNUSED_VARIABLE")
        val unusedTrigger = particleUpdateTrigger

        // Ink shimmer brush
        val inkColors = listOf(
            Color.hsv((hue) % 360f, 0.9f, 1f),
            Color.hsv((hue + 60f) % 360f, 0.9f, 1f),
            Color.hsv((hue + 120f) % 360f, 0.9f, 1f)
        )
        val shimmerBrush = Brush.linearGradient(
            colors = inkColors,
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        )

        // Helper to draw stroke with shimmer and highlight
        fun drawStroke(path: Path, highlightAlpha: Float) {
            drawPath(
                path = path,
                brush = shimmerBrush,
                style = Stroke(width = baseStrokeWidth, cap = StrokeCap.Round)
            )
            drawPath(
                path = path,
                color = Color.White.copy(alpha = highlightAlpha),
                style = Stroke(width = baseStrokeWidth * 0.5f, cap = StrokeCap.Round)
            )
        }

        scale(inkScale(), pivot = Offset(size.width / 2f, 0f)) {
            // Draw completed strokes
            completedStrokePaths.forEach { path ->
                drawStroke(path, 0.18f)
            }

            // Draw current path being drawn
            if (currentPath.size > 1) {
                drawStroke(createSmoothPath(currentPath), 0.22f)
            }
        }

        // Sparkle particles — twinkle and fade
        particles.forEach { p ->
            val t = (p.life / p.maxLife).coerceIn(0f, 1f)
            val alpha =
                (1f - t) * (0.45f + 0.55f * sin((t * 6f) * PI.toFloat()).coerceIn(0f, 1f))
            // main sparkle
            drawCircle(p.color.copy(alpha), p.size, p.position)
            // soft glow halo
            drawCircle(
                Brush.radialGradient(
                    listOf(p.color.copy(alpha * 0.4f), Color.Transparent),
                    p.position,
                    p.size * 3f
                ),
                p.size * 3f,
                p.position
            )
        }
    }
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Drawing input area: the canvas plus the "Recognized / Undo / Clear" row below it, so a
        // stroke can also start in the row's reserved space while that row is hidden.
        val showActions = handwritingState.strokes.isNotEmpty()
        Layout(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (demo == null) Modifier
                    else Modifier.onGloballyPositioned { demo.canvasBounds = it.boundsInWindow() }
                )
                .pointerInput(handwritingState.isInitialized) {
                    if (handwritingState.isInitialized) {
                        detectDragGestures(
                            onDragStart = { startStroke(it, size.width) },
                            onDrag = { change, _ -> extendStroke(change.position, size.width) },
                            onDragEnd = { finishStroke() }
                        )
                    }
                },
            content = {
                Box(modifier = Modifier.fillMaxWidth()) {
                    // Initialization and error states - only show if not initialized yet
                    when (val result = handwritingState.recognitionResult) {
                        is RecognitionResult.Initializing -> {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.padding(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.downloading_model),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        is RecognitionResult.Error -> {
                            if (result.isInitializationError) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Text(
                                        text = result.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    androidx.compose.material3.Button(
                                        onClick = { handwritingViewModel.retryInitialization() }
                                    ) {
                                        Text(stringResource(R.string.retry))
                                    }
                                }
                            } else {
                                Text(
                                    text = result.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(16.dp)
                                )
                            }
                        }

                        else -> {
                            // "Scribble here" hint - show only when initialized, no strokes, and not currently drawing
                            if (handwritingState.isInitialized && handwritingState.strokes.isEmpty() && !isDrawing && demo == null) {
                                Icon(
                                    imageVector = androidx.compose.ui.graphics.vector.ImageVector.vectorResource(
                                        R.drawable.ic_scribble_here
                                    ),
                                    contentDescription = stringResource(R.string.scribble_here),
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        // On the expanded canvas: halfway between the mode buttons
                                        // (12dp above the canvas) and "Show all apps" (at its end)
                                        .offset {
                                            IntOffset(0, lerp(12.dp, (-6).dp, expansion.value).roundToPx())
                                        }
                                        .size(width = 158.dp, height = 21.dp)
                                        .alpha(0.2f),
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // From the results rather than matchedGesture: a gesture with nothing
                    // visible to show falls back to (and is labelled as) its recognized text
                    Text(
                        text = if (launcherState.handwritingGestureMatched) {
                            stringResource(R.string.gesture_matched_label)
                        } else {
                            "${stringResource(R.string.recognized)} ${handwritingState.recognizedText}"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Undo button with tooltip
                        TooltipAbove(text = stringResource(R.string.undo)) {
                            androidx.compose.material3.IconButton(
                                onClick = {
                                    if (handwritingState.strokes.size == 1) {
                                        // Last stroke - clear everything
                                        handwritingViewModel.clearStrokes()
                                        launcherViewModel.resetFilterHandwriting()
                                        currentPath.clear()
                                        particles.clear()
                                    } else {
                                        // Remove last stroke
                                        handwritingViewModel.removeLastStroke()
                                    }
                                },
                                enabled = handwritingState.strokes.isNotEmpty()
                            ) {
                                Icon(
                                    imageVector = androidx.compose.ui.graphics.vector.ImageVector.vectorResource(
                                        R.drawable.ic_undo
                                    ),
                                    contentDescription = stringResource(R.string.undo),
                                    tint = if (handwritingState.strokes.isNotEmpty())
                                        MaterialTheme.colorScheme.primary
                                    else
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                )
                            }
                        }

                        // Clear button
                        TextButton(
                            onClick = {
                                handwritingViewModel.clearStrokes()
                                launcherViewModel.resetFilterHandwriting()
                                // Also clear visual effects
                                currentPath.clear()
                                particles.clear()
                            },
                            enabled = handwritingState.strokes.isNotEmpty()
                        ) {
                            Text(
                                text = stringResource(R.string.clear_action),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        ) { (canvas, actions), constraints ->
            // The row's height is always reserved, also while it is hidden
            val row = actions.measure(constraints.copy(minHeight = 0))
            val spaceAboveRow = (constraints.maxHeight - row.height).coerceAtLeast(0)
            val height = lerp(
                canvasHeight.roundToPx().coerceAtMost(spaceAboveRow), spaceAboveRow, expansion.value
            )
            if (expansion.value == 1f) expandedCanvasHeight[0] = height
            val area = canvas.measure(constraints.copy(minHeight = height, maxHeight = height))
            layout(constraints.maxWidth, height + row.height) {
                area.place(0, 0)
                if (showActions) row.place(0, height)
            }
        }

        // Results: loading spinner, then calculator / currency / unit / app grid / no-results
        if (canvasOnly) return@Column
        // Text is recognized a moment before the apps are filtered by it. Until then the "results"
        // are still every app, which must not flash up when the list is deferred.
        if (listDeferred && !launcherState.handwritingGestureMatched &&
            launcherState.handwritingFilteredApps === launcherState.apps
        ) return@Column
        // Results fade in while a canvas that had the whole space makes room for them
        val resultsModifier = if (loadAllAppsOnOpen) Modifier else Modifier.graphicsLayer {
            alpha = 1f - expansion.value
        }
        if (launcherState.isLoading) {
            Box(
                modifier = resultsModifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.CircularProgressIndicator()
            }
        } else {
            SearchModeResults(
                query = handwritingState.recognizedText,
                hideSearchQuery = handwritingState.recognizedText,
                calculatorResult = launcherState.handwritingCalculatorResult,
                currencyResult = launcherState.handwritingCurrencyResult,
                unitResult = launcherState.handwritingUnitResult,
                timeZoneResult = launcherState.handwritingTimeZoneResult,
                smartApps = launcherState.handwritingSmartApps,
                appsToShow = launcherState.handwritingFilteredApps,
                hiddenApps = launcherState.hiddenApps,
                searchableHiddenApps = launcherState.searchableHiddenApps,
                sortOrder = sortOrder,
                gridSize = gridSize,
                cornerRadius = cornerRadius,
                gridState = gridScrollState,
                newlyInstalledAppPackage = launcherState.newlyInstalledAppPackage,
                selectedAppIndex = selectedAppIndex,
                onSetSelectedIndex = { selectedAppIndex = it },
                launcherViewModel = launcherViewModel,
                launcherMode = LauncherMode.HANDWRITING,
                currencyMode = LauncherViewModel.CurrencyMode.HANDWRITING,
                onAddShortcut = onAddShortcut,
                onAddGesture = onAddGesture,
                onDismiss = onDismiss,
                modifier = resultsModifier,
                shortcutResults = launcherState.handwritingShortcutResults,
                targets = launcherState.handwritingTargets,
                // A matched gesture carries assigned shortcuts but no text query, so surface them.
                forceShowShortcuts = launcherState.handwritingGestureMatched
            )
        }
    }

    // In the hidden action row's place, until there is ink. The strip it sits in is not for writing:
    // swiping it sideways switches modes (the canvas can't) and dragging it up expands the sheet.
    if (!loadAllAppsOnOpen) {
        AnimatedVisibility(
            visible = canvasOnly && !inkVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            DeferredAppsPlaceholder(
                onReveal = { launcherViewModel.revealAllApps() },
                fillArea = false
            )
        }
    }
    }
}

/* ---------- Helpers: Smoothing, Glow, Sparkles ---------- */

// Ink hue for a point in time: one full turn of the color wheel every 9 seconds
private fun inkHueAt(nanos: Long): Float = ((nanos / 1_000_000L) % 9000L) / 9000f * 360f

// Helper function to create smooth Bézier curves
private fun createSmoothPath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path

    if (points.size == 1) {
        path.moveTo(points[0].x, points[0].y)
        return path
    }

    path.moveTo(points[0].x, points[0].y)

    if (points.size == 2) {
        path.lineTo(points[1].x, points[1].y)
        return path
    }

    // Use quadratic Bézier curves for smooth interpolation
    for (i in 1 until points.size) {
        val prevPoint = points[i - 1]
        val currentPoint = points[i]

        // Calculate control point as midpoint
        val controlX = (prevPoint.x + currentPoint.x) / 2
        val controlY = (prevPoint.y + currentPoint.y) / 2

        if (i == 1) {
            path.lineTo(controlX, controlY)
        } else {
            path.quadraticTo(prevPoint.x, prevPoint.y, controlX, controlY)
        }

        if (i == points.size - 1) {
            path.lineTo(currentPoint.x, currentPoint.y)
        }
    }

    return path
}

// Emit sparkles along the path for a magical feel
private fun emitSparkles(
    particles: MutableList<Particle>,
    at: Offset,
    baseStrokeWidth: Float,
    hue: Float
) {
    repeat(Random.nextInt(3, 6)) {
        val angle = Random.nextFloat() * 2f * PI.toFloat()
        val speed = Random.nextFloat() * 220f + 80f
        particles.add(
            Particle(
                position = at,
                velocity = Offset(cos(angle) * speed, sin(angle) * speed - 60f),
                life = 0f,
                maxLife = Random.nextFloat() * 0.5f + 0.35f,
                color = Color.hsv(
                    (hue + (Random.nextFloat() - 0.5f) * 40f + 360f) % 360f,
                    0.9f,
                    1f
                ),
                size = (Random.nextFloat() * 0.4f + 0.25f) * baseStrokeWidth * 0.28f
            )
        )
    }
}
