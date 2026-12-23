package com.lumenchord.pianoweave.ui.screens.learn

import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import androidx.compose.runtime.Immutable
import com.lumenchord.pianoweave.billing.CurrentPlanAction
import com.lumenchord.pianoweave.billing.PlanAction
import com.lumenchord.pianoweave.billing.SubscriptionState

/**
 * What the shop shows, as plain data: the billing provider's shop builds it from the server's answers and
 * prices, and [ShopPanel] draws it, so the panel can be drawn (and tested) without any billing.
 */
@Immutable
data class ShopUiState(
    val balance: ShopBalance,
    /** Lowest level first; the current plan is always among them. */
    val plans: List<ShopPlan> = emptyList(),
    val packs: List<ShopPack> = emptyList(),
    /** Prices are still loading. */
    val isLoading: Boolean = false,
    /** Nothing can be bought: the provider isn't available, or the server doesn't sell through it. */
    val unavailableMessage: String? = null,
    /** A purchase of this product is being confirmed with the server; everything else waits. */
    val busyProductId: String? = null,
    /** The free credits a plan's replace (0: the server gives none). */
    val freeMinutes: Int = 0,
    /** The running plan's product, for the page that manages it; null without a plan. */
    val subscribedProductId: String? = null,
    /** Why switching plans isn't possible from here, e.g. the plan was bought with another account. */
    val switchNote: String? = null,
    /** The footer's link to the running plan's page; null when it can't be managed from here. */
    val manageLabel: String? = str(R.string.shop_manage_plan),
    /** Under the plans, for someone without one. */
    val cancelNote: String = str(R.string.shop_cancel_anytime)
) {
    val isEmpty: Boolean get() = !isLoading && plans.isEmpty() && packs.isEmpty()

    /** The tab the shop opens on: credit packs for a subscriber, plans for anyone else. */
    val defaultTab: ShopTab get() = if (subscribedProductId != null) ShopTab.Packs else ShopTab.Plans
}

@Immutable
data class ShopBalance(
    val total: Int?,
    /** Plan or free credits left of [total]; null when the server doesn't split it. */
    val periodCredits: Int? = null,
    /** Purchased credits left of [total]; negative while a refund is owed. */
    val paidCredits: Int? = null,
    /** The plan the period credits come from; null for free credits. */
    val planName: String? = null,
    /** Credits a plan gives each period; for the explanation. */
    val planMinutes: Int? = null,
    val unlimited: Boolean = false,
    /** The plan's renewal or end ("Renews on …"), for the balance of an unlimited plan. */
    val planStatus: String? = null,
    /** An unlimited account's busy day: its jobs run one at a time for now. */
    val heavyUse: Boolean = false,
    val developer: Boolean = false,
    val freeMinutes: Int = 0,
    /** "every 30 days", from the server's period. */
    val freeEvery: String? = null,
    /** "They reset in 3 days, 4 hrs.", for the explanation of free credits. */
    val renewal: String = "",
    /** Servers from before monthly minutes: "Free 30 credits renewal in: …". */
    val legacyRenewal: String? = null
)

@Immutable
data class ShopPlan(
    val productId: String,
    val name: String,
    /** "100 Credits a month" or "Unlimited transcriptions". */
    val allowance: String,
    /** "19.99 PLN / month"; null while there is no price yet. */
    val price: String?,
    val action: PlanAction,
    val isUnlimited: Boolean = false,
    /** The fair-use note under an unlimited plan. */
    val note: String? = null,
    /** For the current plan: "Renews on …", "Ends on …" or the payment issue. */
    val status: String? = null,
    val state: SubscriptionState? = null,
    /** One quiet line at the bottom of the card, e.g. that a scheduled change can be undone later. */
    val hint: String? = null,
    /** For the current plan: what its card offers; null falls back to what [state] implies. */
    val currentAction: CurrentPlanAction? = null,
    /** It can be bought now (its price known, nothing else in progress). */
    val canBuy: Boolean = false,
    /** False when the running plan was bought elsewhere: the card then has no button. */
    val hasAction: Boolean = true
)

@Immutable
data class ShopPack(
    val productId: String,
    val credits: Int,
    /** Null while there is no price yet. */
    val price: String?,
    val canBuy: Boolean = false
)
