package com.lumenchord.pianoweave.billing

import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.plural
import com.lumenchord.pianoweave.str

/**
 * The server's minute balance can be negative: a purchase was refunded after its minutes were used. The
 * user then owes those minutes, and buying more pays them back first.
 */

/** Minutes the user owes; 0 unless [balance] is negative or null. */
fun owedMinutes(balance: Int?): Int = if (balance != null && balance < 0) -balance else 0

/** The server turns away a balance under one minute, so that is the least any transcription needs. */
const val MIN_BALANCE_TO_TRANSCRIBE = 1

/** True if [balance] covers [cost]; with the cost unknown, if it reaches the server's minimum. */
fun canAfford(balance: Int?, cost: Int?): Boolean =
    balance != null && balance >= maxOf(cost ?: 0, MIN_BALANCE_TO_TRANSCRIBE)

/**
 * What to say a refused transcription costs: the server's [required] or the app's [estimate], whichever is more, as
 * the server names only its minimum when it refuses a balance before measuring. Null if no more than that is known.
 */
fun creditsNeededFor(estimate: Int?, required: Int?): Int? =
    if (estimate == null && (required ?: 0) <= MIN_BALANCE_TO_TRANSCRIBE) null else maxOf(estimate ?: 0, required ?: 0)

/** "12 Credits", "— Credits" when unknown (not downloaded yet or not signed in), or "Owes 3 Credits" for a negative balance. */
fun creditsLabel(balance: Int?, symbol: String = "—"): String {
    if (balance == null) return str(R.string.credits_unknown, symbol)
    val owed = owedMinutes(balance)
    return if (owed > 0) plural(R.plurals.credits_owed, owed) else plural(R.plurals.credits_count, balance)
}


private val PERIOD_UNITS = mapOf('s' to 1L, 'm' to 60L, 'h' to 3_600L, 'd' to 86_400L, 'w' to 604_800L)

/**
 * The server's free-credit period ("30d", "12h", "1w", "1.5h": a number and one of s m h d w, as the server's
 * FREE_MINUTES_PERIOD takes it) as words: "every 30 days", "every week", "every 90 minutes". Null if it can't be
 * read, so the app never names a period the server didn't set.
 */
fun freeCreditsPeriodText(period: String?): String? {
    val text = period?.trim()?.lowercase()?.takeIf { it.length >= 2 } ?: return null
    val unitSeconds = PERIOD_UNITS[text.last()] ?: return null
    val amount = text.dropLast(1).toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() } ?: return null
    val seconds = Math.round(amount * unitSeconds).takeIf { it > 0 } ?: return null
    // The largest unit that divides it evenly, so 14d reads "2 weeks" but 30d stays "30 days"
    val (unit, size) = listOf(R.plurals.free_every_week to 604_800L, R.plurals.free_every_day to 86_400L,
        R.plurals.free_every_hour to 3_600L, R.plurals.free_every_minute to 60L, R.plurals.free_every_second to 1L)
        .first { seconds % it.second == 0L }
    return plural(unit, (seconds / size).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
}
