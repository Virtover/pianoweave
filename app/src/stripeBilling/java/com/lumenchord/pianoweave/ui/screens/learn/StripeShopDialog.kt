package com.lumenchord.pianoweave.ui.screens.learn

import com.lumenchord.pianoweave.billing.PeriodEnd
import androidx.compose.ui.text.style.TextAlign
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.lumenchord.pianoweave.billing.BOUGHT_IN_PLAY_NOTE
import com.lumenchord.pianoweave.billing.LEGACY_PROVIDER
import com.lumenchord.pianoweave.billing.PAYMENT_ISSUE
import com.lumenchord.pianoweave.billing.PlanAction
import com.lumenchord.pianoweave.billing.billingPeriod
import com.lumenchord.pianoweave.billing.buildBilling
import com.lumenchord.pianoweave.billing.isBoughtElsewhere
import com.lumenchord.pianoweave.billing.priceText
import com.lumenchord.pianoweave.billing.scheduledProductId
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import com.lumenchord.pianoweave.ui.viewmodel.changeRenewal
import com.lumenchord.pianoweave.ui.viewmodel.openPlanPage
import com.lumenchord.pianoweave.ui.viewmodel.startCheckout

/**
 * The shop with Stripe behind it: prices come from the server, paying and managing a plan happen on Stripe's pages in
 * the browser, and only the server says whether something was paid. Messages are shown by the view model's
 * billingNotice, as a payment may be confirmed after the shop was closed.
 */
@Composable
internal fun StripeShopDialog(viewModel: PianoWeaveViewModel, context: Context, onDismiss: () -> Unit) {
    // Job answers carry only the total, so the free/purchased split may be an estimate
    LaunchedEffect(Unit) { viewModel.refreshUserBalance(context) }

    var askAboutChange by rememberSaveable { mutableStateOf(false) }
    // With a change waiting for the renewal, the payment page can neither cancel nor change the plan
    val manage = {
        if (viewModel.activeSubscription?.scheduledProductId != null) askAboutChange = true else viewModel.openPlanPage(context, null)
    }
    if (askAboutChange) {
        WaitingChangeDialog(
            onKeep = { askAboutChange = false; viewModel.changeRenewal(context, cancel = false) },
            onCancelPlan = { askAboutChange = false; viewModel.changeRenewal(context, cancel = true) },
            onPaymentPage = { askAboutChange = false; viewModel.openPlanPage(context, null) },
            onDismiss = { askAboutChange = false }
        )
    }

    val state = stripeShopState(viewModel, shopEndPhrase(context))
    ShopFrame(
        state = state,
        viewModel = viewModel,
        onPlan = { plan ->
            when (plan.action) {
                PlanAction.Subscribe -> viewModel.startCheckout(context, plan.productId, isPlan = true)
                // Managing, resubscribing and fixing a payment
                PlanAction.Current -> manage()
                PlanAction.Upgrade, PlanAction.Switch ->
                    if (viewModel.activeSubscription?.scheduledProductId != null) manage() else viewModel.openPlanPage(context, plan.productId)
                PlanAction.Scheduled -> Unit
            }
        },
        onPack = { pack -> viewModel.startCheckout(context, pack.productId, isPlan = false) },
        onManage = manage,
        onDismiss = onDismiss
    )
}

@Composable
private fun WaitingChangeDialog(onKeep: () -> Unit, onCancelPlan: () -> Unit, onPaymentPage: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.stripe_change_waiting_title)) },
        text = { Text(str(R.string.stripe_change_waiting_text)) },
        confirmButton = {
            Column {
                TextButton(onClick = onKeep) { Text(str(R.string.stripe_keep_plan), textAlign = TextAlign.Start) }
                TextButton(onClick = onCancelPlan) { Text(str(R.string.stripe_cancel_at_end), textAlign = TextAlign.Start) }
                TextButton(onClick = onPaymentPage) { Text(str(R.string.stripe_payment_details), textAlign = TextAlign.Start) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.common_back)) } }
    )
}

private fun stripeShopState(viewModel: PianoWeaveViewModel, endPhrase: (Long) -> PeriodEnd): ShopUiState {
    val current = viewModel.activeSubscription
    val elsewhere = current?.isBoughtElsewhere(buildBilling.id) == true
    return ShopUiState(
        balance = shopBalance(viewModel, PAYMENT_ISSUE, endPhrase),
        plans = shopPlans(
            viewModel = viewModel,
            paymentIssue = PAYMENT_ISSUE,
            endPhrase = endPhrase,
            terms = { PlanTerms(it.priceText(), it.billingPeriod) },
            canBuy = { _, terms -> terms?.price != null }
        ),
        packs = viewModel.serverOffers.map { offer ->
            val price = offer.priceText()
            ShopPack(offer.productId, offer.transcriptionMinutes, price, canBuy = price != null)
        },
        busyProductId = viewModel.billingSession.busyProductId,
        freeMinutes = viewModel.freeMinutes,
        subscribedProductId = current?.productId,
        manageLabel = if (elsewhere) null else str(R.string.shop_manage_plan),
        switchNote = when {
            !elsewhere -> null
            current.provider == null || current.provider == LEGACY_PROVIDER -> BOUGHT_IN_PLAY_NOTE
            else -> BOUGHT_ELSEWHERE_NOTE
        }
    )
}
