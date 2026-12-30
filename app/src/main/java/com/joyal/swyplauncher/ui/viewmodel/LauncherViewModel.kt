package com.joyal.swyplauncher.ui.viewmodel

import android.content.Context
import android.os.Trace
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.data.repository.AppUsageRepository
import com.joyal.swyplauncher.domain.model.AppInfo
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.LauncherMode
import com.joyal.swyplauncher.domain.model.MagicWord
import com.joyal.swyplauncher.domain.model.ShortcutIcon
import com.joyal.swyplauncher.domain.model.ShortcutSearchItem
import com.joyal.swyplauncher.domain.model.TriggerRef
import com.joyal.swyplauncher.domain.model.matching
import com.joyal.swyplauncher.domain.repository.AppRepository
import com.joyal.swyplauncher.domain.repository.AppSortOrder
import com.joyal.swyplauncher.domain.repository.CurrencyRepository
import com.joyal.swyplauncher.domain.repository.LaunchTargetRepository
import com.joyal.swyplauncher.domain.repository.PreferencesRepository
import com.joyal.swyplauncher.domain.repository.ShortcutSearchRepository
import com.joyal.swyplauncher.domain.usecase.GetSmartAppListUseCase
import com.joyal.swyplauncher.ui.model.TriggerTarget
import com.joyal.swyplauncher.ui.state.CurrencyResultState
import com.joyal.swyplauncher.ui.state.LauncherUiState
import com.joyal.swyplauncher.ui.state.ModeResults
import com.joyal.swyplauncher.ui.state.TargetIssue
import com.joyal.swyplauncher.ui.state.TimeZoneResultState
import com.joyal.swyplauncher.ui.state.UnitResultState
import com.joyal.swyplauncher.ui.util.sortApps
import com.joyal.swyplauncher.util.CalculatorUtil
import com.joyal.swyplauncher.util.CurrencyUtil
import com.joyal.swyplauncher.util.TimeZoneUtil
import com.joyal.swyplauncher.util.UnitData
import com.joyal.swyplauncher.util.UnitUtil
import com.joyal.swyplauncher.util.UsageStatsHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class LauncherViewModel @Inject constructor(
    private val appRepository: AppRepository,
    private val appUsageRepository: AppUsageRepository,
    private val getSmartAppListUseCase: GetSmartAppListUseCase,
    private val preferencesRepository: PreferencesRepository,
    private val currencyRepository: CurrencyRepository,
    private val shortcutSearchRepository: ShortcutSearchRepository,
    private val launchTargetRepository: LaunchTargetRepository,
    @param:ApplicationContext private val appContext: Context
) : ViewModel() {

    // Region for unit-conversion preferences (imperial vs metric, Indian numbering)
    private val unitRegion: UnitUtil.Region by lazy { UnitUtil.detectRegion(appContext) }

    // Auto-detected home time zone (no GPS) — the default side for time-zone conversion.
    private val homeTimeZone: TimeZoneUtil.Ref.ZoneRef by lazy { TimeZoneUtil.detectHome(appContext) }

    /** A mode's running search and currency conversion. Main thread. */
    private class ModeJobs {
        var filter: Job? = null
        var currency: Job? = null

        fun cancel() {
            filter?.cancel()
            currency?.cancel()
        }
    }

    private val modeJobs = LauncherMode.entries.associateWith { ModeJobs() }

    private val _uiState = MutableStateFlow(LauncherUiState())
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    private inline fun updateResults(mode: LauncherMode, change: (ModeResults) -> ModeResults) =
        _uiState.update { it.withResults(mode, change) }

    private val _gridSize = MutableStateFlow(preferencesRepository.getGridSize())
    val gridSize: StateFlow<Int> = _gridSize.asStateFlow()

    private val _cornerRadius = MutableStateFlow(preferencesRepository.getCornerRadius())
    val cornerRadius: StateFlow<Float> = _cornerRadius.asStateFlow()

    private val _autoOpenSingleResult = MutableStateFlow(preferencesRepository.isAutoOpenSingleResultEnabled())
    val autoOpenSingleResult: StateFlow<Boolean> = _autoOpenSingleResult.asStateFlow()

    // User preference: load the entire app list as soon as the assistant opens (default true).
    private val _loadAllAppsOnOpen = MutableStateFlow(preferencesRepository.isLoadAllAppsOnOpenEnabled())
    val loadAllAppsOnOpen: StateFlow<Boolean> = _loadAllAppsOnOpen.asStateFlow()

    // Transient, per-assistant-session flag. Becomes true once the user reveals the full app
    // list (via the "Show all apps" button or by expanding the sheet). Only meaningful when
    // [loadAllAppsOnOpen] is false. Resets on each open since the activity/ViewModel is recreated.
    private val _allAppsRevealed = MutableStateFlow(false)
    val allAppsRevealed: StateFlow<Boolean> = _allAppsRevealed.asStateFlow()

    fun revealAllApps() {
        if (!_allAppsRevealed.value) _allAppsRevealed.value = true
    }

    private val _appSortOrder = MutableStateFlow(preferencesRepository.getAppSortOrder())
    val appSortOrder: StateFlow<AppSortOrder> = _appSortOrder.asStateFlow()

    private var loadJob: Job? = null
    private var cachedUsageMap: Map<String, Int> = emptyMap()

    // Active per-mode filters, re-applied whenever a background app refresh lands so a refresh
    // that completes mid-search never replaces the user's results with the full app list.
    // Written on the main thread only (all filter entry points run there). Held as one immutable
    // value so a refresh can read a consistent snapshot from whichever thread it applies on.
    private data class ActiveFilters(
        val queries: Map<LauncherMode, String> = emptyMap(),
        val gestureId: String? = null,
        val indexLetter: Char? = null
    ) {
        fun query(mode: LauncherMode): String = queries[mode].orEmpty()

        fun withQuery(mode: LauncherMode, query: String) = copy(
            queries = queries + (mode to query),
            gestureId = if (mode == LauncherMode.HANDWRITING) null else gestureId
        )
    }

    @Volatile
    private var activeFilters = ActiveFilters()

    private data class AppLoadResult(
        val apps: List<AppInfo>,
        // Hidden apps that text searches also match; empty unless the preference is on
        val searchableHiddenApps: List<AppInfo>,
        val smartApps: List<AppInfo>,
        val newlyInstalledPackage: String?,
        val usageMap: Map<String, Int>
    )

    init {
        loadApps()
        observeAppChanges()
        prewarmShortcutSearch()
    }

    // Builds the shortcut index off the critical path so neither assistant opening nor the
    // first search keystroke pays for it. Skipped entirely while the preference is off.
    private fun prewarmShortcutSearch() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { shortcutSearchRepository.prewarm() }
        }
    }
    
    /** Without usage access, "Usage" is only remembered: the order stays until access is granted. */
    fun setAppSortOrder(order: AppSortOrder) {
        if (order == AppSortOrder.USAGE &&
            !appUsageRepository.hasUsageStatsPermission()
        ) {
            preferencesRepository.setUsageSortAwaitingAccess()
            return
        }
        preferencesRepository.setAppSortOrder(order)
        _appSortOrder.value = order
        loadApps() // Reload to apply new sort order
    }

    private fun loadApps() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            // In a fresh process the in-memory cache is empty; fall back to the list persisted
            // by the previous scan so apps show immediately while the real scan runs below.
            val cachedApps = appRepository.getCachedInstalledApps().ifEmpty {
                appRepository.restoreCachedApps()
            }
            val hasCached = cachedApps.isNotEmpty()
            // Rank the cached list with the last known usage map (this ViewModel's, else the
            // repository's from an earlier session) instead of waiting for a fresh query.
            val cachedUsage = cachedUsageMap.takeIf { it.isNotEmpty() }
                ?: appUsageRepository.peekUsageMap()

            if (hasCached) {
                val cachedDispatcher = if (cachedUsage != null) Dispatchers.Default else Dispatchers.IO
                val cachedResult = withContext(cachedDispatcher) {
                    val result = buildAppLoadResult(cachedApps, cachedUsage)
                    // Published from this thread rather than after hopping back to main: when
                    // the assistant is opening, the main thread is busy until its first frame is
                    // drawn, and the apps should be in that frame instead of popping in after it.
                    applyAppLoadResult(result, isLoading = false)
                    result
                }
                cachedUsageMap = cachedResult.usageMap
            } else {
                _uiState.update { it.copy(isLoading = true, error = null) }
            }

            try {
                val freshResult = withContext(Dispatchers.IO) {
                    val allApps = appRepository.getInstalledApps()
                    buildAppLoadResult(allApps, usageMapOverride = null)
                }
                cachedUsageMap = freshResult.usageMap
                applyAppLoadResult(freshResult, isLoading = false)
            } catch (e: CancellationException) {
                // Ignore cancellation when a newer load supersedes this one
                return@launch
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = e.message ?: appContext.getString(R.string.error_failed_to_load_apps)
                    )
                }
            }
        }
    }

    private suspend fun buildAppLoadResult(
        allApps: List<AppInfo>,
        usageMapOverride: Map<String, Int>? = null
    ): AppLoadResult {
        val hiddenApps = preferencesRepository.getHiddenApps()
        // Categories the user assigned or renamed replace the apps' own; nothing to do (no copies)
        // without any
        val categoryOverrides = preferencesRepository.getAppCategoryOverrides()
        val categoryNames = preferencesRepository.getCategoryNames()
        val categorizedApps = if (categoryOverrides.isEmpty() && categoryNames.isEmpty()) allApps else allApps.map { app ->
            val category = categoryOverrides[app.getIdentifier()] ?: categoryNames[app.category]
            if (category == null || category == app.category) app else app.copy(category = category)
        }
        val (hiddenList, filteredApps) = categorizedApps.partition { it.getIdentifier() in hiddenApps }

        val usageMap = usageMapOverride ?: appUsageRepository.getUsageMap()
        // Usage access may have been granted or revoked since the order was picked
        val sortOrder = UsageStatsHelper
            .resolveSortOrder(appContext, preferencesRepository)
        _appSortOrder.value = sortOrder
        val apps = sortApps(filteredApps, sortOrder, usageMap)
        val searchableHiddenApps =
            if (hiddenList.isEmpty() || !preferencesRepository.isShowHiddenAppsInSearchEnabled()) emptyList()
            else sortApps(hiddenList, sortOrder, usageMap)

        val gridSize = preferencesRepository.getGridSize()
        val smart = getSmartAppListUseCase(apps, gridSize, usageMap)
        val newlyInstalled = getNewlyInstalledPackage(smart)

        return AppLoadResult(
            apps = apps,
            searchableHiddenApps = searchableHiddenApps,
            smartApps = smart,
            newlyInstalledPackage = newlyInstalled,
            usageMap = usageMap
        )
    }

    private suspend fun applyAppLoadResult(result: AppLoadResult, isLoading: Boolean) {
        // Pre-compute available letters for Index mode performance
        val letters = result.apps.map { it.firstLetter }.distinct().sorted()

        // Snapshot the active filters before recomputing on Default.
        val filters = activeFilters
        // Searches and gesture matches also include hidden apps when that preference is on
        val searchPool = searchPool(result.apps, result.searchableHiddenApps)

        // The shortcuts of the active queries too, so a refresh commits apps and shortcuts
        // together. Otherwise a refresh landing mid-search could publish a single filtered app
        // while the shortcut list is momentarily empty, tripping auto-open. Off the main thread;
        // each search is a cheap in-memory scan once the index is warm.
        val refreshed = withContext(Dispatchers.Default) {
            // Null when no gesture is active, or the active one has nothing visible to show (then
            // the handwriting mode falls back to its recognized text, like a fresh gesture match)
            val gesture = filters.gestureId?.let { gestureResults(searchPool, it) }
            SEARCH_MODES.associateWith { mode ->
                searchAfterRefresh(
                    mode, filters.query(mode), gesture.takeIf { mode == LauncherMode.HANDWRITING }, result, searchPool
                )
            } + (LauncherMode.INDEX to appsAfterRefresh(
                result, filters.indexLetter?.let { letter -> result.apps.filter { it.firstLetter == letter } }
            ))
        }

        // May run off the main thread (cached pass), where a superseded load isn't stopped by a
        // dispatch back to main, so check before publishing.
        currentCoroutineContext().ensureActive()
        _uiState.update { state ->
            refreshed.entries.fold(state) { s, (mode, results) ->
                // A refresh leaves an open converter alone
                s.withResults(mode) {
                    results.copy(calculator = it.calculator, currency = it.currency, unit = it.unit, timeZone = it.timeZone)
                }
            }.copy(
                apps = result.apps,
                searchableHiddenApps = result.searchableHiddenApps,
                availableLetters = letters,
                newlyInstalledAppPackage = result.newlyInstalledPackage,
                isLoading = isLoading,
                error = null
            )
        }

        // A search that came in meanwhile went through the old list, and has just been replaced
        if (activeFilters != filters) withContext(Dispatchers.Main.immediate) { rerunFiltersChangedSince(filters) }
    }

    /** What [mode] shows after a refresh: its [query] (or [gesture]) again, or else every app. */
    private suspend fun searchAfterRefresh(
        mode: LauncherMode,
        query: String,
        gesture: GestureResults?,
        result: AppLoadResult,
        pool: List<AppInfo>
    ): ModeResults {
        if (gesture != null) {
            return appsAfterRefresh(result, gesture.apps)
                .copy(shortcuts = gesture.shortcuts, targets = gesture.targets, gestureMatched = true)
        }
        if (query.isBlank()) return appsAfterRefresh(result, null)
        val magicWord = magicWordFor(query)
        val shortcuts = searchShortcuts(query, mode)
        return appsAfterRefresh(result, searchApps(query, mode, magicWord, pool))
            .copy(shortcuts = shortcuts, targets = magicWordTargets(magicWord, pool, shortcuts))
    }

    /** The apps a mode shows after a refresh: every app when it has no active filter ([filtered] is null). */
    private suspend fun appsAfterRefresh(result: AppLoadResult, filtered: List<AppInfo>?): ModeResults = when {
        filtered == null -> ModeResults(result.apps, result.smartApps)
        filtered.isEmpty() -> ModeResults()
        else -> ModeResults(
            filtered, getSmartAppListUseCase(filtered, preferencesRepository.getGridSize(), result.usageMap)
        )
    }

    private fun rerunFiltersChangedSince(before: ActiveFilters) {
        val now = activeFilters
        for (mode in SEARCH_MODES) {
            val query = now.query(mode)
            val gestureId = now.gestureId.takeIf { mode == LauncherMode.HANDWRITING }
            val gestureBefore = before.gestureId.takeIf { mode == LauncherMode.HANDWRITING }
            when {
                query == before.query(mode) && gestureId == gestureBefore -> {}
                gestureId != null -> filterAppsByCustomGestureHandwriting(gestureId, query)
                query.isEmpty() -> resetFilter(mode)
                else -> filterApps(mode, query)
            }
        }
        if (now.indexLetter != before.indexLetter) {
            now.indexLetter?.let { filterAppsByFirstLetterIndex(it) } ?: resetFilter(LauncherMode.INDEX)
        }
    }

    private fun observeAppChanges() {
        viewModelScope.launch {
            appRepository.observeAppChanges().collect {
                // Reload apps when changes detected; the shortcut index is stale too
                shortcutSearchRepository.invalidate()
                loadApps()
            }
        }
    }

    /** Searches [mode] (not Index) for [query]: anywhere in a name, in handwriting only at its start. */
    fun filterApps(mode: LauncherMode, query: String) {
        activeFilters = activeFilters.withQuery(mode, query)
        val jobs = modeJobs.getValue(mode)
        jobs.cancel()
        // Runs parse + filter + smart-app compute on Default so keystrokes aren't blocked.
        val traceId = ++searchCount
        jobs.filter = viewModelScope.launch(Dispatchers.Default) {
            // Measured by InteractionBenchmarks. Async, because a search can move between threads
            Trace.beginAsyncSection(SEARCH_TRACE, traceId)
            try {
                runModeFilter(query, mode)
            } finally {
                Trace.endAsyncSection(SEARCH_TRACE, traceId)
            }
        }
    }

    // Tells overlapping searches apart in a trace. Main thread.
    private var searchCount = 0

    private suspend fun runModeFilter(query: String, mode: LauncherMode) {
        coroutineScope {
            val magicWord = magicWordFor(query)
            // A converter would take the place of what the user set the word up to show
            val parseResult = if (magicWord != null) ParseResult() else computeCalcOrCurrency(query)
            ensureActive()

            val state = _uiState.value
            val pool = searchPool(state.apps, state.searchableHiddenApps)
            val filtered = if (query.isBlank()) state.apps else searchApps(query, mode, magicWord, pool)
            val (smart, newlyInstalled) = computeSmartApps(filtered)
            val shortcuts = searchShortcuts(query, mode)
            val targets = magicWordTargets(magicWord, pool, shortcuts)

            ensureActive()

            _uiState.update { s ->
                s.withResults(mode) {
                    ModeResults(
                        filteredApps = filtered,
                        smartApps = smart,
                        shortcuts = shortcuts,
                        targets = targets,
                        calculator = parseResult.calc,
                        currency = parseResult.currency,
                        unit = parseResult.unit,
                        timeZone = parseResult.timeZone
                    )
                }.copy(newlyInstalledAppPackage = newlyInstalled)
            }

            // The jobs are only touched on Main, like at the other cancel sites
            parseResult.parsed?.let {
                withContext(Dispatchers.Main.immediate) {
                    launchCurrencyConversion(it, mode)
                }
            }
        }
    }

    private fun searchApps(
        query: String,
        mode: LauncherMode,
        magicWord: MagicWord?,
        pool: List<AppInfo>
    ): List<AppInfo> {
        val wordApps = magicWordAppIds(magicWord, pool)
        return pool.filter { app ->
            app.getIdentifier() in wordApps ||
                if (mode.matchesStartOnly) app.label.startsWith(query, ignoreCase = true)
                else app.label.contains(query, ignoreCase = true)
        }
    }

    /** In-memory match against the prewarmed index; empty when the feature is off. */
    private suspend fun searchShortcuts(query: String, mode: LauncherMode): List<ShortcutSearchItem> =
        if (query.isBlank()) emptyList()
        else runCatching { shortcutSearchRepository.search(query, prefixMatch = mode.matchesStartOnly) }
            .getOrDefault(emptyList())

    private val LauncherMode.matchesStartOnly get() = this == LauncherMode.HANDWRITING

    private class ParseResult(
        val calc: String? = null,
        val currency: CurrencyResultState? = null,
        val parsed: CurrencyUtil.Parsed? = null,
        val unit: UnitResultState? = null,
        val timeZone: TimeZoneResultState? = null
    )

    // Enabled conversion categories — loaded once lazily from preferences.
    // null means "all enabled" (first launch / no preference saved yet).
    private val enabledConversionCategories: Set<String>? by lazy {
        preferencesRepository.getEnabledConversionCategories()
    }

    private fun isCategoryEnabled(key: String): Boolean {
        val enabled = enabledConversionCategories ?: return true // null = all enabled
        return key in enabled
    }

    // Detect calc vs currency vs time-zone vs unit.
    // Currency first ("$5+5"), then time-zone ("US time now"), then unit ("5 km"), then calc.
    // Time-zone precedes unit so "9 pm IST" isn't mis-read as picometers.
    private fun computeCalcOrCurrency(input: String): ParseResult {
        val parsed = CurrencyUtil.tryParse(input, currencyRepository.getNativeCurrencyCode())
        if (parsed != null && isCategoryEnabled("CURRENCY")) {
            val needsLoad = !currencyRepository.hasRatesInMemory()
            return ParseResult(
                currency = CurrencyResultState(
                    sourceAmount = parsed.amount,
                    targetAmount = null,
                    isLoading = needsLoad,
                    fromCode = parsed.from,
                    toCode = parsed.to
                ),
                parsed = parsed
            )
        }
        if (isCategoryEnabled("TIMEZONE")) {
            TimeZoneUtil.tryParse(input, homeTimeZone)?.let { p ->
                return ParseResult(timeZone = buildTimeZoneState(p))
            }
        }
        UnitUtil.tryParse(input, unitRegion)?.let { p ->
            if (isCategoryEnabled(p.category.name)) {
                return ParseResult(unit = buildUnitState(p))
            }
        }
        return ParseResult(calc = CalculatorUtil.evaluate(input))
    }

    private fun buildTimeZoneState(p: TimeZoneUtil.Parsed): TimeZoneResultState {
        val built = TimeZoneUtil.build(p.primary, p.secondary, p.epochMillis, p.formatPref)
        return TimeZoneResultState(
            epochMillis = p.epochMillis,
            primaryRef = p.primary,
            secondaryRef = p.secondary,
            formatPref = p.formatPref,
            primaryRows = built.primaryRows,
            secondaryRows = built.secondaryRows
        )
    }

    private fun activeTimeZone(mode: LauncherMode): TimeZoneResultState? =
        _uiState.value.results(mode).timeZone

    private fun commitTimeZone(state: TimeZoneResultState, mode: LauncherMode) {
        val built = TimeZoneUtil.build(state.primaryRef, state.secondaryRef, state.epochMillis, state.formatPref)
        val rebuilt = state.copy(primaryRows = built.primaryRows, secondaryRows = built.secondaryRows)
        updateResults(mode) { it.copy(timeZone = rebuilt) }
    }

    /**
     * User edited the clock on a row — anchor the new instant to that row's zone.
     * [pref] (non-null when the typed value signalled 24h or am/pm) switches the format
     * for every row, matching the main search box; null keeps the current format.
     */
    fun updateTimeZoneTime(
        zoneId: String,
        hour: Int,
        minute: Int,
        pref: TimeZoneUtil.FormatPref?,
        mode: LauncherMode
    ) {
        val active = activeTimeZone(mode) ?: return
        val newEpoch = TimeZoneUtil.applyEditedTime(zoneId, hour, minute, active.epochMillis)
        commitTimeZone(active.copy(epochMillis = newEpoch, formatPref = pref ?: active.formatPref), mode)
    }

    /** Swap which country/zone is primary (on top) and which is the target. */
    fun swapTimeZones(mode: LauncherMode) {
        val active = activeTimeZone(mode) ?: return
        commitTimeZone(active.copy(primaryRef = active.secondaryRef, secondaryRef = active.primaryRef), mode)
    }

    /** Change one side to a different country (from the dropdown). */
    fun changeTimeZoneCountry(isPrimary: Boolean, iso: String, mode: LauncherMode) {
        val active = activeTimeZone(mode) ?: return
        val ref = TimeZoneUtil.Ref.CountryRef(iso)
        var primary = if (isPrimary) ref else active.primaryRef
        var secondary = if (isPrimary) active.secondaryRef else ref
        // Don't let both sides become the same zone — push the untouched side to home/UTC.
        if (TimeZoneUtil.sameZones(primary, secondary)) {
            val alt: TimeZoneUtil.Ref =
                if (!TimeZoneUtil.sameZones(ref, homeTimeZone)) homeTimeZone
                else TimeZoneUtil.Ref.ZoneRef("Etc/UTC", null)
            if (isPrimary) secondary = alt else primary = alt
        }
        commitTimeZone(active.copy(primaryRef = primary, secondaryRef = secondary), mode)
    }

    // Build a complete unit-conversion state (synchronous — no network needed).
    private fun buildUnitState(p: UnitUtil.Parsed): UnitResultState {
        val target = UnitUtil.convert(p.amount, p.from, p.to)
        return UnitResultState(
            category = p.category,
            sourceAmount = p.amount,
            targetAmount = target,
            fromId = p.from,
            toId = p.to,
            sourceApprox = approxFor(p.amount, p.from),
            targetApprox = target?.let { approxFor(it, p.to) },
            error = if (target == null) convError(p.category) else null
        )
    }

    // "~9.46 trillion kilometers" style subtext, null when value is in a normal range.
    private fun approxFor(value: Double, unitId: String): String? {
        val spec = UnitData.byId(unitId)
        if (spec?.category == UnitData.Category.NUMERAL || spec?.category == UnitData.Category.SHOE_SIZE || spec?.category == UnitData.Category.DATA) {
            return null
        }
        val human = UnitUtil.humanReadable(appContext, value, unitRegion.indian) ?: return null
        val unitName = spec?.aliases?.getOrNull(1) ?: spec?.aliases?.firstOrNull() ?: spec?.symbol ?: return human
        return "$human $unitName"
    }

    // Failed-conversion message, tailored for shoe sizes (out-of-range / negative input)
    private fun convError(category: UnitData.Category): String =
        appContext.getString(
            if (category == UnitData.Category.SHOE_SIZE) R.string.unit_invalid_shoe_size
            else R.string.unit_cannot_convert
        )

    // Interactive unit edits (typing a value or changing a unit). Synchronous recompute.
    fun updateUnitConversion(amount: Double, fromId: String, toId: String, isSourceChanged: Boolean, mode: LauncherMode) {
        val active = _uiState.value.results(mode).unit ?: return

        val newState = if (isSourceChanged) {
            val converted = UnitUtil.convert(amount, fromId, toId)
            active.copy(
                sourceAmount = amount, targetAmount = converted, fromId = fromId, toId = toId,
                sourceApprox = approxFor(amount, fromId),
                targetApprox = converted?.let { approxFor(it, toId) },
                error = if (converted == null) convError(active.category) else null
            )
        } else {
            val converted = UnitUtil.convert(amount, toId, fromId)
            active.copy(
                sourceAmount = converted ?: active.sourceAmount, targetAmount = amount, fromId = fromId, toId = toId,
                sourceApprox = converted?.let { approxFor(it, fromId) },
                targetApprox = approxFor(amount, toId),
                error = if (converted == null) convError(active.category) else null
            )
        }
        updateResults(mode) { it.copy(unit = newState) }
    }

    fun updateCurrencyConversion(amount: Double, fromCode: String, toCode: String, isSourceChanged: Boolean, mode: LauncherMode) {
        val active = _uiState.value.results(mode).currency ?: return

        // Set immediate loading state if rates are not in memory, else we can compute immediately
        val needsLoad = !currencyRepository.hasRatesInMemory()
        
        val parsed = if (isSourceChanged) {
            CurrencyUtil.Parsed(amount, fromCode, toCode)
        } else {
            // Amount is the new target amount, so we treat it as the source for inverse conversion
            CurrencyUtil.Parsed(amount, toCode, fromCode)
        }
        
        val pendingState = CurrencyResultState(
            sourceAmount = if (isSourceChanged) amount else active.sourceAmount,
            targetAmount = if (!isSourceChanged) amount else active.targetAmount,
            isLoading = needsLoad,
            fromCode = fromCode,
            toCode = toCode
        )
        
        updateResults(mode) { it.copy(currency = pendingState) }
        
        launchCurrencyConversion(parsed, mode, isSourceChanged)
    }

    /**
     * Fetches rates (memory, disk or network) and commits the converted amount for [mode].
     * [isSourceChanged] is false when the user edited the target field: [parsed] then runs
     * target -> source and the result is mapped back onto the source side.
     */
    private fun launchCurrencyConversion(
        parsed: CurrencyUtil.Parsed,
        mode: LauncherMode,
        isSourceChanged: Boolean = true
    ) {
        val targetSourceAmount = parsed.amount
        val targetSourceCode = parsed.from
        val jobs = modeJobs.getValue(mode)
        jobs.currency?.cancel()
        jobs.currency = viewModelScope.launch(Dispatchers.Default) {
            val result = currencyRepository.getRates()

            val converted = (result as? CurrencyRepository.RatesResult.Success)?.let {
                CurrencyUtil.convert(parsed.amount, parsed.from, parsed.to, it.base, it.rates)
            }
            // Mapped back onto the source side when this was the inverse conversion
            val newState = CurrencyResultState(
                sourceAmount = if (isSourceChanged) parsed.amount else converted ?: 0.0,
                targetAmount = if (isSourceChanged) converted else parsed.amount,
                error = when {
                    result is CurrencyRepository.RatesResult.Error -> result.message
                    converted == null -> appContext.getString(R.string.currency_unsupported)
                    else -> null
                },
                fromCode = if (isSourceChanged) parsed.from else parsed.to,
                toCode = if (isSourceChanged) parsed.to else parsed.from
            )

            // Only commit if the user's current input still matches what was just converted
            _uiState.update { s ->
                val active = s.results(mode).currency
                val currentCheckingAmount = if (isSourceChanged) active?.sourceAmount else active?.targetAmount
                val currentCheckingCode = if (isSourceChanged) active?.fromCode else active?.toCode

                if (currentCheckingAmount != targetSourceAmount || currentCheckingCode != targetSourceCode) return@update s

                s.withResults(mode) { it.copy(currency = newState) }
            }
        }
    }

    /**
     * Handwriting mode filter by what the matched custom gesture [gestureId] opens. When none of it
     * can be shown (all of it is hidden, say), the ink is treated as plain handwriting and
     * [recognizedText] is searched instead.
     */
    fun filterAppsByCustomGestureHandwriting(gestureId: String, recognizedText: String) {
        val mode = LauncherMode.HANDWRITING
        activeFilters = activeFilters.withQuery(mode, recognizedText).copy(gestureId = gestureId)
        val jobs = modeJobs.getValue(mode)
        jobs.cancel()
        jobs.filter = viewModelScope.launch(Dispatchers.Default) {
            val state = _uiState.value
            val results = gestureResults(searchPool(state.apps, state.searchableHiddenApps), gestureId)
            if (results == null) {
                if (recognizedText.isNotBlank()) runModeFilter(recognizedText, mode) else showAllApps(mode)
                return@launch
            }
            val (smart, newlyInstalled) = computeSmartApps(results.apps)
            ensureActive()
            _uiState.update { s ->
                s.withResults(mode) {
                    ModeResults(results.apps, smart, results.shortcuts, results.targets, gestureMatched = true)
                }.copy(newlyInstalledAppPackage = newlyInstalled)
            }
        }
    }

    private class GestureResults(
        val apps: List<AppInfo>,
        val shortcuts: List<ShortcutSearchItem>,
        val targets: List<TriggerTarget>
    )

    /**
     * What a gesture shows: its apps (from [pool]), app shortcuts and everything else it opens.
     * Null when there is nothing to show, or the gesture has been deleted.
     */
    private suspend fun gestureResults(pool: List<AppInfo>, gestureId: String): GestureResults? {
        val gesture = preferencesRepository.getCustomGestures().find { it.id == gestureId } ?: return null
        val appIds = visibleAppIds(gesture.targets, pool)
        val apps = pool.filter { it.getIdentifier() in appIds }
        val shortcuts = resolveShortcuts(gesture.targets)
        val targets = otherTargets(
            gesture.targets, TriggerRef.Gesture(gestureId), hasOtherResults = apps.isNotEmpty() || shortcuts.isNotEmpty()
        )
        return if (apps.isEmpty() && shortcuts.isEmpty() && targets.isEmpty()) null
        else GestureResults(apps, shortcuts, targets)
    }

    /**
     * The app shortcuts among [targets] that can be shown. Empty when the feature is disabled or
     * the assistant role is missing (so a gesture made while shortcuts were enabled degrades
     * gracefully to the rest of what it opens).
     */
    private suspend fun resolveShortcuts(targets: List<LaunchTarget>): List<ShortcutSearchItem> {
        val ids = targets.filterIsInstance<LaunchTarget.Shortcut>().mapTo(HashSet()) { it.id }
        if (ids.isEmpty()) return emptyList()
        return runCatching { shortcutSearchRepository.getAllShortcuts(forResults = true) }
            .getOrDefault(emptyList())
            .filter { it.identifier() in ids }
    }

    private fun magicWordFor(query: String): MagicWord? =
        if (query.isBlank()) null else preferencesRepository.getMagicWords().matching(query)

    private fun magicWordAppIds(word: MagicWord?, pool: List<AppInfo>): Set<String> =
        if (word == null) emptySet() else visibleAppIds(word.targets, pool)

    /**
     * The apps of [pool] that [targets] name. When an update renamed an app's launcher activity,
     * the app is matched by its package (unless it is only missing because the user hid it).
     */
    private fun visibleAppIds(targets: List<LaunchTarget>, pool: List<AppInfo>): Set<String> {
        val appTargets = targets.filterIsInstance<LaunchTarget.App>()
        if (appTargets.isEmpty()) return emptySet()
        val hidden = preferencesRepository.getHiddenApps()
        return appTargets.mapNotNullTo(HashSet()) { target ->
            (pool.find { it.getIdentifier() == target.id }
                ?: pool.find { it.packageName == target.packageName }.takeIf { target.id !in hidden })
                ?.getIdentifier()
        }
    }

    private suspend fun magicWordTargets(
        word: MagicWord?,
        pool: List<AppInfo>,
        shortcutResults: List<ShortcutSearchItem>
    ): List<TriggerTarget> {
        if (word == null) return emptyList()
        val shortcutIds = word.targets.filterIsInstance<LaunchTarget.Shortcut>().mapTo(HashSet()) { it.id }
        return otherTargets(
            word.targets,
            TriggerRef.Word(word.word),
            hasOtherResults = visibleAppIds(word.targets, pool).isNotEmpty() ||
                shortcutResults.any { it.identifier() in shortcutIds }
        )
    }

    /**
     * What [targets] open besides apps and app shortcuts, which are normal results. An app or
     * shortcut that is gone only shows (to be fixed) when there would be nothing else: otherwise
     * it would keep getting in the way of the ones that work.
     */
    private suspend fun otherTargets(
        targets: List<LaunchTarget>,
        trigger: TriggerRef,
        hasOtherResults: Boolean
    ): List<TriggerTarget> {
        val (results, others) = targets.filter { it !is LaunchTarget.Unknown }
            .partition { it is LaunchTarget.App || it is LaunchTarget.Shortcut }
        val shown = if (others.isEmpty() && !hasOtherResults) {
            results.filter { launchTargetRepository.findProblem(it) != null }
        } else others
        return shown.map { TriggerTarget(it, trigger) }
    }

    /** Apps a search or gesture matches against: the visible apps, then any searchable hidden ones. */
    private fun searchPool(apps: List<AppInfo>, searchableHiddenApps: List<AppInfo>): List<AppInfo> =
        if (searchableHiddenApps.isEmpty()) apps else apps + searchableHiddenApps

    // Index mode filter by first letter
    fun filterAppsByFirstLetterIndex(letter: Char) {
        activeFilters = activeFilters.copy(indexLetter = letter.uppercaseChar())
        viewModelScope.launch(Dispatchers.Default) {
            val filtered = _uiState.value.apps.filter { it.firstLetter == letter.uppercaseChar() }
            val (smart, newlyInstalled) = computeSmartApps(filtered)
            _uiState.update { s ->
                s.withResults(LauncherMode.INDEX) { ModeResults(filtered, smart) }
                    .copy(newlyInstalledAppPackage = newlyInstalled)
            }
        }
    }

    /**
     * Precomputes the smart-app ordering for every first-letter bucket so single-mode Index
     * letter-paging can render each page (and slide smoothly between adjacent letters) without
     * recomputing on every swipe. A single usage-map lookup is shared across all letters.
     */
    suspend fun computeSmartAppsByLetter(): Map<Char, List<AppInfo>> = withContext(Dispatchers.Default) {
        val apps = _uiState.value.apps
        if (apps.isEmpty()) return@withContext emptyMap()
        val gridSize = preferencesRepository.getGridSize()
        val usageMap = appUsageRepository.getUsageMap()
        apps.groupBy { it.firstLetter }
            .mapValues { (_, letterApps) -> getSmartAppListUseCase(letterApps, gridSize, usageMap) }
    }

    /** Back to every app in [mode]. */
    fun resetFilter(mode: LauncherMode) {
        activeFilters = if (mode == LauncherMode.INDEX) activeFilters.copy(indexLetter = null)
        else activeFilters.withQuery(mode, "")
        modeJobs.getValue(mode).cancel()
        viewModelScope.launch(Dispatchers.Default) { showAllApps(mode) }
    }

    private suspend fun showAllApps(mode: LauncherMode) {
        val (smart, newlyInstalled) = computeSmartApps(_uiState.value.apps)
        _uiState.update { s ->
            s.withResults(mode) { ModeResults(s.apps, smart) }.copy(newlyInstalledAppPackage = newlyInstalled)
        }
    }

    // Helper: Compute smart apps and newly installed package
    private suspend fun computeSmartApps(apps: List<AppInfo>): Pair<List<AppInfo>, String?> {
        return if (apps.isEmpty()) {
            emptyList<AppInfo>() to null
        } else {
            withContext(Dispatchers.Default) {
                val gridSize = preferencesRepository.getGridSize()
                val smart = getSmartAppListUseCase(apps, gridSize)
                val newlyInstalled = getNewlyInstalledPackage(smart)
                smart to newlyInstalled
            }
        }
    }
    
    private suspend fun getNewlyInstalledPackage(smartApps: List<AppInfo>): String? {
        val now = System.currentTimeMillis()
        val twentyFourHoursAgo = now - (24 * 60 * 60 * 1000)
        return smartApps.firstOrNull()?.let { firstApp ->
            if (firstApp.installTime > twentyFourHoursAgo && 
                !appUsageRepository.hasBeenOpened(firstApp.getIdentifier())) {
                firstApp.getIdentifier()
            } else null
        }
    }

    fun launchApp(packageName: String, activityName: String? = null) {
        viewModelScope.launch {
            // Start the app first: recording usage is a disk write and must not delay the launch
            val result = appRepository.launchApp(packageName, activityName)

            // Record usage (with activity name for proper tracking). NonCancellable because the
            // sheet dismisses right after a launch, which clears this ViewModel mid-write.
            withContext(NonCancellable) {
                appUsageRepository.recordAppUsage(
                    if (activityName != null) "$packageName/$activityName" else packageName
                )
            }

            if (result.isFailure) {
                _uiState.update {
                    it.copy(error = result.exceptionOrNull()?.message ?: appContext.getString(R.string.error_failed_to_launch_app))
                }
            } else {
                // Refresh smart apps after successful launch for all modes
                val gridSize = preferencesRepository.getGridSize()
                val smartApps = getSmartAppListUseCase(_uiState.value.apps, gridSize)
                val newlyInstalledPackage = getNewlyInstalledPackage(smartApps)
                _uiState.update { state ->
                    LauncherMode.entries.fold(state) { s, mode -> s.withResults(mode) { it.copy(smartApps = smartApps) } }
                        .copy(newlyInstalledAppPackage = newlyInstalledPackage)
                }
            }
        }
    }

    /** Launches an app-shortcut search result and counts it as usage of the parent app. */
    fun launchShortcut(shortcut: ShortcutSearchItem) {
        viewModelScope.launch(Dispatchers.IO) {
            // Launch first; the usage record is a disk write (see launchApp)
            val launched = shortcutSearchRepository.launchShortcut(shortcut)
            withContext(NonCancellable) {
                appUsageRepository.recordAppUsage(shortcut.packageName)
            }
            if (!launched) {
                _uiState.update {
                    it.copy(error = appContext.getString(R.string.error_failed_to_launch_app))
                }
            }
        }
    }

    private var targetLaunch: Deferred<Boolean>? = null

    /**
     * Opens what a magic word or gesture shows. True once it has opened, and the sheet can go; if
     * it can't be opened the sheet has to stay, to show the [LauncherUiState.targetIssue]. Main thread.
     */
    suspend fun launchTarget(item: TriggerTarget): Boolean {
        // A second tap while the first is still being looked into (a file on a slow provider)
        if (targetLaunch?.isActive == true) return false
        val launch = viewModelScope.async {
            val problem = launchTargetRepository.launch(item.target)
            if (problem != null) _uiState.update { it.copy(targetIssue = TargetIssue(item, problem)) }
            problem == null
        }
        targetLaunch = launch
        return try {
            launch.await()
        } catch (e: CancellationException) {
            launch.cancel() // The search changed while a file was looked into: don't open it any more
            throw e
        }
    }

    fun dismissTargetIssue() {
        _uiState.update { it.copy(targetIssue = null) }
    }

    /** Takes [item] off its magic word or gesture, which goes too once it has nothing left to show. */
    fun removeTarget(item: TriggerTarget) {
        val key = item.target.key
        when (val trigger = item.trigger) {
            is TriggerRef.Word -> preferencesRepository.setMagicWords(
                preferencesRepository.getMagicWords().mapNotNull { word ->
                    if (word.word != trigger.word) word
                    else word.copy(targets = word.targets.filter { it.key != key }).takeIf { it.targets.isNotEmpty() }
                }
            )
            is TriggerRef.Gesture -> preferencesRepository.setCustomGestures(
                preferencesRepository.getCustomGestures().mapNotNull { gesture ->
                    if (gesture.id != trigger.id) gesture
                    else gesture.copy(targets = gesture.targets.filter { it.key != key }).takeIf { it.targets.isNotEmpty() }
                }
            )
        }
        loadApps()
    }

    /** Magic words or gestures were changed in their editor: re-runs an active search with them. */
    fun onTriggersChanged() {
        loadApps()
    }

    /** Icon for a shortcut search result (cached in the repository). Null while unavailable. */
    suspend fun loadShortcutIcon(shortcut: ShortcutSearchItem): ShortcutIcon? =
        runCatching { shortcutSearchRepository.getIcon(shortcut) }.getOrNull()

    /** Hides a single app shortcut from search results and drops it from the current lists. */
    fun hideShortcut(shortcut: ShortcutSearchItem) {
        preferencesRepository.addHiddenShortcut(shortcut.identifier())
        val id = shortcut.identifier()
        _uiState.update { state ->
            SEARCH_MODES.fold(state) { s, mode ->
                s.withResults(mode) { it.copy(shortcuts = it.shortcuts.filterNot { shortcut -> shortcut.identifier() == id }) }
            }
        }
    }

    fun hideApp(identifier: String) {
        hideApps(setOf(identifier))
    }

    fun unhideApp(identifier: String) {
        preferencesRepository.removeHiddenApp(identifier)
        loadApps()
    }

    // ---- Multi-select bulk actions ----------------------------------------------------------
    // Each writes its preference once, refreshes the lists through loadApps() (which re-applies
    // the active searches), and returns what it did with an undo that restores the previous value.
    // They return null when there's nothing to change. Main thread (preferences are in memory).

    /** What a bulk action did: a confirmation [message], and how to take it back. */
    class BulkActionResult(val message: String, val undo: () -> Unit)

    /** [ids] that are still installed apps: an app can be uninstalled while it is selected. */
    private fun installedAmong(ids: Set<String>): Set<String> {
        val state = _uiState.value
        val installed = HashSet<String>(state.apps.size + state.searchableHiddenApps.size)
        state.apps.forEach { installed.add(it.getIdentifier()) }
        state.searchableHiddenApps.forEach { installed.add(it.getIdentifier()) }
        return ids.filterTo(HashSet()) { it in installed }
    }

    private fun quantityString(id: Int, count: Int, vararg args: Any): String =
        appContext.resources.getQuantityString(id, count, count, *args)

    fun hideApps(ids: Set<String>): BulkActionResult? {
        val toHide = installedAmong(ids) - preferencesRepository.getHiddenApps()
        if (toHide.isEmpty()) return null
        preferencesRepository.addHiddenApps(toHide)
        loadApps()
        // Same pointer to where hidden apps live as hiding a single app shows
        _uiState.update { it.copy(showHideAppTooltip = true) }
        return BulkActionResult(quantityString(R.plurals.bulk_apps_hidden, toHide.size)) {
            preferencesRepository.removeHiddenApps(toHide)
            loadApps()
        }
    }

    fun unhideApps(ids: Set<String>): BulkActionResult? {
        val toUnhide = ids intersect preferencesRepository.getHiddenApps()
        if (toUnhide.isEmpty()) return null
        preferencesRepository.removeHiddenApps(toUnhide)
        loadApps()
        return BulkActionResult(quantityString(R.plurals.bulk_apps_unhidden, toUnhide.size)) {
            preferencesRepository.addHiddenApps(toUnhide)
            loadApps()
        }
    }

    /** Category names in use, in display order, for the "move to category" choices. */
    fun categoryNames(): List<String> {
        val state = _uiState.value
        return (state.apps.asSequence() + state.searchableHiddenApps.asSequence())
            .map { it.category }
            .distinct()
            .sortedWith(compareBy<String> { it == "Other" }.thenBy(String.CASE_INSENSITIVE_ORDER) { it })
            .toList()
    }

    /** Whether any of [ids] is in a category the user assigned (so it can be put back). */
    fun hasCategoryOverride(ids: Set<String>): Boolean {
        val overrides = preferencesRepository.getAppCategoryOverrides()
        return overrides.isNotEmpty() && ids.any { it in overrides }
    }

    /**
     * Puts [ids] in the category [name] (trimmed; an existing category's spelling wins over a
     * different case), or back in their own categories when [name] is null.
     */
    fun moveAppsToCategory(ids: Set<String>, name: String?): BulkActionResult? {
        val targets = installedAmong(ids)
        if (targets.isEmpty()) return null
        val category = name?.let { normalizeCategoryName(it) ?: return null }
        val before = preferencesRepository.getAppCategoryOverrides()
        val after = before.toMutableMap()
        if (category == null) {
            targets.forEach { after.remove(it) }
        } else {
            // An app moved to its own category needs no override (and then shows no "reset")
            val ownCategories = ownCategories(preferencesRepository.getCategoryNames())
            targets.forEach { id ->
                if (ownCategories[id] == category) after.remove(id) else after[id] = category
            }
        }
        if (after == before) return null
        preferencesRepository.setAppCategoryOverrides(after)
        loadApps()
        val message = if (category == null) {
            quantityString(R.plurals.bulk_category_reset, targets.size)
        } else {
            quantityString(R.plurals.bulk_moved_to_category, targets.size, category)
        }
        return BulkActionResult(message) {
            preferencesRepository.setAppCategoryOverrides(before)
            loadApps()
        }
    }

    /** The category each installed app is in without an override, under the name it goes by in [names]. */
    private fun ownCategories(names: Map<String, String>): Map<String, String> =
        appRepository.getCachedInstalledApps()
            .associateBy({ it.getIdentifier() }, { names[it.category] ?: it.category })

    /** A renamed category's new [name]; [merge] is there if it now shares it with one that had it before. */
    class CategoryRenameResult(val name: String, val merge: BulkActionResult?)

    /**
     * Gives [category] a new name. Taking the name of another category merges the two. Null when
     * [newName] is blank or changes nothing.
     */
    fun renameCategory(category: String, newName: String): CategoryRenameResult? {
        val name = normalizeCategoryName(newName, renaming = category) ?: return null
        if (name == category) return null
        val merges = name in categoryNames()
        val appCount = _uiState.value.apps.count { it.category == category }

        val overridesBefore = preferencesRepository.getAppCategoryOverrides()
        val namesBefore = preferencesRepository.getCategoryNames()
        val names = (appRepository.getCachedInstalledApps().map { it.category } + namesBefore.keys)
            .associateWith { own -> (namesBefore[own] ?: own).let { if (it == category) name else it } }
            .filter { (own, shown) -> own != shown }
        val ownCategories = ownCategories(names)
        val overrides = overridesBefore
            .mapValues { (_, assigned) -> if (assigned == category) name else assigned }
            .filter { (id, assigned) -> ownCategories[id] != assigned }
        preferencesRepository.setCategoryNames(names)
        preferencesRepository.setAppCategoryOverrides(overrides)
        loadApps()

        if (!merges) return CategoryRenameResult(name, merge = null)
        val message = quantityString(R.plurals.bulk_moved_to_category, appCount, name)
        return CategoryRenameResult(name, BulkActionResult(message) {
            preferencesRepository.setCategoryNames(namesBefore)
            preferencesRepository.setAppCategoryOverrides(overridesBefore)
            loadApps()
        })
    }

    /**
     * [raw] trimmed with inner runs of spaces collapsed, in an existing category's spelling (but
     * the one being renamed, [renaming], may just change its own).
     */
    private fun normalizeCategoryName(raw: String, renaming: String? = null): String? {
        val cleaned = raw.trim().replace(Regex("\\s+"), " ").take(MAX_CATEGORY_NAME_LENGTH).trim()
        if (cleaned.isEmpty()) return null
        return categoryNames().firstOrNull { it != renaming && it.equals(cleaned, ignoreCase = true) } ?: cleaned
    }

    /** Loads the currently-hidden apps into state so they can be un-hidden. */
    fun getHiddenApps() {
        viewModelScope.launch {
            val allApps = appRepository.getInstalledApps()
            val hiddenIds = preferencesRepository.getHiddenApps()
            _uiState.update { it.copy(hiddenApps = allApps.filter { app -> app.getIdentifier() in hiddenIds }) }
        }
    }

    /** Loads the currently-hidden app shortcuts into state so they can be un-hidden. */
    fun getHiddenShortcuts() {
        viewModelScope.launch {
            val hidden = shortcutSearchRepository.getHiddenShortcuts()
            _uiState.update { it.copy(hiddenShortcuts = hidden) }
        }
    }

    /**
     * Un-hides a single app shortcut, drops it from the hidden-shortcuts list, and re-runs the
     * active per-mode searches so it reappears in an already-open results page.
     */
    fun unhideShortcut(identifier: String) {
        preferencesRepository.removeHiddenShortcut(identifier)
        _uiState.update {
            it.copy(hiddenShortcuts = it.hiddenShortcuts.filterNot { s -> s.identifier() == identifier })
        }
        // loadApps() -> applyAppLoadResult re-runs the shortcut search against the now-updated
        // hidden set, so the just-unhidden shortcut is restored to the current results (mirrors
        // unhideApp, which already refreshes via loadApps()).
        loadApps()
    }
    
    fun shouldPromptForUsageStatsPermission(): Boolean {
        return !preferencesRepository.hasPromptedForUsageStatsPermission() &&
               !appUsageRepository.hasUsageStatsPermission()
    }
    
    fun markUsageStatsPermissionPrompted() {
        preferencesRepository.setUsageStatsPermissionPrompted()
    }
    
    fun openUsageStatsSettings() {
        appUsageRepository.openUsageAccessSettings()
    }
    
    fun dismissHideAppTooltip() {
        _uiState.update { it.copy(showHideAppTooltip = false) }
    }

    companion object {
        const val MAX_CATEGORY_NAME_LENGTH = 30
        private const val SEARCH_TRACE = "SwypSearch"

        // The modes that search by text; Index only narrows to a letter
        private val SEARCH_MODES = LauncherMode.entries - LauncherMode.INDEX
    }
}