package com.lumenchord.pianoweave.ui.viewmodel

import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.util.AppPrefs
import com.lumenchord.pianoweave.midi.PianoLevels
import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.lumenchord.pianoweave.api.MaintenanceTexts
import com.lumenchord.pianoweave.api.ServerMaintenance
import com.lumenchord.pianoweave.api.PianoApiFactory
import com.lumenchord.pianoweave.api.ServerErrors
import com.lumenchord.pianoweave.api.TranscriptionStatusResponse
import com.lumenchord.pianoweave.api.failureMessage
import com.lumenchord.pianoweave.api.TranscriptionMode
import com.lumenchord.pianoweave.api.isUploadSourceKey
import com.lumenchord.pianoweave.api.libraryKeyClip
import com.lumenchord.pianoweave.api.jobNoun
import com.lumenchord.pianoweave.api.libraryKeyMode
import com.lumenchord.pianoweave.api.sourceOfLibraryKey
import com.lumenchord.pianoweave.cloud.GoogleDriveManager
import com.lumenchord.pianoweave.midi.CompletedTranscriptions
import com.lumenchord.pianoweave.midi.MidiStorage
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.worker.ActiveJobStore
import com.lumenchord.pianoweave.worker.CancelJobWorker
import com.lumenchord.pianoweave.sheet.SongLyricsFetch
import com.lumenchord.pianoweave.worker.TranscriptionWorker
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val POLL_INTERVAL_MS = 2000L
// While the server is offline after an announced shutdown
private const val OFFLINE_POLL_INTERVAL_MS = 30_000L
private const val CANCEL_JOB_ID_WAIT_MS = 10000L
internal fun PianoWeaveViewModel.enqueueTranscriptionWorker(context: Context, jobId: String, stableUrl: String) {
    val workRequest = OneTimeWorkRequestBuilder<TranscriptionWorker>()
        .setInputData(
            workDataOf(
                TranscriptionWorker.KEY_JOB_ID to jobId,
                TranscriptionWorker.KEY_URL to stableUrl,
                TranscriptionWorker.KEY_SERVER_URL to activeServerUrl
            )
        )
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .addTag("transcription_$jobId")
        .build()

    WorkManager.getInstance(context).enqueueUniqueWork(
        "transcription_$jobId",
        ExistingWorkPolicy.REPLACE,
        workRequest
    )
}
// --- Resume ---

internal fun PianoWeaveViewModel.resumeActiveJobIfAnyImpl(context: Context) {
    if (isLoading || transcriptionJob?.isActive == true) return
    val (savedJobId, savedUrl) = ActiveJobStore.load(context) ?: return

    // The background worker may have finished the job while the app was away.
    val storedFile = MidiStorage.find(context, savedUrl)
    if (storedFile != null) {
        ActiveJobStore.clear(context)
        selectLocalSong(context, storedFile)
        status = str(R.string.vm_status_ready_to_learn)
        progress = 1f
        return
    }

    transcriptionMode = savedUrl.libraryKeyMode
    val source = savedUrl.sourceOfLibraryKey
    if (source.isUploadSourceKey) transcriptionSource = TranscriptionSource.File else videoUrl = source
    // The card shows the part being transcribed, as when it was started
    savedUrl.libraryKeyClip?.let { clip -> if (!source.isUploadSourceKey) trimChoice = TrimChoice(source, clip) }
    currentJobId = savedJobId
    isLoading = true
    status = str(R.string.vm_status_resuming)

    enqueueTranscriptionWorker(context, savedJobId, savedUrl)

    transcriptionJob = viewModelScope.launch {
        pollTranscriptionJob(context, savedJobId, savedUrl)
    }
}
// --- Polling ---

/** Polls [jobId] until it completes, fails, or is cancelled (i.e. [PianoWeaveViewModel.currentJobId] changes). */
internal suspend fun PianoWeaveViewModel.pollTranscriptionJob(context: Context, jobId: String, stableUrl: String) {
    try {
        while (currentJobId == jobId) {
            val job = fetchJobStatusOrNull(context, jobId)
            if (job == null) {
                // During an announced restart or shutdown the job is kept on the server; say so instead of an error
                val notice = ServerMaintenance.notice
                status = notice?.let(MaintenanceTexts::waitingStatus) ?: str(R.string.vm_status_reconnecting)
                val isOffline = notice != null && notice.isShutdown && notice.hasStarted(System.currentTimeMillis() / 1000)
                delay(if (isOffline) OFFLINE_POLL_INTERVAL_MS else POLL_INTERVAL_MS)
                continue
            }

            applyJobStatus(job)

            when (job.status) {
                "completed" -> {
                    handleCompletedJob(context, jobId, stableUrl, job)
                    break
                }
                "failed", "cancelled" -> {
                    finishActiveJob(context)
                    break
                }
            }
            delay(POLL_INTERVAL_MS)
        }
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        if (ServerErrors.isGoneFromServer(e) && currentJobId == jobId) failGoneJob(context)
    } finally {
        isLoading = false
    }
}
/** Null while the server can't be reached or is busy; throws if the job is gone from it for good. */
private suspend fun PianoWeaveViewModel.fetchJobStatusOrNull(context: Context, jobId: String): TranscriptionStatusResponse? =
    try {
        executeServerCallImpl(context) { authHeader ->
            PianoApiFactory.getApi(activeServerUrl).getTranscription(jobId, authHeader = authHeader)
        }
    } catch (e: Exception) {
        if (e is CancellationException || ServerErrors.isGoneFromServer(e)) throw e
        null
    }
/** The job or its MIDI expired on the server (or was removed): waiting longer would never end. */
private fun PianoWeaveViewModel.failGoneJob(context: Context) {
    showTranscriptionError(
        str(
            when (transcriptionMode) {
                TranscriptionMode.Transcription -> R.string.vm_job_gone_transcription
                TranscriptionMode.Ensemble -> R.string.vm_job_gone_ensemble
                TranscriptionMode.Arrangement -> R.string.vm_job_gone_arrangement
            }
        ),
        offerUpload = false
    )
    finishActiveJob(context)
}
/** Mirrors server-side job state (progress, charged balance, status text) into the UI. */
private fun PianoWeaveViewModel.applyJobStatus(job: TranscriptionStatusResponse) {
    ServerMaintenance.onNotice(activeServerUrl, job.maintenance)
    progress = job.progress
    job.minutes?.let { userCredits = it }
    rememberDeveloperJob(job)

    val isArrangement = transcriptionMode == TranscriptionMode.Arrangement
    val isEnsemble = transcriptionMode == TranscriptionMode.Ensemble
    if (job.status == "failed") {
        val errMsg = job.failureMessage
        transcriptionError = errMsg
        uploadOfferedFor = errMsg.takeIf { ServerErrors.uploadMayWork(job.errorCode) && canOfferUpload() }
        setErrorStatus(errMsg)
        return
    }
    if (job.status == "cancelled") {
        // Not by this screen, whose own cancelling stops the polling first: by the server's administrator, or elsewhere
        showTranscriptionError(str(R.string.vm_status_cancelled), offerUpload = false)
        return
    }
    status = when (job.status) {
        "queued" -> str(R.string.vm_status_job_queued)
        "running", "processing" -> when {
            job.metadata != null ->
                str(if (isArrangement) R.string.vm_status_arranging_title else R.string.vm_status_transcribing_title, job.metadata.title)
            isArrangement -> str(R.string.vm_status_ai_arranging)
            isEnsemble -> str(R.string.vm_status_ai_ensemble)
            else -> str(R.string.vm_status_ai_transcribing)
        }
        "completed" -> when {
            isArrangement -> str(R.string.vm_status_arrangement_completed)
            isEnsemble -> str(R.string.vm_status_ensemble_completed)
            else -> str(R.string.vm_status_transcription_completed)
        }
        else -> job.status
    }
}
private suspend fun PianoWeaveViewModel.handleCompletedJob(
    context: Context,
    jobId: String,
    stableUrl: String,
    job: TranscriptionStatusResponse
) {
    // The background worker may already have saved this MIDI.
    val existingLocal = MidiStorage.find(context, stableUrl)
    if (existingLocal != null) {
        progress = 1f
        status = str(R.string.vm_status_loaded_from_cache)
        selectLocalSong(context, existingLocal)
        transcriptionError = null
        finishActiveJob(context)
        return
    }

    status = str(R.string.vm_status_downloading_midi)
    val savedMidi = downloadMidiWithRetry(context, jobId, stableUrl, job) ?: return

    progress = 1f
    songs = MidiStorage.list(context)
    readySong = savedMidi
    status = str(R.string.vm_status_ready_to_learn)
    transcriptionError = null
    finishActiveJob(context)
}
/**
 * Downloads and stores the job's MIDI, retrying until it succeeds or the job is cancelled (returns null).
 * If the background worker saved it first, returns that copy instead of saving (and uploading) it again.
 */
private suspend fun PianoWeaveViewModel.downloadMidiWithRetry(
    context: Context,
    jobId: String,
    stableUrl: String,
    job: TranscriptionStatusResponse
): StoredMidi? {
    while (currentJobId == jobId) {
        try {
            return withContext(Dispatchers.IO) {
                val savedMidi = CompletedTranscriptions.saveOnce(
                    context, stableUrl, job,
                    refreshStatus = {
                        executeServerCallImpl(context) { authHeader ->
                            PianoApiFactory.getApi(activeServerUrl).getTranscription(jobId, authHeader = authHeader)
                        }
                    },
                    serverMakesPianoLevels = PianoLevels.isMadeBy(AppPrefs.get(context), activeServerUrl)
                ) { variant ->
                    executeServerCallImpl(context) { authHeader ->
                        PianoApiFactory.getApi(activeServerUrl).downloadMidi(jobId, authHeader = authHeader, variant = variant)
                    }
                }
                if (savedMidi != null) {
                    backUpToCloudIfEnabled(context, savedMidi)
                    fetchNewSongSheetMusic(context, jobId, savedMidi, job.lyrics)
                    savedMidi
                } else {
                    val existingFile = MidiStorage.find(context, stableUrl)
                    MidiStorage.list(context).firstOrNull { it.file == existingFile }
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (ServerErrors.isGoneFromServer(e)) {
                failGoneJob(context)
                return null
            }
            status = str(R.string.vm_status_retrying_download)
            delay(POLL_INTERVAL_MS)
        }
    }
    return null
}
/**
 * The new song's sheet music, every level, from its job: outside the user's sheet music limits, and on its own so
 * the song is ready at once. Best effort: what doesn't come now, the library's background making brings later.
 */
private fun PianoWeaveViewModel.fetchNewSongSheetMusic(context: Context, jobId: String, midi: StoredMidi, hasLyrics: Boolean?) {
    val serverUrl = activeServerUrl
    val appContext = context.applicationContext
    // Its lyrics too (a link job whose video had captions), whatever the server makes of sheet music
    viewModelScope.launch(Dispatchers.IO) {
        SongLyricsFetch.fetchForNewSong(appContext, midi.file, jobId, serverUrl, hasLyrics) {
            executeServerCallImpl(appContext, serverUrl) { authHeader -> PianoApiFactory.getApi(serverUrl).jobLyrics(jobId, authHeader) }
        }
    }
    if (!supportsSheetMusic) return
    viewModelScope.launch(Dispatchers.IO) {
        fetchJobSheetMusic(appContext, midi.file) { variant ->
            executeServerCallImpl(appContext, serverUrl) { authHeader ->
                PianoApiFactory.getApi(serverUrl).jobSheetMusic(jobId, variant, authHeader = authHeader)
            }
        }
    }
}

/** Best-effort Drive backup of a freshly transcribed song; runs on its own so a running sync never delays the UI. */
private fun PianoWeaveViewModel.backUpToCloudIfEnabled(context: Context, midi: StoredMidi) {
    if (!isCloudSyncEnabled || !isGoogleSignedIn) return
    val token = googleToken
    viewModelScope.launch(Dispatchers.IO) {
        try {
            GoogleDriveManager.backUpNewSong(context, midi, token)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            // Ignore background upload errors; the next sync uploads it
        }
    }
}
internal fun PianoWeaveViewModel.selectLocalSong(context: Context, file: File) {
    loadSongs(context)
    readySong = songs.firstOrNull { it.file.absolutePath == file.absolutePath }
}
private fun PianoWeaveViewModel.finishActiveJob(context: Context) {
    ActiveJobStore.clear(context)
    currentJobId = null
}
// --- Cancel ---

internal fun PianoWeaveViewModel.cancelTranscriptionImpl(context: Context) {
    if (isCancelling) return
    isCancelling = true
    status = str(R.string.vm_status_cancelling)

    viewModelScope.launch {
        activeUpload?.cancel()
        val jobId = awaitCurrentJobId()

        transcriptionJob?.cancel()
        transcriptionJob = null

        if (!jobId.isNullOrBlank()) {
            WorkManager.getInstance(context).cancelUniqueWork("transcription_$jobId")
            deleteServerJob(context, jobId)
        }

        currentJobId = null
        isLoading = false
        isCancelling = false
        progress = 0f
        status = str(R.string.vm_status_cancelled)
        transcriptionError = null
        ActiveJobStore.clear(context)
    }
}
/** If the job is still being submitted, waits briefly for the server to assign its id. */
private suspend fun PianoWeaveViewModel.awaitCurrentJobId(): String? {
    val startTime = System.currentTimeMillis()
    while (currentJobId.isNullOrBlank() &&
        System.currentTimeMillis() - startTime < CANCEL_JOB_ID_WAIT_MS &&
        transcriptionJob?.isActive == true
    ) {
        delay(100)
    }
    return currentJobId
}
/**
 * Deletes the server job; the response carries the balance after any refund. Out of the server's reach, it is deleted
 * as soon as there is a connection ([CancelJobWorker]), or it would run on and be charged.
 */
internal suspend fun PianoWeaveViewModel.deleteServerJob(context: Context, jobId: String) {
    val serverUrl = activeServerUrl
    val uId = if (!isBilledServer) getOrCreateUserId(context) else null
    try {
        val resp = executeServerCallImpl(context, serverUrl) { authHeader ->
            PianoApiFactory.getApi(serverUrl).deleteTranscription(jobId, authHeader = authHeader, userId = uId)
        }
        resp.minutes?.let { userCredits = it }
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        if (CancelJobWorker.mayWorkLater(e)) CancelJobWorker.enqueue(context, jobId, serverUrl, uId)
    }
}
