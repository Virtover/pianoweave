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
        @Query("lang") lang: String,
        /** This build's billing provider, as the server names it. */
        @Query("billing") billing: String,
        /** Where this build gets new versions: google_play or github. */
        @Query("updates") updates: String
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
    /**
     * The account's title on any server, also one without billing (all empty without one). Only the official
     * server gets [authHeader]; 401 is a refused token, 503 means the server can't tell now.
     */
    @GET("api/account/title")
    suspend fun getAccountTitle(
        @Header("Authorization") authHeader: String? = null
    ): com.lumenchord.pianoweave.billing.AccountTitleResponse

    @GET("api/billing/cost")
    suspend fun getBillingCost(
        @Query("source_url") sourceUrl: String? = null,
        @Query("duration_seconds") durationSeconds: Float? = null,
        @Header("Authorization") authHeader: String? = null
    ): BillingCostResponse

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
     * Transcribes an audio or video file sent as the raw body; [filename] becomes the song's title. A retry
     * with the same [idempotencyKey] is answered before the server reads the file.
     */
    @POST("api/transcriptions/upload")
    suspend fun uploadTranscription(
        @Query("filename") filename: String,
        @Body file: RequestBody,
        /** [TranscriptionMode.requestValue]; null (Piano on an older server) keeps the request it knows. */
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
        /** true: made ahead of need (the library's), on its own budget; null for what the screen needs now. */
        @Query("background") background: Boolean? = null,
        @Header("Authorization") authHeader: String? = null
    ): ResponseBody

    /**
     * Sheet music of a finished job's own level ([variant], null for the default), made from the file the server
     * keeps: fetched with a new song, outside the user's sheet music limits (the job has its own). 404 on servers
     * from before it.
     */
    @Streaming
    @GET("api/transcriptions/{jobId}/sheet-music")
    suspend fun jobSheetMusic(
        @Path("jobId") jobId: String,
        @Query("variant") variant: String?,
        @Query("format") format: String = "json",
        @Header("Authorization") authHeader: String? = null
    ): ResponseBody

    /**
     * The lyrics a finished link job found in its video's captions (`lines` of `start`, `end` seconds and `text`);
     * 404 `lyrics_unavailable` for a job without them, and on servers from before lyrics.
     */
    @Streaming
    @GET("api/transcriptions/{jobId}/lyrics")
    suspend fun jobLyrics(
        @Path("jobId") jobId: String,
        @Header("Authorization") authHeader: String? = null
    ): ResponseBody

    @Streaming
    @GET("api/transcriptions/{jobId}/midi")
    suspend fun downloadMidi(
        @Path("jobId") jobId: String,
        @Header("Authorization") authHeader: String? = null,
        /** One of the job status's `variants` (see MidiVariants); null (left out) for the default result. */
        @Query("variant") variant: String? = null
    ): ResponseBody
}
