package com.joyal.swyplauncher.ui.welcome

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.util.CurrencyData
import com.joyal.swyplauncher.util.UnitUtil
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Currency
import java.util.Locale

/** What the story asks Swyp, in the person's own money and with a city that isn't theirs. */
internal data class StoryExamples(
    /** "Dinner was ₹2,400.", written as "2400÷3", which is "₹800 each" */
    val bill: String,
    val share: String,
    val sum: String,
    /** A price in foreign money, and what to type to see it in one's own */
    val price: String,
    val money: String,
    val nativeCode: String,
    val foreignCode: String,
    val city: String,
    val timeQuestion: String,
    /** The package of the phone's calendar app */
    val calendarPackage: String?
) {
    companion object {
        // Split three ways, so all of them are multiples of three. Roughly a dinner for three.
        private val bills = mapOf(
            "INR" to 2_400, "JPY" to 8_400, "CNY" to 240, "HKD" to 480, "KRW" to 84_000, "MXN" to 840,
            "BRL" to 240, "ZAR" to 840, "RUB" to 4_200, "AED" to 240, "SAR" to 240, "TRY" to 2_400,
            "THB" to 840, "IDR" to 480_000, "PHP" to 2_400, "VND" to 840_000, "PLN" to 240, "SEK" to 840,
            "NOK" to 840, "DKK" to 480, "ILS" to 240, "EGP" to 2_400, "PKR" to 8_400, "BDT" to 2_400,
            "LKR" to 8_400, "UAH" to 2_400, "NGN" to 48_000, "KES" to 4_200, "ARS" to 84_000,
            "CLP" to 48_000, "COP" to 240_000
        )
        private const val DEFAULT_BILL = 84

        /**
         * [nativeCode] is the currency the converter treats as the person's own: from the SIM or
         * network country, else the phone's region. No permission and no location. Not for the main thread.
         */
        fun create(context: Context, nativeCode: String): StoryExamples {
            val bill = bills[nativeCode] ?: DEFAULT_BILL
            val foreignCode = if (nativeCode == "USD") "EUR" else "USD"

            // Written the way the person's country writes it ("₹2,400", "84 €")
            val language = context.resources.configuration.locales[0]
            val country = UnitUtil.detectRegion(context).country
            val locale = runCatching {
                Locale.Builder().setLanguage(language.language).setRegion(country).build()
            }.getOrDefault(language)
            fun format(amount: Int, code: String): String = runCatching {
                NumberFormat.getCurrencyInstance(locale).run {
                    currency = Currency.getInstance(code)
                    maximumFractionDigits = 0
                    format(amount)
                }
            }.getOrElse { "${CurrencyData.getByCode(code)?.symbol.orEmpty()}$amount" }

            // Tokyo, unless the clocks there show the same time
            val now = Instant.now()
            val offset = ZoneId.systemDefault().rules.getOffset(now)
            val isTokyoTime = offset == ZoneId.of("Asia/Tokyo").rules.getOffset(now)
            return StoryExamples(
                bill = format(bill, nativeCode),
                share = format(bill / 3, nativeCode),
                sum = "$bill÷3",
                price = format(100, foreignCode),
                money = "100 $foreignCode to $nativeCode",
                nativeCode = nativeCode,
                foreignCode = foreignCode,
                city = context.getString(if (isTokyoTime) R.string.welcome_city_new_york else R.string.welcome_city_tokyo),
                timeQuestion = if (isTokyoTime) "time in New York" else "time in Tokyo",
                calendarPackage = runCatching {
                    context.packageManager
                        .resolveActivity(
                            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR),
                            PackageManager.MATCH_DEFAULT_ONLY
                        )
                        ?.activityInfo?.packageName
                }.getOrNull()
            )
        }
    }
}
