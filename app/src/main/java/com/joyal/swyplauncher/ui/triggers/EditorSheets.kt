package com.joyal.swyplauncher.ui.triggers

import android.content.ClipboardManager
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.ContactAction
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.repository.LaunchTargetRepository.LinkHandler
import com.joyal.swyplauncher.ui.targets.ContactActionIcon
import com.joyal.swyplauncher.ui.targets.PrimaryButton
import com.joyal.swyplauncher.ui.targets.TargetFix
import com.joyal.swyplauncher.ui.targets.TargetIcon
import com.joyal.swyplauncher.ui.targets.TargetSheet
import com.joyal.swyplauncher.ui.targets.fix
import com.joyal.swyplauncher.ui.targets.label
import com.joyal.swyplauncher.ui.targets.problemText
import com.joyal.swyplauncher.ui.targets.runFix
import com.joyal.swyplauncher.ui.targets.targetSubtitle
import com.joyal.swyplauncher.ui.targets.targetTitle
import com.joyal.swyplauncher.ui.theme.BentoColors
import com.joyal.swyplauncher.ui.settings.BentoTypography
import com.joyal.swyplauncher.util.LinkParser
import kotlinx.coroutines.delay

/** One item of the editor: its name, a way to try it, and what is wrong with it if anything is. */
@Composable
internal fun ItemSheet(viewModel: TriggersViewModel, target: LaunchTarget, onChange: () -> Unit) {
    val problems by viewModel.problems.collectAsState()
    val problem = problems[target.key]
    val context = LocalContext.current
    TargetSheet(onDismiss = viewModel::closeSheet) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TargetIcon(target, 56.dp, viewModel.cornerRadius, hasProblem = problem != null)
            Column(Modifier.padding(start = 16.dp)) {
                Text(targetTitle(target), style = BentoTypography.titleMedium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val detail = when (target) {
                    is LaunchTarget.Link -> target.uri
                    is LaunchTarget.Contact -> "${stringResource(target.action.label)}, ${shownNumber(target)}"
                    else -> targetSubtitle(target)
                }
                if (detail.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(detail, style = BentoTypography.bodyMedium, color = BentoColors.TextLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (problem != null) {
            val text = problemText(target, problem)
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(BentoColors.Attention.copy(alpha = 0.12f)).padding(16.dp)
            ) {
                // Only the button is yellow: a title in its color looked like something to tap as well
                Text(text.title, style = BentoTypography.labelButton, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text(text.help, style = BentoTypography.bodyMedium, color = BentoColors.TextSecondary)
                // "Try it" and "Change" are right below
                if (problem.fix != TargetFix.CHANGE && problem.fix != TargetFix.RETRY) {
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { context.runFix(target, problem, onChange) { viewModel.tryTarget(target) } },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BentoColors.Attention.copy(alpha = 0.16f), contentColor = BentoColors.Attention
                        ),
                        // Tall enough to touch by itself: a lower one gets invisible space around it, uneven with the padding
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text(text.action, style = BentoTypography.labelButton, textAlign = TextAlign.Center) }
                }
            }
        }
        val name = when (target) {
            is LaunchTarget.Link -> target.name
            is LaunchTarget.Contact -> target.name
            is LaunchTarget.File -> target.name
            else -> null
        }
        if (name != null) {
            Spacer(Modifier.height(16.dp))
            SheetField(name, { viewModel.rename(target.key, it) }, stringResource(R.string.name))
        }
        Spacer(Modifier.height(8.dp))
        if (target !is LaunchTarget.Unknown) {
            SheetAction(Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.try_it)) { viewModel.tryTarget(target) }
            SheetAction(Icons.Rounded.SwapHoriz, stringResource(R.string.change), onClick = onChange)
        }
        SheetAction(Icons.Outlined.Delete, stringResource(R.string.remove)) { viewModel.remove(target.key) }
    }
}

private fun shownNumber(contact: LaunchTarget.Contact): String =
    if (contact.action.isMessenger) contact.e164 ?: contact.number else contact.number

@Composable
private fun SheetAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = BentoColors.TextSecondary, modifier = Modifier.size(22.dp))
        Text(label, style = BentoTypography.labelButton, color = Color.White, modifier = Modifier.padding(start = 18.dp))
    }
}

@Composable
private fun SheetField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onDone: (() -> Unit)? = null
) {
    val interactions = remember { MutableInteractionSource() }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = SheetFieldText,
        cursorBrush = SolidColor(BentoColors.AccentGreen),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = if (onDone != null) KeyboardActions(onDone = { onDone() }) else KeyboardActions.Default,
        interactionSource = interactions,
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { SheetFieldBox(value, label, interactions, field = it) }
    )
}

private val SheetFieldText = BentoTypography.labelButton.copy(fontWeight = FontWeight.Normal, color = Color.White)

/** A field as round as the buttons, with its label inside: an outline would cut it in the curve. */
@Composable
private fun SheetFieldBox(
    text: String,
    label: String,
    interactions: MutableInteractionSource,
    trailing: (@Composable () -> Unit)? = null,
    field: @Composable () -> Unit
) {
    val isFocused by interactions.collectIsFocusedAsState()
    val shape = RoundedCornerShape(28.dp)
    TextFieldDefaults.DecorationBox(
        value = text,
        innerTextField = field,
        enabled = true,
        singleLine = true,
        visualTransformation = VisualTransformation.None,
        interactionSource = interactions,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingIcon = trailing,
        colors = TextFieldDefaults.colors(
            focusedLabelColor = BentoColors.AccentGreenLight, unfocusedLabelColor = BentoColors.TextLabel
        ),
        contentPadding = TextFieldDefaults.contentPaddingWithLabel(start = 24.dp, end = if (trailing == null) 24.dp else 8.dp),
        container = {
            Box(
                Modifier.background(BentoColors.CardBackgroundLight, shape)
                    .border(1.5.dp, if (isFocused) BentoColors.AccentGreen else Color.Transparent, shape)
            )
        }
    )
}

/** Type or paste a link; it says where the link goes before it is added. */
@Composable
internal fun LinkSheet(viewModel: TriggersViewModel, editing: LaunchTarget.Link?) {
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(editing?.uri.orEmpty())) }
    val text = field.text
    // Null until the user names it: then it follows the link
    var name by rememberSaveable { mutableStateOf(editing?.name?.takeIf { it != editing.uri }) }
    var found by remember { mutableStateOf<Pair<LinkParser.Result.Link, LinkHandler>?>(null) }
    var showProblem by remember { mutableStateOf(false) }
    var clipboardEmpty by remember { mutableStateOf(false) }
    val parsed = remember(text) { LinkParser.parse(text) }
    // The app an "intent:" link named isn't in the link itself any more
    val link = (parsed as? LinkParser.Result.Link)
        ?.let { if (it.uri == editing?.uri && it.packageName == null) it.copy(packageName = editing.handlerPackage) else it }

    LaunchedEffect(Unit) { if (editing == null) focus.requestFocus() }
    LaunchedEffect(parsed) {
        if (link == null) {
            found = null
        } else {
            delay(200) // Still typing
            found = link to viewModel.findLinkHandler(link)
        }
    }

    fun add() {
        if (link != null) viewModel.addLink(link, name.orEmpty(), found?.takeIf { it.first == link }?.second)
        else showProblem = true
    }

    fun onType(typed: TextFieldValue) {
        showProblem = false
        clipboardEmpty = false
        // Not [text]: two letters can come before the next composition
        val kept = LinkParser.withoutSpaces(typed.text, before = field.text)
        field = when (kept) {
            typed.text -> typed
            field.text -> field // Only a space: as if nothing was typed
            // The cursor stays in front of what was behind it
            else -> TextFieldValue(
                kept, TextRange((kept.length - typed.text.drop(typed.selection.end).count { !it.isWhitespace() }).coerceAtLeast(0))
            )
        }
    }

    TargetSheet(onDismiss = viewModel::closeSheet) {
        Text(
            stringResource(if (editing == null || editing.name == editing.uri) R.string.link_title else R.string.fix_edit_link),
            style = BentoTypography.titleLarge, color = Color.White
        )
        Spacer(Modifier.height(16.dp))
        val interactions = remember { MutableInteractionSource() }
        BasicTextField(
            value = field,
            onValueChange = ::onType,
            singleLine = true,
            textStyle = SheetFieldText,
            cursorBrush = SolidColor(BentoColors.AccentGreen),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { add() }),
            interactionSource = interactions,
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            decorationBox = {
                SheetFieldBox(
                    text, stringResource(R.string.link_hint), interactions,
                    trailing = if (text.isNotEmpty()) null else {
                        {
                            // Read only on a tap: Android tells the user whenever an app looks at the clipboard
                            TextButton(onClick = {
                                val clip = runCatching {
                                    context.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.coerceToText(context)
                                }.getOrNull()?.toString()?.trim().orEmpty()
                                if (clip.isEmpty()) clipboardEmpty = true else onType(TextFieldValue(clip, TextRange(clip.length)))
                            }, modifier = Modifier.padding(end = 8.dp)) { Text(stringResource(R.string.paste), color = BentoColors.AccentGreenLight) }
                        }
                    },
                    field = it
                )
            }
        )
        // The last answer stays while the next one is looked up, so nothing jumps with every letter
        val current = found?.second?.takeIf { link != null }
        val (status, isProblem) = when {
            clipboardEmpty -> stringResource(R.string.clipboard_empty) to true
            parsed is LinkParser.Result.Unsupported -> stringResource(R.string.link_unsupported) to true
            showProblem && link == null -> stringResource(R.string.link_invalid) to true
            current is LinkHandler.App -> stringResource(R.string.link_opens_in, current.label) to false
            current == LinkHandler.Several -> stringResource(R.string.link_opens_several) to false
            current == LinkHandler.None -> stringResource(R.string.link_opens_nothing) to true
            else -> "" to false // A browser opens it, as anyone expects
        }
        Column(Modifier.animateContentSize()) {
            if (status.isNotEmpty()) {
                Text(
                    status, style = BentoTypography.bodyMedium, color = if (isProblem) BentoColors.Attention else BentoColors.TextLabel,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp)
                )
            }
            if (link != null) {
                Spacer(Modifier.height(16.dp))
                SheetField(
                    value = name ?: LinkParser.suggestName(link.uri),
                    onValueChange = { name = it },
                    label = stringResource(R.string.name),
                    onDone = ::add
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        PrimaryButton(
            // Still allowed when nothing opens it: the app may be installed later
            stringResource(
                when {
                    viewModel.isReplacing -> R.string.save
                    current == LinkHandler.None && link != null -> R.string.link_add_anyway
                    else -> R.string.link_add
                }
            ),
            onClick = ::add
        )
    }
}

/** How to reach a picked contact; each way chosen becomes an item of its own. */
@Composable
internal fun ContactSheet(viewModel: TriggersViewModel, contact: EditorSheet.Contact, onPickContact: () -> Unit) {
    val available by viewModel.contactActions.collectAsState()
    val digits = contact.number.count { it.isDigit() }
    TargetSheet(onDismiss = viewModel::closeSheet) {
        Text(
            if (contact.name.isBlank()) stringResource(R.string.contact_title_unnamed) else stringResource(R.string.contact_title, contact.name),
            style = BentoTypography.titleLarge, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(12.dp))
        available.forEach { action ->
            val needsCode = action.isMessenger && contact.e164 == null
            val detail = when {
                needsCode -> stringResource(R.string.contact_needs_code)
                action.isMessenger -> contact.e164.orEmpty()
                action == ContactAction.CALL -> stringResource(R.string.contact_call_hint)
                else -> ""
            }
            val isOn = action in contact.actions && !needsCode
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .toggleable(isOn, enabled = !needsCode, role = Role.Checkbox) { on ->
                        viewModel.updateContact { it.copy(actions = if (on) it.actions + action else it.actions - action) }
                    }
                    .alpha(if (needsCode) 0.6f else 1f).heightIn(min = 60.dp).padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ContactActionIcon(action, 40.dp, viewModel.cornerRadius)
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(stringResource(action.label), style = BentoTypography.labelButton, color = Color.White)
                    if (detail.isNotEmpty()) Text(detail, style = BentoTypography.bodyMedium, color = BentoColors.TextLabel)
                }
                Checkbox(
                    checked = isOn, onCheckedChange = null, enabled = !needsCode,
                    colors = CheckboxDefaults.colors(checkedColor = BentoColors.AccentGreen, checkmarkColor = Color.Black)
                )
            }
        }
        if (available.isEmpty()) {
            Text(stringResource(R.string.contact_no_ways), style = BentoTypography.bodyMedium, color = BentoColors.Attention)
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SheetField(
                contact.name, { value -> viewModel.updateContact { it.copy(name = value) } },
                stringResource(R.string.name), imeAction = ImeAction.Next
            )
            SheetField(
                contact.number, { value -> viewModel.updateContact { it.copy(number = value) } },
                stringResource(R.string.phone_number), keyboardType = KeyboardType.Phone
            )
        }
        TextButton(onClick = onPickContact) {
            Text(stringResource(R.string.contact_pick_another), color = BentoColors.AccentGreenLight)
        }
        Spacer(Modifier.height(8.dp))
        PrimaryButton(
            stringResource(if (viewModel.isReplacing) R.string.save else R.string.contact_add),
            onClick = viewModel::addContact,
            enabled = digits > 0 && contact.actions.any { it in available && (!it.isMessenger || contact.e164 != null) }
        )
    }
}
