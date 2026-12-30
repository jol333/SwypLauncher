package com.joyal.swyplauncher.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.joyal.swyplauncher.data.source.SettingsStore
import com.joyal.swyplauncher.domain.model.AppIconChoice
import com.joyal.swyplauncher.domain.model.AppLanguage
import com.joyal.swyplauncher.domain.model.CustomGesture
import com.joyal.swyplauncher.domain.model.IconPackIcon
import com.joyal.swyplauncher.domain.model.LauncherMode
import com.joyal.swyplauncher.domain.model.MagicWord
import com.joyal.swyplauncher.domain.repository.AppSortOrder
import com.joyal.swyplauncher.domain.repository.PreferencesRepository
import com.joyal.swyplauncher.domain.repository.WelcomeStage
import com.joyal.swyplauncher.util.GestureRecognizer
import com.joyal.swyplauncher.util.LaunchTargetCodec
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PreferencesRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context
) : PreferencesRepository {

    private val prefs: SharedPreferences = SettingsStore.open(context)

    override fun hasShownHandwritingInitToast(): Boolean = 
        prefs.getBoolean(KEY_HANDWRITING_INIT_TOAST_SHOWN, false)

    override fun setHandwritingInitToastShown() {
        prefs.edit { putBoolean(KEY_HANDWRITING_INIT_TOAST_SHOWN, true) }
    }

    override fun hasDownloadedHandwritingModel(): Boolean = 
        prefs.getBoolean(KEY_HANDWRITING_MODEL_DOWNLOADED, false)

    override fun setHandwritingModelDownloaded(downloaded: Boolean) {
        prefs.edit { putBoolean(KEY_HANDWRITING_MODEL_DOWNLOADED, downloaded) }
    }

    override fun getSelectedMode(): LauncherMode {
        return try {
            LauncherMode.valueOf(prefs.getString(KEY_SELECTED_MODE, null) ?: LauncherMode.HANDWRITING.name)
        } catch (e: IllegalArgumentException) {
            LauncherMode.HANDWRITING
        }
    }

    override fun setSelectedMode(mode: LauncherMode) {
        prefs.edit { putString(KEY_SELECTED_MODE, mode.name) }
    }

    override fun getHiddenApps(): Set<String> {
        return prefs.getStringSet(KEY_HIDDEN_APPS, emptySet()) ?: emptySet()
    }

    override fun addHiddenApp(identifier: String) {
        val current = getHiddenApps().toMutableSet()
        current.add(identifier)
        prefs.edit { putStringSet(KEY_HIDDEN_APPS, current) }
    }

    override fun removeHiddenApp(identifier: String) {
        val current = getHiddenApps().toMutableSet()
        current.remove(identifier)
        prefs.edit { putStringSet(KEY_HIDDEN_APPS, current) }
    }

    // getStringSet's result must not be modified, hence the copies
    override fun addHiddenApps(identifiers: Set<String>) {
        if (identifiers.isEmpty()) return
        prefs.edit { putStringSet(KEY_HIDDEN_APPS, getHiddenApps() + identifiers) }
    }

    override fun removeHiddenApps(identifiers: Set<String>) {
        if (identifiers.isEmpty()) return
        prefs.edit { putStringSet(KEY_HIDDEN_APPS, getHiddenApps() - identifiers) }
    }

    override fun getAppCategoryOverrides(): Map<String, String> = getStringMap(KEY_APP_CATEGORY_OVERRIDES)

    override fun setAppCategoryOverrides(overrides: Map<String, String>) =
        setStringMap(KEY_APP_CATEGORY_OVERRIDES, overrides)

    override fun getCategoryNames(): Map<String, String> = getStringMap(KEY_CATEGORY_NAMES)

    override fun setCategoryNames(names: Map<String, String>) = setStringMap(KEY_CATEGORY_NAMES, names)

    private fun getStringMap(key: String): Map<String, String> {
        // Read on every app-list build: nothing to parse for the (usual) user without any
        val raw = prefs.getString(key, null) ?: return emptyMap()
        return try {
            val json = JSONObject(raw)
            buildMap(json.length()) {
                json.keys().forEach { name ->
                    val value = json.optString(name)
                    if (value.isNotBlank()) put(name, value)
                }
            }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun setStringMap(key: String, map: Map<String, String>) {
        prefs.edit {
            if (map.isEmpty()) remove(key) else putString(key, JSONObject(map).toString())
        }
    }

    // These three are kept to what their sliders offer: another version may offer more
    override fun getGridSize(): Int = prefs.getInt(KEY_GRID_SIZE, 4).coerceIn(3, 6)

    override fun setGridSize(size: Int) {
        prefs.edit { putInt(KEY_GRID_SIZE, size) }
    }

    override fun getCornerRadius(): Float = prefs.getFloat(KEY_CORNER_RADIUS, 0.85f).coerceIn(0f, 1f)

    override fun setCornerRadius(radius: Float) {
        prefs.edit { putFloat(KEY_CORNER_RADIUS, radius) }
    }

    override fun isAutoOpenSingleResultEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_OPEN_SINGLE_RESULT, false)

    override fun setAutoOpenSingleResult(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_OPEN_SINGLE_RESULT, enabled) }
    }

    override fun isLoadAllAppsOnOpenEnabled(): Boolean =
        prefs.getBoolean(KEY_LOAD_ALL_APPS_ON_OPEN, true)

    override fun setLoadAllAppsOnOpen(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_LOAD_ALL_APPS_ON_OPEN, enabled) }
    }

    override fun isShortcutSearchEnabled(): Boolean =
        prefs.getBoolean(KEY_SHORTCUT_SEARCH_ENABLED, false)

    override fun setShortcutSearchEnabled(enabled: Boolean) {
        prefs.edit {
            putBoolean(KEY_SHORTCUT_SEARCH_ENABLED, enabled)
            remove(KEY_SHORTCUT_SEARCH_AWAITS_ASSISTANT)
        }
    }

    override fun isShortcutSearchAwaitingAssistant(): Boolean =
        prefs.getBoolean(KEY_SHORTCUT_SEARCH_AWAITS_ASSISTANT, false)

    override fun isShowHiddenAppsInSearchEnabled(): Boolean =
        prefs.getBoolean(KEY_SHOW_HIDDEN_APPS_IN_SEARCH, false)

    override fun setShowHiddenAppsInSearch(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SHOW_HIDDEN_APPS_IN_SEARCH, enabled) }
    }

    override fun isOpenFromAppIconEnabled(): Boolean =
        prefs.getBoolean(KEY_OPEN_FROM_APP_ICON, false)

    override fun setOpenFromAppIcon(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_OPEN_FROM_APP_ICON, enabled) }
    }

    override fun getWelcomeStage(): WelcomeStage {
        val name = prefs.getString(KEY_WELCOME_STAGE, null) ?: return WelcomeStage.NEW
        // One this version doesn't know is a later version's: no new user
        return WelcomeStage.entries.find { it.name == name } ?: WelcomeStage.DONE
    }

    override fun setWelcomeStage(stage: WelcomeStage) {
        prefs.edit { putString(KEY_WELCOME_STAGE, stage.name) }
    }

    override fun getWelcomeStarts(): Int = prefs.getInt(KEY_WELCOME_STARTS, 0)

    override fun setWelcomeStarts(count: Int) {
        prefs.edit { putInt(KEY_WELCOME_STARTS, count) }
    }

    override fun isAssistantPromptDisabled(): Boolean =
        prefs.getBoolean(KEY_ASSISTANT_PROMPT_DISABLED, false)

    override fun setAssistantPromptDisabled() {
        prefs.edit { putBoolean(KEY_ASSISTANT_PROMPT_DISABLED, true) }
    }

    override fun getHiddenShortcuts(): Set<String> =
        prefs.getStringSet(KEY_HIDDEN_SHORTCUTS, emptySet()) ?: emptySet()

    override fun addHiddenShortcut(identifier: String) {
        val current = getHiddenShortcuts().toMutableSet()
        current.add(identifier)
        prefs.edit { putStringSet(KEY_HIDDEN_SHORTCUTS, current) }
    }

    override fun removeHiddenShortcut(identifier: String) {
        val current = getHiddenShortcuts().toMutableSet()
        current.remove(identifier)
        prefs.edit { putStringSet(KEY_HIDDEN_SHORTCUTS, current) }
    }

    override fun getEnabledModes(): List<LauncherMode> {
        val saved = prefs.getString(KEY_ENABLED_MODES, null)
        return if (saved != null) {
            saved.split(",").mapNotNull { 
                try { LauncherMode.valueOf(it) } catch (e: Exception) { null }
            }.distinct().ifEmpty { LauncherMode.entries } // only modes this version doesn't have
        } else {
            LauncherMode.entries
        }
    }

    override fun setEnabledModes(modes: List<LauncherMode>) {
        prefs.edit { putString(KEY_ENABLED_MODES, modes.joinToString(",") { it.name }) }
    }

    override fun getAppSortOrder(): AppSortOrder {
        return try {
            AppSortOrder.valueOf(
                prefs.getString(KEY_APP_SORT_ORDER, null) ?: AppSortOrder.NAME.name
            )
        } catch (e: IllegalArgumentException) {
            AppSortOrder.NAME
        }
    }

    override fun setAppSortOrder(order: AppSortOrder) {
        prefs.edit {
            putString(KEY_APP_SORT_ORDER, order.name)
            remove(KEY_USAGE_SORT_AWAITS_ACCESS)
        }
    }

    override fun isUsageSortAwaitingAccess(): Boolean =
        prefs.getBoolean(KEY_USAGE_SORT_AWAITS_ACCESS, false)

    override fun setUsageSortAwaitingAccess() {
        prefs.edit { putBoolean(KEY_USAGE_SORT_AWAITS_ACCESS, true) }
    }

    override fun hasPromptedForUsageStatsPermission(): Boolean = 
        prefs.getBoolean(KEY_USAGE_STATS_PERMISSION_PROMPTED, false)

    override fun setUsageStatsPermissionPrompted() {
        prefs.edit { putBoolean(KEY_USAGE_STATS_PERMISSION_PROMPTED, true) }
    }

    override fun isBackgroundBlurEnabled(): Boolean = 
        prefs.getBoolean(KEY_BACKGROUND_BLUR_ENABLED, false)

    override fun setBackgroundBlurEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_BACKGROUND_BLUR_ENABLED, enabled) }
    }

    override fun getBlurLevel(): Int = prefs.getInt(KEY_BLUR_LEVEL, 80).coerceIn(10, 150)

    override fun setBlurLevel(level: Int) {
        prefs.edit { putInt(KEY_BLUR_LEVEL, level) }
    }

    // The stored text and what it parsed to: this is read on every keystroke in the assistant
    @Volatile
    private var parsedMagicWords: Pair<String, List<MagicWord>>? = null

    override fun getMagicWords(): List<MagicWord> {
        val raw = prefs.getString(KEY_MAGIC_WORDS, null)
        parsedMagicWords?.let { (text, words) -> if (text == raw) return words }
        // Not saved in this form yet: take over the ones from the two older keys, which are left
        // as they are
        val words = raw?.let(LaunchTargetCodec::decodeWords)
            ?: return LaunchTargetCodec.fromLegacy(legacyAppWords(), legacyShortcutWords())
        parsedMagicWords = raw to words
        return words
    }

    override fun setMagicWords(words: List<MagicWord>) {
        prefs.edit { putString(KEY_MAGIC_WORDS, LaunchTargetCodec.encodeWords(words)) }
    }

    // Before KEY_MAGIC_WORDS: "word:id,id|word:…" for apps
    private fun legacyAppWords(): Map<String, Set<String>> =
        prefs.getString(KEY_APP_SHORTCUTS, null).orEmpty().split("|")
            .map { it.split(":") }
            .filter { it.size == 2 && it[0].isNotEmpty() }
            .associate { (word, ids) -> word to ids.split(",").toSet() }

    // Before KEY_MAGIC_WORDS: a JSON object of word -> ["packageName/shortcutId"] for app shortcuts
    private fun legacyShortcutWords(): Map<String, Set<String>> {
        val raw = prefs.getString(KEY_SHORTCUT_SEARCH_ALIASES, null) ?: return emptyMap()
        return try {
            val json = org.json.JSONObject(raw)
            json.keys().asSequence().associateWith { word ->
                val ids = json.getJSONArray(word)
                (0 until ids.length()).mapTo(LinkedHashSet()) { ids.getString(it) }
            }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    override fun getCustomGestures(): List<CustomGesture> {
        val json = prefs.getString(KEY_CUSTOM_GESTURES, null)
        return GestureRecognizer.deserialize(json)
    }

    override fun setCustomGestures(
        gestures: List<CustomGesture>
    ) {
        val json = GestureRecognizer.serialize(gestures)
        prefs.edit { putString(KEY_CUSTOM_GESTURES, json) }
    }

    override fun getAppLanguage(): AppLanguage {
        val code = prefs.getString(KEY_APP_LANGUAGE, null)
        return AppLanguage.fromCode(code)
    }

    override fun setAppLanguage(language: AppLanguage) {
        prefs.edit { putString(KEY_APP_LANGUAGE, language.code) }
    }

    override fun getCurrencyRatesJson(): String? = prefs.getString(KEY_CURRENCY_RATES_JSON, null)
    override fun getCurrencyRatesBase(): String? = prefs.getString(KEY_CURRENCY_RATES_BASE, null)
    override fun getCurrencyRatesTimestamp(): Long = prefs.getLong(KEY_CURRENCY_RATES_TIMESTAMP, 0L)

    override fun setCurrencyRates(base: String, json: String, timestamp: Long) {
        prefs.edit {
            putString(KEY_CURRENCY_RATES_BASE, base)
            putString(KEY_CURRENCY_RATES_JSON, json)
            putLong(KEY_CURRENCY_RATES_TIMESTAMP, timestamp)
        }
    }

    override fun getEnabledConversionCategories(): Set<String>? {
        if (!prefs.contains(KEY_ENABLED_CONVERSION_CATEGORIES)) {
            return null // First launch — caller treats null as "all enabled"
        }
        val stored = prefs.getStringSet(KEY_ENABLED_CONVERSION_CATEGORIES, emptySet()) ?: emptySet()
        // One-time migration: time-zone conversion shipped after this preference could
        // already be saved, so a pre-existing set can never contain it. Enable it once
        // for upgraders (mirrors "new categories default on") without overriding any
        // category they later choose to disable.
        if (!prefs.contains(KEY_TIMEZONE_CATEGORY_MIGRATED)) {
            val migrated = stored + "TIMEZONE"
            prefs.edit {
                putStringSet(KEY_ENABLED_CONVERSION_CATEGORIES, migrated)
                putBoolean(KEY_TIMEZONE_CATEGORY_MIGRATED, true)
            }
            return migrated
        }
        return stored
    }

    override fun setEnabledConversionCategories(categories: Set<String>) {
        prefs.edit { putStringSet(KEY_ENABLED_CONVERSION_CATEGORIES, categories) }
    }

    override fun getIconPack(): String? = prefs.getString(KEY_ICON_PACK, null)

    override fun setIconPack(packageName: String?) {
        prefs.edit {
            if (packageName != null) putString(KEY_ICON_PACK, packageName) else remove(KEY_ICON_PACK)
        }
    }

    override fun getCornerRadiusBeforeIconPack(): Float? =
        if (prefs.contains(KEY_CORNER_RADIUS_BEFORE_ICON_PACK)) {
            prefs.getFloat(KEY_CORNER_RADIUS_BEFORE_ICON_PACK, 0f)
        } else null

    override fun setCornerRadiusBeforeIconPack(radius: Float?) {
        prefs.edit {
            if (radius != null) putFloat(KEY_CORNER_RADIUS_BEFORE_ICON_PACK, radius)
            else remove(KEY_CORNER_RADIUS_BEFORE_ICON_PACK)
        }
    }

    // JSON: { appIdentifier: { "pack": packPackage, "icon": drawableName } }, where an empty
    // object means "the app's own icon". Entries that don't parse are skipped, not fatal.
    override fun getAppIconChoices(): Map<String, AppIconChoice> {
        val raw = prefs.getString(KEY_APP_ICON_CHOICES, null) ?: return emptyMap()
        return try {
            val json = org.json.JSONObject(raw)
            buildMap {
                json.keys().forEach { appId ->
                    val entry = json.optJSONObject(appId) ?: return@forEach
                    val pack = entry.optString("pack")
                    val icon = entry.optString("icon")
                    when {
                        entry.length() == 0 -> put(appId, AppIconChoice.Original)
                        pack.isNotEmpty() && icon.isNotEmpty() ->
                            put(appId, AppIconChoice.FromPack(IconPackIcon(pack, icon)))
                    }
                }
            }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    override fun setAppIconChoices(choices: Map<String, AppIconChoice>) {
        val json = org.json.JSONObject()
        choices.forEach { (appId, choice) ->
            val entry = org.json.JSONObject()
            if (choice is AppIconChoice.FromPack) {
                entry.put("pack", choice.icon.packPackage)
                entry.put("icon", choice.icon.drawableName)
            }
            json.put(appId, entry)
        }
        prefs.edit { putString(KEY_APP_ICON_CHOICES, json.toString()) }
    }

    companion object {
        internal const val KEY_HANDWRITING_INIT_TOAST_SHOWN = "handwriting_init_toast_shown"
        internal const val KEY_HANDWRITING_MODEL_DOWNLOADED = "handwriting_model_downloaded"
        private const val KEY_SELECTED_MODE = "selected_mode"
        private const val KEY_HIDDEN_APPS = "hidden_apps"
        private const val KEY_GRID_SIZE = "grid_size"
        private const val KEY_CORNER_RADIUS = "corner_radius"
        private const val KEY_AUTO_OPEN_SINGLE_RESULT = "auto_open_single_result"
        private const val KEY_LOAD_ALL_APPS_ON_OPEN = "load_all_apps_on_open"
        internal const val KEY_SHORTCUT_SEARCH_ENABLED = "shortcut_search_enabled"
        internal const val KEY_SHORTCUT_SEARCH_AWAITS_ASSISTANT = "shortcut_search_awaits_assistant"
        private const val KEY_SHOW_HIDDEN_APPS_IN_SEARCH = "show_hidden_apps_in_search"
        private const val KEY_OPEN_FROM_APP_ICON = "open_from_app_icon"
        internal const val KEY_WELCOME_STAGE = "welcome_stage"
        internal const val KEY_WELCOME_STARTS = "welcome_starts"
        private const val KEY_ASSISTANT_PROMPT_DISABLED = "assistant_prompt_disabled"
        private const val KEY_HIDDEN_SHORTCUTS = "hidden_shortcuts"
        private const val KEY_SHORTCUT_SEARCH_ALIASES = "shortcut_search_aliases"
        private const val KEY_ENABLED_MODES = "enabled_modes"
        private const val KEY_APP_SORT_ORDER = "app_sort_order"
        private const val KEY_USAGE_SORT_AWAITS_ACCESS = "usage_sort_awaits_access"
        internal const val KEY_USAGE_STATS_PERMISSION_PROMPTED = "usage_stats_permission_prompted"
        private const val KEY_BACKGROUND_BLUR_ENABLED = "background_blur_enabled"
        private const val KEY_BLUR_LEVEL = "blur_level"
        private const val KEY_MAGIC_WORDS = "magic_words"
        private const val KEY_APP_SHORTCUTS = "app_shortcuts"
        private const val KEY_CUSTOM_GESTURES = "custom_gestures"
        internal const val KEY_APP_LANGUAGE = "app_language"
        internal const val KEY_CURRENCY_RATES_JSON = "currency_rates_json"
        internal const val KEY_CURRENCY_RATES_BASE = "currency_rates_base"
        internal const val KEY_CURRENCY_RATES_TIMESTAMP = "currency_rates_timestamp"
        private const val KEY_ENABLED_CONVERSION_CATEGORIES = "enabled_conversion_categories"
        private const val KEY_TIMEZONE_CATEGORY_MIGRATED = "timezone_category_migrated"
        private const val KEY_ICON_PACK = "icon_pack"
        private const val KEY_CORNER_RADIUS_BEFORE_ICON_PACK = "corner_radius_before_icon_pack"
        private const val KEY_APP_ICON_CHOICES = "app_icon_choices"
        private const val KEY_APP_CATEGORY_OVERRIDES = "app_category_overrides"
        private const val KEY_CATEGORY_NAMES = "category_names"
    }
}
