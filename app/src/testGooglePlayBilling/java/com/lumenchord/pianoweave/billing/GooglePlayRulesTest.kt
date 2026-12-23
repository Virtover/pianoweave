package com.lumenchord.pianoweave.billing

import com.lumenchord.pianoweave.AppTextRule
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams.ReplacementMode
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.lumenchord.pianoweave.api.ServerInfoResponse
import com.lumenchord.pianoweave.api.VerifySubscriptionResponse
import com.lumenchord.pianoweave.api.httpError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/** Google Play's own rules for plans, prices and the server's answers. */
class GooglePlayRulesTest {
    @get:Rule val text = AppTextRule()


    private val gson = Gson()

    // --- Offer selection ---

    private val offers = listOf(
        PlanOffer("pro-yearly", null, "t-yearly"),
        PlanOffer("pro-monthly", "intro-50", "t-intro"),
        PlanOffer("pro-monthly", null, "t-monthly"),
        PlanOffer("pro-monthly", "", "t-monthly-empty-id")
    )

    @Test
    fun picksThePlainOfferOfTheNamedBasePlan() {
        assertEquals("t-monthly", pickBasePlanOffer(offers, "pro-monthly")?.offerToken)
        assertEquals("t-yearly", pickBasePlanOffer(offers, "pro-yearly")?.offerToken)
    }

    @Test
    fun neverPicksAPromotionalOffer() {
        assertNull(pickBasePlanOffer(listOf(PlanOffer("pro-monthly", "intro-50", "t")), "pro-monthly"))
    }

    @Test
    fun withoutABasePlanPicksTheFirstPlainOffer() {
        assertEquals("t-yearly", pickBasePlanOffer(offers, null)?.offerToken)
        assertEquals("t-yearly", pickBasePlanOffer(offers, "")?.offerToken)
    }

    @Test
    fun anUnknownBasePlanHasNoOffer() {
        assertNull(pickBasePlanOffer(offers, "unlimited-monthly"))
        assertNull(pickBasePlanOffer(emptyList(), null))
    }

    @Test
    fun upgradesChargeTheDifferenceNowAndDowngradesWaitForTheRenewal() {
        assertEquals(ReplacementMode.CHARGE_PRORATED_PRICE, replacementModeFor(PlanAction.Upgrade))
        assertEquals(ReplacementMode.DEFERRED, replacementModeFor(PlanAction.Switch))
        assertNull(replacementModeFor(PlanAction.Subscribe))
        assertNull(replacementModeFor(PlanAction.Current))
        assertNull(replacementModeFor(PlanAction.Scheduled))
    }

    @Test
    fun planPriceIsPerPeriod() {
        val offer = PlanOffer("pro-monthly", null, "t", 19_990_000, "PLN", "19,99 zł", "P1M")
        assertEquals("19.99 PLN / month", planPriceText(offer, Locale.US))
        assertEquals("19,99 PLN / month", planPriceText(offer, Locale.GERMANY))
        // Without a period, the price alone; with an unknown currency, Play's own text
        assertEquals("19.99 PLN", planPriceText(offer.copy(billingPeriod = null), Locale.US))
        assertEquals("19,99 zł / month", planPriceText(offer.copy(currencyCode = "XXQ"), Locale.US))
        assertNull(planPriceText(null))
        assertNull(planPriceText(PlanOffer("b", null, "t")))
    }

    @Test
    fun playAnswersWithoutAPurchaseAreNotErrors() {
        assertEquals(PurchaseUpdateAction.Handle, purchaseUpdateAction(BillingResponseCode.OK, hasPurchases = true))
        // A subscription cancelled in Play comes back as OK with no purchases
        assertEquals(PurchaseUpdateAction.Recover, purchaseUpdateAction(BillingResponseCode.OK, hasPurchases = false))
        assertEquals(PurchaseUpdateAction.Recover, purchaseUpdateAction(BillingResponseCode.ITEM_ALREADY_OWNED, hasPurchases = false))
        assertEquals(PurchaseUpdateAction.Ignore, purchaseUpdateAction(BillingResponseCode.USER_CANCELED, hasPurchases = false))
        for (code in listOf(BillingResponseCode.ERROR, BillingResponseCode.SERVICE_UNAVAILABLE, BillingResponseCode.BILLING_UNAVAILABLE, BillingResponseCode.DEVELOPER_ERROR)) {
            assertEquals("$code", PurchaseUpdateAction.Error, purchaseUpdateAction(code, hasPurchases = false))
        }
    }

    @Test
    fun manageLinkNamesTheProductAndPackage() {
        assertEquals(
            "https://play.google.com/store/account/subscriptions?sku=sub_pro&package=com.lumenchord.pianoweave",
            manageSubscriptionUrl("sub_pro", "com.lumenchord.pianoweave")
        )
        assertEquals(
            "https://play.google.com/store/account/subscriptions?package=com.lumenchord.pianoweave",
            manageSubscriptionUrl(null, "com.lumenchord.pianoweave")
        )
    }

    @Test
    fun verificationOutcomes() {
        for (code in listOf(400, 401, 403, 404, 408, 409, 422, 429, 500, 502, 503)) {
            assertEquals("$code", VerificationOutcome.Retry, verificationOutcome(code, null, null))
        }
        // Only two final answers
        assertEquals(VerificationOutcome.Drop, verificationOutcome(400, null, UNKNOWN_SUBSCRIPTION_PURCHASE))
        assertEquals(VerificationOutcome.OwnedByAnotherAccount, verificationOutcome(409, SUBSCRIPTION_OWNED))
        // A plan missing from the server's settings for a moment is not final
        assertEquals(VerificationOutcome.Retry, verificationOutcome(400, null, "Unknown subscription"))
    }

    @Test
    fun verificationOutcomeReadsTheErrorCode() {
        val owned = """{"detail": {"message": "This subscription belongs to another account", "error_code": "subscription_owned"}}"""
        assertEquals(VerificationOutcome.OwnedByAnotherAccount, verificationOutcome(httpError(409, owned)))
        assertEquals(VerificationOutcome.Drop, verificationOutcome(httpError(400, """{"detail": "Unknown subscription purchase"}""")))
        // Not final: the purchase is kept and tried again, never lost
        assertEquals(VerificationOutcome.Retry, verificationOutcome(httpError(400, """{"detail": "Unknown subscription"}""")))
        assertEquals(VerificationOutcome.Retry, verificationOutcome(httpError(409, """{"detail": "Google Play billing is disabled"}""")))
        assertEquals(VerificationOutcome.Retry, verificationOutcome(httpError(429, "", "Retry-After", "30")))
    }

    @Test
    fun serverInfoReadsPlansAndOlderServersHaveNone() {
        val info = gson.fromJson(
            """{"billing_provider": "google_play", "offers": [], "welcome_minutes": 20, "unlimited_daily_minutes": 300,
               "subscriptions": [
                 {"product_id": "sub_pro", "base_plan": "pro-monthly", "name": "Pro", "minutes_per_period": 100, "unlimited": false, "level": 1},
                 {"product_id": "sub_unlimited", "base_plan": null, "name": "Unlimited", "minutes_per_period": null, "unlimited": true, "level": 2}
               ]}""",
            ServerInfoResponse::class.java
        )
        assertEquals(setOf("google_play"), info.offeredProviders())
        val plans = GooglePlayBilling.plans(info)
        assertEquals(2, plans.size)
        assertEquals("pro-monthly", plans[0].basePlan)
        assertEquals(100, plans[0].minutesPerPeriod)
        assertFalse(plans[0].isUnlimited)
        assertTrue(plans[1].isUnlimited)
        assertNull(plans[1].basePlan)
        // A cap from an older server is read past, not trusted
        assertEquals(20, info.welcomeMinutes)

        val old = gson.fromJson("""{"billing_provider": "google_play", "offers": []}""", ServerInfoResponse::class.java)
        assertTrue(usablePlans(old.subscriptions).isEmpty())
        assertNull(old.welcomeMinutes)
    }

    @Test
    fun verifyResponseCarriesTheBalance() {
        val response = gson.fromJson(
            """{"user_id": "u1", "status": "started", "granted_minutes": 100, "acknowledged": true,
               "balance": {"user_id": "u1", "minutes": 100, "subscription": {"product_id": "sub_pro", "level": 1}}}""",
            VerifySubscriptionResponse::class.java
        )
        assertEquals("started", response.status)
        assertEquals(100, response.balance!!.minutes)
        assertEquals("sub_pro", response.balance!!.subscription!!.productId)
    }

    @Test
    fun pendingPurchasesStoredBeforeSubscriptionsAreProducts() {
        val type = object : TypeToken<List<PendingPurchase>>() {}.type
        val old: List<PendingPurchase> = gson.fromJson(
            """[{"productId": "credits_100", "purchaseToken": "t", "serverUrl": "https://s/", "userId": "u", "timestamp": 1}]""",
            type
        )
        assertFalse(old.single().isSubscription)
        val stored = gson.toJson(listOf(PendingPurchase("sub_pro", "t2", "https://s/", "u", type = PendingPurchase.TYPE_SUBSCRIPTION)))
        val back: List<PendingPurchase> = gson.fromJson(stored, type)
        assertTrue(back.single().isSubscription)
    }

    @Test
    fun aSubscriptionIsToldFromAPackByThePurchaseItself() {
        val subscription = """{"orderId": "GPA.1", "packageName": "p", "productId": "sub_pro", "purchaseTime": 1,
            "purchaseState": 0, "purchaseToken": "t", "quantity": 1, "autoRenewing": true, "acknowledged": false}"""
        val cancelled = subscription.replace("\"autoRenewing\": true", "\"autoRenewing\": false")
        val pack = """{"orderId": "GPA.2", "packageName": "p", "productId": "credits_100", "purchaseTime": 1,
            "purchaseState": 0, "purchaseToken": "t", "quantity": 1, "acknowledged": false}"""
        assertTrue(isSubscriptionPurchaseJson(subscription))
        assertTrue(isSubscriptionPurchaseJson(cancelled))
        assertFalse(isSubscriptionPurchaseJson(pack))
        assertFalse(isSubscriptionPurchaseJson(null))
        assertFalse(isSubscriptionPurchaseJson("not json"))
        assertFalse(isSubscriptionPurchaseJson("[]"))
    }
}
