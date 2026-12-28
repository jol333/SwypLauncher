package com.joyal.swyplauncher.ui

import android.content.Intent

import android.os.Bundle
import android.os.SystemClock
import android.view.RoundedCorner
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.appcompat.app.AppCompatActivity
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.LauncherMode
import com.joyal.swyplauncher.domain.model.TriggerRef
import com.joyal.swyplauncher.ui.screens.HandwritingModeScreen
import com.joyal.swyplauncher.ui.screens.IndexModeScreen
import com.joyal.swyplauncher.ui.screens.KeyboardModeScreen
import com.joyal.swyplauncher.ui.screens.VoiceModeScreen
import com.joyal.swyplauncher.ui.components.AppIconPicker
import com.joyal.swyplauncher.ui.components.AppSelectionState
import com.joyal.swyplauncher.ui.components.ContextMenuStage
import com.joyal.swyplauncher.ui.components.LocalAppSelection
import com.joyal.swyplauncher.ui.components.LocalContextMenuStage
import com.joyal.swyplauncher.ui.components.contextMenuStage
import com.joyal.swyplauncher.ui.components.glassBackdropSource
import com.joyal.swyplauncher.ui.components.rememberGlassBackdrop
import com.joyal.swyplauncher.ui.components.LocalAppIconPicker
import com.joyal.swyplauncher.ui.components.rememberAppIconPicker
import com.joyal.swyplauncher.ui.targets.LocalNewMagicWord
import com.joyal.swyplauncher.ui.targets.LocalTargetLoader
import com.joyal.swyplauncher.ui.targets.LocalTriggerEditor
import com.joyal.swyplauncher.ui.targets.TargetLoader
import com.joyal.swyplauncher.ui.targets.TargetProblemSheet
import com.joyal.swyplauncher.ui.theme.SwypLauncherTheme
import com.joyal.swyplauncher.ui.triggers.TriggerEditorRequest
import com.joyal.swyplauncher.ui.triggers.TriggerKind
import com.joyal.swyplauncher.ui.triggers.TriggersActivity
import com.joyal.swyplauncher.ui.util.rememberSystemBlurSupported
import com.joyal.swyplauncher.ui.viewmodel.LauncherViewModel
import com.joyal.swyplauncher.ui.viewmodel.ModeViewModel
import com.joyal.swyplauncher.ui.welcome.AssistPractice
import com.joyal.swyplauncher.ui.welcome.LocalSheetDemo
import dagger.hilt.android.AndroidEntryPoint
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

@AndroidEntryPoint
class AssistActivity : AppCompatActivity() {
    private val prewarmLauncherViewModel: LauncherViewModel by viewModels()
    private var hasResumedOnce = false

    @Inject
    lateinit var preferencesRepository: com.joyal.swyplauncher.domain.repository.PreferencesRepository

    @Inject
    lateinit var launchTargetRepository: com.joyal.swyplauncher.domain.repository.LaunchTargetRepository

    @Inject
    lateinit var shortcutSearchRepository: com.joyal.swyplauncher.domain.repository.ShortcutSearchRepository

    @Inject
    lateinit var iconPackRepository: com.joyal.swyplauncher.domain.repository.IconPackRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Loads apps before composition
        prewarmLauncherViewModel

        // The mode buttons' shapes are needed by the first draw; build them in parallel with
        // composition instead of on the main thread (a no-op once built in this process).
        lifecycleScope.launch(Dispatchers.Default) { prewarmModeButtonShapes() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = finish()
        })

        // Make this activity appear as an overlay
        window.apply {
            setFlags(
                android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            )
            setFlags(
                android.view.WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                android.view.WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            )
            // Ensure keyboard adjusts properly without resizing the window
            setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        }

        // Get the initial mode from intent extra (for app shortcuts)
        val initialModeString = intent?.getStringExtra("launcher_mode")
        val initialMode = try {
            initialModeString?.let { LauncherMode.valueOf(it) }
        } catch (e: IllegalArgumentException) {
            null
        }

        setContent {
            SwypLauncherTheme {
                // "Change icon" in any app's long-press menu opens the picker hosted below
                val iconPicker = rememberAppIconPicker(iconPackRepository)
                // Multi-select ("All Apps" → select), shared by every mode's grid and the action bar
                val appSelection = remember { AppSelectionState() }
                // The scrim and glass of the long-press menus, drawn by the screen under them
                val menuStage = remember { ContextMenuStage() }
                val targetLoader = remember { TargetLoader(launchTargetRepository, shortcutSearchRepository) }
                // The magic word and gesture editor is an activity of its own over this one: it
                // opens system pickers, and this activity finishes as soon as one covers it
                var editsBefore by rememberSaveable { mutableIntStateOf(launchTargetRepository.triggerEdits) }
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    val edits = launchTargetRepository.triggerEdits
                    if (edits != editsBefore) {
                        editsBefore = edits
                        appSelection.exit()
                        prewarmLauncherViewModel.onTriggersChanged()
                    }
                }
                val openTriggerEditor = remember {
                    var openedAt = 0L
                    { kind: TriggerKind, request: TriggerEditorRequest ->
                        // A double tap would open two, one hidden behind the other
                        val now = SystemClock.elapsedRealtime()
                        if (now - openedAt > 1_000) {
                            openedAt = now
                            startActivity(TriggersActivity.editorIntent(this, kind, request))
                        }
                    }
                }
                val editTrigger = remember(openTriggerEditor) {
                    { trigger: TriggerRef, changeKey: String? ->
                        val kind = if (trigger is TriggerRef.Word) TriggerKind.WORD else TriggerKind.GESTURE
                        openTriggerEditor(kind, TriggerEditorRequest.Edit(trigger, changeKey))
                    }
                }
                val newMagicWord = remember(openTriggerEditor) {
                    { target: LaunchTarget -> openTriggerEditor(TriggerKind.WORD, TriggerEditorRequest.New(listOf(target))) }
                }
                CompositionLocalProvider(
                    LocalTargetLoader provides targetLoader,
                    LocalNewMagicWord provides newMagicWord,
                    LocalTriggerEditor provides editTrigger,
                    LocalAppIconPicker provides iconPicker,
                    LocalAppSelection provides appSelection,
                    LocalContextMenuStage provides menuStage
                ) {
                    AssistantScreen(
                        onDismiss = ::finish,
                        activity = this,
                        preferencesRepository = preferencesRepository,
                        onNewTrigger = openTriggerEditor,
                        iconPackRepository = iconPackRepository,
                        iconPicker = iconPicker,
                        appSelection = appSelection,
                        menuStage = menuStage,
                        initialMode = initialMode
                    )
                }
            }
        }

        // Defer window blur setup to after composition to reduce startup blocking time
        android.os.Handler(mainLooper).post {
            setupWindowBlur()
        }
    }

    override fun onStop() {
        super.onStop()
        // Kill activity when it's no longer visible
        if (hasResumedOnce && !isChangingConfigurations) {
            finish()
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        hasResumedOnce = true
    }

    private fun setupWindowBlur() {
        if (preferencesRepository.isBackgroundBlurEnabled()) {
            val blurLevel = preferencesRepository.getBlurLevel()
            window.setBackgroundBlurRadius(blurLevel)
            window.setBackgroundDrawableResource(android.R.color.transparent)
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            val attributes = window.attributes
            attributes.setBlurBehindRadius(blurLevel)
            window.attributes = attributes
        } else {
            window.setBackgroundBlurRadius(0)
            val attributes = window.attributes
            attributes.setBlurBehindRadius(0)
            attributes.flags =
                attributes.flags and android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            window.attributes = attributes
        }
    }
}

@Composable
fun AssistantScreen(
    onDismiss: () -> Unit,
    activity: AppCompatActivity,
    preferencesRepository: com.joyal.swyplauncher.domain.repository.PreferencesRepository,
    // Opens the magic word or gesture editor for apps
    onNewTrigger: (TriggerKind, TriggerEditorRequest.New) -> Unit,
    iconPackRepository: com.joyal.swyplauncher.domain.repository.IconPackRepository,
    iconPicker: AppIconPicker,
    appSelection: AppSelectionState,
    menuStage: ContextMenuStage,
    initialMode: LauncherMode? = null,
    launcherViewModel: LauncherViewModel = hiltViewModel(),
    modeViewModel: ModeViewModel = hiltViewModel()
) {
    val selectedMode by modeViewModel.selectedMode.collectAsState()
    val modes by modeViewModel.enabledModes.collectAsState()
    // Only the tooltip flag is read here. Collecting the whole state would recompose the sheet
    // scaffold on every search result / app-list update.
    val showHideAppTooltip by remember(launcherViewModel) {
        launcherViewModel.uiState.map { it.showHideAppTooltip }.distinctUntilChanged()
    }.collectAsState(initial = false)
    val allAppsRevealed by launcherViewModel.allAppsRevealed.collectAsState()
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val motionScheme = remember { MotionScheme.expressive() }
    val resources = LocalResources.current

    // For an app's long-press menu, or the selection
    val newFor = { ids: Set<String> -> TriggerEditorRequest.New(ids.map { LaunchTarget.App(it) }) }
    val onMagicWord = { ids: Set<String> -> onNewTrigger(TriggerKind.WORD, newFor(ids)) }
    val onGesture = { ids: Set<String> -> onNewTrigger(TriggerKind.GESTURE, newFor(ids)) }

    // Set initial mode if provided (from app shortcut)
    LaunchedEffect(initialMode) {
        if (initialMode != null) {
            modeViewModel.setMode(initialMode)
        }
    }

    val blurEnabled = rememberEffectiveBlurEnabled(preferencesRepository)
    SideEffect { menuStage.isGlass = blurEnabled }

    val visibleState = remember { MutableTransitionState(false).apply { targetState = true } }
    var showUsageStatsPrompt by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        modeViewModel.refreshEnabledModes()
        // Not over the welcome's "now try it": the next open asks
        if (!AssistPractice.isActive && launcherViewModel.shouldPromptForUsageStatsPermission()) {
            delay(500)
            showUsageStatsPrompt = true
        }
    }

    val initialMode = remember { selectedMode }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    val minSheetFraction = if (isLandscape) 0.90f else 0.64f
    val maxSheetFraction = 1f
    val dismissThresholdPx = 300f
    val sheetFractionAnim = remember(isLandscape) { Animatable(minSheetFraction) }
    val dragOffsetY = remember { Animatable(0f) }

    val pagerState = rememberPagerState(
        initialPage = modes.indexOf(selectedMode).coerceAtLeast(0),
        pageCount = { modes.size }
    )

    var programmaticScrolls by remember { mutableIntStateOf(0) }

    LaunchedEffect(pagerState.currentPage) {
        if (programmaticScrolls == 0) {
            val current = modes[pagerState.currentPage]
            if (current != selectedMode) modeViewModel.setMode(current)
        }
    }

    LaunchedEffect(selectedMode) {
        val targetPage = modes.indexOf(selectedMode)
        if (targetPage != pagerState.currentPage && targetPage >= 0) {
            programmaticScrolls++
            try {
                pagerState.animateScrollToPage(targetPage)
            } finally {
                programmaticScrolls--
            }
        }
    }

    val cornerRadius = remember {
        val topLeft =
            view.display?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
        val topRight =
            view.display?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0
        val radiusPx = max(topLeft, topRight)
        if (radiusPx > 0) (radiusPx / view.resources.displayMetrics.density).dp else 24.dp
    }

    val handleDismiss: (Boolean) -> Unit = { resetOffset ->
        scope.launch {
            view.clearFocus()
            keyboardController?.hide()
            if (resetOffset) dragOffsetY.snapTo(0f)
            visibleState.targetState = false
            delay(300)
            onDismiss()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val screenWidth = maxWidth
        val fullHeightPx = with(density) { maxHeight.toPx() }

        val navbarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
        val imeBottomPx = WindowInsets.ime.getBottom(density).toFloat()
        val bottomInsetPx = max(navbarBottomPx, imeBottomPx)
        val bottomInsetDp = with(density) { bottomInsetPx.toDp() }

        val cornerRadiusPx = with(density) { cornerRadius.toPx() }

        val keyboardMinVisibleContentPx = with(density) { 256.dp.toPx() }

        val navbarTargetFraction = if (fullHeightPx > 0f) {
            minSheetFraction + navbarBottomPx / fullHeightPx
        } else minSheetFraction

        val imeTargetFraction = if (fullHeightPx > 0f && imeBottomPx > 0f) {
            (keyboardMinVisibleContentPx + imeBottomPx + cornerRadiusPx) / fullHeightPx
        } else 0f

        val effectiveMinSheetFraction = maxOf(navbarTargetFraction, imeTargetFraction)
            .coerceIn(minSheetFraction, maxSheetFraction)

        val expansionRangePx = fullHeightPx * (maxSheetFraction - effectiveMinSheetFraction)

        val previousEffectiveMin = remember { mutableFloatStateOf(effectiveMinSheetFraction) }

        LaunchedEffect(effectiveMinSheetFraction) {
            val previousMin = previousEffectiveMin.floatValue
            // The target, not the value: while the keyboard closes the minimum drops a little on
            // every frame, each time cutting short the animation to the one before
            val sheetWasAtPreviousMin = sheetFractionAnim.targetValue <= previousMin + 0.001f
            previousEffectiveMin.floatValue = effectiveMinSheetFraction

            when {
                sheetFractionAnim.value < effectiveMinSheetFraction -> {
                    sheetFractionAnim.animateTo(
                        effectiveMinSheetFraction,
                        motionScheme.defaultSpatialSpec()
                    )
                }
                sheetWasAtPreviousMin && effectiveMinSheetFraction < sheetFractionAnim.value -> {
                    sheetFractionAnim.animateTo(
                        effectiveMinSheetFraction,
                        motionScheme.defaultSpatialSpec()
                    )
                }
            }
        }

        val deferConfigured = remember { !preferencesRepository.isLoadAllAppsOnOpenEnabled() }
        if (deferConfigured) {
            LaunchedEffect(allAppsRevealed) {
                if (allAppsRevealed && sheetFractionAnim.value < maxSheetFraction) {
                    sheetFractionAnim.animateTo(maxSheetFraction, motionScheme.defaultSpatialSpec())
                }
            }
        }

        // How far the current drag has pulled the sheet up. A deferred app list is revealed by this
        // and not by the sheet's height, which is also above its minimum while the sheet slides
        // down after the keyboard is dismissed.
        val draggedUpFraction = remember { floatArrayOf(0f) }

        val nestedScrollConnection = remember(expansionRangePx, effectiveMinSheetFraction) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    val dy = available.y

                    if (dy < 0f && dragOffsetY.value > 0f) {
                        val consume = (-dy).coerceAtMost(dragOffsetY.value)
                        scope.launch { dragOffsetY.snapTo(dragOffsetY.value - consume) }
                        return Offset(0f, -consume)
                    }

                    if (dy < 0f && dragOffsetY.value <= 0.01f && sheetFractionAnim.value < maxSheetFraction && expansionRangePx > 0f) {
                        val deltaFraction = (-dy) / expansionRangePx
                        val newFraction =
                            (sheetFractionAnim.value + deltaFraction).coerceAtMost(maxSheetFraction)
                        val consumed = (newFraction - sheetFractionAnim.value) * expansionRangePx

                        if (consumed > 0f) {
                            draggedUpFraction[0] += newFraction - sheetFractionAnim.value
                            if (deferConfigured && draggedUpFraction[0] > REVEAL_DRAG_FRACTION) {
                                launcherViewModel.revealAllApps()
                            }
                            scope.launch { sheetFractionAnim.snapTo(newFraction) }
                            return Offset(0f, -consumed)
                        }
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                    val dy = available.y

                    if (sheetFractionAnim.value > effectiveMinSheetFraction && expansionRangePx > 0f) {
                        val deltaFraction = dy / expansionRangePx
                        val newFraction =
                            (sheetFractionAnim.value - deltaFraction).coerceAtLeast(effectiveMinSheetFraction)
                        val consumed = (sheetFractionAnim.value - newFraction) * expansionRangePx

                        if (consumed > 0f) {
                            draggedUpFraction[0] -= sheetFractionAnim.value - newFraction
                            scope.launch { sheetFractionAnim.snapTo(newFraction) }
                            return Offset(0f, consumed)
                        }
                    }

                    if (sheetFractionAnim.value <= effectiveMinSheetFraction) {
                        scope.launch { dragOffsetY.snapTo((dragOffsetY.value + dy).coerceAtLeast(0f)) }
                        return Offset(0f, dy)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    // The drag is over, whatever comes next is a new one
                    draggedUpFraction[0] = 0f
                    if (available.y < 0f && dragOffsetY.value <= 0.01f && sheetFractionAnim.value < maxSheetFraction) {
                        if (deferConfigured) launcherViewModel.revealAllApps()
                        sheetFractionAnim.animateTo(
                            maxSheetFraction,
                            motionScheme.fastSpatialSpec()
                        )
                        return available
                    }
                    if (available.y < 0f && dragOffsetY.value > 0f) {
                        dragOffsetY.animateTo(0f, motionScheme.fastSpatialSpec())
                        return available
                    }
                    return Velocity.Zero
                }

                override suspend fun onPostFling(
                    consumed: Velocity,
                    available: Velocity
                ): Velocity {
                    if (sheetFractionAnim.value in (effectiveMinSheetFraction + 0.001f)..<maxSheetFraction) {
                        val target =
                            if (sheetFractionAnim.value >= (effectiveMinSheetFraction + maxSheetFraction) / 2f)
                                maxSheetFraction else effectiveMinSheetFraction
                        if (deferConfigured && target == maxSheetFraction) launcherViewModel.revealAllApps()
                        sheetFractionAnim.animateTo(target, motionScheme.defaultSpatialSpec())
                    }

                    if (sheetFractionAnim.value <= effectiveMinSheetFraction && dragOffsetY.value > 0f) {
                        if (dragOffsetY.value > dismissThresholdPx) handleDismiss(false)
                        else dragOffsetY.animateTo(0f, motionScheme.fastSpatialSpec())
                    }
                    return Velocity.Zero
                }
            }
        }

        // While the icon picker is up, the assistant behind it goes out of focus. The layer only
        // exists for that time, and the animated amount is read inside it, so neither opening
        // the assistant nor the blur animation costs a recomposition of the sheet.
        val iconPickerBlur = animateFloatAsState(
            targetValue = if (iconPicker.isOpen) 1f else 0f,
            animationSpec = tween(300),
            finishedListener = { iconPicker.onClosed() },
            label = "iconPickerBlur"
        )
        val iconPickerBlurModifier = if (iconPicker.app != null) {
            Modifier.graphicsLayer {
                val radius = 24.dp.toPx() * iconPickerBlur.value
                renderEffect = if (radius >= 1f) BlurEffect(radius, radius, TileMode.Clamp) else null
            }
        } else Modifier

        if (iconPicker.app != null && rememberSystemBlurSupported()) {
            val window = activity.window
            val density = LocalDensity.current
            // What the window blurs outside the picker: the user's background blur, if on
            val restingRadius = remember {
                if (preferencesRepository.isBackgroundBlurEnabled()) preferencesRepository.getBlurLevel() else 0
            }
            LaunchedEffect(window) {
                val pickerRadius = with(density) { 32.dp.toPx() }
                // snapshotFlow only emits when the step changes
                snapshotFlow { (iconPickerBlur.value * PICKER_BLUR_STEPS).roundToInt() }.collect { step ->
                    window.setBlurBehind(
                        maxOf(restingRadius, (pickerRadius * step / PICKER_BLUR_STEPS).roundToInt())
                    )
                }
            }
            DisposableEffect(window) {
                onDispose { window.setBlurBehind(restingRadius) }
            }
        }

        Box(modifier = Modifier.fillMaxSize().then(iconPickerBlurModifier).contextMenuStage(menuStage)) {
            val backdropRange = (maxSheetFraction - effectiveMinSheetFraction).coerceAtLeast(0.0001f)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // The sheet fraction is read in the draw phase (and in the layout phase
                    // below), so dragging/animating the sheet doesn't recompose this screen.
                    .drawBehind {
                        val backdropOpacity =
                            ((sheetFractionAnim.value - effectiveMinSheetFraction) / backdropRange)
                                .coerceIn(0f, 1f)
                        drawRect(Color.Black, alpha = backdropOpacity)
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { handleDismiss(true) }
                    )
            )

            AnimatedVisibility(
                visibleState = visibleState,
                enter = slideInVertically(
                    animationSpec = motionScheme.defaultSpatialSpec(),
                    initialOffsetY = { it }
                ),
                exit = slideOutVertically(
                    animationSpec = motionScheme.slowSpatialSpec(),
                    targetOffsetY = { it }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    // Same as fillMaxHeight(fraction), with the fraction read while measuring
                    .layout { measurable, constraints ->
                        val height = if (constraints.hasBoundedHeight) {
                            (constraints.maxHeight * sheetFractionAnim.value).roundToInt()
                                .coerceIn(constraints.minHeight, constraints.maxHeight)
                        } else {
                            constraints.minHeight
                        }
                        val placeable = measurable.measure(
                            if (constraints.hasBoundedHeight) {
                                constraints.copy(minHeight = height, maxHeight = height)
                            } else {
                                constraints
                            }
                        )
                        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                    }
                    .align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
                        .nestedScroll(nestedScrollConnection)
                        .pointerInput(effectiveMinSheetFraction) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    scope.launch {
                                        if (sheetFractionAnim.value <= effectiveMinSheetFraction) {
                                            if (dragOffsetY.value > dismissThresholdPx) {
                                                handleDismiss(false)
                                            } else if (dragOffsetY.value > 0f) {
                                                dragOffsetY.animateTo(
                                                    0f,
                                                    motionScheme.fastSpatialSpec()
                                                )
                                            }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        if (dragOffsetY.value > 0f) {
                                            dragOffsetY.animateTo(
                                                0f,
                                                motionScheme.fastSpatialSpec()
                                            )
                                        }
                                    }
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    if (sheetFractionAnim.value <= effectiveMinSheetFraction && dragAmount > 0f) {
                                        change.consume()
                                        scope.launch {
                                            dragOffsetY.snapTo(
                                                (dragOffsetY.value + dragAmount).coerceAtLeast(
                                                    0f
                                                )
                                            )
                                        }
                                    } else if (dragAmount < 0f && dragOffsetY.value > 0f) {
                                        change.consume()
                                        val consume = (-dragAmount).coerceAtMost(dragOffsetY.value)
                                        scope.launch { dragOffsetY.snapTo(dragOffsetY.value - consume) }
                                    }
                                }
                            )
                        }
                ) {
                    val backgroundColor = if (blurEnabled)
                        Color(0xAA000000)
                    else Color.Black
                    val noiseBrush = if (blurEnabled) rememberNoiseBrush() else null

                    InvertedCorners(
                        cornerRadius = cornerRadius,
                        backgroundColor = backgroundColor,
                        onDismiss = { handleDismiss(true) }
                    )

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .then(
                                if (blurEnabled && noiseBrush != null) {
                                    Modifier.drawBehind {
                                        drawRect(
                                            brush = noiseBrush,
                                            alpha = 0.15f,
                                            blendMode = BlendMode.Screen
                                        )
                                    }
                                } else Modifier
                            ),
                        color = backgroundColor,
                        contentColor = Color.White,
                        tonalElevation = 0.dp
                    ) {
                        var showHiddenApps by remember { mutableStateOf(false) }

                        val biometricPrompt = remember {
                            val executor = ContextCompat.getMainExecutor(activity)
                            androidx.biometric.BiometricPrompt(
                                activity,
                                executor,
                                object : BiometricPrompt.AuthenticationCallback() {
                                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                        super.onAuthenticationSucceeded(result)
                                        showHiddenApps = true
                                    }
                                })
                        }

                        val promptInfo = remember {
                            BiometricPrompt.PromptInfo.Builder()
                                .setTitle(resources.getString(R.string.biometric_authenticate_title))
                                .setSubtitle(resources.getString(R.string.biometric_authenticate_subtitle))
                                .setAllowedAuthenticators(
                                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                                )
                                .build()
                        }

                        val authenticateForHiddenApps: () -> Unit = {
                            biometricPrompt.authenticate(promptInfo)
                        }

                        DisposableEffect(showHiddenApps) {
                            val window = activity.window
                            if (showHiddenApps) {
                                window?.addFlags(
                                    android.view.WindowManager.LayoutParams.FLAG_SECURE
                                )
                            }
                            onDispose {
                                window?.clearFlags(
                                    android.view.WindowManager.LayoutParams.FLAG_SECURE
                                )
                            }
                        }

                        val topPadding = with(LocalDensity.current) {
                            (WindowInsets.statusBars.getTop(this)
                                .toDp() - cornerRadius).coerceAtLeast(0.dp)
                        }

                        // What the multi-select bar shows blurred through it: the mode pager
                        val selectionBackdrop = rememberGlassBackdrop()
                        // Only while the welcome story plays the sheet: room for its caption
                        val captionRoom = LocalSheetDemo.current?.captionRoom ?: 0.dp

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = bottomInsetDp + captionRoom)
                        ) {
                            if (isLandscape) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    val notchPadding = with(LocalDensity.current) {
                                        WindowInsets.statusBars.getTop(this).toDp() + 8.dp
                                    }
                                    val leftSystemInset = with(LocalDensity.current) {
                                        WindowInsets.systemBars.getLeft(this, androidx.compose.ui.unit.LayoutDirection.Ltr).toDp()
                                    }
                                    VerticalModeSwitcher(
                                        selectedMode = selectedMode,
                                        enabledModes = modes,
                                        onModeSelected = modeViewModel::setMode,
                                        onShowHiddenApps = authenticateForHiddenApps,
                                        isBlurEnabled = blurEnabled,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .padding(start = leftSystemInset + notchPadding, end = 12.dp)
                                    )

                                    HorizontalPager(
                                        state = pagerState,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .weight(1f)
                                            .glassBackdropSource(selectionBackdrop) {
                                                appSelection.isActive && blurEnabled
                                            },
                                        beyondViewportPageCount = 0,
                                        // A swipe to another mode would drop the selection
                                        userScrollEnabled = modes.size > 1 && !appSelection.isActive
                                    ) { page ->
                                        when (val mode = modes[page]) {
                                            LauncherMode.HANDWRITING -> HandwritingModeScreen(
                                                onDismiss = { handleDismiss(true) },
                                                launcherViewModel = launcherViewModel,
                                                onAddShortcut = { onMagicWord(setOf(it)) },
                                                onAddGesture = { onGesture(setOf(it)) }
                                            )

                                            LauncherMode.INDEX -> IndexModeScreen(
                                                onDismiss = { handleDismiss(true) },
                                                launcherViewModel = launcherViewModel,
                                                isBlurEnabled = blurEnabled,
                                                letterSwipeEnabled = modes.size == 1,
                                                onAddShortcut = { onMagicWord(setOf(it)) }
                                            )

                                            LauncherMode.KEYBOARD -> KeyboardModeScreen(
                                                onDismiss = { handleDismiss(true) },
                                                launcherViewModel = launcherViewModel,
                                                isActive = page == pagerState.currentPage,
                                                isInitialMode = mode == initialMode,
                                                isBlurEnabled = blurEnabled,
                                                onAddShortcut = { onMagicWord(setOf(it)) }
                                            )

                                            LauncherMode.VOICE -> VoiceModeScreen(
                                                onDismiss = { handleDismiss(true) },
                                                launcherViewModel = launcherViewModel,
                                                isActive = page == pagerState.currentPage,
                                                onAddShortcut = { onMagicWord(setOf(it)) }
                                            )
                                        }
                                    }
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxSize()) {

                                    ModeSwitcher(
                                        selectedMode = selectedMode,
                                        enabledModes = modes,
                                        onModeSelected = modeViewModel::setMode,
                                        onShowHiddenApps = authenticateForHiddenApps,
                                        isBlurEnabled = blurEnabled,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = topPadding)
                                            .padding(horizontal = 16.dp, vertical = 12.dp)
                                    )

                                    HorizontalPager(
                                        state = pagerState,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .glassBackdropSource(selectionBackdrop) {
                                                appSelection.isActive && blurEnabled
                                            },
                                        beyondViewportPageCount = 0,
                                        // A swipe to another mode would drop the selection
                                        userScrollEnabled = modes.size > 1 && !appSelection.isActive
                                    ) { page ->
                                        when (val mode = modes[page]) {
                                            LauncherMode.HANDWRITING -> HandwritingModeScreen(
                                                onDismiss = { handleDismiss(true) },
                                                launcherViewModel = launcherViewModel,
                                                onAddShortcut = { onMagicWord(setOf(it)) },
                                                onAddGesture = { onGesture(setOf(it)) }
                                            )

                                            LauncherMode.INDEX -> IndexModeScreen(
                                                onDismiss = { handleDismiss(true) },
                                                launcherViewModel = launcherViewModel,
                                                isBlurEnabled = blurEnabled,
                                                letterSwipeEnabled = modes.size == 1,
                                                onAddShortcut = { onMagicWord(setOf(it)) }
                                            )

                                            LauncherMode.KEYBOARD -> KeyboardModeScreen(
                                                onDismiss = { handleDismiss(true) },
                                                launcherViewModel = launcherViewModel,
                                                isActive = page == pagerState.currentPage,
                                                isInitialMode = mode == initialMode,
                                                isBlurEnabled = blurEnabled,
                                                onAddShortcut = { onMagicWord(setOf(it)) }
                                            )

                                            LauncherMode.VOICE -> VoiceModeScreen(
                                                onDismiss = { handleDismiss(true) },
                                                launcherViewModel = launcherViewModel,
                                                isActive = page == pagerState.currentPage,
                                                onAddShortcut = { onMagicWord(setOf(it)) }
                                            )
                                        }
                                    }
                                }

                                androidx.compose.animation.AnimatedVisibility(
                                    visible = showHideAppTooltip,
                                    enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
                                    exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = topPadding + 72.dp, end = 16.dp)
                                ) {
                                    val numButtons = modes.size + 1
                                    val totalGapSize = 8.dp * modes.size
                                    val horizontalPadding = 32.dp
                                    val availableWidth = screenWidth - horizontalPadding - totalGapSize
                                    val buttonWidth = availableWidth / numButtons
                                    val caretOffset = buttonWidth / 2

                                    HideAppTooltip(
                                        onDismiss = { launcherViewModel.dismissHideAppTooltip() },
                                        isBlurEnabled = blurEnabled,
                                        caretOffsetFromRight = caretOffset
                                    )
                                }
                            }

                            // Multi-select action bar, Undo pill and category dialog
                            com.joyal.swyplauncher.ui.screens.AppSelectionHost(
                                selection = appSelection,
                                launcherViewModel = launcherViewModel,
                                selectedMode = selectedMode,
                                isBlurEnabled = blurEnabled,
                                backdrop = selectionBackdrop,
                                onMagicWord = onMagicWord,
                                onGesture = onGesture,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )

                            androidx.compose.animation.AnimatedVisibility(
                                visible = showHiddenApps,
                                enter = slideInVertically(tween(400, easing = EaseOut)) { it },
                                exit = slideOutVertically(tween(350, easing = EaseIn)) { it }
                            ) {
                                com.joyal.swyplauncher.ui.screens.HiddenAppsScreen(
                                    onDismiss = { showHiddenApps = false },
                                    launcherViewModel = launcherViewModel
                                )
                            }
                        }
                    }
                }
            }

            if (showUsageStatsPrompt) {
                UsageStatsPermissionPromptDialog(
                    onDismiss = {
                        showUsageStatsPrompt = false
                        launcherViewModel.markUsageStatsPermissionPrompted()
                    },
                    onGrantPermission = {
                        launcherViewModel.openUsageStatsSettings()
                        launcherViewModel.markUsageStatsPermissionPrompted()
                        showUsageStatsPrompt = false
                    }
                )
            }
        }

        // Something a magic word or gesture shows couldn't be opened: what happened, and the fix
        val targetIssue by remember(launcherViewModel) {
            launcherViewModel.uiState.map { it.targetIssue }.distinctUntilChanged()
        }.collectAsState(initial = null)
        targetIssue?.let { issue ->
            val iconCornerRadius by launcherViewModel.cornerRadius.collectAsState()
            val editTrigger = LocalTriggerEditor.current
            TargetProblemSheet(
                target = issue.item.target,
                problem = issue.problem,
                cornerRadiusPercent = iconCornerRadius,
                onChange = { editTrigger?.invoke(issue.item.trigger, issue.item.target.key) },
                onRetry = { scope.launch { if (launcherViewModel.launchTarget(issue.item)) onDismiss() } },
                onRemove = { launcherViewModel.removeTarget(issue.item) },
                onDismiss = launcherViewModel::dismissTargetIssue
            )
        }

        // Icon picker for one app ("Change icon" in its long-press menu), over everything else
        androidx.compose.animation.AnimatedVisibility(
            visible = iconPicker.isOpen,
            enter = fadeIn(tween(220)) + slideInVertically(tween(320, easing = EaseOut)) { it / 8 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(240, easing = EaseIn)) { it / 8 }
        ) {
            val iconCornerRadius by launcherViewModel.cornerRadius.collectAsState()
            iconPicker.app?.let { app ->
                com.joyal.swyplauncher.ui.screens.IconPickerScreen(
                    app = app,
                    iconPackRepository = iconPackRepository,
                    cornerRadius = iconCornerRadius,
                    onDismiss = iconPicker::close
                )
            }
        }
    }
}

@Composable
fun UsageStatsPermissionPromptDialog(
    onDismiss: () -> Unit,
    onGrantPermission: () -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.usage_stats_prompt_title)) },
        text = {
            Text(stringResource(R.string.usage_stats_prompt_message))
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onGrantPermission) {
                Text(stringResource(R.string.allow))
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.not_now))
            }
        }
    )
}

// How far up the sheet must be dragged (as a part of the screen's height) to reveal a deferred app list
private const val REVEAL_DRAG_FRACTION = 0.06f

// How many window updates the icon picker's background blur takes to come in (or go)
private const val PICKER_BLUR_STEPS = 5

/** Blurs everything under this window by [radius] pixels; 0 turns the blur off. */
private fun android.view.Window.setBlurBehind(radius: Int) {
    val params = attributes
    params.blurBehindRadius = radius
    params.flags = if (radius > 0) {
        params.flags or android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND
    } else {
        params.flags and android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
    }
    attributes = params
}

/**
 * Resolves the effective blur state by combining the user preference with the system's
 * runtime support for cross-window blur (see [rememberSystemBlurSupported]). When the system
 * won't blur bg, the sheet falls back to its opaque background instead of looking like a translucent dim layer.
 */
@Composable
private fun rememberEffectiveBlurEnabled(
    preferencesRepository: com.joyal.swyplauncher.domain.repository.PreferencesRepository
): Boolean {
    val userBlurPref = remember { preferencesRepository.isBackgroundBlurEnabled() }
    if (!userBlurPref) return false
    return rememberSystemBlurSupported()
}

@Composable
private fun rememberNoiseBrush(): ShaderBrush {
    return remember {
        ShaderBrush(
            ImageShader(
                noiseImageBitmap,
                TileMode.Repeated,
                TileMode.Repeated
            )
        )
    }
}

// The noise tile never changes (fixed seed), so it's generated once per process instead of on
// every assistant open, and written as one pixel array rather than 16K individual draw calls.
private val noiseImageBitmap by lazy {
    val noiseSize = 128
    val pixels = IntArray(noiseSize * noiseSize)
    val random = java.util.Random(42) // Fixed seed for consistent pattern

    for (x in 0 until noiseSize) {
        for (y in 0 until noiseSize) {
            val brightness = random.nextInt(128) + 128 // 128-255 range for lighter noise
            val alpha = random.nextInt(60) + 30 // 30-90 range for visibility
            pixels[y * noiseSize + x] = android.graphics.Color.argb(
                alpha,
                brightness,
                brightness,
                brightness
            )
        }
    }

    android.graphics.Bitmap.createBitmap(
        pixels,
        noiseSize,
        noiseSize,
        android.graphics.Bitmap.Config.ARGB_8888
    ).asImageBitmap()
}



@Composable
private fun InvertedCorners(
    cornerRadius: androidx.compose.ui.unit.Dp,
    backgroundColor: Color,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(cornerRadius)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Box(
            modifier = Modifier
                .size(cornerRadius)
                .align(Alignment.TopStart)
                .background(backgroundColor, InvertedCornerShapeTopLeft())
        )
        Box(
            modifier = Modifier
                .size(cornerRadius)
                .align(Alignment.TopEnd)
                .background(backgroundColor, InvertedCornerShapeTopRight())
        )
    }
}

@Composable
fun ModeSwitcher(
    selectedMode: LauncherMode,
    enabledModes: List<LauncherMode>,
    onModeSelected: (LauncherMode) -> Unit,
    onShowHiddenApps: () -> Unit,
    isBlurEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        val allModes = listOf(
            Triple(R.drawable.ic_handwriting, stringResource(R.string.mode_draw), LauncherMode.HANDWRITING),
            Triple(R.drawable.ic_index, stringResource(R.string.mode_index), LauncherMode.INDEX),
            Triple(R.drawable.ic_keyboard, stringResource(R.string.mode_type), LauncherMode.KEYBOARD),
            Triple(R.drawable.ic_microphone, stringResource(R.string.mode_voice), LauncherMode.VOICE)
        )

        val modes = enabledModes.mapNotNull { enabledMode ->
            allModes.find { it.third == enabledMode }
        }

        modes.forEachIndexed { index, (icon, label, mode) ->
            if (index > 0) Spacer(Modifier.width(8.dp))
            ModeButton(
                iconRes = icon,
                label = label,
                isSelected = selectedMode == mode,
                onClick = { onModeSelected(mode) },
                isBlurEnabled = isBlurEnabled
            )
        }

        Spacer(Modifier.width(8.dp))
        ModeButton(
            iconRes = R.drawable.ic_settings,
            label = stringResource(R.string.settings),
            isSelected = false,
            onClick = {
                context.startActivity(
                    Intent(
                        context,
                        com.joyal.swyplauncher.SettingsActivity::class.java
                    ).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    })
            },
            onDoubleTap = onShowHiddenApps,
            isBlurEnabled = isBlurEnabled
        )
    }
}

// Unselected -> selected shape morph for the mode buttons. Building a Morph matches up the two
// polygons' features, which is costly, so one instance is shared by every button and every open.
// MaterialShapes has no stable equivalent yet (still experimental in Material 3 1.5), so the
// opt-in is confined to these two declarations.
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val modeButtonMorph by lazy { Morph(MaterialShapes.Cookie4Sided, MaterialShapes.Cookie7Sided) }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val settingsButtonShape by lazy { MaterialShapes.Sunny }

/**
 * Builds the two shapes above. The first touch of [MaterialShapes] constructs every shape in it,
 * which on low-end phones is slow enough to stall the assistant's first draw (seen as an ANR),
 * so [AssistActivity] calls this on a background thread while the first frame is composed.
 */
internal fun prewarmModeButtonShapes() {
    modeButtonMorph
    settingsButtonShape
}

@Composable
fun RowScope.ModeButton(
    iconRes: Int,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    onDoubleTap: (() -> Unit)? = null,
    isBlurEnabled: Boolean = false
) {
    // Use Sunny shape for settings icon, otherwise use cookie shapes
    val isSettingsIcon = iconRes == R.drawable.ic_settings
    val motionScheme = MotionScheme.expressive()

    val (backgroundColor, contentColor) = when {
        isSelected && isBlurEnabled -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        isSelected -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        isSettingsIcon -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    val morphProgress = remember { Animatable(if (isSelected) 1f else 0f) }
    val rotationDegrees = remember { Animatable(if (isSelected) 180f else 0f) }

    LaunchedEffect(isSelected) {
        launch {
            morphProgress.animateTo(
                if (isSelected) 1f else 0f,
                motionScheme.slowSpatialSpec()
            )
        }
        launch {
            rotationDegrees.animateTo(
                if (isSelected) 180f else 0f,
                motionScheme.slowSpatialSpec()
            )
        }
    }

    Box(
        modifier = Modifier
            .height(48.dp)
            .weight(1f)
            .then(
                if (onDoubleTap != null) {
                    Modifier.combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                        onDoubleClick = onDoubleTap
                    )
                } else {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick
                    )
                }
            )
            // drawWithCache: the shape path is rebuilt only when the size or the morph progress
            // changes, not each time something else on the sheet redraws.
            .drawWithCache {
                val androidPath = android.graphics.Path()

                if (isSettingsIcon) {
                    settingsButtonShape.toPath(androidPath)
                } else {
                    modeButtonMorph.toPath(morphProgress.value, androidPath)
                }

                val bounds = android.graphics.RectF()
                androidPath.computeBounds(bounds, true)
                val scale = size.minDimension / maxOf(bounds.width(), bounds.height())

                android.graphics.Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(
                        (size.width - bounds.width() * scale) / 2f - bounds.left * scale,
                        (size.height - bounds.height() * scale) / 2f - bounds.top * scale
                    )
                    androidPath.transform(this)
                }

                val composePath = androidPath.asComposePath()

                onDrawBehind {
                    rotate(rotationDegrees.value, center) {
                        // Draw filled background
                        drawPath(composePath, backgroundColor)

                        // Draw semi-transparent white outline when blur is enabled
                        if (isBlurEnabled) {
                            drawPath(
                                composePath,
                                color = Color.White.copy(alpha = 0.2f),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f)
                            )
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(24.dp)
        )
    }
}

/**
 * Vertical ModeSwitcher for landscape orientation.
 * Arranges mode buttons in a vertical column instead of horizontal row.
 */
@Composable
fun VerticalModeSwitcher(
    selectedMode: LauncherMode,
    enabledModes: List<LauncherMode>,
    onModeSelected: (LauncherMode) -> Unit,
    onShowHiddenApps: () -> Unit,
    isBlurEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
    ) {
        val allModes = listOf(
            Triple(R.drawable.ic_handwriting, stringResource(R.string.mode_draw), LauncherMode.HANDWRITING),
            Triple(R.drawable.ic_index, stringResource(R.string.mode_index), LauncherMode.INDEX),
            Triple(R.drawable.ic_keyboard, stringResource(R.string.mode_type), LauncherMode.KEYBOARD),
            Triple(R.drawable.ic_microphone, stringResource(R.string.mode_voice), LauncherMode.VOICE)
        )

        val modes = enabledModes.mapNotNull { enabledMode ->
            allModes.find { it.third == enabledMode }
        }

        modes.forEach { (icon, label, mode) ->
            VerticalModeButton(
                iconRes = icon,
                label = label,
                isSelected = selectedMode == mode,
                onClick = { onModeSelected(mode) },
                isBlurEnabled = isBlurEnabled
            )
        }

        VerticalModeButton(
            iconRes = R.drawable.ic_settings,
            label = stringResource(R.string.settings),
            isSelected = false,
            onClick = {
                context.startActivity(
                    Intent(
                        context,
                        com.joyal.swyplauncher.SettingsActivity::class.java
                    ).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    })
            },
            onDoubleTap = onShowHiddenApps,
            isBlurEnabled = isBlurEnabled
        )
    }
}

@Composable
fun ColumnScope.VerticalModeButton(
    iconRes: Int,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    onDoubleTap: (() -> Unit)? = null,
    isBlurEnabled: Boolean = false
) {
    val isSettingsIcon = iconRes == R.drawable.ic_settings
    val motionScheme = MotionScheme.expressive()

    val (backgroundColor, contentColor) = when {
        isSelected && isBlurEnabled -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        isSelected -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        isSettingsIcon -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    val morphProgress = remember { Animatable(if (isSelected) 1f else 0f) }
    val rotationDegrees = remember { Animatable(if (isSelected) 180f else 0f) }

    LaunchedEffect(isSelected) {
        launch {
            morphProgress.animateTo(
                if (isSelected) 1f else 0f,
                motionScheme.slowSpatialSpec()
            )
        }
        launch {
            rotationDegrees.animateTo(
                if (isSelected) 180f else 0f,
                motionScheme.slowSpatialSpec()
            )
        }
    }

    Box(
        modifier = Modifier
            .size(48.dp) // Fixed size for vertical layout
            .then(
                if (onDoubleTap != null) {
                    Modifier.combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                        onDoubleClick = onDoubleTap
                    )
                } else {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick
                    )
                }
            )
            // Path cached across redraws; see ModeButton
            .drawWithCache {
                val androidPath = android.graphics.Path()

                if (isSettingsIcon) {
                    settingsButtonShape.toPath(androidPath)
                } else {
                    modeButtonMorph.toPath(morphProgress.value, androidPath)
                }

                val bounds = android.graphics.RectF()
                androidPath.computeBounds(bounds, true)
                val scale = size.minDimension / maxOf(bounds.width(), bounds.height())

                android.graphics.Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(
                        (size.width - bounds.width() * scale) / 2f - bounds.left * scale,
                        (size.height - bounds.height() * scale) / 2f - bounds.top * scale
                    )
                    androidPath.transform(this)
                }

                val composePath = androidPath.asComposePath()

                onDrawBehind {
                    rotate(rotationDegrees.value, center) {
                        drawPath(composePath, backgroundColor)

                        if (isBlurEnabled) {
                            drawPath(
                                composePath,
                                color = Color.White.copy(alpha = 0.2f),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f)
                            )
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(24.dp)
        )
    }
}

class InvertedCornerShapeTopLeft : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        return Outline.Generic(Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, 0f)
            arcTo(Rect(0f, 0f, size.width, size.height), -180f, -90f, false)
            close()
        })
    }
}

class InvertedCornerShapeTopRight : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        return Outline.Generic(Path().apply {
            moveTo(size.width, size.height)
            lineTo(size.width, 0f)
            arcTo(Rect(0f, 0f, size.width, size.height), 0f, 90f, false)
            close()
        })
    }
}

@Composable
fun HideAppTooltip(
    onDismiss: () -> Unit,
    isBlurEnabled: Boolean,
    caretOffsetFromRight: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    rememberCoroutineScope()

    // Auto-dismiss after 5 seconds
    LaunchedEffect(Unit) {
        delay(5000)
        onDismiss()
    }

    val backgroundColor = if (isBlurEnabled)
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.9f)
    else
        MaterialTheme.colorScheme.tertiaryContainer

    val contentColor = MaterialTheme.colorScheme.onTertiaryContainer

    Column(
        modifier = modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onDismiss
        ),
        horizontalAlignment = Alignment.End
    ) {
        // Caret pointing upwards
        Box(
            modifier = Modifier
                .width(16.dp)
                .height(8.dp)
                .offset(x = -(caretOffsetFromRight - 8.dp)) // Center caret relative to button center
                .drawBehind {
                    val path = Path().apply {
                        moveTo(size.width / 2f, 0f) // Top point
                        lineTo(size.width, size.height) // Bottom right
                        lineTo(0f, size.height) // Bottom left
                        close()
                    }
                    drawPath(path, backgroundColor)
                }
        )

        // Tooltip content
        Row(
            modifier = Modifier
                .background(backgroundColor, RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_settings),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.hide_app_tooltip_text),
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor
            )
        }
    }
}