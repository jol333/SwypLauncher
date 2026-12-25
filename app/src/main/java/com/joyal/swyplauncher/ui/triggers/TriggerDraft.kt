package com.joyal.swyplauncher.ui.triggers

import com.joyal.swyplauncher.domain.model.CustomGesture
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.NormalizedPoint
import com.joyal.swyplauncher.domain.model.TriggerRef
import com.joyal.swyplauncher.util.GestureRecognizer
import com.joyal.swyplauncher.util.LaunchTargetCodec
import org.json.JSONArray
import org.json.JSONObject

enum class TriggerKind { WORD, GESTURE }

/** A magic word or gesture in the list: the same thing to the UI, but for how it is set off. */
data class Trigger(
    val ref: TriggerRef,
    val targets: List<LaunchTarget>,
    val word: String = "",
    val strokes: List<List<NormalizedPoint>> = emptyList()
) {
    val id: String
        get() = when (ref) {
            is TriggerRef.Word -> "word:${ref.word}"
            is TriggerRef.Gesture -> "gesture:${ref.id}"
        }
}

/**
 * What the editor is working on. Kept as text in the saved state, so that it survives rotation and
 * the process being killed behind a system picker.
 */
data class TriggerDraft(
    val kind: TriggerKind,
    /** The magic word or gesture being edited; null for a new one. */
    val original: TriggerRef? = null,
    val word: String = "",
    /** The drawn shape, as a gesture without targets. */
    val shape: CustomGesture? = null,
    val targets: List<LaunchTarget> = emptyList()
) {
    fun toJson(): String = JSONObject()
        .put("kind", kind.name)
        .putOpt("originalWord", (original as? TriggerRef.Word)?.word)
        .putOpt("originalGesture", (original as? TriggerRef.Gesture)?.id)
        .put("word", word)
        .putOpt("shape", shape?.let(::shapeToJson))
        .put("targets", LaunchTargetCodec.encodeTargets(targets))
        .toString()

    companion object {
        fun fromJson(json: String): TriggerDraft? = runCatching {
            val obj = JSONObject(json)
            TriggerDraft(
                kind = TriggerKind.valueOf(obj.getString("kind")),
                original = when {
                    obj.has("originalWord") -> TriggerRef.Word(obj.getString("originalWord"))
                    obj.has("originalGesture") -> TriggerRef.Gesture(obj.getString("originalGesture"))
                    else -> null
                },
                word = obj.optString("word"),
                shape = obj.optString("shape").ifEmpty { null }?.let(::shapeFromJson),
                targets = LaunchTargetCodec.decodeTargets(obj.optJSONArray("targets") ?: JSONArray())
            )
        }.getOrNull()

        fun shapeToJson(shape: CustomGesture): String = GestureRecognizer.serialize(listOf(shape))

        fun shapeFromJson(json: String): CustomGesture? = GestureRecognizer.deserialize(json).firstOrNull()
    }
}

/** [mine] with what [theirs] added, removed or renamed since [before], the list both started from. */
internal fun mergeEdits(
    before: List<LaunchTarget>, mine: List<LaunchTarget>, theirs: List<LaunchTarget>
): List<LaunchTarget> {
    val old = before.associateBy { it.key }
    val new = theirs.associateBy { it.key }
    val kept = mine.mapNotNull { target ->
        when {
            target.key !in old -> target
            target == old[target.key] -> new[target.key]
            else -> target.takeIf { it.key in new }
        }
    }
    val own = kept.mapTo(HashSet()) { it.key }
    return kept + theirs.filter { it.key !in old && it.key !in own }
}
