package com.joyal.swyplauncher.util

/**
 * Turns what someone types or pastes ("github.com", share text with a link in it, "spotify:…")
 * into a link that can be opened.
 */
object LinkParser {

    sealed interface Result {
        /** [packageName] is the app an "intent:" link names. */
        data class Link(val uri: String, val packageName: String? = null) : Result
        data object NotALink : Result
        /** A link, but of a kind another app can't open for us (a file path, a script…). */
        data object Unsupported : Result
    }

    private const val MAX_LENGTH = 4_096

    // file/content: no other app could read it through us. The rest only mean something inside a
    // browser or to the system.
    private val UNSUPPORTED_SCHEMES = setOf(
        "file", "content", "javascript", "data", "about", "blob", "view-source", "chrome",
        "filesystem", "package", "android.resource", "android-app"
    )

    private val INVISIBLE = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2069\\uFEFF]")
    private val WEB_IN_TEXT = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
    private val SCHEME_IN_TEXT = Regex("(?<![A-Za-z0-9])[A-Za-z][A-Za-z0-9+.-]*://\\S+")
    private val SCHEME = Regex("^([A-Za-z][A-Za-z0-9+.-]*):(.+)$", RegexOption.DOT_MATCHES_ALL)
    private val EMAIL = Regex("^[^\\s@/:]+@[^\\s@/:]+\\.[^\\s@/:]{2,}$")
    private val LOCAL_HOST = Regex("^(localhost|\\d{1,3}(\\.\\d{1,3}){3})(:\\d+)?([/?#].*)?$", RegexOption.IGNORE_CASE)
    private val DOMAIN = Regex("^[\\p{L}\\p{M}\\p{N}_-]+(\\.[\\p{L}\\p{M}\\p{N}_-]+)*\\.[\\p{L}\\p{M}][\\p{L}\\p{M}\\p{N}-]+\\.?(:\\d+)?([/?#].*)?$")

    fun parse(input: String): Result {
        val text = input.replace(INVISIBLE, "").trim().trimWrapping()
        if (text.isEmpty() || text.length > MAX_LENGTH) return Result.NotALink
        return pickOut(text)?.let(::parseSingle) ?: Result.NotALink
    }

    /**
     * What a link field holds after [input] was typed or pasted over [before]: never a space. Of
     * several words added at once (share text) only the link stays.
     */
    fun withoutSpaces(input: String, before: String = ""): String {
        if (input.none { it.isWhitespace() }) return input
        val start = input.commonPrefixWith(before)
        val end = input.drop(start.length).commonSuffixWith(before.drop(start.length))
        val added = input.substring(start.length, input.length - end.length).trim()
        return start + (pickOut(added) ?: added.filterNot { it.isWhitespace() }) + end
    }

    /** The link in [text], as it is written there; null if several words have none. */
    private fun pickOut(text: String): String? {
        if (text.none { it.isWhitespace() }) return text

        // Several words: usually share text around a link
        (WEB_IN_TEXT.find(text) ?: SCHEME_IN_TEXT.find(text))?.let { return it.value.trimWrapping() }
        // "geo:0,0?q=Eiffel Tower": the spaces belong to the link
        SCHEME.find(text)?.let { match ->
            val (scheme, rest) = match.destructured
            if (!rest.first().isWhitespace() && '\n' !in text) {
                return "$scheme:${rest.replace(Regex("\\s"), "%20")}"
            }
        }
        return text.split(Regex("\\s+")).asSequence()
            .map { it.trimWrapping() }
            .firstOrNull { DOMAIN.matches(it) }
    }

    // "+1 555 123 4567 x12", "… ext. 12", "… #12" and pauses ("…,12" or "…;12")
    private val PHONE_EXTENSION = Regex("(?<=[\\d)])(\\s*[,;].*|\\s*(ext(ension)?|extn|x)[.:\\s]*\\d+\\s*|\\s+#\\s*\\d+\\s*)$", RegexOption.IGNORE_CASE)

    /** A phone [number] without the part that is dialed after the call is answered. */
    fun withoutExtension(number: String): String = number.replace(PHONE_EXTENSION, "").trim()

    /** [number] without its separators if it starts with a country code ("+44 7700 900123"), else null. */
    fun asFullNumber(number: String): String? {
        val digits = number.trim().removePrefix("+").filterNot { it in " -.()/\u00A0" }
        return "+$digits".takeIf {
            // "+49 (0) 151…": the zero is only dialed within the country
            number.trim().startsWith("+") && "(0)" !in number && digits.length in 8..15 && digits.all { it in '0'..'9' }
        }
    }

    /** A short name for [uri]: the site for web links, else what follows the scheme. */
    fun suggestName(uri: String): String {
        val scheme = uri.substringBefore(':').lowercase()
        val rest = uri.substringAfter(':').removePrefix("//")
        val name = when (scheme) {
            "http", "https" -> hostOf(uri).removePrefix("www.")
            "mailto", "tel", "sms", "smsto" -> rest.substringBefore('?')
            else -> scheme.replaceFirstChar { it.uppercase() }
        }
        return name.ifBlank { scheme }.take(60)
    }

    /** The host of a web link, without a port or user info. */
    fun hostOf(uri: String): String = uri.substringAfter("://")
        .takeWhile { it != '/' && it != '?' && it != '#' }
        .substringAfterLast('@').substringBefore(':')

    private fun parseSingle(text: String): Result {
        if (LOCAL_HOST.matches(text)) return Result.Link("http://$text")
        val match = SCHEME.find(text)
        // "example.com:8080/x" is a site with a port, not a scheme with a dot in it
        val isHostWithPort = match != null && '.' in match.groupValues[1] &&
            match.groupValues[2].first().isDigit() && DOMAIN.matches(text)
        if (match != null && !isHostWithPort) {
            return parseWithScheme(match.groupValues[1].lowercase(), match.groupValues[2])
        }
        return when {
            EMAIL.matches(text) -> Result.Link("mailto:$text")
            DOMAIN.matches(text) -> parseWithScheme("https", "//$text")
            else -> Result.NotALink
        }
    }

    private fun parseWithScheme(scheme: String, rest: String): Result = when (scheme) {
        in UNSUPPORTED_SCHEMES -> Result.Unsupported
        "intent" -> parseIntentLink(rest)
        "http", "https" -> {
            // The host is matched case-sensitively against the links apps say they open
            val body = rest.trimStart('/')
            val host = body.takeWhile { it != '/' && it != '?' && it != '#' }
            if (hostOf("$scheme://$body").isBlank()) Result.NotALink
            else Result.Link("$scheme://${host.lowercase()}${body.substring(host.length)}")
        }
        else -> if (rest.trim('/').isBlank()) {
            // "spotify://" on its own opens some apps; "word:" is just text
            if (rest.startsWith("//")) Result.Link("$scheme:$rest") else Result.NotALink
        } else Result.Link("$scheme:$rest")
    }

    /**
     * "intent://host/path#Intent;scheme=x;package=y;end", as copied from web pages. Only the link
     * and the app's name are taken out of it: the rest could make us start arbitrary activities.
     */
    private fun parseIntentLink(rest: String): Result {
        val data = rest.substringBefore("#Intent;", missingDelimiterValue = "")
        val fields = rest.substringAfter("#Intent;", missingDelimiterValue = "").split(';')
            .mapNotNull { field -> field.split('=', limit = 2).takeIf { it.size == 2 } }
            .associate { it[0] to it[1] }
        val action = fields["action"]
        val scheme = fields["scheme"]?.lowercase()
        if (data.trim('/').isBlank() || scheme.isNullOrBlank() || scheme == "intent" ||
            (action != null && action != "android.intent.action.VIEW")
        ) return Result.Unsupported
        return when (val link = parseWithScheme(scheme, data)) {
            is Result.Link -> link.copy(packageName = fields["package"]?.takeIf { it.isNotBlank() })
            else -> Result.Unsupported
        }
    }

    // Quotes, brackets and sentence punctuation around a pasted link. A closing bracket stays when
    // it closes one inside the link (Wikipedia's "Foo_(bar)").
    private fun String.trimWrapping(): String {
        var text = trimStart('"', '\'', '<', '(', '[', '“', '‘', '«')
        while (text.isNotEmpty()) {
            val last = text.last()
            val wraps = when (last) {
                '"', '\'', '>', '”', '’', '»', ',', '.', ';', '!' -> true
                ')' -> text.count { it == ')' } > text.count { it == '(' }
                ']' -> text.count { it == ']' } > text.count { it == '[' }
                else -> false
            }
            if (!wraps) break
            text = text.dropLast(1)
        }
        return text
    }
}
