package com.joyal.swyplauncher.ui.triggers

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.NormalizedPoint
import com.joyal.swyplauncher.domain.model.TargetProblem
import com.joyal.swyplauncher.ui.targets.LetterPlate
import com.joyal.swyplauncher.ui.targets.TargetIcon
import com.joyal.swyplauncher.ui.targets.targetTitle
import com.joyal.swyplauncher.ui.theme.BentoColors
import com.joyal.swyplauncher.ui.settings.BentoTypography

internal val InkBrush = Brush.linearGradient(listOf(BentoColors.AccentGreenLight, BentoColors.AccentGreen))
internal val InkPaper = Color(0xFF0E0E0E)

internal fun wordStyle(size: TextUnit) = TextStyle(
    fontSize = size, lineHeight = size * 1.2f, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em, color = Color.White
)

/** A magic word as if it had just been typed, with the caret still behind it. */
@Composable
internal fun TypedWord(word: String, size: TextUnit, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            word, style = wordStyle(size), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Spacer(Modifier.width(4.dp))
        Box(Modifier.width(3.dp).height(size.value.dp).background(BentoColors.AccentGreen, RoundedCornerShape(2.dp)))
    }
}

/** A gesture as it was drawn. */
@Composable
internal fun InkPreview(strokes: List<List<NormalizedPoint>>, strokeWidth: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val side = minOf(size.width, size.height) - strokeWidth.toPx()
        val origin = Offset((size.width - side) / 2, (size.height - side) / 2)
        strokes.forEach { stroke ->
            drawPath(
                smoothPath(stroke.map { Offset(origin.x + it.x * side, origin.y + it.y * side) }),
                brush = InkBrush,
                style = Stroke(strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

internal fun smoothPath(points: List<Offset>): Path = Path().apply {
    if (points.isEmpty()) return@apply
    moveTo(points[0].x, points[0].y)
    for (i in 1 until points.size) {
        val from = points[i - 1]
        val middle = (from + points[i]) / 2f
        if (i == 1) lineTo(middle.x, middle.y) else quadraticTo(from.x, from.y, middle.x, middle.y)
    }
    lineTo(points.last().x, points.last().y)
}

private val MiniIconSize = 34.dp
private val MiniIconOverlap = 10.dp

/**
 * What a magic word or gesture shows, as circles that partly overlap; what is over [max] is counted
 * in the last one. [background] is the color behind them, which keeps them apart.
 */
@Composable
internal fun MiniTargets(
    targets: List<LaunchTarget>,
    problems: Map<String, TargetProblem>,
    max: Int,
    modifier: Modifier = Modifier,
    background: Color = BentoColors.CardBackground
) {
    // The ones to fix first, so they aren't hidden behind the "+3"
    val ordered = targets.sortedBy { it.key !in problems }
    val shown = if (targets.size > max) max - 1 else max
    val ring = Modifier.drawBehind { drawCircle(background, radius = size.minDimension / 2 + 2.dp.toPx()) }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(-MiniIconOverlap)) {
        ordered.take(shown).forEach { target ->
            key(target.key) {
                TargetIcon(
                    target, MiniIconSize, cornerRadiusPercent = 1f, modifier = ring,
                    hasProblem = target.key in problems, isStacked = targets.size > 1
                )
            }
        }
        if (targets.size > shown) {
            Box(ring) { LetterPlate("+${targets.size - shown}", MiniIconSize, CircleShape, BentoColors.SliderTrack) }
        }
    }
}

/** "Camera, Wi-Fi and 2 more". Someone who can be reached in two ways is named once. */
@Composable
internal fun targetsSummary(targets: List<LaunchTarget>): String {
    val titles = targets.map { targetTitle(it) }.distinct()
    return when (titles.size) {
        0 -> ""
        1 -> titles[0]
        2 -> stringResource(R.string.summary_two, titles[0], titles[1])
        else -> stringResource(R.string.summary_more, titles[0], titles[1], titles.size - 2)
    }
}

/** A short notice at the bottom, with at most one thing to do about it. */
@Composable
internal fun NoticePill(message: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Surface(
        modifier = modifier.widthIn(max = 520.dp),
        shape = RoundedCornerShape(28.dp),
        color = BentoColors.CardBackgroundLight,
        contentColor = Color.White,
        shadowElevation = 12.dp
    ) {
        Row(
            modifier = Modifier.padding(start = 20.dp, end = if (action == null) 20.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                message, style = BentoTypography.bodyMedium,
                modifier = Modifier.weight(1f, fill = false).padding(vertical = 14.dp)
            )
            if (action != null) {
                Spacer(Modifier.size(8.dp))
                TextButton(onClick = onAction) { Text(action, color = BentoColors.AccentGreenLight) }
            }
        }
    }
}

/** Shrinks a long word so that it still fits on one line. */
internal fun heroSize(length: Int): TextUnit = when {
    length <= 8 -> 48.sp
    length <= 14 -> 34.sp
    length <= 22 -> 24.sp
    else -> 18.sp
}

/** Too short for anything fixed besides the title once the keyboard is open: a phone on its side. */
@Composable
internal fun isShortWindow(): Boolean =
    with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 480.dp

/** Whether a sheet lies over the editor's page: the keyboard is the sheet's then. */
internal val LocalIsPageCovered = compositionLocalOf { false }

/** Room for the keyboard, unless a sheet has it: the page would jump behind the sheet as it opens. */
@Composable
internal fun Modifier.pageImePadding(): Modifier = if (LocalIsPageCovered.current) this else imePadding()
