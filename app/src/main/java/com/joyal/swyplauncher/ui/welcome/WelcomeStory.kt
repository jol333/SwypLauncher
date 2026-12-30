package com.joyal.swyplauncher.ui.welcome

import androidx.annotation.StringRes
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.InkPoint
import com.joyal.swyplauncher.domain.model.InkStroke
import com.joyal.swyplauncher.domain.model.LauncherMode
import com.joyal.swyplauncher.ui.viewmodel.HandwritingViewModel
import com.joyal.swyplauncher.util.GestureRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin

internal fun ramp(t: Float, from: Float, to: Float, ease: (Float) -> Float = ::easeInOut): Float =
    ease(((t - from) / (to - from)).coerceIn(0f, 1f))

internal fun linear(x: Float) = x
internal fun easeInOut(x: Float): Float = if (x < 0.5f) 4 * x * x * x else 1 - (-2 * x + 2).let { it * it * it } / 2
internal fun easeSoft(x: Float) = x * x * (3 - 2 * x)
internal fun easeOut(x: Float) = 1 - (1 - x) * (1 - x) * (1 - x) * (1 - x)
internal fun easeIn(x: Float) = x * x * x
internal fun easePop(x: Float) = (x - 1).let { 1 + 2.25f * it * it * it + 1.25f * it * it }

internal class Caption(
    val from: Float,
    val to: Float,
    @param:StringRes val text: Int,
    val look: Look = Look.INK,
    // Filled in with the letter the person wrote
    val takesLetter: Boolean = false,
    // Shown in the middle, away from the gesture at the bottom
    val isHigh: Boolean = false,
    // Times count from the start of this pause instead
    val during: Pause? = null
) {
    /** What it stands on: the opening's green, an app, or the sheet. */
    enum class Look { TITLE, INK, SHEET }
}

/** An app that what is behind the sheet calls for, found by the first letter of its own name. */
internal class WantedApp(val identifier: String, val label: String, val letter: String, val isCalendar: Boolean)

/** Where the clock stands still for a while: for the gesture that opens Swyp, or to read an answer. */
internal enum class Pause(val at: Float, val seconds: Float) {
    OPEN(3.85f, 1.85f), OPEN_AGAIN(11.65f, 0.9f), READ_MONEY(14.6f, 2.4f), READ_SIZE(16.7f, 2.6f),
    // All of it can be read before the answer is there
    HEARD(19.25f, 0.9f), READ_TIME(20.4f, 2f),
    // What the chat asks for, before the person is asked to do something about it
    NEED(21.75f, 1.9f), FOUND(24.2f, 1.8f);

    val isGesture get() = this == OPEN || this == OPEN_AGAIN
}

/**
 * The welcome's clock and script. Everything drawn is worked out from [time] (in seconds), and the
 * script types, writes and speaks into the real sheet at its moments. The clock never runs ahead of
 * the phone: a slow frame makes the story slower, not jumpy, and it waits where it needs something.
 */
@Stable
internal class WelcomeStory(
    private val sheet: StorySheet,
    private val readHandwriting: suspend (List<InkStroke>) -> String?
) {
    var time by mutableFloatStateOf(0f)
        private set
    var isSheetVisible by mutableStateOf(false)
        private set

    /** Known shortly after the start; the clock waits for it before the first scene that needs it. */
    var examples by mutableStateOf<StoryExamples?>(null)
    /** Whether exchange rates came in; without them the money scene is left out. */
    var hasRates by mutableStateOf(false)
    private var isMoneySkipped = false

    /** The person's turn to write. */
    var isTheirTurn by mutableStateOf(false)
        private set
    /** Seconds since the person's turn began or they last touched the canvas. */
    var waited by mutableFloatStateOf(0f)
        private set
    var hasInk by mutableStateOf(false)
        private set
    var letter by mutableStateOf(DEFAULT_LETTER)
        private set

    /** What the person is to look for; null if this phone has no app that fits. */
    var wanted by mutableStateOf<WantedApp?>(null)
        private set
    /** Whether the letter they wrote is the one that finds [wanted]. */
    val isWantedFound get() = letter == wanted?.letter

    /** Where the pen of a story-written stroke is, in the handwriting canvas. */
    var penTip by mutableStateOf<Offset?>(null)
        private set

    /** The gesture this phone opens Swyp with. */
    var call by mutableStateOf(AssistCall.CORNER)

    /** The latest pause, still going on or over. */
    var pause by mutableStateOf<Pause?>(null)
        private set
    private var paused by mutableFloatStateOf(0f)
    private var nextPause = 0

    /** Seconds since [pause] began, running on after it. */
    fun sincePause(): Float = pause?.let { paused + (time - it.at).coerceAtLeast(0f) } ?: 0f

    /** 0..1..0 as attention is drawn to what an app shows, before the answer on the sheet. */
    val emphasis by derivedStateOf {
        if (pause?.isGesture != false) 0f else sin(PI.toFloat() * ramp(sincePause(), 0.1f, 0.9f, ::linear))
    }

    /** Seconds since the answer to look at has been on the sheet; 0 while there is none. */
    var answered by mutableFloatStateOf(0f)
        private set

    /** The pause in which the current answer is read. The clock runs on, and the answer is done with, after it. */
    private val answer get() = answers.firstOrNull { time < it.first.at + 0.25f }

    /** How much of the ring round the current answer is to be seen. */
    fun answerAlpha(): Float = answer?.first?.let { 1 - ramp(time, it.at, it.at + 0.25f, ::easeSoft) } ?: 0f

    val isAppFound get() = answer?.first == Pause.FOUND

    // The answer is there as soon as the sheet has laid it out, once all of the question is
    private fun followAnswer(step: Float) {
        val (pause, from) = answer ?: run {
            answered = 0f
            return
        }
        val bounds = if (pause == Pause.FOUND) sheet.demo.resultsBounds else sheet.demo.converterBounds
        answered = if (time < from || bounds.isEmpty) 0f else answered + step
    }

    /** What [caption]'s times are compared with; before all of them if it isn't its turn. */
    fun clockOf(caption: Caption): Float = when (caption.during) {
        null -> time
        pause -> sincePause()
        else -> -1f
    }

    val isOver by derivedStateOf { time >= END }

    /** The answer to the spoken question is a tall one, and gets the caption's place as well. */
    val hasCaptionRoom by derivedStateOf { time !in 19.4f..21.4f }

    /** Which app the sheet is over. */
    fun appAt(index: Int): StoryApp = if (index == 1 && isMoneySkipped) StoryApp.NOTES else apps[index].first

    // The part of the handwriting canvas that no caption covers, in the canvas's own pixels
    private var writingArea = Rect.Zero
    private var unit = 1f
    private var sumScribe: Scribe? = null
    private var letterScribe: Scribe? = null
    private var isTouching = false
    private var strokeLength = 0f
    private var lastPoint = Offset.Zero
    private var waitedForPhone = 0f
    private var nextCue = 0
    private var typed = ""
    private var spoken = ""

    private class Cue(val at: Float, val action: WelcomeStory.() -> Unit)

    private val cues = listOf(
        Cue(SHEET_IN) { waitedForPhone = 0f; sheet.modes.setMode(LauncherMode.HANDWRITING); isSheetVisible = true },
        Cue(9f) { isSheetVisible = false },
        Cue(10.4f) { clearInk(); sheet.modes.setMode(LauncherMode.KEYBOARD); isMoneySkipped = !hasRates },
        Cue(11.7f) { isSheetVisible = true },
        // Already shown in the money scene's place
        Cue(15.1f) { if (isMoneySkipped) time = VOICE_AT - 0.1f },
        Cue(VOICE_AT) { sheet.modes.setMode(LauncherMode.VOICE) },
        Cue(18f) { type("") },
        Cue(19.45f) { sheet.demo.showsSpokenAnswer = true },
        Cue(20.9f) {
            wanted = findWanted()
            sheet.demo.wantedApp = wanted?.identifier
            if (wanted == null) time = OUTRO
            // The first reading loads the model, which takes a moment
            else sheet.prepare { readHandwriting(listOf(letterShape)) }
        },
        Cue(21.1f) { if (time < OUTRO) sheet.modes.setMode(LauncherMode.HANDWRITING) },
        // Covered by the colours by now
        Cue(COVERED + 0.2f) { isSheetVisible = false }
    )

    init {
        sheet.readInkWith(::read)
        sheet.reset()
    }

    /** Runs the clock until the story is over. */
    suspend fun play() {
        var last = 0L
        while (!isOver) withFrameNanos { now ->
            val step = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(MAX_STEP)
            last = now
            advance(step)
        }
    }

    /** To the end: the colours rise and turn into the ways to open Swyp. */
    fun skip() {
        if (time >= OUTRO) return
        isTheirTurn = false
        penTip = null
        pause = null
        nextPause = Pause.entries.size
        time = OUTRO
        nextCue = cues.indexOfFirst { it.at > OUTRO }
    }

    private fun advance(step: Float) {
        run(step)
        // After the clock has moved: a frame behind it, the ring of an answer that is over would flash once more
        followAnswer(step)
    }

    private fun run(step: Float) {
        if (holdForPhone(step) || holdForPause(step) || holdForPerson(step)) return
        time += step
        while (nextCue < cues.size && time >= cues[nextCue].at) cues[nextCue++].action(this)
        write()
        typeAlong()
        speakAlong()
    }

    // The first scene needs the examples; the gesture's sheet needs the apps, or it would show a spinner
    private fun holdForPhone(step: Float): Boolean {
        val isMissing = (time < FIRST_SCENE && time + step >= FIRST_SCENE && examples == null) ||
            (time < Pause.OPEN.at && time + step >= Pause.OPEN.at && waitedForPhone < MAX_WAIT_FOR_APPS &&
                sheet.launcher.uiState.value.isLoading) ||
            // Not laid out yet: it can't be written on
            (time in SUM_FROM..SUM_TO && sumScribe == null && waitedForPhone < MAX_WAIT_FOR_APPS)
        if (isMissing) {
            waitedForPhone += step
            if (time >= SUM_FROM) write()
        }
        return isMissing
    }

    private fun holdForPause(step: Float): Boolean {
        val pauses = Pause.entries
        // Jumped over
        while (nextPause < pauses.size && time > pauses[nextPause].at) nextPause++
        val next = pauses.getOrNull(nextPause) ?: return false
        if (time + step < next.at) return false
        if (pause != next) {
            time = next.at
            paused = 0f
            pause = next
        }
        paused += step
        if (paused < next.seconds) return true
        nextPause++
        return false
    }

    private fun holdForPerson(step: Float): Boolean {
        if (isTheirTurn) {
            if (sheet.handwriting.uiState.value.recognizedText.isNotEmpty()) {
                isTheirTurn = false
                penTip = null
                return false
            }
            if (!isTouching && !hasInk) waited += step
            val pen = sheet.demo.pen
            // Nobody gets stuck: after a while Swyp writes it itself
            if (waited > PATIENCE && pen != null) {
                val scribe = letterScribe
                    ?: Scribe(letterStrokes(wantedLetter, writingArea, unit), 14f * unit).also { letterScribe = it }
                scribe.writeTo((waited - PATIENCE) / 1.2f, pen)
                penTip = scribe.tip
                if (scribe.isDone) hasInk = true
            }
            return true
        }
        if (time < THEIR_TURN && time + step >= THEIR_TURN) {
            time = THEIR_TURN
            isTheirTurn = true
            sheet.handwriting.recognitionDebounceMs = 0
            return true
        }
        return false
    }

    /** [canvas] is the handwriting canvas's size, [clearBelow] how much of it a caption covers. */
    fun onCanvas(canvas: Rect, clearBelow: Float, unit: Float) {
        writingArea = Rect(0f, 0f, canvas.width, clearBelow.coerceAtLeast(80f * unit))
        this.unit = unit
    }

    /** The dotted letter to write over, in the handwriting canvas. */
    fun guide(): List<List<Offset>> =
        if (writingArea.isEmpty) emptyList() else letterStrokes(wantedLetter, writingArea, unit)

    // Their finger. Until they touch the canvas they can take their time.
    fun touchDown(at: Offset) {
        if (!isTheirTurn || letterScribe != null) return
        val pen = sheet.demo.pen ?: return
        isTouching = true
        hasInk = true
        waited = 0f
        strokeLength = 0f
        lastPoint = at
        pen.down(at)
    }

    fun touchMove(to: Offset) {
        if (!isTouching) return
        strokeLength += (to - lastPoint).getDistance()
        lastPoint = to
        sheet.demo.pen?.move(to)
    }

    fun touchUp() {
        if (!isTouching) return
        isTouching = false
        sheet.demo.pen?.up()
        // A tap or a dot isn't a letter: start over
        if (strokeLength < 60f * unit && sheet.handwriting.uiState.value.strokes.size <= 1) clearInk()
    }

    private suspend fun read(strokes: List<InkStroke>): String? {
        if (time < THEIR_TURN) return examples?.sum?.takeIf { sumScribe?.isDone == true }
        letterScribe?.let { return if (it.isDone) wantedLetter.also { written -> letter = written } else null }
        // The letter they were asked for is told by its shape, the moment the finger lifts
        if (strokes.size == 1 && wantedLetter == "C" && withContext(Dispatchers.Default) { isLetterShape(strokes) }) {
            return wantedLetter.also { letter = it }
        }
        // Anything else may go on with another stroke
        delay(HandwritingViewModel.RECOGNITION_DEBOUNCE_MS)
        val written = readHandwriting(strokes)
        val first = written?.trim()?.firstOrNull { it.isLetter() }?.uppercase()
        // Perhaps only the first line of a letter that takes several: the next one starts this over
        if (strokes.size == 1 && wantedLetter != "C" && first != wantedLetter) delay(1_500)
        // Whatever they wrote works. If it can't be read yet, or opens nothing, it is the one they were asked for.
        return (first?.takeIf(::hasAppsUnder) ?: wantedLetter).also { letter = it }
    }

    // Its first stroke, which is all there is to a C
    private val letterShape
        get() = InkStroke(letterStrokes(wantedLetter, Rect(0f, 0f, 360f, 360f), 1f).first().map { InkPoint(it.x, it.y, 0L) })

    private fun isLetterShape(strokes: List<InkStroke>) =
        GestureRecognizer.findBestMatch(strokes, listOfNotNull(GestureRecognizer.toShape(letterShape))) != null

    private val wantedLetter get() = wanted?.letter ?: DEFAULT_LETTER

    // The calendar, by the name it has on this phone. If that can't be drawn, the browser: "Chrome" everywhere.
    private fun findWanted(): WantedApp? {
        val apps = sheet.launcher.uiState.value.apps
        val calendar = apps.find { it.packageName == examples?.calendarPackage }
            ?: apps.find { "calendar" in it.packageName.lowercase() }
        val browser = apps.find { it.packageName == "com.android.chrome" }
        return listOfNotNull(calendar, browser).firstNotNullOfOrNull { app ->
            app.label.trim().take(1).uppercase().takeIf { it.isNotEmpty() && it in DRAWABLE_LETTERS }
                ?.let { WantedApp(app.getIdentifier(), app.label.trim(), it, isCalendar = app === calendar) }
        }
    }

    private fun hasAppsUnder(prefix: String) =
        sheet.launcher.uiState.value.apps.any { it.label.startsWith(prefix, ignoreCase = true) }

    private fun clearInk() {
        hasInk = false
        sheet.handwriting.clearStrokes()
        sheet.launcher.resetFilter(LauncherMode.HANDWRITING)
    }

    private fun write() {
        if (time < SUM_FROM || time > SUM_TO + 0.3f) return
        val pen = sheet.demo.pen ?: return
        val sum = examples?.sum ?: return
        if (writingArea.isEmpty) return
        val scribe = sumScribe ?: Scribe(handwrite(sum, writingArea, unit), 14f * unit).also { sumScribe = it }
        scribe.writeTo(ramp(time, SUM_FROM, SUM_TO, ::linear), pen)
        penTip = scribe.tip.takeIf { time < SUM_TO + 0.2f }
    }

    private fun typeAlong() {
        val money = examples?.money ?: return
        val (text, from) = when {
            time < 12.6f || time >= 18f -> return
            time < 15.1f -> (if (isMoneySkipped) SIZES else money) to 12.6f
            time < 15.4f -> "" to 15.1f
            isMoneySkipped -> return
            else -> SIZES to 15.4f
        }
        type(text.take(ceil(text.length * ramp(time, from, from + 0.9f, ::linear)).toInt()))
    }

    private fun speakAlong() {
        if (time < 18f || time > 20f) return
        val words = examples?.timeQuestion.orEmpty().split(' ')
        say(words.take(ceil(words.size * ramp(time, 18f, 19.1f, ::linear)).toInt()).joinToString(" "))
    }

    private fun type(text: String) {
        if (text != typed) sheet.keyboard.setSearchQuery(text)
        typed = text
    }

    private fun say(words: String) {
        if (words != spoken) sheet.say(words)
        spoken = words
    }

    companion object {
        const val FIRST_SCENE = 1.4f
        const val SHEET_IN = 3.9f
        const val THEIR_TURN = 22.1f
        /** The colours start to rise, cover everything, and settle into the tiles. */
        const val OUTRO = 24.6f
        const val COVERED = 25.4f
        const val TILES = 26.3f
        const val END = 27.3f

        private const val SUM_FROM = 4.9f
        private const val SUM_TO = 6.9f
        private const val VOICE_AT = 17.3f
        private const val MAX_STEP = 0.05f
        private const val MAX_WAIT_FOR_APPS = 8f
        private const val PATIENCE = 6.5f
        private const val SIZES = "6 feet to cm"
        const val DEFAULT_LETTER = "C"

        /** The apps behind the sheet, and when each slides in. */
        val apps = listOf(
            StoryApp.CHAT to 0f, StoryApp.SHOP to 11f, StoryApp.NOTES to 15f,
            StoryApp.CONTACT to 17.2f, StoryApp.PLANS to 21f
        )

        // When each question is complete, at the earliest; for the apps, when the canvas has made room for them
        private val answers = listOf(
            Pause.READ_MONEY to 13.5f, Pause.READ_SIZE to 16.3f, Pause.READ_TIME to 19.45f, Pause.FOUND to THEIR_TURN + 0.02f
        )

        val captions = listOf(
            Caption(0.35f, 1.9f, R.string.welcome_meet, Caption.Look.TITLE),
            Caption(2.5f, 3.85f, R.string.welcome_in_chat, isHigh = true),
            Caption(0f, 1.9f, R.string.welcome_open_corner, isHigh = true, during = Pause.OPEN),
            Caption(4.1f, 5.3f, R.string.welcome_opens_on_top, Caption.Look.SHEET),
            Caption(5.4f, 7.2f, R.string.welcome_write_sum, Caption.Look.SHEET),
            Caption(7.4f, 9f, R.string.welcome_answer, Caption.Look.SHEET),
            Caption(9.4f, 10.9f, R.string.welcome_never_left),
            Caption(12f, 13.4f, R.string.welcome_over_any_app, Caption.Look.SHEET),
            Caption(13.5f, 15.1f, R.string.welcome_type_money, Caption.Look.SHEET),
            Caption(15.3f, 17.2f, R.string.welcome_type_sizes, Caption.Look.SHEET),
            Caption(17.6f, 19.4f, R.string.welcome_say_it, Caption.Look.SHEET),
            Caption(0f, 1.9f, R.string.welcome_need_app, Caption.Look.SHEET, during = Pause.NEED),
            Caption(21.75f, 22.4f, R.string.welcome_your_turn, Caption.Look.SHEET, takesLetter = true),
            Caption(22.4f, 24.6f, R.string.welcome_your_apps, Caption.Look.SHEET, takesLetter = true)
        )
    }

    /** The text of [caption] at this point: without rates, the money scene shows sizes instead. */
    @StringRes
    fun textOf(caption: Caption): Int = when {
        caption.during == Pause.OPEN -> call.caption
        caption.text == R.string.welcome_type_money && isMoneySkipped -> R.string.welcome_type_sizes
        else -> caption.text
    }
}

internal enum class StoryApp { CHAT, SHOP, NOTES, CONTACT, PLANS }
