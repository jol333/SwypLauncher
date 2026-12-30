package com.joyal.swyplauncher.ui.util

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path

/** A line drawn by hand, its corners rounded with quadratic curves through the midpoints. */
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
