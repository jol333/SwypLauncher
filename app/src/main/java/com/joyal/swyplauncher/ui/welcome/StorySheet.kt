package com.joyal.swyplauncher.ui.welcome

import android.content.Context
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.joyal.swyplauncher.data.source.SpeechRecognitionResult
import com.joyal.swyplauncher.domain.model.CustomGesture
import com.joyal.swyplauncher.domain.model.InkStroke
import com.joyal.swyplauncher.domain.model.LauncherMode
import com.joyal.swyplauncher.domain.model.MagicWord
import com.joyal.swyplauncher.domain.repository.AppSortOrder
import com.joyal.swyplauncher.domain.repository.CurrencyRepository
import com.joyal.swyplauncher.domain.repository.IconPackRepository
import com.joyal.swyplauncher.domain.repository.LaunchTargetRepository
import com.joyal.swyplauncher.domain.repository.MLKitRepository
import com.joyal.swyplauncher.domain.repository.PreferencesRepository
import com.joyal.swyplauncher.domain.repository.ShortcutSearchRepository
import com.joyal.swyplauncher.domain.usecase.GetCachedInstalledAppsUseCase
import com.joyal.swyplauncher.domain.usecase.GetInstalledAppsUseCase
import com.joyal.swyplauncher.domain.usecase.GetSmartAppListUseCase
import com.joyal.swyplauncher.domain.usecase.LaunchAppUseCase
import com.joyal.swyplauncher.domain.usecase.ObserveAppChangesUseCase
import com.joyal.swyplauncher.domain.usecase.RecognizeHandwritingUseCase
import com.joyal.swyplauncher.domain.usecase.RecognizeSpeechUseCase
import com.joyal.swyplauncher.domain.usecase.RecordAppUsageUseCase
import com.joyal.swyplauncher.ui.AssistantScreen
import com.joyal.swyplauncher.ui.components.AppSelectionState
import com.joyal.swyplauncher.ui.components.ContextMenuStage
import com.joyal.swyplauncher.ui.components.LocalAppSelection
import com.joyal.swyplauncher.ui.components.rememberAppIconPicker
import com.joyal.swyplauncher.ui.theme.SwypLauncherTheme
import com.joyal.swyplauncher.ui.viewmodel.HandwritingViewModel
import com.joyal.swyplauncher.ui.viewmodel.KeyboardViewModel
import com.joyal.swyplauncher.ui.viewmodel.LauncherViewModel
import com.joyal.swyplauncher.ui.viewmodel.ModeViewModel
import com.joyal.swyplauncher.ui.viewmodel.VoiceViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * The assistant's own sheet ([AssistantScreen]) and its own ViewModels, fed by a script instead of
 * the recognizers. What it shows is really looked up and worked out; only the input is made up.
 */
internal class StorySheet(
    val modes: ModeViewModel,
    val keyboard: KeyboardViewModel,
    val handwriting: HandwritingViewModel,
    val voice: VoiceViewModel,
    val launcher: LauncherViewModel,
    val preferences: PreferencesRepository,
    val iconPacks: IconPackRepository,
    private val recognizer: ScriptedRecognizer
) : ViewModel() {
    val demo = SheetDemo()

    /** As new: the story can be played again, and the last time left its answers. */
    fun reset() {
        recognizer.speech.value = ""
        voice.stopListening()
        voice.clearTranscription()
        launcher.resetFilterVoice()
        keyboard.setSearchQuery("")
        launcher.resetFilterKeyboard()
        handwriting.clearStrokes()
        handwriting.recognitionDebounceMs = HandwritingViewModel.RECOGNITION_DEBOUNCE_MS
        launcher.resetFilterHandwriting()
        demo.showsSpokenAnswer = false
        demo.wantedApp = null
        demo.converterBounds = Rect.Zero
        demo.resultsBounds = Rect.Zero
    }

    /** What was said so far, in voice mode. */
    fun say(words: String) {
        recognizer.speech.value = words
    }

    /** Does [work] ahead of when its result is needed. */
    fun prepare(work: suspend () -> Unit) {
        viewModelScope.launch { work() }
    }

    /** Reads what was written; null keeps waiting for more. */
    fun readInkWith(read: suspend (List<InkStroke>) -> String?) {
        recognizer.read = read
    }
}

/** Builds [StorySheet]; everything it takes is what Hilt would hand to the ViewModels. */
internal class StorySheetFactory @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val realPreferences: PreferencesRepository,
    private val realRecognizer: MLKitRepository,
    private val currencyRepository: CurrencyRepository,
    private val iconPackRepository: IconPackRepository,
    private val shortcutSearchRepository: ShortcutSearchRepository,
    private val launchTargetRepository: LaunchTargetRepository,
    private val getInstalledApps: GetInstalledAppsUseCase,
    private val getCachedInstalledApps: GetCachedInstalledAppsUseCase,
    private val launchApp: LaunchAppUseCase,
    private val observeAppChanges: ObserveAppChangesUseCase,
    private val getSmartAppList: GetSmartAppListUseCase,
    private val recordAppUsage: RecordAppUsageUseCase
) {
    /**
     * The sheet's ViewModels are created in [owner] ahead of the sheet, which finds them there by
     * class and so never makes ones that listen, or that write to the user's preferences.
     */
    fun get(owner: ViewModelStoreOwner): StorySheet =
        ViewModelProvider(owner.viewModelStore, viewModelFactory { initializer { create(owner) } })[StorySheet::class]

    private fun create(owner: ViewModelStoreOwner): StorySheet {
        val preferences = StoryPreferences(realPreferences)
        val recognizer = ScriptedRecognizer()
        val models = ViewModelProvider(owner.viewModelStore, viewModelFactory {
            initializer { ModeViewModel(preferences) }
            initializer { KeyboardViewModel() }
            initializer { HandwritingViewModel(RecognizeHandwritingUseCase(recognizer), preferences, context) }
            initializer { VoiceViewModel(RecognizeSpeechUseCase(recognizer), context) }
            initializer {
                LauncherViewModel(
                    getInstalledApps, getCachedInstalledApps, launchApp, observeAppChanges, getSmartAppList,
                    recordAppUsage, preferences, currencyRepository, shortcutSearchRepository,
                    launchTargetRepository, context
                )
            }
        })
        return StorySheet(
            modes = models[ModeViewModel::class],
            keyboard = models[KeyboardViewModel::class],
            handwriting = models[HandwritingViewModel::class],
            voice = models[VoiceViewModel::class],
            launcher = models[LauncherViewModel::class],
            preferences = preferences,
            iconPacks = iconPackRepository,
            recognizer = recognizer
        )
    }

    /** Reads real handwriting, if its model is already on the phone; null if it isn't or takes too long. */
    suspend fun readHandwriting(strokes: List<InkStroke>): String? {
        if (!realPreferences.hasDownloadedHandwritingModel()) return null
        return withTimeoutOrNull(READ_TIMEOUT_MS) { realRecognizer.recognizeHandwriting(strokes).getOrNull() }
    }

    private companion object {
        const val READ_TIMEOUT_MS = 1_500L
    }
}

/** The user's preferences as the story needs them. Nothing the sheet changes meanwhile is kept. */
private class StoryPreferences(real: PreferencesRepository) : PreferencesRepository by real {
    private var mode = LauncherMode.HANDWRITING

    override fun getSelectedMode() = mode
    override fun setSelectedMode(mode: LauncherMode) {
        this.mode = mode
    }

    override fun getEnabledModes(): List<LauncherMode> = LauncherMode.entries
    override fun setEnabledModes(modes: List<LauncherMode>) = Unit

    // Nothing may cover the story: no toast, no prompt, and no app opened by a single result
    override fun hasShownHandwritingInitToast() = true
    override fun setHandwritingInitToastShown() = Unit
    override fun hasDownloadedHandwritingModel() = true
    override fun setHandwritingModelDownloaded(downloaded: Boolean) = Unit
    override fun hasPromptedForUsageStatsPermission() = true
    override fun setUsageStatsPermissionPrompted() = Unit
    override fun setAppSortOrder(order: AppSortOrder) = Unit
    override fun setUsageSortAwaitingAccess() = Unit
    override fun isAutoOpenSingleResultEnabled() = false

    // An empty sheet until there is an answer, so that the answer is all there is to look at
    override fun isLoadAllAppsOnOpenEnabled() = false
    override fun isBackgroundBlurEnabled() = false
    override fun isShortcutSearchEnabled() = false
    override fun getMagicWords(): List<MagicWord> = emptyList()
    override fun getCustomGestures(): List<CustomGesture> = emptyList()
    override fun getEnabledConversionCategories(): Set<String>? = null
}

/** Stands in for ML Kit: hears and reads what the story says it does. Nothing is recorded. */
internal class ScriptedRecognizer : MLKitRepository {
    val speech = MutableStateFlow("")
    var read: suspend (List<InkStroke>) -> String? = { null }

    override suspend fun initializeDigitalInkRecognizer() = Result.success(Unit)
    override suspend fun recognizeHandwriting(strokes: List<InkStroke>) = Result.success(read(strokes).orEmpty())
    override fun startSpeechRecognition(): Flow<SpeechRecognitionResult> = speech
        .filter { it.isNotEmpty() }
        .map<String, SpeechRecognitionResult> { SpeechRecognitionResult.PartialResult(it) }
        .onStart { emit(SpeechRecognitionResult.Ready) }

    override fun stopSpeechRecognition() = Unit
    override fun cleanup() = Unit
}

/**
 * Shows the sheet over the story while [visible]. It comes in by itself, as in the assistant, and
 * leaves the way it does there. Touches never reach it (the story covers it), nor do keys or TalkBack.
 */
@Composable
internal fun StorySheetHost(
    sheet: StorySheet, visible: Boolean, activity: AppCompatActivity, onThemeApplied: () -> Unit
) {
    var isComposed by remember { mutableStateOf(false) }
    val leaving = remember { Animatable(0f) }
    val motionScheme = remember { MotionScheme.expressive() }
    LaunchedEffect(visible) {
        if (visible) {
            leaving.snapTo(0f)
            isComposed = true
        } else if (isComposed) {
            leaving.animateTo(1f, motionScheme.slowSpatialSpec())
            isComposed = false
        }
    }
    if (!isComposed) return

    Box(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { true }
            .focusProperties { onEnter = { cancelFocusChange() } }
            .focusGroup()
            .clearAndSetSemantics { }
            // A little over the sheet's own height
            .graphicsLayer { translationY = leaving.value.coerceAtLeast(0f) * size.height * 0.75f }
    ) {
        val appSelection = remember { AppSelectionState() }
        SwypLauncherTheme {
            // The theme sets the status bar for the assistant, which has the user's app behind it
            SideEffect(onThemeApplied)
            CompositionLocalProvider(
                LocalSheetDemo provides sheet.demo,
                LocalAppSelection provides appSelection
            ) {
                AssistantScreen(
                    onDismiss = { },
                    activity = activity,
                    preferencesRepository = sheet.preferences,
                    onNewTrigger = { _, _ -> },
                    iconPackRepository = sheet.iconPacks,
                    iconPicker = rememberAppIconPicker(sheet.iconPacks),
                    appSelection = appSelection,
                    menuStage = remember { ContextMenuStage() },
                    launcherViewModel = sheet.launcher,
                    modeViewModel = sheet.modes
                )
            }
        }
    }
}
