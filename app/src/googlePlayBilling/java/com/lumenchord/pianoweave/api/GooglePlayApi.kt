package com.lumenchord.pianoweave.api

import com.google.gson.annotations.SerializedName
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/** The server's Google Play endpoints; only builds that sell through Google Play have them. */
interface GooglePlayApi {

    @POST("api/billing/google-play/verify")
    suspend fun verifyPurchase(
        @Header("Authorization") authHeader: String? = null,
        @Header("X-User-Id") userId: String? = null,
        @Body request: VerifyPurchaseRequest
    ): VerifyPurchaseResponse

    /** Records a subscription purchase for the signed-in account; safe to repeat (renewals, restores). */
    @POST("api/billing/google-play/subscriptions/verify")
    suspend fun verifySubscription(
        @Header("Authorization") authHeader: String? = null,
        @Body request: VerifyPurchaseRequest
    ): VerifySubscriptionResponse

}

/** Google Play's part of server-info: what is sold there. Empty when the server has Google Play off. */
open class ProviderServerInfo {
    @SerializedName("offers") val offers: List<ServerOffer>? = null
    /** Subscription plans, lowest level first; absent on older servers and when billing is off. */
    @SerializedName("subscriptions") val subscriptions: List<ServerSubscriptionPlan>? = null
}

data class VerifyPurchaseRequest(
    @SerializedName("product_id") val productId: String,
    @SerializedName("purchase_token") val purchaseToken: String
)

data class VerifySubscriptionResponse(
    @SerializedName("user_id") val userId: String? = null,
    /** "started" when a paid period began with this call; "recorded" when it was known, pending or ended. */
    @SerializedName("status") val status: String? = null,
    @SerializedName("granted_minutes") val grantedMinutes: Int? = null,
    @SerializedName("acknowledged") val acknowledged: Boolean? = null,
    @SerializedName("balance") val balance: UserBalanceResponse? = null
)

data class VerifyPurchaseResponse(
    @SerializedName("user_id") val userId: String,
    @SerializedName("credited_minutes") val creditedMinutes: Int,
    @SerializedName("minutes") val minutes: Int,
    @SerializedName("consumed") val consumed: Boolean
)
