package com.lumenchord.pianoweave.api

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/** The server's Stripe endpoints; only builds that sell through Stripe have them. */
interface StripeApi {

    /** Starts a payment. The same request id answers with the same session, so a retry never makes a second one. */
    @POST("api/billing/stripe/checkout")
    suspend fun checkout(
        @Header("Authorization") authHeader: String,
        @Body request: CheckoutRequest
    ): CheckoutResponse

    /** How a payment stands; credits it if it is paid. Safe to repeat. */
    @POST("api/billing/stripe/checkout/status")
    suspend fun checkoutStatus(
        @Header("Authorization") authHeader: String,
        @Body request: CheckoutStatusRequest
    ): CheckoutStatusResponse

    /** The page to manage or cancel a plan, or with a product to confirm a change to it. */
    @POST("api/billing/stripe/portal")
    suspend fun portal(
        @Header("Authorization") authHeader: String,
        @Body request: PortalRequest
    ): PortalResponse

    /** Ends the running plan with its period, dropping a change waiting for the renewal. Safe to repeat. */
    @POST("api/billing/stripe/cancel")
    suspend fun cancelPlan(@Header("Authorization") authHeader: String): RenewalResponse

    /** Lets the running plan renew as it is, dropping a cancellation or a waiting change. Safe to repeat. */
    @POST("api/billing/stripe/keep")
    suspend fun keepPlan(@Header("Authorization") authHeader: String): RenewalResponse
}

data class RenewalResponse(@SerializedName("balance") val balance: UserBalanceResponse? = null)

/** Stripe's part of server-info: what is sold there. */
open class ProviderServerInfo {
    /** Null when the server has Stripe off. */
    @SerializedName("stripe") val stripe: StripeCatalog? = null
}

/** Prices include VAT. */
data class StripeCatalog(
    @SerializedName("offers") val offers: List<ServerOffer>? = null,
    @SerializedName("subscriptions") val subscriptions: List<ServerSubscriptionPlan>? = null
)

data class CheckoutRequest(
    @SerializedName("product_id") val productId: String,
    /** A UUID the app made, kept until the payment is settled. */
    @SerializedName("request_id") val requestId: String,
    /** Lowercase, one of the product's `prices`; null (left out) charges the price's own currency. */
    @SerializedName("currency") val currency: String? = null
)

data class CheckoutResponse(
    @SerializedName("session_id") val sessionId: String? = null,
    @SerializedName("url") val url: String? = null
)

data class CheckoutStatusRequest(@SerializedName("session_id") val sessionId: String)

data class CheckoutStatusResponse(
    /** "paid", "processing", "open" or "expired". */
    @SerializedName("status") val status: String? = null,
    @SerializedName("credited_minutes") val creditedMinutes: Int? = null,
    /** The balance endpoint's whole answer; kept raw, as a bare number is also read past. */
    @SerializedName("balance") val balance: JsonElement? = null
) {
    /** The whole balance, if the server sent one. */
    val fullBalance: UserBalanceResponse?
        get() = balance?.takeIf { it.isJsonObject }
            ?.let { runCatching { Gson().fromJson(it, UserBalanceResponse::class.java) }.getOrNull() }
            ?.takeIf { (it.userId as String?) != null && balance.asJsonObject.has("minutes") }
}

/** Without a product: managing the running plan. */
data class PortalRequest(@SerializedName("product_id") val productId: String? = null)

data class PortalResponse(@SerializedName("url") val url: String? = null)
