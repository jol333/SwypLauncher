package com.joyal.swyplauncher.util

import com.joyal.swyplauncher.domain.model.NormalizedPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Clean versions of shapes people often draw that fill about the same area, so that they are
 * mistaken for each other. [GestureRecognizer] uses them to tell apart a drawing and a saved gesture
 * that are close, but of which one is clearly a square, say, and the other a circle.
 *
 * Keep it to shapes that are distinct from each other: one much like another (a drop next to a
 * circle) would take drawings of it. Each is a single line, in any size, with y growing downwards.
 */
internal object CommonShapes {

    val all: List<List<NormalizedPoint>> by lazy {
        listOf(
            curve { sin(it) to -cos(it) }, // Circle
            line(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f, 0f, 0f), // Square
            line(.5f, 0f, 1f, .5f, .5f, 1f, 0f, .5f, .5f, 0f), // Diamond
            line(.5f, 0f, 1f, .9f, 0f, .9f, .5f, 0f), // Triangle
            line(0f, 0f, 1f, 0f, .5f, .9f, 0f, 0f), // Triangle pointing down
            curve { 16 * sin(it).pow(3) to -(13 * cos(it) - 5 * cos(2 * it) - 2 * cos(3 * it) - cos(4 * it)) }, // Heart
            (0..5).map { point(sin(it * 0.8 * PI), -cos(it * 0.8 * PI)) }, // Star
            line(0f, 1f, 0f, .4f, .5f, 0f, 1f, .4f, 1f, 1f, 0f, 1f), // House
            line(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f, 0f, 0f), // Hourglass
            // "G" and "D"
            curve(from = 0.11, to = -0.75) { .5 + .5 * sin(it) to .5 - .5 * cos(it) } + line(.55f, .5f),
            line(0f, 1f, 0f, 0f) + curve(from = 0.0, to = 0.5) { .7 * sin(it) to .5 - .5 * cos(it) } + line(0f, 1f)
        )
    }

    private fun point(x: Double, y: Double) = NormalizedPoint(x.toFloat(), y.toFloat())

    private fun line(vararg xy: Float) = xy.toList().chunked(2) { (x, y) -> NormalizedPoint(x, y) }

    /** Points of a curve for angles [from] to [to], in turns. */
    private fun curve(from: Double = 0.0, to: Double = 1.0, at: (Double) -> Pair<Double, Double>) =
        (0..CURVE_POINTS).map { i ->
            val (x, y) = at((from + (to - from) * i / CURVE_POINTS) * 2 * PI)
            point(x, y)
        }

    private const val CURVE_POINTS = 40
}
