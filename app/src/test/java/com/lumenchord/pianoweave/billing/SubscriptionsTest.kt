package com.lumenchord.pianoweave.billing

import com.lumenchord.pianoweave.AppTextRule
import com.google.gson.Gson
import com.lumenchord.pianoweave.api.ActiveSubscription
import com.lumenchord.pianoweave.api.ServerSubscriptionPlan
import com.lumenchord.pianoweave.api.UserBalanceResponse
import com.lumenchord.pianoweave.ui.screens.learn.notEnoughCreditsText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private const val ISSUE = "Payment issue — update it"

class SubscriptionsTest {
    @get:Rule val text = AppTextRule()


    // --- Account binding ---

    @Test
    fun accountTagIsLowercaseHexSha256OfTheUserId() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", accountTag(""))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", accountTag("abc"))
        val tag = accountTag("google:1234567890")
        assertEquals(64, tag.length)
        assertTrue(tag.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun accountTagHashesUtf8() {
        // "zażółć" in UTF-8, not the platform charset
        assertEquals(accountTag(String("zażółć".toByteArray(Charsets.UTF_8), Charsets.UTF_8)), accountTag("zażółć"))
        assertEquals(64, accountTag("zażółć").length)
    }

    // --- Plan changes ---

    private val pro = ActiveSubscription(productId = "sub_pro", level = 1)

    @Test
    fun planActionsFollowTheLevels() {
        assertEquals(PlanAction.Subscribe, planAction(null, "sub_pro", 1))
        assertEquals(PlanAction.Subscribe, planAction(ActiveSubscription(productId = null), "sub_pro", 1))
        assertEquals(PlanAction.Current, planAction(pro, "sub_pro", 1))
        assertEquals(PlanAction.Upgrade, planAction(pro, "sub_unlimited", 2))
        val unlimited = ActiveSubscription(productId = "sub_unlimited", level = 2)
        assertEquals(PlanAction.Switch, planAction(unlimited, "sub_pro", 1))
    }

    @Test
    fun usablePlansDropThoseWithoutAProductAndPutUnlimitedLast() {
        val plans = usablePlans(
            listOf(
                ServerSubscriptionPlan(productId = "sub_unlimited", unlimited = true, level = 2),
                ServerSubscriptionPlan(productId = null, level = 1),
                ServerSubscriptionPlan(productId = "sub_pro", minutesPerPeriod = 100, unlimited = false, level = 1)
            )
        )
        assertEquals(listOf("sub_pro", "sub_unlimited"), plans.map { it.productId })
        assertTrue(usablePlans(null).isEmpty())
    }

    // --- Texts ---

    @Test
    fun billingPeriodsInWords() {
        assertEquals("month", billingPeriodText("P1M"))
        assertEquals("3 months", billingPeriodText("P3M"))
        assertEquals("year", billingPeriodText("P1Y"))
        assertEquals("week", billingPeriodText("P1W"))
        assertEquals("4 weeks", billingPeriodText("P4W"))
        assertNull(billingPeriodText(null))
        assertNull(billingPeriodText("1M"))
        assertNull(billingPeriodText("P0M"))
    }

    @Test
    fun formatMoneyUsesTheCurrencysDigits() {
        assertEquals("1,000 JPY", formatMoney(1_000_000_000, "JPY", Locale.US))
        assertEquals("4.99 USD", formatMoney(4_990_000, "USD", Locale.US))
        assertNull(formatMoney(1, "nope", Locale.US))
    }

    @Test
    fun allowanceTexts() {
        assertEquals("100 Credits a month", planAllowanceText(100, false, "P1M"))
        assertEquals("100 Credits every 3 months", planAllowanceText(100, false, "P3M"))
        assertEquals("1 Credit a week", planAllowanceText(1, false, "P1W"))
        assertEquals("100 Credits each period", planAllowanceText(100, false, null))
        assertEquals("Unlimited transcriptions", planAllowanceText(null, true, "P1M"))
        assertEquals("Unlimited transcriptions", planAllowanceText(null, false, "P1M"))
    }

    @Test
    fun statusTextsByState() {
        val phrase = { _: Long -> PeriodEnd(EndKind.Date, "Dec 17, 2026") }
        val active = ActiveSubscription(productId = "p", periodEndsAt = 1, autoRenewing = true, state = "ACTIVE")
        assertEquals("Renews on Dec 17, 2026", subscriptionStatusText(active, ISSUE, phrase))
        assertEquals("Ends on Dec 17, 2026", subscriptionStatusText(active.copy(state = "CANCELED", autoRenewing = false), ISSUE, phrase))
        assertEquals("Ends today at 21:14", subscriptionStatusText(active.copy(state = "CANCELED"), ISSUE, { PeriodEnd(EndKind.Today, "21:14") }))
        assertEquals(SubscriptionState.GracePeriod, active.copy(state = "IN_GRACE_PERIOD").subscriptionState)
        assertEquals(ISSUE, subscriptionStatusText(active.copy(state = "IN_GRACE_PERIOD"), ISSUE, phrase))
        // Not renewing without a state from the server still reads as ending
        assertEquals(SubscriptionState.Canceled, active.copy(state = null, autoRenewing = false).subscriptionState)
        assertNull(subscriptionStatusText(active.copy(periodEndsAt = null), ISSUE, phrase))
        assertEquals("Won't renew", subscriptionStatusText(active.copy(state = "CANCELED", periodEndsAt = null), ISSUE, phrase))
    }

    /** [periodEnd] as the words that follow "Renews" or "Ends". */
    private fun periodEndPhrase(endSeconds: Long, nowMillis: Long, is24Hour: Boolean, zone: TimeZone): String =
        periodEnd(endSeconds, nowMillis, is24Hour, zone).let {
            when (it.kind) { EndKind.Today -> "today at ${it.text}"; EndKind.Tomorrow -> "tomorrow at ${it.text}"; EndKind.Date -> "on ${it.text}" }
        }

    private val warsaw = TimeZone.getTimeZone("Europe/Warsaw")

    /** Epoch seconds of a Warsaw wall-clock time. */
    private fun warsawAt(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(warsaw).apply {
            clear()
            set(year, month - 1, day, hour, minute)
        }.timeInMillis / 1000

    @Test
    fun periodEndsUseTheAppsLanguageNotThePhones() {
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pl-PL"))
            val now = warsawAt(2026, 11, 10, 12, 0) * 1000
            val end = warsawAt(2026, 11, 17, 21, 14)
            assertEquals("on Nov 17, 2026", periodEndPhrase(end, now, is24Hour = true, zone = warsaw))
            // Within a day: today or tomorrow, with the time, still in English
            val evening = warsawAt(2026, 11, 10, 21, 14)
            assertEquals("today at 21:14", periodEndPhrase(evening, now, is24Hour = true, zone = warsaw))
            assertEquals("today at 9:14 PM", periodEndPhrase(evening, now, is24Hour = false, zone = warsaw))
            val nextMorning = warsawAt(2026, 11, 11, 9, 5)
            assertEquals("tomorrow at 9:05", periodEndPhrase(nextMorning, now, is24Hour = true, zone = warsaw))
            assertEquals("tomorrow at 9:05 AM", periodEndPhrase(nextMorning, now, is24Hour = false, zone = warsaw))
            // A test subscription five minutes away
            assertEquals("today at 12:05", periodEndPhrase(warsawAt(2026, 11, 10, 12, 5), now, is24Hour = true, zone = warsaw))
            // More than a day away, or already past: the date
            assertEquals("on Nov 11, 2026", periodEndPhrase(warsawAt(2026, 11, 11, 12, 30), now, is24Hour = true, zone = warsaw))
            assertEquals("on Nov 10, 2026", periodEndPhrase(warsawAt(2026, 11, 10, 11, 0), now, is24Hour = true, zone = warsaw))
        } finally {
            Locale.setDefault(saved)
        }
    }

    // --- Parsing ---

    private val gson = Gson()

    @Test
    fun balanceReadsTheSubscriptionAndOlderServersHaveNone() {
        val balance = gson.fromJson(
            """{"user_id": "u1", "minutes": 124, "monthly_minutes": 100, "paid_minutes": 24, "unlimited": false,
               "unlimited_minutes_left": null,
               "subscription": {"product_id": "sub_pro", "name": "Pro", "minutes_per_period": 100, "level": 1,
                                "period_ends_at": 1797465600, "auto_renewing": false, "state": "CANCELED"}}""",
            UserBalanceResponse::class.java
        )
        val sub = balance.subscription!!
        assertEquals("sub_pro", sub.productId)
        assertEquals(1797465600L, sub.periodEndsAt)
        assertEquals(SubscriptionState.Canceled, sub.subscriptionState)
        assertEquals(false, balance.unlimited)

        val old = gson.fromJson("""{"user_id": "u1", "minutes": 5}""", UserBalanceResponse::class.java)
        assertNull(old.subscription)
        assertNull(old.unlimited)
        assertNull(old.unlimitedHeavyUse)
    }

    @Test
    fun unlimitedBalance() {
        val balance = gson.fromJson(
            """{"user_id": "u1", "minutes": 3, "unlimited": true, "unlimited_minutes_left": 250,
               "subscription": {"product_id": "sub_unlimited", "name": "Unlimited", "minutes_per_period": null, "level": 2,
                                "period_ends_at": 1797465600, "auto_renewing": true, "state": "IN_GRACE_PERIOD"}}""",
            UserBalanceResponse::class.java
        )
        assertEquals(true, balance.unlimited)
        // An older server's cap is ignored; heavy use is unknown there
        assertNull(balance.unlimitedHeavyUse)
        assertNull(balance.subscription!!.minutesPerPeriod)
        assertEquals(SubscriptionState.GracePeriod, balance.subscription!!.subscriptionState)
    }

    @Test
    fun heavyUseOfAnUnlimitedPlan() {
        val balance = gson.fromJson(
            """{"user_id": "u1", "minutes": 0, "unlimited": true, "unlimited_heavy_use": true,
               "subscription": {"product_id": "sub_unlimited", "minutes_per_period": null, "level": 2}}""",
            UserBalanceResponse::class.java
        )
        assertEquals(true, balance.unlimitedHeavyUse)
        val calm = gson.fromJson("""{"user_id": "u1", "minutes": 0, "unlimited": true, "unlimited_heavy_use": false}""", UserBalanceResponse::class.java)
        assertEquals(false, calm.unlimitedHeavyUse)
    }

    @Test
    fun aScheduledChangeIsReadAndOlderServersHaveNone() {
        val balance = gson.fromJson(
            """{"user_id": "u1", "minutes": 0, "unlimited": true,
               "subscription": {"product_id": "sub_unlimited", "name": "Unlimited", "level": 2, "period_ends_at": 1797465600,
                                "auto_renewing": true, "state": "ACTIVE", "next_product_id": "sub_pro", "next_name": "Pro"}}""",
            UserBalanceResponse::class.java
        )
        val sub = balance.subscription!!
        assertEquals("sub_pro", sub.scheduledProductId)
        assertEquals("Pro", sub.nextName)
        val none = gson.fromJson(
            """{"user_id": "u1", "minutes": 0, "subscription": {"product_id": "sub_pro", "next_product_id": null, "next_name": null}}""",
            UserBalanceResponse::class.java
        )
        assertNull(none.subscription!!.scheduledProductId)
        val old = gson.fromJson("""{"user_id": "u1", "minutes": 0, "subscription": {"product_id": "sub_pro"}}""", UserBalanceResponse::class.java)
        assertNull(old.subscription!!.scheduledProductId)
        assertNull(old.subscription!!.nextName)
    }

    @Test
    fun aScheduledChangeReadsAsASwitchAtTheRenewal() {
        val unlimited = ActiveSubscription(
            productId = "sub_unlimited", name = "Unlimited", level = 2, periodEndsAt = 1, autoRenewing = true,
            state = "ACTIVE", nextProductId = "sub_pro", nextName = "Pro"
        )
        assertEquals("Switches to Pro today at 21:36", subscriptionStatusText(unlimited, ISSUE) { PeriodEnd(EndKind.Today, "21:36") })
        assertEquals("Switches to Pro on Dec 17, 2026", subscriptionStatusText(unlimited, ISSUE) { PeriodEnd(EndKind.Date, "Dec 17, 2026") })
        assertEquals("Switches to your new plan on Dec 17, 2026", subscriptionStatusText(unlimited.copy(nextName = null), ISSUE) { PeriodEnd(EndKind.Date, "Dec 17, 2026") })
        // A failed payment comes first
        assertEquals(
            ISSUE,
            subscriptionStatusText(unlimited.copy(state = "IN_GRACE_PERIOD"), ISSUE) { PeriodEnd(EndKind.Date, "Dec 17, 2026") }
        )
        // Nothing scheduled: as before
        assertEquals("Renews on Dec 17, 2026", subscriptionStatusText(unlimited.copy(nextProductId = null), ISSUE) { PeriodEnd(EndKind.Date, "Dec 17, 2026") })

        assertEquals(PlanAction.Scheduled, planAction(unlimited, "sub_pro", 1))
        assertEquals(PlanAction.Current, planAction(unlimited, "sub_unlimited", 2))
        assertEquals(PlanAction.Upgrade, planAction(unlimited, "sub_max", 3))
        assertEquals("Starts today at 21:36", scheduledStartText(unlimited) { PeriodEnd(EndKind.Today, "21:36") })
        assertEquals("Starts at the next renewal", scheduledStartText(unlimited.copy(periodEndsAt = null)) { PeriodEnd(EndKind.Date, "x") })
    }

    @Test
    fun theCurrentPlansActionInEachState() {
        val unlimited = ActiveSubscription(productId = "sub_unlimited", name = "Unlimited", level = 2, periodEndsAt = 1, autoRenewing = true, state = "ACTIVE")
        val scheduled = unlimited.copy(nextProductId = "sub_pro", nextName = "Pro")
        val cancelledAfterScheduling = scheduled.copy(state = "CANCELED", autoRenewing = false)
        assertEquals(CurrentPlanAction.Manage, currentPlanAction(unlimited))
        // Play can't buy the running plan as a replacement of itself: a scheduled change is only managed in Play
        assertEquals(CurrentPlanAction.Manage, currentPlanAction(scheduled))
        // Cancelled after a scheduled change: Play's page would only offer the scheduled plan, so never "Resubscribe"
        assertEquals(CurrentPlanAction.Manage, currentPlanAction(cancelledAfterScheduling))
        assertEquals(CurrentPlanAction.Resubscribe, currentPlanAction(unlimited.copy(state = "CANCELED", autoRenewing = false)))
        assertEquals(CurrentPlanAction.FixPayment, currentPlanAction(scheduled.copy(state = "IN_GRACE_PERIOD")))
        // A next plan equal to the current one is nothing scheduled
        assertEquals(CurrentPlanAction.Manage, currentPlanAction(unlimited.copy(nextProductId = "sub_unlimited")))

        // While renewing into it, the scheduled plan is scheduled; once cancelled it won't start, so it is a plain switch
        assertEquals(PlanAction.Scheduled, planAction(scheduled, "sub_pro", 1))
        assertEquals(PlanAction.Switch, planAction(cancelledAfterScheduling, "sub_pro", 1))
        assertEquals("Switches to Pro today at 21:36", subscriptionStatusText(scheduled, ISSUE) { PeriodEnd(EndKind.Today, "21:36") })
        assertEquals("Ends today at 21:36", subscriptionStatusText(cancelledAfterScheduling, ISSUE) { PeriodEnd(EndKind.Today, "21:36") })
    }

    @Test
    fun scheduledChangeConfirmation() {
        assertEquals(
            "Pro starts at your next renewal (today at 21:36). Until then you keep Unlimited.",
            scheduledChangeMessage("Pro", "Unlimited", PeriodEnd(EndKind.Today, "21:36"))
        )
        assertEquals("Pro starts at your next renewal.", scheduledChangeMessage("Pro", null, null))
    }

    @Test
    fun notEnoughCreditsMentionsPlansOnlyWhenThereAreSome() {
        assertTrue(notEnoughCreditsText(5, 1).endsWith("Would you like to buy more credits in the shop?"))
        val withPlans = notEnoughCreditsText(5, 1, plansAvailable = true)
        assertTrue(withPlans, withPlans.endsWith("The shop has credit packs, and plans that give you credits every period."))
    }
}
