package com.lumenchord.pianoweave.ui.viewmodel

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.viewModelScope
import com.lumenchord.pianoweave.api.CheckoutStatusResponse
import com.lumenchord.pianoweave.api.PortalRequest
import com.lumenchord.pianoweave.api.ServerErrors
import com.lumenchord.pianoweave.billing.BillingNotice
import com.lumenchord.pianoweave.billing.CheckoutCheck
import com.lumenchord.pianoweave.billing.CheckoutStart
import com.lumenchord.pianoweave.billing.Checkouts
import com.lumenchord.pianoweave.billing.NetworkCheckoutServer
import com.lumenchord.pianoweave.billing.OtherAccountException
import com.lumenchord.pianoweave.billing.PendingCheckout
import com.lumenchord.pianoweave.billing.PendingCheckoutStore
import com.lumenchord.pianoweave.billing.REQUEST_EXPIRED
import com.lumenchord.pianoweave.billing.shownPrice
import com.lumenchord.pianoweave.billing.accountTag
import com.lumenchord.pianoweave.billing.paidText
import com.lumenchord.pianoweave.billing.paymentErrorText
import com.lumenchord.pianoweave.billing.trustedPaymentUrl
import com.lumenchord.pianoweave.util.openUrl
import com.lumenchord.pianoweave.worker.CheckoutStatusWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException

private const val NOT_OPENED = "Payment page not opened"

/** Unforced checks of pending payments rest this long. */
private const val RECHECK_MS = 30_000L

/** Waits before each look at a payment that was just made, while the app is open; the worker takes over after. */
private val CHECK_DELAYS_MS = longArrayOf(0, 3_000, 7_000, 15_000)

private fun PianoWeaveViewModel.checkoutServer(context: Context) =
    NetworkCheckoutServer(context) { url, block -> executeServerCallImpl(context, url, block) }

/**
 * Starts paying for [productId] in the currency its price is shown in: the payment page opens in the browser, and
 * the server later says how it went.
 */
internal fun PianoWeaveViewModel.startCheckout(context: Context, productId: String, isPlan: Boolean) =
    withPaymentPage(context, productId) { appContext, serverUrl, account ->
        val shown = if (isPlan) subscriptionPlans.firstOrNull { it.productId == productId }?.shownPrice()
        else serverOffers.firstOrNull { it.productId == productId }?.shownPrice()
        val checkouts = Checkouts(PendingCheckoutStore.get(appContext), checkoutServer(appContext))
        val currency = shown?.requestCurrency
        when (val start = withContext(Dispatchers.IO) { checkouts.start(productId, isPlan, serverUrl, account, currency) }) {
            is CheckoutStart.Open -> {
                CheckoutStatusWorker.schedule(appContext)
                openPaymentPage(context, start.url)
            }
            is CheckoutStart.AlreadyPaid -> showPaid(appContext, start.entry, start.answer)
            CheckoutStart.Processing -> billingNotice = processingNotice()
            CheckoutStart.UntrustedPage -> billingNotice = untrustedPage()
            CheckoutStart.NotStored -> billingNotice = BillingNotice(
                NOT_OPENED, "The payment couldn't be saved on this device, so it wasn't started. Free some space and try again."
            )
            is CheckoutStart.Failed -> showPaymentError(appContext, start.error)
        }
    }

/** Opens the page that manages the running plan, or with [productId] confirms a change to that plan. */
internal fun PianoWeaveViewModel.openPlanPage(context: Context, productId: String?) =
    withPaymentPage(context, productId ?: activeSubscription?.productId.orEmpty()) { appContext, serverUrl, account ->
        val url = withContext(Dispatchers.IO) {
            checkoutServer(appContext).asAccount(serverUrl, account) { header -> portal(header, PortalRequest(productId)) }
        }.url
        val trusted = trustedPaymentUrl(url)
        if (trusted != null) openPaymentPage(context, trusted) else billingNotice = untrustedPage()
    }

/** Cancels the running plan at its period's end, or keeps it as it is; both drop a change waiting for the renewal. */
internal fun PianoWeaveViewModel.changeRenewal(context: Context, cancel: Boolean) =
    withPaymentPage(context, activeSubscription?.productId.orEmpty()) { appContext, serverUrl, account ->
        val balance = withContext(Dispatchers.IO) {
            checkoutServer(appContext).asAccount(serverUrl, account) { header -> if (cancel) cancelPlan(header) else keepPlan(header) }
        }.balance
        if (balance != null && serverUrl == activeServerUrl && billingAccountId?.let(::accountTag) == account) {
            applyBalance(appContext, balance)
        } else {
            refreshUserBalanceImpl(appContext)
        }
    }

/** Runs [block] with the account the balance named, one at a time, its failures told to the user. */
private fun PianoWeaveViewModel.withPaymentPage(
    context: Context,
    busyProductId: String,
    block: suspend (appContext: Context, serverUrl: String, account: String) -> Unit
) {
    if (billingSession.busyProductId != null) return
    val account = billingAccountId
    if (account == null) {
        // A payment is bound to the account the balance names; without it, nobody could tell whose it is
        refreshUserBalanceImpl(context)
        billingNotice = BillingNotice("One moment", "Your account is still loading. Try again in a moment.")
        return
    }
    val serverUrl = activeServerUrl
    billingSession.busyProductId = busyProductId
    viewModelScope.launch {
        try {
            block(context.applicationContext, serverUrl, accountTag(account))
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            showPaymentError(context.applicationContext, e)
        } finally {
            billingSession.busyProductId = null
        }
    }
}

/**
 * Stripe offers Google Pay only in Chrome, so payment pages open there when it is installed and enabled, whatever
 * the default browser (Brave, Firefox, and others show the card form only); otherwise in the default browser.
 * Chrome itself rather than a Custom Tab: pianoweave://billing/return then finds the app's own screen on top of its
 * task, not the tab.
 */
private fun Context.openInChromeOrBrowser(url: String): Boolean {
    val chrome = Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(CHROME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        startActivity(chrome)
        true
    } catch (_: ActivityNotFoundException) {
        openUrl(url)
    }
}

private const val CHROME = "com.android.chrome"

private fun PianoWeaveViewModel.openPaymentPage(context: Context, url: String) {
    billingSession.awayOnPage = true
    if (!context.openInChromeOrBrowser(url)) {
        billingSession.awayOnPage = false
        billingNotice = BillingNotice(NOT_OPENED, "No browser could open the page. Install or enable one and try again.")
    }
}

private fun PianoWeaveViewModel.showPaymentError(context: Context, e: Exception) {
    val text = when (e) {
        is OtherAccountException -> "You're signed in with another account now, or signed out. Open the shop again and retry."
        is HttpException -> paymentErrorText(e)
        else -> connectionMessage(e) ?: "Something went wrong. Nothing was charged; try again."
    }
    billingNotice = BillingNotice("Not possible right now", text)
    // The refusal says the shop shows an old state (a plan bought meanwhile, a product no longer sold)
    if (e is HttpException && e.code() in 400..499) {
        refreshUserBalanceImpl(context)
        // An expired request after its retry: a price or currency no longer offered; the shop then shows today's
        if (e.code() == 400 || ServerErrors.isGoneFromServer(e) || ServerErrors.errorCode(e) == REQUEST_EXPIRED) {
            checkServerHealthAndInfoImpl(context)
        }
    }
}

private fun untrustedPage() = BillingNotice(
    NOT_OPENED, "The server sent a page the app doesn't trust, so it wasn't opened. Nothing was charged."
)

private fun processingNotice() = BillingNotice(
    "Payment processing",
    "Your payment is still being processed. What you bought is added once it completes; there's nothing more to do."
)

/** Back in the app: right after a payment or plan page at once, otherwise now and then. */
internal fun PianoWeaveViewModel.onReturnedToApp(context: Context) {
    val wasAway = billingSession.awayOnPage
    billingSession.awayOnPage = false
    if (wasAway) refreshUserBalanceImpl(context)
    checkCheckouts(context, force = wasAway)
}

/**
 * Asks the server about this account's pending payments, a few times over while one is being processed; what is
 * still unsettled then is left to [CheckoutStatusWorker]. Runs on app start (after the first balance), on every
 * return to the app and after each balance, and does nothing without a pending payment.
 */
internal fun PianoWeaveViewModel.checkCheckouts(context: Context, force: Boolean = false) {
    val account = billingAccountId?.let(::accountTag) ?: return
    if (!isBilledServer || billingSession.checkJob?.isActive == true) return
    val now = SystemClock.elapsedRealtime()
    if (!force && billingSession.lastCheckAt != 0L && now - billingSession.lastCheckAt < RECHECK_MS) return
    billingSession.lastCheckAt = now
    val appContext = context.applicationContext
    val serverUrl = activeServerUrl
    billingSession.checkJob = viewModelScope.launch {
        val store = PendingCheckoutStore.get(appContext)
        val checkouts = Checkouts(store, checkoutServer(appContext))
        for ((round, wait) in CHECK_DELAYS_MS.withIndex()) {
            val entries = withContext(Dispatchers.IO) { store.of(serverUrl, account) }.filter { it.sessionId != null }
            if (entries.isEmpty()) return@launch
            delay(wait)
            var processing = false
            for (entry in entries) {
                when (val check = withContext(Dispatchers.IO) { checkouts.check(entry) }) {
                    is CheckoutCheck.Paid -> showPaid(appContext, entry, check.answer)
                    is CheckoutCheck.Waiting -> if (check.processing) {
                        processing = true
                        if (round > 0 && billingSession.processingNoticesShown.add(entry.requestId)) billingNotice = processingNotice()
                    }
                    CheckoutCheck.Gone, CheckoutCheck.OtherAccount, is CheckoutCheck.NoAnswer -> Unit
                }
            }
            // A page just left unpaid gets one more look; only a payment under way is worth more
            if (!processing && (round > 0 || !force)) break
        }
        CheckoutStatusWorker.schedule(appContext)
    }
}

private fun PianoWeaveViewModel.showPaid(context: Context, entry: PendingCheckout, answer: CheckoutStatusResponse) {
    val balance = answer.fullBalance
    // Only while the same account and server are still shown
    if (entry.serverUrl == activeServerUrl && billingAccountId?.let(::accountTag) == entry.account) {
        if (balance != null) applyBalance(context, balance) else refreshUserBalanceImpl(context)
    }
    billingNotice = BillingNotice("Payment confirmed", paidText(entry.isPlan, answer.creditedMinutes))
}
