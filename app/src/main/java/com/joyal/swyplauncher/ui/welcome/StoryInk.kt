package com.joyal.swyplauncher.ui.welcome

import android.graphics.PathMeasure
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.core.graphics.PathParser
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sin

/**
 * Quickly scribbled digits and "÷", each in a box of about 44 x 74, one path per stroke. The common
 * ones come in several versions, so that no two of them in a row look the same.
 */
private val scribbles = mapOf(
    '0' to listOf(
        listOf("M31 8C18 -2 5 14 4 36C3 58 12 72 24 71C38 70 43 48 40 28C37 9 24 0 11 11"),
        listOf("M15 10C5 21 2 44 9 59C15 72 29 71 35 57C42 40 40 17 29 8C22 2 11 7 6 20"),
        listOf("M35 16C25 0 10 4 5 27C0 50 8 71 22 71C37 71 43 50 39 31C36 14 23 3 9 11")
    ),
    '2' to listOf(
        listOf("M5 21C7 3 34 -2 36 16C38 35 18 53 7 66C1 73 1 62 9 62C20 62 28 75 45 65"),
        listOf("M3 15C13 1 34 3 33 20C32 38 13 53 3 70C15 61 30 71 43 63")
    ),
    '3' to listOf(
        listOf("M7 13C15 0 37 2 34 19C31 31 21 34 13 35C30 31 43 43 37 58C31 75 10 75 2 62"),
        listOf("M4 8C17 1 36 4 31 18C27 29 19 32 14 34C28 32 40 46 33 60C26 73 11 74 1 67")
    ),
    '4' to listOf(
        listOf("M18 4C15 18 9 32 3 45C16 43 31 43 46 39", "M34 21C33 40 30 58 27 76"),
        listOf("M21 3C15 16 10 31 3 43C18 48 31 43 44 45", "M30 26C32 43 29 60 31 74")
    ),
    '6' to listOf(listOf("M35 3C18 11 4 32 5 52C6 69 18 75 28 69C40 62 38 45 26 43C16 41 7 49 5 59")),
    '8' to listOf(listOf("M35 15C27 0 6 4 9 20C12 35 36 40 35 57C33 75 7 74 7 57C8 41 30 34 33 17C34 10 30 6 25 5")),
    '÷' to listOf(listOf("M1 41C14 36 28 39 44 33", "M20 16C22 14 24 17 22 19", "M23 56C26 55 26 59 23 59"))
)

// How the hand strays, one entry per character: degrees, share of the size, and units up or down
private val strays = listOf(
    Triple(-5f, 1.08f, 3f), Triple(4f, 0.96f, -6f), Triple(-8f, 0.98f, 6f), Triple(6f, 0.84f, -2f),
    Triple(-3f, 0.95f, 6f), Triple(7f, 1.1f, -4f), Triple(-6f, 0.9f, 3f), Triple(3f, 1.04f, 7f)
)

/** Letters to write over, drawn neatly in the same box. */
private val glyphs = mapOf(
    'K' to listOf("M7 4V72", "M40 5L8 44", "M19 32L42 72")
)
private const val GLYPH_HEIGHT = 74f
private const val GLYPH_ADVANCE = 47f
/** Leans to the right, as writing does. */
private const val SLANT = 0.16f

/** [text] as strokes, scribbled across the middle of [area]. [unit] is the size of a story unit in pixels. */
internal fun handwrite(text: String, area: Rect, unit: Float): List<List<Offset>> {
    val seen = HashMap<Char, Int>()
    val strokes = text.flatMapIndexed { index, char ->
        val versions = scribbles[char] ?: return@flatMapIndexed emptyList()
        val turn = seen.merge(char, 1, Int::plus)!! - 1
        val (degrees, share, shift) = strays[index % strays.size]
        val radians = degrees * PI.toFloat() / 180f
        versions[turn % versions.size].map { data ->
            val measure = PathMeasure(PathParser.createPathFromPathData(data), false)
            val steps = ceil(measure.length / 2.5f).toInt().coerceAtLeast(1)
            val point = FloatArray(2)
            List(steps + 1) { step ->
                val along = measure.length * step / steps
                measure.getPosTan(along, point, null)
                // From the middle of the box, with the unsteadiness of a fingertip
                val x = (point[0] - 22f) * share + sin(along * 0.16f + index)
                val y = (point[1] - GLYPH_HEIGHT / 2f) * share + sin(along * 0.11f + index * 2f)
                Offset(
                    index * GLYPH_ADVANCE + x * cos(radians) - y * sin(radians) - y * SLANT,
                    x * sin(radians) + y * cos(radians) + shift
                )
            }
        }
    }
    if (strokes.isEmpty()) return strokes
    val points = strokes.flatten()
    val bounds = Rect(points.minOf { it.x }, points.minOf { it.y }, points.maxOf { it.x }, points.maxOf { it.y })
    val scale = min(
        min(1.25f * unit, (area.width - 48f * unit) / bounds.width), (area.height - 16f * unit) / bounds.height
    )
    return strokes.map { stroke -> stroke.map { area.center + (it - bounds.center) * scale } }
}

/** The letters the story can ask for. */
internal const val DRAWABLE_LETTERS = "CK"

/** [letter] around the middle of [area], as strokes: where the dotted guide runs, and how the story writes it. */
internal fun letterStrokes(letter: String, area: Rect, unit: Float): List<List<Offset>> {
    val circle = letterC(area, unit)
    val data = glyphs[letter.first()] ?: return listOf(circle)
    // As tall as the C, with its points as far apart
    val scale = (circle.maxOf { it.y } - circle.minOf { it.y }) * 1.25f / GLYPH_HEIGHT
    val spacing = (circle[1] - circle[0]).getDistance() / scale
    val corner = area.center - Offset(22f, GLYPH_HEIGHT / 2f) * scale
    return data.map { path ->
        val measure = PathMeasure(PathParser.createPathFromPathData(path), false)
        val steps = ceil(measure.length / spacing).toInt().coerceAtLeast(1)
        val point = FloatArray(2)
        List(steps + 1) { step ->
            measure.getPosTan(measure.length * step / steps, point, null)
            corner + Offset(point[0], point[1]) * scale
        }
    }
}

/** The letter C around the middle of [area]: where the dotted guide runs, and how the story writes it. */
private fun letterC(area: Rect, unit: Float, steps: Int = 60): List<Offset> {
    val radius = min(74f * unit, area.height / 2f - 14f * unit).coerceAtLeast(24f * unit)
    return List(steps + 1) { step ->
        val angle = -PI.toFloat() / 4f - step / steps.toFloat() * PI.toFloat() * 1.5f
        area.center + Offset(radius * cos(angle), radius * sin(angle))
    }
}

/** Writes [strokes] with a pen, bit by bit. Between strokes the pen lifts and travels a little. */
internal class Scribe(strokes: List<List<Offset>>, liftLength: Float) {
    private class Step(val at: Float, val point: Offset, val isFirst: Boolean, val isLast: Boolean)

    private val steps = ArrayList<Step>()
    private val length: Float
    private var next = 0

    /** Where the pen is, in the canvas; null before the first touch. */
    var tip: Offset? = null
        private set
    val isDone get() = next == steps.size

    init {
        var at = 0f
        strokes.forEach { points ->
            points.forEachIndexed { index, point ->
                if (index > 0) at += (point - points[index - 1]).getDistance()
                steps += Step(at, point, index == 0, index == points.lastIndex)
            }
            at += liftLength
        }
        length = at - liftLength
    }

    /** Catches up to [progress] (0..1) of the way. */
    fun writeTo(progress: Float, pen: InkPen) {
        val until = if (progress >= 1f) Float.MAX_VALUE else length * progress
        while (next < steps.size && steps[next].at <= until) {
            val step = steps[next++]
            if (step.isFirst) pen.down(step.point) else pen.move(step.point)
            if (step.isLast) pen.up()
            tip = step.point
        }
    }
}
