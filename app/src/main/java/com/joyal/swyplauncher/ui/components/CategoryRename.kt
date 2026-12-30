package com.joyal.swyplauncher.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.util.fastForEach
import com.joyal.swyplauncher.ui.viewmodel.LauncherViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/**
 * Renaming a category in place: its title in the app grid becomes a text field where it stands.
 *
 * One instance lives for the whole sheet ([LocalCategoryRename]). The sheet itself is not resized
 * for this keyboard, as it is for the search field's: a title far down the list would lose its
 * place, and Index and handwriting mode have hardly any room for the list then. It slides up
 * instead, just far enough for the title to clear the keyboard ([keyboardShift]).
 *
 * Whatever ends it (Done, back, a tap elsewhere, the sheet closing) keeps the typed name.
 */
@Stable
class CategoryRenameState {
    /** The category being renamed, or null. */
    var category by mutableStateOf<String?>(null)
        private set

    val isActive: Boolean get() = category != null

    /**
     * The grid it was started in. A neighbouring mode's page can be composed too and have the same
     * title; two fields would take the focus from each other.
     */
    internal var grid by mutableStateOf<Any?>(null)
        private set

    internal var text by mutableStateOf(TextFieldValue())

    /** The last rename (old to new name), until the list has it: its title shows the new one already. */
    internal var renamed by mutableStateOf<Pair<String, String>?>(null)

    /** Applies a rename and returns the name as it was stored, or null if nothing changed. */
    internal var onRename: (category: String, name: String) -> String? = { _, _ -> null }

    /** True from the start until the keyboard has gone again: it shifts the sheet, not resizes it. */
    var ownsKeyboard by mutableStateOf(false)
        internal set

    /** The sheet's coordinates (not state: read when the field is placed). */
    internal var sheetCoordinates: LayoutCoordinates? = null
    private var fieldCoordinates: LayoutCoordinates? = null

    // From the field's bottom edge to the sheet's, which is the screen's while nothing is shifted
    private var roomBelowField by mutableFloatStateOf(0f)

    internal fun start(category: String, grid: Any) {
        text = TextFieldValue(category, TextRange(0, category.length))
        roomBelowField = Float.MAX_VALUE
        renamed = null
        ownsKeyboard = true
        this.grid = grid
        this.category = category
    }

    internal fun finish() {
        val from = category ?: return
        category = null
        fieldCoordinates = null
        renamed = onRename(from, text.text)?.let { from to it }
    }

    internal fun onFieldPlaced(coordinates: LayoutCoordinates) {
        if (!isActive) return
        fieldCoordinates = coordinates
        val sheet = sheetCoordinates?.takeIf { it.isAttached } ?: return
        roomBelowField = sheet.size.height - sheet.localBoundingBoxOf(coordinates, clipBounds = false).bottom
    }

    internal fun isOnField(x: Float, y: Float): Boolean {
        val bounds = fieldCoordinates?.takeIf { it.isAttached }?.boundsInRoot() ?: return false
        return x in bounds.left..bounds.right && y in bounds.top..bounds.bottom
    }

    /**
     * How far up the sheet goes for the field to be [margin] above a keyboard [keyboardHeight]
     * tall. Read it while laying out: it follows the keyboard frame by frame.
     */
    fun keyboardShift(keyboardHeight: Int, margin: Float): Int =
        if (!ownsKeyboard) 0
        else (keyboardHeight + margin - roomBelowField).roundToInt().coerceIn(0, keyboardHeight)
}

/** The sheet's category renaming; null where categories can't be renamed. */
val LocalCategoryRename = staticCompositionLocalOf<CategoryRenameState?> { null }

/**
 * Ends the renaming with a touch anywhere but on the field, and swallows that touch, so that it
 * doesn't also open an app or close the sheet. For an element that fills the window.
 */
fun Modifier.finishRenameOnTouchOutside(state: CategoryRenameState?): Modifier =
    if (state == null) this
    else pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!state.isActive || state.isOnField(down.position.x, down.position.y)) return@awaitEachGesture
            down.consume()
            state.finish()
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.fastForEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }

/** Gives the keyboard back to the sheet's usual handling once the one of a rename has gone. */
@Composable
fun ReleaseKeyboardAfterRename(state: CategoryRenameState) {
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(state, state.isActive) {
        if (state.isActive || !state.ownsKeyboard) return@LaunchedEffect
        // Another field may have taken the keyboard over, and it stays
        withTimeoutOrNull(1_000) { snapshotFlow { keyboard.getBottom(density) }.first { it == 0 } }
        state.ownsKeyboard = false
    }
}

/** The field a category's title turns into while it is renamed; [style] is the title's own. */
@Composable
internal fun CategoryNameField(state: CategoryRenameState, style: TextStyle, modifier: Modifier = Modifier) {
    val focusRequester = remember { FocusRequester() }
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    var hadFocus by remember { mutableStateOf(false) }
    val finish: () -> Unit = {
        state.finish()
        softwareKeyboard?.hide()
    }

    BasicTextField(
        value = state.text,
        onValueChange = {
            val max = LauncherViewModel.MAX_CATEGORY_NAME_LENGTH
            state.text = if (it.text.length <= max) it else it.copy(text = it.text.take(max))
        },
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(style.color),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { finish() }),
        modifier = modifier
            .onGloballyPositioned(state::onFieldPlaced)
            .focusRequester(focusRequester)
            .onFocusChanged {
                if (it.isFocused) hadFocus = true else if (hadFocus) state.finish()
            }
    )

    BackHandler(onBack = finish)
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        softwareKeyboard?.show()
        // Closing the keyboard is being done, too. Not while it is still to come up
        snapshotFlow { keyboard.getBottom(density) }.apply {
            first { it > 0 }
            first { it == 0 }
        }
        state.finish()
    }
    // The title leaves the screen: another mode, a search, the sheet closing
    DisposableEffect(state) {
        val category = state.category
        onDispose { if (state.category == category) finish() }
    }
}
