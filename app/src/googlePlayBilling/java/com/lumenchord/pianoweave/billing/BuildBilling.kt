package com.lumenchord.pianoweave.billing

import android.content.Context
import androidx.compose.runtime.Composable
import com.lumenchord.pianoweave.api.ServerInfoResponse
import com.lumenchord.pianoweave.api.ServerOffer
import com.lumenchord.pianoweave.api.ServerSubscriptionPlan
import com.lumenchord.pianoweave.ui.screens.learn.PlayShopDialog
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import com.lumenchord.pianoweave.ui.viewmodel.recoverSubscriptionsOnce
import com.lumenchord.pianoweave.worker.PurchaseVerificationWorker

internal val buildBilling: BillingProvider = GooglePlayBilling

/** Selling through Google Play (Play Billing). */
internal object GooglePlayBilling : BillingProvider {
    override val id = "google_play"

    override fun offers(info: ServerInfoResponse): List<ServerOffer> = info.offers.orEmpty()

    override fun plans(info: ServerInfoResponse): List<ServerSubscriptionPlan> = usablePlans(info.subscriptions)

    override fun onAppStart(context: Context) = PurchaseVerificationWorker.scheduleAllPending(context)

    override fun recover(viewModel: PianoWeaveViewModel, context: Context) = viewModel.recoverSubscriptionsOnce(context)

    // The shop looks at Play again itself when the user comes back to it
    override fun onResume(viewModel: PianoWeaveViewModel, context: Context) = Unit

    @Composable
    override fun Shop(viewModel: PianoWeaveViewModel, context: Context, onDismiss: () -> Unit) =
        PlayShopDialog(viewModel, context, onDismiss)
}

/** What Play Billing remembers while the view model lives. */
internal class BillingSession {
    /** Credit-pack tokens being verified now, and when each was last verified (elapsedRealtime). */
    val packVerificationsInFlight = mutableSetOf<String>()
    val packVerifiedAt = mutableMapOf<String, Long>()

    /** Purchase tokens whose "we'll confirm it later" note was shown: said once, not on every recovery. */
    val purchaseNoticesShown = mutableSetOf<String>()

    /** Subscription purchase tokens being verified now, so a token found twice at once is sent once. */
    val subscriptionVerificationsInFlight = mutableSetOf<String>()

    /** When each subscription token was last verified (elapsedRealtime), so reopening the shop doesn't resend it. */
    val subscriptionVerifiedAt = mutableMapOf<String, Long>()

    /** The account whose subscriptions were recovered this run after its first balance; the shop recovers them again. */
    var subscriptionsRecoveredFor: String? = null
}
