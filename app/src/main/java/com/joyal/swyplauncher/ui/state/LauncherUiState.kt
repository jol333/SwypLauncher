package com.joyal.swyplauncher.ui.state

import com.joyal.swyplauncher.domain.model.AppInfo
import com.joyal.swyplauncher.domain.model.ShortcutSearchItem
import com.joyal.swyplauncher.domain.model.TargetProblem
import com.joyal.swyplauncher.ui.model.TriggerTarget

data class LauncherUiState(
    val apps: List<AppInfo> = emptyList(),
    val availableLetters: List<Char> = emptyList(), // Pre-computed for Index mode performance
    // Separate filtered results for each mode
    val handwritingFilteredApps: List<AppInfo> = emptyList(),
    val handwritingSmartApps: List<AppInfo> = emptyList(),
    val indexFilteredApps: List<AppInfo> = emptyList(),
    val indexSmartApps: List<AppInfo> = emptyList(),
    val keyboardFilteredApps: List<AppInfo> = emptyList(),
    val keyboardSmartApps: List<AppInfo> = emptyList(),
    val voiceFilteredApps: List<AppInfo> = emptyList(),
    val voiceSmartApps: List<AppInfo> = emptyList(),
    val hiddenApps: List<AppInfo> = emptyList(),
    // Hidden apps that text searches also match ("show hidden apps in search" on; else empty)
    val searchableHiddenApps: List<AppInfo> = emptyList(),
    val hiddenShortcuts: List<ShortcutSearchItem> = emptyList(),
    val newlyInstalledAppPackage: String? = null, // Package name of app that should show badge
    val isLoading: Boolean = false,
    val error: String? = null,
    // Calculator results for each mode
    val handwritingCalculatorResult: String? = null,
    val keyboardCalculatorResult: String? = null,
    val voiceCalculatorResult: String? = null,
    // Currency conversion results for each mode
    val handwritingCurrencyResult: CurrencyResultState? = null,
    val keyboardCurrencyResult: CurrencyResultState? = null,
    val voiceCurrencyResult: CurrencyResultState? = null,
    // Unit conversion results for each mode
    val handwritingUnitResult: UnitResultState? = null,
    val keyboardUnitResult: UnitResultState? = null,
    val voiceUnitResult: UnitResultState? = null,
    // Time-zone conversion results for each mode
    val handwritingTimeZoneResult: TimeZoneResultState? = null,
    val keyboardTimeZoneResult: TimeZoneResultState? = null,
    val voiceTimeZoneResult: TimeZoneResultState? = null,
    // App shortcut search results for each search-driven mode (only populated while searching)
    val handwritingShortcutResults: List<ShortcutSearchItem> = emptyList(),
    val keyboardShortcutResults: List<ShortcutSearchItem> = emptyList(),
    val voiceShortcutResults: List<ShortcutSearchItem> = emptyList(),
    // Links, settings screens, contacts and files of the magic word typed or the gesture drawn
    val handwritingTargets: List<TriggerTarget> = emptyList(),
    val keyboardTargets: List<TriggerTarget> = emptyList(),
    val voiceTargets: List<TriggerTarget> = emptyList(),
    // Set when one of them couldn't be opened, until the user has dealt with it
    val targetIssue: TargetIssue? = null,
    // True while handwriting shows a custom gesture's results. A matched gesture with nothing
    // to show (its apps hidden or uninstalled) falls back to a text search and leaves this false.
    val handwritingGestureMatched: Boolean = false,
    // Tooltip visibility
    val showHideAppTooltip: Boolean = false
)

data class TargetIssue(val item: TriggerTarget, val problem: TargetProblem)

// Time-zone conversion display state. Holds both the render-ready rows and the
// refs/instant needed to recompute after an edit, country switch or swap.
data class TimeZoneResultState(
    val epochMillis: Long,
    val primaryRef: com.joyal.swyplauncher.util.TimeZoneUtil.Ref,
    val secondaryRef: com.joyal.swyplauncher.util.TimeZoneUtil.Ref,
    val formatPref: com.joyal.swyplauncher.util.TimeZoneUtil.FormatPref,
    val primaryRows: List<com.joyal.swyplauncher.util.TimeZoneUtil.Row>,
    val secondaryRows: List<com.joyal.swyplauncher.util.TimeZoneUtil.Row>,
    val error: String? = null
)

// Unit conversion display state
data class UnitResultState(
    val category: com.joyal.swyplauncher.util.UnitData.Category,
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
