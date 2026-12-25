package com.joyal.swyplauncher.ui.targets

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import com.joyal.swyplauncher.ui.theme.BentoColors
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * For a sheet that its owner can close as well as the user: once [isOpen] is false the sheet slides
 * away, and only then is [onGone] called, when the owner should stop composing it.
 */
class SheetPresence(val isOpen: Boolean, val onGone: () -> Unit)

val LocalSheetPresence = compositionLocalOf<SheetPresence?> { null }

/** The bottom sheet of everything around magic words and gestures. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TargetSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val keyboard = remember { SheetKeyboard() }
    val scope = rememberCoroutineScope()
    val presence = LocalSheetPresence.current
    val isOpen = presence?.isOpen != false
    LaunchedEffect(isOpen) {
        if (!isOpen) {
            sheetState.hide()
            keyboard.leave()
            presence?.onGone()
        } else if (keyboard.hasOpened && sheetState.targetValue == SheetValue.Hidden) {
            sheetState.show() // Wanted again while it was leaving
        }
    }
    val motion = MaterialTheme.motionScheme
    MaterialTheme(motionScheme = remember(motion) { SheetMotionScheme(motion) }) {
        ModalBottomSheet(
            // The sheet's window has to outlast the keyboard, which would vanish along with it
            onDismissRequest = { scope.launch { keyboard.leave(); onDismiss() } },
            sheetState = sheetState,
            contentWindowInsets = { sheetInsets(sheetState, keyboard) },
            containerColor = BentoColors.CardBackground,
            contentColor = Color.White
        ) {
            MaterialTheme(motionScheme = motion) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .ignoreTouches(!isOpen)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 24.dp, end = 24.dp, bottom = 16.dp)
                        .navigationBarsPadding()
                ) { content() }
            }
        }
    }
}

/** A sheet on its way out: a second tap on its button must not count. */
private fun Modifier.ignoreTouches(ignore: Boolean) = if (!ignore) this else pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

/** The keyboard as the sheet's own window sees it. */
private class SheetKeyboard {
    var hasOpened = false
    var height: () -> Int = { 0 }
    var hide: () -> Unit = {}

    suspend fun leave() {
        if (height() == 0) return
        hide()
        withTimeoutOrNull(500) { snapshotFlow { height() }.first { it == 0 } }
    }
}

/** [base], but the sheet leaves at the pace of the keyboard. Material has it gone in a few frames. */
private class SheetMotionScheme(private val base: MotionScheme) : MotionScheme by base {
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = tween(300, easing = FastOutSlowInEasing)
}

private enum class SheetPhase { ENTERING, OPEN, LEAVING }

/**
 * The default insets while the sheet is open. While it moves, the keyboard's part of them has to
 * stay the same: a sheet that changes size with every frame of the keyboard restarts its own
 * animation each time, so it stayed where it was until the keyboard had stopped. Sliding in, it takes
 * the height the keyboard is going to have, and sliding out the one it had, so both move together.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun sheetInsets(sheetState: SheetState, sheetKeyboard: SheetKeyboard): WindowInsets {
    val insets = BottomSheetDefaults.modalWindowInsets
    val keyboard = WindowInsets.ime
    val keyboardTarget = WindowInsets.imeAnimationTarget
    val density = LocalDensity.current
    val controller = LocalSoftwareKeyboardController.current
    SideEffect {
        sheetKeyboard.height = { keyboard.getBottom(density) }
        sheetKeyboard.hide = { controller?.hide() }
    }
    var phase by remember { mutableStateOf(SheetPhase.ENTERING) }
    var heightBefore by remember { mutableIntStateOf(0) }
    LaunchedEffect(sheetState) {
        // Both at rest, so that changing over moves nothing
        snapshotFlow {
            sheetState.currentValue == SheetValue.Expanded &&
                keyboard.getBottom(density) == keyboardTarget.getBottom(density)
        }.first { it }
        phase = SheetPhase.OPEN
        sheetKeyboard.hasOpened = true
        snapshotFlow { sheetState.targetValue == SheetValue.Hidden }.dropWhile { !it }.collect { isLeaving ->
            if (isLeaving) {
                heightBefore = keyboard.getBottom(density)
                controller?.hide()
            }
            // Or pulled back up before it was let go
            phase = if (isLeaving) SheetPhase.LEAVING else SheetPhase.OPEN
        }
    }
    return when (phase) {
        SheetPhase.ENTERING -> insets.union(keyboardTarget)
        SheetPhase.OPEN -> insets
        SheetPhase.LEAVING -> insets.union(WindowInsets(bottom = heightBefore))
    }
}
