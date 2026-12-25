package com.joyal.swyplauncher

import com.joyal.swyplauncher.ui.triggers.TriggerKind
import com.joyal.swyplauncher.ui.triggers.TriggersActivity
import dagger.hilt.android.AndroidEntryPoint

/** Magic words. */
@AndroidEntryPoint
class ShortcutsActivity : TriggersActivity() {
    override val kind = TriggerKind.WORD
}
