package com.joyal.swyplauncher.ui.welcome

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.ui.settings.ActiveLaunchOptions
import com.joyal.swyplauncher.ui.settings.readActiveLaunchOptions
import com.joyal.swyplauncher.ui.settings.requestAddTile
import com.joyal.swyplauncher.ui.settings.requestPinShortcut
import com.joyal.swyplauncher.ui.settings.requestPinWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Everything here is in story units, which the welcome makes one dp each (see WelcomeActivity).

/** Where each way to open Swyp sits. The story's colours settle into the same places. */
internal class WaysLayout(
    val height: Float, topInset: Float, val bottomInset: Float,
    /** The part of each bottom corner from which a swipe opens the assistant. */
    val corner: Size
) {
    val titleTop = topInset + if (height < 700f) 14f else 26f
    /** The middle of the button that plays the story again. */
    val replay = Offset(STORY_WIDTH - 16f - 24f, titleTop + 24f)
    val tiles: List<Rect>

    init {
        val top = titleTop + 84f
        val available = height - bottomInset - 88f - top
        val lead = minOf(216f, available * 0.4f)
        val small = minOf(166f, (available - lead - 2 * GAP) / 2f)
        val width = (STORY_WIDTH - 32f - GAP) / 2f
        tiles = buildList {
            add(Rect(Offset(16f, top), Size(STORY_WIDTH - 32f, lead)))
            for (i in 0..3) add(
                Rect(
                    Offset(16f + i % 2 * (width + GAP), top + lead + GAP + i / 2 * (small + GAP)),
                    Size(width, small)
                )
            )
        }
    }

    private companion object {
        const val GAP = 10f
    }
}

/** A step of setting up the assistant gesture. */
private enum class Step { NONE, ROLE, TRY, WHAT_OPENED, REMAP, OTHER_WAY, WORKED }

/**
 * "Select ways to open", in order of worth: what opens Swyp over any app comes first, the app icon
 * last. Every tile does its job as soon as it is tapped. [reveal] runs 0..1 as the story hands over.
 */
@Composable
internal fun WaysToOpenScreen(
    layout: WaysLayout,
    reveal: () -> Float,
    calls: List<AssistCall>,
    scenes: StoryScenes,
    examples: StoryExamples?,
    openFromAppIcon: Boolean,
    onOpenFromAppIconChange: (Boolean) -> Unit,
    worked: MutableState<Boolean>,
    onReplay: () -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var active by remember { mutableStateOf(ActiveLaunchOptions()) }
    var step by rememberSaveable { mutableStateOf(Step.NONE) }
    var callIndex by rememberSaveable { mutableIntStateOf(0) }
    val call = calls[callIndex.coerceIn(calls.indices)]
    // The gesture has opened Swyp, here, on this phone
    var hasWorked by worked
    var hasSeenSetting by rememberSaveable { mutableStateOf(false) }

    // Everything is set up in system screens and dialogs, so look again on every return
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch {
            active = withContext(Dispatchers.IO) { readActiveLaunchOptions(context) }
            when (step) {
                Step.ROLE -> if (active.assistant) step = Step.TRY
                Step.REMAP -> if (hasSeenSetting) step = Step.TRY
                Step.TRY, Step.WHAT_OPENED -> if (hasWorked) step = Step.WORKED
                else -> Unit
            }
            hasSeenSetting = false
        }
    }
    DisposableEffect(step == Step.TRY || step == Step.WHAT_OPENED) {
        val application = context.applicationContext as android.app.Application
        val watcher = AssistWatcher { hasWorked = true }
        val isPractice = step == Step.TRY || step == Step.WHAT_OPENED
        AssistPractice.isActive = isPractice
        if (isPractice) application.registerActivityLifecycleCallbacks(watcher)
        onDispose {
            AssistPractice.isActive = false
            application.unregisterActivityLifecycleCallbacks(watcher)
        }
    }

    fun addTile() = requestAddTile(context) { active = active.copy(quickSettingsTile = true) }
    fun giveUpOnCall() {
        if (callIndex < calls.lastIndex) callIndex++ else step = Step.OTHER_WAY
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .offset(20.dp, layout.titleTop.dp)
                .width((STORY_WIDTH - 40f).dp)
                .revealed(reveal, 0f)
        ) {
            Words(
                stringResource(R.string.launch_options_popup_title), 29.sp, FontWeight.Bold, maxLines = 1,
                modifier = Modifier.padding(end = 56.dp).fillMaxWidth().height(38.dp).semantics { heading() }
            )
            Words(
                stringResource(R.string.welcome_tap_to_set_up), 17.sp, color = WelcomeColors.InkSoft, maxLines = 1,
                modifier = Modifier.fillMaxWidth().height(26.dp)
            )
        }

        Box(
            Modifier
                .offset((layout.replay.x - 24f).dp, (layout.replay.y - 24f).dp)
                .size(48.dp)
                .revealed(reveal, 0.4f)
                .clip(CircleShape)
                .background(WelcomeColors.Tiles[4])
                .clickable(role = Role.Button, onClick = onReplay),
            contentAlignment = Alignment.Center
        ) {
            Image(
                Icons.Rounded.Replay, stringResource(R.string.welcome_replay), Modifier.size(26.dp),
                colorFilter = ColorFilter.tint(WelcomeColors.Ink)
            )
        }

        val isReady = hasWorked && active.assistant
        WayTile(layout.tiles[0], 0, isReady, reveal, onClick = {
            step = if (active.assistant) Step.TRY else Step.ROLE
        }) {
            CallPicture(call, Modifier.align(Alignment.TopEnd).padding(end = 16.dp).width((layout.tiles[0].height * 0.72f).coerceAtMost(138f).dp))
            Column(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = 16.dp).width(158.dp)) {
                Words(
                    stringResource(if (isReady) R.string.welcome_ready else R.string.welcome_fastest),
                    14.sp, FontWeight.SemiBold, Color.White, maxLines = 1,
                    modifier = Modifier.clip(CircleShape).background(WelcomeColors.GreenText).padding(horizontal = 10.dp, vertical = 2.dp)
                )
                Spacer(Modifier.height(8.dp))
                Words(stringResource(call.label), 23.sp, FontWeight.Bold, maxLines = 3, modifier = Modifier.heightIn(max = 84.dp))
                Spacer(Modifier.height(3.dp))
                Words(stringResource(R.string.welcome_works_anywhere), 15.sp, color = WelcomeColors.InkSoft, maxLines = 2)
            }
        }
        SmallWay(layout, 1, R.string.welcome_way_quick_settings, active.quickSettingsTile, reveal, ::addTile) { QuickSettingsPicture(it) }
        SmallWay(layout, 2, R.string.welcome_way_widget, active.widget, reveal, { requestPinWidget(context) }) { WidgetPicture(it) }
        SmallWay(layout, 3, R.string.welcome_way_shortcut, active.shortcut, reveal, { requestPinShortcut(context) }) { ShortcutPicture(it) }
        SmallWay(layout, 4, R.string.welcome_way_app_icon, openFromAppIcon, reveal, { onOpenFromAppIconChange(!openFromAppIcon) }) { AppIconPicture(it) }

        val isAnyOn = isReady || active.quickSettingsTile || active.widget || active.shortcut || openFromAppIcon
        MainButton(
            stringResource(if (isAnyOn) R.string.welcome_done else R.string.welcome_maybe_later), onDone,
            Modifier.align(Alignment.BottomCenter).padding(bottom = (layout.bottomInset + 16f).dp).revealed(reveal, 0.4f)
        )

        // Doing it once, for real
        AnimatedVisibility(step == Step.TRY || step == Step.WHAT_OPENED, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            PracticeScreen(
                layout, call, scenes, examples,
                hasOpened = { hasWorked },
                onDidNotOpen = { if (call.isKey) step = Step.WHAT_OPENED else giveUpOnCall() }
            )
        }

        SetupCard(step, layout.bottomInset, onDismiss = { step = Step.NONE }) { shown ->
            when (shown) {
                Step.ROLE -> {
                    val isList = remember { context.opensAssistantList() }
                    fun open() {
                        hasSeenSetting = context.openAssistantSettings()
                    }
                    StepLabel(1)
                    CardTitle(R.string.welcome_role_title)
                    SettingPicture(stringResource(R.string.app_name), isApp = true, isFirstPage = !isList, onClick = ::open)
                    CardText(if (isList) R.string.welcome_role_list else R.string.welcome_role_page)
                    MainButton(stringResource(R.string.open_settings), ::open)
                    QuietButton(stringResource(R.string.not_now)) { step = Step.NONE }
                }

                Step.WHAT_OPENED -> {
                    CardTitle(R.string.welcome_what_opened)
                    Row(Modifier.padding(top = 14.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OpenedChoice(true, Modifier.weight(1f)) { hasWorked = true; step = Step.WORKED }
                        OpenedChoice(false, Modifier.weight(1f)) { step = Step.REMAP }
                    }
                    QuietButton(stringResource(R.string.welcome_something_else)) { step = Step.REMAP }
                }

                Step.REMAP -> {
                    val isSide = call == AssistCall.SIDE
                    val hasPage = remember { context.hasPowerButtonPage() }
                    CardTitle(if (isSide) R.string.welcome_remap_title_side else R.string.welcome_remap_title_power)
                    fun open() {
                        hasSeenSetting = context.openPowerButtonSettings()
                    }
                    SettingPicture(stringResource(R.string.welcome_digital_assistant), isApp = false, isFirstPage = false, onClick = ::open)
                    val hasNote = isSide || hasPage
                    CardText(
                        when {
                            isSide -> R.string.welcome_remap_side
                            hasPage -> R.string.welcome_remap_power
                            else -> R.string.welcome_remap_search
                        },
                        color = WelcomeColors.Ink, bottom = if (hasNote) 8.dp else 18.dp
                    )
                    // The button no longer does this by itself
                    if (hasNote) CardText(if (isSide) R.string.welcome_turn_off_side else R.string.welcome_turn_off_power, 12.sp, WelcomeColors.InkFaint)
                    MainButton(stringResource(R.string.open_settings), ::open)
                    QuietButton(stringResource(R.string.welcome_another_way)) { step = Step.OTHER_WAY }
                }

                Step.OTHER_WAY -> {
                    CardTitle(R.string.welcome_other_title)
                    CardText(R.string.welcome_other_text)
                    MainButton(stringResource(R.string.welcome_other_button), { step = Step.NONE; addTile() })
                    QuietButton(stringResource(R.string.not_now)) { step = Step.NONE }
                }

                Step.WORKED -> {
                    CardTitle(R.string.welcome_worked_title)
                    CardText(R.string.welcome_worked_text, 20.sp)
                    MainButton(stringResource(R.string.welcome_finish), { step = Step.NONE })
                    Spacer(Modifier.height(10.dp))
                }

                Step.NONE, Step.TRY -> Unit
            }
        }
        BackHandler(step != Step.NONE) { step = Step.NONE }
    }
}

/** Slides up and fades in with the story's last second, [delay] of the way into it. */
private fun Modifier.revealed(reveal: () -> Float, delay: Float) = graphicsLayer {
    val shown = ramp(reveal(), delay, (delay + 0.5f).coerceAtMost(1f), ::easeOut)
    alpha = shown
    translationY = (1 - shown) * 14.dp.toPx()
}

@Composable
private fun WayTile(
    place: Rect, index: Int, isOn: Boolean, reveal: () -> Float, onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier
            .offset(place.left.dp, place.top.dp)
            .size(place.width.dp, place.height.dp)
            .graphicsLayer { alpha = ramp(reveal(), 0.1f + index * 0.05f, 0.45f + index * 0.05f, ::easeSoft) }
            .clip(shape)
            .background(WelcomeColors.Tiles[index])
            .then(if (isOn) Modifier.border(2.5.dp, WelcomeColors.GreenText, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = isOn }
    ) {
        content()
        Canvas(Modifier.align(if (index == 0) Alignment.BottomEnd else Alignment.TopEnd).padding(11.dp).size(26.dp)) {
            val unit = size.width / 26f
            if (isOn) {
                drawCircle(WelcomeColors.GreenText)
                val tick = Path().apply { moveTo(8f * unit, 13.4f * unit); lineTo(11.6f * unit, 17f * unit); lineTo(18.4f * unit, 9.4f * unit) }
                drawPath(tick, Color.White, style = line(2.2f * unit))
            } else if (index == 4) {
                // Not something to add, but something to turn on
                drawCircle(WelcomeColors.InkSoft, 10f * unit, style = line(2f * unit))
            } else {
                drawLine(WelcomeColors.InkSoft, Offset(13f * unit, 7.5f * unit), Offset(13f * unit, 18.5f * unit), 2f * unit)
                drawLine(WelcomeColors.InkSoft, Offset(7.5f * unit, 13f * unit), Offset(18.5f * unit, 13f * unit), 2f * unit)
            }
        }
    }
}

@Composable
private fun SmallWay(
    layout: WaysLayout, index: Int, @StringRes label: Int, isOn: Boolean, reveal: () -> Float,
    onClick: () -> Unit, picture: @Composable (Modifier) -> Unit
) = WayTile(layout.tiles[index], index, isOn, reveal, onClick) {
    val height = layout.tiles[index].height
    picture(Modifier.padding(start = 10.dp, top = 12.dp).height((height - 70f).coerceIn(30f, 64f).dp))
    Words(
        stringResource(label), 17.sp, FontWeight.SemiBold, maxLines = 2,
        modifier = Modifier.align(Alignment.BottomStart).padding(start = 15.dp, end = 12.dp, bottom = 12.dp).heightIn(max = 46.dp)
    )
}

/** Text that rather gets smaller than cut off: translations vary, the places here don't. */
@Composable
internal fun Words(
    text: String,
    size: TextUnit,
    weight: FontWeight = FontWeight.Normal,
    color: Color = WelcomeColors.Ink,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE
) = BasicText(
    text, modifier,
    TextStyle(fontSize = size, fontWeight = weight, lineHeight = size * 1.18f, textAlign = align, hyphens = Hyphens.Auto),
    color = ColorProducer { color },
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    autoSize = if (maxLines == Int.MAX_VALUE) null else TextAutoSize.StepBased(size * 0.6f, size, 0.5.sp)
)

@Composable
internal fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Box(
    modifier
        .padding(horizontal = 16.dp)
        .fillMaxWidth()
        .height(56.dp)
        .clip(CircleShape)
        .background(WelcomeColors.Ink)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 20.dp),
    contentAlignment = Alignment.Center
) { Words(text, 19.sp, FontWeight.SemiBold, Color.White, align = TextAlign.Center, maxLines = 1) }

@Composable
internal fun QuietButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(
    modifier.fillMaxWidth().height(52.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center
) { Words(text, 17.sp, FontWeight.SemiBold, align = TextAlign.Center, maxLines = 1) }

@Composable
internal fun StepLabel(step: Int, modifier: Modifier = Modifier) =
    Words(stringResource(R.string.welcome_step, step), 16.sp, color = WelcomeColors.InkSoft, modifier = modifier.padding(horizontal = 20.dp))

@Composable
private fun CardTitle(@StringRes text: Int) = Words(
    stringResource(text), 25.sp, FontWeight.Bold,
    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp).semantics { heading() }
)

@Composable
private fun CardText(
    @StringRes text: Int, size: TextUnit = 17.sp, color: Color = WelcomeColors.InkSoft, bottom: Dp = 18.dp
) = Words(stringResource(text), size, color = color, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = bottom))

/** The card a setup step is on. It keeps its content while it slides away. */
@Composable
private fun SetupCard(step: Step, bottomInset: Float, onDismiss: () -> Unit, content: @Composable (Step) -> Unit) {
    val isShown = step != Step.NONE && step != Step.TRY
    var shown by remember { mutableStateOf(step) }
    if (isShown) shown = step
    val ease = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f)
    AnimatedVisibility(isShown, enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f))
                .clickable(remember { MutableInteractionSource() }, null, onClickLabel = stringResource(R.string.close), onClick = onDismiss)
        )
    }
    Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        AnimatedVisibility(
            isShown,
            enter = slideInVertically(tween(420, easing = ease)) { it * 11 / 10 },
            exit = slideOutVertically(tween(260)) { it * 11 / 10 }
        ) {
            Column(
                Modifier
                    .padding(start = 12.dp, end = 12.dp, bottom = (bottomInset + 12f).dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(30.dp))
                    .background(Color.White)
                    // Taps on the card are not taps beside it
                    .pointerInput(Unit) { }
                    .verticalScroll(rememberScrollState())
                    .padding(top = 24.dp, bottom = 10.dp)
            ) { content(shown) }
        }
    }
}

@Composable
private fun OpenedChoice(isSwyp: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val padding = if (isSwyp) Modifier.padding(start = 20.dp) else Modifier.padding(end = 20.dp)
    Column(
        modifier.then(padding).clip(RoundedCornerShape(22.dp)).background(WelcomeColors.Ground)
            .clickable(role = Role.Button, onClick = onClick).padding(vertical = 16.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OpenedPicture(isSwyp, Modifier.height(120.dp))
        Words(
            if (isSwyp) "Swyp" else stringResource(R.string.welcome_power_menu), 19.sp, FontWeight.SemiBold,
            align = TextAlign.Center, maxLines = 1
        )
    }
}

/**
 * The person makes the gesture themselves, over the story's chat. The phone answers it: Swyp is the
 * assistant by now, so what opens is Swyp. The corners glow, or a
 * picture shows the key to hold.
 */
@Composable
private fun PracticeScreen(
    layout: WaysLayout, call: AssistCall, scenes: StoryScenes, examples: StoryExamples?,
    hasOpened: () -> Boolean, onDidNotOpen: () -> Unit
) {
    // Holding the key may have opened the power menu: the window lost focus, and Swyp never came
    val isFocused = LocalWindowInfo.current.isWindowFocused
    var lostFocus by remember(call) { mutableStateOf(false) }
    LaunchedEffect(isFocused) {
        if (!isFocused) lostFocus = true
        else if (lostFocus) {
            lostFocus = false
            delay(400)
            if (call.isKey && !hasOpened()) onDidNotOpen()
        }
    }

    val height = layout.height
    Box(Modifier.fillMaxSize().background(WelcomeColors.Ground).pointerInput(Unit) { }) {
        val loop = rememberLoop(5_200)
        Canvas(Modifier.fillMaxSize()) {
            val unit = size.width / STORY_WIDTH
            withStoryUnits(unit) {
                with(scenes) { drawPracticeApp(examples) }
                if (call == AssistCall.CORNER) drawCornerSwipes(layout, loop.value)
            }
        }
        Column(Modifier.offset(y = (height * 0.41f).dp)) {
            StepLabel(2, Modifier.padding(horizontal = 4.dp))
            Words(
                stringResource(R.string.welcome_try_title), 40.sp, FontWeight.Bold, maxLines = 1,
                modifier = Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(50.dp).semantics { heading() }
            )
            Words(stringResource(call.instruction), 22.sp, modifier = Modifier.padding(horizontal = 24.dp))
            Box(
                Modifier.padding(start = 12.dp).height(50.dp).clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onDidNotOpen).padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicText(
                    stringResource(R.string.welcome_did_not_open),
                    style = TextStyle(
                        WelcomeColors.Ink, 17.sp, FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline
                    )
                )
            }
            if (call.isKey) CallPicture(call, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).width(170.dp))
        }
    }
}

internal inline fun DrawScope.withStoryUnits(
    unit: Float, draw: DrawScope.() -> Unit
) {
    val canvas = drawContext.canvas
    canvas.save()
    canvas.scale(unit, unit)
    draw()
    canvas.restore()
}
