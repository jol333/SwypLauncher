package com.joyal.swyplauncher.ui.triggers

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import com.joyal.swyplauncher.CustomGesturesActivity
import com.joyal.swyplauncher.ShortcutsActivity
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.TriggerRef
import com.joyal.swyplauncher.domain.repository.LaunchTargetRepository
import com.joyal.swyplauncher.domain.repository.ShortcutSearchRepository
import com.joyal.swyplauncher.ui.targets.LocalTargetLoader
import com.joyal.swyplauncher.ui.targets.TargetLoader
import com.joyal.swyplauncher.ui.theme.SwypLauncherTheme
import com.joyal.swyplauncher.util.LaunchTargetCodec
import javax.inject.Inject
import org.json.JSONArray

/** What an activity started just for the editor opens it with. */
sealed interface TriggerEditorRequest {
    /** A new magic word or gesture for [targets]. */
    data class New(val targets: List<LaunchTarget>) : TriggerEditorRequest

    /** [changeKey]: the item to choose something else for right away. */
    data class Edit(val ref: TriggerRef, val changeKey: String? = null) : TriggerEditorRequest
}

/**
 * The list of magic words or of gestures, or only their editor when started with an intent from
 * [editorIntent]: it then lies over whatever started it.
 *
 * The editor has to be an activity of its own, not a part of the assistant: that one finishes when
 * a system picker covers it, and the picked contact or file would have nowhere to go. It also gets
 * its own task, so that a draft can be left (to copy a link, say) and found again in Recents: the
 * assistant's task isn't listed there, and is cleared the next time the assistant opens. Results
 * don't cross tasks, so whoever opened it looks at [LaunchTargetRepository.triggerEdits] instead.
 */
abstract class TriggersActivity : AppCompatActivity() {

    protected abstract val kind: TriggerKind

    @Inject
    lateinit var targetRepository: LaunchTargetRepository

    @Inject
    lateinit var shortcutSearchRepository: ShortcutSearchRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val viewModel by viewModels<TriggersViewModel>()
        val request = readRequest(intent)
        viewModel.start(kind, request)
        setContent {
            SwypLauncherTheme {
                val loader = remember { TargetLoader(targetRepository, shortcutSearchRepository) }
                CompositionLocalProvider(LocalTargetLoader provides loader) {
                    TriggersScreen(
                        viewModel = viewModel,
                        kind = kind,
                        isEditorOnly = request != null,
                        // Once per launch, not again after rotation or process death
                        changeKey = (request as? TriggerEditorRequest.Edit)?.changeKey
                            ?.takeIf { savedInstanceState == null },
                        // A task that was only for the editor shouldn't stay in Recents
                        onClose = { if (request != null) finishAndRemoveTask() else finish() }
                    )
                }
            }
        }
    }

    private fun readRequest(intent: Intent): TriggerEditorRequest? {
        val word = intent.getStringExtra(EXTRA_WORD)
        val gestureId = intent.getStringExtra(EXTRA_GESTURE)
        val targets = intent.getStringExtra(EXTRA_TARGETS)
            ?.let { runCatching { LaunchTargetCodec.decodeTargets(JSONArray(it)) }.getOrNull() }
        val changeKey = intent.getStringExtra(EXTRA_CHANGE)
        return when {
            word != null -> TriggerEditorRequest.Edit(TriggerRef.Word(word), changeKey)
            gestureId != null -> TriggerEditorRequest.Edit(TriggerRef.Gesture(gestureId), changeKey)
            targets != null -> TriggerEditorRequest.New(targets)
            else -> null
        }
    }

    companion object {
        private const val EXTRA_WORD = "word"
        private const val EXTRA_GESTURE = "gesture"
        private const val EXTRA_TARGETS = "targets"
        private const val EXTRA_CHANGE = "change"

        fun editorIntent(context: Context, kind: TriggerKind, request: TriggerEditorRequest): Intent {
            val activity = when (kind) {
                TriggerKind.WORD -> ShortcutsActivity::class.java
                TriggerKind.GESTURE -> CustomGesturesActivity::class.java
            }
            // A document of its own: neither joins the task of the app's settings nor has them join it
            val intent = Intent(context, activity).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK
            )
            when (request) {
                is TriggerEditorRequest.New ->
                    intent.putExtra(EXTRA_TARGETS, LaunchTargetCodec.encodeTargets(request.targets).toString())
                is TriggerEditorRequest.Edit -> {
                    when (val ref = request.ref) {
                        is TriggerRef.Word -> intent.putExtra(EXTRA_WORD, ref.word)
                        is TriggerRef.Gesture -> intent.putExtra(EXTRA_GESTURE, ref.id)
                    }
                    intent.putExtra(EXTRA_CHANGE, request.changeKey)
                }
            }
            return intent
        }
    }
}
