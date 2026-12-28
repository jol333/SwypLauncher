package com.joyal.swyplauncher.data.source

import android.content.Context
import android.content.SharedPreferences
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import androidx.core.content.edit
import com.joyal.swyplauncher.data.repository.PreferencesRepositoryImpl.Companion.KEY_APP_LANGUAGE
import com.joyal.swyplauncher.data.repository.PreferencesRepositoryImpl.Companion.KEY_CURRENCY_RATES_BASE
import com.joyal.swyplauncher.data.repository.PreferencesRepositoryImpl.Companion.KEY_CURRENCY_RATES_JSON
import com.joyal.swyplauncher.data.repository.PreferencesRepositoryImpl.Companion.KEY_CURRENCY_RATES_TIMESTAMP
import com.joyal.swyplauncher.data.repository.PreferencesRepositoryImpl.Companion.KEY_HANDWRITING_INIT_TOAST_SHOWN
import com.joyal.swyplauncher.data.repository.PreferencesRepositoryImpl.Companion.KEY_HANDWRITING_MODEL_DOWNLOADED
import com.joyal.swyplauncher.data.repository.PreferencesRepositoryImpl.Companion.KEY_SHORTCUT_SEARCH_AWAITS_ASSISTANT
import com.joyal.swyplauncher.data.repository.PreferencesRepositoryImpl.Companion.KEY_SHORTCUT_SEARCH_ENABLED
import com.joyal.swyplauncher.data.repository.PreferencesRepositoryImpl.Companion.KEY_USAGE_STATS_PERMISSION_PROMPTED
import com.joyal.swyplauncher.data.repository.PreferencesRepositoryImpl.Companion.KEY_WELCOME_STAGE
import com.joyal.swyplauncher.data.repository.PreferencesRepositoryImpl.Companion.KEY_WELCOME_STARTS
import com.joyal.swyplauncher.domain.model.AppLanguage
import com.joyal.swyplauncher.domain.repository.WelcomeStage
import com.joyal.swyplauncher.util.LocaleManager

/**
 * Opens the settings file, for everything that reads or writes it. The file may come from another
 * install: Android's backup, a move to a new phone, or a root backup app that copies app data. What
 * was only true there is taken out before anything reads it.
 */
object SettingsStore {
    private const val FILE = "swyplauncher_prefs" // also named in res/xml/data_extraction_rules.xml
    private const val KEY_INSTALLED_AT = "installed_at"
    private const val KEY_INSTALL_PATH = "install_path"
    const val KEY_TILE_ADDED = "qs_tile_added"

    // True of the phone (or the install) rather than chosen by the user
    private val PHONE_STATE = listOf(
        KEY_HANDWRITING_MODEL_DOWNLOADED, KEY_HANDWRITING_INIT_TOAST_SHOWN, KEY_TILE_ADDED,
        KEY_USAGE_STATS_PERMISSION_PROMPTED,
        KEY_CURRENCY_RATES_JSON, KEY_CURRENCY_RATES_BASE, KEY_CURRENCY_RATES_TIMESTAMP
    )

    @Volatile
    private var opened: SharedPreferences? = null

    fun open(context: Context): SharedPreferences = opened ?: synchronized(this) {
        opened ?: TolerantPreferences(context.getSharedPreferences(fileName(context), Context.MODE_PRIVATE)).also {
            runCatching { adoptIfRestored(context, it) } // at worst, the settings are used as they are
            opened = it
        }
    }

    // A root backup app may put the file back with another app's owner or label. It can then be neither
    // read nor replaced, and everything set would be forgotten with the process: use another file.
    private fun fileName(context: Context): String = try {
        // Really opened: with only the label wrong, File.canRead() still says yes
        Os.close(Os.open("${context.dataDir}/shared_prefs/$FILE.xml", OsConstants.O_RDONLY, 0))
        FILE
    } catch (e: ErrnoException) {
        if (e.errno == OsConstants.EACCES) "${FILE}_local" else FILE
    }

    private fun adoptIfRestored(context: Context, prefs: SharedPreferences) {
        // New with every install and update. Compared first because it is at hand: asking the
        // package manager takes milliseconds of the assistant's cold start.
        val path = context.packageCodePath
        if (prefs.getString(KEY_INSTALL_PATH, null) == path) return

        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val installedAt = info.firstInstallTime // new with every install, kept by updates
        val savedBy = prefs.getLong(KEY_INSTALLED_AT, 0L)
        val isOwn = savedBy == installedAt ||
            // Without a mark: a new install, or an update from a version that didn't set one yet
            savedBy == 0L && (prefs.all.isEmpty() || info.lastUpdateTime != installedAt)
        if (!isOwn) adopt(context, prefs)
        prefs.edit {
            putLong(KEY_INSTALLED_AT, installedAt)
            putString(KEY_INSTALL_PATH, path)
        }
    }

    // Must do no harm to the phone's own settings either: it can't always be told whose they are
    private fun adopt(context: Context, prefs: SharedPreferences) {
        // Used before there was a welcome, or never opened from the app icon: not a new user
        val skipWelcome = prefs.getInt(KEY_WELCOME_STARTS, 0) == 0 &&
            prefs.getBoolean(KEY_HANDWRITING_MODEL_DOWNLOADED, false)
        prefs.edit {
            PHONE_STATE.forEach(::remove)
            if (skipWelcome) putString(KEY_WELCOME_STAGE, WelcomeStage.DONE.name)
            // Needs the assistant role, which isn't restored: kept until Swyp has it again
            if (prefs.getBoolean(KEY_SHORTCUT_SEARCH_ENABLED, false)) {
                putBoolean(KEY_SHORTCUT_SEARCH_ENABLED, false)
                putBoolean(KEY_SHORTCUT_SEARCH_AWAITS_ASSISTANT, true)
            }
        }
        runCatching {
            LocaleManager.applyIfUnset(context, AppLanguage.fromCode(prefs.getString(KEY_APP_LANGUAGE, null)))
        }
    }

    /** Answers with the default where another version of the app stored another type, instead of throwing. */
    private class TolerantPreferences(private val prefs: SharedPreferences) : SharedPreferences by prefs {
        override fun getString(key: String?, defValue: String?) = read(defValue) { prefs.getString(key, defValue) }
        override fun getStringSet(key: String?, defValues: Set<String>?) =
            read(defValues) { prefs.getStringSet(key, defValues) }
        override fun getInt(key: String?, defValue: Int) = read(defValue) { prefs.getInt(key, defValue) }
        override fun getLong(key: String?, defValue: Long) = read(defValue) { prefs.getLong(key, defValue) }
        override fun getFloat(key: String?, defValue: Float) = read(defValue) { prefs.getFloat(key, defValue) }
        override fun getBoolean(key: String?, defValue: Boolean) = read(defValue) { prefs.getBoolean(key, defValue) }

        private inline fun <T> read(default: T, block: () -> T): T =
            try { block() } catch (_: ClassCastException) { default }
    }
}
