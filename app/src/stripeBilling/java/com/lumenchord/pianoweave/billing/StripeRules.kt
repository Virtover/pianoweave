package com.lumenchord.pianoweave.billing

import com.lumenchord.pianoweave.plural
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.AppLanguage
import com.google.gson.JsonElement
import com.lumenchord.pianoweave.api.ServerErrors
import com.lumenchord.pianoweave.api.ServerOffer
import com.lumenchord.pianoweave.api.ServerSubscriptionPlan
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import retrofit2.HttpException
import java.util.Currency
import java.util.Locale

/** Stripe's own rules: which pages may be opened, how prices read, and what the server's refusals say. */

private val PAYMENT_HOSTS = setOf("checkout.stripe.com", "billing.stripe.com")

/**
 * [url] if it is a payment page the app may open: https on one of Stripe's own hosts, with nothing in it that a
 * browser could read differently from this check. Null otherwise, whoever sent it.
 */
fun trustedPaymentUrl(url: String?): String? {
    if (url.isNullOrEmpty() || url.any { it <= ' ' || it > '~' || it == '\\' }) return null
    if (!url.startsWith("https://")) return null
    val parsed = url.toHttpUrlOrNull() ?: return null
    return url.takeIf {
        parsed.isHttps && parsed.host in PAYMENT_HOSTS && parsed.port == 443 &&
            parsed.username.isEmpty() && parsed.password.isEmpty()
    }
}

private val ZERO_DECIMAL = setOf(
    "BIF", "CLP", "DJF", "GNF", "JPY", "KMF", "KRW", "MGA", "PYG", "RWF", "VND", "VUV", "XAF", "XOF", "XPF"
)
private val THREE_DECIMAL = setOf("BHD", "JOD", "KWD", "OMR", "TND")

/**
 * A price from the smallest unit Stripe counts [currency] in ("18.99 PLN" for 1899 "pln", in [locale]'s number
 * format). Null without a price or with a currency the device doesn't know.
 */
fun minorPrice(priceMinor: Long?, currency: String?, locale: Locale = APP_LOCALE): String? {
    if (priceMinor == null || priceMinor < 0 || currency == null) return null
    val code = currency.trim().uppercase(Locale.ROOT)
    val unitMicros = when (code) {
        in ZERO_DECIMAL -> 1_000_000L
        in THREE_DECIMAL -> 1_000L
        else -> 10_000L
    }
    return formatMoney(priceMinor * unitMicros, code, locale)
}

/** The server's `prices`: lowercase currency to minor amount. Entries that aren't a currency code and a whole amount are left out. */
fun readPrices(prices: JsonElement?): Map<String, Long> {
    if (prices == null || !prices.isJsonObject) return emptyMap()
    return prices.asJsonObject.entrySet().mapNotNull { (key, value) ->
        val code = key.trim().lowercase(Locale.ROOT).takeIf { k -> k.length == 3 && k.all { it in 'a'..'z' } }
        val amount = runCatching {
            value.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asBigDecimal?.longValueExact()
        }.getOrNull()?.takeIf { it >= 0 }
        if (code != null && amount != null) code to amount else null
    }.toMap()
}

/** A price as the shop shows it; [requestCurrency] is what checkout asks to be charged in (null: the price's own). */
data class ShownPrice(val minor: Long, val currency: String, val requestCurrency: String?)

/** The device's region's currency, lowercase; null where it has none the device knows. */
fun regionCurrency(locale: Locale = AppLanguage.phone()): String? =
    runCatching { Currency.getInstance(Locale.Builder().setRegion(locale.country).build()).currencyCode.lowercase(Locale.ROOT) }.getOrNull()

/**
 * The price to show and charge: in the region's currency where the server charges it, otherwise the price's own.
 * Null without a price.
 */
fun shownPrice(prices: JsonElement?, priceMinor: Long?, currency: String?, region: String? = regionCurrency()): ShownPrice? {
    val all = readPrices(prices)
    val inRegion = region?.let { all[it] }
    if (region != null && inRegion != null) return ShownPrice(inRegion, region, region)
    if (priceMinor == null || currency.isNullOrBlank()) return null
    val own = currency.trim().lowercase(Locale.ROOT)
    // An older server has no `prices` and takes no currency
    return ShownPrice(priceMinor, own, own.takeIf { it in all })
}

fun ShownPrice.text(locale: Locale = APP_LOCALE): String? = minorPrice(minor, currency, locale)

fun ServerOffer.shownPrice(region: String? = regionCurrency()): ShownPrice? = shownPrice(prices, priceMinor, currency, region)

fun ServerSubscriptionPlan.shownPrice(region: String? = regionCurrency()): ShownPrice? = shownPrice(prices, priceMinor, currency, region)

fun ServerOffer.priceText(locale: Locale = APP_LOCALE, region: String? = regionCurrency()): String? =
    shownPrice(region)?.text(locale)

/** The plan's period as ISO 8601 ("P1M"); null if it can't be read. */
val ServerSubscriptionPlan.billingPeriod: String?
    get() {
        val unit = when (interval?.trim()?.lowercase(Locale.ROOT)) {
            "day" -> "D"
            "week" -> "W"
            "month" -> "M"
            "year" -> "Y"
            else -> return null
        }
        return "P${intervalCount?.takeIf { it > 0 } ?: 1}$unit"
    }

fun ServerSubscriptionPlan.priceText(locale: Locale = APP_LOCALE, region: String? = regionCurrency()): String? =
    pricePerPeriod(shownPrice(region)?.text(locale), billingPeriod)

/** The credit packs worth showing: with a product, minutes and a price. */
fun usableOffers(offers: List<ServerOffer>?): List<ServerOffer> =
    offers.orEmpty().filter { (it.productId as String?)?.isNotBlank() == true && it.transcriptionMinutes > 0 && it.priceMinor != null }

/** A failed renewal payment, as the shop says it. */
val PAYMENT_ISSUE: String get() = str(R.string.stripe_payment_issue)

val BOUGHT_IN_PLAY_NOTE: String get() = str(R.string.stripe_bought_in_play)

/** The server's error codes. */
const val SUBSCRIPTION_ELSEWHERE = "subscription_elsewhere"
const val SUBSCRIPTION_EXISTS = "subscription_exists"
const val NO_STRIPE_CUSTOMER = "no_stripe_customer"
const val REQUEST_EXPIRED = "request_expired"

/** The token in hand is another account's than the purchase was started with: nothing was sent about it. */
class OtherAccountException : IllegalStateException()

/** What the server's refusal of a purchase, or of the page to manage one, says to the user. */
fun paymentErrorText(code: Int, errorCode: String?, retryAfterSeconds: Long?): String = when {
    errorCode == SUBSCRIPTION_ELSEWHERE -> str(R.string.stripe_err_elsewhere)
    errorCode == SUBSCRIPTION_EXISTS -> str(R.string.stripe_err_exists)
    errorCode == "no_subscription" -> str(R.string.stripe_err_no_subscription)
    errorCode == "change_unavailable" -> str(R.string.stripe_err_change_unavailable)
    errorCode == REQUEST_EXPIRED -> str(R.string.stripe_err_expired)
    errorCode == NO_STRIPE_CUSTOMER -> str(R.string.stripe_err_no_customer)
    code == 400 || code == 404 || code == 422 -> str(R.string.stripe_err_not_offered)
    code == 401 || code == 403 -> str(R.string.stripe_err_sign_in)
    code == 409 -> str(R.string.stripe_err_conflict)
    code == 429 -> tooManyTries(retryAfterSeconds)
    code == 502 || code == 504 -> str(R.string.stripe_err_unreachable)
    code == 503 -> str(R.string.stripe_err_switched_off)
    code >= 500 -> str(R.string.stripe_err_server)
    else -> str(R.string.stripe_err_refused, code)
}

fun paymentErrorText(e: HttpException): String =
    paymentErrorText(e.code(), ServerErrors.errorCode(ServerErrors.errorBody(e)), ServerErrors.retryAfterSeconds(e.response()?.headers()))

private fun tooManyTries(seconds: Long?): String {
    val s = seconds?.takeIf { it > 0 } ?: return str(R.string.stripe_err_too_many_later)
    if (s < 60) return plural(R.plurals.stripe_err_too_many_seconds, s.toInt())
    return plural(R.plurals.stripe_err_too_many_minutes, ((s + 59) / 60).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
}

/** What a confirmed payment says. */
fun paidText(isPlan: Boolean, creditedMinutes: Int?): String {
    val credited = creditedMinutes?.takeIf { it > 0 }
    return when {
        isPlan && credited != null -> plural(R.plurals.stripe_paid_plan_credited, credited)
        isPlan -> str(R.string.stripe_paid_plan)
        credited != null -> plural(R.plurals.stripe_paid_credited, credited)
        else -> str(R.string.stripe_paid)
    }
}
