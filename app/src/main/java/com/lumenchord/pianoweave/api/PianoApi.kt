package com.lumenchord.pianoweave.api

import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

interface PianoApi {

    @GET("health")
    suspend fun checkHealth(): Response<ResponseBody>

    @GET("api/server-info")
    suspend fun getServerInfo(): ServerInfoResponse

    /** Raw JSON: parsed by [AnnouncementParser], which skips what this app doesn't know. */
    @GET("api/announcements")
    suspend fun getAnnouncements(
        @Query("platform") platform: String,
        @Query("app_version") appVersion: Long?,
        @Query("lang") lang: String
    ): Response<ResponseBody>

    @GET("api/billing/balance")
    suspend fun getUserBalance(
        @Header("Authorization") authHeader: String? = null,
        @Header("X-User-Id") userId: String? = null
    ): UserBalanceResponse

    /**
     * Cost of a video link, or of a file of the given length before it is uploaded. Pass exactly one. A
     * billed server answers only signed-in users (401 without [authHeader]).
     */
    @GET("api/billing/cost")
    suspend fun getBillingCost(
        @Query("source_url") sourceUrl: String? = null,
        @Query("duration_seconds") durationSeconds: Float? = null,
        @Header("Authorization") authHeader: String? = null
    ): BillingCostResponse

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

    /**
     * Queues a link. The same [idempotencyKey] on a retry answers with the job it already queued (202) instead
     * of a second one; see PendingSubmissionStore.
     */
    @POST("api/transcriptions")
    suspend fun createTranscription(
        @Body request: CreateTranscriptionRequest,
        @Header("Authorization") authHeader: String? = null,
        @Header("X-User-Id") userId: String? = null,
        @Header("Idempotency-Key") idempotencyKey: String? = null
    ): CreateTranscriptionResponse

    /**
     * Transcribes or arranges an audio or video file sent as the raw body; [filename] becomes the song's title. A retry
     * with the same [idempotencyKey] is answered before the server reads the file.
     */
    @POST("api/transcriptions/upload")
    suspend fun uploadTranscription(
        @Query("filename") filename: String,
        @Body file: RequestBody,
        /** [TranscriptionMode.apiValue]; null (a transcription) keeps the request what older servers know. */
        @Query("mode") mode: String? = null,
        @Query("style") style: String? = null,
        /** A part of the file ([Clip]); only to servers with `trimming`, which would otherwise transcribe it all. */
        @Query("start_seconds") startSeconds: Int? = null,
        @Query("end_seconds") endSeconds: Int? = null,
        @Header("Authorization") authHeader: String? = null,
        @Header("X-User-Id") userId: String? = null,
        @Header("Idempotency-Key") idempotencyKey: String? = null
    ): CreateTranscriptionResponse

    @GET("api/transcriptions/{jobId}")
    suspend fun getTranscription(
        @Path("jobId") jobId: String,
        @Header("Authorization") authHeader: String? = null
    ): TranscriptionStatusResponse

    @DELETE("api/transcriptions/{jobId}")
    suspend fun deleteTranscription(
        @Path("jobId") jobId: String,
        @Header("Authorization") authHeader: String? = null,
        @Header("X-User-Id") userId: String? = null
    ): TranscriptionStatusResponse

    /** The server's queues and workers; 403 unless the signed-in account is a developer's. */
    @GET("api/developer/server")
    suspend fun getDeveloperServerState(
        @Header("Authorization") authHeader: String? = null
    ): DeveloperServerState

    /**
     * The made-up ads a developer's app shows when idle, besides its own (DeveloperAdStore); 403 unless the account
     * is a developer's, 404 on servers from before them.
     */
    @Streaming
    @GET("api/developer/ads")
    suspend fun getDeveloperAds(
        @Header("Authorization") authHeader: String? = null
    ): ResponseBody

    /** One image of a developer ad, by the SHA-256 of its bytes. */
    @Streaming
    @GET("api/developer/ads/images/{imageId}")
    suspend fun getDeveloperAdImage(
        @Path("imageId") imageId: String,
        @Header("Authorization") authHeader: String? = null
    ): ResponseBody

    /**
     * Sheet music of a MIDI file sent as the raw body: [format] `json`, the score to draw
     * ([com.lumenchord.pianoweave.sheet.SheetScoreParser]), or `musicxml`, a file to export. Free; 404 on servers from
     * before sheet music.
     */
    @Streaming
    @POST("api/sheet-music")
    suspend fun createSheetMusic(
        @Body midi: RequestBody,
        @Query("format") format: String,
        @Query("title") title: String? = null,
        @Header("Authorization") authHeader: String? = null
    ): ResponseBody

    @Streaming
    @GET("api/transcriptions/{jobId}/midi")
    suspend fun downloadMidi(
        @Path("jobId") jobId: String,
        @Header("Authorization") authHeader: String? = null
    ): ResponseBody
}
