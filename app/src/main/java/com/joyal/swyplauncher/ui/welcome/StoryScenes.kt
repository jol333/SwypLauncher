package com.joyal.swyplauncher.ui.welcome

import android.content.res.Resources
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.core.graphics.PathParser
import com.joyal.swyplauncher.R

// The story and "Select ways to open" are laid out in units: the screen is 360 of them wide.
internal const val STORY_WIDTH = 360f

internal object WelcomeColors {
    val Ground = Color(0xFFF6F8F4)
    val Ink = Color(0xFF0A3327)
    val InkSoft = Color(0xFF456258)
    // The faintest that can still be read on white
    val InkFaint = Color(0xFF61776E)
    val Green = Color(0xFF00A974)
    val GreenDeep = Color(0xFF07392B)
    val GreenText = Color(0xFF00744F)
    val Coral = Color(0xFFFF6B4E)
    val Sun = Color(0xFFFFC53D)
    val Amber = Color(0xFFF0A020)
    val Blue = Color(0xFF5D8DE0)
    val Card = Color(0xB0FFFFFF)

    /** The colours that rise at the end, one for each way to open Swyp, and the tiles they become. */
    val Bands = listOf(Coral, Sun, Color(0xFF8FBBFF), Color(0xFF86E0BC), GreenDeep)
    val Tiles = listOf(
        Color(0xFFCBEFDC), Color(0xFFFFE39B), Color(0xFFD2E3FF), Color(0xFFFFD6CB), Color(0xFFE1E8E1)
    )
}

/** Swyp's mark, from the app icon: a soft diamond with a star opening. Centred, its tips at 96. */
internal object SwypMark {
    private const val OUTLINE = "M0-96C23.5-96 96-23.5 96 0C96 25.8 28.5 96 0 96C-23.5 96-96 23.5-96 0C-96-23.5-23.5-96 0-96Z"
    private val outline = path(OUTLINE)
    // A quarter of the star, from the top tip to the right one
    private val quarter = listOf(
        4.84f to -95.8f, 7.8f to -89.3f, 13.7f to -76.2f, 30.8f to -38.3f, 32f to -35.8f, 32.5f to -34.5f,
        33.5f to -33.5f, 34.5f to -32.5f, 35.8f to -32f, 38.3f to -30.8f, 76.2f to -13.7f, 89.3f to -7.8f,
        95.8f to -4.84f, 96f to 0f
    )
    val star = Path().apply {
        moveTo(0f, -96f)
        repeat(4) { turn ->
            val q = quarter.map { (x, y) ->
                when (turn) { 0 -> Offset(x, y); 1 -> Offset(-y, x); 2 -> Offset(-x, -y); else -> Offset(y, -x) }
            }
            fun curve(i: Int) = cubicTo(q[i].x, q[i].y, q[i + 1].x, q[i + 1].y, q[i + 2].x, q[i + 2].y)
            curve(0); lineTo(q[3].x, q[3].y); curve(4); curve(7); lineTo(q[10].x, q[10].y); curve(11)
        }
        close()
    }
    /** The mark in one colour. */
    val petals = Path.combine(PathOperation.Difference, outline, star)

    private fun path(data: String) = PathParser.createPathFromPathData(data).asComposePath()
}

internal fun DrawScope.drawMark(center: Offset, size: Float, color: Color) =
    withTransform({ translate(center.x, center.y); scale(size / 192f, size / 192f, Offset.Zero) }) {
        drawPath(SwypMark.petals, color)
    }

internal fun DrawScope.pill(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float = h / 2f, alpha: Float = 1f) =
    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(minOf(r, w / 2f, h / 2f)), alpha = alpha)

internal fun line(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)

/**
 * The story behind the sheet: everyday apps, drawn flat, and the opening. Everything that matters in
 * an app sits in the part the sheet leaves in view, which is [appHeight] units high below [top].
 */
internal class StoryScenes(
    private val resources: Resources,
    // Measures in units, one to a pixel: the canvas is scaled as a whole
    private val measurer: TextMeasurer
) {
    var height = 0f
    var top = 0f
    var appHeight = 0f
    /** Whether the last chat calls for the calendar, or else for the browser. */
    var isCalendarWanted = true

    private fun string(id: Int, vararg args: Any) = resources.getString(id, *args)

    private fun text(text: String, size: Float, weight: FontWeight, maxWidth: Float = 316f): TextLayoutResult {
        fun measure(size: Float) = measurer.measure(
            text, TextStyle(fontSize = size.sp, fontWeight = weight), softWrap = false, maxLines = 1
        )
        val full = measure(size)
        return if (full.size.width <= maxWidth) full else measure(size * maxWidth / full.size.width)
    }

    /** [baseline] is where the text stands. */
    private fun DrawScope.write(layout: TextLayoutResult, color: Color, x: Float, baseline: Float, alpha: Float = 1f) =
        drawText(layout, color, Offset(x, baseline - layout.firstBaseline), alpha)

    /** The app at [time], and the one sliding away when they change. */
    fun DrawScope.drawApps(time: Float, story: WelcomeStory) {
        val apps = WelcomeStory.apps
        val index = apps.indexOfLast { time >= it.second }.coerceAtLeast(0)
        val since = apps[index].second
        val arrived = if (index == 0) 1f else ramp(time, since, since + 0.55f)
        if (arrived < 1f) drawApp(story.appAt(index - 1), -STORY_WIDTH * 0.3f * arrived, time, story.examples)
        drawApp(story.appAt(index), STORY_WIDTH * (1 - arrived), time, story.examples, story.emphasis)
    }

    fun DrawScope.drawApp(
        app: StoryApp, x: Float, time: Float, examples: StoryExamples?, emphasis: Float = 0f
    ) = translate(left = x) {
        val ground = when (app) {
            StoryApp.CHAT, StoryApp.PLANS -> WelcomeColors.Ground
            StoryApp.SHOP -> WelcomeColors.Tiles[2]
            StoryApp.NOTES -> WelcomeColors.Tiles[1]
            StoryApp.CONTACT -> WelcomeColors.Tiles[3]
        }
        drawRect(ground, size = Size(STORY_WIDTH + 1f, height))
        translate(top = top) {
            // Made smaller, as a whole, where the sheet leaves less room
            val fit = (appHeight / 190f).coerceIn(0.72f, 1f)
            scale(fit, fit, Offset.Zero) {
                when (app) {
                    StoryApp.CHAT -> drawChat(time, examples, STORY_WIDTH / fit)
                    StoryApp.SHOP -> drawPage(
                        string(R.string.welcome_shop), WelcomeColors.Coral, string(R.string.welcome_shop_item),
                        examples?.price.orEmpty(), fit, emphasis
                    ) { drawLamp() }
                    StoryApp.NOTES -> drawPage(
                        string(R.string.welcome_notes), WelcomeColors.Green, string(R.string.welcome_notes_item),
                        string(R.string.welcome_notes_size), fit, emphasis
                    ) { drawShelf() }
                    StoryApp.CONTACT -> drawPage(
                        string(R.string.welcome_contacts), WelcomeColors.Coral, string(R.string.welcome_contact_lives),
                        examples?.city.orEmpty(), fit, emphasis
                    ) { drawPerson() }
                    StoryApp.PLANS -> drawPlans(time, STORY_WIDTH / fit)
                }
            }
        }
    }

    /** The chat before anything is asked, for practising over. */
    fun DrawScope.drawPracticeApp(examples: StoryExamples?) = drawApp(StoryApp.CHAT, 0f, 5f, examples)

    private fun DrawScope.drawHeader(name: String, dot: Color) {
        drawCircle(dot, 17f, Offset(38f, 32f))
        write(text(name, 20f, FontWeight.SemiBold), WelcomeColors.Ink, 66f, 39f)
    }

    fun DrawScope.drawChat(time: Float, examples: StoryExamples?, width: Float = STORY_WIDTH) {
        drawHeader("Maya", WelcomeColors.Coral)
        if (examples == null) return
        bubble(string(R.string.welcome_chat_bill, examples.bill), 66f, false, ramp(time, 2f, 2.4f, ::easePop), width)
        bubble(string(R.string.welcome_chat_split), 120f, false, ramp(time, 2.3f, 2.7f, ::easePop), width)
        bubble(string(R.string.welcome_chat_share, examples.share), 178f, true, ramp(time, 9.6f, 10f, ::easePop), width)
    }

    // Maya again, asking what another app knows
    private fun DrawScope.drawPlans(time: Float, width: Float) {
        drawHeader("Maya", WelcomeColors.Coral)
        val (plan, question) = if (isCalendarWanted) R.string.welcome_plan_dinner to R.string.welcome_ask_free
        else R.string.welcome_plan_trip to R.string.welcome_ask_train
        bubble(string(plan), 66f, false, ramp(time, 21.1f, 21.45f, ::easePop), width)
        bubble(string(question), 120f, false, ramp(time, 21.35f, 21.7f, ::easePop), width)
    }

    private fun DrawScope.bubble(words: String, y: Float, isMine: Boolean, shown: Float, width: Float) {
        if (shown <= 0f) return
        val layout = text(words, 21f, FontWeight.Medium, 280f)
        val w = layout.size.width + 36f
        val x = if (isMine) width - 20f - w else 20f
        val alpha = (shown * 1.6f).coerceIn(0f, 1f)
        val size = lerp(0.7f, 1f, shown)
        scale(size, size, Offset(if (isMine) width - 20f else 20f, y + 23f)) {
            pill(if (isMine) WelcomeColors.Green else Color(0xFFDFE7E0), x, y, w, 46f, 21f, alpha)
            write(layout, if (isMine) Color.White else WelcomeColors.Ink, x + 18f, y + 30.5f, alpha)
        }
    }

    /** An app with one thing on it: a picture, what it is, and the number Swyp will be asked about. */
    private fun DrawScope.drawPage(
        name: String, dot: Color, label: String, value: String, fit: Float, emphasis: Float = 0f,
        picture: DrawScope.() -> Unit
    ) {
        drawHeader(name, dot)
        val room = appHeight / fit
        val frame = Rect(20f, 66f, 154f, 66f + (room - 66f - 14f).coerceIn(90f, 178f))
        pill(WelcomeColors.Card, frame.left, frame.top, frame.width, frame.height, 24f)
        withTransform({
            translate(frame.center.x, frame.center.y)
            scale(frame.height / 178f, frame.height / 178f, Offset.Zero)
        }) { picture() }
        val textWidth = STORY_WIDTH / fit - 172f - 16f
        write(text(label, 20f, FontWeight.Medium, textWidth), WelcomeColors.InkSoft, 172f, frame.center.y - 20f)
        val grown = 1 + emphasis * 0.12f
        scale(grown, grown, Offset(170f, frame.center.y + 16f)) {
            write(text(value, 46f, FontWeight.Bold, textWidth / 1.12f), WelcomeColors.Ink, 170f, frame.center.y + 30f)
        }
        // The rest of the page, which shows while the sheet is away
        var y = room + 24f
        while (y < (height - top) / fit - 40f) {
            pill(WelcomeColors.Card, 20f, y, STORY_WIDTH / fit - 40f, 58f, 18f)
            y += 74f
        }
    }

    private fun DrawScope.drawLamp() {
        drawPath(polygon(-22f, -62f, 22f, -62f, 44f, -4f, -44f, -4f), WelcomeColors.Coral)
        pill(WelcomeColors.Ink, -4f, -4f, 8f, 58f)
        pill(WelcomeColors.Ink, -26f, 50f, 52f, 11f)
    }

    private fun DrawScope.drawShelf() {
        drawRoundRect(WelcomeColors.Ink, Offset(-40f, -66f), Size(60f, 132f), CornerRadius(8f), style = line(8f))
        for (y in listOf(-24f, 20f)) drawLine(WelcomeColors.Ink, Offset(-40f, y), Offset(20f, y), 8f)
        val arrow = Path().apply {
            moveTo(44f, -64f); lineTo(44f, 64f)
            moveTo(35f, -54f); lineTo(44f, -65f); lineTo(53f, -54f)
            moveTo(35f, 54f); lineTo(44f, 65f); lineTo(53f, 54f)
        }
        drawPath(arrow, WelcomeColors.Coral, style = line(5f))
    }

    private fun DrawScope.drawPerson() {
        drawCircle(WelcomeColors.Coral, 31f, Offset(0f, -24f))
        drawArc(WelcomeColors.Coral, 180f, 180f, true, Offset(-50f, 16f), Size(100f, 100f))
    }

    private fun polygon(vararg points: Float) = Path().apply {
        moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
        close()
    }

    /** Swyp's mark on green, whose star opens onto the first app. */
    fun DrawScope.drawOpening(time: Float) {
        val shown = ramp(time, 0.1f, 0.75f, ::easePop)
        val opened = ramp(time, 1.45f, 2.25f, ::easeIn)
        if (opened >= 1f) return
        val center = Offset(STORY_WIDTH / 2f, height * 0.4f)
        val size = shown * 1.05f + opened * 17f
        val turn = (1 - shown) * -28f
        if (opened == 0f) {
            drawRect(WelcomeColors.Green, size = Size(STORY_WIDTH, height))
        } else {
            val hole = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(-1f, -1f, STORY_WIDTH + 1f, height + 1f))
                addPath(
                    Path().apply {
                        addPath(SwypMark.star)
                        transform(Matrix().apply { scale(size, size) })
                    },
                    center
                )
            }
            drawPath(hole, WelcomeColors.Green)
        }
        if (opened >= 0.35f) return
        withTransform({
            translate(center.x, center.y)
            scale(shown * 1.05f, shown * 1.05f, Offset.Zero)
            rotate(turn, Offset.Zero)
        }) {
            if (opened == 0f) drawPath(SwypMark.star, WelcomeColors.Ground)
            petals.forEach { (color, x, y) ->
                clipRect(if (x < 0) -100f else -0.3f, if (y < 0) -100f else -0.3f, if (x < 0) 0.3f else 100f, if (y < 0) 0.3f else 100f) {
                    drawPath(SwypMark.petals, color)
                }
            }
        }
    }

    private val petals = listOf(
        Triple(Color(0xFF7CE3BB), -1, -1), Triple(Color(0xFF2FC796), 1, -1),
        Triple(Color(0xFF087A56), 1, 1), Triple(Color(0xFF0B9468), -1, 1)
    )

    /** One colour for each way to open Swyp rises, then settles into its place in [tiles]. */
    fun DrawScope.drawColours(time: Float, tiles: List<Rect>) {
        if (time < WelcomeStory.OUTRO) return
        if (time >= WelcomeStory.COVERED) drawRect(WelcomeColors.Ground, size = Size(STORY_WIDTH, height))
        val band = height / 5f
        tiles.forEachIndexed { i, tile ->
            val from = WelcomeStory.OUTRO + i * 0.07f
            val risen = ramp(time, from, from + 0.5f, ::easeOut)
            if (risen <= 0f) return@forEachIndexed
            val settle = WelcomeStory.COVERED + i * 0.05f
            val settled = ramp(time, settle, settle + 0.9f)
            val wiped = ramp(time, settle + 0.25f, settle + 0.8f, ::easeOut)
            val x = lerp(0f, tile.left, settled)
            val y = lerp(lerp(height, i * band, risen), tile.top, settled)
            val w = lerp(STORY_WIDTH, tile.width, settled)
            // Down to the bottom until the last one is up; overlapping a hair, so no seam shows
            val h = if (settled > 0f) lerp(band + 0.6f, tile.height, settled) else height - y
            pill(WelcomeColors.Bands[i], x, y, w, h, 22f * settled)
            if (wiped > 0f) clipRect(x, y + h * (1 - wiped), x + w, y + h + 1f) {
                pill(WelcomeColors.Tiles[i], x, y, w, h, 22f * settled)
            }
        }
    }

    companion object {
        /** Stretches of the story in which nothing behind the sheet moves, so it needn't be redrawn. */
        fun freeze(time: Float): Float = when {
            time in 2.75f..9.55f -> 2.75f
            time in 10.05f..10.95f -> 10.05f
            time in 11.6f..14.95f -> 11.6f
            time in 15.6f..17.15f -> 15.6f
            time in 17.8f..20.95f -> 17.8f
            time >= 21.7f -> 21.7f
            else -> time
        }
    }
}
