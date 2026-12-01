package com.lumenchord.pianoweave.billing

import android.content.Context
import com.lumenchord.pianoweave.api.CheckoutRequest
import com.lumenchord.pianoweave.api.CheckoutResponse
import com.lumenchord.pianoweave.api.CheckoutStatusRequest
import com.lumenchord.pianoweave.api.CheckoutStatusResponse
import com.lumenchord.pianoweave.api.PianoApiFactory
import com.lumenchord.pianoweave.api.ServerErrors
import com.lumenchord.pianoweave.api.StripeApi
import com.lumenchord.pianoweave.api.executeServerCall
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException

/** The server's answers about payments. Each call throws [OtherAccountException] unless it is [PendingCheckout.account]'s. */
interface CheckoutServer {
    suspend fun checkout(entry: PendingCheckout): CheckoutResponse
    suspend fun status(entry: PendingCheckout): CheckoutStatusResponse
}

/**
 * [CheckoutServer] over the network, with the account check: the balance of the same token names its account right
 * before the call, so an account switched meanwhile (or while the app was closed) is never asked about another's.
 */
class NetworkCheckoutServer(
    private val context: Context,
    /** How calls get the Google token; only the official server gets one. */
    private val call: suspend (serverUrl: String, block: suspend (String?) -> Any) -> Any = { url, block ->
        executeServerCall(context, url, apiCall = block)
    }
) : CheckoutServer {
    override suspend fun checkout(entry: PendingCheckout): CheckoutResponse =
        asAccount(entry.serverUrl, entry.account) { header -> checkout(header, CheckoutRequest(entry.productId, entry.requestId, entry.currency)) }

    override suspend fun status(entry: PendingCheckout): CheckoutStatusResponse =
        asAccount(entry.serverUrl, entry.account) { header ->
            checkoutStatus(header, CheckoutStatusRequest(entry.sessionId.orEmpty()))
        }

    /** Runs [block] with a token of [account] (an [accountTag]). */
    suspend fun <T : Any> asAccount(serverUrl: String, account: String, block: suspend StripeApi.(authHeader: String) -> T): T {
        @Suppress("UNCHECKED_CAST")
        return call(serverUrl) { header ->
            if (header == null) throw OtherAccountException()
            val user = PianoApiFactory.getApi(serverUrl).getUserBalance(authHeader = header).userId as String?
            if (user == null || accountTag(user) != account) throw OtherAccountException()
            PianoApiFactory.service(serverUrl, StripeApi::class.java).block(header)
        } as T
    }
}

/** What starting a payment came to. */
sealed interface CheckoutStart {
    /** Open this page; it is checked, and the payment is on disk. */
    data class Open(val url: String) : CheckoutStart
    /** An earlier payment for the same product turned out to be paid: nothing more to buy. */
    data class AlreadyPaid(val entry: PendingCheckout, val answer: CheckoutStatusResponse) : CheckoutStart
    /** An earlier payment for the same product is still being processed: a second one would pay twice. */
    data object Processing : CheckoutStart
    /** The server's page isn't one the app may open. */
    data object UntrustedPage : CheckoutStart
    /** The payment couldn't be stored, so it wasn't started. */
    data object NotStored : CheckoutStart
    data class Failed(val error: Exception) : CheckoutStart
}

/** How a pending payment stands. */
sealed interface CheckoutCheck {
    /** The server says it is paid, and credited it. */
    data class Paid(val answer: CheckoutStatusResponse) : CheckoutCheck
    /** Expired, or unknown to the server: forgotten. */
    data object Gone : CheckoutCheck
    /** Not settled yet: to be asked about again. */
    data class Waiting(val processing: Boolean) : CheckoutCheck
    /** No answer about it (offline, server down or busy): to be asked about again. */
    data class NoAnswer(val error: Exception) : CheckoutCheck
    /** Another account, or none, is signed in: kept for the right one. */
    data object OtherAccount : CheckoutCheck
}

/** Payments from the first request to the server's "paid" or "expired". Success is only ever what the server says. */
class Checkouts(
    private val store: PendingCheckoutStore,
    private val server: CheckoutServer,
    private val now: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { java.util.UUID.randomUUID().toString() }
) {
    /** [currency] is the one to charge in, lowercase; null for the price's own. */
    suspend fun start(productId: String, isPlan: Boolean, serverUrl: String, account: String, currency: String? = null): CheckoutStart =
        start(productId, isPlan, serverUrl, account, currency, retryExpired = true)

    private suspend fun start(
        productId: String, isPlan: Boolean, serverUrl: String, account: String, currency: String?, retryExpired: Boolean
    ): CheckoutStart {
        val earlier = store.find(productId, serverUrl, account, currency)
        if (earlier?.sessionId != null) {
            when (val check = check(earlier)) {
                is CheckoutCheck.Paid -> return CheckoutStart.AlreadyPaid(earlier, check.answer)
                is CheckoutCheck.NoAnswer -> return CheckoutStart.Failed(check.error)
                is CheckoutCheck.Waiting -> if (check.processing) return CheckoutStart.Processing
                CheckoutCheck.OtherAccount -> return CheckoutStart.Failed(OtherAccountException())
                CheckoutCheck.Gone -> Unit
            }
        }
        val entry = earlier?.takeIf { old -> store.all().any { it.requestId == old.requestId } }
            ?: PendingCheckout(newId(), productId, isPlan, serverUrl, account, now(), currency = currency)
        // On disk before the request: a crash from here on repeats this id and finds the same session
        if (!store.put(entry)) return CheckoutStart.NotStored
        val answer = try {
            server.checkout(entry)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (ServerErrors.errorCode(e) == REQUEST_EXPIRED) {
                // Its price changed, say. The server closed its page; follow a payment made there just before
                val check = if (entry.sessionId != null) check(entry) else CheckoutCheck.Gone.also { store.remove(entry.requestId) }
                if (check is CheckoutCheck.Paid) return CheckoutStart.AlreadyPaid(entry, check.answer)
                if (check is CheckoutCheck.Gone && retryExpired) return start(productId, isPlan, serverUrl, account, currency, retryExpired = false)
                if (check is CheckoutCheck.Waiting && check.processing) return CheckoutStart.Processing
                return CheckoutStart.Failed(e)
            }
            // Refused for good, and no page was ever opened for it: nothing left to follow
            if (entry.sessionId == null && isFinalRefusal(e)) store.remove(entry.requestId)
            return CheckoutStart.Failed(e)
        }
        val session = answer.sessionId?.takeIf { it.isNotBlank() }
        val url = trustedPaymentUrl(answer.url)
        if (session == null || url == null) {
            if (entry.sessionId == null) store.remove(entry.requestId)
            return CheckoutStart.UntrustedPage
        }
        // The page opens only once its session is on disk, so every payment made there is followed
        if (!store.put(entry.copy(sessionId = session))) return CheckoutStart.NotStored
        return CheckoutStart.Open(url)
    }

    suspend fun check(entry: PendingCheckout): CheckoutCheck {
        if (entry.sessionId == null) return CheckoutCheck.Waiting(processing = false)
        val answer = try {
            server.status(entry)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            return when {
                e is OtherAccountException -> CheckoutCheck.OtherAccount
                ServerErrors.isGoneFromServer(e) -> {
                    store.remove(entry.requestId)
                    CheckoutCheck.Gone
                }
                else -> CheckoutCheck.NoAnswer(e)
            }
        }
        return when (answer.status) {
            "paid" -> {
                store.remove(entry.requestId)
                CheckoutCheck.Paid(answer)
            }
            "expired" -> {
                store.remove(entry.requestId)
                CheckoutCheck.Gone
            }
            else -> CheckoutCheck.Waiting(processing = answer.status == "processing")
        }
    }

    private fun isFinalRefusal(e: Exception): Boolean = (e as? HttpException)?.code() in setOf(400, 404, 409, 422)
}
