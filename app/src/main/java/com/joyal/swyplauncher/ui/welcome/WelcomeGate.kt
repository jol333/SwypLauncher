package com.joyal.swyplauncher.ui.welcome

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import com.joyal.swyplauncher.domain.repository.PreferencesRepository
import com.joyal.swyplauncher.domain.repository.WelcomeStage
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Decides whether the app icon opens the welcome: once, for new users only. */
class WelcomeGate @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val preferences: PreferencesRepository
) {
    fun shouldOpen(launch: Intent?): Boolean {
        // Debug builds: adb shell am start -n <package>/com.joyal.swyplauncher.MainActivity --ez welcome true
        val isDebuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (isDebuggable && launch?.getBooleanExtra("welcome", false) == true) {
            preferences.setWelcomeStage(WelcomeStage.NEW)
            preferences.setWelcomeStarts(1)
            return true
        }

        if (preferences.getWelcomeStage() == WelcomeStage.DONE) return false
        val starts = preferences.getWelcomeStarts()
        // Left half way too often, or something goes wrong in it on this phone: never lock anyone out.
        if (starts >= MAX_STARTS || (starts == 0 && isExistingUser())) {
            preferences.setWelcomeStage(WelcomeStage.DONE)
            return false
        }
        preferences.setWelcomeStarts(starts + 1)
        return true
    }

    // The app was used before the version that brought the welcome
    private fun isExistingUser(): Boolean = preferences.hasDownloadedHandwritingModel() && runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.firstInstallTime != info.lastUpdateTime
    }.getOrDefault(false)

    private companion object {
        const val MAX_STARTS = 5
    }
}
