package com.lumenchord.pianoweave.billing

import com.lumenchord.pianoweave.AppTextRule
import com.google.gson.Gson
import com.lumenchord.pianoweave.api.ActiveSubscription
import com.lumenchord.pianoweave.api.ServerInfoResponse
import com.lumenchord.pianoweave.ui.screens.learn.ShopPlan
import com.lumenchord.pianoweave.ui.screens.learn.planButtonText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Which providers a server sells through, and where a plan was bought: the same in every build. */
class BillingProviderTest {
    @get:Rule val text = AppTextRule()


    private fun info(json: String) = Gson().fromJson(json, ServerInfoResponse::class.java)

    @Test
    fun theListIsUsedWhenPresentAndTheSingleNameOtherwise() {
        assertEquals(setOf("google_play"), info("""{"billing_provider": "google_play"}""").offeredProviders())
        assertEquals(setOf("google_play"), info("""{"billing_provider": "Google_Play"}""").offeredProviders())
        assertEquals(setOf("a", "b"), info("""{"billing_provider": "a", "billing_providers": ["a", " B ", null, ""]}""").offeredProviders())
        assertEquals(setOf("b"), info("""{"billing_provider": "a", "billing_providers": ["b"]}""").offeredProviders())
    }

    @Test
    fun aServerWithoutBillingOffersNone() {
        for (json in listOf("{}", """{"billing_provider": "none"}""", """{"billing_provider": null}""",
            """{"billing_provider": "none", "billing_providers": []}""", """{"billing_providers": ["none"]}""")) {
            assertTrue(json, info(json).offeredProviders().isEmpty())
        }
    }

    @Test
    fun plansFromBeforeProvidersWereNamedAreTheLegacyOnes() {
        assertFalse(ActiveSubscription(productId = "p").isBoughtElsewhere(LEGACY_PROVIDER))
        assertTrue(ActiveSubscription(productId = "p").isBoughtElsewhere("other"))
        assertFalse(ActiveSubscription(productId = "p", provider = "other").isBoughtElsewhere("other"))
        assertTrue(ActiveSubscription(productId = "p", provider = "other").isBoughtElsewhere(LEGACY_PROVIDER))
    }

    @Test
    fun aPlanBoughtElsewhereOffersNoButton() {
        for (action in PlanAction.entries) {
            assertNull(planButtonText(ShopPlan("p", "Pro", "", null, action, hasAction = false)))
        }
        assertEquals("Subscribe", planButtonText(ShopPlan("p", "Pro", "", null, PlanAction.Subscribe)))
    }
}
