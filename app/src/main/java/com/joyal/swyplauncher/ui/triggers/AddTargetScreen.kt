package com.joyal.swyplauncher.ui.triggers

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.SettingsActivity
import com.joyal.swyplauncher.domain.model.AppInfo
import com.joyal.swyplauncher.domain.model.ContactAction
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.ShortcutSearchItem
import com.joyal.swyplauncher.ui.targets.FileKindIcon
import com.joyal.swyplauncher.ui.targets.PrimaryButton
import com.joyal.swyplauncher.ui.targets.TargetIcon
import com.joyal.swyplauncher.ui.targets.icon
import com.joyal.swyplauncher.ui.targets.targetSubtitle
import com.joyal.swyplauncher.ui.targets.targetTitle
import com.joyal.swyplauncher.ui.theme.BentoColors
import com.joyal.swyplauncher.ui.settings.BentoTypography
import com.joyal.swyplauncher.util.LinkParser
import com.joyal.swyplauncher.util.SettingsScreens
import com.joyal.swyplauncher.util.safeStartActivity

private fun AppInfo.toTarget() = LaunchTarget.App(getIdentifier(), label)
private fun ShortcutSearchItem.toTarget() = LaunchTarget.Shortcut(identifier(), label, appLabel)

/**
 * "What should it show?": apps and app shortcuts to tick off, and a pill for each kind that is
 * chosen elsewhere. The search also finds settings screens and takes a pasted link.
 */
@Composable
fun AddTargetScreen(viewModel: TriggersViewModel, draft: TriggerDraft, pickers: SystemPickers) {
    val apps by viewModel.apps.collectAsState()
    val shortcuts by viewModel.shortcuts.collectAsState()
    val areShortcutsOff by viewModel.areShortcutsOff.collectAsState()
    val screens by viewModel.settingsScreens.collectAsState()
    val message by viewModel.message.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val picked = remember(draft.targets) { draft.targets.mapTo(HashSet()) { it.key } }
    val term = query.trim()
    val resources = LocalResources.current

    // One list whatever the kind, best match first; null while nothing is typed. The sort is stable,
    // so equally good matches stay in the order apps, settings screens, app shortcuts.
    val found = remember(apps, shortcuts, screens, term, resources) {
        if (term.isEmpty()) return@remember null
        buildList {
            apps?.forEach { app -> matchRank(term, app.label)?.let { add(it to app.toTarget()) } }
            screens?.forEach { screen ->
                matchRank(term, resources.getString(screen.title), screen.keywords)?.let { add(it to LaunchTarget.Settings(screen.id)) }
            }
            shortcuts.forEach { shortcut ->
                val rank = matchRank(term, shortcut.label, shortcut.appLabel)
                    ?: 4.takeIf { shortcut.appLabel.contains(term, ignoreCase = true) }
                if (rank != null) add(rank to shortcut.toTarget())
            }
        }.sortedBy { it.first }.map { it.second }
    }
    val link = remember(term) { LinkParser.parse(term) as? LinkParser.Result.Link }
    val isNumber = link == null && term.count { it.isDigit() } >= 3 && term.all { it.isDigit() || it in "+ -()#*" }

    PickerPage(
        title = stringResource(R.string.add_title),
        onBack = viewModel::back,
        query = query,
        onQuery = { query = it },
        hint = stringResource(R.string.add_search_hint),
        message = message?.let { stringResource(it) },
        draft = draft
    ) {
        if (term.isEmpty()) {
            item(key = "kinds") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                ) {
                    KindPill(Icons.Rounded.Settings, stringResource(R.string.kind_settings)) { viewModel.openPage(EditorPage.SETTINGS) }
                    KindPill(Icons.Rounded.Link, stringResource(R.string.target_link)) { viewModel.openSheet(EditorSheet.Link(null)) }
                    KindPill(Icons.Rounded.Person, stringResource(R.string.kind_contact), pickers.pickContact)
                    KindPill(FileKindIcon, stringResource(R.string.target_file)) { pickers.pickFile(null) }
                }
            }
        }
        if (link != null) {
            item(key = "link") {
                val target = remember(link) { LaunchTarget.Link(link.uri, link.uri, link.packageName) }
                PickRow(
                    target, null, viewModel.cornerRadius, { viewModel.openSheet(EditorSheet.Link(target)) },
                    title = stringResource(R.string.add_this_link)
                )
            }
        }
        // The other way in for someone who isn't in the contacts
        if (isNumber) {
            item(key = "number") {
                PickRow(
                    LaunchTarget.Contact("#", term, null, ContactAction.CALL), null, viewModel.cornerRadius,
                    { viewModel.openContactSheet("", term, null) }, title = stringResource(R.string.add_this_number), subtitle = term
                )
            }
        }
        val allApps = apps
        if (allApps == null) {
            item(key = "loading") { Loading() }
        } else if (found != null) {
            items(found, key = { it.key }) { target ->
                PickRow(target, target.key in picked, viewModel.cornerRadius, { viewModel.pick(target) })
            }
            if (link == null && !isNumber && found.isEmpty()) {
                item(key = "nothing") { NothingFound(term) }
            }
        } else {
            items(allApps, key = { "app:${it.getIdentifier()}" }) { app ->
                val target = remember(app) { app.toTarget() }
                PickRow(target, target.key in picked, viewModel.cornerRadius, { viewModel.pick(target) })
            }
            if (shortcuts.isNotEmpty()) {
                item(key = "shortcutsHeader") {
                    Text(
                        stringResource(R.string.add_shortcuts_header), style = BentoTypography.labelLarge,
                        color = BentoColors.TextLabel, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
                    )
                }
                items(shortcuts, key = { "shortcut:${it.identifier()}" }) { shortcut ->
                    val target = remember(shortcut) { shortcut.toTarget() }
                    PickRow(target, target.key in picked, viewModel.cornerRadius, { viewModel.pick(target) })
                }
            } else if (areShortcutsOff) {
                item(key = "shortcutsOff") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                        Text(
                            stringResource(R.string.problem_shortcuts_off), style = BentoTypography.bodyMedium,
                            color = BentoColors.TextLabel, modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { context.safeStartActivity(Intent(context, SettingsActivity::class.java)) }) {
                            Text(stringResource(R.string.fix_open_settings), color = BentoColors.AccentGreenLight)
                        }
                    }
                }
            }
        }
    }
}

/**
 * How well something answers a search, 0 being best: its name starts with [term], a later word of the
 * name does, the name has it somewhere inside, a word of [related] starts with it (a settings screen's
 * search words, the app of a shortcut). Null if none of these.
 */
private fun matchRank(term: String, name: String, related: String = ""): Int? = when {
    name.trimStart().startsWith(term, ignoreCase = true) -> 0
    name.hasWordStartingWith(term) -> 1
    name.contains(term, ignoreCase = true) -> 2
    related.hasWordStartingWith(term) -> 3
    else -> null
}

private fun String.hasWordStartingWith(term: String): Boolean {
    var at = indexOf(term, ignoreCase = true)
    while (at > 0 && this[at - 1].isLetterOrDigit()) at = indexOf(term, at + 1, ignoreCase = true)
    return at >= 0
}

/** The settings screens this phone has, as a tree of categories; searching flattens it. */
@Composable
fun SettingsScreenPicker(viewModel: TriggersViewModel, draft: TriggerDraft) {
    val screens by viewModel.settingsScreens.collectAsState()
    val message by viewModel.message.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val resources = LocalResources.current
    val picked = remember(draft.targets) { draft.targets.mapTo(HashSet()) { it.key } }
    val term = query.trim()
    val isDeveloperOn by viewModel.isDeveloperOptionsOn.collectAsState()

    PickerPage(
        title = stringResource(R.string.settings_picker_title),
        onBack = viewModel::back,
        query = query,
        onQuery = { query = it },
        hint = stringResource(R.string.settings_picker_hint),
        message = message?.let { stringResource(it) },
        draft = draft
    ) {
        val all = screens
        if (all == null) {
            item(key = "loading") { Loading() }
            return@PickerPage
        }

        fun row(screen: SettingsScreens.Screen, detail: Int?, inset: Int) {
            item(key = "screen:${screen.id}") {
                val target = LaunchTarget.Settings(screen.id)
                val isOff = screen.id == SettingsScreens.DEVELOPER_OPTIONS && !isDeveloperOn
                PickRow(
                    target, target.key in picked, viewModel.cornerRadius, { viewModel.pick(target) },
                    subtitle = if (isOff) stringResource(R.string.screen_turned_off) else detail?.let { stringResource(it) }.orEmpty(),
                    modifier = Modifier.animateItem().padding(start = inset.dp),
                    onTry = { viewModel.tryScreen(screen) }
                )
            }
        }

        if (term.isNotEmpty()) {
            val found = all.mapNotNull { screen ->
                val related = "${screen.keywords} ${resources.getString(screen.group.title)}"
                matchRank(term, resources.getString(screen.title), related)?.let { it to screen }
            }.sortedBy { it.first }.map { it.second }
            found.forEach { row(it, it.group.title, 0) }
            if (found.isEmpty()) item(key = "nothing") { NothingFound(term) }
            return@PickerPage
        }

        val byGroup = all.groupBy { it.group }
        fun group(group: SettingsScreens.Group, inset: Int) {
            val own = byGroup[group].orEmpty()
            val children = SettingsScreens.Group.entries.filter { it.parent == group && byGroup[it] != null }
            if (own.isEmpty() && children.isEmpty()) return
            val isOpen = group.name in expanded
            val count = own.size + children.sumOf { byGroup[it].orEmpty().size }
            item(key = "group:${group.name}") {
                GroupRow(group, count, isOpen, Modifier.animateItem().padding(start = inset.dp)) {
                    expanded = if (isOpen) expanded - group.name else expanded + group.name
                }
            }
            if (isOpen) {
                own.forEach { row(it, null, inset + 16) }
                children.forEach { group(it, inset + 16) }
            }
        }
        SettingsScreens.Group.entries.filter { it.parent == null }.forEach { group(it, 0) }
    }
}

@Composable
private fun GroupRow(group: SettingsScreens.Group, count: Int, isOpen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val turn by animateFloatAsState(if (isOpen) 180f else 0f, label = "chevron")
    val state = stringResource(if (isOpen) R.string.expanded else R.string.collapsed)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(BentoColors.CardBackground)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { stateDescription = state }
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(group.icon, contentDescription = null, tint = BentoColors.AccentGreenLight, modifier = Modifier.size(24.dp))
        Text(
            stringResource(group.title), style = BentoTypography.labelButton, color = Color.White,
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp)
        )
        Text("$count", style = BentoTypography.bodyMedium, color = BentoColors.TextLabel)
        Icon(
            Icons.Rounded.ExpandMore, contentDescription = null, tint = BentoColors.TextLabel,
            modifier = Modifier.padding(start = 8.dp).rotate(turn)
        )
    }
}

/** A page of the editor for choosing: search on top, what is chosen so far and "Done" at the bottom. */
@Composable
private fun PickerPage(
    title: String,
    onBack: () -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    hint: String,
    message: String?,
    draft: TriggerDraft,
    content: LazyListScope.() -> Unit
) {
    // On a phone on its side, typing leaves room for little more than the search and what it finds
    val isShort = isShortWindow()
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val isTyping by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    val listState = rememberLazyListState()
    val search = { text: String ->
        onQuery(text)
        // The best match is on top: don't follow the row that was there to its new place
        listState.requestScrollToItem(0)
    }
    Column(
        Modifier.fillMaxSize().background(BentoColors.BackgroundDark)
            .statusBarsPadding().navigationBarsPadding().pageImePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = Color.White)
            }
            if (isShort) SearchField(query, search, hint, Modifier.weight(1f).padding(horizontal = 8.dp))
            else Text(title, style = BentoTypography.titleMedium, color = Color.White, modifier = Modifier.padding(start = 4.dp))
        }
        if (!isShort) SearchField(query, search, hint, Modifier.widthIn(max = 640.dp).padding(horizontal = 16.dp))
        Box(Modifier.weight(1f).widthIn(max = 640.dp)) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                modifier = Modifier.fillMaxSize(),
                content = content
            )
            this@Column.AnimatedVisibility(message != null, Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
                var shown by remember { mutableStateOf(message.orEmpty()) }
                if (message != null) shown = message
                NoticePill(shown)
            }
        }
        if (!isShort || !isTyping) Row(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (draft.targets.isNotEmpty()) {
                MiniTargets(draft.targets.asReversed(), emptyMap(), max = 4, background = BentoColors.BackgroundDark)
                Spacer(Modifier.width(16.dp))
            }
            PrimaryButton(stringResource(R.string.done), onClick = onBack, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val focusManager = LocalFocusManager.current
    BasicTextField(
        value = query,
        onValueChange = onQuery,
        singleLine = true,
        textStyle = BentoTypography.labelButton.copy(color = Color.White),
        cursorBrush = SolidColor(BentoColors.AccentGreen),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        modifier = modifier.fillMaxWidth().semantics { contentDescription = hint },
        decorationBox = { field ->
            Row(
                Modifier.heightIn(min = 52.dp).background(BentoColors.CardBackgroundLight, RoundedCornerShape(26.dp)).padding(start = 18.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = BentoColors.TextLabel)
                Box(Modifier.weight(1f).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(hint, style = BentoTypography.bodyMedium, color = BentoColors.TextLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    field()
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.clear), tint = BentoColors.TextLabel)
                    }
                }
            }
        }
    )
}

@Composable
private fun KindPill(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.heightIn(min = 48.dp).clip(CircleShape).background(BentoColors.CardBackgroundLight)
            .clickable(role = Role.Button, onClick = onClick).padding(start = 14.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = BentoColors.AccentGreenLight, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, style = BentoTypography.labelLarge, color = Color.White)
    }
}

@Composable
private fun PickRow(
    target: LaunchTarget,
    // Null for a row that opens something to fill in first
    isPicked: Boolean?,
    cornerRadius: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = targetTitle(target),
    subtitle: String = targetSubtitle(target),
    onTry: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
            .semantics { if (isPicked != null) selected = isPicked }.heightIn(min = 60.dp).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TargetIcon(target, 42.dp, cornerRadius)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title, style = BentoTypography.labelButton, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle, style = BentoTypography.bodyMedium, color = BentoColors.TextLabel, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
        if (onTry != null) {
            IconButton(onClick = onTry) {
                Icon(
                    Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.try_it), tint = BentoColors.TextLabel,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (isPicked == null) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = BentoColors.AccentGreenLight, modifier = Modifier.size(26.dp))
            return@Row
        }
        val fill by animateColorAsState(if (isPicked) BentoColors.AccentGreen else Color.White.copy(alpha = 0.08f), label = "picked")
        Box(Modifier.size(26.dp).background(fill, CircleShape), contentAlignment = Alignment.Center) {
            if (isPicked) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = BentoColors.AccentGreen)
    }
}

@Composable
private fun NothingFound(term: String) {
    Text(
        stringResource(R.string.nothing_found, term), style = BentoTypography.bodyMedium, color = BentoColors.TextLabel,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(48.dp)
    )
}
