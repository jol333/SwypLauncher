package com.joyal.swyplauncher.ui.model

import com.joyal.swyplauncher.domain.model.AppInfo
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.ShortcutSearchItem
import com.joyal.swyplauncher.domain.model.TriggerRef

sealed class AppListItem {
    data class CategoryHeader(val category: String) : AppListItem()
    data class App(val appInfo: AppInfo) : AppListItem()
    data class Shortcut(val shortcut: ShortcutSearchItem) : AppListItem()
    data class Target(val item: TriggerTarget) : AppListItem()
    data object Divider : AppListItem()
    // "All Apps" title row (with the select / sort actions) between the first row and the rest
    // of the unfiltered list
    data object AllAppsHeader : AppListItem()
}

/**
 * Something a magic word or gesture shows that is not an app or app shortcut from the normal
 * results: a link, settings screen, contact or file (or an app or shortcut that is gone, when
 * there is nothing else to show). [trigger] is where to change it.
 */
data class TriggerTarget(val target: LaunchTarget, val trigger: TriggerRef)
