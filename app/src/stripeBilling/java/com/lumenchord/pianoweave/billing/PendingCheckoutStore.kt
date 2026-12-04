package com.lumenchord.pianoweave.billing

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * A payment started and not yet settled. It belongs to one account of one server: it is never asked about with
 * another account's token, whose "unknown" would otherwise drop it.
 */
data class PendingCheckout(
    /** Made and stored before the first request, so a retry after a crash repeats it and finds the same session. */
    val requestId: String,
    val productId: String,
    val isPlan: Boolean,
    val serverUrl: String,
    /** [accountTag] of the server's user id. */
    val account: String,
    val createdAt: Long,
    /** Null until the server has answered: no payment page was opened yet. */
    val sessionId: String? = null,
    /**
     * The currency asked to be charged in, lowercase; part of what [requestId] stands for. Null: the price's own,
     * and in entries stored by builds before currencies were chosen.
     */
    val currency: String? = null
)

/** Pending payments in preferences of their own; every change is on disk when the call returns. */
class PendingCheckoutStore(
    private val prefs: SharedPreferences,
    private val now: () -> Long = System::currentTimeMillis
) {
    /** The entries still worth following. */
    fun all(): List<PendingCheckout> = synchronized(LOCK) { read().filterNot(::isOutdated) }

    /** False if it couldn't be written. */
    fun put(entry: PendingCheckout): Boolean = synchronized(LOCK) {
        val others = read().filterNot { it.requestId == entry.requestId || isOutdated(it) }
        write((others + entry).takeLast(MAX_ENTRIES))
    }

    fun remove(requestId: String): Boolean = synchronized(LOCK) {
        write(read().filterNot { it.requestId == requestId || isOutdated(it) })
    }

    /**
     * The unsettled payment for this product in this currency, account and server, if its request id is still good
     * to repeat. One in another currency is another request: the region's currency changed since.
     */
    fun find(productId: String, serverUrl: String, account: String, currency: String? = null): PendingCheckout? =
        of(serverUrl, account).lastOrNull {
            it.productId == productId && it.currency == currency && (it.sessionId != null || now() - it.createdAt < REPEAT_MS)
        }

    fun of(serverUrl: String, account: String): List<PendingCheckout> =
        all().filter { it.serverUrl == serverUrl && it.account == account }

    private fun isOutdated(entry: PendingCheckout): Boolean = now() - entry.createdAt !in -DAY_MS..MAX_AGE_MS

    private fun read(): List<PendingCheckout> = try {
        val type = object : TypeToken<List<PendingCheckout?>>() {}.type
        val list: List<PendingCheckout?>? = gson.fromJson(prefs.getString(KEY, null), type)
        // Gson leaves fields it can't match null; an entry without them can't be followed
        list.orEmpty().filterNotNull().filter {
            (it.requestId as String?) != null && (it.productId as String?) != null &&
                (it.serverUrl as String?) != null && (it.account as String?) != null
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun write(list: List<PendingCheckout>): Boolean = prefs.edit().putString(KEY, gson.toJson(list)).commit()

    companion object {
        private const val PREFS_NAME = "piano_weave_pending_checkouts"
        private const val KEY = "pending_checkouts"
        private const val DAY_MS = 24 * 3_600_000L
        private const val MAX_ENTRIES = 20
        /** A session lives a day at most, and the server credits a paid one by itself: following it further is pointless. */
        const val MAX_AGE_MS = 3 * DAY_MS
        /** A request never answered is repeated with its id for this long; a later try is a new purchase. */
        const val REPEAT_MS = 23 * 3_600_000L
        private val LOCK = Any()
        private val gson = Gson()

        fun get(context: Context) = PendingCheckoutStore(
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        )
    }
}
