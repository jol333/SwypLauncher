package com.joyal.swyplauncher.ui.util

import com.joyal.swyplauncher.domain.model.AppInfo
import com.joyal.swyplauncher.domain.repository.AppSortOrder
import com.joyal.swyplauncher.ui.model.AppListItem

/** The catch-all category: always listed last. */
private const val OTHER_CATEGORY = "Other"

// Categories in display order: "Other" last, the rest alphabetically. Case-insensitive, since
// categories the user names sit among the built-in capitalized ones.
private val categoryOrder: Comparator<String> =
    compareBy<String> { it == OTHER_CATEGORY }.thenBy(String.CASE_INSENSITIVE_ORDER) { it }

/**
 * Sorts apps based on the specified sort order.
 * For CATEGORY sort, returns a flat list with "Other" category at the bottom.
 */
fun sortApps(
    apps: List<AppInfo>,
    sortOrder: AppSortOrder,
    usageMap: Map<String, Int> = emptyMap()
): List<AppInfo> {
    return when (sortOrder) {
        AppSortOrder.NAME -> apps.sortedBy { it.sortKey }
        AppSortOrder.USAGE -> apps.sortedByDescending {
            // Try full identifier first, then fall back to package name only
            usageMap[it.getIdentifier()] ?: usageMap[it.packageName] ?: 0
        }
        AppSortOrder.CATEGORY -> apps.sortedWith(
            compareBy(categoryOrder) { app: AppInfo -> app.category }.thenBy { it.sortKey }
        )
        // Newest install first; apps from the same package (same install time) stay together
        AppSortOrder.INSTALL_DATE -> apps.sortedWith(
            compareByDescending<AppInfo> { it.installTime }.thenBy { it.sortKey }
        )
    }
}

/**
 * Converts app list to AppListItem list with category headers when sort order is CATEGORY.
 * Smart apps appear first without category headers, then remaining apps grouped by category.
 * "Other" category is always shown at the bottom.
 *
 * @param isSearching When true, category headers are hidden even in CATEGORY sort mode
 * @param gridSize Number of columns in the grid (used to determine if divider should be shown)
 * @param showAllAppsHeader When true (the unfiltered list only: no query, gesture or letter),
 *   the first row is followed by the "All Apps" header instead of a divider
 */
fun combineAppListsWithHeaders(
    smartApps: List<AppInfo>,
    allApps: List<AppInfo>,
    sortOrder: AppSortOrder,
    isSearching: Boolean = false,
    gridSize: Int = 4,
    showAllAppsHeader: Boolean = false
): List<AppListItem> {
    val smartIdentifiers = smartApps.mapTo(HashSet()) { it.getIdentifier() }
    var remainingApps = allApps.filter { it.getIdentifier() !in smartIdentifiers }

    val result = ArrayList<AppListItem>(allApps.size + smartApps.size + 16)

    // Add smart apps first (without headers)
    smartApps.forEach { result.add(AppListItem.App(it)) }

    // Fill first row with alphabetical apps if smart apps don't fill it
    if (smartApps.size < gridSize && remainingApps.isNotEmpty()) {
        val slotsToFill = gridSize - smartApps.size
        // Get fillers sorted alphabetically
        val fillers = remainingApps
            .sortedBy { it.sortKey }
            .take(slotsToFill)

        fillers.forEach { result.add(AppListItem.App(it)) }

        // Remove fillers from remaining apps for subsequent processing
        val fillerIds = fillers.mapTo(HashSet()) { it.getIdentifier() }
        remainingApps = remainingApps.filter { it.getIdentifier() !in fillerIds }

        // No divider since we filled with regular apps; the header still marks the full list
        if (showAllAppsHeader && remainingApps.isNotEmpty()) {
            result.add(AppListItem.AllAppsHeader)
        }
    } else if (smartApps.isNotEmpty() && remainingApps.isNotEmpty()) {
        // Smart apps filled the row (or more), and there are more apps: mark the boundary
        result.add(
            if (showAllAppsHeader) AppListItem.AllAppsHeader
            else AppListItem.Divider
        )
    }

    // Add remaining apps with category headers if CATEGORY sort AND not searching
    if (sortOrder == AppSortOrder.CATEGORY && remainingApps.isNotEmpty() && !isSearching) {
        val groupedByCategory = remainingApps
            .sortedWith(compareBy(categoryOrder) { app: AppInfo -> app.category }.thenBy { it.sortKey })
            .groupBy { it.category }

        // Already in display order: groupBy keeps the sorted order of first appearance
        groupedByCategory.forEach { (category, apps) ->
            result.add(AppListItem.CategoryHeader(category))
            apps.forEach { result.add(AppListItem.App(it)) }
        }
    } else {
        // Non-CATEGORY sort (or searching): no category headers. remainingApps preserves the
        // caller's ordering (allApps is pre-sorted); re-sort by name only for NAME sort or search.
        val sortedRemaining = if (sortOrder == AppSortOrder.NAME || isSearching) {
             remainingApps.sortedBy { it.sortKey }
        } else {
             remainingApps
        }

        sortedRemaining.forEach { result.add(AppListItem.App(it)) }
    }

    return result
}
