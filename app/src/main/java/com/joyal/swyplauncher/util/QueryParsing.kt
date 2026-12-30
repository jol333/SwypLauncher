package com.joyal.swyplauncher.util

import android.content.Context
import android.content.res.Resources
import android.telephony.TelephonyManager
import java.util.Locale

// What the currency, unit and time-zone converters share: reading "convert 5 km to miles" apart, and
// telling which country the phone is from (no GPS).

private val amountRegex = Regex("[+-]?(\\d{1,3}(?:[,\\s]\\d{3})+(?:\\.\\d+)?|\\d+(?:\\.\\d+)?)")
private val splitRegex = Regex("\\b(into|to|in)\\b", RegexOption.IGNORE_CASE)
private val convertRegex = Regex("(?i)^\\s*convert\\s+")

/** [input] without a leading "convert"; null when nothing is left. */
internal fun cleanConversionQuery(input: String): String? =
    input.trim().replace(convertRegex, "").trim().ifBlank { null }

/** The parts around "to", "in" or "into". The second is null without one, or with nothing beside it. */
internal fun splitFromTo(text: String): Pair<String, String?> {
    val match = splitRegex.find(text) ?: return text to null
    val before = text.substring(0, match.range.first).trim()
    val after = text.substring(match.range.last + 1).trim()
    if (before.isBlank() || after.isBlank()) return text to null
    return before to after
}

internal fun findAmount(part: String): Double? =
    amountRegex.find(part)?.value?.replace(",", "")?.replace(" ", "")
        ?.toDoubleOrNull()?.takeIf { it.isFinite() }

/** Whether [query] has digits and no letters ("2", "1,000", "12+"): likely the start of a calculation. */
internal fun isJustNumbers(query: String): Boolean = query.any { it.isDigit() } && query.none { it.isLetter() }

/** contains() for a [token] of a lowercase query: one made of letters only matches as a whole word. */
internal fun String.containsToken(token: String): Boolean = when {
    token.isEmpty() -> false
    token.all { it.isLetter() || it.isWhitespace() } -> indexOfWord(token) >= 0
    else -> contains(token)
}

/**
 * Where [token] first stands on its own at or after [from], or -1: not right beside a character that
 * [joins] it to a longer word (a letter, unless said otherwise). Compared as plain text and not with
 * a Regex: every search goes through the hundreds of names the converters know, and building that
 * many patterns took longer than the search itself.
 */
internal inline fun String.indexOfWord(
    token: String,
    from: Int = 0,
    joins: (Char) -> Boolean = { it.isLetter() }
): Int {
    var start = indexOf(token, from)
    while (start >= 0) {
        val end = start + token.length
        if ((start == 0 || !joins(this[start - 1])) && (end == length || !joins(this[end]))) return start
        start = indexOf(token, start + 1)
    }
    return -1
}

/** ISO codes of the SIM's country, then of the network the phone is on; what is unknown is left out. */
internal fun phoneCountries(context: Context): List<String> = runCatching {
    val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    listOfNotNull(telephony?.simCountryIso, telephony?.networkCountryIso)
        .filter { it.isNotBlank() }.map { it.uppercase() }
}.getOrDefault(emptyList())

/** The system's languages, not the one picked for this app (which can lack a country). */
internal fun systemLocales(): List<Locale> = runCatching {
    val locales = Resources.getSystem().configuration.locales
    List(locales.size()) { locales.get(it) }
}.getOrDefault(emptyList())

/** Every country the phone may be from, the likeliest first. */
internal fun likelyCountries(context: Context): List<String> =
    phoneCountries(context) + (systemLocales() + Locale.getDefault())
        .map { it.country }.filter { it.isNotBlank() }.map { it.uppercase() }
