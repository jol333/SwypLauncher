package com.joyal.swyplauncher.util

import com.joyal.swyplauncher.domain.model.ContactAction
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.MagicWord
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stores what magic words and gestures open as JSON. One bad entry never costs the others: a
 * target that can't be read becomes [LaunchTarget.Unknown] and is written back unchanged.
 */
object LaunchTargetCodec {

    fun encodeTargets(targets: List<LaunchTarget>): JSONArray =
        JSONArray().apply { targets.forEach { put(encode(it)) } }

    fun decodeTargets(array: JSONArray): List<LaunchTarget> =
        (0 until array.length())
            .mapNotNull { i -> array.optJSONObject(i)?.let(::decode) }
            .distinctBy { it.key } // also the result grid's item key, which must not repeat

    fun encodeWords(words: List<MagicWord>): String =
        JSONArray().apply {
            words.forEach { word ->
                put(JSONObject().put("word", word.word).put("targets", encodeTargets(word.targets)))
            }
        }.toString()

    /** Null when [json] isn't readable at all. */
    fun decodeWords(json: String): List<MagicWord>? {
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return null
        return (0 until array.length()).mapNotNull { i ->
            val entry = array.optJSONObject(i) ?: return@mapNotNull null
            val word = entry.optString("word").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            MagicWord(word, entry.optJSONArray("targets")?.let(::decodeTargets).orEmpty())
        }
    }

    /**
     * Magic words from before they could open more than apps and app shortcuts, which were kept in
     * two separate maps. A word in both, or in two spellings of the same letters, becomes one.
     */
    fun fromLegacy(
        apps: Map<String, Set<String>>,
        shortcuts: Map<String, Set<String>>
    ): List<MagicWord> {
        val merged = LinkedHashMap<String, MagicWord>()
        fun add(word: String, targets: List<LaunchTarget>) {
            val name = word.trim()
            if (name.isEmpty() || targets.isEmpty()) return
            val existing = merged[name.lowercase()]
            merged[name.lowercase()] = MagicWord(
                existing?.word ?: name,
                (existing?.targets.orEmpty() + targets).distinctBy { it.key }
            )
        }
        apps.forEach { (word, ids) ->
            add(word, ids.filter { it.isNotBlank() }.map { LaunchTarget.App(it) })
        }
        shortcuts.forEach { (word, ids) -> add(word, ids.map { LaunchTarget.Shortcut(it) }) }
        return merged.values.toList()
    }

    private fun encode(target: LaunchTarget): JSONObject = when (target) {
        is LaunchTarget.App -> kind("app").put("id", target.id).put("label", target.label)
        is LaunchTarget.Shortcut -> kind("shortcut").put("id", target.id)
            .put("label", target.label).put("app", target.appLabel)
        is LaunchTarget.Link -> kind("link").put("uri", target.uri).put("name", target.name)
            .putOpt("package", target.handlerPackage).putOpt("app", target.handlerLabel)
        is LaunchTarget.Settings -> kind("settings").put("id", target.id)
        is LaunchTarget.Contact -> kind("contact").put("name", target.name)
            .put("number", target.number).putOpt("e164", target.e164).put("action", target.action.id)
        is LaunchTarget.File -> kind("file").put("uri", target.uri).put("name", target.name)
            .putOpt("mime", target.mimeType).put("file", target.fileName)
        is LaunchTarget.Unknown ->
            runCatching { JSONObject(target.raw) }.getOrElse { JSONObject() }
    }

    private fun decode(json: JSONObject): LaunchTarget = runCatching {
        when (json.optString("kind")) {
            "app" -> LaunchTarget.App(json.getString("id"), json.optString("label"))
            "shortcut" -> LaunchTarget.Shortcut(
                json.getString("id"), json.optString("label"), json.optString("app")
            )
            "link" -> LaunchTarget.Link(
                json.getString("uri"), json.getString("name"),
                json.stringOrNull("package"), json.stringOrNull("app")
            )
            "settings" -> LaunchTarget.Settings(json.getString("id"))
            "contact" -> ContactAction.fromId(json.getString("action"))?.let { action ->
                LaunchTarget.Contact(
                    json.getString("name"), json.getString("number"), json.stringOrNull("e164"), action
                )
            }
            "file" -> LaunchTarget.File(
                json.getString("uri"), json.getString("name"), json.stringOrNull("mime"), json.optString("file")
            )
            else -> null
        }
    }.getOrNull() ?: LaunchTarget.Unknown(json.toString())

    private fun kind(kind: String) = JSONObject().put("kind", kind)

    private fun JSONObject.stringOrNull(name: String): String? =
        optString(name).takeIf { it.isNotEmpty() }
}
