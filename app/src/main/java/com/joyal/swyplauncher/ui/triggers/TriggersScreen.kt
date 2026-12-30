package com.joyal.swyplauncher.ui.triggers

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.ui.components.SwipeDismissContainer
import com.joyal.swyplauncher.ui.components.swipeDownToDismiss
import com.joyal.swyplauncher.ui.targets.LocalSheetPresence
import com.joyal.swyplauncher.ui.targets.SheetPresence
import com.joyal.swyplauncher.ui.theme.BentoColors

/** The system pickers. They stay registered on every page, so a result always finds its way back. */
class SystemPickers(val pickContact: () -> Unit, val pickFile: (previous: LaunchTarget.File?) -> Unit)

@Composable
private fun rememberSystemPickers(viewModel: TriggersViewModel): SystemPickers {
    val contacts = rememberLauncherForActivityResult(StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (uri != null) viewModel.onContactPicked(uri)
        else if (viewModel.sheet.value == null) viewModel.cancelReplacing()
    }
    val files = rememberLauncherForActivityResult(StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (uri != null) viewModel.onFilePicked(uri) else viewModel.cancelReplacing()
    }
    return remember(contacts, files) {
        SystemPickers(
            pickContact = {
                // Hands over the one number that is picked: needs no permission to read contacts
                val intent = Intent(Intent.ACTION_PICK).setType(Phone.CONTENT_TYPE)
                    // Android 17's picker, where there is one
                    .putExtra("android.intent.extra.USE_SYSTEM_CONTACTS_PICKER", true)
                try {
                    contacts.launch(intent)
                } catch (e: ActivityNotFoundException) {
                    // No contacts app: the number can still be typed
                    viewModel.openContactSheet("", "", null)
                }
            },
            pickFile = { previous ->
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .setType("*/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                if (previous != null) intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, previous.uri.toUri())
                try {
                    files.launch(intent)
                } catch (e: ActivityNotFoundException) {
                    viewModel.cancelReplacing()
                    viewModel.showMessage(R.string.file_picker_missing)
                }
            }
        )
    }
}

/**
 * The list with the editor over it, or just the editor ([isEditorOnly]). [onClose] is called once
 * everything has animated away.
 */
@Composable
fun TriggersScreen(
    viewModel: TriggersViewModel,
    kind: TriggerKind,
    isEditorOnly: Boolean,
    changeKey: String?,
    onClose: () -> Unit
) {
    val draft by viewModel.draft.collectAsState()
    val pickers = rememberSystemPickers(viewModel)
    var isLeaving by remember { mutableStateOf(false) }

    // Coming back, perhaps from fixing something
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    fun change(target: LaunchTarget) {
        viewModel.startReplacing(target)
        if (target is LaunchTarget.File) pickers.pickFile(target)
    }

    if (changeKey != null) {
        LaunchedEffect(Unit) {
            viewModel.draft.value?.targets?.find { it.key == changeKey }?.let(::change)
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (!isEditorOnly) {
            BackHandler(enabled = draft == null && !isLeaving) { isLeaving = true }
            // Covered by the editor: not for screen readers then
            Box(if (draft != null) Modifier.clearAndSetSemantics {} else Modifier) {
                SwipeDismissContainer(
                    onDismiss = onClose,
                    manualDismissTrigger = isLeaving
                ) {
                    TriggerListScreen(viewModel, kind, pickers, onBack = { isLeaving = true })
                }
            }
        }

        val editorVisible = remember { MutableTransitionState(false) }
        editorVisible.targetState = draft != null
        AnimatedVisibility(
            visibleState = editorVisible,
            enter = slideInVertically(tween(320)) { it / 6 } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(240)) { it / 6 } + fadeOut(tween(200))
        ) {
            // Keeps taps and swipes on its empty areas from reaching the list behind it
            Box(Modifier.fillMaxSize().pointerInput(Unit) {}) {
                EditorPages(viewModel, kind, pickers, isEditorOnly, ::change)
            }
        }
        // Closing already: back would only finish the activity and leave its task in Recents
        BackHandler(enabled = isEditorOnly && draft == null) {}
        if (isEditorOnly && draft == null) {
            LaunchedEffect(editorVisible.isIdle, editorVisible.currentState) {
                if (editorVisible.isIdle && !editorVisible.currentState) onClose()
            }
        }
    }
}

@Composable
private fun EditorPages(
    viewModel: TriggersViewModel,
    kind: TriggerKind,
    pickers: SystemPickers,
    isEditorOnly: Boolean,
    onChange: (LaunchTarget) -> Unit
) {
    // Stays on screen while the editor animates away, when there is no draft any more
    val current by viewModel.draft.collectAsState()
    var draft by remember { mutableStateOf(current) }
    current?.let { draft = it }
    val shown = draft ?: return

    val page by viewModel.page.collectAsState()
    var askToDiscard by rememberSaveable { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current

    fun leave() {
        if (viewModel.hasChanges()) askToDiscard = true else viewModel.closeEditor()
    }

    fun save(onTaken: OnTaken) {
        viewModel.save(onTaken)
    }

    BackHandler(enabled = current != null) {
        if (page == EditorPage.EDITOR) leave() else viewModel.back()
    }

    val sheet by viewModel.sheet.collectAsState()
    // Stays after it is closed, until it has slid away
    var shownSheet by remember { mutableStateOf(sheet) }
    sheet?.let { shownSheet = it }
    CompositionLocalProvider(LocalIsPageCovered provides (shownSheet != null)) {
        AnimatedContent(
            targetState = page,
            // The window is see-through, and both pages are for a moment
            modifier = Modifier
                .swipeDownToDismiss(
                    enabled = page == EditorPage.EDITOR && current != null,
                    onDismissRequest = {
                        // Not lost with a swipe: asks first, as the close button does
                        if (viewModel.hasChanges()) askToDiscard = true else keyboard?.hide()
                        !askToDiscard
                    },
                    onDismiss = viewModel::closeEditor
                )
                .background(BentoColors.BackgroundDark),
            transitionSpec = {
                val forward = targetState > initialState
                (slideInVertically(tween(300)) { if (forward) it / 8 else 0 } + fadeIn(tween(220)))
                    .togetherWith(slideOutVertically(tween(220)) { if (forward) 0 else it / 8 } + fadeOut(tween(180)))
            },
            label = "editorPage"
        ) { shownPage ->
            when (shownPage) {
                EditorPage.EDITOR -> TriggerEditorScreen(
                    viewModel, kind, shown,
                    // The list offers to undo it; without the list nothing would
                    askToDelete = isEditorOnly,
                    onLeave = ::leave,
                    onSave = ::save
                )
                EditorPage.ADD -> AddTargetScreen(viewModel, shown, pickers)
                EditorPage.SETTINGS -> SettingsScreenPicker(viewModel, shown)
            }
        }
    }

    val presence = remember(sheet != null) { SheetPresence(isOpen = sheet != null, onGone = { shownSheet = null }) }
    CompositionLocalProvider(LocalSheetPresence provides presence) {
        when (val open = shownSheet) {
            is EditorSheet.Item -> {
                val found = shown.targets.find { it.key == open.key }
                var last by remember(open.key) { mutableStateOf(found) }
                if (found != null) last = found
                // Just removed, it is still on the sheet that is closing
                (found ?: last.takeIf { sheet == null })?.let { ItemSheet(viewModel, it, onChange = { onChange(it) }) }
            }
            is EditorSheet.Link -> LinkSheet(viewModel, open.editing)
            is EditorSheet.Contact -> ContactSheet(viewModel, open, onPickContact = pickers.pickContact)
            null -> Unit
        }
    }

    if (askToDiscard) {
        AlertDialog(
            onDismissRequest = { askToDiscard = false },
            title = { Text(stringResource(R.string.discard_title)) },
            confirmButton = {
                TextButton(onClick = { askToDiscard = false; viewModel.closeEditor() }) {
                    Text(stringResource(R.string.discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { askToDiscard = false }) { Text(stringResource(R.string.keep_editing)) }
            }
        )
    }
}
