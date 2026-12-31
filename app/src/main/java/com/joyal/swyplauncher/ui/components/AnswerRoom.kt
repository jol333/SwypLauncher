package com.joyal.swyplauncher.ui.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import kotlin.math.roundToInt

/**
 * How tall the sheet has to be above the keyboard to show the whole answer to a calculation or
 * conversion. It is measured from the top, where nothing moves as the sheet grows.
 */
@Stable
class AnswerRoom {
    /** The sheet's coordinates (not state: read when the results are placed). */
    internal var sheetCoordinates: LayoutCoordinates? = null
    private var resultsTop by mutableIntStateOf(0)
    private var answerHeight by mutableIntStateOf(0)

    /** From the sheet's top edge to the answer's bottom edge, in pixels; 0 without an answer. */
    val height: Int get() = if (answerHeight == 0) 0 else resultsTop + answerHeight

    internal fun onResultsPlaced(coordinates: LayoutCoordinates) {
        val sheet = sheetCoordinates?.takeIf { it.isAttached } ?: return
        resultsTop = sheet.localPositionOf(coordinates, Offset.Zero).y.roundToInt()
    }

    internal fun onAnswerMeasured(height: Int) {
        answerHeight = height
    }

    internal fun clear() {
        answerHeight = 0
    }
}
