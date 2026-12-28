package com.joyal.swyplauncher.ui.settings

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.ui.theme.BentoColors
import com.joyal.swyplauncher.ui.welcome.AssistCall
import com.joyal.swyplauncher.ui.welcome.drawHold
import com.joyal.swyplauncher.ui.welcome.drawMark
import com.joyal.swyplauncher.ui.welcome.drawSheet
import com.joyal.swyplauncher.ui.welcome.easeIn
import com.joyal.swyplauncher.ui.welcome.easeOut
import com.joyal.swyplauncher.ui.welcome.easeSoft
import com.joyal.swyplauncher.ui.welcome.hasNavigationButtons
import com.joyal.swyplauncher.ui.welcome.line
import com.joyal.swyplauncher.ui.welcome.linear
import com.joyal.swyplauncher.ui.welcome.ramp
import com.joyal.swyplauncher.ui.welcome.rememberLoop

private val TileShape = RoundedCornerShape(24.dp)

/**
 * The lead tile of the "Ways to open" popup: the default assistant, with a large picture beside
 * its label. Like [LaunchOptionTile] it is a single soft surface, with no outline or inner panels.
 */
@Composable
internal fun AssistantOptionTile(
    label: String,
    isOn: Boolean,
    compact: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .launchOptionSurface(isOn, onClick)
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Text(
                text = label,
                color = BentoColors.TextPrimary,
                style = BentoTypography.labelButton.copy(lineHeight = 21.sp, hyphens = Hyphens.Auto),
                modifier = Modifier
                    .weight(1f)
                    .align(Alignment.Bottom)
                    .padding(
                        start = if (compact) 14.dp else 18.dp,
                        top = 16.dp,
                        bottom = if (compact) 14.dp else 18.dp
                    )
            )
            PictureScale(compact) {
                AssistantPicture(
                    Modifier
                        .width(150.dp)
                        .heightIn(min = if (compact) 132.dp else 148.dp)
                        .fillMaxHeight()
                )
            }
        }
        LaunchOptionMark(isOn, Modifier.align(Alignment.TopEnd))
    }
}

/**
 * One way to open Swyp: a small picture of where it lives on the phone, a label, and the same
 * corner mark on every tile (plus = not set up, green check = on).
 */
@Composable
internal fun LaunchOptionTile(
    label: String,
    isOn: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    picture: @Composable () -> Unit
) {
    Box(modifier = modifier.launchOptionSurface(isOn, onClick)) {
        Column {
            PictureScale(compact) {
                Box(
                    modifier = Modifier
                        .padding(start = 10.dp, top = if (compact) 12.dp else 16.dp)
                        .size(width = 80.dp, height = 64.dp)
                ) {
                    picture()
                }
            }
            Text(
                text = label,
                color = BentoColors.TextPrimary,
                style = BentoTypography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    hyphens = Hyphens.Auto
                ),
                modifier = Modifier.padding(
                    start = if (compact) 14.dp else 18.dp,
                    end = if (compact) 8.dp else 10.dp,
                    top = if (compact) 6.dp else 12.dp,
                    bottom = if (compact) 12.dp else 18.dp
                )
            )
        }
        LaunchOptionMark(isOn, Modifier.align(Alignment.TopEnd))
    }
}

/** Shrinks a picture as a whole, by redefining the size of a dp inside it, on short screens. */
@Composable
private fun PictureScale(compact: Boolean, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides if (compact) Density(density.density * 0.82f, density.fontScale) else density,
        content = content
    )
}

/** The tile's only layer: a faint wash of light, which turns green while the option is on. */
@Composable
private fun Modifier.launchOptionSurface(isOn: Boolean, onClick: () -> Unit): Modifier {
    val start by animateColorAsState(
        if (isOn) BentoColors.AccentGreen.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.075f),
        label = "surfaceStart"
    )
    val end by animateColorAsState(
        if (isOn) BentoColors.AccentGreen.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.035f),
        label = "surfaceEnd"
    )
    return clip(TileShape)
        .drawBehind { drawRect(Brush.linearGradient(listOf(start, end))) }
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { selected = isOn }
}

@Composable
private fun LaunchOptionMark(isOn: Boolean, modifier: Modifier = Modifier) {
    Crossfade(targetState = isOn, modifier = modifier.padding(12.dp), label = "mark") { on ->
        if (on) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                modifier = Modifier
                    .size(20.dp)
                    .background(BentoColors.AccentGreen, CircleShape)
                    .padding(3.5.dp),
                tint = Color.White
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = BentoColors.TextLabel
            )
        }
    }
}

// The pictures: Swyp's part is green and the rest of the phone neutral, with one quiet accent each.

private val Neutral = Color.White.copy(alpha = 0.14f)
private val AccentBlue = Color(0xFF8FB0E8).copy(alpha = 0.55f)
private val AccentAmber = Color(0xFFE8C088).copy(alpha = 0.85f)

private fun DrawScope.dot(color: Color, x: Dp, y: Dp, radius: Dp) =
    drawCircle(color, radius.toPx(), Offset(x.toPx(), y.toPx()))

private fun DrawScope.pill(color: Color, x: Dp, y: Dp, width: Dp, height: Dp) =
    drawRoundRect(
        color = color,
        topLeft = Offset(x.toPx(), y.toPx()),
        size = Size(width.toPx(), height.toPx()),
        cornerRadius = CornerRadius(height.toPx() / 2f)
    )

/**
 * The bottom of a phone, fading out upwards, with the gesture that opens the assistant on this phone
 * (see [AssistCall.forPhone]) and Swyp coming up after it.
 */
@Composable
private fun AssistantPicture(modifier: Modifier) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val call = remember(configuration) { AssistCall.forPhone(context.hasNavigationButtons()).first() }
    val loop = rememberLoop(if (call == AssistCall.CORNER) 3_800 else 4_400)
    val swipe = remember { Path() }
    val drawn = remember { Path() }
    val measure = remember { PathMeasure() }
    Canvas(modifier) {
        val unit = 1.dp.toPx()
        val bottom = size.height / unit - 18f
        scale(unit, unit, Offset.Zero) {
            val t = loop.value
            val outline = Path().apply {
                moveTo(6f, 0f)
                lineTo(6f, bottom - 26f)
                quadraticTo(6f, bottom, 32f, bottom)
                lineTo(76f, bottom)
                quadraticTo(102f, bottom, 102f, bottom - 26f)
                lineTo(102f, 0f)
            }
            // Up when the gesture is done, down again before the next one
            val away = if (t < 0.92f) 1 - ramp(t, 0.46f, 0.62f, ::easeOut) else ramp(t, 0.92f, 1f, ::easeIn)
            if (away < 1f) clipPath(outline) {
                translate(top = away * 76f) {
                    drawSheet(6f, 102f, bottom - 74f, bottom, 13f, SheetGreen)
                    drawMark(Offset(54f, bottom - 31f), 28f, Color.White.copy(alpha = 0.92f))
                }
            }
            drawPath(
                outline,
                Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.32f)), endY = bottom),
                style = Stroke(2f)
            )
            val shown = ramp(t, 0.02f, 0.1f, ::easeSoft)
            val done = ramp(t, 0.46f, 0.56f, ::easeSoft)
            val hold = ramp(t, 0.12f, 0.45f, ::linear)
            when (call) {
                AssistCall.CORNER -> {
                    val alpha = shown * (1 - done)
                    val start = Offset(21f, bottom - 15f)
                    clipPath(outline) {
                        drawCircle(
                            Brush.radialGradient(
                                listOf(BentoColors.AccentGreen.copy(alpha = 0.45f), Color.Transparent), start, 62f
                            ), 62f, start, alpha
                        )
                    }
                    swipe.rewind()
                    swipe.moveTo(start.x, start.y)
                    swipe.quadraticTo(59f, bottom - 23f, 70f, bottom - 64f)
                    measure.setPath(swipe, false)
                    val reached = measure.length * ramp(t, 0.14f, 0.42f)
                    drawn.rewind()
                    measure.getSegment(0f, reached, drawn)
                    drawPath(drawn, BentoColors.AccentGreenLight, alpha * 0.55f, line(4f))
                    val tip = if (reached > 0f) measure.getPosition(reached) else start
                    drawCircle(BentoColors.AccentGreenLight, 11f, tip, alpha * 0.35f)
                    drawCircle(BentoColors.AccentGreenLight, 5.5f, tip, alpha)
                }

                // The key on the phone's side
                else -> {
                    drawRoundRect(AccentAmber, Offset(104.5f, 52f), Size(4f, 30f), CornerRadius(2f))
                    drawHold(Offset(126f, 67f), 0.5f, hold, done, shown, BentoColors.AccentGreenLight, HoldGround)
                }
            }
        }
    }
}

private val SheetGreen = Color(0xFF00744F)
private val HoldGround = Color.White.copy(alpha = 0.08f)

/** Swyp's icon being tapped. */
@Composable
internal fun AppIconPicture() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(BentoColors.AccentGreen.copy(alpha = 0.12f), 32.dp.toPx())
            drawCircle(BentoColors.AccentGreen.copy(alpha = 0.2f), 25.dp.toPx())
        }
        SwypIcon(34.dp)
    }
}

/** Swyp's widget above a row of apps. */
@Composable
internal fun WidgetPicture() {
    Canvas(Modifier.fillMaxSize()) {
        pill(BentoColors.AccentGreen.copy(alpha = 0.35f), 8.dp, 10.dp, 72.dp, 24.dp)
        dot(BentoColors.AccentGreenLight, 20.dp, 22.dp, 7.5.dp)
        pill(BentoColors.AccentGreenLight.copy(alpha = 0.55f), 34.dp, 20.5.dp, 32.dp, 3.dp)
        listOf(Neutral, AccentBlue, Neutral, Neutral).forEachIndexed { i, color ->
            dot(color, (14 + 20 * i).dp, 49.dp, 6.dp)
        }
    }
}

/** Swyp's icon landing in a free spot beside other apps. */
@Composable
internal fun ShortcutPicture() {
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                BentoColors.AccentGreen,
                radius = 26.dp.toPx(),
                center = Offset(35.dp.toPx(), size.height / 2f),
                style = Stroke(
                    width = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx()))
                )
            )
            dot(Neutral, 74.dp, 22.dp, 6.dp)
            dot(AccentBlue, 74.dp, 42.dp, 6.dp)
        }
        Box(Modifier.padding(start = 19.dp).align(Alignment.CenterStart)) { SwypIcon(32.dp) }
    }
}

/** Swyp's tile lit among the other Quick Settings. */
@Composable
internal fun QuickSettingsPicture() {
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            pill(BentoColors.AccentGreen, 8.dp, 8.dp, 43.dp, 22.dp)
            pill(Color.White.copy(alpha = 0.75f), 30.dp, 17.5.dp, 13.dp, 3.dp)
            dot(Neutral, 67.dp, 19.dp, 11.dp)
            dot(AccentBlue, 19.dp, 46.dp, 11.dp)
            pill(Neutral, 35.dp, 35.dp, 43.dp, 22.dp)
        }
        Icon(
            painter = painterResource(R.drawable.ic_quick_tile),
            contentDescription = null,
            modifier = Modifier
                .padding(start = 12.5.dp, top = 12.dp)
                .size(14.dp),
            tint = Color.White
        )
    }
}

/** The launcher icon, from its adaptive layers (which are 1.5x the visible area). */
@Composable
private fun SwypIcon(size: Dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
    ) {
        listOf(R.mipmap.ic_launcher_background, R.mipmap.ic_launcher_foreground).forEach {
            Image(
                painter = painterResource(it),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .scale(1.5f)
            )
        }
    }
}
