package com.lumenchord.pianoweave.billing

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lumenchord.pianoweave.api.ServerInfoResponse
import com.lumenchord.pianoweave.api.ServerOffer
import com.lumenchord.pianoweave.api.ServerSubscriptionPlan
import com.lumenchord.pianoweave.ui.screens.learn.StripeShopDialog
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import com.lumenchord.pianoweave.ui.viewmodel.checkCheckouts
import com.lumenchord.pianoweave.ui.viewmodel.onReturnedToApp
import com.lumenchord.pianoweave.worker.CheckoutStatusWorker
import kotlinx.coroutines.Job

internal val buildBilling: BillingProvider = StripeBilling

/** Selling through Stripe's own payment pages, opened in the browser. Never for a package on Google Play. */
internal object StripeBilling : BillingProvider {
    override val id = "stripe"

    override fun offers(info: ServerInfoResponse): List<ServerOffer> = usableOffers(info.stripe?.offers)

    override fun plans(info: ServerInfoResponse): List<ServerSubscriptionPlan> =
        usablePlans(info.stripe?.subscriptions?.filter { (it as ServerSubscriptionPlan?) != null })

    override fun onAppStart(context: Context) = CheckoutStatusWorker.schedule(context)

    override fun recover(viewModel: PianoWeaveViewModel, context: Context) = viewModel.checkCheckouts(context)

    override fun onResume(viewModel: PianoWeaveViewModel, context: Context) = viewModel.onReturnedToApp(context)

    @Composable
    override fun Shop(viewModel: PianoWeaveViewModel, context: Context, onDismiss: () -> Unit) =
        StripeShopDialog(viewModel, context, onDismiss)
}

/** What the shop remembers while the view model lives. */
internal class BillingSession {
    /** The product whose payment page (or plan page) is being asked for; nothing else is started meanwhile. */
    var busyProductId by mutableStateOf<String?>(null)

    /** A payment or plan page was opened: what happened there is looked at on the way back. */
    var awayOnPage = false

    var checkJob: Job? = null

    /** When payments were last asked about (elapsedRealtime). */
    var lastCheckAt = 0L

    /** Payments whose "still being processed" note was shown: said once. */
    val processingNoticesShown = mutableSetOf<String>()
}
