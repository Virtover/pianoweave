package com.lumenchord.pianoweave.billing

import android.content.Context
import androidx.compose.runtime.Composable
import com.lumenchord.pianoweave.api.ActiveSubscription
import com.lumenchord.pianoweave.api.ServerInfoResponse
import com.lumenchord.pianoweave.api.ServerOffer
import com.lumenchord.pianoweave.api.ServerSubscriptionPlan
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel

/**
 * The one way this build sells credits and plans, chosen by BILLING_PROVIDER in config.txt at build time (see
 * app/build.gradle.kts). Each provider is a source set of its own (app/src/<provider>Billing), and a build contains
 * exactly one of them. Such a source set defines:
 * - `buildBilling`: its [BillingProvider];
 * - `BillingSession`: what its shop remembers while the view model lives;
 * - `api.ProviderServerInfo`: the fields of server-info it reads, as the base class of [ServerInfoResponse].
 *
 * Everything in main/ must stay neutral: it never names what another provider's build contains.
 */
internal interface BillingProvider {
    /** The provider's name in server-info's billing_providers and in a balance's subscription. */
    val id: String

    /** The credit packs [info] sells through this provider. */
    fun offers(info: ServerInfoResponse): List<ServerOffer>

    /** The plans [info] sells through this provider, lowest level first. */
    fun plans(info: ServerInfoResponse): List<ServerSubscriptionPlan>

    /** On app start, before anything is known about the server: background retries of unfinished purchases. */
    fun onAppStart(context: Context)

    /** After each balance: purchases not yet recorded by the server are sent or asked about again. */
    fun recover(viewModel: PianoWeaveViewModel, context: Context)

    /** The app came back to the foreground. */
    fun onResume(viewModel: PianoWeaveViewModel, context: Context)

    /** The shop: what can be bought, buying it, and managing a running plan. */
    @Composable
    fun Shop(viewModel: PianoWeaveViewModel, context: Context, onDismiss: () -> Unit)
}

/** A billing message to show over the app. */
data class BillingNotice(val title: String, val text: String)

/** The provider of plans and servers from before the server named it: there was only this one. */
const val LEGACY_PROVIDER = "google_play"

/**
 * The providers the server sells through: `billing_providers`, or on older servers the single `billing_provider`.
 * Empty means the server charges for nothing.
 */
fun ServerInfoResponse.offeredProviders(): Set<String> =
    (billingProviders ?: listOf(billingProvider))
        .mapNotNull { it?.trim()?.lowercase() }
        .filter { it.isNotEmpty() && it != "none" }
        .toSet()

/** The plan was bought through another provider than [providerId], so it can't be changed or managed here. */
fun ActiveSubscription.isBoughtElsewhere(providerId: String): Boolean =
    (provider?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: LEGACY_PROVIDER) != providerId

/** Why this build can't sell anything on a server that sells through other providers only. */
const val NOT_OFFERED_TEXT =
    "Purchases aren't available in this version of the app. Your credits and plan still work here."
