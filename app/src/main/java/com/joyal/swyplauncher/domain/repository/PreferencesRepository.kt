package com.joyal.swyplauncher.domain.repository

import com.joyal.swyplauncher.domain.model.AppIconChoice
import com.joyal.swyplauncher.domain.model.AppLanguage
import com.joyal.swyplauncher.domain.model.CustomGesture
import com.joyal.swyplauncher.domain.model.LauncherMode
import com.joyal.swyplauncher.domain.model.MagicWord

interface PreferencesRepository {
    fun hasShownHandwritingInitToast(): Boolean
    fun setHandwritingInitToastShown()
    
    fun hasDownloadedHandwritingModel(): Boolean
    fun setHandwritingModelDownloaded(downloaded: Boolean = true)
    
    fun getSelectedMode(): LauncherMode
    fun setSelectedMode(mode: LauncherMode)
    
    fun getHiddenApps(): Set<String>
    fun addHiddenApp(identifier: String)
    fun removeHiddenApp(identifier: String)
    // Bulk variants for multi-select: one read and one write however many apps change
    fun addHiddenApps(identifiers: Set<String>)
    fun removeHiddenApps(identifiers: Set<String>)

    // Categories the user assigned to apps (app identifier -> category name), shown instead of
    // the app's own category in "sort by category". Set from multi-select in the assistant.
    fun getAppCategoryOverrides(): Map<String, String>
    fun setAppCategoryOverrides(overrides: Map<String, String>)

    // New names for the apps' own categories (own name -> name shown). Kept apart from the above so
    // that apps installed later come under the new name too. Set by renaming a category in the list.
    fun getCategoryNames(): Map<String, String>
    fun setCategoryNames(names: Map<String, String>)

    fun getGridSize(): Int
    fun setGridSize(size: Int)
    
    fun getCornerRadius(): Float
    fun setCornerRadius(radius: Float)
    
    fun isAutoOpenSingleResultEnabled(): Boolean
    fun setAutoOpenSingleResult(enabled: Boolean)

    // When true (default), the full app list is shown as soon as the assistant opens.
    // When false, only suggested apps are shown until the user reveals the rest.
    fun isLoadAllAppsOnOpenEnabled(): Boolean
    fun setLoadAllAppsOnOpen(enabled: Boolean)

    // App shortcut search in assistant results (default off). Requires the assistant role;
    // automatically switched off when the role is revoked.
    fun isShortcutSearchEnabled(): Boolean
    fun setShortcutSearchEnabled(enabled: Boolean)
    // It was on in settings restored from a backup: comes back on once Swyp is the assistant here
    fun isShortcutSearchAwaitingAssistant(): Boolean

    // Include hidden apps (and their app shortcuts) in search results (default off). Hidden apps
    // still stay out of the plain app list, Index mode and custom-gesture results.
    fun isShowHiddenAppsInSearchEnabled(): Boolean
    fun setShowHiddenAppsInSearch(enabled: Boolean)

    // Tapping the app icon opens the assistant instead of settings (default off).
    fun isOpenFromAppIconEnabled(): Boolean
    fun setOpenFromAppIcon(enabled: Boolean)

    // How far the first-open welcome got, and how many times it was started (see WelcomeGate)
    fun getWelcomeStage(): WelcomeStage
    fun setWelcomeStage(stage: WelcomeStage)
    fun getWelcomeStarts(): Int
    fun setWelcomeStarts(count: Int)

    // The user chose "Don't ask again" on the "Set as default assistant" sheet in settings.
    fun isAssistantPromptDisabled(): Boolean
    fun setAssistantPromptDisabled()

    // Individually hidden app-shortcut search results, keyed by "packageName/shortcutId".
    fun getHiddenShortcuts(): Set<String>
    fun addHiddenShortcut(identifier: String)
    fun removeHiddenShortcut(identifier: String)

    fun getEnabledModes(): List<LauncherMode>
    fun setEnabledModes(modes: List<LauncherMode>)
    
    fun getAppSortOrder(): AppSortOrder
    fun setAppSortOrder(order: AppSortOrder)

    // "Usage" was picked without usage access: it takes over once access is there. Picking any
    // order ends the wait. Read the order through UsageStatsHelper.resolveSortOrder.
    fun isUsageSortAwaitingAccess(): Boolean
    fun setUsageSortAwaitingAccess()
    
    fun hasPromptedForUsageStatsPermission(): Boolean
    fun setUsageStatsPermissionPrompted()
    
    fun isBackgroundBlurEnabled(): Boolean
    fun setBackgroundBlurEnabled(enabled: Boolean)
    
    fun getBlurLevel(): Int
    fun setBlurLevel(level: Int)
    
    // Words that show the apps, links, settings screens… chosen for them, in the order made
    fun getMagicWords(): List<MagicWord>
    fun setMagicWords(words: List<MagicWord>)

    fun getCustomGestures(): List<CustomGesture>
    fun setCustomGestures(gestures: List<CustomGesture>)

    fun getAppLanguage(): AppLanguage
    fun setAppLanguage(language: AppLanguage)

    // Conversion categories: which categories are enabled in assistant search results.
    // Returns null on first launch (meaning all enabled); otherwise the persisted set.
    fun getEnabledConversionCategories(): Set<String>?
    fun setEnabledConversionCategories(categories: Set<String>)

    // Icon pack applied to every app (its package name), or null for the apps' own icons.
    fun getIconPack(): String?
    fun setIconPack(packageName: String?)

    // The corner radius from before an icon pack was applied (which sets it to 0), to bring back
    // when the apps' own icons are; null when there is none to bring back.
    fun getCornerRadiusBeforeIconPack(): Float?
    fun setCornerRadiusBeforeIconPack(radius: Float?)

    // Icons picked for individual apps from the long-press menu, keyed by app identifier.
    // Read and written through IconPackRepository, which caches the parsed map.
    fun getAppIconChoices(): Map<String, AppIconChoice>
    fun setAppIconChoices(choices: Map<String, AppIconChoice>)

    // Currency rates cache (base currency + rates JSON + fetched timestamp)
    fun getCurrencyRatesJson(): String?
    fun getCurrencyRatesBase(): String?
    fun getCurrencyRatesTimestamp(): Long
    fun setCurrencyRates(base: String, json: String, timestamp: Long)
}

/** The first-open welcome: a story, then "Select ways to open". */
enum class WelcomeStage {
    NEW, STORY_SEEN, DONE
}

enum class AppSortOrder {
    NAME, USAGE, CATEGORY, INSTALL_DATE
}
