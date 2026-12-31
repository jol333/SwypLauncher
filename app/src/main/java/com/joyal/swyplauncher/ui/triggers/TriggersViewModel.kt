package com.joyal.swyplauncher.ui.triggers

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.AppInfo
import com.joyal.swyplauncher.domain.model.ContactAction
import com.joyal.swyplauncher.domain.model.CustomGesture
import com.joyal.swyplauncher.domain.model.InkStroke
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.MagicWord
import com.joyal.swyplauncher.domain.model.NormalizedPoint
import com.joyal.swyplauncher.domain.model.ShortcutSearchItem
import com.joyal.swyplauncher.domain.model.TargetProblem
import com.joyal.swyplauncher.domain.model.TriggerRef
import com.joyal.swyplauncher.domain.model.matching
import com.joyal.swyplauncher.domain.repository.AppRepository
import com.joyal.swyplauncher.domain.repository.LaunchTargetRepository
import com.joyal.swyplauncher.domain.repository.LaunchTargetRepository.LinkHandler
import com.joyal.swyplauncher.domain.repository.LaunchTargetRepository.PickedFile
import com.joyal.swyplauncher.domain.repository.PreferencesRepository
import com.joyal.swyplauncher.domain.repository.ShortcutSearchRepository
import com.joyal.swyplauncher.ui.targets.withTidyName
import com.joyal.swyplauncher.util.GestureRecognizer
import com.joyal.swyplauncher.util.LinkParser
import com.joyal.swyplauncher.util.SettingsScreens
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Where the editor is: its own page, choosing what to show, or the tree of settings screens. */
enum class EditorPage { EDITOR, ADD, SETTINGS }

sealed interface EditorSheet {
    /** Details of the item with [key]. */
    data class Item(val key: String) : EditorSheet
    data class Link(val editing: LaunchTarget.Link?) : EditorSheet
    data class Contact(
        val name: String,
        val number: String,
        val e164: String?,
        val actions: Set<ContactAction>
    ) : EditorSheet
}

/** Why the draft can't be saved as it is. */
sealed interface SaveIssue {
    data object NoWord : SaveIssue
    data object WordTooShort : SaveIssue
    data object NoShape : SaveIssue
    data object NoTargets : SaveIssue
    data class WordTaken(val existing: Trigger) : SaveIssue
    data class ShapeTaken(val existing: Trigger) : SaveIssue
}

/** What to do with the magic word or gesture that is already there. */
enum class OnTaken { ASK, MERGE, REPLACE }

/** The lists of magic words and gestures, and their shared editor. */
@HiltViewModel
class TriggersViewModel @Inject constructor(
    private val preferences: PreferencesRepository,
    private val targetRepository: LaunchTargetRepository,
    private val shortcutRepository: ShortcutSearchRepository,
    private val appRepository: AppRepository,
    private val savedState: SavedStateHandle
) : ViewModel() {

    private lateinit var kind: TriggerKind

    val cornerRadius: Float = preferences.getCornerRadius()

    private val _triggers = MutableStateFlow<List<Trigger>>(emptyList())
    val triggers: StateFlow<List<Trigger>> = _triggers.asStateFlow()

    // By target key. Only what is certain to fail is in here.
    private val _problems = MutableStateFlow<Map<String, TargetProblem>>(emptyMap())
    val problems: StateFlow<Map<String, TargetProblem>> = _problems.asStateFlow()

    private val _draft = MutableStateFlow(savedState.get<String>(KEY_DRAFT)?.let(TriggerDraft::fromJson))
    val draft: StateFlow<TriggerDraft?> = _draft.asStateFlow()

    private val _page = MutableStateFlow(
        savedState.get<String>(KEY_PAGE)?.let { runCatching { EditorPage.valueOf(it) }.getOrNull() } ?: EditorPage.EDITOR
    )
    val page: StateFlow<EditorPage> = _page.asStateFlow()

    private val _sheet = MutableStateFlow<EditorSheet?>(null)
    val sheet: StateFlow<EditorSheet?> = _sheet.asStateFlow()

    private val _issue = MutableStateFlow<SaveIssue?>(null)
    val issue: StateFlow<SaveIssue?> = _issue.asStateFlow()

    /** A string resource shown for a few seconds: why something picked couldn't be used. */
    private val _message = MutableStateFlow<Int?>(null)
    val message: StateFlow<Int?> = _message.asStateFlow()
    private var messageJob: Job? = null

    private val _apps = MutableStateFlow<List<AppInfo>?>(null)
    val apps: StateFlow<List<AppInfo>?> = _apps.asStateFlow()

    private val _shortcuts = MutableStateFlow<List<ShortcutSearchItem>>(emptyList())
    val shortcuts: StateFlow<List<ShortcutSearchItem>> = _shortcuts.asStateFlow()

    /** App shortcuts are turned off in settings (or the assistant role was lost), so there are none. */
    private val _areShortcutsOff = MutableStateFlow(false)
    val areShortcutsOff: StateFlow<Boolean> = _areShortcutsOff.asStateFlow()

    private val _settingsScreens = MutableStateFlow<List<SettingsScreens.Screen>?>(null)
    val settingsScreens: StateFlow<List<SettingsScreens.Screen>?> = _settingsScreens.asStateFlow()

    private val _contactActions = MutableStateFlow<List<ContactAction>>(emptyList())
    val contactActions: StateFlow<List<ContactAction>> = _contactActions.asStateFlow()

    /** The item to put the next pick in place of; null when picks are added. */
    var replacingKey: String?
        get() = savedState[KEY_REPLACING]
        private set(value) { savedState[KEY_REPLACING] = value }
    val isReplacing: Boolean get() = replacingKey != null

    /** Restores what was deleted last, while that is still offered. */
    private val _undoDelete = MutableStateFlow<(() -> Unit)?>(null)
    val undoDelete: StateFlow<(() -> Unit)?> = _undoDelete.asStateFlow()

    private val _isDeveloperOptionsOn = MutableStateFlow(true)
    val isDeveloperOptionsOn: StateFlow<Boolean> = _isDeveloperOptionsOn.asStateFlow()

    init {
        // Files picked from here on may not be saved in a magic word yet; see onCleared
        targetRepository.onEditorOpened()
    }

    override fun onCleared() {
        targetRepository.onEditorClosed()
    }

    /** Called once by the activity, with what to open first. */
    fun start(kind: TriggerKind, request: TriggerEditorRequest?) {
        if (::kind.isInitialized) return
        this.kind = kind
        loadTriggers()
        // Restored: the draft is already there, or was finished with
        if (savedState.get<Boolean>(KEY_STARTED) != true) {
            savedState[KEY_STARTED] = true
            when (request) {
                is TriggerEditorRequest.New -> openDraft(TriggerDraft(kind, targets = request.targets))
                is TriggerEditorRequest.Edit -> _triggers.value.find { it.ref == request.ref }?.let(::edit)
                null -> Unit
            }
        } else {
            _issue.value = _draft.value?.let(::findTakenShape)?.let { SaveIssue.ShapeTaken(it.toTrigger()) }
        }
        if (_draft.value != null && _page.value != EditorPage.EDITOR) loadSettingsScreens()
    }

    private var refreshJob: Job? = null

    /** Each time the screen comes up: an app may have been installed or a setting changed meanwhile. */
    fun refresh() {
        _isDeveloperOptionsOn.value = targetRepository.isDeveloperOptionsEnabled()
        loadTriggers()
        takeOverOtherEdits()
        checkTargets()
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val installed = runCatching { appRepository.getInstalledApps() }.getOrDefault(emptyList())
            ensureActive() // Cancelled by the next refresh: it found nothing because it was stopped
            // Hidden ones only where results show them too
            val hidden = if (preferences.isShowHiddenAppsInSearchEnabled()) emptySet() else preferences.getHiddenApps()
            _apps.value = installed.filter { it.getIdentifier() !in hidden }.sortedBy { it.sortKey }
            val shortcuts = runCatching { shortcutRepository.getAllShortcuts(forResults = true) }.getOrDefault(emptyList())
            ensureActive()
            _shortcuts.value = shortcuts.distinctBy { it.identifier() }.sortedBy { it.label.lowercase() }
            _areShortcutsOff.value = !preferences.isShortcutSearchEnabled()
            updateNames(installed)
            updateFileNames()
        }
    }

    /**
     * What is edited here may have been saved from another editor meanwhile (this one was left in
     * Recents): its changes are added to the draft's, so that saving this one doesn't undo them.
     */
    private fun takeOverOtherEdits() {
        val draft = _draft.value ?: return
        val before = savedDraft(KEY_BASELINE) ?: return
        val now = _triggers.value.find { it.ref == draft.original }?.let(::draftOf) ?: return
        if (now.targets == before.targets && now.shape == before.shape) return
        setDraft(
            draft.copy(
                shape = if (draft.shape == before.shape) now.shape else draft.shape,
                targets = mergeEdits(before.targets, draft.targets, now.targets)
            )
        )
        savedState[KEY_BASELINE] = now.toJson()
    }

    private fun loadTriggers() {
        _triggers.value = readTriggers(kind)
    }

    private fun readTriggers(kind: TriggerKind): List<Trigger> = when (kind) {
        TriggerKind.WORD -> preferences.getMagicWords().map { it.toTrigger() }.sortedBy { it.word.lowercase() }
        TriggerKind.GESTURE -> preferences.getCustomGestures().map { it.toTrigger() }
    }

    private fun MagicWord.toTrigger() = Trigger(TriggerRef.Word(word), targets, word = word)
    private fun CustomGesture.toTrigger() = Trigger(TriggerRef.Gesture(id), targets, strokes = previewStrokes)

    /**
     * Keeps the names stored for apps and app shortcuts current, while there is an app to ask:
     * they are what the user is told once it is gone. (Ones from older versions have none.)
     */
    private fun updateNames(installed: List<AppInfo>) {
        val appsById = installed.associateBy { it.getIdentifier() }
        val appsByPackage = installed.associateBy { it.packageName }
        val shortcutsById = _shortcuts.value.associateBy { it.identifier() }
        fun renamed(target: LaunchTarget): LaunchTarget = when (target) {
            is LaunchTarget.App ->
                (appsById[target.id] ?: appsByPackage[target.packageName])?.let { target.copy(label = it.label) }
            is LaunchTarget.Shortcut ->
                shortcutsById[target.id]?.let { target.copy(label = it.label, appLabel = it.appLabel) }
            else -> null
        } ?: target
        updateTargets(::renamed)
        checkTargets()
    }

    /** Files that were added before their own name was stored next to the user's. */
    private suspend fun updateFileNames() {
        val targets = preferences.getMagicWords().flatMap { it.targets } +
            preferences.getCustomGestures().flatMap { it.targets } + _draft.value?.targets.orEmpty()
        val found = targets.filterIsInstance<LaunchTarget.File>().filter { it.fileName.isEmpty() }.map { it.uri }.distinct()
            .mapNotNull { uri -> targetRepository.findFileName(uri.toUri())?.let { uri to it } }.toMap()
        if (found.isEmpty()) return
        updateTargets { target ->
            val fileName = (target as? LaunchTarget.File)?.takeIf { it.fileName.isEmpty() }?.let { found[it.uri] }
            when {
                fileName == null -> target
                // An emptied name used to become the address
                target.name.startsWith("content:") -> target.copy(name = fileName, fileName = fileName)
                else -> target.copy(fileName = fileName)
            }
        }
    }

    /** Changes what is saved and what is being edited alike. */
    private fun updateTargets(renamed: (LaunchTarget) -> LaunchTarget) {
        val words = preferences.getMagicWords()
        words.map { it.copy(targets = it.targets.map(renamed)) }
            .let { if (it != words) preferences.setMagicWords(it) }
        val gestures = preferences.getCustomGestures()
        gestures.map { it.copy(targets = it.targets.map(renamed)) }
            .let { if (it != gestures) preferences.setCustomGestures(it) }
        loadTriggers()
        _draft.value?.let { draft -> setDraft(draft.copy(targets = draft.targets.map(renamed))) }
        savedDraft(KEY_BASELINE)?.let { base ->
            savedState[KEY_BASELINE] = base.copy(targets = base.targets.map(renamed)).toJson()
        }
    }

    private var checkJob: Job? = null

    /** Looks for targets that can't be opened. */
    private fun checkTargets() {
        checkJob?.cancel()
        checkJob = viewModelScope.launch {
            val targets = (_triggers.value.flatMap { it.targets } + _draft.value?.targets.orEmpty())
                .distinctBy { it.key }
            _problems.value = coroutineScope {
                targets.map { target -> async { target.key to targetRepository.findProblem(target) } }.awaitAll()
            }.mapNotNull { (key, problem) -> problem?.let { key to it } }.toMap()
        }
    }

    // --- The list ---

    fun edit(trigger: Trigger) = openDraft(draftOf(trigger))

    private fun draftOf(trigger: Trigger): TriggerDraft {
        val shape = (trigger.ref as? TriggerRef.Gesture)
            ?.let { ref -> preferences.getCustomGestures().find { it.id == ref.id } }
        return TriggerDraft(kind, trigger.ref, trigger.word, shape?.copy(targets = emptyList()), trigger.targets)
    }

    fun create(word: String = "", target: LaunchTarget? = null) {
        openDraft(TriggerDraft(kind), TriggerDraft(kind, word = word, targets = listOfNotNull(target)))
    }

    fun delete(trigger: Trigger) {
        when (val ref = trigger.ref) {
            is TriggerRef.Word -> {
                val before = preferences.getMagicWords()
                preferences.setMagicWords(before.filter { it.word != ref.word })
                _undoDelete.value = { preferences.setMagicWords(before); afterUndo() }
            }
            is TriggerRef.Gesture -> {
                val before = preferences.getCustomGestures()
                preferences.setCustomGestures(before.filter { it.id != ref.id })
                _undoDelete.value = { preferences.setCustomGestures(before); afterUndo() }
            }
        }
        targetRepository.onTriggersEdited()
        loadTriggers()
    }

    private fun afterUndo() {
        dismissUndo()
        loadTriggers()
        checkTargets()
    }

    fun dismissUndo() {
        _undoDelete.value = null
    }

    // --- The editor ---

    private fun savedDraft(key: String): TriggerDraft? = savedState.get<String>(key)?.let(TriggerDraft::fromJson)

    private fun setDraft(draft: TriggerDraft?) {
        _draft.value = draft
        savedState[KEY_DRAFT] = draft?.toJson()
    }

    private fun setPage(page: EditorPage) {
        _page.value = page
        savedState[KEY_PAGE] = page.name
    }

    /** [baseline] is what counts as unchanged: leaving with exactly that asks nothing. */
    private fun openDraft(baseline: TriggerDraft, draft: TriggerDraft = baseline) {
        dismissUndo() // It would bring back the list as it was before what is edited now
        savedState[KEY_BASELINE] = baseline.toJson()
        replacingKey = null
        _issue.value = null
        _sheet.value = null
        setPage(EditorPage.EDITOR)
        setDraft(draft)
        checkTargets()
    }

    fun hasChanges(): Boolean = _draft.value != null && _draft.value != savedDraft(KEY_BASELINE)

    fun closeEditor() {
        _sheet.value = null
        _issue.value = null
        setPage(EditorPage.EDITOR)
        setDraft(null)
    }

    private inline fun updateDraft(change: (TriggerDraft) -> TriggerDraft) {
        val before = _draft.value
        val after = before?.let(change)
        if (after != null) setDraft(after)
        // A shape too close to another stays so until it is drawn again
        if (_issue.value !is SaveIssue.ShapeTaken || after?.shape != before?.shape) _issue.value = null
    }

    fun setWord(word: String) = updateDraft { it.copy(word = word.take(MAX_WORD_LENGTH)) }

    /** Takes a drawn [stroke] as the gesture's shape. False if it is unusable. */
    fun setStroke(stroke: InkStroke): Boolean {
        val shape = GestureRecognizer.toShape(stroke) ?: return false
        updateDraft { it.copy(shape = shape) }
        // Right away, while the shape is what the user is thinking about
        findSameShape(shape.template)?.let { _issue.value = SaveIssue.ShapeTaken(it.toTrigger()) }
        return true
    }

    fun clearShape() = updateDraft { it.copy(shape = null) }

    private fun findSameShape(template: List<NormalizedPoint>): CustomGesture? {
        val ownId = (_draft.value?.original as? TriggerRef.Gesture)?.id
        return GestureRecognizer.findConflicting(template, preferences.getCustomGestures().filter { it.id != ownId })
    }

    fun isPicked(key: String): Boolean = _draft.value?.targets?.any { it.key == key } == true

    /** A tap on something in a list: puts it in, takes it out, or puts it in place of another. */
    fun pick(target: LaunchTarget) {
        when {
            replacingKey != null -> add(listOf(target))
            isPicked(target.key) -> updateDraft { d -> d.copy(targets = d.targets.filter { it.key != target.key }) }
            else -> updateDraft { it.copy(targets = it.targets + target) }
        }
    }

    /** Puts [targets] in the draft, in place of the item being changed if there is one. */
    private fun add(targets: List<LaunchTarget>) {
        val replaced = replacingKey
        updateDraft { draft ->
            val keys = targets.mapTo(HashSet()) { it.key }
            val index = draft.targets.indexOfFirst { it.key == replaced }
            // Something picked again (say, under another name) replaces what was there
            val before = draft.targets.take(if (index < 0) draft.targets.size else index).filter { it.key !in keys }
            val after = if (index < 0) emptyList() else draft.targets.drop(index + 1).filter { it.key !in keys }
            draft.copy(targets = before + targets + after)
        }
        replacingKey = null
        _sheet.value = null
        setPage(EditorPage.EDITOR)
        checkTargets()
    }

    fun remove(key: String) {
        updateDraft { draft -> draft.copy(targets = draft.targets.filter { it.key != key }) }
        _sheet.value = null
    }

    fun rename(key: String, name: String) = updateDraft { draft ->
        draft.copy(targets = draft.targets.map { target ->
            if (target.key != key) target else when (target) {
                is LaunchTarget.Link -> target.copy(name = name)
                is LaunchTarget.Contact -> target.copy(name = name)
                is LaunchTarget.File -> target.copy(name = name)
                else -> target
            }
        })
    }

    fun openPage(page: EditorPage) {
        // The page for adding searches them too
        if (page != EditorPage.EDITOR) loadSettingsScreens()
        setPage(page)
    }

    private fun loadSettingsScreens() {
        if (_settingsScreens.value != null) return
        viewModelScope.launch { _settingsScreens.value = targetRepository.availableSettingsScreens() }
    }

    fun openAdd() {
        replacingKey = null
        openPage(EditorPage.ADD)
    }

    fun back() {
        setPage(if (_page.value == EditorPage.SETTINGS && replacingKey == null) EditorPage.ADD else EditorPage.EDITOR)
        replacingKey = null
    }

    fun openSheet(sheet: EditorSheet) {
        _sheet.value = sheet
    }

    /** What was typed as a name can be empty, or have spaces around it. */
    private fun tidyNames() {
        val draft = _draft.value ?: return
        val tidy = draft.copy(targets = draft.targets.map { it.withTidyName() })
        if (tidy != draft) setDraft(tidy)
    }

    fun closeSheet() {
        tidyNames()
        _sheet.value = null
        // On the page behind it, something else can still be chosen in place of the item
        if (_page.value == EditorPage.EDITOR) replacingKey = null
    }

    /** Starts choosing something else in place of [target], for the kinds that need no system picker. */
    fun startReplacing(target: LaunchTarget) {
        tidyNames()
        _sheet.value = null
        replacingKey = target.key
        when (target) {
            is LaunchTarget.Settings -> openPage(EditorPage.SETTINGS)
            is LaunchTarget.Link -> _sheet.value = EditorSheet.Link(target)
            is LaunchTarget.App, is LaunchTarget.Shortcut -> openPage(EditorPage.ADD)
            is LaunchTarget.Contact -> openContactSheet(target.name, target.number, target.e164, setOf(target.action))
            is LaunchTarget.File, is LaunchTarget.Unknown -> Unit
        }
    }

    /** A system picker was left without choosing anything. */
    fun cancelReplacing() {
        if (_page.value == EditorPage.EDITOR) replacingKey = null
    }

    fun tryTarget(target: LaunchTarget) {
        viewModelScope.launch {
            val problem = targetRepository.launch(target)
            _problems.update { if (problem == null) it - target.key else it + (target.key to problem) }
        }
    }

    fun tryScreen(screen: SettingsScreens.Screen) {
        viewModelScope.launch {
            if (targetRepository.launch(LaunchTarget.Settings(screen.id)) != null) showMessage(R.string.screen_did_not_open)
        }
    }

    fun showMessage(message: Int) {
        messageJob?.cancel()
        _message.value = message
        messageJob = viewModelScope.launch {
            delay(MESSAGE_MS)
            _message.value = null
        }
    }

    // --- Links ---

    suspend fun findLinkHandler(link: LinkParser.Result.Link): LinkHandler = targetRepository.findLinkHandler(link)

    fun addLink(link: LinkParser.Result.Link, name: String, handler: LinkHandler?) {
        val app = handler as? LinkHandler.App
        val before = _draft.value?.targets?.find { it.key == replacingKey } as? LaunchTarget.Link
        add(listOf(
            LaunchTarget.Link(
                uri = link.uri,
                name = name.trim().ifEmpty { LinkParser.suggestName(link.uri) },
                // An "intent:" link names its app even when that isn't installed
                handlerPackage = app?.packageName ?: link.packageName,
                handlerLabel = app?.label ?: before?.takeIf { it.uri == link.uri }?.handlerLabel
            )
        ))
    }

    // --- Contacts ---

    fun openContactSheet(name: String, number: String, e164: String?, actions: Set<ContactAction>? = null) {
        viewModelScope.launch {
            val available = targetRepository.availableContactActions()
            _contactActions.value = available
            // Picked again for an item: still the way they were reached before
            val before = (_draft.value?.targets?.find { it.key == replacingKey } as? LaunchTarget.Contact)?.action
            val chosen = (actions ?: before?.let(::setOf) ?: setOf(ContactAction.CALL)).filterTo(LinkedHashSet()) { it in available }
            _sheet.value = EditorSheet.Contact(name, number, e164 ?: targetRepository.toInternationalNumber(number), chosen)
        }
    }

    fun onContactPicked(uri: Uri) {
        viewModelScope.launch {
            val contact = targetRepository.readPickedContact(uri)
            if (contact == null) showMessage(R.string.contact_unreadable)
            else openContactSheet(contact.name, contact.number, contact.e164)
        }
    }

    private var numberJob: Job? = null

    fun updateContact(change: (EditorSheet.Contact) -> EditorSheet.Contact) {
        val before = _sheet.value as? EditorSheet.Contact ?: return
        val after = change(before)
        _sheet.value = after
        if (after.number == before.number) return
        // Until it is known for the new number: never open a messenger with the previous one
        _sheet.value = after.copy(e164 = null)
        numberJob?.cancel()
        numberJob = viewModelScope.launch {
            val e164 = targetRepository.toInternationalNumber(after.number)
            _sheet.update { if (it is EditorSheet.Contact && it.number == after.number) it.copy(e164 = e164) else it }
        }
    }

    fun addContact() {
        val contact = _sheet.value as? EditorSheet.Contact ?: return
        val number = contact.number.trim()
        val targets = ContactAction.entries
            .filter { it in contact.actions && (!it.isMessenger || contact.e164 != null) }
            .map { LaunchTarget.Contact(contact.name.trim().ifEmpty { number }, number, contact.e164, it) }
        if (targets.isNotEmpty()) add(targets)
    }

    // --- Files ---

    fun onFilePicked(uri: Uri) {
        viewModelScope.launch {
            when (val file = targetRepository.keepPickedFile(uri)) {
                is PickedFile.Kept -> add(listOf(file.file))
                PickedFile.Installer -> showMessage(R.string.file_is_installer)
                PickedFile.NoLastingAccess -> showMessage(R.string.file_no_lasting_access)
            }
        }
    }

    // --- Saving ---

    fun dismissIssue() {
        _issue.value = null
    }

    /** Saves the draft and closes the editor. False if something has to be sorted out first. */
    fun save(onTaken: OnTaken = OnTaken.ASK): Boolean {
        tidyNames()
        val draft = _draft.value ?: return false
        val taken = findTakenShape(draft)
        val issue = when {
            draft.kind == TriggerKind.WORD && draft.word.isBlank() -> SaveIssue.NoWord
            // One that is already saved may stay as short as it is
            draft.kind == TriggerKind.WORD && draft.word.trim().length < MIN_WORD_LENGTH &&
                draft.word.trim() != (draft.original as? TriggerRef.Word)?.word -> SaveIssue.WordTooShort
            draft.kind == TriggerKind.GESTURE && draft.shape == null -> SaveIssue.NoShape
            taken != null && onTaken == OnTaken.ASK -> SaveIssue.ShapeTaken(taken.toTrigger())
            draft.targets.isEmpty() -> SaveIssue.NoTargets
            // On the main thread, like every other change to the lists: none can get in between
            draft.kind == TriggerKind.WORD -> saveWord(draft, onTaken)
            else -> saveGesture(draft, taken)
        }
        _issue.value = issue
        if (issue != null) return false
        targetRepository.onTriggersEdited()
        closeEditor()
        loadTriggers()
        checkTargets()
        return true
    }

    private fun saveWord(draft: TriggerDraft, onTaken: OnTaken): SaveIssue? {
        val word = draft.word.trim()
        val words = preferences.getMagicWords()
        val original = (draft.original as? TriggerRef.Word)?.word
        val existing = words.filter { it.word != original }.matching(word)
        if (existing != null && onTaken == OnTaken.ASK) return SaveIssue.WordTaken(existing.toTrigger())
        val targets =
            if (existing != null && onTaken == OnTaken.MERGE) merge(existing.targets, draft.targets) else draft.targets
        val saved = MagicWord(word, targets)
        val result = words.mapNotNull {
            when {
                it.word == original -> saved
                it.word == existing?.word -> saved.takeIf { original == null }
                else -> it
            }
        }
        // An edited word may have been deleted elsewhere in the meantime
        preferences.setMagicWords(if (saved in result) result else result + saved)
        return null
    }

    /** The other gesture that the draft's shape is too close to. */
    private fun findTakenShape(draft: TriggerDraft): CustomGesture? {
        val shape = draft.shape ?: return null
        val originalId = (draft.original as? TriggerRef.Gesture)?.id
        // An unchanged shape isn't checked again: older versions let close ones be saved
        val isNewShape = preferences.getCustomGestures().find { it.id == originalId }?.template != shape.template
        return if (isNewShape) findSameShape(shape.template) else null
    }

    /** With an [existing] gesture of the same shape, what the draft shows is added to that one. */
    private fun saveGesture(draft: TriggerDraft, existing: CustomGesture?): SaveIssue? {
        val shape = draft.shape ?: return SaveIssue.NoShape
        val gestures = preferences.getCustomGestures()
        val originalId = (draft.original as? TriggerRef.Gesture)?.id
        val result = when {
            existing != null -> gestures.filter { it.id != originalId }.map {
                if (it.id == existing.id) it.copy(targets = merge(it.targets, draft.targets)) else it
            }
            else -> {
                val saved = shape.copy(id = originalId ?: System.currentTimeMillis().toString(), targets = draft.targets)
                if (gestures.any { it.id == originalId }) gestures.map { if (it.id == originalId) saved else it }
                else gestures + saved
            }
        }
        preferences.setCustomGestures(result)
        return null
    }

    private fun merge(existing: List<LaunchTarget>, added: List<LaunchTarget>) = (existing + added).distinctBy { it.key }

    companion object {
        private const val MIN_WORD_LENGTH = 2
        private const val MAX_WORD_LENGTH = 40
        private const val MESSAGE_MS = 5_000L
        private const val KEY_STARTED = "started"
        private const val KEY_DRAFT = "draft"
        private const val KEY_BASELINE = "baseline"
        private const val KEY_PAGE = "page"
        private const val KEY_REPLACING = "replacing"
    }
}
