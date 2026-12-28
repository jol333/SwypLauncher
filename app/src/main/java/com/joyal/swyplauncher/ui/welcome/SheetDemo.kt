package com.joyal.swyplauncher.ui.welcome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joyal.swyplauncher.ui.model.AppListItem

/**
 * Handed to the assistant sheet while the welcome story plays it: the sheet then never brings up the
 * keyboard, asks for the microphone or shows "Show all apps", and lets the story write on its canvas.
 * Null everywhere else, which leaves the sheet as it always is.
 */
val LocalSheetDemo = staticCompositionLocalOf<SheetDemo?> { null }

class SheetDemo {
    /** Space kept free at the bottom of the sheet, for a caption. */
    var captionRoom: Dp by mutableStateOf(0.dp)

    /** Height of the handwriting canvas while there are results, so that both fit above the caption. */
    var canvasHeight: Dp? by mutableStateOf(null)

    /** Where the handwriting canvas and the row under it are, in the window. */
    var canvasBounds: Rect by mutableStateOf(Rect.Zero)

    /** Where the converter's card is, in the window. Its lower half has the answer. */
    var converterBounds: Rect by mutableStateOf(Rect.Zero)

    /** Off while something is still being said: its answer waits until all of it can be read. */
    var showsSpokenAnswer: Boolean by mutableStateOf(false)

    /** The app the story looks for; it comes first among the results, so that it can be pointed at. */
    var wantedApp: String? by mutableStateOf(null)

    /** Where the found apps are, in the window, and how many of them stand side by side. */
    var resultsBounds: Rect by mutableStateOf(Rect.Zero)
    var resultColumns: Int by mutableIntStateOf(4)

    /** Writes on the handwriting canvas; null while that mode isn't on screen. */
    var pen: InkPen? by mutableStateOf(null)
}

/** [items] with the app the welcome story looks for in front. */
@Composable
fun SheetDemo.wantedFirst(items: List<AppListItem>): List<AppListItem> = remember(items, wantedApp) {
    val index = items.indexOfFirst { (it as? AppListItem.App)?.appInfo?.getIdentifier() == wantedApp }
    if (wantedApp == null || index <= 0) items
    else listOf(items[index]) + items.subList(0, index) + items.subList(index + 1, items.size)
}

/** Lets the welcome story point at a converter's answer. */
@Composable
fun Modifier.sheetDemoConverter(): Modifier {
    val demo = LocalSheetDemo.current ?: return this
    DisposableEffect(demo) { onDispose { demo.converterBounds = Rect.Zero } }
    return onGloballyPositioned { demo.converterBounds = it.boundsInWindow() }
}

/** The converter's answer: the lower half of its card. */
internal fun SheetDemo.answerBounds(): Rect = converterBounds.run { Rect(left, center.y, right, bottom).deflate(8f) }

/** The first app among the results, icon and name. [density] is the sheet's. */
internal fun SheetDemo.firstAppBounds(density: Density): Rect = with(density) {
    if (resultsBounds.isEmpty) return Rect.Zero
    // The grid's own padding and spacing (AppResultGrid)
    val gap = 8.dp.toPx()
    val width = (resultsBounds.width - gap * (resultColumns + 1)) / resultColumns
    Rect(Offset(resultsBounds.left + gap, resultsBounds.top + gap / 2), Size(width, 84.dp.toPx()))
}

/** Draws strokes the way a finger does. Positions are in pixels from the canvas's top left. */
interface InkPen {
    fun down(at: Offset)
    fun move(to: Offset)
    fun up()
}

/** On while the welcome waits for the person to try the assist gesture for the first time. */
object AssistPractice {
    @Volatile
    var isActive = false
}
