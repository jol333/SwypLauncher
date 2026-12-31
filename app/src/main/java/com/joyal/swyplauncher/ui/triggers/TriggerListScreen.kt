package com.joyal.swyplauncher.ui.triggers

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.ContactAction
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.NormalizedPoint
import com.joyal.swyplauncher.domain.model.TargetProblem
import com.joyal.swyplauncher.ui.components.ContextMenuAction
import com.joyal.swyplauncher.ui.components.GenieContextMenu
import com.joyal.swyplauncher.ui.components.rememberGenieMenuAnimation
import com.joyal.swyplauncher.ui.targets.PrimaryButton
import com.joyal.swyplauncher.ui.targets.TargetIcon
import com.joyal.swyplauncher.ui.theme.BentoColors
import com.joyal.swyplauncher.ui.settings.BentoTypography
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val UNDO_VISIBLE_MS = 5_000L
private val CardShape = RoundedCornerShape(24.dp)
private val ListPadding = 16.dp
private val CardSpacing = 12.dp

@Composable
fun TriggerListScreen(viewModel: TriggersViewModel, kind: TriggerKind, pickers: SystemPickers, onBack: () -> Unit) {
    val triggers by viewModel.triggers.collectAsState()
    val problems by viewModel.problems.collectAsState()
    val undo by viewModel.undoDelete.collectAsState()
    LaunchedEffect(undo) {
        if (undo != null) {
            delay(UNDO_VISIBLE_MS)
            viewModel.dismissUndo()
        }
    }
    TriggerList(
        triggers = triggers,
        problems = problems,
        kind = kind,
        cornerRadius = viewModel.cornerRadius,
        canUndo = undo != null,
        onBack = onBack,
        onNew = { viewModel.create() },
        onEdit = viewModel::edit,
        onDelete = viewModel::delete,
        onUndo = { undo?.invoke() },
        onStarter = { word, starter ->
            viewModel.create(word, LaunchTarget.Settings("wifi").takeIf { starter == Starter.SETTINGS })
            when (starter) {
                Starter.SETTINGS -> Unit
                Starter.CONTACT -> pickers.pickContact()
                Starter.FILE -> pickers.pickFile(null)
            }
        }
    )
}

internal enum class Starter { SETTINGS, CONTACT, FILE }

@Composable
internal fun TriggerList(
    triggers: List<Trigger>,
    problems: Map<String, TargetProblem>,
    kind: TriggerKind,
    cornerRadius: Float,
    canUndo: Boolean,
    onBack: () -> Unit,
    onNew: () -> Unit,
    onEdit: (Trigger) -> Unit,
    onDelete: (Trigger) -> Unit,
    onUndo: () -> Unit,
    onStarter: (word: String, starter: Starter) -> Unit
) {
    val isWord = kind == TriggerKind.WORD
    Column(Modifier.fillMaxSize().background(BentoColors.BackgroundDark).statusBarsPadding().navigationBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = Color.White)
            }
            Text(
                stringResource(if (isWord) R.string.magic_words_title else R.string.gestures_title),
                style = BentoTypography.titleLarge, color = Color.White, modifier = Modifier.padding(start = 4.dp)
            )
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            // As many as GridCells.Adaptive has, but known here: a card is as tall as its row
            val minCardWidth = if (isWord) 300.dp else 156.dp
            val columns = ((maxWidth - ListPadding * 2 + CardSpacing) / (minCardWidth + CardSpacing)).toInt().coerceAtLeast(1)
            if (triggers.isEmpty()) {
                EmptyList(isWord, cornerRadius, onStarter)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(start = ListPadding, end = ListPadding, top = 8.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(CardSpacing),
                    verticalArrangement = Arrangement.spacedBy(CardSpacing),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(triggers, key = { _, trigger -> trigger.id }) { index, trigger ->
                        val rowStart = index - index % columns
                        val row = triggers.subList(rowStart, minOf(rowStart + columns, triggers.size))
                        TriggerCard(
                            trigger, row, problems, { onEdit(trigger) }, { onDelete(trigger) }, Modifier.animateItem()
                        )
                    }
                }
            }
            this@Column.AnimatedVisibility(
                visible = canUndo,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)
            ) {
                NoticePill(
                    message = stringResource(if (isWord) R.string.magic_word_deleted else R.string.gesture_deleted),
                    action = stringResource(R.string.undo),
                    onAction = onUndo
                )
            }
        }
        PrimaryButton(
            text = stringResource(if (isWord) R.string.new_shortcut else R.string.new_gesture),
            onClick = onNew,
            modifier = Modifier.align(Alignment.CenterHorizontally).widthIn(max = 520.dp).padding(16.dp)
        )
    }
}

/** One card of the list, as tall as the tallest in its [row]. */
@Composable
private fun TriggerCard(
    trigger: Trigger,
    row: List<Trigger>,
    problems: Map<String, TargetProblem>,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showMenu by remember { mutableStateOf(false) }
    val broken = trigger.targets.count { it.key in problems }
    val summary = cardSummary(trigger, problems)
    val isWord = trigger.strokes.isEmpty()
    val name = if (isWord) trigger.word else stringResource(R.string.gesture_drawing)
    val description = stringResource(R.string.trigger_shows, name, summary)
    val editLabel = stringResource(R.string.edit)
    val deleteLabel = stringResource(R.string.delete)

    Box(modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .background(BentoColors.CardBackground)
                .border(1.dp, BentoColors.BorderLight, CardShape)
                .combinedClickable(
                    onClickLabel = editLabel, onClick = onEdit, onLongClickLabel = null, onLongClick = { showMenu = true }
                )
                .semantics {
                    contentDescription = description
                    customActions = listOf(CustomAccessibilityAction(deleteLabel) { onDelete(); true })
                }
        ) {
            if (isWord) {
                TypedWord(trigger.word, 28.sp, Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp).clearAndSetSemantics {})
            } else {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1.25f).padding(6.dp).clip(RoundedCornerShape(19.dp)).background(InkPaper),
                    contentAlignment = Alignment.Center
                ) { InkPreview(trigger.strokes, 5.dp, Modifier.fillMaxSize().padding(22.dp)) }
            }
            Column(
                Modifier
                    .padding(horizontal = if (isWord) 20.dp else 14.dp)
                    .padding(top = if (isWord) 14.dp else 8.dp, bottom = 16.dp)
                    .clearAndSetSemantics {}
            ) {
                MiniTargets(trigger.targets, problems, max = if (isWord) 6 else 4)
                Spacer(Modifier.height(10.dp))
                Box {
                    // The cards beside it differ only in this text: theirs, unseen, makes it as tall
                    row.forEach { if (it.id != trigger.id) SummaryText(cardSummary(it, problems), isWord, Modifier.alpha(0f)) }
                    SummaryText(summary, isWord, color = if (broken > 0) BentoColors.Attention else BentoColors.TextLabel)
                }
            }
        }
        if (showMenu) {
            val genie = rememberGenieMenuAnimation { showMenu = false }
            GenieContextMenu(
                genie = genie,
                actions = listOf(
                    ContextMenuAction(editLabel, Icons.Outlined.Edit) { onEdit(); genie.dismiss() },
                    ContextMenuAction(deleteLabel, Icons.Outlined.Delete, isDestructive = true) { onDelete(); genie.dismiss() }
                ),
                iconActions = emptyList()
            )
        }
    }
}

@Composable
private fun cardSummary(trigger: Trigger, problems: Map<String, TargetProblem>): String {
    val broken = trigger.targets.count { it.key in problems }
    return if (broken > 0) pluralStringResource(R.plurals.items_need_a_fix, broken, broken) else targetsSummary(trigger.targets)
}

@Composable
private fun SummaryText(text: String, isWord: Boolean, modifier: Modifier = Modifier, color: Color = BentoColors.TextLabel) {
    Text(
        text, style = BentoTypography.bodyMedium, color = color, maxLines = if (isWord) 1 else 2,
        overflow = TextOverflow.Ellipsis, modifier = modifier
    )
}

@Composable
private fun EmptyList(isWord: Boolean, cornerRadius: Float, onStarter: (String, Starter) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        val wifiWord = stringResource(R.string.starter_settings_word)
        TriggerDemo(isWord, wifiWord, cornerRadius)
        Spacer(Modifier.height(32.dp))
        Text(
            stringResource(if (isWord) R.string.no_shortcuts_yet else R.string.no_gestures_yet),
            style = BentoTypography.titleLarge, color = Color.White, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(if (isWord) R.string.shortcuts_empty_desc else R.string.gestures_empty_desc),
            style = BentoTypography.bodyMedium, color = BentoColors.TextSecondary, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp)
        )
        if (isWord) {
            Spacer(Modifier.height(28.dp))
            Column(Modifier.widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StarterRow(wifiWord, stringResource(R.string.starter_settings)) { onStarter(wifiWord, Starter.SETTINGS) }
                val home = stringResource(R.string.starter_contact_word)
                StarterRow(home, stringResource(R.string.starter_contact)) { onStarter(home, Starter.CONTACT) }
                val notes = stringResource(R.string.starter_file_word)
                StarterRow(notes, stringResource(R.string.starter_file)) { onStarter(notes, Starter.FILE) }
            }
        }
    }
}

@Composable
private fun StarterRow(word: String, action: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(BentoColors.CardBackground)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TypedWord(word, 18.sp, Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(
            action, style = BentoTypography.bodyMedium, color = BentoColors.TextSecondary, textAlign = TextAlign.End,
            modifier = Modifier.weight(1.2f)
        )
    }
}

/** Plays once: a word types itself (or a shape draws itself) and what it shows pops up under it. */
@Composable
private fun TriggerDemo(isWord: Boolean, word: String, cornerRadius: Float) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(350)
        progress.animateTo(1f, tween(900, easing = LinearEasing))
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics {}) {
        Box(Modifier.height(76.dp), contentAlignment = Alignment.Center) {
            if (isWord) {
                // Whole letters: some scripts build one out of several characters
                TypedWord(if (progress.value < 1f) word.take((word.length * progress.value).toInt()) else word, 44.sp)
            } else {
                InkPreview(
                    listOf(DemoShape), 5.dp,
                    Modifier.size(72.dp).drawWithContent {
                        clipRect(right = size.width * progress.value) { this@drawWithContent.drawContent() }
                    }
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.height(48.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            DemoTargets.forEachIndexed { index, target ->
                AnimatedVisibility(progress.value == 1f, enter = fadeIn(tween(200, index * 80)) + scaleIn(tween(260, index * 80), 0.7f)) {
                    TargetIcon(target, 48.dp, cornerRadius)
                }
            }
        }
    }
}

private val DemoTargets = listOf(
    LaunchTarget.Settings("wifi"),
    LaunchTarget.Contact("Amma", "", null, ContactAction.CALL),
    LaunchTarget.File("", "a.pdf", null)
)

private val DemoShape = List(64) { i ->
    val t = i / 63f * 2 * PI
    // An infinity sign
    val scale = 1 / (1 + sin(t) * sin(t))
    NormalizedPoint((0.5 + 0.5 * cos(t) * scale).toFloat(), (0.5 + 0.7 * sin(t) * cos(t) * scale).toFloat())
}
