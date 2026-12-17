package com.lumenchord.pianoweave.billing

import com.lumenchord.pianoweave.api.ActiveSubscription
import com.lumenchord.pianoweave.api.ServerSubscriptionPlan
import java.security.MessageDigest
import java.text.DateFormat
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import java.util.Currency
import java.util.Locale

/**
 * Subscriptions: the pure rules every billing provider's shop shares, kept apart from the provider so they can be
 * tested. The plans themselves always come from the server's server-info, never from the app.
 */

/**
 * An account as purchases and notes about them name it: lowercase hex SHA-256 of the server's user id.
 */
fun accountTag(userId: String): String =
    MessageDigest.getInstance("SHA-256").digest(userId.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

/**
 * What choosing a plan does, given the plan the account has now. [Scheduled] is the plan a deferred change moves
 * to at the renewal: nothing more to do there.
 */
enum class PlanAction { Subscribe, Current, Upgrade, Switch, Scheduled }

fun planAction(current: ActiveSubscription?, productId: String, level: Int): PlanAction = when {
    current?.productId == null -> PlanAction.Subscribe
    current.productId == productId -> PlanAction.Current
    // Only while the plan renews into it: a cancelled plan's scheduled change never starts
    current.scheduledProductId == productId && current.subscriptionState != SubscriptionState.Canceled -> PlanAction.Scheduled
    level > (current.level ?: 0) -> PlanAction.Upgrade
    else -> PlanAction.Switch
}

/** The server's plans worth showing: with a product id, lowest level first. */
fun usablePlans(plans: List<ServerSubscriptionPlan>?): List<ServerSubscriptionPlan> =
    plans.orEmpty()
        .filter { !it.productId.isNullOrBlank() }
        .sortedWith(compareBy({ it.isUnlimited }, { it.level ?: Int.MAX_VALUE }))

/** An unlimited plan has no minutes per period. */
val ServerSubscriptionPlan.isUnlimited: Boolean get() = unlimited == true || minutesPerPeriod == null

/** "month", "3 months", "year", "week" from an ISO 8601 billing period ("P1M"); null if it can't be read. */
fun billingPeriodText(period: String?): String? {
    val match = Regex("^P(\\d+)([DWMY])$").matchEntire(period?.trim()?.uppercase() ?: return null) ?: return null
    val count = match.groupValues[1].toIntOrNull()?.takeIf { it > 0 } ?: return null
    val unit = when (match.groupValues[2]) {
        "D" -> "day"
        "W" -> "week"
        "M" -> "month"
        else -> "year"
    }
    return if (count == 1) unit else "$count ${unit}s"
}

/**
 * A price as "16.99 PLN": the amount in [locale]'s number format, then the currency code. Built from the amount
 * and currency rather than a store's own text, which can mix decimal commas and dots between products. Null if the
 * currency is unknown, so the caller falls back to such a text.
 */
fun formatMoney(amountMicros: Long, currencyCode: String, locale: Locale = APP_LOCALE): String? = try {
    val currency = Currency.getInstance(currencyCode)
    val digits = currency.defaultFractionDigits.coerceAtLeast(0)
    val amount = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = digits
        maximumFractionDigits = digits
    }.format(amountMicros / 1_000_000.0)
    "$amount ${currency.currencyCode}"
} catch (_: IllegalArgumentException) {
    null
}

/** "19.99 PLN / month"; the price alone when the period is unknown; null without a price. */
fun pricePerPeriod(price: String?, billingPeriod: String?): String? {
    price ?: return null
    val period = billingPeriodText(billingPeriod)
    return if (period != null) "$price / $period" else price
}

/** "100 Credits a month", "100 Credits each period" when the period isn't known, or "Unlimited". */
fun planAllowanceText(minutesPerPeriod: Int?, unlimited: Boolean, period: String?): String {
    if (unlimited || minutesPerPeriod == null) return "Unlimited transcriptions"
    val credits = if (minutesPerPeriod == 1) "Credit" else "Credits"
    val every = billingPeriodText(period)?.let { if (it.first().isDigit()) "every $it" else "a $it" } ?: "each period"
    return "$minutesPerPeriod $credits $every"
}

/** How a subscription stands, for the shop. */
enum class SubscriptionState { Active, Canceled, GracePeriod }

val ActiveSubscription.subscriptionState: SubscriptionState
    get() = when (state?.uppercase()) {
        "CANCELED", "CANCELLED" -> SubscriptionState.Canceled
        "IN_GRACE_PERIOD" -> SubscriptionState.GracePeriod
        else -> if (autoRenewing == false) SubscriptionState.Canceled else SubscriptionState.Active
    }

/**
 * The app's language, for dates, times and numbers too. The app ships English only, so a phone set to another language must
 * not get "17 lis 2026" between English words.
 */
val APP_LOCALE: Locale = Locale.ENGLISH

/**
 * When a period ends, to follow "Renews" or "Ends": "today at 21:14" or "tomorrow at 9:05 PM" within a day (test
 * subscriptions renew every few minutes, real ones may be weekly), otherwise "on Dec 17, 2026". The time follows
 * the device's 12/24-hour choice ([is24Hour]); the words and month are in [locale].
 */
fun periodEndPhrase(
    endSeconds: Long,
    nowMillis: Long,
    is24Hour: Boolean,
    zone: TimeZone = TimeZone.getDefault(),
    locale: Locale = APP_LOCALE
): String {
    val endMillis = endSeconds * 1000
    val untilEnd = endMillis - nowMillis
    if (untilEnd in 0 until 86_400_000L) {
        val now = Calendar.getInstance(zone, locale).apply { timeInMillis = nowMillis }
        val end = Calendar.getInstance(zone, locale).apply { timeInMillis = endMillis }
        val sameDay = now.get(Calendar.YEAR) == end.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == end.get(Calendar.DAY_OF_YEAR)
        val time = SimpleDateFormat(if (is24Hour) "H:mm" else "h:mm a", locale).apply { timeZone = zone }
            .format(Date(endMillis))
        return "${if (sameDay) "today" else "tomorrow"} at $time"
    }
    val date = DateFormat.getDateInstance(DateFormat.MEDIUM, locale).apply { timeZone = zone }.format(Date(endMillis))
    return "on $date"
}

/** The plan a deferred change moves to at the renewal; null when nothing is scheduled. */
val ActiveSubscription.scheduledProductId: String? get() = nextProductId?.takeIf { it.isNotBlank() && it != productId }

/** What the running plan's card offers. */
enum class CurrentPlanAction {
    /** The provider's page for it: manage or cancel. */
    Manage,
    /** Cancelled with nothing scheduled: the provider's page resubscribes it. */
    Resubscribe,
    /** A payment failed: the provider's page fixes it. */
    FixPayment
}

fun currentPlanAction(sub: ActiveSubscription): CurrentPlanAction = when {
    sub.subscriptionState == SubscriptionState.GracePeriod -> CurrentPlanAction.FixPayment
    // After a scheduled change a store's page only offers the coming plan, and it refuses to buy the running plan
    // as a replacement of itself: the card can only manage it, and says the plan can be upgraded after the switch
    sub.scheduledProductId != null -> CurrentPlanAction.Manage
    sub.subscriptionState == SubscriptionState.Canceled -> CurrentPlanAction.Resubscribe
    else -> CurrentPlanAction.Manage
}

/**
 * "Renews on Dec 17, 2026", "Ends today at 21:14", "Switches to Pro on Dec 17, 2026" (a change waiting for the
 * renewal), or in the grace period [paymentIssue]; null when there's nothing to say.
 */
fun subscriptionStatusText(sub: ActiveSubscription, paymentIssue: String, endPhrase: (Long) -> String): String? {
    val end = sub.periodEndsAt?.takeIf { it > 0 }?.let(endPhrase)
    if (sub.scheduledProductId != null && sub.subscriptionState == SubscriptionState.Active && end != null) {
        return "Switches to ${sub.nextName?.takeIf { it.isNotBlank() } ?: "your new plan"} $end"
    }
    return when (sub.subscriptionState) {
        SubscriptionState.GracePeriod -> paymentIssue
        SubscriptionState.Canceled -> end?.let { "Ends $it" } ?: "Won't renew"
        SubscriptionState.Active -> end?.let { "Renews $it" }
    }
}

/** Under the current plan while it renews into a scheduled lower plan. */
const val SCHEDULED_CHANGE_HINT = "Changed your mind? You can upgrade again after the switch."

/** The scheduled plan's own line: "Starts today at 21:36", "Starts on Dec 17, 2026". */
fun scheduledStartText(sub: ActiveSubscription, endPhrase: (Long) -> String): String =
    sub.periodEndsAt?.takeIf { it > 0 }?.let { "Starts ${endPhrase(it)}" } ?: "Starts at the next renewal"

/** The confirmation after a move to a lower plan, which is made at the renewal. */
fun scheduledChangeMessage(newPlan: String, currentPlan: String?, endPhrase: String?): String {
    val start = endPhrase?.let { "at your next renewal ($it)" } ?: "at your next renewal"
    val keep = currentPlan?.let { " Until then you keep $it." } ?: ""
    return "$newPlan starts $start.$keep"
}

/** "Videos up to 120 min" on a plan that allows longer videos than the server's general limit; else null. */
fun longerVideosText(planMinutes: Int?, generalMinutes: Float?): String? {
    val minutes = planMinutes?.takeIf { it > 0 } ?: return null
    if (generalMinutes != null && minutes <= generalMinutes) return null
    return "Videos up to $minutes min"
}
