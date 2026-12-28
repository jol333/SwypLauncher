package com.joyal.swyplauncher.util

import android.content.Context
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.joyal.swyplauncher.domain.model.AppLanguage

/**
 * Manages locale switching for the app using AppCompatDelegate per-app language API.
 * This approach works on Android 13+ natively and provides backward compatibility.
 */
object LocaleManager {

    /**
     * Apply the selected language to the app.
     *
     * @param language The selected AppLanguage
     */
    fun applyLanguage(language: AppLanguage) {
        val localeList = when (language) {
            AppLanguage.SYSTEM -> LocaleListCompat.getEmptyLocaleList() // Use system default
            else -> LocaleListCompat.forLanguageTags(language.code)
        }
        AppCompatDelegate.setApplicationLocales(localeList)
    }

    /** For a language that came with restored settings, unless the system restored (or was given) one. */
    fun applyIfUnset(context: Context, language: AppLanguage) {
        if (language == AppLanguage.SYSTEM) return
        val system = context.getSystemService(android.app.LocaleManager::class.java) ?: return
        if (system.applicationLocales.isEmpty) {
            system.applicationLocales = LocaleList.forLanguageTags(language.code)
        }
    }
}
