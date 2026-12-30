package com.joyal.swyplauncher.util

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import com.joyal.swyplauncher.domain.repository.AppSortOrder
import com.joyal.swyplauncher.domain.repository.PreferencesRepository
import java.util.concurrent.TimeUnit

object UsageStatsHelper {
    
    /**
     * Check if the app has usage stats permission
     */
    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }
    
    /**
     * The sort order to use. "Usage" needs usage access: without it (revoked, or not granted again
     * after a restore) the order goes back to the name, and "Usage" returns with the access. The
     * same wait begins when the user leaves to grant it, see [PreferencesRepository.setUsageSortAwaitingAccess].
     */
    fun resolveSortOrder(context: Context, preferences: PreferencesRepository): AppSortOrder {
        val order = preferences.getAppSortOrder()
        return when {
            order == AppSortOrder.USAGE -> {
                if (hasUsageStatsPermission(context)) return order
                preferences.setAppSortOrder(AppSortOrder.NAME)
                preferences.setUsageSortAwaitingAccess()
                AppSortOrder.NAME
            }
            preferences.isUsageSortAwaitingAccess() && hasUsageStatsPermission(context) -> {
                preferences.setAppSortOrder(AppSortOrder.USAGE)
                AppSortOrder.USAGE
            }
            else -> order
        }
    }

    /**
     * Open the usage access settings screen and try to highlight/scroll to this app.
     * Uses a combined approach for best compatibility across different Android versions and OEMs:
     * 1. Data URI method (standard)
     * 2. Fragment args method (undocumented, for scrolling/highlighting)
     * 
     * Includes robust error handling to prevent crashes on devices where the settings
     * activity may not be available.
     */
    fun openUsageAccessSettings(context: Context) {
        val pkgName = context.packageName
        
        // Try the enhanced intent with highlighting
        try {
            val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                
                // Method 1: Data URI - helps some OEMs/versions identify the app
                data = Uri.fromParts("package", pkgName, null)
                
                // Method 2: Undocumented extras for scrolling/highlighting (works on many devices)
                val extras = Bundle().apply {
                    putString(":settings:fragment_args_key", pkgName)
                }
                putExtra(":settings:fragment_args_key", pkgName)
                putExtra(":settings:show_fragment_args", extras)
            }
            context.startActivity(intent)
            return
        } catch (_: Exception) {
            // Enhanced intent not supported (or rejected) on this device, try fallback
        }
        
        // Fallback: Try plain usage access settings without extras
        try {
            val fallbackIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(fallbackIntent)
        } catch (_: Exception) {
            // Not supported - silently fail
        }
    }
    
    /**
     * Get app usage statistics for the specified time range
     * Returns a map of package name to total time in foreground (in milliseconds)
     */
    fun getAppUsageStats(
        context: Context,
        startTime: Long = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(30),
        endTime: Long = System.currentTimeMillis()
    ): Map<String, Long> {
        if (!hasUsageStatsPermission(context)) {
            return emptyMap()
        }
        
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyMap()
        
        val usageStats = usageStatsManager.queryUsageStats(
            UsageStatsManager.INTERVAL_BEST,
            startTime,
            endTime
        )
        
        return usageStats
            .filter { it.totalTimeInForeground > 0 }
            .groupBy { it.packageName }
            .mapValues { (_, stats) ->
                stats.sumOf { it.totalTimeInForeground }
            }
    }
}
