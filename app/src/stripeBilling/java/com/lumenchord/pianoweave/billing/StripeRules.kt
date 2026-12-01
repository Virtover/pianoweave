package com.lumenchord.pianoweave.billing

import com.lumenchord.pianoweave.api.ServerErrors
import com.lumenchord.pianoweave.api.ServerOffer
import com.lumenchord.pianoweave.api.ServerSubscriptionPlan
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import retrofit2.HttpException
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
fun minorPrice(priceMinor: Long?, currency: String?, locale: Locale = Locale.getDefault()): String? {
    if (priceMinor == null || priceMinor < 0 || currency == null) return null
    val code = currency.trim().uppercase(Locale.ROOT)
    val unitMicros = when (code) {
        in ZERO_DECIMAL -> 1_000_000L
        in THREE_DECIMAL -> 1_000L
        else -> 10_000L
    }
    return formatMoney(priceMinor * unitMicros, code, locale)
}

fun ServerOffer.priceText(locale: Locale = Locale.getDefault()): String? = minorPrice(priceMinor, currency, locale)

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

fun ServerSubscriptionPlan.priceText(locale: Locale = Locale.getDefault()): String? =
    pricePerPeriod(minorPrice(priceMinor, currency, locale), billingPeriod)

/** The credit packs worth showing: with a product, minutes and a price. */
fun usableOffers(offers: List<ServerOffer>?): List<ServerOffer> =
    offers.orEmpty().filter { (it.productId as String?)?.isNotBlank() == true && it.transcriptionMinutes > 0 && it.priceMinor != null }

/** A failed renewal payment, as the shop says it. */
const val PAYMENT_ISSUE = "Payment issue — update your payment details"

const val BOUGHT_IN_PLAY_NOTE =
    "Your plan was bought through Google Play. To change or cancel it, use Google Play; it can't be changed here."

/** The server's error codes. */
const val SUBSCRIPTION_ELSEWHERE = "subscription_elsewhere"
const val SUBSCRIPTION_EXISTS = "subscription_exists"
const val NO_STRIPE_CUSTOMER = "no_stripe_customer"

/** The token in hand is another account's than the purchase was started with: nothing was sent about it. */
class OtherAccountException : IllegalStateException()

/** What the server's refusal of a purchase, or of the page to manage one, says to the user. */
fun paymentErrorText(code: Int, errorCode: String?, retryAfterSeconds: Long?): String = when {
    errorCode == SUBSCRIPTION_ELSEWHERE ->
        "You already have a plan bought through Google Play. Cancel it in Google Play first; once it ends, you can subscribe here."
    errorCode == SUBSCRIPTION_EXISTS -> "You already have a plan. Use its card in the shop to change, manage or cancel it."
    errorCode == "no_subscription" -> "There is no running plan any more."
    errorCode == "change_unavailable" -> "Your plan can't be changed right now. Nothing was charged; try again later."
    errorCode == "request_expired" -> "The price or offer changed meanwhile. Close the shop, open it again and retry."
    errorCode == NO_STRIPE_CUSTOMER -> "This account has no payments to manage yet."
    code == 400 || code == 404 || code == 422 -> "This isn't on offer any more. Close the shop and open it again to see what is."
    code == 401 || code == 403 -> "Your sign-in couldn't be confirmed. Sign in again and try once more."
    code == 409 -> "This isn't possible for your account right now. Nothing was charged."
    code == 429 -> "Too many tries in a short time. Try again ${waitText(retryAfterSeconds)}."
    code == 502 || code == 504 -> "The payment service can't be reached right now. Nothing was charged; try again in a few minutes."
    code == 503 -> "Purchases are switched off on the server right now. Nothing was charged; try again later."
    code >= 500 -> "The server has a problem right now. Nothing was charged; try again in a few minutes."
    else -> "The server refused this (code $code). Nothing was charged."
}

fun paymentErrorText(e: HttpException): String =
    paymentErrorText(e.code(), ServerErrors.errorCode(ServerErrors.errorBody(e)), ServerErrors.retryAfterSeconds(e.response()?.headers()))

private fun waitText(seconds: Long?): String {
    val s = seconds?.takeIf { it > 0 } ?: return "in a few minutes"
    if (s < 60) return "in $s second${if (s == 1L) "" else "s"}"
    val minutes = (s + 59) / 60
    return "in $minutes minute${if (minutes == 1L) "" else "s"}"
}

/** What a confirmed payment says. */
fun paidText(isPlan: Boolean, creditedMinutes: Int?): String {
    val credited = creditedMinutes?.takeIf { it > 0 }?.let { "$it ${if (it == 1) "credit was" else "credits were"} added." }
    return when {
        isPlan -> listOfNotNull("Your plan is active.", credited).joinToString(" ")
        credited != null -> "Payment received. $credited"
        else -> "Payment received. Your credits are in your balance."
    }
}
