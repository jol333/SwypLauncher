package com.joyal.swyplauncher.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.LauncherMode
import com.joyal.swyplauncher.ui.components.AnswerRoom
import com.joyal.swyplauncher.ui.components.LocalCategoryRename
import com.joyal.swyplauncher.ui.viewmodel.KeyboardViewModel
import com.joyal.swyplauncher.ui.viewmodel.LauncherViewModel
import com.joyal.swyplauncher.ui.welcome.LocalSheetDemo
import kotlinx.coroutines.delay

@Composable
fun KeyboardModeScreen(
    onDismiss: () -> Unit,
    launcherViewModel: LauncherViewModel,
    keyboardViewModel: KeyboardViewModel = hiltViewModel(),
    isActive: Boolean = true,
    isInitialMode: Boolean = false,
    isBlurEnabled: Boolean = false,
    answerRoom: AnswerRoom? = null,
    onAddShortcut: ((String) -> Unit)? = null
) {
    val launcherState by launcherViewModel.uiState.collectAsState()
    val keyboardState by keyboardViewModel.uiState.collectAsState()
    val loadAllAppsOnOpen by launcherViewModel.loadAllAppsOnOpen.collectAsState()
    val allAppsRevealed by launcherViewModel.allAppsRevealed.collectAsState()
    val searchQuery = keyboardState.searchQuery
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val gridState = rememberLazyGridState()
    val isDemo = LocalSheetDemo.current != null

    // Auto-focus and show keyboard when active
    LaunchedEffect(isActive) {
        if (isDemo) return@LaunchedEffect
        if (isActive) {
            // Add delay only when switching modes (not initial mode)
            if (!isInitialMode) {
                delay(800)
            }
            focusRequester.requestFocus()
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }

    // Filter apps based on search query with debounce
    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotEmpty()) {
            delay(200) // Debounce by 200ms for keyboard input
            launcherViewModel.filterApps(LauncherMode.KEYBOARD, searchQuery)
        } else {
            launcherViewModel.resetFilter(LauncherMode.KEYBOARD)
        }
    }

    // Kept until the search is cleared, so that the sheet doesn't go up and down while typing
    if (answerRoom != null) {
        LaunchedEffect(searchQuery.isEmpty()) { if (searchQuery.isEmpty()) answerRoom.clear() }
        DisposableEffect(answerRoom) { onDispose { answerRoom.clear() } }
    }

    ScrollToTopWhenCleared(isSearching = searchQuery.isNotEmpty(), gridState = gridState)
    AutoOpenSingleResult(
        launcherState.keyboard, isSearching = searchQuery.isNotEmpty(), launcherViewModel, onDismiss, searchQuery
    )

    // Dismiss keyboard when user starts scrolling (not when the list scrolls to a category being renamed)
    val categoryRename = LocalCategoryRename.current
    LaunchedEffect(gridState.isScrollInProgress) {
        if (gridState.isScrollInProgress && categoryRename?.isActive != true) {
            keyboardController?.hide()
        }
    }

    // Handle back button: clear search query if not empty, otherwise close bottom sheet
    BackHandler(enabled = searchQuery.isNotEmpty()) {
        keyboardViewModel.clearSearchQuery()
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Search input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { keyboardViewModel.setSearchQuery(it) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .border(
                    width = 0.5.dp,
                    color = Color(0xFF363636),
                    shape = MaterialTheme.shapes.extraLarge
                )
                .focusRequester(focusRequester),
            placeholder = { Text(stringResource(R.string.search_apps_hint)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = stringResource(R.string.search)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { keyboardViewModel.clearSearchQuery() }) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = stringResource(R.string.clear)
                        )
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = if (isBlurEnabled) Color(0x33111111) else Color(0xFF111111),
                unfocusedContainerColor = if (isBlurEnabled) Color(0x33111111) else Color(0xFF111111),
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = Color(0xFFFFFFFF),
                unfocusedTextColor = Color(0xFFFFFFFF),
                focusedPlaceholderColor = Color(0xFFFFFFFF).copy(alpha = 0.5f),
                unfocusedPlaceholderColor = Color(0xFFFFFFFF).copy(alpha = 0.5f)
            ),
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Search
            ),
            keyboardActions = KeyboardActions(
                onSearch = {
                    keyboardController?.hide()
                }
            )
        )

        // App results - show smart 4 apps initially, all on scroll
        Crossfade(
            targetState = launcherState.isLoading,
            modifier = Modifier
                .weight(1f)
                .onGloballyPositioned { answerRoom?.onResultsPlaced(it) }
        ) { loading ->
            if (loading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                SearchModeResults(
                    mode = LauncherMode.KEYBOARD,
                    query = searchQuery,
                    launcherState = launcherState,
                    gridState = gridState,
                    launcherViewModel = launcherViewModel,
                    onAddShortcut = onAddShortcut,
                    onDismiss = onDismiss,
                    appsToShow = if (searchQuery.isEmpty()) launcherState.apps else launcherState.keyboard.filteredApps,
                    loadAllAppsOnOpen = loadAllAppsOnOpen,
                    allAppsRevealed = allAppsRevealed,
                    onAnswerHeight = { answerRoom?.onAnswerMeasured(it) }
                )
            }
        }
    }
}
