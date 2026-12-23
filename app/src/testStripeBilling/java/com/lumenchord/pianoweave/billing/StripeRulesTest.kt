package com.lumenchord.pianoweave.billing

import com.lumenchord.pianoweave.AppTextRule
import com.google.gson.Gson
import com.lumenchord.pianoweave.api.CheckoutRequest
import com.lumenchord.pianoweave.api.CheckoutStatusRequest
import com.lumenchord.pianoweave.api.CheckoutStatusResponse
import com.lumenchord.pianoweave.api.PortalRequest
import com.lumenchord.pianoweave.api.ServerOffer
import com.lumenchord.pianoweave.api.ServerInfoResponse
import com.lumenchord.pianoweave.api.StripeApi
import com.lumenchord.pianoweave.api.httpError
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.Locale

class StripeRulesTest {
    @get:Rule val text = AppTextRule()


    private val gson = Gson()

    @Test
    fun onlyStripesOwnPagesAreOpened() {
        for (url in listOf(
            "https://checkout.stripe.com/c/pay/cs_test_a1#fidkdWxOYHwnPyd1%2Fb",
            "https://checkout.stripe.com:443/c/pay/x",
            "https://billing.stripe.com/p/session/test_x?flow=1"
        )) assertEquals(url, trustedPaymentUrl(url))
        for (url in listOf(
            null, "", "checkout.stripe.com/x", "http://checkout.stripe.com/x", "https://stripe.com/x",
            "https://evil.checkout.stripe.com/x", "https://checkout.stripe.com.evil.com/x", "https://evilcheckout.stripe.com/",
            "https://checkout.stripe.com@evil.com/x", "https://user@checkout.stripe.com/x", "https://checkout.stripe.com:8443/x",
            "https://evil.com\\@checkout.stripe.com/x", "https://evil.com/#checkout.stripe.com", "https:\\\\checkout.stripe.com/x",
            " https://checkout.stripe.com/x", "https://checkout.stripe.com/x\n", "https://chéckout.stripe.com/x",
            "intent://checkout.stripe.com/#Intent;scheme=https;end", "javascript:alert(1)", "https:///checkout.stripe.com/x "
        )) assertNull("$url", trustedPaymentUrl(url))
    }

    @Test
    fun pricesAreReadInTheCurrencysUnit() {
        assertEquals("18.99 PLN", minorPrice(1899, "pln", Locale.US))
        assertEquals("18,99 PLN", minorPrice(1899, "pln", Locale.GERMANY))
        assertEquals("1,899 JPY", minorPrice(1899, "JPY", Locale.US))
        assertEquals("1.500 KWD", minorPrice(1500, "kwd", Locale.US))
        assertNull(minorPrice(null, "pln"))
        assertNull(minorPrice(1899, null))
        assertNull(minorPrice(-1, "pln"))
        assertNull(minorPrice(1899, "nope"))
    }

    private val info = gson.fromJson(
        """{"billing_provider": "google_play", "billing_providers": ["google_play", "stripe"],
            "offers": [{"product_id": "play_pack", "transcription_minutes": 5}], "subscriptions": [{"product_id": "play_plan"}],
            "stripe": {"offers": [{"product_id": "credits_100", "transcription_minutes": 100, "price_minor": 1899, "currency": "pln"},
                                  {"product_id": null, "transcription_minutes": 1, "price_minor": 1, "currency": "pln"}],
                       "subscriptions": [
                         {"product_id": "sub_unlimited", "name": "Unlimited", "minutes_per_period": null, "unlimited": true, "level": 2,
                          "max_video_length_minutes": null, "price_minor": 4999, "currency": "pln", "interval": "month", "interval_count": 1},
                         {"product_id": "sub_pro", "name": "Pro", "minutes_per_period": 100, "unlimited": false, "level": 1,
                          "max_video_length_minutes": 120, "price_minor": 1999, "currency": "pln", "interval": "month", "interval_count": 3}]}}""",
        ServerInfoResponse::class.java
    )

    @Test
    fun theCatalogComesFromStripesPartOfServerInfo() {
        assertTrue(buildBilling.id in info.offeredProviders())
        val offers = buildBilling.offers(info)
        assertEquals(listOf("credits_100"), offers.map { it.productId })
        assertEquals("18.99 PLN", offers.single().priceText(Locale.US))
        val plans = buildBilling.plans(info)
        assertEquals(listOf("sub_pro", "sub_unlimited"), plans.map { it.productId })
        assertEquals("19.99 PLN / 3 months", plans[0].priceText(Locale.US))
        assertEquals("49.99 PLN / month", plans[1].priceText(Locale.US))
        assertEquals(120, plans[0].maxVideoLengthMinutes)
        assertTrue(plans[1].isUnlimited)
    }

    private fun offer(prices: String?) = gson.fromJson(
        """{"product_id": "credits_100", "transcription_minutes": 100, "price_minor": 1899, "currency": "PLN"
            ${prices?.let { ", \"prices\": $it" } ?: ""}}""",
        ServerOffer::class.java
    )

    private val prices = """{"pln": 1899, "eur": 449, "usd": 469, "jpy": 749, "huf": 159900, "XX": 5, "gbp": "a", "chf": -1, "sek": 1.5}"""

    @Test
    fun theRegionsCurrencyIsShownWhereTheServerChargesIt() {
        assertEquals(mapOf("pln" to 1899L, "eur" to 449L, "usd" to 469L, "jpy" to 749L, "huf" to 159900L), readPrices(offer(prices).prices))
        assertEquals(ShownPrice(449, "eur", "eur"), offer(prices).shownPrice("eur"))
        assertEquals("4.49 EUR", offer(prices).priceText(Locale.US, "eur"))
        assertEquals("749 JPY", offer(prices).priceText(Locale.US, "jpy"))
        assertEquals("1,599.00 HUF", offer(prices).priceText(Locale.US, "huf"))
        // A region without an offer, or none, gets the price's own currency, which is asked for by name
        assertEquals(ShownPrice(1899, "pln", "pln"), offer(prices).shownPrice("gbp"))
        assertEquals(ShownPrice(1899, "pln", "pln"), offer(prices).shownPrice(null))
        // An older server has no prices and takes no currency
        assertEquals(ShownPrice(1899, "pln", null), offer(null).shownPrice("eur"))
        assertEquals(ShownPrice(1899, "pln", null), offer("[1]").shownPrice("eur"))
        assertEquals("18.99 PLN", offer(null).priceText(Locale.US, "eur"))
        assertEquals("eur", regionCurrency(Locale.GERMANY))
        assertEquals("jpy", regionCurrency(Locale.JAPAN))
        assertNull(regionCurrency(Locale.ENGLISH))
        val plan = buildBilling.plans(info)[0].copy(prices = gson.fromJson("""{"eur": 499, "pln": 1999}""", com.google.gson.JsonElement::class.java))
        assertEquals("4.99 EUR / 3 months", plan.priceText(Locale.US, "eur"))
        assertEquals(ShownPrice(499, "eur", "eur"), plan.shownPrice("eur"))
    }

    @Test
    fun aServerWithoutStripeSellsNothingHere() {
        val old = gson.fromJson(
            """{"billing_provider": "google_play", "offers": [{"product_id": "p", "transcription_minutes": 5}]}""",
            ServerInfoResponse::class.java
        )
        assertTrue(old.offeredProviders().isNotEmpty())
        assertTrue(buildBilling.id !in old.offeredProviders())
        assertTrue(buildBilling.offers(old).isEmpty())
        assertTrue(buildBilling.plans(old).isEmpty())
    }

    @Test
    fun theBalanceInAPaidAnswerMayBeWholeOrANumber() {
        val whole = gson.fromJson(
            """{"status": "paid", "credited_minutes": 100, "balance": {"user_id": "u", "minutes": 130}}""", CheckoutStatusResponse::class.java
        )
        assertEquals(130, whole.fullBalance!!.minutes)
        assertNull(gson.fromJson("""{"status": "paid", "balance": 130}""", CheckoutStatusResponse::class.java).fullBalance)
        assertNull(gson.fromJson("""{"status": "open", "balance": null}""", CheckoutStatusResponse::class.java).fullBalance)
        assertNull(gson.fromJson("""{"status": "open"}""", CheckoutStatusResponse::class.java).fullBalance)
    }

    @Test
    fun everyRefusalHasItsWords() {
        val texts = listOf(
            paymentErrorText(409, SUBSCRIPTION_ELSEWHERE, null), paymentErrorText(409, SUBSCRIPTION_EXISTS, null),
            paymentErrorText(409, NO_STRIPE_CUSTOMER, null), paymentErrorText(409, null, null), paymentErrorText(400, null, null),
            paymentErrorText(401, null, null), paymentErrorText(429, null, 30), paymentErrorText(502, null, null),
            paymentErrorText(503, null, null), paymentErrorText(500, null, null), paymentErrorText(418, null, null)
        )
        assertEquals(texts.size, texts.toSet().size)
        assertTrue(paymentErrorText(429, null, 30).contains("in 30 seconds"))
        assertTrue(paymentErrorText(429, null, 61).contains("in 2 minutes"))
        assertTrue(paymentErrorText(429, null, null).contains("in a few minutes"))
        val body = """{"detail": {"message": "x", "error_code": "subscription_elsewhere"}}"""
        assertEquals(paymentErrorText(409, SUBSCRIPTION_ELSEWHERE, null), paymentErrorText(httpError(409, body)))
    }

    @Test
    fun paidTexts() {
        assertEquals("Payment received. 100 credits were added.", paidText(false, 100))
        assertEquals("Payment received. Your credits are in your balance.", paidText(false, 0))
        assertEquals("Your plan is active.", paidText(true, null))
        assertEquals("Your plan is active. 1 credit was added.", paidText(true, 1))
    }

    @Test
    fun requestsFollowTheContract() = runBlocking {
        val seen = mutableListOf<Pair<Request, String>>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            seen += request to Buffer().also { request.body!!.writeTo(it) }.readUtf8()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("""{"session_id": "cs_1", "url": "https://checkout.stripe.com/x"}""".toResponseBody("application/json".toMediaType())).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://s.example/base/").client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(StripeApi::class.java)

        assertEquals("cs_1", api.checkout("Bearer t", CheckoutRequest("credits_100", "id-1")).sessionId)
        api.checkout("Bearer t", CheckoutRequest("credits_100", "id-2", "eur"))
        api.checkoutStatus("Bearer t", CheckoutStatusRequest("cs_1"))
        api.portal("Bearer t", PortalRequest())
        api.portal("Bearer t", PortalRequest("sub_pro"))

        assertEquals(
            listOf("checkout", "checkout", "checkout/status", "portal", "portal").map { "/base/api/billing/stripe/$it" },
            seen.map { it.first.url.encodedPath }
        )
        assertEquals(
            listOf(
                """{"product_id":"credits_100","request_id":"id-1"}""", """{"product_id":"credits_100","request_id":"id-2","currency":"eur"}""",
                """{"session_id":"cs_1"}""", "{}", """{"product_id":"sub_pro"}"""),
            seen.map { it.second }
        )
        assertTrue(seen.all { it.first.method == "POST" && it.first.header("Authorization") == "Bearer t" })
        assertNotEquals(0, seen.size)
    }
}
