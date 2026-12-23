package com.lumenchord.pianoweave.ui.screens.learn

import androidx.compose.ui.text.style.TextAlign
import com.lumenchord.pianoweave.plural
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lumenchord.pianoweave.api.ActiveSubscription
import com.lumenchord.pianoweave.api.ServerSubscriptionPlan
import com.lumenchord.pianoweave.billing.NOT_OFFERED_TEXT
import com.lumenchord.pianoweave.billing.PlanAction
import com.lumenchord.pianoweave.billing.SCHEDULED_CHANGE_HINT
import com.lumenchord.pianoweave.billing.SubscriptionState
import com.lumenchord.pianoweave.billing.buildBilling
import com.lumenchord.pianoweave.billing.currentPlanAction
import com.lumenchord.pianoweave.billing.freeCreditsPeriodText
import com.lumenchord.pianoweave.billing.isBoughtElsewhere
import com.lumenchord.pianoweave.billing.isUnlimited
import com.lumenchord.pianoweave.billing.longerVideosText
import com.lumenchord.pianoweave.billing.PeriodEnd
import com.lumenchord.pianoweave.billing.periodEnd
import com.lumenchord.pianoweave.billing.planAction
import com.lumenchord.pianoweave.billing.planAllowanceText
import com.lumenchord.pianoweave.billing.scheduledProductId
import com.lumenchord.pianoweave.billing.scheduledStartText
import com.lumenchord.pianoweave.billing.subscriptionState
import com.lumenchord.pianoweave.billing.subscriptionStatusText
import com.lumenchord.pianoweave.ui.components.AccentButton
import com.lumenchord.pianoweave.ui.components.DialogHeader
import com.lumenchord.pianoweave.ui.components.DialogSurface
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel

/** A message the shop shows over itself: a failed purchase, or what happens next with one. */
internal data class ShopMessage(val title: String, val text: String)

/** Keeps an undismissed message through a rotation; a dismissed one (null) stays dismissed. */
internal val ShopMessageSaver = listSaver<ShopMessage?, String>(
    save = { message -> if (message == null) emptyList() else listOf(message.title, message.text) },
    restore = { saved -> if (saved.size == 2) ShopMessage(saved[0], saved[1]) else null }
)

/**
 * The shop of this build's billing provider; on a server that sells only through others, the balance with a note
 * that purchases aren't available.
 */
@Composable
internal fun ShopHost(viewModel: PianoWeaveViewModel, context: Context, onDismiss: () -> Unit) {
    if (viewModel.billingProviders.isEmpty() || viewModel.isBillingOffered) {
        buildBilling.Shop(viewModel, context, onDismiss)
        return
    }
    LaunchedEffect(Unit) { viewModel.refreshUserBalance(context) }
    val plan = viewModel.activeSubscription
    ShopFrame(
        state = ShopUiState(
            balance = shopBalance(viewModel, RENEWAL_FAILED, shopEndPhrase(context)),
            unavailableMessage = NOT_OFFERED_TEXT,
            subscribedProductId = plan?.productId,
            manageLabel = null,
            switchNote = BOUGHT_ELSEWHERE_NOTE.takeIf { plan?.isBoughtElsewhere(buildBilling.id) == true }
        ),
        viewModel = viewModel,
        onPlan = {},
        onPack = {},
        onManage = {},
        onDismiss = onDismiss
    )
}

/** A failed renewal payment, where the provider has no words of its own for it. */
internal val RENEWAL_FAILED: String get() = str(R.string.shop_renewal_failed)


/** [periodEnd] from now, in the device's clock format. */
internal fun shopEndPhrase(context: Context): (Long) -> PeriodEnd {
    val is24Hour = com.lumenchord.pianoweave.AppLanguage.is24Hour(context)
    return { periodEnd(it, System.currentTimeMillis(), is24Hour) }
}

/** [ShopPanel] in its dialog. */
@Composable
internal fun ShopFrame(
    state: ShopUiState,
    viewModel: PianoWeaveViewModel,
    onPlan: (ShopPlan) -> Unit,
    onPack: (ShopPack) -> Unit,
    onManage: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            ShopPanel(
                state = state,
                onPlan = onPlan,
                onPack = onPack,
                onManage = onManage,
                onClose = onDismiss,
                selectedTab = viewModel.shopSelectedTab,
                onSelectedTab = { viewModel.shopSelectedTab = it },
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .heightIn(max = 720.dp)
                    .wrapContentHeight()
            )
        }
    }
}

/** A plan's price ("19.99 PLN / month") and ISO 8601 billing period, as far as the provider knows them. */
internal data class PlanTerms(val price: String?, val billingPeriod: String?)

/**
 * The plan cards from the server's plans: [terms] gives each its price, [canBuy] says if it can be bought or
 * switched to now. A plan bought through another provider makes every card plain, without a button.
 */
internal fun shopPlans(
    viewModel: PianoWeaveViewModel,
    paymentIssue: String,
    endPhrase: (Long) -> PeriodEnd,
    terms: (ServerSubscriptionPlan) -> PlanTerms?,
    canBuy: (PlanAction, PlanTerms?) -> Boolean
): List<ShopPlan> {
    val current = viewModel.activeSubscription
    val elsewhere = current?.isBoughtElsewhere(buildBilling.id) == true
    val plans = viewModel.subscriptionPlans.map { plan ->
        val id = plan.productId.orEmpty()
        val planTerms = terms(plan)
        val action = planAction(current, id, plan.level ?: 0)
        val isCurrent = action == PlanAction.Current
        ShopPlan(
            productId = id,
            name = plan.name?.takeIf { it.isNotBlank() } ?: id,
            allowance = planAllowanceText(plan.minutesPerPeriod, plan.isUnlimited, planTerms?.billingPeriod),
            price = planTerms?.price,
            action = action,
            isUnlimited = plan.isUnlimited,
            status = when {
                current == null -> null
                isCurrent -> subscriptionStatusText(current, paymentIssue, endPhrase)
                action == PlanAction.Scheduled -> scheduledStartText(current, endPhrase)
                else -> null
            },
            state = if (isCurrent) current?.subscriptionState else null,
            currentAction = if (isCurrent && current != null) currentPlanAction(current) else null,
            hint = if (isCurrent && !elsewhere && current != null && current.scheduledProductId != null &&
                current.subscriptionState == SubscriptionState.Active
            ) SCHEDULED_CHANGE_HINT else null,
            // A plan that allows longer videos than the server's general limit says so
            note = longerVideosText(plan.maxVideoLengthMinutes, viewModel.serverMaxVideoLengthMinutes),
            canBuy = !elsewhere && canBuy(action, planTerms),
            hasAction = !elsewhere
        )
    }.toMutableList()
    // A running plan the server no longer offers is still shown, so its state and the way to manage it stay
    if (current != null && plans.none { it.action == PlanAction.Current }) {
        plans.add(0, unlistedPlan(current, paymentIssue, endPhrase, hasAction = !elsewhere))
    }
    return plans
}

private fun unlistedPlan(
    current: ActiveSubscription,
    paymentIssue: String,
    endPhrase: (Long) -> PeriodEnd,
    hasAction: Boolean
): ShopPlan {
    val unlimited = current.minutesPerPeriod == null
    return ShopPlan(
        productId = current.productId.orEmpty(),
        name = current.name?.takeIf { it.isNotBlank() } ?: str(R.string.shop_your_plan),
        allowance = planAllowanceText(current.minutesPerPeriod, unlimited, null),
        price = null,
        action = PlanAction.Current,
        isUnlimited = unlimited,
        status = subscriptionStatusText(current, paymentIssue, endPhrase),
        state = current.subscriptionState,
        currentAction = currentPlanAction(current),
        hasAction = hasAction
    )
}

/** The balance card from the view model's billing state. */
internal fun shopBalance(viewModel: PianoWeaveViewModel, paymentIssue: String, endPhrase: (Long) -> PeriodEnd): ShopBalance {
    val current = viewModel.activeSubscription
    val fm = viewModel.freeMinutes
    val grantSec = viewModel.freeMinutesSecondsUntilNextGrant
    val paid = viewModel.paidCredits
    val credits = viewModel.userCredits
    val renewal = when {
        // The server waits with the renewal until a refund is paid back
        paid != null && paid < 0 -> str(R.string.shop_reset_when_paid)
        grantSec == null -> ""
        grantSec <= 0 -> str(R.string.shop_resetting_now)
        else -> str(R.string.shop_reset_in, formatRenewalTime(grantSec))
    }
    // Servers from before monthly minutes top one balance up to fm
    val legacyRenewal = if (viewModel.freeCredits == null && grantSec != null && credits != null && credits <= fm && fm > 0) {
        if (grantSec <= 0) str(R.string.shop_legacy_renewal_ready, fm) else str(R.string.shop_legacy_renewal_in, fm, formatRenewalTime(grantSec))
    } else null
    val planMinutes = current?.minutesPerPeriod
    return ShopBalance(
        total = credits,
        periodCredits = viewModel.freeCredits,
        paidCredits = paid,
        planName = current?.name?.takeIf { it.isNotBlank() } ?: current?.let { str(R.string.shop_your_plan_lower) },
        planMinutes = planMinutes,
        unlimited = viewModel.isUnlimitedPlan,
        planStatus = current?.let { subscriptionStatusText(it, paymentIssue, endPhrase) },
        heavyUse = viewModel.isUnlimitedHeavyUse,
        developer = viewModel.isDeveloper,
        freeMinutes = fm,
        freeEvery = freeCreditsPeriodText(viewModel.freeMinutesPeriod),
        renewal = renewal,
        legacyRenewal = legacyRenewal
    )
}

private fun formatRenewalTime(seconds: Long): String {
    val days = seconds / 86400
    val hours = (seconds % 86400) / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return when {
        days > 0 -> str(R.string.shop_duration_pair, plural(R.plurals.shop_days, days.toInt()), plural(R.plurals.shop_hrs, hours.toInt()))
        hours > 0 -> str(R.string.shop_duration_pair, plural(R.plurals.shop_hrs, hours.toInt()), plural(R.plurals.shop_mins, mins.toInt()))
        mins > 0 -> str(R.string.shop_duration_pair, plural(R.plurals.shop_mins, mins.toInt()), plural(R.plurals.shop_secs_short, secs.toInt()))
        else -> plural(R.plurals.shop_secs, secs.toInt())
    }
}

/** A short billing message with one OK: a failed purchase, a scheduled plan change, a subscription refused. */
@Composable
internal fun BillingMessageDialog(
    title: String,
    text: String,
    onDismiss: () -> Unit,
    icon: ImageVector = Icons.Default.ShoppingCart
) {
    val appTheme = LocalAppTheme.current
    val gold = appTheme.primaryColor
    val slate = MaterialTheme.colorScheme.tertiaryContainer
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            DialogSurface(
                light = gold,
                modifier = Modifier.fillMaxWidth(0.98f).wrapContentHeight(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, slate)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    DialogHeader(title = title, icon = icon, onClose = onDismiss, titleColor = gold)
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                        lineHeight = 22.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    AccentButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                        // Softer at night, like the shop's other lit buttons
                        glowStrength = if (appTheme.isLight) 1f else 0.35f,
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = gold,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        )
                    ) {
                        Text(text = str(R.string.common_ok), fontWeight = FontWeight.Black, fontSize = 13.sp, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
