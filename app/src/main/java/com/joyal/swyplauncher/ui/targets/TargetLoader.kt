package com.joyal.swyplauncher.ui.targets

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import com.joyal.swyplauncher.domain.model.AppInfo
import com.joyal.swyplauncher.domain.model.ContactAction
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.ShortcutIcon
import com.joyal.swyplauncher.domain.model.TargetProblem
import com.joyal.swyplauncher.domain.model.TriggerRef
import com.joyal.swyplauncher.domain.repository.LaunchTargetRepository
import com.joyal.swyplauncher.domain.repository.ShortcutSearchRepository

/** What drawing a [LaunchTarget] needs to look up, for composables deep inside grids and sheets. */
class TargetLoader(
    private val targets: LaunchTargetRepository,
    private val shortcuts: ShortcutSearchRepository
) {
    suspend fun findApp(target: LaunchTarget.App): AppInfo? = runCatching { targets.findApp(target) }.getOrNull()

    suspend fun findApp(packageName: String): AppInfo? = findApp(LaunchTarget.App(packageName))

    suspend fun findMessenger(action: ContactAction): AppInfo? = targets.findMessenger(action)?.let { findApp(it) }

    suspend fun shortcutIcon(target: LaunchTarget.Shortcut): ShortcutIcon? =
        runCatching { shortcuts.getIcon(target.toSearchItem()) }.getOrNull()

    suspend fun findProblem(target: LaunchTarget): TargetProblem? = targets.findProblem(target)
}

val LocalTargetLoader = staticCompositionLocalOf<TargetLoader?> { null }

/**
 * Opens the editor of a magic word or gesture, straight at what the target with the given key
 * opens when one is given. Null where there is no editor to open.
 */
val LocalTriggerEditor = staticCompositionLocalOf<((trigger: TriggerRef, changeKey: String?) -> Unit)?> { null }

/** Opens the editor for a new magic word that shows the given target. Null where there is none to open. */
val LocalNewMagicWord = staticCompositionLocalOf<((LaunchTarget) -> Unit)?> { null }

/** The problem of [target], once it is known. Looked up in the background: the cell shows first. */
@Composable
fun rememberTargetProblem(target: LaunchTarget): TargetProblem? {
    val loader = LocalTargetLoader.current
    val problem by produceState<TargetProblem?>(null, target, loader) { value = loader?.findProblem(target) }
    return problem
}
