package com.joyal.swyplauncher.ui.welcome

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import android.view.RoundedCorner
import android.view.WindowManager
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.SettingsActivity
import com.joyal.swyplauncher.domain.repository.CurrencyRepository
import com.joyal.swyplauncher.domain.repository.PreferencesRepository
import com.joyal.swyplauncher.domain.repository.WelcomeStage
import com.joyal.swyplauncher.ui.prewarmModeButtonShapes
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos

/**
 * The first open: a short story in which the real assistant sheet answers questions over everyday
 * apps, then "Select ways to open", where the person sets up the gesture and tries it. See
 * [WelcomeStory] for the script and [StorySheet] for how the sheet is played.
 */
@AndroidEntryPoint
class WelcomeActivity : AppCompatActivity() {

    @Inject
    lateinit var preferencesRepository: PreferencesRepository

    @Inject
    lateinit var currencyRepository: CurrencyRepository

    @Inject
    internal lateinit var storySheetFactory: StorySheetFactory

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.isNavigationBarContrastEnforced = false

        // Already watched: straight to the ways to open
        if (preferencesRepository.getWelcomeStage() == WelcomeStage.NEW) startStory()
        lifecycleScope.launch(Dispatchers.Default) { prewarmModeButtonShapes() }

        lifecycleScope.launch {
            val known = withContext(Dispatchers.IO) {
                StoryExamples.create(this@WelcomeActivity, currencyRepository.getNativeCurrencyCode())
            }
            examples = known
            story?.examples = known
            // Rates come from the network the first time; they are needed some ten seconds in
            val rates = currencyRepository.getRates() as? CurrencyRepository.RatesResult.Success
            hasRates = rates != null && listOf(known.nativeCode, known.foreignCode).all {
                it == rates.base || it in rates.rates
            }
            story?.hasRates = hasRates
        }

        setContent {
            val story = story
            Welcome(story, remember(story) { story?.let { storySheetFactory.get(this) } }, examples)
        }
    }

    private var story by mutableStateOf<WelcomeStory?>(null)
    private var examples by mutableStateOf<StoryExamples?>(null)
    private var hasRates = false

    private fun startStory() {
        story = WelcomeStory(storySheetFactory.get(this), storySheetFactory::readHandwriting).also {
            it.examples = examples
            it.hasRates = hasRates
        }
    }

    @Composable
    private fun Welcome(story: WelcomeStory?, sheet: StorySheet?, examples: StoryExamples?) {
        var isStoryOver by remember(story) { mutableStateOf(story == null) }
        // The gesture has opened Swyp; kept here so that watching again doesn't lose it
        val hasGestureWorked = rememberSaveable { mutableStateOf(false) }
        // 0..1 as green spreads from the replay button, to become the opening's
        val replaying = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        val phoneDensity = LocalDensity.current
        BoxWithConstraints(Modifier.fillMaxSize().background(WelcomeColors.GreenDeep), Alignment.TopCenter) {
            // 360 units across a phone. A tablet or an unfolded phone gets a phone-shaped stage.
            val unit = minOf(
                constraints.maxWidth / STORY_WIDTH, constraints.maxHeight / 600f, phoneDensity.density * 1.35f
            )
            val height = constraints.maxHeight / unit
            val topInset = WindowInsets.statusBars.getTop(phoneDensity) / unit
            val bottomInset = WindowInsets.navigationBars.getBottom(phoneDensity) / unit
            val hasButtons = WindowInsets.tappableElement.getBottom(phoneDensity) > 0
            val calls = remember(hasButtons) { AssistCall.forPhone(hasButtons) }
            SideEffect { story?.call = calls.first() }
            // As Android's launchers measure it: 48dp wide, as tall as the gesture bar or the screen's rounding
            val gestureBar = WindowInsets.mandatorySystemGestures.getBottom(phoneDensity)
            val rounding = LocalView.current.rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0
            val corner = with(phoneDensity) {
                Size(48.dp.toPx(), maxOf(gestureBar.toFloat(), rounding.toFloat(), 24.dp.toPx())) / unit
            }
            val layout = remember(height, topInset, bottomInset, corner) { WaysLayout(height, topInset, bottomInset, corner) }
            val resources = LocalResources.current
            val fontFamilyResolver = LocalFontFamilyResolver.current
            val scenes = remember(resources) {
                StoryScenes(resources, TextMeasurer(fontFamilyResolver, Density(1f), LayoutDirection.Ltr, 24))
            }
            scenes.height = height
            scenes.top = topInset
            // What the sheet leaves in view: it takes 64% of the screen and the navigation bar
            scenes.appHeight = height * 0.36f - bottomInset - topInset + 8f

            // One unit is one dp in all but the sheet. Large text settings count, within what fits.
            CompositionLocalProvider(
                LocalDensity provides Density(unit, phoneDensity.fontScale.coerceIn(1f, 1.15f))
            ) {
                Box(Modifier.width(STORY_WIDTH.dp).fillMaxHeight().clipToBounds()) {
                    if (story != null && sheet != null && !isStoryOver) {
                        Story(story, sheet, scenes, layout, topInset, phoneDensity)
                    }
                    val areWaysShown by remember(story) { derivedStateOf { story == null || story.time >= WAYS_READY } }
                    if (areWaysShown) {
                        var openFromAppIcon by remember {
                            mutableStateOf(preferencesRepository.isOpenFromAppIconEnabled())
                        }
                        if (isStoryOver) Box(Modifier.fillMaxSize().background(WelcomeColors.Ground))
                        WaysToOpenScreen(
                            layout = layout,
                            reveal = { story?.let { it.time - WelcomeStory.TILES } ?: 1f },
                            calls = calls,
                            scenes = scenes,
                            examples = examples,
                            openFromAppIcon = openFromAppIcon,
                            onOpenFromAppIconChange = {
                                openFromAppIcon = it
                                preferencesRepository.setOpenFromAppIcon(it)
                            },
                            worked = hasGestureWorked,
                            onReplay = {
                                if (!replaying.isRunning) scope.launch {
                                    replaying.animateTo(1f, tween(420))
                                    startStory()
                                    // Until the opening is on screen
                                    repeat(2) { withFrameNanos { } }
                                    replaying.snapTo(0f)
                                }
                            },
                            onDone = ::finishWelcome
                        )
                    }
                    Canvas(Modifier.fillMaxSize()) {
                        val spread = replaying.value
                        if (spread > 0f) withStoryUnits(unit) {
                            drawCircle(WelcomeColors.Green, (height + 100f) * easeSoft(spread), layout.replay)
                        }
                    }
                    if (story != null && !isStoryOver) StoryControls(story, sheet, topInset)
                }
            }
        }

        SystemBars(story, isStoryOver)
        if (story != null && !isStoryOver) {
            LaunchedEffect(story) {
                story.play()
                preferencesRepository.setWelcomeStage(WelcomeStage.STORY_SEEN)
                isStoryOver = true
            }
            // Back is "Skip". Ahead of the sheet's own back handling, which would clear its text.
            DisposableEffect(story) {
                playing = story
                val back = OnBackInvokedCallback { story.skip() }
                onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, back)
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                onDispose {
                    playing = null
                    onBackInvokedDispatcher.unregisterOnBackInvokedCallback(back)
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
    }

    /** The app behind, the sheet over it, and the colours that end the story over both. */
    @Composable
    private fun Story(
        story: WelcomeStory, sheet: StorySheet, scenes: StoryScenes, layout: WaysLayout, topInset: Float,
        phoneDensity: Density
    ) {
        val height = layout.height
        val unit = LocalDensity.current.density
        // Bottom of the screen, clear of the navigation bar
        val captionTop = height - layout.bottomInset - CAPTION_HEIGHT - 16f

        val sceneTime by remember(story) { derivedStateOf { StoryScenes.freeze(story.time) } }
        Canvas(Modifier.fillMaxSize()) {
            withStoryUnits(unit) {
                with(scenes) {
                    isCalendarWanted = story.wanted?.isCalendar != false
                    drawApps(sceneTime, story)
                    drawOpening(sceneTime)
                }
            }
        }

        // The sheet is laid out for a phone of at least 850 dp; a shorter one gets it a little smaller
        val sheetDensity = remember(height, unit, phoneDensity) {
            val heightDp = height * unit / phoneDensity.density
            Density(
                phoneDensity.density * (heightDp / 850f).coerceIn(0.7f, 1f), phoneDensity.fontScale.coerceIn(1f, 1.15f)
            )
        }
        val captionRoom = with(sheetDensity) { ((height - layout.bottomInset - captionTop + 6f) * unit).toDp() }
        LaunchedEffect(captionRoom, story.hasCaptionRoom) {
            sheet.demo.captionRoom = if (story.hasCaptionRoom) captionRoom else 0.dp
        }
        val canvas = sheet.demo.canvasBounds
        LaunchedEffect(canvas, captionTop, sheetDensity) {
            if (canvas.isEmpty) return@LaunchedEffect
            with(sheetDensity) {
                // The first size it has is the whole space: the canvas and the "Recognized" row
                val room = captionTop * unit - canvas.top
                story.onCanvas(canvas, room - 64.dp.toPx(), unit)
                // With results, those two share the room with the answer
                sheet.demo.canvasHeight = (room.toDp() - 184.dp).coerceIn(84.dp, 190.dp)
            }
        }
        val portrait = Configuration(LocalConfiguration.current).apply {
            orientation = Configuration.ORIENTATION_PORTRAIT
        }
        CompositionLocalProvider(LocalDensity provides sheetDensity, LocalConfiguration provides portrait) {
            StorySheetHost(sheet, story.isSheetVisible, this@WelcomeActivity, onThemeApplied = ::applySystemBars)
        }

        Pen(story, sheet)
        Pointers(story, sheet, layout, unit, sheetDensity)
        Captions(story, captionTop, height)

        val isEnding by remember(story) { derivedStateOf { story.time >= WelcomeStory.OUTRO } }
        if (isEnding) Canvas(Modifier.fillMaxSize()) {
            withStoryUnits(unit) { with(scenes) { drawColours(story.time, layout.tiles) } }
        }
    }

    /** The finger that writes in the story, and the letter to follow when it's the person's turn. */
    @Composable
    private fun Pen(story: WelcomeStory, sheet: StorySheet) {
        Canvas(Modifier.fillMaxSize()) {
            val origin = sheet.demo.canvasBounds.topLeft - Offset(stageLeft, 0f)
            fun finger(at: Offset, alpha: Float) {
                drawCircle(Color.White, 27.dp.toPx(), origin + at, alpha * 0.2f)
                drawCircle(Color.White, 12.dp.toPx(), origin + at, alpha)
            }
            val time = story.time
            val guide = ramp(time, 21.8f, 22.1f, ::easeSoft) * (1 - ramp(time, 22.1f, 22.3f, ::easeSoft)) *
                (if (story.hasInk || story.penTip != null) 0.35f else 1f)
            if (guide > 0f) {
                val letter = story.guide().flatten()
                for (stroke in story.guide()) for (i in stroke.indices step 3) drawCircle(Color(0xFF8E8A94), 3.dp.toPx(), origin + stroke[i], guide * 0.8f)
                if (story.isTheirTurn && !story.hasInk && story.penTip == null && letter.isNotEmpty()) {
                    val loop = story.waited % 2.4f
                    val alpha = ramp(loop, 0.1f, 0.35f, ::easeSoft) * (1 - ramp(loop, 1.75f, 2.15f, ::easeSoft))
                    finger(letter[(ramp(loop, 0.35f, 1.6f) * letter.lastIndex).toInt()], alpha)
                }
            }
            story.penTip?.let { finger(it, 1f) }
        }
    }

    /** Over the sheet: the gesture that opens it, and a ring round an answer from the moment it is there. */
    @Composable
    private fun Pointers(
        story: WelcomeStory, sheet: StorySheet, layout: WaysLayout, unit: Float, sheetDensity: Density
    ) {
        val pause = story.pause ?: return
        val hasAnswer by remember(story) { derivedStateOf { story.answered > 0f } }
        if (!hasAnswer) {
            if (!pause.isGesture) return
            Canvas(Modifier.fillMaxSize()) {
                val isAgain = pause == Pause.OPEN_AGAIN
                val since = story.sincePause()
                if (since < pause.seconds + 0.6f) withStoryUnits(unit) {
                    drawOpeningGesture(story.call, layout, since, pause.seconds, isAgain)
                }
            }
            return
        }
        val ring = remember { Path() }
        val drawn = remember { Path() }
        val measure = remember { PathMeasure() }
        Canvas(Modifier.fillMaxSize()) {
            if (story.isAppFound && !story.isWantedFound) return@Canvas
            val since = story.answered
            val shown = ramp(since, 0f, 0.6f, ::easeOut)
            val alpha = story.answerAlpha()
            val answer = (if (story.isAppFound) sheet.demo.firstAppBounds(sheetDensity) else sheet.demo.answerBounds())
                .translate(-stageLeft, 0f)
            if (shown <= 0f || alpha <= 0f || answer.isEmpty) return@Canvas
            // Breathes once it is there
            val breath = 0.5f - 0.5f * cos((since - 0.6f).coerceAtLeast(0f) * 2 * PI.toFloat() / 1.1f)
            drawRoundRect(
                WelcomeColors.Green, answer.topLeft, answer.size, CornerRadius(14.dp.toPx()),
                alpha = alpha * shown * (0.07f + 0.1f * breath)
            )
            ring.rewind()
            ring.addRoundRect(RoundRect(answer, CornerRadius(14.dp.toPx())))
            measure.setPath(ring, false)
            drawn.rewind()
            measure.getSegment(0f, measure.length * shown, drawn)
            drawPath(drawn, Color(0xFF2FC796), alpha, line(3.dp.toPx()))
        }
    }

    @Composable
    private fun Captions(story: WelcomeStory, captionTop: Float, height: Float) {
        // The person's apps may reach down to the caption
        Canvas(Modifier.fillMaxSize()) {
            val shown = ramp(story.time, 22.2f, 22.6f, ::easeSoft)
            if (shown > 0f) {
                val top = (captionTop - 34f).dp.toPx()
                drawRect(
                    Brush.verticalGradient(0f to Color.Transparent, 0.1f to Color.Black, startY = top),
                    Offset(0f, top), alpha = shown
                )
            }
        }
        val current by remember(story) {
            derivedStateOf { WelcomeStory.captions.find { story.clockOf(it) >= it.from && story.clockOf(it) < it.to } }
        }
        val caption = current ?: return
        val isTitle = caption.look == Caption.Look.TITLE
        val text = when {
            !caption.takesLetter -> stringResource(story.textOf(caption))
            caption.text == R.string.welcome_your_turn ->
                stringResource(caption.text, story.wanted?.letter.orEmpty(), story.wanted?.label.orEmpty())
            story.isWantedFound -> stringResource(R.string.welcome_found, story.wanted?.label.orEmpty())
            else -> stringResource(caption.text, story.letter)
        }
        key(caption) {
            BasicText(
                text = text,
                modifier = Modifier
                    .offset(24.dp, (if (isTitle) height * 0.6f else if (caption.isHigh) height * 0.44f else captionTop).dp)
                    .width((STORY_WIDTH - 48f).dp)
                    .height(CAPTION_HEIGHT.dp)
                    .graphicsLayer {
                        val clock = story.clockOf(caption)
                        val shown = ramp(clock, caption.from, caption.from + 0.55f, ::easeOut)
                        val gone = ramp(clock, caption.to - 0.3f, caption.to, ::easeSoft)
                        alpha = shown * (1 - gone)
                        translationY = ((1 - shown) * 18f - gone * 8f).dp.toPx()
                    }
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = TextStyle(
                    fontWeight = FontWeight.Bold, lineHeight = 1.06.em, letterSpacing = (-0.02).em,
                    lineBreak = LineBreak.Heading, textAlign = if (isTitle) TextAlign.Center else TextAlign.Start
                ),
                color = ColorProducer { if (caption.look == Caption.Look.INK) WelcomeColors.Ink else Color.White },
                maxLines = 3,
                autoSize = TextAutoSize.StepBased(20.sp, 40.sp, 1.sp)
            )
        }
    }

    // Where the stage starts, on screens wider than it
    private var stageLeft = 0f

    /** Over everything: keeps touches from the sheet, except for the person's own letter. */
    @Composable
    private fun StoryControls(story: WelcomeStory, sheet: StorySheet?, topInset: Float) {
        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { stageLeft = it.positionInWindow().x }
                .pointerInput(story, sheet) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val canvas = sheet?.demo?.canvasBounds ?: return@awaitEachGesture
                        val origin = canvas.topLeft - Offset(stageLeft, 0f)
                        if (story.isTheirTurn && down.position.y >= origin.y) story.touchDown(down.position - origin)
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                            // One finger writes; the others are ignored
                            val change = event.changes.find { it.id == down.id }
                            if (change != null) {
                                change.historical.forEach { story.touchMove(it.position - origin) }
                                if (change.pressed) story.touchMove(change.position - origin)
                            }
                            if (change == null || !change.pressed) break
                        }
                        story.touchUp()
                    }
                }
        ) {
            val isLight by remember(story) { derivedStateOf { story.time < 1.9f } }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = (topInset + 6f).dp, end = 8.dp)
                    .graphicsLayer { alpha = 1 - ramp(story.time, WelcomeStory.OUTRO, WelcomeStory.OUTRO + 0.2f, ::linear) }
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { story.skip() }
                    .height(48.dp)
                    .widthIn(min = 64.dp)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Words(
                    stringResource(R.string.welcome_skip), 18.sp, FontWeight.SemiBold,
                    if (isLight) Color.White else WelcomeColors.Ink, maxLines = 1
                )
            }
        }
    }

    /** The system's bars are drawn over ours, so their icons follow what is under them. */
    @Composable
    private fun SystemBars(story: WelcomeStory?, isStoryOver: Boolean) {
        LaunchedEffect(story, isStoryOver) {
            snapshotFlow {
                val time = story?.time ?: Float.MAX_VALUE
                val isEnding = !isStoryOver && time in WelcomeStory.OUTRO..WelcomeStory.COVERED + 0.4f
                // Dark icons on the status bar, and on the navigation bar
                (time >= 1.9f && !isEnding) to (time >= 1.9f && !isEnding && (isStoryOver || story?.isSheetVisible != true))
            }.distinctUntilChanged().collect { (status, navigation) ->
                hasDarkStatusIcons = status
                hasDarkNavigationIcons = navigation
                applySystemBars()
            }
        }
    }

    private var hasDarkStatusIcons = false
    private var hasDarkNavigationIcons = false

    private fun applySystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = hasDarkStatusIcons
        controller.isAppearanceLightNavigationBars = hasDarkNavigationIcons
    }

    private var playing: WelcomeStory? = null

    // Some phones still send Back as a key, whatever the manifest says
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val story = playing
        if (event.keyCode != KeyEvent.KEYCODE_BACK || story == null) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) story.skip()
        return true
    }

    private fun finishWelcome() {
        preferencesRepository.setWelcomeStage(WelcomeStage.DONE)
        startActivity(
            Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_FROM_WELCOME, true)
        )
        finish()
    }

    private companion object {
        const val CAPTION_HEIGHT = 92f
        // While the answer to the person's letter is on screen and nothing moves
        const val WAYS_READY = 23.6f
    }
}
