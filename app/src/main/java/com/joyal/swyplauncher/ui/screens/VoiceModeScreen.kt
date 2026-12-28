package com.joyal.swyplauncher.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.joyal.swyplauncher.domain.model.LauncherMode
import com.joyal.swyplauncher.domain.model.RecognitionResult
import com.joyal.swyplauncher.ui.components.LocalAppSelection
import com.joyal.swyplauncher.ui.components.ShowAllAppsClearance
import com.joyal.swyplauncher.ui.components.animateInputAreaExpansion
import com.joyal.swyplauncher.ui.components.expandAndCenter
import com.joyal.swyplauncher.ui.viewmodel.LauncherViewModel
import com.joyal.swyplauncher.ui.viewmodel.VoiceViewModel
import com.joyal.swyplauncher.ui.welcome.LocalSheetDemo
import com.joyal.swyplauncher.util.safeStartActivity
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun VoiceModeScreen(
    onDismiss: () -> Unit,
    launcherViewModel: LauncherViewModel,
    voiceViewModel: VoiceViewModel = hiltViewModel(),
    isActive: Boolean = true,
    onAddShortcut: ((String) -> Unit)? = null
) {
    val voiceState by voiceViewModel.uiState.collectAsState()
    val launcherState by launcherViewModel.uiState.collectAsState()
    val gridSize by launcherViewModel.gridSize.collectAsState()
    val cornerRadius by launcherViewModel.cornerRadius.collectAsState()
    val sortOrder by launcherViewModel.appSortOrder.collectAsState()
    val autoOpenSingleResult by launcherViewModel.autoOpenSingleResult.collectAsState()
    val loadAllAppsOnOpen by launcherViewModel.loadAllAppsOnOpen.collectAsState()
    val allAppsRevealed by launcherViewModel.allAppsRevealed.collectAsState()
    // While picking apps, speech that narrows to one app must not launch it. Read through
    // rememberUpdatedState, not as an effect key: leaving selection must not re-run the effect
    val selectionActive by rememberUpdatedState(LocalAppSelection.current?.isActive == true)
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    // Track menu state outside of LazyGrid items to prevent state loss
    var selectedAppIndex by remember { mutableIntStateOf(-1) }

    // Grid state for scrolling
    val voiceGridState = rememberLazyGridState()

    // The welcome story acts voice mode out: nothing is recorded, so there is nothing to ask for
    val isDemo = LocalSheetDemo.current != null

    // Permission state
    var hasPermission by remember {
        mutableStateOf(
            isDemo || context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }
    var permanentlyDenied by remember { mutableStateOf(false) }
    var autoLaunched by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasPermission = isGranted
        permanentlyDenied = !isGranted && activity?.let {
            !ActivityCompat.shouldShowRequestPermissionRationale(
                it,
                Manifest.permission.RECORD_AUDIO
            )
        } ?: false

        if (isGranted) {
            voiceViewModel.startListening()
        }
    }

    fun refreshPermission() {
        val granted = isDemo || context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        hasPermission = granted
        if (granted) permanentlyDenied = false
    }

    // Clean up spoken text (remove "open/launch/start/run", trailing "app", punctuation)
    fun cleanupSpokenText(input: String): String {
        return input.trim()
            .let { s ->
                listOf("open ", "launch ", "start ", "run ").fold(s) { acc, prefix ->
                    if (acc.startsWith(
                            prefix,
                            ignoreCase = true
                        )
                    ) acc.substring(prefix.length) else acc
                }
            }
            .replace(Regex("\\bapp\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("[\\p{Punct}]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    // Normalize strings for exact match compare (case-insensitive, ignore spaces/punct)
    fun normalizeForMatch(s: String): String {
        return s.trim().lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{Nd}]"), "")
    }

    // Initial permission check and start - only when active
    LaunchedEffect(isActive) {
        refreshPermission()
        if (isActive) {
            if (hasPermission) {
                voiceViewModel.startListening()
            } else if (!permissionRequestedOnce) {
                permissionRequestedOnce = true
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        } else {
            // Stop listening when not active
            voiceViewModel.stopListening()
        }
    }

    // Re-check permission when resuming (e.g., returning from Settings)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val before = hasPermission
                refreshPermission()
                if (!before && hasPermission) {
                    voiceViewModel.startListening()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Reset autoLaunch guard when listening restarts
    LaunchedEffect(voiceState.isListening) {
        if (voiceState.isListening) autoLaunched = false
    }

    // Filter apps based on live transcription with debounce to reduce excessive filtering
    LaunchedEffect(voiceState.transcription) {
        if (voiceState.transcription.isNotEmpty()) {
            kotlinx.coroutines.delay(300) // Debounce by 300ms
            val searchQuery = cleanupSpokenText(voiceState.transcription)
            launcherViewModel.filterAppsVoice(searchQuery)
        } else {
            launcherViewModel.resetFilterVoice()
        }
    }

    // Ensure final result also drives filtering (in case it differs from interim transcription)
    LaunchedEffect(voiceState.recognitionResult) {
        if (voiceState.recognitionResult is RecognitionResult.Success) {
            val text = (voiceState.recognitionResult as RecognitionResult.Success).text
            if (text.isNotEmpty()) {
                launcherViewModel.filterAppsVoice(cleanupSpokenText(text))
            }
        }
    }

    val launchScope = rememberCoroutineScope()

    // Auto-launch when the spoken text narrows to a single result (app or shortcut).
    // An exact name match always launches; a partial match launches too when the
    // auto-open-single-result preference is on (after a short grace period so ongoing
    // speech can supersede it — any transcription update restarts this effect).
    // Triggers on filtered list changes, transcription updates, or final recognition result
    LaunchedEffect(
        launcherState.voiceFilteredApps,
        launcherState.voiceShortcutResults,
        launcherState.voiceTargets,
        voiceState.transcription,
        voiceState.recognitionResult,
        autoOpenSingleResult
    ) {
        if (autoLaunched || selectionActive) return@LaunchedEffect

        val termFromResult = (voiceState.recognitionResult as? RecognitionResult.Success)
            ?.text
            ?.let { cleanupSpokenText(it) }
            ?.takeIf { it.isNotBlank() }

        val termFromTranscription = cleanupSpokenText(voiceState.transcription)
            .takeIf { it.isNotBlank() }

        val searchTerm = termFromResult ?: termFromTranscription ?: return@LaunchedEffect
        val filtered = launcherState.voiceFilteredApps
        val shortcuts = launcherState.voiceShortcutResults

        val targets = launcherState.voiceTargets

        // Only auto-launch when the total (apps + shortcuts + targets) is exactly one result
        if (filtered.size + shortcuts.size + targets.size != 1) return@LaunchedEffect

        // Null for a magic word's target: the word is what was said, not its name
        val resultLabel = filtered.firstOrNull()?.label ?: shortcuts.firstOrNull()?.label
        val isExactMatch = resultLabel != null &&
            normalizeForMatch(resultLabel) == normalizeForMatch(searchTerm)
        // Exact name match always launches; a partial match only when the setting is on
        // (with a short grace period so continued speech can supersede it)
        if (!isExactMatch) {
            if (!autoOpenSingleResult) return@LaunchedEffect
            kotlinx.coroutines.delay(500)
            if (selectionActive) return@LaunchedEffect // selection started during the delay
        }
        autoLaunched = true
        voiceViewModel.stopListening()
        when {
            filtered.size == 1 ->
                launcherViewModel.launchApp(filtered[0].packageName, filtered[0].activityName)
            shortcuts.size == 1 -> launcherViewModel.launchShortcut(shortcuts[0])
            else -> {
                // Not in this effect: having stopped listening restarts it, which would cancel this.
                // If it can't be opened, the sheet stays to show why.
                launchScope.launch { if (launcherViewModel.launchTarget(targets[0])) onDismiss() }
                return@LaunchedEffect
            }
        }
        onDismiss()
    }

    // Stop listening when screen is dismissed or becomes inactive
    DisposableEffect(isActive) {
        onDispose {
            if (!isActive) {
                voiceViewModel.stopListening()
            }
        }
    }

    // With the app list deferred and nothing said yet, the controls are all there is to show: they
    // sit in the middle of the space, and move up to their usual place when results come in
    val listDeferred = !loadAllAppsOnOpen && !allAppsRevealed
    val controlsOnly = listDeferred && voiceState.transcription.isEmpty()
    val expansion = animateInputAreaExpansion(controlsOnly)

    Box(modifier = Modifier.fillMaxSize()) {
        // Behind the controls, so a drag that starts anywhere around them still expands the sheet
        if (!loadAllAppsOnOpen) {
            AnimatedVisibility(visible = controlsOnly, enter = fadeIn(), exit = fadeOut()) {
                DeferredAppsPlaceholder(onReveal = { launcherViewModel.revealAllApps() })
            }
        }
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Listening state with wave animation and stop button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .expandAndCenter(expansion, ShowAllAppsClearance)
                    // The story's answer has to fit under it, on short screens as well
                    .padding(horizontal = 16.dp, vertical = if (isDemo) 2.dp else 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    when {
                        !hasPermission -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = stringResource(com.joyal.swyplauncher.R.string.mic_permission_required),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (permanentlyDenied) {
                                    Button(onClick = {
                                        val intent =
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data =
                                                    Uri.fromParts("package", context.packageName, null)
                                            }
                                        context.safeStartActivity(intent)
                                    }) {
                                        Text(stringResource(com.joyal.swyplauncher.R.string.open_settings))
                                    }
                                } else {
                                    Button(onClick = {
                                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }) {
                                        Text(stringResource(com.joyal.swyplauncher.R.string.enable_mic))
                                    }
                                }
                            }
                        }

                        voiceState.isListening -> {
                            VoiceWaveAnimation(modifier = Modifier.size(60.dp))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(com.joyal.swyplauncher.R.string.listening_status),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(onClick = { voiceViewModel.stopListening() }) {
                                Text(stringResource(com.joyal.swyplauncher.R.string.stop))
                            }
                        }

                        else -> {
                            // Show Start Listening button when not listening (error state, stopped, etc.)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (voiceState.recognitionResult is RecognitionResult.Error) {
                                    Text(
                                        text = (voiceState.recognitionResult as RecognitionResult.Error).message,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                Button(onClick = { voiceViewModel.startListening() }) {
                                    Text(stringResource(com.joyal.swyplauncher.R.string.start_listening))
                                }
                            }
                        }
                    }
                }
            }

            // Scroll to top when transcription is cleared - with delay for UI recomposition
            LaunchedEffect(voiceState.transcription) {
                if (voiceState.transcription.isEmpty()) {
                    kotlinx.coroutines.delay(100) // Give time for UI to recompose with full list
                    voiceGridState.scrollToItem(0)
                }
            }

            // The controls have the whole space while there is nothing to show below them
            if (controlsOnly) return@Column

            // "Recognized:" label and "Clear" button - similar to handwriting mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (voiceState.transcription.isNotEmpty()) {
                    Text(
                        text = "${stringResource(com.joyal.swyplauncher.R.string.recognized)} ${voiceState.transcription}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .weight(1f)
                    )
                    TextButton(
                        onClick = {
                            voiceViewModel.clearTranscription()
                            launcherViewModel.resetFilterVoice()
                            if (!voiceState.isListening) {
                                voiceViewModel.startListening()
                            }
                        }
                    ) {
                        Text(
                            text = stringResource(com.joyal.swyplauncher.R.string.clear_action),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Speech is filtered after a short debounce. Until then the "results" are still every app,
            // which must not flash up when the list is deferred.
            if (listDeferred && launcherState.voiceFilteredApps === launcherState.apps) return@Column

            // Apps grid
            Crossfade(
                targetState = launcherState.isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .then(
                        // Fades in while the controls move up
                        if (loadAllAppsOnOpen) Modifier
                        else Modifier.graphicsLayer { alpha = 1f - expansion.value }
                    )
            ) { loading ->
                if (loading) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    val appsToShow =
                        if (voiceState.transcription.isEmpty()) launcherState.apps else launcherState.voiceFilteredApps
                    SearchModeResults(
                        query = voiceState.transcription,
                        hideSearchQuery = cleanupSpokenText(voiceState.transcription),
                        calculatorResult = launcherState.voiceCalculatorResult,
                        currencyResult = launcherState.voiceCurrencyResult,
                        unitResult = launcherState.voiceUnitResult,
                        timeZoneResult = launcherState.voiceTimeZoneResult,
                        smartApps = launcherState.voiceSmartApps,
                        appsToShow = appsToShow,
                        hiddenApps = launcherState.hiddenApps,
                        searchableHiddenApps = launcherState.searchableHiddenApps,
                        sortOrder = sortOrder,
                        gridSize = gridSize,
                        cornerRadius = cornerRadius,
                        gridState = voiceGridState,
                        newlyInstalledAppPackage = launcherState.newlyInstalledAppPackage,
                        selectedAppIndex = selectedAppIndex,
                        onSetSelectedIndex = { selectedAppIndex = it },
                        launcherViewModel = launcherViewModel,
                        launcherMode = LauncherMode.VOICE,
                        currencyMode = LauncherViewModel.CurrencyMode.VOICE,
                        onAddShortcut = onAddShortcut,
                        onDismiss = onDismiss,
                        shortcutResults = launcherState.voiceShortcutResults,
                        targets = launcherState.voiceTargets
                    )
                }
            }
        }
    }
}

@Composable
fun VoiceWaveAnimation(
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave")
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    val primaryColor = MaterialTheme.colorScheme.primary

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2, size.height / 2)
        val radius = size.minDimension / 2

        drawCircle(
            color = primaryColor.copy(alpha = 0.3f),
            radius = radius * scale,
            center = center
        )
        drawCircle(
            color = primaryColor.copy(alpha = 0.5f),
            radius = radius * 0.7f * scale,
            center = center
        )
        drawCircle(
            color = primaryColor,
            radius = radius * 0.4f,
            center = center
        )
    }
}
