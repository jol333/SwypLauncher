package com.joyal.swyplauncher.util

import android.content.Context
import java.util.Currency
import java.util.Locale

object CurrencyUtil {

    data class Parsed(val amount: Double, val from: String, val to: String)

    private val supportedCodes = CurrencyData.all.map { it.code }.toSet()

    // All (token, code) pairs sorted by length descending so longest match wins.
    // Skip single-letter symbols to avoid spurious matches (e.g., ZAR "R").
    private val tokenIndex: List<Pair<String, String>> by lazy {
        buildList {
            for (spec in CurrencyData.all) {
                add(spec.code.lowercase() to spec.code)
                val sym = spec.symbol.lowercase()
                if (sym.length > 1 || sym.any { !it.isLetter() }) add(sym to spec.code)
                for (alias in spec.aliases) add(alias.lowercase() to spec.code)
            }
        }.distinct().sortedByDescending { it.first.length }
    }

    // Returns native currency code from device locale, fallback USD.
    // Must source country from system (not app-overridden) — AppCompatDelegate per-app language
    // can strip country (e.g. "en-IN" → "en"), which then makes Currency.getInstance() fail.
    fun detectNativeCurrency(context: Context): String {
        val contextLocales = context.resources.configuration.locales
        val candidates = buildList {
            // SIM/network country first — language locale country (e.g. en_US) reflects
            phoneCountries(context).forEach { country ->
                runCatching { Locale.Builder().setRegion(country).build() }.onSuccess { add(it) }
            }
            addAll(systemLocales())
            for (i in 0 until contextLocales.size()) add(contextLocales.get(i))
            add(Locale.getDefault())
        }
        for (locale in candidates) {
            if (locale.country.isNullOrBlank()) continue
            val code = runCatching { Currency.getInstance(locale).currencyCode }.getOrNull() ?: continue
            if (code in supportedCodes) return code
        }
        return "USD"
    }

    // Attempts to parse input as a currency conversion expression
    fun tryParse(input: String, nativeCode: String): Parsed? {
        val (fromPart, toPart) = splitFromTo(cleanConversionQuery(input) ?: return null)

        val fromCurrency = findCurrency(fromPart, nativeCode) ?: return null
        val amount = findAmount(fromPart) ?: return null

        val toCurrency = if (toPart != null) {
            findCurrency(toPart, nativeCode) ?: return null
        } else {
            defaultTarget(fromCurrency, nativeCode)
        }

        if (fromCurrency == toCurrency) return null
        return Parsed(amount, fromCurrency, toCurrency)
    }

    private fun defaultTarget(from: String, native: String): String {
        return if (from == native) {
            if (native == "USD") "EUR" else "USD"
        } else native
    }

    private fun findCurrency(part: String, nativeCode: String): String? {
        val lower = part.lowercase()
        for ((token, code) in tokenIndex) {
            if (lower.containsToken(token)) {
                // Resolve ambiguous bare symbols with locale hint
                if (token == "$" || token == "¥" || token == "kr" || token == "r") {
                    return CurrencyData.resolveAmbiguousSymbol(token, nativeCode) ?: code
                }
                return code
            }
        }
        return null
    }

    // Convert amount from->to using a base->rate map (base currency typically USD or EUR)
    fun convert(amount: Double, from: String, to: String, base: String, rates: Map<String, Double>): Double? {
        val fromRate = if (from == base) 1.0 else rates[from] ?: return null
        val toRate = if (to == base) 1.0 else rates[to] ?: return null
        return amount / fromRate * toRate
    }
}
