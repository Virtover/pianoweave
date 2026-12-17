package com.lumenchord.pianoweave.ui.screens.learn

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.lumenchord.pianoweave.billing.GooglePlayBillingManager
import com.lumenchord.pianoweave.billing.PAYMENT_ISSUE
import com.lumenchord.pianoweave.billing.PlanAction
import com.lumenchord.pianoweave.billing.accountTag
import com.lumenchord.pianoweave.billing.buildBilling
import com.lumenchord.pianoweave.billing.isBoughtElsewhere
import com.lumenchord.pianoweave.billing.manageSubscriptionUrl
import com.lumenchord.pianoweave.billing.packPrice
import com.lumenchord.pianoweave.billing.periodEndPhrase
import com.lumenchord.pianoweave.billing.pickBasePlanOffer
import com.lumenchord.pianoweave.billing.planOffers
import com.lumenchord.pianoweave.billing.planPriceText
import com.lumenchord.pianoweave.billing.replacementModeFor
import com.lumenchord.pianoweave.billing.scheduledChangeMessage
import com.lumenchord.pianoweave.ui.viewmodel.PackVerification
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import com.lumenchord.pianoweave.ui.viewmodel.SubscriptionVerification
import com.lumenchord.pianoweave.ui.viewmodel.verifyGooglePlayPurchaseImpl
import com.lumenchord.pianoweave.ui.viewmodel.verifyGooglePlaySubscriptionImpl
import com.lumenchord.pianoweave.util.findActivity
import com.lumenchord.pianoweave.util.openUrl
import kotlinx.coroutines.launch

/** The plan change started in Play, kept through a rotation while Play's sheet is open. */
private val LaunchedPlanSaver = listSaver<Pair<PlanAction, String>?, String>(
    save = { plan -> if (plan == null) emptyList() else listOf(plan.first.name, plan.second) },
    restore = { saved ->
        if (saved.size == 2) PlanAction.entries.firstOrNull { it.name == saved[0] }?.let { it to saved[1] } else null
    }
)

/** After Play's own error in a purchase flow. */
private val PURCHASE_NOT_COMPLETED = ShopMessage(
    "Purchase not completed",
    "Google Play couldn't complete the purchase. You can try again later."
)

/** Shown when the server couldn't be reached to confirm a purchase: it is kept and confirmed later, never "failed". */
private val SUBSCRIPTION_LATER = ShopMessage(
    "Almost there",
    "Your subscription is paid and saved. We'll confirm it as soon as the server is back; there's nothing more to do."
)
private val PACK_LATER = ShopMessage(
    "Almost there",
    "Your purchase is paid and saved. We'll add the credits as soon as the server is back; there's nothing more to do."
)

/**
 * The shop with Play Billing behind it: loads prices for the server's plans and packs, buys them, and hands each
 * purchase to the server. What it shows is drawn by [ShopPanel] from a [ShopUiState].
 */
@Composable
internal fun PlayShopDialog(
    viewModel: PianoWeaveViewModel,
    context: Context,
    onDismiss: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val activity = LocalContext.current.findActivity() ?: context.findActivity()
    var productDetailsMap by remember { mutableStateOf<Map<String, ProductDetails>>(emptyMap()) }
    var isLoadingProducts by remember { mutableStateOf(true) }
    var isBillingConnected by remember { mutableStateOf(false) }
    var isBillingUnavailable by remember { mutableStateOf(false) }
    // Saveable: a rotation keeps a message not yet dismissed, and never brings back a dismissed one
    var message by rememberSaveable(stateSaver = ShopMessageSaver) { mutableStateOf(null) }
    // From Google confirming a purchase until the server has credited it
    var verifyingProductId by remember { mutableStateOf<String?>(null) }
    // The subscriptions this device's Play account holds: null until Play has answered
    var ownedSubscriptions by remember { mutableStateOf<List<Purchase>?>(null) }
    // The last plan change started here, to explain a switch that waits for the renewal
    var launchedPlan by rememberSaveable(stateSaver = LaunchedPlanSaver) { mutableStateOf(null) }
    // Google Play's page or purchase sheet was opened: what happened there is looked at on the way back
    var awayInPlay by rememberSaveable { mutableStateOf(false) }

    lateinit var billingManager: GooglePlayBillingManager

    /** Asks Play for the plans this device holds and sends each to the server: renewals, restores, lost answers. */
    fun refreshOwnedSubscriptions(recheck: Boolean = false) {
        billingManager.queryOwnedSubscriptions(onFailed = { ownedSubscriptions = emptyList() }) { purchases ->
            ownedSubscriptions = purchases
            purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }.forEach { purchase ->
                val productId = purchase.products.firstOrNull() ?: return@forEach
                coroutineScope.launch {
                    viewModel.verifyGooglePlaySubscriptionImpl(context, productId, purchase.purchaseToken, fromRecovery = true, recheck = recheck)
                }
            }
        }
    }

    /** Says once, calmly, that a move to a lower plan waits for the renewal; the balance then shows it on the cards. */
    fun confirmScheduledChange(newPlan: String) {
        val current = viewModel.activeSubscription
        val end = current?.periodEndsAt?.takeIf { it > 0 }?.let {
            periodEndPhrase(it, System.currentTimeMillis(), com.lumenchord.pianoweave.AppLanguage.is24Hour(context))
        }
        val keep = current?.name?.takeIf { current.productId != null && it.isNotBlank() && it != newPlan }
        message = ShopMessage("Plan change scheduled", scheduledChangeMessage(newPlan, keep, end))
    }

    suspend fun creditSubscription(productId: String, token: String) {
        verifyingProductId = productId
        val result = viewModel.verifyGooglePlaySubscriptionImpl(context, productId, token, fromRecovery = false)
        verifyingProductId = null
        val launched = launchedPlan
        launchedPlan = null
        when (result) {
            SubscriptionVerification.Started, SubscriptionVerification.Recorded -> {
                refreshOwnedSubscriptions()
                if (launched?.first == PlanAction.Switch) confirmScheduledChange(launched.second)
            }
            // Kept and retried in the background; said once per purchase, not again on every recovery
            SubscriptionVerification.Pending -> if (viewModel.billingSession.purchaseNoticesShown.add(token)) message = SUBSCRIPTION_LATER
            SubscriptionVerification.Refused -> message = ShopMessage(
                "Subscription not confirmed",
                "The server couldn't confirm this subscription. If you were charged, Google Play refunds a subscription that isn't confirmed."
            )
            // The view model tells the user (billingNotice); a recheck in flight has nothing to add
            SubscriptionVerification.OwnedByAnotherAccount, SubscriptionVerification.Skipped -> Unit
        }
    }

    billingManager = remember {
        GooglePlayBillingManager(
            context = context,
            onPurchaseCompleted = { token, productId, isSubscription, fromRecovery ->
                coroutineScope.launch {
                    if (isSubscription) {
                        creditSubscription(productId, token)
                        return@launch
                    }
                    // The view model sends a token once at a time, and leaves out recovered packs this server
                    // refused before, doesn't sell, or verified a moment ago
                    if (!fromRecovery) verifyingProductId = productId
                    val result = viewModel.verifyGooglePlayPurchaseImpl(context, productId, token, fromRecovery)
                    if (!fromRecovery) verifyingProductId = null
                    when (result) {
                        PackVerification.Done -> viewModel.refreshUserBalance(context)
                        // Paid, and kept for the server: not a failure, and said once per purchase
                        PackVerification.Pending -> if (viewModel.billingSession.purchaseNoticesShown.add(token)) message = PACK_LATER
                        PackVerification.Skipped -> Unit
                    }
                }
            },
            onPurchaseError = { _ ->
                verifyingProductId = null
                launchedPlan = null
                // Play has usually shown its own error already: said once, calmly, without its technical details
                message = PURCHASE_NOT_COMPLETED
            },
            onPurchasesChanged = {
                // e.g. the plan was cancelled in Google Play: show how it stands now
                refreshOwnedSubscriptions(recheck = true)
                viewModel.refreshUserBalance(context)
                // A deferred change Play accepted without handing back a purchase: the recheck above sends its token
                val launched = launchedPlan
                launchedPlan = null
                if (launched?.first == PlanAction.Switch) confirmScheduledChange(launched.second)
            },
            onPurchasePending = {
                message = ShopMessage(
                    "Payment pending",
                    "Google Play is still waiting for your payment. Your purchase is added once it goes through."
                )
            }
        )
    }

    DisposableEffect(Unit) {
        billingManager.startConnection(
            onFailed = {
                isLoadingProducts = false
                isBillingUnavailable = true
            }
        ) {
            isBillingConnected = true
            // Credits any earlier pack that was paid for but never reached the server; plans come next
            billingManager.recoverUncreditedPurchases(includeSubscriptions = false)
            refreshOwnedSubscriptions()
        }
        onDispose { billingManager.destroy() }
    }

    // Back from Google Play (a cancel, a resubscribe, a closed purchase sheet): the plan may have changed there, so
    // it is checked again now, past the few minutes recovered plans otherwise rest. Once per return; a plan that
    // ended is gone from Play's list, and the balance then says so.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (awayInPlay && isBillingConnected) {
            awayInPlay = false
            // A pack bought while the shop was re-created reached no listener: recovered here
            billingManager.recoverUncreditedPurchases(includeSubscriptions = false)
            refreshOwnedSubscriptions(recheck = true)
            viewModel.refreshUserBalance(context)
        }
    }

    // Job and purchase answers carry only the total, so the free/purchased split may be an estimate
    LaunchedEffect(Unit) { viewModel.refreshUserBalance(context) }

    LaunchedEffect(isBillingConnected, viewModel.serverOffers, viewModel.subscriptionPlans) {
        if (!isBillingConnected) return@LaunchedEffect
        val packIds = viewModel.serverOffers.map { it.productId }
        val planIds = viewModel.subscriptionPlans.mapNotNull { it.productId }
        if (packIds.isEmpty() && planIds.isEmpty()) {
            isLoadingProducts = false
            return@LaunchedEffect
        }
        isLoadingProducts = true
        billingManager.queryProductDetails(packIds, planIds) { detailsList ->
            productDetailsMap = detailsList.associateBy { it.productId }
            isLoadingProducts = false
        }
    }

    val state = playShopState(
        viewModel = viewModel,
        details = productDetailsMap,
        owned = ownedSubscriptions,
        canLaunch = activity != null,
        isLoading = isLoadingProducts,
        unavailable = isBillingUnavailable,
        busyProductId = verifyingProductId,
        endPhrase = shopEndPhrase(context)
    )

    fun openManage(productId: String?) {
        awayInPlay = true
        context.openUrl(manageSubscriptionUrl(productId, context.packageName))
    }

    fun onPlan(plan: ShopPlan) {
        // Managing, resubscribing and fixing a payment happen on Google Play's own page
        if (plan.action == PlanAction.Current) return openManage(plan.productId)
        val act = activity ?: return
        val details = productDetailsMap[plan.productId] ?: return
        val serverPlan = viewModel.subscriptionPlans.firstOrNull { it.productId == plan.productId } ?: return
        val offer = pickBasePlanOffer(details.planOffers(), serverPlan.basePlan) ?: return
        val account = viewModel.billingAccountId
        if (account == null) {
            // The plan is bound to the account the balance names; without it, the server couldn't tell whose it is
            viewModel.refreshUserBalance(context)
            message = ShopMessage("One moment", "Your account is still loading. Try again in a moment.")
            return
        }
        // The running purchase in Play: after a scheduled change it already names the coming plan
        val replacing = if (plan.action == PlanAction.Subscribe) null else runningPurchase(ownedSubscriptions) ?: return
        val action = plan.action
        launchedPlan = action to plan.name
        awayInPlay = true
        billingManager.launchSubscriptionFlow(
            activity = act,
            productDetails = details,
            offerToken = offer.offerToken,
            accountTag = accountTag(account),
            replacing = replacing,
            replacementMode = replacementModeFor(action)
        )
    }

    ShopFrame(
        state = state,
        viewModel = viewModel,
        onPlan = ::onPlan,
        onPack = { pack ->
            val details = productDetailsMap[pack.productId]
            if (activity != null && details != null) {
                awayInPlay = true
                billingManager.launchPurchaseFlow(activity, details)
            }
        },
        onManage = { openManage(state.subscribedProductId) },
        onDismiss = onDismiss
    )

    message?.let { shown ->
        BillingMessageDialog(title = shown.title, text = shown.text, onDismiss = { message = null })
    }
}

/** The shop's content from the view model's billing state and Play's product details. */
private fun playShopState(
    viewModel: PianoWeaveViewModel,
    details: Map<String, ProductDetails>,
    owned: List<Purchase>?,
    canLaunch: Boolean,
    isLoading: Boolean,
    unavailable: Boolean,
    busyProductId: String?,
    endPhrase: (Long) -> String
): ShopUiState {
    val current = viewModel.activeSubscription
    // Switching needs the running plan's purchase on this device's Play account
    val currentPurchase = current?.let { runningPurchase(owned) }
    val canSwitch = currentPurchase != null
    val elsewhere = current?.isBoughtElsewhere(buildBilling.id) == true
    val plans = shopPlans(
        viewModel = viewModel,
        paymentIssue = PAYMENT_ISSUE,
        endPhrase = endPhrase,
        terms = { plan ->
            details[plan.productId.orEmpty()]?.let { pickBasePlanOffer(it.planOffers(), plan.basePlan) }
                ?.let { PlanTerms(planPriceText(it), it.billingPeriod) }
        },
        canBuy = { action, terms -> canLaunch && terms != null && (action == PlanAction.Subscribe || canSwitch) }
    )
    val packs = viewModel.serverOffers.map { offer ->
        val pack = details[offer.productId]
        ShopPack(offer.productId, offer.transcriptionMinutes, pack?.packPrice(), canBuy = canLaunch && pack != null)
    }
    return ShopUiState(
        balance = shopBalance(viewModel, PAYMENT_ISSUE, endPhrase),
        plans = plans,
        packs = packs,
        isLoading = isLoading,
        unavailableMessage = if (unavailable) "Google Play Billing isn't available. Check that you're signed in to the Play Store." else null,
        busyProductId = busyProductId,
        freeMinutes = viewModel.freeMinutes,
        subscribedProductId = current?.productId,
        manageLabel = if (elsewhere) null else "Manage in Google Play",
        cancelNote = "Cancel anytime in Google Play.",
        switchNote = if (elsewhere) BOUGHT_ELSEWHERE_NOTE else if (current != null && owned != null && !canSwitch && plans.any { it.action == PlanAction.Upgrade || it.action == PlanAction.Switch }) {
            "Your plan was bought with another Google Play account. To change it, use Google Play on that account."
        } else null
    )
}

/**
 * The subscription purchase Play holds now: the newest paid one. After a scheduled change it is the token Play
 * replaced the plan with, and names the coming plan, so it can't be found by the current plan's product id.
 */
private fun runningPurchase(owned: List<Purchase>?): Purchase? =
    owned?.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }?.maxByOrNull { it.purchaseTime }
