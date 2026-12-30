package com.joyal.swyplauncher.ui.welcome

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp

private val Neutral = WelcomeColors.Ink.copy(alpha = 0.15f)
private val Outline = WelcomeColors.Ink.copy(alpha = 0.4f)
private val Glass = Color.White.copy(alpha = 0.55f)
private val Bright = Color(0xFF009A69)
private val OnGreen = Color(0xFFE9FFF5)

/** A picture drawn in a [w] x [h] box and scaled to the space it gets. */
@Composable
private fun Picture(w: Float, h: Float, modifier: Modifier, draw: DrawScope.() -> Unit) =
    Canvas(modifier.aspectRatio(w / h)) {
        scale(size.width / w, size.width / w, Offset.Zero) { draw() }
    }

/** Runs 0..1 over and over; read it while drawing only. */
@Composable
internal fun rememberLoop(millis: Int): State<Float> = rememberInfiniteTransition(label = "loop").animateFloat(
    0f, 1f, infiniteRepeatable(tween(millis, easing = LinearEasing), RepeatMode.Restart), label = "loop"
)

/** A small phone that keeps showing the [call], and Swyp coming up over a chat. */
@Composable
internal fun CallPicture(call: AssistCall, modifier: Modifier = Modifier) {
    val isSwipe = call == AssistCall.CORNER
    val loop = rememberLoop(if (isSwipe) 3_400 else 4_200)
    val screen = Path().apply {
        moveTo(8f, 0f); lineTo(8f, 92f); quadraticTo(8f, 116f, 32f, 116f)
        lineTo(84f, 116f); quadraticTo(108f, 116f, 108f, 92f); lineTo(108f, 0f)
    }
    Picture(124f, 126f, modifier) {
        val t = loop.value
        drawPath(screen, Glass)
        pill(Neutral, 18f, 8f, 50f, 14f)
        pill(Neutral, 18f, 27f, 38f, 14f)
        // Up after the gesture, down again before the next one
        val away = if (t < 0.9f) if (isSwipe) 1 - ramp(t, 0.38f, 0.56f, ::easeOut) else 1 - ramp(t, 0.44f, 0.58f, ::easeOut) else ramp(t, 0.9f, 1f, ::easeIn)
        if (away < 1f) clipPath(screen) {
            translate(top = away * 90f) { drawSheet(8f, 108f, 40f, 126f, 14f, WelcomeColors.GreenText); drawMark(Offset(58f, 82f), 29f, OnGreen) }
        }
        drawPath(screen, Outline, style = line(2.5f))
        if (call.isKey) pill(WelcomeColors.Amber, 107f, 28f, 6f, 28f)
        val shown = ramp(t, 0.05f, 0.14f, ::easeSoft) * (1 - ramp(t, 0.37f, 0.45f, ::easeSoft))
        val held = ramp(t, 0.03f, 0.1f, ::easeSoft)
        when (call) {
            AssistCall.CORNER -> {
                val move = ramp(t, 0.14f, 0.36f)
                finger(lerp(16f, 54f, move), lerp(108f, 64f, move), 1f, shown)
            }
            else -> drawHold(
                Offset(lerp(120f, 110f, ramp(t, 0.03f, 0.1f)), 42f), 0.5f,
                ramp(t, 0.12f, 0.43f, ::linear), ramp(t, 0.43f, 0.52f, ::easeSoft), held
            )
        }
    }
}

/**
 * A finger that presses and holds: the ring around it fills with [progress], and swells and fades
 * with [done], when the hold has done its work. At a [size] of 1 the ring is 60 across.
 */
internal fun DrawScope.drawHold(
    at: Offset, size: Float, progress: Float, done: Float, alpha: Float,
    color: Color = WelcomeColors.Amber, ground: Color = Glass
) {
    if (alpha <= 0f) return
    val shown = alpha * (1 - done)
    val radius = (30f + done * 12f) * size
    drawCircle(ground, radius, at, shown)
    drawCircle(color, radius, at, shown * 0.3f, style = Stroke(6.5f * size))
    drawArc(
        color, -90f, 360f * progress, false, at - Offset(radius, radius), Size(radius * 2, radius * 2),
        shown, style = line(6.5f * size)
    )
    // Pressed down a little while it holds
    drawCircle(color, (if (progress > 0f) 12f else 14f) * size, at, alpha * (1 - done))
}

internal fun DrawScope.finger(x: Float, y: Float, size: Float, alpha: Float) {
    drawCircle(WelcomeColors.Amber, 13f * size, Offset(x, y), alpha * 0.35f)
    drawCircle(WelcomeColors.Amber, 6.5f * size, Offset(x, y), alpha)
}

/**
 * The gesture at full size, over an app: done after [seconds], when the sheet comes up. The first time
 * from the left corner and slowly, to be read about; [isAgain] from the right one and quicker.
 */
internal fun DrawScope.drawOpeningGesture(
    call: AssistCall, layout: WaysLayout, since: Float, seconds: Float, isAgain: Boolean
) {
    val height = layout.height
    val shown = ramp(since, 0f, 0.25f, ::easeSoft)
    if (call == AssistCall.CORNER) {
        // Waits in the corner, then moves; the sheet starts to rise just before it is there
        val from = if (isAgain) 0.35f else 1.1f
        val move = ramp(since, from, seconds + 0.15f, ::easeSoft)
        val gone = 1 - ramp(since, seconds + 0.15f, seconds + 0.45f, ::easeSoft)
        fun x(value: Float) = if (isAgain) STORY_WIDTH - value else value
        drawCorner(layout, isAgain, since / 1.1f % 1f, shown * (1 - move))
        val start = Offset(x(layout.corner.width / 2), height - layout.corner.height / 2)
        val tip = Offset(x(lerp(layout.corner.width / 2, 128f, move)), lerp(start.y, height - 226f, move))
        if (move > 0f) drawLine(
            Brush.linearGradient(listOf(WelcomeColors.Amber.copy(alpha = 0f), WelcomeColors.Amber), start, tip),
            start, tip, 20f, StrokeCap.Round, alpha = gone * 0.55f
        )
        finger(tip.x, tip.y, lerp(2.5f, 2f, shown), shown * gone)
        return
    }
    val at = Offset(STORY_WIDTH - 46f, height * 0.36f)
    val done = ramp(since, seconds, seconds + 0.35f, ::easeSoft)
    // The key, on the edge of the phone it is on
    pill(WelcomeColors.Amber, STORY_WIDTH - 7f, at.y - 34f, 14f, 68f, 7f, shown * (1 - done))
    drawHold(at, 1f, ramp(since, if (isAgain) 0.2f else 0.5f, seconds, ::linear), done, shown)
}

/** The part of a bottom corner to swipe from, at its real size, and a [ripple] (0..1) going out from it. */
private fun DrawScope.drawCorner(layout: WaysLayout, isRight: Boolean, ripple: Float, alpha: Float) {
    if (alpha <= 0f) return
    val (w, h) = layout.corner
    // Drawn whole around the corner, so that the screen's edges cut it to size
    fun around(grown: Float, color: Color, alpha: Float) = drawRoundRect(
        color, Offset((if (isRight) STORY_WIDTH else 0f) - w - grown, layout.height - h - grown),
        Size((w + grown) * 2, (h + grown) * 2), CornerRadius(h + grown), alpha = alpha
    )
    val fading = ramp(ripple, 0f, 0.15f, ::easeSoft) * (1 - ramp(ripple, 0.15f, 1f, ::linear))
    around(26f * easeOut(ripple), WelcomeColors.Green, alpha * 0.28f * fading)
    around(0f, WelcomeColors.Green, alpha * 0.8f)
}

/** Swipe from here, this way: an arrow drawn out of one corner, then out of the other, as [t] runs 0..1. */
internal fun DrawScope.drawCornerSwipes(layout: WaysLayout, t: Float) {
    for (isRight in listOf(false, true)) {
        val turn = t * 2 - if (isRight) 1 else 0
        val isTurn = turn in 0f..1f
        // Two ripples for each arrow
        drawCorner(layout, isRight, if (isTurn) turn * 2 % 1f else 0f, 1f)
        if (!isTurn) continue

        val drawn = ramp(turn, 0.12f, 0.5f)
        val alpha = ramp(turn, 0.12f, 0.2f, ::easeSoft) * (1 - ramp(turn, 0.74f, 0.92f, ::easeSoft))
        if (alpha <= 0f) continue
        fun at(x: Float, y: Float) = Offset(if (isRight) STORY_WIDTH - x else x, layout.height - y)
        val from = Offset(layout.corner.width / 2, layout.corner.height / 2)
        val bend = Offset(84f, 52f)
        val to = Offset(104f, 138f)
        // The curve as far as it is drawn, which ends in the direction it is going
        val mid = from + (bend - from) * drawn
        val tip = mid + (bend + (to - bend) * drawn - mid) * drawn
        val ahead = (bend + (to - bend) * drawn - mid).let { it / it.getDistance().coerceAtLeast(1f) }
        val start = at(from.x, from.y)
        val end = at(tip.x, tip.y)
        drawPath(
            Path().apply { moveTo(start.x, start.y); at(mid.x, mid.y).let { quadraticTo(it.x, it.y, end.x, end.y) } },
            Brush.linearGradient(listOf(WelcomeColors.GreenText.copy(alpha = 0.1f), WelcomeColors.GreenText), start, end),
            alpha, line(7f)
        )
        val side = Offset(-ahead.y, ahead.x)
        val head = 17f * ramp(drawn, 0f, 0.3f, ::easeSoft)
        val left = tip + (side - ahead) * head * 0.8f
        val right = tip + (side * -1f - ahead) * head * 0.8f
        drawPath(
            Path().apply {
                at(left.x, left.y).let { moveTo(it.x, it.y) }
                lineTo(end.x, end.y)
                at(right.x, right.y).let { lineTo(it.x, it.y) }
            },
            WelcomeColors.GreenText, alpha, line(7f)
        )
    }
}

/** Swyp's sheet: its top corners curve up and outwards. */
internal fun DrawScope.drawSheet(left: Float, right: Float, top: Float, bottom: Float, r: Float, color: Color) = drawPath(
    Path().apply {
        moveTo(left, top); quadraticTo(left, top + r, left + r, top + r)
        lineTo(right - r, top + r); quadraticTo(right, top + r, right, top)
        lineTo(right, bottom); lineTo(left, bottom); close()
    },
    color
)

@Composable
internal fun QuickSettingsPicture(modifier: Modifier = Modifier) = Picture(88f, 64f, modifier) {
    pill(Bright, 4f, 6f, 46f, 24f)
    drawMark(Offset(17f, 18f), 14f, Color.White)
    pill(Color.White, 29f, 16f, 13f, 4f)
    drawCircle(Neutral, 12f, Offset(70f, 18f))
    drawCircle(WelcomeColors.Blue, 12f, Offset(16f, 48f))
    pill(Neutral, 36f, 36f, 46f, 24f)
}

@Composable
internal fun WidgetPicture(modifier: Modifier = Modifier) = Picture(88f, 64f, modifier) {
    pill(Bright, 4f, 8f, 80f, 26f)
    drawCircle(Color.White, 7.5f, Offset(17f, 21f))
    pill(Color.White, 31f, 19f, 36f, 4f, alpha = 0.8f)
    listOf(12f, 33.3f, 54.6f, 76f).forEachIndexed { i, x ->
        drawCircle(if (i == 1) WelcomeColors.Blue else Neutral, 7f, Offset(x, 51f))
    }
}

@Composable
internal fun ShortcutPicture(modifier: Modifier = Modifier) = Picture(88f, 64f, modifier) {
    drawCircle(
        Bright, 28f, Offset(33f, 32f),
        style = Stroke(2f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f)))
    )
    pill(WelcomeColors.GreenText, 18f, 17f, 30f, 30f, 9.5f)
    drawMark(Offset(33f, 32f), 21f, OnGreen)
    drawCircle(Neutral, 7f, Offset(75f, 21f))
    drawCircle(WelcomeColors.Blue, 7f, Offset(75f, 43f))
}

@Composable
internal fun AppIconPicture(modifier: Modifier = Modifier) {
    val loop = rememberLoop(3_000)
    Picture(88f, 64f, modifier) {
        val t = loop.value
        for (row in 0..1) for (column in 0..2) {
            if (row != 1 || column != 1) pill(Neutral, 4f + column * 29f, 5f + row * 31f, 22f, 22f, 7f)
        }
        // Tapped, like any app
        val pressed = ramp(t, 0.3f, 0.38f, ::easeSoft) * (1 - ramp(t, 0.44f, 0.54f, ::easeSoft))
        scale(1 - pressed * 0.14f, 1 - pressed * 0.14f, Offset(44f, 47f)) {
            pill(WelcomeColors.GreenText, 33f, 36f, 22f, 22f, 7f)
            drawMark(Offset(44f, 47f), 15f, OnGreen)
        }
        val shown = ramp(t, 0.12f, 0.24f, ::easeSoft) * (1 - ramp(t, 0.54f, 0.66f, ::easeSoft))
        finger(lerp(60f, 51f, ramp(t, 0.12f, 0.32f)), lerp(66f, 54f, ramp(t, 0.12f, 0.32f)), 0.8f, shown)
    }
}

/** What can appear after holding the power button. */
@Composable
internal fun OpenedPicture(isSwyp: Boolean, modifier: Modifier = Modifier) = Picture(100f, 120f, modifier) {
    pill(Glass, 6f, 3f, 88f, 114f, 17f)
    if (isSwyp) {
        val phone = Path().apply { addRoundRect(RoundRect(6f, 3f, 94f, 117f, CornerRadius(17f))) }
        clipPath(phone) { drawSheet(6f, 94f, 36f, 117f, 14f, WelcomeColors.GreenText) }
        drawMark(Offset(50f, 84f), 33f, OnGreen)
    } else {
        drawCircle(Color(0xFFD8483B), 17f, Offset(50f, 38f))
        drawArc(Color.White, -50f, 280f, false, Offset(42f, 30f), Size(16f, 16f), style = line(2.6f))
        drawLine(Color.White, Offset(50f, 28f), Offset(50f, 37f), 2.6f, StrokeCap.Round)
        drawCircle(Color(0xFF2F9E63), 17f, Offset(50f, 82f))
        // The same ring as above, in the same place, and an arrowhead that stays within its bounds
        val restart = Path().apply {
            arcTo(Rect(Offset(42f, 74f), Size(16f, 16f)), 28f, 289f, true)
            lineTo(58f, 78.4f)
            moveTo(58f, 73.4f); lineTo(58f, 78.4f); lineTo(53f, 78.4f)
        }
        drawPath(restart, Color.White, style = line(2.6f))
    }
    drawRoundRect(Outline, Offset(6f, 3f), Size(88f, 114f), CornerRadius(17f), style = line(2.5f))
}

/**
 * What to do on the settings page that opens next: a phone that taps [label] by itself, over and over.
 * Drawn small and without the other names, so that it is taken for a picture; who taps it anyway gets
 * the page ([onClick]). With [isFirstPage] it first goes through the page before the list.
 */
@Composable
internal fun SettingPicture(label: String, isApp: Boolean, isFirstPage: Boolean, onClick: () -> Unit) {
    val loop = rememberLoop(if (isFirstPage) 5_600 else 3_800)
    val measurer = rememberTextMeasurer()
    val name = remember(label) {
        val style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold)
        fun measure(size: Float) = measurer.measure(label, style.copy(fontSize = size.sp), softWrap = false, maxLines = 1, density = Density(1f))
        measure(15f).let { if (it.size.width <= NAME_WIDTH) it else measure(15f * NAME_WIDTH / it.size.width) }
    }
    val phone = Path().apply {
        moveTo(42f, 190f); lineTo(42f, 40f); quadraticTo(42f, 14f, 68f, 14f)
        lineTo(228f, 14f); quadraticTo(254f, 14f, 254f, 40f); lineTo(254f, 190f)
    }
    Picture(
        296f, 178f,
        Modifier.padding(horizontal = 20.dp, vertical = 12.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(WelcomeColors.Tiles[0]).clickable(onClick = onClick).clearAndSetSemantics { }
    ) {
        val t = loop.value
        // The page before the list slides away once its first entry is tapped
        val turned = if (isFirstPage) ramp(t, 0.34f, 0.44f) else 1f
        fun at(from: Float) = if (isFirstPage) 0.44f + from * 0.56f else from
        drawPath(phone, Color.White)
        clipPath(phone) {
            if (turned < 1f) translate(left = -212f * turned) {
                pill(Neutral, 60f, 34f, 88f, 10f)
                val pressed = ramp(t, 0.2f, 0.25f, ::easeSoft)
                pill(WelcomeColors.Tiles[0], 50f, 58f, 196f, 40f, 13f, 0.45f + 0.55f * pressed)
                pill(WelcomeColors.Ink.copy(alpha = 0.55f), 64f, 67f, 118f, 9f)
                pill(Neutral, 64f, 82f, 60f, 7f)
                for (y in listOf(114f, 152f)) { pill(Neutral, 64f, y, 96f, 9f); pill(Neutral, 64f, y + 15f, 52f, 7f) }
            }
            translate(left = 212f * (1 - turned)) {
                pill(Neutral, 60f, 34f, 112f, 10f)
                val picked = ramp(t, at(0.42f), at(0.5f), ::easeSoft)
                listOf(72f to 74f, 160f to 56f).forEachIndexed { i, (y, width) ->
                    if (isApp) drawCircle(Neutral, 11f, Offset(74f, y))
                    pill(Neutral, if (isApp) 96f else 64f, y - 5f, width, 10f)
                    radio(Offset(230f, y), if (i == 0) 1 - picked else 0f, WelcomeColors.InkSoft)
                }
                // The one to pick, which is all that has a name
                pill(WelcomeColors.Tiles[0], 50f, 94f, 196f, 44f, 14f, 0.5f + 0.5f * picked)
                if (isApp) {
                    pill(WelcomeColors.GreenText, 61f, 103f, 26f, 26f, 8.5f)
                    drawMark(Offset(74f, 116f), 18f, OnGreen)
                }
                drawText(name, WelcomeColors.Ink, Offset(if (isApp) 96f else 64f, 116f - name.size.height / 2f))
                radio(Offset(230f, 116f), picked, WelcomeColors.GreenText)
            }
        }
        drawPath(phone, Outline, style = line(2.5f))
        if (isFirstPage) tap(t, 0.05f, 0.2f, 0.3f, Offset(206f, 80f))
        tap(t, at(0.12f), at(0.42f), at(0.6f), Offset(230f, 118f))
    }
}

private const val NAME_WIDTH = 118f

private fun DrawScope.radio(at: Offset, picked: Float, color: Color) {
    drawCircle(if (picked > 0.5f) color else WelcomeColors.InkSoft, 8f, at, 0.9f, style = line(2.2f))
    if (picked > 0f) drawCircle(color, 4.4f * picked, at)
}

/** A finger that comes to [target], taps it at [press] and has gone by [to]. */
private fun DrawScope.tap(t: Float, from: Float, press: Float, to: Float, target: Offset) {
    val arrived = ramp(t, from, press - 0.02f)
    val pressed = ramp(t, press - 0.03f, press, ::easeSoft) * (1 - ramp(t, press, press + 0.05f, ::easeSoft))
    val shown = ramp(t, from, from + 0.06f, ::easeSoft) * (1 - ramp(t, to - 0.06f, to, ::easeSoft))
    finger(lerp(target.x + 34f, target.x, arrived), lerp(target.y + 54f, target.y, arrived), 1.25f - 0.3f * pressed, shown)
}
