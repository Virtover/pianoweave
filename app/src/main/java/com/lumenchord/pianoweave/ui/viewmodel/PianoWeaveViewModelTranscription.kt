package com.lumenchord.pianoweave.ui.viewmodel

import com.lumenchord.pianoweave.plural
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import android.content.Context
import com.lumenchord.pianoweave.AppLanguage
import com.lumenchord.pianoweave.Language
import androidx.lifecycle.viewModelScope
import com.lumenchord.pianoweave.api.BillingCostResponse
import com.lumenchord.pianoweave.api.toLinkPreview
import com.lumenchord.pianoweave.api.Clip
import com.lumenchord.pianoweave.api.CreateTranscriptionRequest
import com.lumenchord.pianoweave.api.canonicalVideoLink
import com.lumenchord.pianoweave.api.clipSourceKey
import com.lumenchord.pianoweave.api.isSameSong
import com.lumenchord.pianoweave.api.sourceOfLibraryKey
import com.lumenchord.pianoweave.api.CreateTranscriptionResponse
import com.lumenchord.pianoweave.api.MaintenanceNotice
import com.lumenchord.pianoweave.api.MaintenanceTexts
import com.lumenchord.pianoweave.api.ServerMaintenance
import com.lumenchord.pianoweave.api.PianoApiFactory
import com.lumenchord.pianoweave.api.ServerErrors
import com.lumenchord.pianoweave.api.TranscriptionMode
import com.lumenchord.pianoweave.api.offeredModes
import com.lumenchord.pianoweave.api.libraryKey
import com.lumenchord.pianoweave.util.AppPrefs
import com.lumenchord.pianoweave.api.retryWhenBusy
import com.lumenchord.pianoweave.billing.canAfford
import com.lumenchord.pianoweave.billing.creditsNeededFor
import com.google.gson.Gson
import com.lumenchord.pianoweave.cloud.LibrarySyncRules
import com.lumenchord.pianoweave.cloud.CloudAccountCache
import com.lumenchord.pianoweave.cloud.GoogleDriveManager
import com.lumenchord.pianoweave.midi.MidiStorage
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.worker.ActiveJobStore
import com.lumenchord.pianoweave.worker.PendingSubmissionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException

// --- Cost estimate ---

internal fun PianoWeaveViewModel.calculateCostForUrlImpl(url: String) {
    costJob?.cancel()
    val stableUrl = normalizeUrlImpl(url)
    val context = appContext
    // Signed out: a billed server tells the cost only after sign-in, which recalculates it
    if (stableUrl.isBlank() || !isBilledServer || !isGoogleSignedIn || context == null) {
        estimatedCostCredits = null
        isCalculatingCost = false
        return
    }
    isCalculatingCost = true
    // A part is priced by its length alone; the link's length is known, as Trim needed it
    val partSeconds = clipCostSeconds
    costJob = viewModelScope.launch {
        try {
            estimatedCostCredits = if (partSeconds != null) {
                fetchBillingCost(context, durationSeconds = partSeconds)
            } else {
                // Typing a link asks once it rests, not on every letter; a paste is one change and waits only this
                delay(LINK_CHECK_DEBOUNCE_MS)
                val cost = fetchBillingCostResponse(context, sourceUrl = stableUrl)
                rememberLinkCheck(stableUrl, cost)
                cost.costMinutes
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            estimatedCostCredits = null
            // Links are off for a while: say so now, rather than after the user taps Transcribe
            if (ServerErrors.errorCode(e) == ServerErrors.SOURCE_TEMPORARILY_UNAVAILABLE) {
                val message = linksOffMessage(e)
                showTranscriptionError(message, offerUpload = true)
                costCheckError = message
            }
        } finally {
            isCalculatingCost = false
        }
    }
}
/** How long the link field must rest before the server is asked about it. */
private const val LINK_CHECK_DEBOUNCE_MS = 450L

/** How many links' previews are kept: enough to go back and forth, never a growing list. */
private const val LINK_PREVIEWS_KEPT = 16

/** Keeps what the server read of [url]: its length (Trim, the cost) and its preview. */
internal fun PianoWeaveViewModel.rememberLinkCheck(url: String, cost: BillingCostResponse) {
    linkDurations = linkDurations + (url to cost.durationSeconds)
    linkPreviews = (linkPreviews - url + (url to cost.toLinkPreview())).entries.toList()
        .takeLast(LINK_PREVIEWS_KEPT).associate { it.toPair() }
}

/**
 * The server's cost in minutes of a link or of a file's length. Signed in only: a billed server answers
 * 401 without the Google token. While it is busy checking other videos it is asked again after a moment.
 */
internal suspend fun PianoWeaveViewModel.fetchBillingCost(
    context: Context,
    sourceUrl: String? = null,
    durationSeconds: Float? = null
): Int = fetchBillingCostResponse(context, sourceUrl, durationSeconds).costMinutes

/** [fetchBillingCost]'s whole answer, which also has the video's length. */
internal suspend fun PianoWeaveViewModel.fetchBillingCostResponse(
    context: Context,
    sourceUrl: String? = null,
    durationSeconds: Float? = null
): BillingCostResponse {
    val url = activeServerUrl
    return retryWhenBusy {
        executeServerCallImpl(context, url) { authHeader ->
            PianoApiFactory.getApi(url).getBillingCost(sourceUrl = sourceUrl, durationSeconds = durationSeconds, authHeader = authHeader)
        }
    }
}
internal fun PianoWeaveViewModel.updateUrlImpl(url: String) {
    if (isLoading) return
    val isNewLink = url != videoUrl
    videoUrl = url
    // Links are refused per video site: a link to another site may well work, so the refusal goes with
    // the link it was about. An error from a submit stays until it is dismissed.
    if (isNewLink && costCheckError != null) {
        if (transcriptionError == costCheckError) clearTranscriptionErrorImpl()
        costCheckError = null
    }
    if (url.isBlank()) {
        status = str(R.string.vm_status_paste_link)
        progress = 0f
        estimatedCostCredits = null
    } else if (!transcriptionStatusIsError) {
        status = str(R.string.vm_status_ready_to_convert)
        calculateCostForUrlImpl(url)
    }
}
// --- Start ---

/** The mode chosen last time, if this server still offers it; the choice dialog starts on it. */
internal fun PianoWeaveViewModel.lastChosenModeImpl(context: Context): TranscriptionMode {
    val last = TranscriptionMode.fromApiValue(AppPrefs.get(context).getString(AppPrefs.LAST_TRANSCRIPTION_MODE, null))
    return if (last in offeredModes(supportsArrangement, supportsEnsemble)) last else TranscriptionMode.Transcription
}

/**
 * Starts the job in [mode]. A part of a link that overlaps a part (or the whole) already in the library in the same
 * mode asks first ([overlapWarning]); [overlapConfirmed] is the answer.
 */
internal fun PianoWeaveViewModel.startTranscriptionImpl(
    context: Context,
    mode: TranscriptionMode,
    overlapConfirmed: Boolean = false
) {
    if (isLoading) return
    if (isRecording) return
    val isFileSource = transcriptionSource != TranscriptionSource.Link
    val file = if (isFileSource && supportsFileUpload) sourceMediaFile else null
    val stableUrl = normalizeUrlImpl(videoUrl)
    if (file == null && (isFileSource || stableUrl.isBlank())) return

    // Uploads are each their own song (keyed by job), so only links can overlap what the library has
    val chosenMode = if (mode in offeredModes(supportsArrangement, supportsEnsemble)) mode else TranscriptionMode.Transcription
    if (file == null && !overlapConfirmed) {
        val overlapping = overlappingLibraryParts(stableUrl, chosenMode, activeClip)
        if (overlapping.isNotEmpty()) {
            overlapWarning = OverlapWarning(chosenMode, activeClip, overlapping)
            return
        }
    }

    if (file == null) videoUrl = stableUrl
    transcriptionError = null
    // A server that dropped a mode since the dialog opened gets Piano, which it can make
    transcriptionMode = chosenMode
    if (offersModeChoice) {
        AppPrefs.get(context).edit().putString(AppPrefs.LAST_TRANSCRIPTION_MODE, chosenMode.apiValue).apply()
    }

    if (file != null) proceedStartUpload(context, file) else proceedStartTranscription(context)
}
internal fun PianoWeaveViewModel.proceedStartTranscription(context: Context) {
    val stableUrl = normalizeUrlImpl(videoUrl)
    if (stableUrl.isBlank() || isLoading) return
    val mode = transcriptionMode
    val clip = activeClip
    // The song's key in the library: an arrangement of a link is kept apart from its transcription, and a part of
    // it from the whole and from other parts
    val songKey = libraryKey(clipSourceKey(stableUrl, clip), mode)

    transcriptionJob = viewModelScope.launch {
        isLoading = true
        readySong = null
        progress = 0f
        status = str(R.string.vm_status_checking_local)

        try {
            // Songs already in the local or cloud library never reach the (billed) server.
            val storedFile = MidiStorage.find(context, songKey)
                // Saved by an older version under another form of the same video's link
                ?: withContext(Dispatchers.IO) { MidiStorage.list(context) }.firstOrNull { isSameSong(it.videoUrl, songKey) }?.file
            if (storedFile != null) {
                progress = 1f
                status = str(R.string.vm_status_loaded_local)
                selectLocalSong(context, storedFile)
                isLoading = false
                return@launch
            }

            status = str(R.string.vm_status_checking_cloud)
            val cloudSong = findInCloudLibrary(context, songKey)
            if (cloudSong != null) {
                progress = 1f
                status = str(R.string.vm_status_loaded_cloud)
                selectLocalSong(context, cloudSong.file)
                isLoading = false
                return@launch
            }

            // Only now: opening a song the library has costs nothing
            if (!coversEstimatedCost(context)) {
                isLoading = false
                offerMoreCredits()
                return@launch
            }

            status = str(R.string.vm_status_submitting)
            // Cancelling waits only so long for the job's id. A job queued after that is still found and deleted here:
            // left alone it would run, and be charged, without anyone seeing it.
            val screen = currentCoroutineContext()
            val submitted = withContext(NonCancellable) {
                submitTranscription(context, stableUrl, mode, clip).also { if (!screen.isActive) deleteServerJob(context, it.job_id) }
            }
            screen.ensureActive()
            val jobId = submitted.job_id
            submitted.minutes?.let { userCredits = it }
            currentJobId = jobId
            ActiveJobStore.save(context, jobId, songKey)
            enqueueTranscriptionWorker(context, jobId, songKey)
            status = str(R.string.vm_status_queued)

            pollTranscriptionJob(context, jobId, songKey)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            failTranscriptionStart(context, e)
        }
    }
}
/**
 * False if the balance surely can't cover the cost shown; the server enforces it anyway. A remembered balance that is
 * too low is asked for again first: credits may have been bought on another device, or the free ones renewed.
 */
private suspend fun PianoWeaveViewModel.coversEstimatedCost(context: Context): Boolean {
    val cost = estimatedCostCredits
    // A developer's jobs are never charged, nor an unlimited plan's
    if (!isBilledServer || hasUnlimitedCredits || cost == null || canAfford(userCredits ?: return true, cost)) return true
    status = str(R.string.vm_status_checking_balance)
    val balance = loadUserBalance(context) ?: return true
    return hasUnlimitedCredits || canAfford(balance, cost)
}

/** The transcription needs more credits than there are: says so and offers the shop, with everything ready to try again. */
internal fun PianoWeaveViewModel.offerMoreCredits(required: Int? = null) {
    status = str(R.string.vm_status_ready_to_convert)
    creditsNeeded = creditsNeededFor(estimatedCostCredits, required)
    showNotEnoughCreditsDialog = true
}

/** The balance can't cover a transcription; found by the app, where the server's 402 never came through. */
internal class InsufficientBalanceException : Exception(str(R.string.err_not_enough_credits))
/** Shows why a transcription could not be submitted, preferring the server's own explanation. */
internal suspend fun PianoWeaveViewModel.failTranscriptionStart(context: Context, e: Exception) {
    val errorCode = ServerErrors.errorCode(e)
    val isShortOfCredits = e is InsufficientBalanceException || ServerErrors.isPaymentRequired(e)
    if (isShortOfCredits && isBilledServer) {
        // With the balance as the server now has it (it may be owed minutes)
        val balance = loadUserBalance(context)
        val required = ServerErrors.requiredCredits(e)
        if (balance == null || !canAfford(balance, creditsNeededFor(estimatedCostCredits, required))) {
            ActiveJobStore.clear(context)
            currentJobId = null
            progress = 0f
            isLoading = false
            offerMoreCredits(required)
            return
        }
    }
    val errMsg = when {
        errorCode == ServerErrors.SOURCE_TEMPORARILY_UNAVAILABLE -> linksOffMessage(e)
        errorCode == ServerErrors.ARRANGEMENT_UNAVAILABLE -> {
            // 409: off on this server, so the choice goes away; 503: only no room for one right now
            val ensemble = transcriptionMode == TranscriptionMode.Ensemble
            if ((e as? HttpException)?.code() == 409) {
                if (ensemble) supportsEnsemble = false else supportsArrangement = false
                str(if (ensemble) R.string.err_ensemble_off else R.string.err_arrangement_off)
            } else {
                str(if (ensemble) R.string.err_ensemble_no_room else R.string.err_arrangement_no_room)
            }
        }
        // Refused, yet the balance has just come to cover it; the server's own text speaks of minutes
        isShortOfCredits -> str(R.string.err_not_enough_credits)
        ServerErrors.isAlreadyProcessed(e) ->
            str(R.string.err_already_transcribed_expired)
        // Too many in progress: the server says how many it allows. Not retried, the user decides when.
        ServerErrors.isTooManyRequests(e) ->
            serverErrorDetail(context, e as HttpException)
                ?: str(R.string.err_too_many_in_progress)
        PianoApiFactory.isServerPasswordRequired(e) -> {
            serverStatus = ServerStatus.PASSWORD_REQUIRED
            str(if (isUsingDefaultServer) R.string.err_app_version_turned_away else R.string.err_server_needs_password)
        }
        e is HttpException && e.code() == 401 && !isUsingDefaultServer ->
            str(R.string.err_server_requires_sign_in)
        e is HttpException && ServerErrors.videoTooLongMessage(e.code(), ServerErrors.errorBody(e), maxVideoLengthMinutes) != null ->
            ServerErrors.videoTooLongMessage(e.code(), ServerErrors.errorBody(e), maxVideoLengthMinutes)!!
        e is HttpException -> serverErrorDetail(context, e) ?: str(R.string.err_server_http, e.code())
        else -> connectionMessage(e) ?: e.localizedMessage ?: str(R.string.err_connection)
    }
    showTranscriptionError(errMsg, offerUpload = ServerErrors.uploadMayWork(errorCode))
    ActiveJobStore.clear(context)
    currentJobId = null
    isLoading = false
}
/**
 * FastAPI's `{"detail": "..."}` message, if the error body has one. A refusal because of a planned
 * restart or shutdown (`{"detail": {"message": ..., "maintenance": {...}}}`) gets its own text.
 */
private fun PianoWeaveViewModel.serverErrorDetail(context: Context, e: HttpException): String? = try {
    val body = ServerErrors.errorBody(e)
    val notice = ServerErrors.detail(body)
        ?.takeIf { it.isJsonObject }
        ?.asJsonObject?.get("maintenance")
        ?.let { Gson().fromJson(it, MaintenanceNotice::class.java) }
        ?.takeIf { it.isValid }
    if (notice != null) {
        ServerMaintenance.onNotice(activeServerUrl, notice)
        val retryAfter = ServerErrors.retryAfterSeconds(e.response()?.headers())
        MaintenanceTexts.refusal(notice, System.currentTimeMillis() / 1000, retryAfter) { formatClockTime(context, it) }
    } else {
        ServerErrors.shownMessage(body)
    }
} catch (_: Exception) {
    null
}
/** Shows [message] as the transcription error, with the offer to upload the file if [offerUpload] and possible. */
internal fun PianoWeaveViewModel.showTranscriptionError(message: String, offerUpload: Boolean) {
    transcriptionError = message
    uploadOfferedFor = message.takeIf { offerUpload && canOfferUpload() }
    setErrorStatus(message)
}
/** A link was refused, and this server takes uploads instead. */
internal fun PianoWeaveViewModel.canOfferUpload(): Boolean =
    supportsFileUpload && transcriptionSource == TranscriptionSource.Link
/**
 * Links to a video site are off on the server after the site refused it or stopped answering. The server's
 * message names the site ("Links to youtube.com cannot be read at the moment; try again later, ..."); its
 * "later" becomes the time Retry-After gives.
 */
internal fun linksOffMessage(e: Throwable): String {
    val http = e as? HttpException
    val seconds = http?.let { ServerErrors.retryAfterSeconds(it.response()?.headers()) }
    // The server's English text names the site and is shown while the app speaks English; another language gets the app's own
    val serverMessage = http?.takeIf { AppLanguage.current == Language.ENGLISH }?.let { ServerErrors.detailMessage(ServerErrors.errorBody(it)) }
    if (serverMessage != null) {
        val timed = if (seconds != null) serverMessage.replace(TRY_AGAIN_LATER, "try again in ${formatWait(seconds)}") else serverMessage
        return if (timed.endsWith(".")) timed else "$timed."
    }
    return if (seconds != null) str(R.string.err_links_off_in, formatWait(seconds)) else str(R.string.err_links_off_later)
}
private val TRY_AGAIN_LATER = Regex("try again later", RegexOption.IGNORE_CASE)
/** A wait in words: "a minute", "25 minutes", "about 3 hours". */
internal fun formatWait(seconds: Long): String {
    val minutes = (seconds + 59) / 60
    val hours = (seconds + 1800) / 3600
    return when {
        minutes <= 1 -> str(R.string.wait_a_minute)
        minutes < 60 -> plural(R.plurals.wait_minutes, minutes.toInt())
        hours <= 1 -> str(R.string.wait_about_an_hour)
        else -> plural(R.plurals.wait_about_hours, hours.toInt())
    }
}
/** Unix seconds as a clock time in the user's format, e.g. "15:30" or "3:30 PM". */
internal fun formatClockTime(context: Context, epochSec: Long): String =
    java.text.SimpleDateFormat(
        android.text.format.DateFormat.getBestDateTimePattern(
            com.lumenchord.pianoweave.billing.APP_LOCALE,
            if (com.lumenchord.pianoweave.AppLanguage.is24Hour(context)) "Hm" else "hm"
        ),
        com.lumenchord.pianoweave.billing.APP_LOCALE
    ).format(java.util.Date(epochSec * 1000))
/**
 * Downloads [stableUrl]'s song into the library if the cloud library (as of the last sync) has it, linked
 * to that cloud copy. Only with sync on and signed in: otherwise the list may be another account's, and
 * getting a token could interrupt the transcription with a sign-in prompt.
 */
private suspend fun PianoWeaveViewModel.findInCloudLibrary(context: Context, songKey: String): StoredMidi? {
    if (!isCloudSyncEnabled || !isGoogleSignedIn) return null
    val cloudList = cloudSongs.ifEmpty { withContext(Dispatchers.IO) { CloudAccountCache.loadCloudSongs(context) } }
    val match = cloudList.firstOrNull { it.videoUrl == songKey } ?: cloudList.firstOrNull { isSameSong(it.videoUrl, songKey) } ?: return null
    // Deleted here, but its cloud copy isn't gone yet: the user wants a new result, not that one back
    val isBeingDeleted = withContext(Dispatchers.IO) {
        MidiStorage.listAll(context).any { LibrarySyncRules.cloudCopiesDeletedBy(it, listOf(match)).isNotEmpty() }
    }
    if (isBeingDeleted) return null

    val token = ensureGoogleAuthToken(context)
    if (token.isNullOrBlank()) return null
    // Gone since the last sync (e.g. deleted on another device): null, and the server transcribes it
    val stored = GoogleDriveManager.downloadMidiFile(context, match, token).getOrNull() ?: return null
    withContext(Dispatchers.IO) { MidiStorage.updateCloudFileId(context, stored, match.id) }
    return stored.copy(cloudFileId = match.id)
}
/**
 * Creates the server job; the response has its id and the balance after the charge. Billed servers require
 * a signed-in user. A server busy checking other videos is asked again after the delay it gives.
 */
private suspend fun PianoWeaveViewModel.submitTranscription(
    context: Context,
    stableUrl: String,
    mode: TranscriptionMode,
    clip: Clip?
): CreateTranscriptionResponse {
    val uId = getOrCreateUserId(context)
    val serverUrl = activeServerUrl
    // One key per submission: every retry below, and a tap after a lost answer, finds the same job. The
    // mode is part of it, or arranging a link just transcribed would be answered with that transcription.
    // The part is in it too: a part and the whole are different jobs.
    val key = PendingSubmissionStore.keyFor(context, "link|$serverUrl|$stableUrl${submissionModeTag(mode)}${submissionClipTag(clip)}")
    return settlingSubmission(context, key) {
        retryWhenBusy(attempts = ServerErrors.SUBMIT_ATTEMPTS, retryDelayMs = ServerErrors::submitRetryDelayMs) {
            executeServerCallImpl(context) { authHeader ->
                if (isBilledServer && authHeader == null) {
                    throw IllegalAccessException("Google authentication required.")
                }
                PianoApiFactory.getApi(serverUrl).createTranscription(
                    request = CreateTranscriptionRequest(
                        source_url = stableUrl,
                        mode = mode.requestValue(supportsEnsemble),
                        style = mode.style,
                        startSeconds = clip?.startSeconds,
                        endSeconds = clip?.endSeconds
                    ),
                    authHeader = authHeader,
                    userId = if (!isBilledServer) uId else null,
                    idempotencyKey = key
                )
            }
        }
    }
}
/** Added to a submission's source for [PendingSubmissionStore]; empty for a transcription, as before modes. */
internal fun submissionModeTag(mode: TranscriptionMode): String =
    if (mode == TranscriptionMode.Transcription) "" else "|${mode.apiValue}"

/** Added after [submissionModeTag] for a part; empty for the whole song, as before Trim. */
internal fun submissionClipTag(clip: Clip?): String = clip?.let { "|part=${it.keyText}" }.orEmpty()

/**
 * Runs a submission sent with [key] and drops the key once the server has answered it for good: with the
 * job, or with a refusal. After anything else the job may exist, so the key stays for the next try.
 */
internal suspend fun <T> settlingSubmission(context: Context, key: String, submit: suspend () -> T): T =
    try {
        submit().also { PendingSubmissionStore.settle(context, key) }
    } catch (e: Exception) {
        if (e !is CancellationException && ServerErrors.isSubmissionSettled(e)) PendingSubmissionStore.settle(context, key)
        throw e
    }
// --- URL normalization ---

/** A pasted library key (or a link ending in its marks) is its link: the marks are the app's to set. */
internal fun PianoWeaveViewModel.normalizeUrlImpl(url: String): String = canonicalVideoLink(url.trim().sourceOfLibraryKey)
