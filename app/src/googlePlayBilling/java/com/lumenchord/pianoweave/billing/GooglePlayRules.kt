package com.lumenchord.pianoweave.billing

import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams.ReplacementMode
import com.lumenchord.pianoweave.api.ServerErrors
import retrofit2.HttpException
import java.util.Locale

/**
 * Google Play's own rules for subscriptions and for the server's answers about purchases, kept apart from Play
 * Billing so they can be tested.
 */

/** One of a subscription product's offers, as Play lists it, with the price of its recurring phase. */
data class PlanOffer(
    val basePlanId: String,
    /** Null (or empty) for the base plan itself; set for a promotional offer on top of it. */
    val offerId: String?,
    val offerToken: String,
    val priceMicros: Long? = null,
    val currencyCode: String? = null,
    val formattedPrice: String? = null,
    /** ISO 8601, e.g. "P1M". */
    val billingPeriod: String? = null
)

/**
 * The offer to buy for a plan: the plain base-plan offer (no offer id) of [basePlan], or of the first base plan
 * when the server names none. Promotional offers are left out, so the price shown is the one that renews.
 */
fun pickBasePlanOffer(offers: List<PlanOffer>, basePlan: String?): PlanOffer? {
    val basePlanOffers = offers.filter { it.offerId.isNullOrEmpty() }
    return if (basePlan.isNullOrBlank()) basePlanOffers.firstOrNull()
    else basePlanOffers.firstOrNull { it.basePlanId == basePlan }
}

/**
 * How Play replaces the current plan: an upgrade starts now and charges the difference for the rest of the
 * period; a move to a lower plan waits for the renewal, so nothing already paid for is taken away.
 */
fun replacementModeFor(action: PlanAction): Int? = when (action) {
    PlanAction.Upgrade -> ReplacementMode.CHARGE_PRORATED_PRICE
    PlanAction.Switch -> ReplacementMode.DEFERRED
    PlanAction.Subscribe, PlanAction.Current, PlanAction.Scheduled -> null
}

/** "19.99 PLN / month"; the price alone when the period is unknown; null without a price. */
fun planPriceText(offer: PlanOffer?, locale: Locale = Locale.getDefault()): String? {
    offer ?: return null
    val price = offer.priceMicros?.let { micros -> offer.currencyCode?.let { formatMoney(micros, it, locale) } }
        ?: offer.formattedPrice?.takeIf { it.isNotBlank() }
        ?: return null
    return pricePerPeriod(price, offer.billingPeriod)
}

/** A failed renewal payment, as the shop says it. */
const val PAYMENT_ISSUE = "Payment issue — update it in Google Play"

/** Play's subscription page for [productId] of this app; the user cancels, resubscribes or fixes payment there. */
fun manageSubscriptionUrl(productId: String?, packageName: String): String =
    if (productId.isNullOrBlank()) "https://play.google.com/store/account/subscriptions?package=$packageName"
    else "https://play.google.com/store/account/subscriptions?sku=$productId&package=$packageName"

/** The server refused a subscription because another account of the app bought it. */
const val SUBSCRIPTION_OWNED = "subscription_owned"

/** The server's answer to a verification that didn't succeed: what to do with the stored purchase. */
enum class VerificationOutcome {
    /** No answer about the purchase yet: keep it and try again later. */
    Retry,
    /** A real answer (unknown product or token, ended): forget it. */
    Drop,
    /** Bought by another account of the app: forget it and tell the user. */
    OwnedByAnotherAccount
}

/** The server's words for a subscription token Google doesn't know (expired or never valid). */
const val UNKNOWN_SUBSCRIPTION_PURCHASE = "Unknown subscription purchase"

/**
 * What to do with a subscription the server didn't record. Only two answers are final: another account owns it
 * (409 subscription_owned), or Google doesn't know the token (400 "Unknown subscription purchase"). Everything
 * else, a 409 "billing is disabled" (also briefly without the auth header), a 400 for a plan missing from the
 * server's settings for a moment, a 5xx, is kept and tried again: dropping a paid purchase the server never recorded
 * would get it refunded by Google after three days.
 */
fun verificationOutcome(code: Int, errorCode: String?, detail: String? = null): VerificationOutcome = when {
    code == 409 && errorCode == SUBSCRIPTION_OWNED -> VerificationOutcome.OwnedByAnotherAccount
    code == 400 && detail == UNKNOWN_SUBSCRIPTION_PURCHASE -> VerificationOutcome.Drop
    else -> VerificationOutcome.Retry
}

fun verificationOutcome(e: HttpException): VerificationOutcome {
    val body = ServerErrors.errorBody(e)
    return verificationOutcome(e.code(), ServerErrors.errorCode(body), ServerErrors.detailMessage(body))
}

/**
 * The server's final refusal of a credit pack: a product it doesn't sell. Not "Purchase is not completed": that is a
 * payment still pending at Google, credited once it completes, so it is kept and tried again.
 */
val FINAL_PACK_REFUSALS = setOf("Unknown product")

/**
 * What to do with a credit pack the server didn't credit: forgotten (and never sent again) only after a 400 with
 * one of [FINAL_PACK_REFUSALS]; any other answer keeps it for another try, for the same reason as subscriptions.
 */
fun packVerificationOutcome(code: Int, detail: String?): VerificationOutcome =
    if (code == 400 && detail in FINAL_PACK_REFUSALS) VerificationOutcome.Drop else VerificationOutcome.Retry

fun packVerificationOutcome(e: HttpException): VerificationOutcome =
    packVerificationOutcome(e.code(), ServerErrors.detailMessage(ServerErrors.errorBody(e)))

/** What a refused subscription says to the user. */
const val SUBSCRIPTION_OWNED_MESSAGE =
    "This Google Play subscription belongs to another account of Piano Weave. Sign in with that account to use it, " +
        "or manage the subscription in Google Play."
