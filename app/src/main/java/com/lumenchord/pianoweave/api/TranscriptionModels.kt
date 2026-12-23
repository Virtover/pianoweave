package com.lumenchord.pianoweave.api

import com.lumenchord.pianoweave.Language
import com.lumenchord.pianoweave.AppLanguage
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName

data class CreateTranscriptionRequest(
    @SerializedName("source_url") val source_url: String,
    /**
     * [TranscriptionMode.requestValue]: "piano" or "ensemble" for servers with ensembles; null (left out) for
     * Piano on older ones, the request they know, or "arrangement" for their piano arrangements.
     */
    @SerializedName("mode") val mode: String? = null,
    /** Only sent with an old server's arrangement; the server refuses a style on a transcription, new ones ignore it. */
    @SerializedName("style") val style: String? = null,
    /** A part of the video ([Clip]); left out (null) for the whole of it, and always for servers without `trimming`. */
    @SerializedName("start_seconds") val startSeconds: Int? = null,
    @SerializedName("end_seconds") val endSeconds: Int? = null
)

/**
 * What the server makes of a song: a [Transcription] (the server's "Piano" mode: Transkun, for recordings of a
 * piano, everything written as piano notes), an [Ensemble] (every instrument in its own track, plus drums), or,
 * only on old servers, an [Arrangement], a piano cover of the whole song written by AI.
 */
enum class TranscriptionMode(val apiValue: String) {
    Transcription("transcription"),
    Arrangement("arrangement"),
    Ensemble("ensemble");

    /** The server's arrangement style for this mode (old servers only; the app offers a single one). */
    val style: String?
        get() = if (this == Arrangement) ARRANGEMENT_STYLE else null

    /**
     * The `mode` a request carries. Piano is left out (null) for servers without ensembles, the default they
     * know, and is "piano" for those with them; [Arrangement] and [Ensemble] are always named.
     */
    fun requestValue(ensembleServer: Boolean): String? = when (this) {
        Transcription -> if (ensembleServer) "piano" else null
        else -> apiValue
    }

    companion object {
        /**
         * Reads any word a server (or an earlier app version's preferences) uses: "piano" and "transcription" are
         * Piano, "ensemble" is Ensemble, "arrangement" an old server's piano arrangement (this app sends it
         * only to those; a new server would mean an ensemble by it).
         */
        fun fromApiValue(value: String?): TranscriptionMode = when (value) {
            "ensemble" -> Ensemble
            "arrangement" -> Arrangement
            else -> Transcription
        }
    }
}

/** What a job in this mode is called in messages: "transcription", "ensemble transcription" or "arrangement". */
val TranscriptionMode.jobNoun: String
    get() = when (this) {
        TranscriptionMode.Transcription -> str(R.string.job_noun_transcription)
        TranscriptionMode.Ensemble -> str(R.string.job_noun_ensemble)
        TranscriptionMode.Arrangement -> str(R.string.job_noun_arrangement)
    }

/**
 * The modes a server offers, from its server-info: Piano and Ensemble when it has `ensemble`; Piano and the
 * old Piano arrangement when only `arrangement` is true (an old server); just Piano otherwise.
 */
fun offeredModes(arrangement: Boolean?, ensemble: Boolean?): List<TranscriptionMode> = when {
    ensemble == true -> listOf(TranscriptionMode.Transcription, TranscriptionMode.Ensemble)
    arrangement == true -> listOf(TranscriptionMode.Transcription, TranscriptionMode.Arrangement)
    else -> listOf(TranscriptionMode.Transcription)
}

/** The middle of the server's three styles (level1 sparse .. level3 dense): full, yet still playable. */
private const val ARRANGEMENT_STYLE = "level2"

/**
 * Marks an old piano arrangement's library key. Songs are keyed by their source (a link, or upload://<job>), and an
 * arrangement of a link is a different song from its piano version, so its key gets this fragment. As a
 * URL fragment it keeps the key a working link that opens the same video.
 */
private const val ARRANGEMENT_KEY_SUFFIX = "#piano-arrangement"

/** The same for an ensemble transcription: a third song beside the piano version and the old arrangement. */
private const val ENSEMBLE_KEY_SUFFIX = "#ensemble"

/** The library key of [sourceKey]'s song in [mode]. */
fun libraryKey(sourceKey: String, mode: TranscriptionMode): String = when {
    sourceKey.hasModeSuffix -> sourceKey
    mode == TranscriptionMode.Arrangement -> sourceKey + ARRANGEMENT_KEY_SUFFIX
    mode == TranscriptionMode.Ensemble -> sourceKey + ENSEMBLE_KEY_SUFFIX
    else -> sourceKey
}

private val String.hasModeSuffix: Boolean
    get() = endsWith(ARRANGEMENT_KEY_SUFFIX) || endsWith(ENSEMBLE_KEY_SUFFIX)

private val String.withoutModeSuffix: String
    get() = when {
        endsWith(ARRANGEMENT_KEY_SUFFIX) -> removeSuffix(ARRANGEMENT_KEY_SUFFIX)
        endsWith(ENSEMBLE_KEY_SUFFIX) -> removeSuffix(ENSEMBLE_KEY_SUFFIX)
        else -> this
    }

/** True for a library key of an old piano arrangement (see [libraryKey]). */
val String.isArrangementKey: Boolean
    get() = endsWith(ARRANGEMENT_KEY_SUFFIX)

/** True for a library key of an ensemble transcription (see [libraryKey]). */
val String.isEnsembleKey: Boolean
    get() = endsWith(ENSEMBLE_KEY_SUFFIX)

/** The source a library key was made from: the link or upload key, without the mode and part marks. */
val String.sourceOfLibraryKey: String
    get() = withoutModeSuffix.withoutClip

/** The part of its source a library key's song is (see [clipSourceKey]); null for the whole song. */
val String.libraryKeyClip: Clip?
    get() = withoutModeSuffix.clipOfSourceKey

val String.libraryKeyMode: TranscriptionMode
    get() = when {
        isArrangementKey -> TranscriptionMode.Arrangement
        isEnsembleKey -> TranscriptionMode.Ensemble
        else -> TranscriptionMode.Transcription
    }

data class CreateTranscriptionResponse(
    @SerializedName("job_id") val job_id: String,
    @SerializedName("status") val status: String,
    /**
     * The balance after this job was charged; final, also for an upload, whose cost the server works out
     * from the decoded audio and may differ a little from the estimate. Null on unbilled servers.
     */
    @SerializedName("minutes") val minutes: Int? = null
)

data class TranscriptionStatusResponse(
    @SerializedName("job_id") val job_id: String,
    @SerializedName("status") val status: String,
    @SerializedName("progress") val progress: Float,
    @SerializedName("error") val error: String?,
    /** Why a failed job failed, as a stable code (see ServerErrors); null otherwise and on older servers. */
    @SerializedName("error_code") val errorCode: String? = null,
    @SerializedName("metadata") val metadata: VideoMetadata? = null,
    @SerializedName("minutes") val minutes: Int? = null,
    @SerializedName("title") val title: String? = null,
    /** The word the submission used: "piano", "ensemble", or the old "transcription" / "arrangement"; absent on old servers. */
    @SerializedName("mode") val mode: String? = null,
    @SerializedName("maintenance") val maintenance: MaintenanceNotice? = null,
    /** The part transcribed, for a job of a part ([Clip]); end null runs to the end. Absent on older servers. */
    @SerializedName("start_seconds") val startSeconds: Float? = null,
    @SerializedName("end_seconds") val endSeconds: Float? = null,
    /** Where the model runs: "local" or "remote" (RunPod). Absent on older servers. */
    @SerializedName("backend") val backend: String? = null,
    /** What happened to the job; only for a developer's account ([UserBalanceResponse.developer]). */
    @SerializedName("developer") val developer: DeveloperJobDetails? = null,
    /**
     * The results a completed ensemble job has, by name, in the order full, advanced, intermediate, easy,
     * beginner, raw ([com.lumenchord.pianoweave.midi.MidiVariants]). Absent on older servers: then the
     * plain download is the only result.
     */
    @SerializedName("variants") val variants: List<String>? = null,
    /** A completed link job whose video's captions gave lyrics (`GET .../lyrics`); absent on older servers. */
    @SerializedName("lyrics") val lyrics: Boolean? = null
)

/** A developer's view of one job, from the server's records. Times are epoch seconds. */
data class DeveloperJobDetails(
    @SerializedName("duration_seconds") val durationSeconds: Float? = null,
    /** What the job would have cost; a developer is never charged. */
    @SerializedName("cost_minutes") val costMinutes: Int? = null,
    @SerializedName("outsourced") val outsourced: Boolean? = null,
    /** Why a job moved from this server's GPUs to RunPod. */
    @SerializedName("requeue_reason") val requeueReason: String? = null,
    @SerializedName("queued_at") val queuedAt: Double? = null,
    @SerializedName("created_at") val createdAt: Long? = null,
    @SerializedName("started_at") val startedAt: Long? = null,
    @SerializedName("finished_at") val finishedAt: Long? = null
)

/** A developer ad from GET api/developer/ads (server app/developer_ads.py); see DeveloperAdStore. */
data class DeveloperAd(
    @SerializedName("id") val id: String = "",
    @SerializedName("product") val product: String = "",
    @SerializedName("headline") val headline: String = "",
    @SerializedName("body") val body: String = "",
    @SerializedName("cta") val cta: String = "",
    /** random, display, letter, sans, serif, mono or cursive. */
    @SerializedName("font") val font: String? = null,
    /** Two #rrggbb, or null for random ones. */
    @SerializedName("colors") val colors: List<String>? = null,
    /** The app's drawing when there are no images (AdArtKind by name), or random. */
    @SerializedName("art") val art: String? = null,
    /** SHA-256 IDs of its images, shown in turn. */
    @SerializedName("images") val images: List<String>? = null
)

data class DeveloperAdsResponse(
    @SerializedName("version") val version: Int = 1,
    @SerializedName("ads") val ads: List<DeveloperAd>? = null
)

/** The server's live state, from GET api/developer/server; only a developer's account may ask. */
data class DeveloperServerState(
    @SerializedName("active_jobs") val activeJobs: Int = 0,
    @SerializedName("max_active_jobs") val maxActiveJobs: Int? = null,
    /** "local" (this server's GPUs) and "remote" (RunPod). */
    @SerializedName("backends") val backends: Map<String, DeveloperBackendState>? = null,
    @SerializedName("outsourcing") val outsourcing: Boolean? = null,
    /** Null when no local worker has a live heartbeat. */
    @SerializedName("workers") val workers: DeveloperWorkersState? = null,
    @SerializedName("arrangement") val arrangement: Boolean? = null,
    /** Whether the server makes ensemble transcriptions; absent on older servers. */
    @SerializedName("ensemble") val ensemble: Boolean? = null,
    @SerializedName("paused") val paused: Boolean? = null,
    @SerializedName("links_off") val linksOff: Boolean? = null,
    @SerializedName("maintenance") val maintenance: MaintenanceNotice? = null
)

data class DeveloperBackendState(
    @SerializedName("waiting") val waiting: Int = 0,
    @SerializedName("running") val running: Int = 0,
    @SerializedName("oldest_wait_seconds") val oldestWaitSeconds: Float = 0f
)

data class DeveloperWorkersState(
    @SerializedName("count") val count: Int = 0,
    /** Jobs all local workers run at once. */
    @SerializedName("capacity") val capacity: Int = 0,
    @SerializedName("arranging") val arranging: Int = 0,
    /** Workers that take ensemble jobs; absent on older servers. */
    @SerializedName("ensemble") val ensemble: Int? = null,
    @SerializedName("average_job_seconds") val averageJobSeconds: Float? = null
)

/** Why a failed job failed. The server writes its "error" for users, so it is shown as it is. */
val TranscriptionStatusResponse.failureMessage: String
    get() {
        val fallback = when (TranscriptionMode.fromApiValue(mode)) {
            TranscriptionMode.Arrangement -> str(R.string.job_failed_arrangement)
            TranscriptionMode.Ensemble -> str(R.string.job_failed_ensemble)
            TranscriptionMode.Transcription -> str(R.string.job_failed_transcription)
        }
        // The app's own words for the failure, where it speaks another language than the server's English
        if (AppLanguage.current != Language.ENGLISH) ServerErrors.ownMessage(errorCode)?.let { return it }
        val message = error?.trim()?.takeIf { it.isNotEmpty() } ?: fallback
        // Nothing was wrong with the song: it can simply be sent again, at no loss
        return if (errorCode == ServerErrors.TRANSCRIPTION_INTERRUPTED) {
            str(R.string.job_failed_interrupted, message.trimEnd('.'))
        } else message
    }

data class VideoMetadata(
    @SerializedName("title") val title: String = PLACEHOLDER_TITLE,
    @SerializedName("author") val author: String = "Unknown",
    @SerializedName("channel") val channel: String = "Unknown",
    @SerializedName("channel_id") val channel_id: String = "",
    @SerializedName("channel_url") val channel_url: String = "",
    @SerializedName("upload_date") val upload_date: String = "",
    @SerializedName("duration") val duration: Float = 0f,
    @SerializedName("thumbnail") val thumbnail: String = "",
    @SerializedName("webpage_url") val webpage_url: String = "",
    @SerializedName("view_count") val view_count: Long = 0L,
    @SerializedName("like_count") val like_count: Long = 0L
)

private const val PLACEHOLDER_TITLE = "Piano Performance"
private const val UNKNOWN = "Unknown"

/** Stand-in for a song whose real metadata is unknown. */
fun placeholderMetadata(videoUrl: String): VideoMetadata = VideoMetadata(
    title = PLACEHOLDER_TITLE,
    author = UNKNOWN,
    channel = UNKNOWN,
    channel_id = "",
    channel_url = "",
    upload_date = "",
    duration = 0f,
    thumbnail = "",
    webpage_url = videoUrl,
    view_count = 0L,
    like_count = 0L
)

/** True for [placeholderMetadata] (also after sanitizing); real transcriptions always have a title or a duration. */
val VideoMetadata.isPlaceholder: Boolean
    get() = title == PLACEHOLDER_TITLE && author == UNKNOWN && channel == UNKNOWN && duration == 0f

/**
 * Gson can put null into these non-null fields (the server sends null for unknown values), so every
 * field is null-checked here.
 */
fun sanitizeVideoMetadata(meta: VideoMetadata?, fallbackUrl: String = ""): VideoMetadata {
    if (meta == null) return placeholderMetadata(fallbackUrl)
    val safeTitle = (meta.title as String?).orEmpty().ifBlank { PLACEHOLDER_TITLE }
    val safeAuthor = (meta.author as String?).orEmpty().ifBlank { UNKNOWN }
    val safeChannel = (meta.channel as String?).orEmpty().ifBlank { UNKNOWN }
    val safeChannelId = (meta.channel_id as String?).orEmpty()
    val safeChannelUrl = (meta.channel_url as String?).orEmpty()
    val safeUploadDate = (meta.upload_date as String?).orEmpty()
    val safeDuration = (meta.duration as Float?) ?: 0f
    val safeThumbnail = (meta.thumbnail as String?).orEmpty()
    val safeWebpageUrl = (meta.webpage_url as String?).orEmpty().ifBlank { fallbackUrl }
    val safeViewCount = (meta.view_count as Long?) ?: 0L
    val safeLikeCount = (meta.like_count as Long?) ?: 0L

    return VideoMetadata(
        title = safeTitle,
        author = safeAuthor,
        channel = safeChannel,
        channel_id = safeChannelId,
        channel_url = safeChannelUrl,
        upload_date = safeUploadDate,
        duration = safeDuration,
        thumbnail = safeThumbnail,
        webpage_url = safeWebpageUrl,
        view_count = safeViewCount,
        like_count = safeLikeCount
    )
}

data class ServerOffer(
    @SerializedName("product_id") val productId: String,
    @SerializedName("transcription_minutes") val transcriptionMinutes: Int,
    /** The price in the currency's minor unit, where the server sets it; null where a store does. */
    @SerializedName("price_minor") val priceMinor: Long? = null,
    /** ISO 4217, in any case. */
    @SerializedName("currency") val currency: String? = null,
    /** Where the server sets prices: the same price in each currency it charges, as currency to minor amount; read by the provider. */
    @SerializedName("prices") val prices: JsonElement? = null
)

/**
 * A subscription plan the server sells, lowest [level] first. Its period's minutes replace the free credits while
 * it runs; [minutesPerPeriod] is null for an unlimited plan, which has a fair-use cap instead.
 */
data class ServerSubscriptionPlan(
    @SerializedName("product_id") val productId: String? = null,
    /** The Play base plan to buy; null means the product's first base plan. */
    @SerializedName("base_plan") val basePlan: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("minutes_per_period") val minutesPerPeriod: Int? = null,
    @SerializedName("unlimited") val unlimited: Boolean? = null,
    /** 1 is the lowest; a higher level is an upgrade. */
    @SerializedName("level") val level: Int? = null,
    /** The longest video this plan allows; null for the server's general limit. */
    @SerializedName("max_video_length_minutes") val maxVideoLengthMinutes: Int? = null,
    /** The price per period, where the server sets it (as [ServerOffer.priceMinor]); null where a store does. */
    @SerializedName("price_minor") val priceMinor: Long? = null,
    @SerializedName("currency") val currency: String? = null,
    /** The period: [intervalCount] times "day", "week", "month" or "year". */
    @SerializedName("interval") val interval: String? = null,
    @SerializedName("interval_count") val intervalCount: Int? = null,
    /** As [ServerOffer.prices]. */
    @SerializedName("prices") val prices: JsonElement? = null
)

/** What is sold comes with the base class, which each billing provider's source set defines (see BillingProvider). */
data class ServerInfoResponse(
    @SerializedName("billing_provider") val billingProvider: String? = "none",
    /** Every provider the server sells through; absent on older servers, which have only [billingProvider]. */
    @SerializedName("billing_providers") val billingProviders: List<String?>? = null,
    /** How long a finished job's status and MIDI stay retrievable, counted from when it ended. Absent on older servers. */
    @SerializedName("result_retention_seconds") val resultRetentionSeconds: Long? = null,
    @SerializedName("max_video_length_minutes") val maxVideoLengthMinutes: Float? = null,
    /** Absent on servers that cannot transcribe uploaded files. */
    @SerializedName("max_upload_size_mb") val maxUploadSizeMb: Float? = null,
    /** The invitation to support the project while the server charges for nothing; null: the app's own text. */
    @SerializedName("support_message") val supportMessage: String? = null,
    /**
     * Old servers: they make piano arrangements (mode arrangement + style). On servers with [ensemble] it is
     * always false. Absent (false) on servers that can't.
     */
    @SerializedName("arrangement") val arrangement: Boolean? = null,
    /** Whether the server makes ensemble transcriptions; absent (false) on older servers. */
    @SerializedName("ensemble") val ensemble: Boolean? = null,
    /** Whether a submission may ask for only a part ([Clip]); absent (false) on servers that would transcribe it all. */
    @SerializedName("trimming") val trimming: Boolean? = null,
    /** The server makes difficulty levels for piano jobs too ([com.lumenchord.pianoweave.midi.MidiVariants]); absent on older ones. */
    @SerializedName("piano_levels") val pianoLevels: Boolean? = null,
    /** The server makes sheet music of MIDI files (`POST /api/sheet-music`); absent on older ones. */
    @SerializedName("sheet_music") val sheetMusic: Boolean? = null,
    /** How new its sheet music and chord charts are ([com.lumenchord.pianoweave.sheet.Revisions]); absent on servers that don't say, whose music is never offered as new. */
    @SerializedName("sheet_music_revisions") val sheetMusicRevisions: JsonElement? = null,
    @SerializedName("free_minutes") val freeMinutes: Int? = null,
    @SerializedName("free_minutes_period") val freeMinutesPeriod: String? = null,
    /** Minutes given once to each new account. */
    @SerializedName("welcome_minutes") val welcomeMinutes: Int? = null,
    @SerializedName("google_oauth_client_ids", alternate = ["google_client_ids", "oauth_client_ids", "client_ids", "google_oauth_clients"]) val googleClientIds: List<String>? = null,
    /** A planned restart or shutdown; null when nothing is planned or on older servers. */
    @SerializedName("maintenance") val maintenance: MaintenanceNotice? = null,
) : ProviderServerInfo()

data class UserBalanceResponse(
    @SerializedName("user_id") val userId: String,
    /** Can be negative: a refunded purchase whose minutes were already used (see [com.lumenchord.pianoweave.billing.owedMinutes]). */
    @SerializedName("minutes") val minutes: Int,
    /**
     * Part of [minutes] renewed every free-minute period and spent first; unused ones expire at renewal.
     * Null on servers from before monthly minutes, where [minutes] is a single balance.
     */
    @SerializedName("monthly_minutes") val monthlyMinutes: Int? = null,
    /** Bought or given by hand, never expire; negative after a refund of used minutes. Null on older servers. */
    @SerializedName("paid_minutes") val paidMinutes: Int? = null,
    @SerializedName("free_minutes_seconds_until_next_grant") val freeMinutesSecondsUntilNextGrant: Long? = null,
    @SerializedName("free_minutes_next_grant_at") val freeMinutesNextGrantAt: Long? = null,
    /**
     * True for an account the server's administrator made a developer's: its jobs are never charged, so the app
     * shows unlimited credits and the developer extras. Null (false) on older servers.
     */
    @SerializedName("developer") val developer: Boolean? = null,
    /** The account's running subscription; null without one and on older servers. */
    @SerializedName("subscription") val subscription: ActiveSubscription? = null,
    /** True while an unlimited plan runs: jobs aren't charged. */
    @SerializedName("unlimited") val unlimited: Boolean? = null,
    /**
     * An unlimited account that started a lot of transcription in the last 24 hours: its jobs run one at a time for
     * now (never refused). Older servers sent a daily cap instead (`unlimited_minutes_left`), which is ignored.
     */
    @SerializedName("unlimited_heavy_use") val unlimitedHeavyUse: Boolean? = null,
    /**
     * The longest video this user may send now (a plan's if longer): a number, JSON null for no limit, or absent on
     * older servers (the general server-info limit then applies). Kept raw to tell null from absent; see [videoLimit].
     */
    @SerializedName("max_video_length_minutes") val maxVideoLengthMinutes: JsonElement? = null,
    /** A title the administrator gave this account, and why; null without one and on older servers. */
    @SerializedName("title") val title: String? = null,
    @SerializedName("title_reason") val titleReason: String? = null,
    /** The administrator granted unlimited transcription: jobs are never charged. Null (false) on older servers. */
    @SerializedName("granted_unlimited") val grantedUnlimited: Boolean? = null
)

/** A subscription as the server knows it. While its period runs, its minutes are the balance's monthly_minutes. */
data class ActiveSubscription(
    @SerializedName("product_id") val productId: String? = null,
    /** Where it was bought; null on older servers (see [com.lumenchord.pianoweave.billing.isBoughtElsewhere]). */
    @SerializedName("provider") val provider: String? = null,
    @SerializedName("name") val name: String? = null,
    /** Null for an unlimited plan. */
    @SerializedName("minutes_per_period") val minutesPerPeriod: Int? = null,
    @SerializedName("level") val level: Int? = null,
    /** Epoch seconds: renewal, or the end of a canceled plan. */
    @SerializedName("period_ends_at") val periodEndsAt: Long? = null,
    @SerializedName("auto_renewing") val autoRenewing: Boolean? = null,
    /** "ACTIVE", "CANCELED" (ends at [periodEndsAt]) or "IN_GRACE_PERIOD" (a payment failed and is retried). */
    @SerializedName("state") val state: String? = null,
    /**
     * A plan change waiting for the renewal (a move to a lower plan): the plan that then follows. Null when nothing
     * is scheduled, and on older servers.
     */
    @SerializedName("next_product_id") val nextProductId: String? = null,
    @SerializedName("next_name") val nextName: String? = null,
    @SerializedName("max_video_length_minutes") val maxVideoLengthMinutes: Float? = null
)

data class BillingCostResponse(
    /** The whole video's or file's length, also when the cost is of a part. */
    @SerializedName("duration_seconds") val durationSeconds: Float,
    @SerializedName("cost_minutes") val costMinutes: Int,
    /** The link's details for its preview ([LinkPreview]); absent on older servers and for a file's length. */
    @SerializedName("title") val title: String? = null,
    @SerializedName("channel") val channel: String? = null,
    @SerializedName("thumbnail") val thumbnail: String? = null,
    @SerializedName("webpage_url") val webpageUrl: String? = null
)

private const val UPLOAD_KEY_PREFIX = "upload://"

/**
 * Library key of a song transcribed from an uploaded file. Links key songs by their URL; an uploaded
 * file has none, so each upload job gets its own key.
 */
fun uploadSourceKey(jobId: String): String = UPLOAD_KEY_PREFIX + jobId

val String.isUploadSourceKey: Boolean
    get() = startsWith(UPLOAD_KEY_PREFIX)

/** A user's video length limit as the balance gives it. */
sealed interface VideoLimit {
    data class Minutes(val minutes: Float) : VideoLimit
    /** No limit for this user. */
    data object None : VideoLimit
}

/** The balance's limit; null when the server doesn't say (older servers), so the general one applies. */
val UserBalanceResponse.videoLimit: VideoLimit?
    get() {
        val raw = maxVideoLengthMinutes ?: return null
        if (raw.isJsonNull) return VideoLimit.None
        return runCatching { raw.asFloat }.getOrNull()?.takeIf { it > 0 && it.isFinite() }?.let { VideoLimit.Minutes(it) }
    }

/** The limit to check and show before sending: the user's from the balance, else the server's general one. */
fun effectiveMaxVideoMinutes(user: VideoLimit?, general: Float?): Float? = when (user) {
    is VideoLimit.Minutes -> user.minutes
    VideoLimit.None -> null
    null -> general
}
