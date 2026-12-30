package com.joyal.swyplauncher.ui.state

import com.joyal.swyplauncher.domain.model.AppInfo
import com.joyal.swyplauncher.domain.model.LauncherMode
import com.joyal.swyplauncher.domain.model.ShortcutSearchItem
import com.joyal.swyplauncher.domain.model.TargetProblem
import com.joyal.swyplauncher.ui.model.TriggerTarget
import com.joyal.swyplauncher.util.TimeZoneUtil
import com.joyal.swyplauncher.util.UnitData

data class LauncherUiState(
    val apps: List<AppInfo> = emptyList(),
    val availableLetters: List<Char> = emptyList(), // Pre-computed for Index mode performance
    // What each mode shows
    val handwriting: ModeResults = ModeResults(),
    val index: ModeResults = ModeResults(),
    val keyboard: ModeResults = ModeResults(),
    val voice: ModeResults = ModeResults(),
    val hiddenApps: List<AppInfo> = emptyList(),
    // Hidden apps that text searches also match ("show hidden apps in search" on; else empty)
    val searchableHiddenApps: List<AppInfo> = emptyList(),
    val hiddenShortcuts: List<ShortcutSearchItem> = emptyList(),
    val newlyInstalledAppPackage: String? = null, // Package name of app that should show badge
    val isLoading: Boolean = false,
    val error: String? = null,
    // Set when what a magic word or gesture shows couldn't be opened, until the user has dealt with it
    val targetIssue: TargetIssue? = null,
    // Tooltip visibility
    val showHideAppTooltip: Boolean = false
) {
    fun results(mode: LauncherMode): ModeResults = when (mode) {
        LauncherMode.HANDWRITING -> handwriting
        LauncherMode.INDEX -> index
        LauncherMode.KEYBOARD -> keyboard
        LauncherMode.VOICE -> voice
    }

    inline fun withResults(mode: LauncherMode, change: (ModeResults) -> ModeResults): LauncherUiState =
        when (mode) {
            LauncherMode.HANDWRITING -> copy(handwriting = change(handwriting))
            LauncherMode.INDEX -> copy(index = change(index))
            LauncherMode.KEYBOARD -> copy(keyboard = change(keyboard))
            LauncherMode.VOICE -> copy(voice = change(voice))
        }
}

/** What one mode shows for its current search: every app while there is none. Index only has apps. */
data class ModeResults(
    val filteredApps: List<AppInfo> = emptyList(),
    val smartApps: List<AppInfo> = emptyList(),
    // App shortcuts, only while searching
    val shortcuts: List<ShortcutSearchItem> = emptyList(),
    // Links, settings screens, contacts and files of the magic word typed or the gesture drawn
    val targets: List<TriggerTarget> = emptyList(),
    // True while handwriting shows a custom gesture's results. A matched gesture with nothing
    // to show (its apps hidden or uninstalled) falls back to a text search and leaves this false.
    val gestureMatched: Boolean = false,
    // At most one of these is set, and then takes the place of the results
    val calculator: String? = null,
    val currency: CurrencyResultState? = null,
    val unit: UnitResultState? = null,
    val timeZone: TimeZoneResultState? = null
)

data class TargetIssue(val item: TriggerTarget, val problem: TargetProblem)

// Time-zone conversion display state. Holds both the render-ready rows and the
// refs/instant needed to recompute after an edit, country switch or swap.
data class TimeZoneResultState(
    val epochMillis: Long,
    val primaryRef: TimeZoneUtil.Ref,
    val secondaryRef: TimeZoneUtil.Ref,
    val formatPref: TimeZoneUtil.FormatPref,
    val primaryRows: List<TimeZoneUtil.Row>,
    val secondaryRows: List<TimeZoneUtil.Row>,
    val error: String? = null
)

// Unit conversion display state
data class UnitResultState(
    val category: UnitData.Category,
    val sourceAmount: Double,
    val targetAmount: Double? = null,
    val fromId: String,
    val toId: String,
    val sourceApprox: String? = null,  // human-readable subtext (large/small values)
    val targetApprox: String? = null,
    val error: String? = null
)

// Currency conversion display state
data class CurrencyResultState(
    val sourceAmount: Double,
    val targetAmount: Double? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val fromCode: String = "",
    val toCode: String = ""
)
