package com.joyal.swyplauncher

import com.joyal.swyplauncher.ui.triggers.TriggerKind
import com.joyal.swyplauncher.ui.triggers.TriggersActivity
import dagger.hilt.android.AndroidEntryPoint

/** Custom gestures. */
@AndroidEntryPoint
class CustomGesturesActivity : TriggersActivity() {
    override val kind = TriggerKind.GESTURE
}
