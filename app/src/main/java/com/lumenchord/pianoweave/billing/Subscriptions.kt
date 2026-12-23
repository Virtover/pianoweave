package com.lumenchord.pianoweave.billing

import androidx.annotation.StringRes
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.api.ActiveSubscription
import com.lumenchord.pianoweave.plural
import com.lumenchord.pianoweave.str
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
    return plural(periodUnit(match.groupValues[2]).word, count)
}

/** A billing period's unit with the texts that name it: [word] ("month", "3 months") and [allowance] ("100 Credits a month"). */
private class PeriodUnit(@androidx.annotation.PluralsRes val word: Int, @androidx.annotation.PluralsRes val allowance: Int)

private fun periodUnit(code: String) = when (code) {
    "D" -> PeriodUnit(R.plurals.billing_period_day, R.plurals.plan_allowance_day)
    "W" -> PeriodUnit(R.plurals.billing_period_week, R.plurals.plan_allowance_week)
    "M" -> PeriodUnit(R.plurals.billing_period_month, R.plurals.plan_allowance_month)
    else -> PeriodUnit(R.plurals.billing_period_year, R.plurals.plan_allowance_year)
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
    return if (period != null) str(R.string.price_per_period, price, period) else price
}

/** "100 Credits a month", "100 Credits each period" when the period isn't known, or "Unlimited". */
fun planAllowanceText(minutesPerPeriod: Int?, unlimited: Boolean, period: String?): String {
    if (unlimited || minutesPerPeriod == null) return str(R.string.plan_unlimited_transcriptions)
    val credits = plural(R.plurals.credits_count, minutesPerPeriod)
    val match = Regex("^P(\\d+)([DWMY])$").matchEntire(period?.trim()?.uppercase() ?: "")
    val count = match?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }
        ?: return str(R.string.plan_allowance_each_period, credits)
    return plural(periodUnit(match.groupValues[2]).allowance, count, credits)
}

/** How a subscription stands, for the shop. */
enum class SubscriptionState { Active, Canceled, GracePeriod }

val ActiveSubscription.subscriptionState: SubscriptionState
    get() = when (state?.uppercase()) {
        "CANCELED", "CANCELLED" -> SubscriptionState.Canceled
        "IN_GRACE_PERIOD" -> SubscriptionState.GracePeriod
        else -> if (autoRenewing == false) SubscriptionState.Canceled else SubscriptionState.Active
    }

/** The app's language, for dates, times and numbers too: no "17 lis 2026" between English words. */
val APP_LOCALE: Locale get() = com.lumenchord.pianoweave.AppLanguage.current.locale

/** How soon a period ends: within a day (a clock time) or on a date. */
enum class EndKind { Today, Tomorrow, Date }

/** When a period ends: [text] is the clock time for [EndKind.Today] and [EndKind.Tomorrow], the date for [EndKind.Date]. */
data class PeriodEnd(val kind: EndKind, val text: String) {
    /** The whole sentence: one text for each kind, with [text] as its last argument after [args]. */
    fun sentence(@StringRes today: Int, @StringRes tomorrow: Int, @StringRes onDate: Int, vararg args: Any): String =
        str(when (kind) { EndKind.Today -> today; EndKind.Tomorrow -> tomorrow; EndKind.Date -> onDate }, *args, text)
}

/**
 * When a period ends: a clock time today or tomorrow within a day (test subscriptions renew every few minutes, real
 * ones may be weekly), otherwise a date. The time follows the device's 12/24-hour choice ([is24Hour]); the date and
 * the AM/PM marks are in [locale].
 */
fun periodEnd(
    endSeconds: Long,
    nowMillis: Long,
    is24Hour: Boolean,
    zone: TimeZone = TimeZone.getDefault(),
    locale: Locale = APP_LOCALE
): PeriodEnd {
    val endMillis = endSeconds * 1000
    val untilEnd = endMillis - nowMillis
    if (untilEnd in 0 until 86_400_000L) {
        val now = Calendar.getInstance(zone, locale).apply { timeInMillis = nowMillis }
        val end = Calendar.getInstance(zone, locale).apply { timeInMillis = endMillis }
        val sameDay = now.get(Calendar.YEAR) == end.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == end.get(Calendar.DAY_OF_YEAR)
        val time = SimpleDateFormat(if (is24Hour) "H:mm" else "h:mm a", locale).apply { timeZone = zone }
            .format(Date(endMillis))
        return PeriodEnd(if (sameDay) EndKind.Today else EndKind.Tomorrow, time)
    }
    val date = DateFormat.getDateInstance(DateFormat.MEDIUM, locale).apply { timeZone = zone }.format(Date(endMillis))
    return PeriodEnd(EndKind.Date, date)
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
fun subscriptionStatusText(sub: ActiveSubscription, paymentIssue: String, endOf: (Long) -> PeriodEnd): String? {
    val end = sub.periodEndsAt?.takeIf { it > 0 }?.let(endOf)
    if (sub.scheduledProductId != null && sub.subscriptionState == SubscriptionState.Active && end != null) {
        val next = sub.nextName?.takeIf { it.isNotBlank() } ?: str(R.string.sub_new_plan_name)
        return end.sentence(R.string.sub_switches_today, R.string.sub_switches_tomorrow, R.string.sub_switches_on, next)
    }
    return when (sub.subscriptionState) {
        SubscriptionState.GracePeriod -> paymentIssue
        SubscriptionState.Canceled ->
            end?.sentence(R.string.sub_ends_today, R.string.sub_ends_tomorrow, R.string.sub_ends_on) ?: str(R.string.sub_wont_renew)
        SubscriptionState.Active ->
            end?.sentence(R.string.sub_renews_today, R.string.sub_renews_tomorrow, R.string.sub_renews_on)
    }
}

/** Under the current plan while it renews into a scheduled lower plan. */
val SCHEDULED_CHANGE_HINT: String get() = str(R.string.sub_scheduled_change_hint)

/** The scheduled plan's own line: "Starts today at 21:36", "Starts on Dec 17, 2026". */
fun scheduledStartText(sub: ActiveSubscription, endOf: (Long) -> PeriodEnd): String =
    sub.periodEndsAt?.takeIf { it > 0 }?.let(endOf)
        ?.sentence(R.string.sub_starts_today, R.string.sub_starts_tomorrow, R.string.sub_starts_on)
        ?: str(R.string.sub_starts_next_renewal)

/** The confirmation after a move to a lower plan, which is made at the renewal. */
fun scheduledChangeMessage(newPlan: String, currentPlan: String?, end: PeriodEnd?): String {
    val start = end?.sentence(R.string.sub_change_today, R.string.sub_change_tomorrow, R.string.sub_change_on, newPlan)
        ?: str(R.string.sub_change_next_renewal, newPlan)
    return if (currentPlan != null) start + " " + str(R.string.sub_change_keep, currentPlan) else start
}

/** "Videos up to 120 min" on a plan that allows longer videos than the server's general limit; else null. */
fun longerVideosText(planMinutes: Int?, generalMinutes: Float?): String? {
    val minutes = planMinutes?.takeIf { it > 0 } ?: return null
    if (generalMinutes != null && minutes <= generalMinutes) return null
    return str(R.string.plan_videos_up_to, minutes)
}
